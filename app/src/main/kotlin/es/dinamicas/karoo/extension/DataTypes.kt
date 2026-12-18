package es.dinamicas.karoo.extension

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.widget.RemoteViews
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.SegmentSummary
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.render.DynamicsPainter
import es.dinamicas.karoo.render.FieldKind
import es.dinamicas.karoo.v2.R
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val ACTION_CYCLE_ROTARY_PAGE = "es.dinamicas.karoo.action.CYCLE_ROTARY_PAGE"

/** Campo numérico: un único valor que el Karoo pinta con su estilo. */
class NumericDynamicsType(
    private val context: Context,
    extension: String,
    typeId: String,
    private val value: (LiveState) -> Double?,
) : DataTypeImpl(extension, typeId) {

    override fun startStream(emitter: Emitter<StreamState>) {
        val holder = "stream-$typeId-${UUID.randomUUID()}"
        AntController.acquire(context, holder)
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        scope.launch {
            AntController.live.collect { st ->
                val v = value(st)
                val out = when {
                    v != null && !v.isNaN() -> StreamState.Streaming(DataPoint(dataTypeId, mapOf(DataType.Field.SINGLE to v)))
                    st.status == AntLinkStatus.TRACKING -> StreamState.NotAvailable
                    else -> StreamState.Searching
                }
                emitter.onNext(out)
            }
        }
        emitter.setCancellable {
            scope.cancel()
            AntController.release(holder)
        }
    }
}

/** Campo gráfico: el gráfico se dibuja en un mapa de bits y se envía al Karoo. */
class GraphicDynamicsType(
    extension: String,
    typeId: String,
    private val kind: FieldKind,
) : DataTypeImpl(extension, typeId) {

    private class SampleCache {
        var lastValidSnap: Snapshot? = null
        var lastValidMs: Long = 0L

        fun stabilize(state: LiveState, nowMs: Long): LiveState {
            if (state.status != AntLinkStatus.TRACKING) {
                lastValidSnap = null
                return state
            }
            val cur = state.now
            val prev = lastValidSnap
            val withinGrace = prev != null && (nowMs - lastValidMs) <= 2_500L

            val merged = if (withinGrace && prev != null) {
                Snapshot(
                    timeMs = cur.timeMs,
                    powerW = cur.powerW ?: prev.powerW,
                    cadenceRpm = cur.cadenceRpm ?: prev.cadenceRpm,
                    balanceRightPct = cur.balanceRightPct ?: prev.balanceRightPct,
                    position = cur.position ?: prev.position,
                    pcoLeftMm = cur.pcoLeftMm ?: prev.pcoLeftMm,
                    pcoRightMm = cur.pcoRightMm ?: prev.pcoRightMm,
                    ppLeft = cur.ppLeft ?: prev.ppLeft,
                    pppLeft = cur.pppLeft ?: prev.pppLeft,
                    ppRight = cur.ppRight ?: prev.ppRight,
                    pppRight = cur.pppRight ?: prev.pppRight,
                )
            } else {
                cur
            }

            if (cur.pcoLeftMm != null || cur.pcoRightMm != null || cur.ppLeft != null || cur.ppRight != null || cur.powerW != null) {
                lastValidSnap = merged
                lastValidMs = nowMs
            }

            return if (merged === cur) state else state.copy(now = merged)
        }
    }

    private fun stateSignature(
        state: LiveState,
        pageIdx: Int,
        night: Boolean,
        w: Int,
        h: Int,
        topStripSig: String,
        botStripSig: String,
        hrAlertEnabled: Boolean,
        hrMaxBpm: Int,
    ): String {
        val n = state.now
        val r = state.ride
        val nm = state.nativeMetrics
        return buildString {
            append(w).append('x').append(h).append('|')
            append(night).append('|')
            append(pageIdx).append('|')
            append(topStripSig).append('|')
            append(botStripSig).append('|')
            append(hrAlertEnabled).append(':').append(hrMaxBpm).append('|')
            append(state.status).append('|')
            append(n.powerW).append('|')
            append(n.cadenceRpm).append('|')
            append(n.balanceRightPct).append('|')
            append(n.position).append('|')
            append(n.pcoLeftMm).append('|')
            append(n.pcoRightMm).append('|')
            append(n.ppLeft?.start?.roundToInt()).append(':').append(n.ppLeft?.end?.roundToInt()).append('|')
            append(n.ppRight?.start?.roundToInt()).append(':').append(n.ppRight?.end?.roundToInt()).append('|')
            append(n.pppLeft?.start?.roundToInt()).append(':').append(n.pppLeft?.end?.roundToInt()).append('|')
            append(n.pppRight?.start?.roundToInt()).append(':').append(n.pppRight?.end?.roundToInt()).append('|')
            append(r?.seatedS).append(':').append(r?.standingS).append(':').append(r?.standCount).append('|')
            append(r?.ppLeft?.arc?.roundToInt()).append(':').append(r?.ppRight?.arc?.roundToInt()).append('|')
            append(r?.pppLeft?.arc?.roundToInt()).append(':').append(r?.pppRight?.arc?.roundToInt()).append('|')
            append(r?.pcoLeft?.roundToInt()).append(':').append(r?.pcoRight?.roundToInt()).append('|')
            append(nm.speedKmh?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.avgSpeedKmh?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.distanceKm?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.elevationGainM?.roundToInt()).append(':')
            append(nm.temperatureC?.roundToInt()).append(':')
            append(nm.heartRateBpm).append(':')
            append(nm.gradePct?.let { (it * 10.0).roundToInt() })
        }
    }

    private fun buildRotateIntent(context: Context, direction: Int): PendingIntent {
        val dirKey = if (direction < 0) "prev" else "next"
        val intent = Intent(context, CycleRotaryPageReceiver::class.java).apply {
            action = ACTION_CYCLE_ROTARY_PAGE
            data = Uri.parse("karoo://rotate/$typeId/$dirKey")
            putExtra(EXTRA_ROTATE_DIR, direction)
        }
        val reqCode = typeId.hashCode() * 31 + direction
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val holder = "view-$typeId-${UUID.randomUUID()}"
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val renderMutex = Mutex()
        val cache = SampleCache()
        var latestState: LiveState = if (config.preview) PREVIEW else AntController.live.value
        var lastRenderedSig: String? = null

        val isRotaryInteractive = (kind == FieldKind.ROTARY)
        val prevIntent = if (isRotaryInteractive) buildRotateIntent(context, -1) else null
        val nextIntent = if (isRotaryInteractive) buildRotateIntent(context, 1) else null

        suspend fun render(rawState: LiveState, force: Boolean = false) {
            renderMutex.withLock {
                latestState = rawState
                val nowMs = System.currentTimeMillis()
                val stableState = if (config.preview) rawState else cache.stabilize(rawState, nowMs)
                val density = context.resources.displayMetrics.scaledDensity
                val textPx = config.textSize * density
                val (w, h) = config.viewSize
                val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val prefs = Prefs(context)
                val cfg = prefs.phaseDisplayConfig()
                val targetPageIndex = if (cfg.pageRotationMode == PageRotationMode.AUTO_LOOP) {
                    (nowMs / (max(2, cfg.pageAutoLoopSeconds) * 1000L)).toInt()
                } else {
                    cfg.manualPageIndex
                }
                val (_, pageIdx) = DynamicsPainter.resolveActivePageAtIndex(cfg, targetPageIndex)
                val topStripSig = cfg.topStripMetrics.joinToString(",") { it.name }
                val botStripSig = cfg.bottomStripMetrics.joinToString(",") { it.name }
                val sig = stateSignature(
                    state = stableState,
                    pageIdx = pageIdx,
                    night = night,
                    w = w,
                    h = h,
                    topStripSig = topStripSig,
                    botStripSig = botStripSig,
                    hrAlertEnabled = cfg.hrAlertEnabled,
                    hrMaxBpm = cfg.hrMaxBpm,
                )

                if (!force && sig == lastRenderedSig) return

                runCatching {
                    val bmp = DynamicsPainter.renderField(
                        kind = kind,
                        state = stableState,
                        widthPx = w,
                        heightPx = h,
                        textPx = textPx,
                        night = night,
                        phaseConfig = cfg,
                        thresholds = prefs.warningThresholds(),
                        activePageIndex = pageIdx,
                    )
                    val rv = RemoteViews(context.packageName, R.layout.field_image)
                    rv.setImageViewBitmap(R.id.field_image, bmp)
                    if (isRotaryInteractive && prevIntent != null && nextIntent != null) {
                        rv.setOnClickPendingIntent(R.id.left_tap_zone, prevIntent)
                        rv.setOnClickPendingIntent(R.id.right_tap_zone, nextIntent)
                    }
                    emitter.updateView(rv)
                    lastRenderedSig = sig
                }.onFailure { Timber.w(it, "No se pudo dibujar el campo %s", typeId) }
            }
        }

        if (config.preview) {
            scope.launch {
                render(PREVIEW, force = true)
                while (true) {
                    delay(1000L)
                    render(PREVIEW, force = false)
                }
            }
        } else {
            AntController.acquire(context, holder)
            scope.launch {
                AntController.live.collect { render(it, force = false) }
            }
            if (isRotaryInteractive) {
                scope.launch {
                    var lastLoopBucket = -1L
                    while (true) {
                        delay(400L)
                        val cfg = Prefs(context).phaseDisplayConfig()
                        val nowMs = System.currentTimeMillis()
                        val autoPageBucket = if (cfg.pageRotationMode == PageRotationMode.AUTO_LOOP) {
                            nowMs / (max(2, cfg.pageAutoLoopSeconds) * 1000L)
                        } else {
                            -1L
                        }
                        if (autoPageBucket != lastLoopBucket) {
                            lastLoopBucket = autoPageBucket
                            render(latestState, force = true)
                        } else {
                            render(latestState, force = false)
                        }
                    }
                }
            }
        }

        emitter.setCancellable {
            scope.cancel()
            if (!config.preview) AntController.release(holder)
        }
    }

    companion object {
        val PREVIEW: LiveState by lazy {
            val s = Snapshot(
                timeMs = 0L, powerW = 235, cadenceRpm = 88, balanceRightPct = 51, position = RiderPosition.SEATED,
                pcoLeftMm = -2, pcoRightMm = 9,
                ppLeft = Angles(354.0, 205.0), pppLeft = Angles(52.0, 78.0),
                ppRight = Angles(352.0, 208.0), pppRight = Angles(55.0, 80.0),
            )
            LiveState(
                status = AntLinkStatus.TRACKING, now = s, avg3 = s, avg10 = s,
                ride = SegmentSummary(recordedS = 3600, pedalingS = 3400, seatedS = 3100, standingS = 300, standCount = 9),
            )
        }
    }
}

/** Todos los campos que ofrece KAROO BIOMECH (deben coincidir con res/xml/extension_info.xml). */
fun dinamicasTypes(context: Context, extension: String): List<DataTypeImpl> {
    fun num(id: String, f: (LiveState) -> Double?) = NumericDynamicsType(context, extension, id, f)
    return listOf(
        GraphicDynamicsType(extension, "ciclo-dinamico", FieldKind.PHASE),
        GraphicDynamicsType(extension, "fase-potencia", FieldKind.PHASE),
        GraphicDynamicsType(extension, "rotacion-dinamica", FieldKind.ROTARY),
        GraphicDynamicsType(extension, "pco", FieldKind.PCO),
        GraphicDynamicsType(extension, "posicion", FieldKind.POSITION),
        num("fp-izq") { it.avg3?.ppLeft?.arc },
        num("fp-der") { it.avg3?.ppRight?.arc },
        num("fpp-izq") { it.avg3?.pppLeft?.arc },
        num("fpp-der") { it.avg3?.pppRight?.arc },
        num("pco-izq") { it.avg3?.pcoLeftMm?.toDouble() },
        num("pco-der") { it.avg3?.pcoRightMm?.toDouble() },
        num("pct-de-pie") { it.ride?.standingPct },
        num("veces-de-pie") { it.ride?.standCount?.toDouble() },
    )
}