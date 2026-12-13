package es.dinamicas.karoo.extension

import android.media.AudioManager
import android.media.ToneGenerator
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.DynamicsHub
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideRecorder
import es.dinamicas.karoo.data.RideStore
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.data.WarningThresholds
import es.dinamicas.karoo.v2.BuildConfig
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.extension.KarooExtension
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.models.FitEffect
import io.hammerhead.karooext.models.Lap
import io.hammerhead.karooext.models.RideState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

/** Servicio principal de Caru Biomech para Hammerhead Karoo. */
class DinamicasExtension : KarooExtension(EXTENSION_ID, BuildConfig.VERSION_NAME) {

    private lateinit var karooSystem: KarooSystemService
    private lateinit var prefs: Prefs
    private lateinit var store: RideStore

    private val rideDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val rideScope = CoroutineScope(rideDispatcher + SupervisorJob())

    private var recorder: RideRecorder? = null
    private var recording = false
    private var ticker: Job? = null
    private var holdsAnt = false
    @Volatile private var fitEmitter: Emitter<FitEffect>? = null
    private var lastPosition: RiderPosition? = null
    private var secondsSinceSession = 0
    private var lastBeepMs = 0L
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
        karooSystem.connect { connected -> Timber.i("Caru Biomech conectado a Karoo: %b", connected) }
        consumers += karooSystem.addConsumer { state: RideState -> rideScope.launch { onRideState(state) } }
        consumers += karooSystem.addConsumer { lap: Lap -> rideScope.launch { onLap(lap) } }
    }

    override fun onDestroy() {
        consumers.forEach { runCatching { karooSystem.removeConsumer(it) } }
        consumers.clear()
        ticker?.cancel()
        ticker = null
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
                startTicker()
            }
            is RideState.Paused -> {
                recording = false
                ticker?.cancel()
                ticker = null
                ensureRecorder()
                holdAnt()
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
                dropAnt()
            }
        }
    }

    private fun onLap(lap: Lap) {
        if (recorder == null) return
        Timber.d("Vuelta %d", lap.number)
        recorder?.newLap()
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
        evaluateThresholdBeep(snap, prefs.warningThresholds())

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

    private fun evaluateThresholdBeep(snap: Snapshot, t: WarningThresholds) {
        val now = System.currentTimeMillis()
        if (now - lastBeepMs < BEEP_COOLDOWN_MS) return

        val pcoOut = (t.pcoLeftMaxMm > 0 && snap.pcoLeftMm != null && abs(snap.pcoLeftMm.toDouble()) > t.pcoLeftMaxMm) ||
            (t.pcoRightMaxMm > 0 && snap.pcoRightMm != null && abs(snap.pcoRightMm.toDouble()) > t.pcoRightMaxMm)
        if (pcoOut && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF) {
            emitBeep(t.beepPcoTone, "PCO")
            lastBeepMs = now
            return
        }

        val balOut = t.balanceMaxImbalancePct > 0 && snap.balanceRightPct != null &&
            (abs(snap.balanceRightPct - 50) * 2) > t.balanceMaxImbalancePct
        if (balOut && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF) {
            emitBeep(t.beepBalanceTone, "BALANCE")
            lastBeepMs = now
            return
        }

        val ppOut = t.beepArcPpEnabled && (
            outPct(snap.ppLeft?.arc, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppLeftTolerancePct) ||
                outPct(snap.ppRight?.arc, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, t.ppRightTolerancePct)
            )
        val pppOut = t.beepArcPppEnabled && (
            outPct(snap.pppLeft?.arc, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppLeftTolerancePct) ||
                outPct(snap.pppRight?.arc, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, t.pppRightTolerancePct)
            )
        if ((ppOut || pppOut) && t.beepArcTone != AlertToneProfile.OFF) {
            emitBeep(t.beepArcTone, "ARCO")
            lastBeepMs = now
            return
        }

        val cad = snap.cadenceRpm
        val cadOut = cad != null && cad > 0 && (
            (t.cadenceMinRpm > 0 && cad < t.cadenceMinRpm) ||
                (t.cadenceMaxRpm > 0 && cad > t.cadenceMaxRpm)
            )
        if (cadOut && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF) {
            emitBeep(t.beepCadenceTone, "CADENCIA")
            lastBeepMs = now
        }
    }

    private fun outPct(arc: Double?, minDeg: Double, maxDeg: Double, tolPct: Int): Boolean {
        if (arc == null || tolPct <= 0) return false
        val f = tolPct / 100.0
        return arc < minDeg * (1.0 - f) || arc > maxDeg * (1.0 + f)
    }

    private fun emitBeep(tone: AlertToneProfile, tag: String) {
        if (tone == AlertToneProfile.OFF) return
        rideScope.launch(Dispatchers.Default) {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                try {
                    when (tone) {
                        AlertToneProfile.OFF -> Unit
                        AlertToneProfile.TONE_A -> {
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                            delay(140)
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                            delay(120)
                        }
                        AlertToneProfile.TONE_B -> {
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                            delay(120)
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 130)
                            delay(150)
                        }
                        AlertToneProfile.TONE_C -> {
                            tg.startTone(ToneGenerator.TONE_SUP_ERROR, 220)
                            delay(240)
                        }
                        AlertToneProfile.TONE_D -> {
                            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 120)
                            delay(140)
                        }
                    }
                } finally {
                    tg.release()
                }
            }.onFailure { Timber.w(it, "Error reproduciendo pitido %s (%s)", tag, tone.name) }
        }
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
        private const val BEEP_COOLDOWN_MS = 4_000L
    }
}