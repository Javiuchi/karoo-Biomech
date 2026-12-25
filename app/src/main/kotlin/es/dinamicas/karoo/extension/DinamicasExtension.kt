package es.dinamicas.karoo.extension

import android.media.AudioManager
import android.media.ToneGenerator
import es.dinamicas.karoo.alerts.AlertasArcos
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.AlertMuteChannel
import es.dinamicas.karoo.data.AlertMuteState
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.DynamicsHub
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideMuteSession
import es.dinamicas.karoo.data.RideRecorder
import es.dinamicas.karoo.data.RideStore
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.data.WarningThresholds
import es.dinamicas.karoo.v2.BuildConfig
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.extension.KarooExtension
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.FitEffect
import io.hammerhead.karooext.models.Lap
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.PlayBeepPattern
import io.hammerhead.karooext.models.RideState
import io.hammerhead.karooext.models.StreamState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/** Servicio principal de KAROO BIOMECH para Hammerhead Karoo. */
class DinamicasExtension : KarooExtension(EXTENSION_ID, BuildConfig.VERSION_NAME) {

    private data class AlertCandidate(
        val channel: AlertMuteChannel,
        val tone: AlertToneProfile,
        val tag: String,
    )

    private lateinit var karooSystem: KarooSystemService
    private lateinit var prefs: Prefs
    private lateinit var store: RideStore

    private val rideDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val rideScope = CoroutineScope(rideDispatcher + SupervisorJob())

    private var recorder: RideRecorder? = null
    private var recording = false
    private var ticker: Job? = null
    private var monitorTicker: Job? = null
    private var holdsAnt = false
    @Volatile private var fitEmitter: Emitter<FitEffect>? = null
    private var lastPosition: RiderPosition? = null
    private var secondsSinceSession = 0
    private var lastBeepMs = 0L
    private var roundRobinCursor = 0
    private val consumers = mutableListOf<String>()

    override val types: List<DataTypeImpl> by lazy { dinamicasTypes(applicationContext, EXTENSION_ID) }

    override fun onCreate() {
        super.onCreate()
        if (Timber.treeCount == 0) Timber.plant(Timber.DebugTree())
        prefs = Prefs(this)
        store = RideStore(this)
        karooSystem = KarooSystemService(applicationContext)
        AntController.rideSummaryProvider = {
            val r = recorder
            if (r == null) null to null else r.lastActivitySummary to r.lastLapSummary
        }
        karooSystem.connect { connected ->
            Timber.i("KAROO BIOMECH conectado a Karoo: %b", connected)
            if (connected) subscribeNativeStreams()
        }
        consumers += karooSystem.addConsumer { state: RideState -> rideScope.launch { onRideState(state) } }
        consumers += karooSystem.addConsumer { lap: Lap -> rideScope.launch { onLap(lap) } }
        startMonitorTicker()
    }

    private fun subscribeNativeStreams() {
        val streamTypes = listOf(
            DataType.Type.SPEED,
            DataType.Type.AVERAGE_SPEED,
            DataType.Type.DISTANCE,
            DataType.Type.ELEVATION_GAIN,
            DataType.Type.TEMPERATURE,
            DataType.Type.HEART_RATE,
            DataType.Type.ELEVATION_GRADE,
            DataType.Type.AVERAGE_POWER,
            DataType.Type.NORMALIZED_POWER,
        )
        streamTypes.forEach { dataTypeId ->
            consumers += karooSystem.addConsumer(OnStreamState.StartStreaming(dataTypeId)) { event: OnStreamState ->
                val streaming = event.state as? StreamState.Streaming ?: return@addConsumer
                val value = streaming.dataPoint.singleValue ?: return@addConsumer
                if (!value.isFinite()) return@addConsumer
                AntController.updateNativeMetrics { cur ->
                    when (dataTypeId) {
                        DataType.Type.SPEED -> cur.copy(speedKmh = value * 3.6)
                        DataType.Type.AVERAGE_SPEED -> cur.copy(avgSpeedKmh = value * 3.6)
                        DataType.Type.DISTANCE -> cur.copy(distanceKm = value / 1000.0)
                        DataType.Type.ELEVATION_GAIN -> cur.copy(elevationGainM = value)
                        DataType.Type.TEMPERATURE -> cur.copy(temperatureC = value)
                        DataType.Type.HEART_RATE -> cur.copy(heartRateBpm = value.roundToInt())
                        DataType.Type.ELEVATION_GRADE -> cur.copy(gradePct = value)
                        DataType.Type.AVERAGE_POWER -> cur.copy(avgPowerW = value.roundToInt())
                        DataType.Type.NORMALIZED_POWER -> cur.copy(normalizedPowerW = value.roundToInt())
                        else -> cur
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        RideAlertNotificationHelper.cancel(applicationContext)
        consumers.forEach { runCatching { karooSystem.removeConsumer(it) } }
        consumers.clear()
        ticker?.cancel()
        ticker = null
        monitorTicker?.cancel()
        monitorTicker = null
        runCatching { karooSystem.disconnect() }
        if (holdsAnt) {
            holdsAnt = false
            AntController.release(HOLDER_RIDE)
        }
        AntController.rideSummaryProvider = null
        rideScope.launch {
            runCatching { recorder?.persist(finished = false) }
        }.invokeOnCompletion {
            rideScope.cancel()
            rideDispatcher.close()
        }
        super.onDestroy()
    }

    private fun ensureRecorder(): RideRecorder {
        recorder?.let { return it }
        val pending = prefs.currentRideId
        val rec = (if (pending != 0L) RideRecorder.resume(store, pending) else null)
            ?: RideRecorder.start(store, prefs.deviceNumber)
        prefs.currentRideId = rec.id
        recorder = rec
        lastPosition = null
        secondsSinceSession = 0
        RideMuteSession.resetForNewRide()
        AlertMuteState.clear()
        roundRobinCursor = 0
        return rec
    }

    private fun holdAnt() {
        if (!holdsAnt) {
            holdsAnt = true
            AntController.acquire(applicationContext, HOLDER_RIDE)
        }
    }

    private fun dropAnt() {
        if (holdsAnt) {
            holdsAnt = false
            AntController.release(HOLDER_RIDE)
        }
    }

    private fun onRideState(state: RideState) {
        when (state) {
            is RideState.Recording -> {
                ensureRecorder()
                holdAnt()
                recording = true
                RideAlertNotificationHelper.showOrUpdate(applicationContext)
                startTicker()
            }
            is RideState.Paused -> {
                recording = false
                ticker?.cancel()
                ticker = null
                ensureRecorder()
                holdAnt()
                RideAlertNotificationHelper.showOrUpdate(applicationContext)
                writeSession()
                recorder?.persist(finished = false)
            }
            is RideState.Idle -> {
                recording = false
                ticker?.cancel()
                ticker = null
                val rec = recorder ?: prefs.currentRideId.takeIf { it != 0L }?.let { RideRecorder.resume(store, it) }
                rec?.let { it.finish() }
                recorder = null
                prefs.currentRideId = 0L
                RideMuteSession.clear()
                AlertMuteState.clear()
                roundRobinCursor = 0
                RideAlertNotificationHelper.cancel(applicationContext)
                dropAnt()
            }
        }
    }

    private fun onLap(lap: Lap) {
        if (recorder == null) return
        Timber.d("Vuelta %d", lap.number)
        recorder?.newLap()
    }

    private fun startMonitorTicker() {
        if (monitorTicker?.isActive == true) return
        monitorTicker = rideScope.launch {
            while (isActive) {
                delay(1_000L)
                if (recording) {
                    val live = AntController.live.value
                    evaluateThresholdBeep(
                        snap = live.now,
                        avg3 = live.avg3,
                        hrBpm = live.nativeMetrics.heartRateBpm,
                        t = prefs.warningThresholds(),
                    )
                }
            }
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = rideScope.launch {
            while (isActive) {
                delay(1_000L - (System.currentTimeMillis() % 1_000L))
                if (recording) onSecond()
            }
        }
    }

    private fun onSecond() {
        val rec = recorder ?: return
        val snap = DynamicsHub.snapshot()
        rec.onSecond(snap)
        val live = AntController.live.value
        evaluateThresholdBeep(
            snap = snap,
            avg3 = live.avg3,
            hrBpm = live.nativeMetrics.heartRateBpm,
            t = prefs.warningThresholds(),
        )

        val emitter = fitEmitter
        if (emitter == null) {
            if (++secondsSinceSession >= SESSION_EVERY_S) {
                secondsSinceSession = 0
                rec.persist(finished = false)
            }
            return
        }
        FitFields.record(snap)?.let { emitter.onNext(it) }
        snap.position?.let { pos ->
            val prevStanding = lastPosition?.isStanding
            if (prevStanding != null && prevStanding != pos.isStanding) {
                emitter.onNext(FitFields.positionEvent(if (pos.isStanding) RiderPosition.STANDING else RiderPosition.SEATED))
            }
            lastPosition = pos
        }
        if (++secondsSinceSession >= SESSION_EVERY_S) {
            writeSession()
            rec.persist(finished = false)
        }
    }

    private fun angleOffsetOut(angles: Angles?, refStart: Double, startTolDeg: Int, refEnd: Double, endTolDeg: Int): Boolean {
        if (angles == null) return false
        val startOut = startTolDeg > 0 && AlertasArcos.circularDiffDeg(angles.start, refStart) > startTolDeg
        val endOut = endTolDeg > 0 && AlertasArcos.circularDiffDeg(angles.end, refEnd) > endTolDeg
        return startOut || endOut
    }

    private fun canEmit(channel: AlertMuteChannel, ruleConfigured: Boolean): Boolean {
        if (!ruleConfigured) return false
        if (RideMuteSession.isSessionMuted()) return false
        return !AlertMuteState.isMuted(channel)
    }

    private fun evaluateThresholdBeep(snap: Snapshot, avg3: Snapshot?, hrBpm: Int?, t: WarningThresholds) {
        if (RideMuteSession.isSessionMuted()) return
        val now = System.currentTimeMillis()
        if (now - lastBeepMs < BEEP_COOLDOWN_MS) return

        val ref = avg3 ?: snap
        val pedaling = (ref.powerW ?: snap.powerW ?: 0) > 0 && (ref.cadenceRpm ?: snap.cadenceRpm ?: 0) > 0
        val activeCandidates = mutableListOf<AlertCandidate>()

        val pcoMuted = RideMuteSession.isMuted(DynamicFieldId.PCO) || AlertMuteState.isMuted(AlertMuteChannel.PCO)
        val pcoRuleConfigured = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0) && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
        val pcoOut = t.pcoEnabled && (
            (t.pcoLeftMaxMm > 0 && snap.pcoLeftMm != null && abs(snap.pcoLeftMm.toDouble()) > t.pcoLeftMaxMm) ||
                (t.pcoRightMaxMm > 0 && snap.pcoRightMm != null && abs(snap.pcoRightMm.toDouble()) > t.pcoRightMaxMm)
            )
        if (pcoOut && !pcoMuted && canEmit(AlertMuteChannel.PCO, pcoRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.PCO, t.beepPcoTone, "PCO")
        }

        val balMuted = RideMuteSession.isMuted(DynamicFieldId.BALANCE) || AlertMuteState.isMuted(AlertMuteChannel.BALANCE)
        val balRuleConfigured = t.balanceEnabled && t.balanceMaxImbalancePct > 0 && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
        val balRight = ref.balanceRightPct
        val balOut = pedaling && t.balanceEnabled && t.balanceMaxImbalancePct > 0 && balRight != null &&
            (abs(balRight - 50) * 2) > t.balanceMaxImbalancePct
        if (balOut && !balMuted && canEmit(AlertMuteChannel.BALANCE, balRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.BALANCE, t.beepBalanceTone, "BALANCE")
        }

        val phaseImbMuted = RideMuteSession.isMuted(DynamicFieldId.POWER_PHASE) || AlertMuteState.isMuted(AlertMuteChannel.PHASE_IMBALANCE)
        val phaseImbRuleConfigured = t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF
        val phaseImbOut = pedaling && AlertasArcos.isPhaseImbalanced(
            ppLeft = ref.ppLeft ?: snap.ppLeft,
            ppRight = ref.ppRight ?: snap.ppRight,
            pppLeft = ref.pppLeft ?: snap.pppLeft,
            pppRight = ref.pppRight ?: snap.pppRight,
            thresholds = t,
        )
        if (phaseImbOut && !phaseImbMuted && canEmit(AlertMuteChannel.PHASE_IMBALANCE, phaseImbRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.PHASE_IMBALANCE, t.beepPhaseImbalanceTone, "DESCOMP_FP")
        }

        val ppRef = ref.ppLeft ?: snap.ppLeft
        val ppRefR = ref.ppRight ?: snap.ppRight
        val pppRef = ref.pppLeft ?: snap.pppLeft
        val pppRefR = ref.pppRight ?: snap.pppRight

        val fpMuted = RideMuteSession.isMuted(DynamicFieldId.POWER_PHASE) || AlertMuteState.isMuted(AlertMuteChannel.FP_ARC)
        val fpRuleConfigured = t.arcsEnabled && t.beepArcPpEnabled && t.beepArcTone != AlertToneProfile.OFF
        val ppOut = fpRuleConfigured && !fpMuted && (
            outPct(snap.ppLeft?.arc, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppLeftTolerancePct) ||
                outPct(snap.ppRight?.arc, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppRightTolerancePct) ||
                angleOffsetOut(ppRef, WarningThresholds.STANDARD_PP_MIN_DEG, t.ppStartMaxOffsetDeg, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppEndMaxOffsetDeg) ||
                angleOffsetOut(ppRefR, WarningThresholds.STANDARD_PP_MIN_DEG, t.ppStartMaxOffsetDeg, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppEndMaxOffsetDeg)
            )
        if (ppOut) {
            activeCandidates += AlertCandidate(AlertMuteChannel.FP_ARC, t.beepArcTone, "ARCO_FP")
        }

        val pppMuted = RideMuteSession.isMuted(DynamicFieldId.PEAK_POWER_PHASE) || AlertMuteState.isMuted(AlertMuteChannel.PPP_ARC)
        val pppRuleConfigured = t.arcsEnabled && t.beepArcPppEnabled && t.beepArcTone != AlertToneProfile.OFF
        val pppOut = pppRuleConfigured && !pppMuted && (
            outPct(snap.pppLeft?.arc, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppLeftTolerancePct) ||
                outPct(snap.pppRight?.arc, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppRightTolerancePct) ||
                angleOffsetOut(pppRef, WarningThresholds.STANDARD_PPP_MIN_DEG, t.pppStartMaxOffsetDeg, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppEndMaxOffsetDeg) ||
                angleOffsetOut(pppRefR, WarningThresholds.STANDARD_PPP_MIN_DEG, t.pppStartMaxOffsetDeg, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppEndMaxOffsetDeg)
            )
        if (pppOut) {
            activeCandidates += AlertCandidate(AlertMuteChannel.PPP_ARC, t.beepArcTone, "ARCO_PPP")
        }

        val cadRuleConfigured = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0) && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
        val cad = snap.cadenceRpm
        val cadOut = t.cadenceEnabled && cad != null && cad > 0 && (
            (t.cadenceMinRpm > 0 && cad < t.cadenceMinRpm) ||
                (t.cadenceMaxRpm > 0 && cad > t.cadenceMaxRpm)
            )
        if (cadOut && canEmit(AlertMuteChannel.CADENCE, cadRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.CADENCE, t.beepCadenceTone, "CADENCIA")
        }

        val pwrRuleConfigured = t.powerAlertEnabled && t.powerMaxWatts > 0 && t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
        val pwr = snap.powerW
        if (pwr != null && pwr > t.powerMaxWatts && canEmit(AlertMuteChannel.POWER, pwrRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.POWER, t.beepPowerTone, "POTENCIA")
        }

        val hrRuleConfigured = t.hrAlertEnabled && t.hrMaxBpm > 0 && t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
        if (hrBpm != null && hrBpm > 0 && hrBpm > t.hrMaxBpm && canEmit(AlertMuteChannel.HR, hrRuleConfigured)) {
            activeCandidates += AlertCandidate(AlertMuteChannel.HR, t.beepHrTone, "FC")
        }

        if (activeCandidates.isEmpty()) return

        val chosenIdx = ((roundRobinCursor % activeCandidates.size) + activeCandidates.size) % activeCandidates.size
        val chosen = activeCandidates[chosenIdx]
        roundRobinCursor = (chosenIdx + 1) % activeCandidates.size

        emitBeep(chosen.tone, chosen.tag)
        lastBeepMs = now
    }

    private fun outPct(arc: Double?, minDeg: Double, maxDeg: Double, tolPct: Int): Boolean {
        if (arc == null || tolPct <= 0) return false
        val f = tolPct / 100.0
        return arc < minDeg * (1.0 - f) || arc > maxDeg * (1.0 + f)
    }

    private fun emitBeep(tone: AlertToneProfile, tag: String) {
        if (tone == AlertToneProfile.OFF || RideMuteSession.isSessionMuted()) return
        runCatching {
            val pattern = patternForTone(tone)
            if (pattern.isNotEmpty()) {
                karooSystem.dispatch(PlayBeepPattern(pattern))
            }
        }
        playToneGeneratorPreview(tone, tag)
    }

    private fun writeSession() {
        secondsSinceSession = 0
        val rec = recorder ?: return
        val emitter = fitEmitter ?: return
        FitFields.session(rec.lastActivitySummary)?.let { emitter.onNext(it) }
    }

    override fun startFit(emitter: Emitter<FitEffect>) {
        Timber.d("startFit")
        fitEmitter = emitter
        emitter.setCancellable {
            Timber.d("stopFit")
            if (fitEmitter === emitter) fitEmitter = null
        }
    }

    companion object {
        const val EXTENSION_ID = "dinamicas_v2"
        private const val HOLDER_RIDE = "ride"
        private const val SESSION_EVERY_S = 60
        private const val BEEP_COOLDOWN_MS = 1_500L

        fun patternForTone(tone: AlertToneProfile): List<PlayBeepPattern.Tone> = when (tone) {
            AlertToneProfile.OFF -> emptyList()
            AlertToneProfile.TONE_A -> listOf(
                PlayBeepPattern.Tone(2400, 110),
                PlayBeepPattern.Tone(0, 80),
                PlayBeepPattern.Tone(2400, 110),
            )
            AlertToneProfile.TONE_B -> listOf(
                PlayBeepPattern.Tone(1700, 100),
                PlayBeepPattern.Tone(2800, 160),
            )
            AlertToneProfile.TONE_C -> listOf(
                PlayBeepPattern.Tone(1100, 280),
            )
            AlertToneProfile.TONE_D -> listOf(
                PlayBeepPattern.Tone(3000, 90),
                PlayBeepPattern.Tone(0, 60),
                PlayBeepPattern.Tone(3000, 90),
                PlayBeepPattern.Tone(0, 60),
                PlayBeepPattern.Tone(3000, 90),
            )
            AlertToneProfile.TONE_E -> listOf(
                PlayBeepPattern.Tone(2100, 130),
                PlayBeepPattern.Tone(0, 110),
                PlayBeepPattern.Tone(1500, 130),
            )
            AlertToneProfile.TONE_F -> listOf(
                PlayBeepPattern.Tone(1400, 90),
                PlayBeepPattern.Tone(0, 55),
                PlayBeepPattern.Tone(2000, 90),
                PlayBeepPattern.Tone(0, 55),
                PlayBeepPattern.Tone(2600, 140),
            )
            AlertToneProfile.TONE_G -> listOf(
                PlayBeepPattern.Tone(2600, 100),
                PlayBeepPattern.Tone(0, 60),
                PlayBeepPattern.Tone(1600, 100),
                PlayBeepPattern.Tone(0, 60),
                PlayBeepPattern.Tone(2600, 150),
            )
            AlertToneProfile.TONE_H -> listOf(
                PlayBeepPattern.Tone(2600, 110),
                PlayBeepPattern.Tone(0, 70),
                PlayBeepPattern.Tone(1400, 180),
            )
            AlertToneProfile.TONE_I -> listOf(
                PlayBeepPattern.Tone(1900, 240),
                PlayBeepPattern.Tone(0, 90),
                PlayBeepPattern.Tone(2500, 80),
            )
            AlertToneProfile.TONE_J -> listOf(
                PlayBeepPattern.Tone(2900, 60),
                PlayBeepPattern.Tone(0, 45),
                PlayBeepPattern.Tone(2900, 60),
                PlayBeepPattern.Tone(0, 45),
                PlayBeepPattern.Tone(2900, 60),
                PlayBeepPattern.Tone(0, 45),
                PlayBeepPattern.Tone(2900, 60),
            )
        }

        fun playToneGeneratorPreview(tone: AlertToneProfile, tag: String = "PREVIEW") {
            if (tone == AlertToneProfile.OFF) return
            Thread {
                val streams = intArrayOf(AudioManager.STREAM_ALARM, AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING)
                var played = false
                for (stream in streams) {
                    val tg = runCatching { ToneGenerator(stream, 100) }.getOrNull() ?: continue
                    try {
                        when (tone) {
                            AlertToneProfile.OFF -> Unit
                            AlertToneProfile.TONE_A -> {
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
                                Thread.sleep(160)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
                                Thread.sleep(140)
                            }
                            AlertToneProfile.TONE_B -> {
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 95)
                                Thread.sleep(135)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
                                Thread.sleep(180)
                            }
                            AlertToneProfile.TONE_C -> {
                                tg.startTone(ToneGenerator.TONE_SUP_ERROR, 260)
                                Thread.sleep(280)
                            }
                            AlertToneProfile.TONE_D -> {
                                repeat(3) {
                                    tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
                                    Thread.sleep(145)
                                }
                            }
                            AlertToneProfile.TONE_E -> {
                                tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 130)
                                Thread.sleep(160)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
                                Thread.sleep(140)
                            }
                            AlertToneProfile.TONE_F -> {
                                tg.startTone(ToneGenerator.TONE_PROP_PROMPT, 95)
                                Thread.sleep(140)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 165)
                                Thread.sleep(185)
                            }
                            AlertToneProfile.TONE_G -> {
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 100)
                                Thread.sleep(145)
                                tg.startTone(ToneGenerator.TONE_PROP_PROMPT, 100)
                                Thread.sleep(145)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 150)
                                Thread.sleep(175)
                            }
                            AlertToneProfile.TONE_H -> {
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
                                Thread.sleep(155)
                                tg.startTone(ToneGenerator.TONE_SUP_ERROR, 180)
                                Thread.sleep(210)
                            }
                            AlertToneProfile.TONE_I -> {
                                tg.startTone(ToneGenerator.TONE_SUP_ERROR, 220)
                                Thread.sleep(280)
                                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
                                Thread.sleep(125)
                            }
                            AlertToneProfile.TONE_J -> {
                                repeat(4) {
                                    tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 65)
                                    Thread.sleep(105)
                                }
                            }
                        }
                        played = true
                        break
                    } catch (e: Throwable) {
                        Timber.w(e, "Error reproduciendo pitido %s (%s) en stream %d", tag, tone.name, stream)
                    } finally {
                        runCatching { tg.release() }
                    }
                }
                if (!played) {
                    Timber.w("No se pudo reproducir el tono %s (%s)", tag, tone.name)
                }
            }.start()
        }
    }
}