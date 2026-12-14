package es.dinamicas.karoo.data

import android.content.Context
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.DynamicsAntChannel
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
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
import kotlin.math.round

data class NativeRideMetrics(
    val speedKmh: Double? = null,
    val avgSpeedKmh: Double? = null,
    val distanceKm: Double? = null,
    val elevationGainM: Double? = null,
    val temperatureC: Double? = null,
    val heartRateBpm: Int? = null,
    val gradePct: Double? = null,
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
    private var karooSystem: KarooSystemService? = null
    private val nativeConsumerIds = mutableListOf<String>()
    private lateinit var appContext: Context

    @Volatile
    private var latestNative = NativeRideMetrics()

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private val window3 = RollingWindow(3)
    private val window10 = RollingWindow(10)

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

    /** Reinicia el canal (por ejemplo, tras elegir otro medidor en los ajustes). */
    @Synchronized
    fun restart(context: Context) {
        appContext = context.applicationContext
        if (channel != null) {
            stopChannel()
            startChannel()
        }
    }

    private fun startKarooNativeStreams() {
        stopKarooNativeStreams()
        val ks = KarooSystemService(appContext)
        karooSystem = ks
        ks.connect { connected ->
            if (!connected) return@connect
        }

        fun addMetricConsumer(
            dataTypeId: String,
            apply: (NativeRideMetrics, Double) -> NativeRideMetrics,
        ) {
            runCatching {
                val id = ks.addConsumer(OnStreamState.StartStreaming(dataTypeId)) { event: OnStreamState ->
                    val streaming = event.state as? StreamState.Streaming ?: return@addConsumer
                    val raw = streaming.dataPoint.values[DataType.Field.SINGLE]
                    if (raw != null && raw.isFinite()) {
                        latestNative = apply(latestNative, raw)
                    }
                }
                nativeConsumerIds += id
            }.onFailure { Timber.d(it, "No se pudo suscribir a %s", dataTypeId) }
        }

        addMetricConsumer(DataType.Type.SPEED) { cur, v ->
            val kmh = if (v in 0.0..80.0) v * 3.6 else v
            cur.copy(speedKmh = kmh)
        }
        addMetricConsumer(DataType.Type.AVERAGE_SPEED) { cur, v ->
            val kmh = if (v in 0.0..80.0) v * 3.6 else v
            cur.copy(avgSpeedKmh = kmh)
        }
        addMetricConsumer(DataType.Type.DISTANCE) { cur, v ->
            val km = if (v >= 250.0) v / 1000.0 else v
            cur.copy(distanceKm = km)
        }
        addMetricConsumer(DataType.Type.ELEVATION_GAIN) { cur, v ->
            cur.copy(elevationGainM = v)
        }
        addMetricConsumer(DataType.Type.TEMPERATURE) { cur, v ->
            cur.copy(temperatureC = v)
        }
        addMetricConsumer(DataType.Type.HEART_RATE) { cur, v ->
            cur.copy(heartRateBpm = round(v).toInt())
        }
        addMetricConsumer(DataType.Type.ELEVATION_GRADE) { cur, v ->
            cur.copy(gradePct = v)
        }
    }

    private fun stopKarooNativeStreams() {
        val ks = karooSystem
        nativeConsumerIds.forEach { id ->
            runCatching { ks?.removeConsumer(id) }
        }
        nativeConsumerIds.clear()
        runCatching { ks?.disconnect() }
        karooSystem = null
    }

    private fun startChannel() {
        val prefs = Prefs(appContext)
        DynamicsHub.reset()
        window3.clear()
        window10.clear()
        latestNative = NativeRideMetrics()
        startKarooNativeStreams()

        val ch = DynamicsAntChannel(
            context = appContext,
            deviceNumber = prefs.deviceNumber,
            onPayload = { DynamicsHub.onPayload(it) },
            onStatus = { s ->
                DynamicsHub.status = s
                _live.value = _live.value.copy(status = s)
            },
            onDeviceFound = { dn ->
                Timber.i("ANT: medidor encontrado nº %d", dn)
                if (prefs.deviceNumber == 0) {
                    prefs.deviceNumber = dn
                    prefs.deviceAutoLearned = true
                }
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
        stopKarooNativeStreams()
        channel?.stop()
        channel = null
        DynamicsHub.status = AntLinkStatus.STOPPED
        _live.value = LiveState(status = AntLinkStatus.STOPPED)
    }

    private fun tick() {
        val snap = DynamicsHub.snapshot()
        window3.add(snap)
        window10.add(snap)
        val (ride, lap) = rideSummaryProvider?.invoke() ?: (null to null)
        _live.value = LiveState(
            status = DynamicsHub.status,
            now = snap,
            avg3 = window3.average(),
            avg10 = window10.average(),
            ride = ride,
            lap = lap,
            nativeMetrics = latestNative,
        )
    }

    private const val STOP_GRACE_MS = 30_000L
}