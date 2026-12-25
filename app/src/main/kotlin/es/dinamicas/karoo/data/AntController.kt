package es.dinamicas.karoo.data

import android.content.Context
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.DynamicsAntChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class NativeRideMetrics(
    val speedKmh: Double? = null,
    val avgSpeedKmh: Double? = null,
    val distanceKm: Double? = null,
    val elevationGainM: Double? = null,
    val temperatureC: Double? = null,
    val heartRateBpm: Int? = null,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val gradePct: Double? = null,
    val avgPowerW: Int? = null,
    val maxPowerW: Int? = null,
    val normalizedPowerW: Int? = null,
    val avgCadenceRpm: Int? = null,
    val maxCadenceRpm: Int? = null,
    val minCadenceRpm: Int? = null,
    val seatedTimeS: Int? = null,
    val standingTimeS: Int? = null,
)

/** Estado en vivo que leen los campos de datos: lectura instantánea, medias y resumen de la actividad. */
data class LiveState(
    val status: AntLinkStatus = AntLinkStatus.STOPPED,
    val now: Snapshot = Snapshot.EMPTY,
    val avg3: Snapshot? = null,
    val avg10: Snapshot? = null,
    val ride: SegmentSummary? = null,
    val lap: SegmentSummary? = null,
    val nativeMetrics: NativeRideMetrics = NativeRideMetrics(),
)

/**
 * Abre el canal ANT+ solo mientras alguien lo necesita (una ruta en curso o un campo en pantalla) y
 * publica una vez por segundo el estado en vivo. Cuando nadie lo usa, lo cierra tras un margen para no
 * gastar batería.
 */
object AntController {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val holders = mutableSetOf<String>()
    private var channel: DynamicsAntChannel? = null
    private var ticker: Job? = null
    private var pendingStop: Job? = null
    private lateinit var appContext: Context

    @Volatile
    var lastDetectedDeviceNumber: Int = 0
        private set

    @Volatile
    private var latestNative = NativeRideMetrics()

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private val window3 = RollingWindow(3)
    private val window10 = RollingWindow(10)

    private var powerSamplesSum = 0.0
    private var powerSamplesCount = 0
    private var computedMaxPowerW: Int? = null
    private val rolling30sPower = ArrayDeque<Int>(30)
    private var fourthPowerSum = 0.0
    private var fourthPowerCount = 0

    private var cadenceSamplesSum = 0L
    private var cadenceSamplesCount = 0
    private var computedMinCadenceRpm: Int? = null
    private var computedMaxCadenceRpm: Int? = null

    private var hrSamplesSum = 0L
    private var hrSamplesCount = 0
    private var computedMaxHrBpm: Int? = null

    /** Proveedor del resumen de la actividad en curso (lo registra la extensión). */
    @Volatile var rideSummaryProvider: (() -> Pair<SegmentSummary?, SegmentSummary?>)? = null

    @Synchronized
    fun acquire(context: Context, holder: String) {
        appContext = context.applicationContext
        holders.add(holder)
        pendingStop?.cancel()
        pendingStop = null
        if (channel == null) startChannel()
    }

    @Synchronized
    fun release(holder: String) {
        holders.remove(holder)
        if (holders.isEmpty() && channel != null && pendingStop == null) {
            pendingStop = scope.launch {
                delay(STOP_GRACE_MS)
                synchronized(this@AntController) {
                    if (holders.isEmpty()) stopChannel()
                    pendingStop = null
                }
            }
        }
    }

    /** Borra el último ID recordado de la sesión sin tocar el canal ANT+ activo. */
    fun clearDetectedDevice() {
        lastDetectedDeviceNumber = 0
    }

    /** Reinicia el canal (por ejemplo, tras elegir otro medidor en los ajustes). */
    @Synchronized
    fun restart(context: Context) {
        appContext = context.applicationContext
        pendingStop?.cancel()
        pendingStop = null
        if (channel != null) {
            stopChannel()
            startChannel()
        } else if (holders.isNotEmpty()) {
            startChannel()
        }
    }

    /** Permite actualizar lecturas nativas desde la extensión cuando haya stream disponible. */
    fun updateNativeMetrics(transform: (NativeRideMetrics) -> NativeRideMetrics) {
        val updated = transform(latestNative)
        latestNative = updated
        updated.heartRateBpm?.takeIf { it > 0 }?.let { hr ->
            computedMaxHrBpm = computedMaxHrBpm?.let { max(it, hr) } ?: hr
        }
    }

    private fun resetPowerStats() {
        powerSamplesSum = 0.0
        powerSamplesCount = 0
        computedMaxPowerW = null
        rolling30sPower.clear()
        fourthPowerSum = 0.0
        fourthPowerCount = 0

        cadenceSamplesSum = 0L
        cadenceSamplesCount = 0
        computedMinCadenceRpm = null
        computedMaxCadenceRpm = null

        hrSamplesSum = 0L
        hrSamplesCount = 0
        computedMaxHrBpm = null
    }

    private fun recordPowerSample(powerW: Int?) {
        val p = powerW?.coerceAtLeast(0) ?: return
        powerSamplesSum += p.toDouble()
        powerSamplesCount += 1
        if (p > 0) {
            computedMaxPowerW = computedMaxPowerW?.let { max(it, p) } ?: p
        }

        if (rolling30sPower.size == 30) {
            rolling30sPower.removeFirst()
        }
        rolling30sPower.addLast(p)

        val avg30 = rolling30sPower.average()
        fourthPowerSum += avg30.pow(4.0)
        fourthPowerCount += 1
    }

    private fun recordCadenceSample(cadenceRpm: Int?) {
        val c = cadenceRpm ?: return
        if (c > 0) {
            cadenceSamplesSum += c.toLong()
            cadenceSamplesCount += 1
            computedMinCadenceRpm = computedMinCadenceRpm?.let { min(it, c) } ?: c
            computedMaxCadenceRpm = computedMaxCadenceRpm?.let { max(it, c) } ?: c
        }
    }

    private fun recordHrSample(hrBpm: Int?) {
        val hr = hrBpm ?: return
        if (hr > 0) {
            hrSamplesSum += hr.toLong()
            hrSamplesCount += 1
            computedMaxHrBpm = computedMaxHrBpm?.let { max(it, hr) } ?: hr
        }
    }

    private fun startChannel() {
        val prefs = Prefs(appContext)
        DynamicsHub.reset()
        window3.clear()
        window10.clear()
        resetPowerStats()
        latestNative = NativeRideMetrics()

        val ch = DynamicsAntChannel(
            context = appContext,
            deviceNumber = prefs.deviceNumber,
            onPayload = { DynamicsHub.onPayload(it) },
            onStatus = { s ->
                DynamicsHub.status = s
                _live.value = _live.value.copy(status = s)
            },
            onDeviceFound = { dn ->
                if (dn != 0) lastDetectedDeviceNumber = dn
                Timber.i("ANT: medidor detectado nº %d (selección manual)", dn)
            },
        )
        channel = ch
        ch.start()
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(1_000L - (System.currentTimeMillis() % 1_000L))
            }
        }
    }

    private fun stopChannel() {
        ticker?.cancel()
        ticker = null
        channel?.stop()
        channel = null
        DynamicsHub.status = AntLinkStatus.STOPPED
        _live.value = LiveState(status = AntLinkStatus.STOPPED)
    }

    private fun tick() {
        val snap = DynamicsHub.snapshot()
        window3.add(snap)
        window10.add(snap)
        recordPowerSample(snap.powerW)
        recordCadenceSample(snap.cadenceRpm)
        recordHrSample(latestNative.heartRateBpm)

        val (ride, lap) = rideSummaryProvider?.invoke() ?: (null to null)
        val computedAvgPower = if (powerSamplesCount > 0) (powerSamplesSum / powerSamplesCount).roundToInt() else null
        val computedNormPower = if (fourthPowerCount > 0) (fourthPowerSum / fourthPowerCount).pow(0.25).roundToInt() else null
        val computedAvgCadence = if (cadenceSamplesCount > 0) (cadenceSamplesSum.toDouble() / cadenceSamplesCount).roundToInt() else null
        val computedAvgHr = if (hrSamplesCount > 0) (hrSamplesSum.toDouble() / hrSamplesCount).roundToInt() else null

        val enrichedNative = latestNative.copy(
            avgHeartRateBpm = latestNative.avgHeartRateBpm ?: computedAvgHr,
            maxHeartRateBpm = latestNative.maxHeartRateBpm ?: computedMaxHrBpm,
            avgPowerW = latestNative.avgPowerW ?: computedAvgPower,
            maxPowerW = latestNative.maxPowerW ?: computedMaxPowerW,
            normalizedPowerW = latestNative.normalizedPowerW ?: computedNormPower,
            avgCadenceRpm = latestNative.avgCadenceRpm ?: computedAvgCadence,
            maxCadenceRpm = latestNative.maxCadenceRpm ?: computedMaxCadenceRpm,
            minCadenceRpm = latestNative.minCadenceRpm ?: computedMinCadenceRpm,
            seatedTimeS = latestNative.seatedTimeS ?: ride?.seatedS,
            standingTimeS = latestNative.standingTimeS ?: ride?.standingS,
        )

        _live.value = LiveState(
            status = DynamicsHub.status,
            now = snap,
            avg3 = window3.average(),
            avg10 = window10.average(),
            ride = ride,
            lap = lap,
            nativeMetrics = enrichedNative,
        )
    }

    private const val STOP_GRACE_MS = 30_000L
}