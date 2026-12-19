package es.dinamicas.karoo.extension

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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
import io.hammerhead.karooext.internal.ViewEmitter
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
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val ACTION_CYCLE_ROTARY_PAGE = "es.dinamicas.karoo.action.CYCLE_ROTARY_PAGE"
const val EXTRA_ROTATE_DIR = "rotate_dir"

/** Receptor para avanzar o retroceder página al tocar el campo en el Karoo. */
class CycleRotaryPageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CYCLE_ROTARY_PAGE) return
        val dir = intent.getIntExtra(EXTRA_ROTATE_DIR, 1)
        val prefs = Prefs(context)
        val totalPages = prefs.enabledDynamicFields.size.coerceAtLeast(1)
        if (totalPages <= 1) return
        if (dir < 0) {
            prefs.retreatManualPage(totalPages)
        } else {
            prefs.advanceManualPage(totalPages)
        }
        Timber.d("Página por toque: %d/%d", prefs.manualPageIndex + 1, totalPages)
    }
}

data class MetricText(
    val header: String,
    val value: String,
    val unit: String = "",
    val compactRange: Boolean = false,
)

/** Campo individual 1x1 dibujado con unidad explícita y auto-ajuste para rangos sin espacios. */
class SingleMetricDynamicsType(
    extension: String,
    typeId: String,
    private val headerHint: String,
    private val formatter: (LiveState) -> MetricText?,
) : DataTypeImpl(extension, typeId) {

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val holder = "metric-$typeId-${UUID.randomUUID()}"
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val mutex = Mutex()
        var lastSig: String? = null

        suspend fun render(state: LiveState, force: Boolean = false) {
            mutex.withLock {
                val (w, h) = config.viewSize
                if (w <= 8 || h <= 8) return
                val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val metric = formatter(state)
                val sig = "$w|$h|$night|${state.status}|${metric?.header}|${metric?.value}|${metric?.unit}"
                if (!force && sig == lastSig) return

                val bmp = drawMetricBitmap(
                    widthPx = w,
                    heightPx = h,
                    night = night,
                    status = state.status,
                    metric = metric,
                )
                val rv = RemoteViews(context.packageName, R.layout.field_image)
                rv.setImageViewBitmap(R.id.field_image, bmp)
                emitter.updateView(rv)
                lastSig = sig
            }
        }

        if (config.preview) {
            scope.launch {
                render(GraphicDynamicsType.PREVIEW, force = true)
                while (true) {
                    delay(1_000L)
                    render(GraphicDynamicsType.PREVIEW, force = false)
                }
            }
        } else {
            AntController.acquire(context, holder)
            scope.launch {
                AntController.live.collect { render(it, force = false) }
            }
        }

        emitter.setCancellable {
            scope.cancel()
            if (!config.preview) AntController.release(holder)
        }
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, preferred: Float, minSize: Float): Float {
        if (maxWidth <= 4f) return minSize
        var size = preferred
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.5f
            paint.textSize = size
        }
        return size
    }

    private fun drawMetricBitmap(
        widthPx: Int,
        heightPx: Int,
        night: Boolean,
        status: AntLinkStatus,
        metric: MetricText?,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = if (night) Color.rgb(14, 18, 24) else Color.rgb(240, 244, 248)
        val fg = if (night) Color.rgb(242, 246, 250) else Color.rgb(18, 24, 32)
        val muted = if (night) Color.rgb(154, 168, 186) else Color.rgb(92, 106, 124)
        canvas.drawColor(bg)

        val padX = widthPx * 0.06f
        val padY = heightPx * 0.08f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val headerText = metric?.header ?: headerHint
        val headerSize = fitTextSize(headerPaint, headerText, widthPx - padX * 2f, heightPx * 0.20f, heightPx * 0.11f)
        headerPaint.textSize = headerSize
        canvas.drawText(headerText, padX, padY + headerSize * 0.85f, headerPaint)

        if (metric == null) {
            val statusText = when (status) {
                AntLinkStatus.TRACKING -> "—"
                AntLinkStatus.SEARCHING, AntLinkStatus.STARTING -> "Buscando"
                else -> "Inactivo"
            }
            val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = muted
                typeface = Typeface.DEFAULT
                textAlign = Paint.Align.CENTER
            }
            val maxStatusW = max(12f, widthPx - padX * 2f)
            val statusSize = fitTextSize(statusPaint, statusText, maxStatusW, heightPx * 0.24f, heightPx * 0.14f)
            statusPaint.textSize = statusSize
            val centerY = heightPx * 0.64f + statusSize * 0.35f
            canvas.drawText(statusText, widthPx * 0.5f, centerY, statusPaint)
            return bmp
        }

        val valueStr = metric.value
        val unitStr = metric.unit

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }

        val unitSize = if (unitStr.isNotEmpty()) heightPx * 0.24f else 0f
        unitPaint.textSize = unitSize
        val unitGap = if (unitStr.isNotEmpty()) widthPx * 0.03f else 0f
        val unitWidth = if (unitStr.isNotEmpty()) unitPaint.measureText(unitStr) + unitGap else 0f

        val maxValueWidth = max(12f, widthPx - padX * 2f - unitWidth)
        val preferredValue = if (metric.compactRange) heightPx * 0.36f else heightPx * 0.48f
        val minValue = heightPx * 0.18f
        val valueSize = fitTextSize(valuePaint, valueStr, maxValueWidth, preferredValue, minValue)
        valuePaint.textSize = valueSize

        val baselineY = heightPx - padY - (heightPx * 0.04f)
        if (unitStr.isNotEmpty()) {
            canvas.drawText(unitStr, widthPx - padX, baselineY, unitPaint)
        }
        canvas.drawText(valueStr, widthPx - padX - unitWidth, baselineY, valuePaint)
        return bmp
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
        val intent = Intent(context, CycleRotaryPageReceiver::class.java).apply {
            action = ACTION_CYCLE_ROTARY_PAGE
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

        val isRotaryInteractive = (kind == FieldKind.ROTARY || kind == FieldKind.PHASE)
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
                    if (isRotaryInteractive && nextIntent != null) {
                        rv.setOnClickPendingIntent(R.id.field_image, nextIntent)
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
                    var lastPageIdx = -1
                    var lastLoopBucket = -1L
                    while (true) {
                        delay(250L)
                        val cfg = Prefs(context).phaseDisplayConfig()
                        val nowMs = System.currentTimeMillis()
                        val autoPageBucket = if (cfg.pageRotationMode == PageRotationMode.AUTO_LOOP) {
                            nowMs / (max(2, cfg.pageAutoLoopSeconds) * 1000L)
                        } else {
                            -1L
                        }
                        if (autoPageBucket != lastLoopBucket || cfg.manualPageIndex != lastPageIdx) {
                            lastLoopBucket = autoPageBucket
                            lastPageIdx = cfg.manualPageIndex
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
                pcoLeftMm = -3, pcoRightMm = 2,
                ppLeft = Angles(338.0, 205.0), pppLeft = Angles(55.0, 152.0),
                ppRight = Angles(342.0, 202.0), pppRight = Angles(60.0, 148.0),
            )
            LiveState(
                status = AntLinkStatus.TRACKING, now = s, avg3 = s, avg10 = s,
                ride = SegmentSummary(recordedS = 3600, pedalingS = 3400, seatedS = 3100, standingS = 252, standCount = 14),
            )
        }
    }
}

private fun formatPco(header: String, mm: Int?): MetricText? {
    mm ?: return null
    val sign = if (mm > 0) "+" else ""
    return MetricText(header = header, value = "$sign$mm", unit = "mm")
}

private fun formatRange(header: String, angles: Angles?): MetricText? {
    angles ?: return null
    val start = angles.start.roundToInt()
    val end = angles.end.roundToInt()
    return MetricText(header = header, value = "${start}°/${end}°", compactRange = true)
}

private fun formatArc(header: String, deg: Double?): MetricText? {
    deg ?: return null
    return MetricText(header = header, value = "${deg.roundToInt()}°")
}

private fun formatDurationHm(seconds: Int?): String {
    val s = (seconds ?: 0).coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    return String.format(Locale.US, "%d:%02d", hours, minutes)
}

/** Todos los campos que ofrece KAROO BIOMECH (deben coincidir con res/xml/extension_info.xml). */
fun dinamicasTypes(context: Context, extension: String): List<DataTypeImpl> {
    fun metric(id: String, header: String, f: (LiveState) -> MetricText?) =
        SingleMetricDynamicsType(extension, id, header, f)
    return listOf(
        GraphicDynamicsType(extension, "dyn_bilateral_carousel", FieldKind.ROTARY),
        GraphicDynamicsType(extension, "dyn_cycle_main", FieldKind.PHASE),
        metric("dyn_pco_left", "PCO I (mm)") { formatPco("PCO I (mm)", it.avg3?.pcoLeftMm) },
        metric("dyn_pco_right", "PCO D (mm)") { formatPco("PCO D (mm)", it.avg3?.pcoRightMm) },
        metric("dyn_power_phase_left", "FP I (ini/fin)") { formatRange("FP I (ini/fin)", it.avg3?.ppLeft) },
        metric("dyn_power_phase_right", "FP D (ini/fin)") { formatRange("FP D (ini/fin)", it.avg3?.ppRight) },
        metric("dyn_power_phase_arc_left", "ARCO FP I (°)") { formatArc("ARCO FP I (°)", it.avg3?.ppLeft?.arc) },
        metric("dyn_power_phase_arc_right", "ARCO FP D (°)") { formatArc("ARCO FP D (°)", it.avg3?.ppRight?.arc) },
        metric("dyn_ppp_left", "PPP I (ini/fin)") { formatRange("PPP I (ini/fin)", it.avg3?.pppLeft) },
        metric("dyn_ppp_right", "PPP D (ini/fin)") { formatRange("PPP D (ini/fin)", it.avg3?.pppRight) },
        metric("dyn_ppp_arc_left", "ARCO PPP I (°)") { formatArc("ARCO PPP I (°)", it.avg3?.pppLeft?.arc) },
        metric("dyn_ppp_arc_right", "ARCO PPP D (°)") { formatArc("ARCO PPP D (°)", it.avg3?.pppRight?.arc) },
        metric("dyn_standing_time", "TIEMPO DE PIE") {
            val s = it.ride?.standingS ?: return@metric null
            MetricText(header = "TIEMPO DE PIE", value = formatDurationHm(s), unit = "h")
        },
        metric("dyn_standing_time_pct", "% DE PIE") {
            val pct = it.ride?.standingPct ?: return@metric null
            MetricText(header = "% DE PIE", value = String.format(Locale.US, "%.1f", pct), unit = "%")
        },
    )
}
```[cite: 5, 7, 13]

### 2. `extension_info.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<ExtensionInfo
    id="dinamicas_v2"
    displayName="@string/extension_name"
    icon="@drawable/ic_dinamicas"
    scansDevices="false"
    fitFile="true">

    <!-- 1. Dinámica bilateral (carrusel rotatorio) -->
    <DataType
        typeId="dyn_bilateral_carousel"
        displayName="@string/field_dyn_bilateral_carousel_name"
        description="@string/field_dyn_bilateral_carousel_desc"
        graphical="true"
        icon="@drawable/ic_dinamicas" />

    <!-- 2. Ciclo dinámico -->
    <DataType
        typeId="dyn_cycle_main"
        displayName="@string/field_dyn_cycle_main_name"
        description="@string/field_dyn_cycle_main_desc"
        graphical="true"
        icon="@drawable/ic_dinamicas" />

    <!-- 3. PCO izquierda -->
    <DataType
        typeId="dyn_pco_left"
        displayName="@string/field_dyn_pco_left_name"
        description="@string/field_dyn_pco_left_desc"
        graphical="true"
        icon="@drawable/ic_pco" />

    <!-- 4. PCO derecha -->
    <DataType
        typeId="dyn_pco_right"
        displayName="@string/field_dyn_pco_right_name"
        description="@string/field_dyn_pco_right_desc"
        graphical="true"
        icon="@drawable/ic_pco" />

    <!-- 5. Fase de potencia izquierda (inicio/fin) -->
    <DataType
        typeId="dyn_power_phase_left"
        displayName="@string/field_dyn_power_phase_left_name"
        description="@string/field_dyn_power_phase_left_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 6. Fase de potencia derecha (inicio/fin) -->
    <DataType
        typeId="dyn_power_phase_right"
        displayName="@string/field_dyn_power_phase_right_name"
        description="@string/field_dyn_power_phase_right_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 7. Arco de fase izquierda -->
    <DataType
        typeId="dyn_power_phase_arc_left"
        displayName="@string/field_dyn_power_phase_arc_left_name"
        description="@string/field_dyn_power_phase_arc_left_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 8. Arco de fase derecha -->
    <DataType
        typeId="dyn_power_phase_arc_right"
        displayName="@string/field_dyn_power_phase_arc_right_name"
        description="@string/field_dyn_power_phase_arc_right_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 9. Pico de potencia izquierda (inicio/fin) -->
    <DataType
        typeId="dyn_ppp_left"
        displayName="@string/field_dyn_ppp_left_name"
        description="@string/field_dyn_ppp_left_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 10. Pico de potencia derecha (inicio/fin) -->
    <DataType
        typeId="dyn_ppp_right"
        displayName="@string/field_dyn_ppp_right_name"
        description="@string/field_dyn_ppp_right_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 11. Arco de pico de potencia izquierdo -->
    <DataType
        typeId="dyn_ppp_arc_left"
        displayName="@string/field_dyn_ppp_arc_left_name"
        description="@string/field_dyn_ppp_arc_left_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 12. Arco de pico de potencia derecho -->
    <DataType
        typeId="dyn_ppp_arc_right"
        displayName="@string/field_dyn_ppp_arc_right_name"
        description="@string/field_dyn_ppp_arc_right_desc"
        graphical="true"
        icon="@drawable/ic_fase" />

    <!-- 13. Tiempo de pie -->
    <DataType
        typeId="dyn_standing_time"
        displayName="@string/field_dyn_standing_time_name"
        description="@string/field_dyn_standing_time_desc"
        graphical="true"
        icon="@drawable/ic_posicion" />

    <!-- 14. Porcentaje de tiempo de pie -->
    <DataType
        typeId="dyn_standing_time_pct"
        displayName="@string/field_dyn_standing_time_pct_name"
        description="@string/field_dyn_standing_time_pct_desc"
        graphical="true"
        icon="@drawable/ic_posicion" />
</ExtensionInfo>
```[cite: 8]

### 3. `strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Karoo Biomech</string>
    <string name="app_name_v2">Karoo Biomech</string>
    <string name="extension_name">KAROO BIOMECH</string>

    <!-- Cadenas existentes del gráfico / compatibilidad temporal -->
    <string name="dt_ciclo">Ciclo dinámico</string>
    <string name="dt_ciclo_desc">Gráfico de bielas y dinámicas de pedaleo (rec.: caja grande, 4-6 filas)</string>
    <string name="dt_fase">Fase de potencia</string>
    <string name="dt_fase_desc">Arcos de fase de potencia y pico, izq. y der. (rec.: caja grande, 4-6 filas)</string>
    <string name="dt_rotacion">Rotación dinámica</string>
    <string name="dt_rotacion_desc">Campo independiente rotatorio de métricas configurables (rec.: 2-3 filas)</string>
    <string name="dt_pco">PCO</string>
    <string name="dt_pco_desc">Desplazamiento del centro de cada pedal (rec.: ancho completo, 2-3 filas)</string>
    <string name="dt_posicion">Sentado / de pie</string>
    <string name="dt_posicion_desc">Postura actual, barra y tiempos acumulados (rec.: ancho completo, 3-4 filas)</string>

    <string name="dt_fp_izq">FP izq. (°)</string>
    <string name="dt_fp_izq_desc">Amplitud de fase de potencia izquierda, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_fp_der">FP der. (°)</string>
    <string name="dt_fp_der_desc">Amplitud de fase de potencia derecha, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_fpp_izq">FP pico izq. (°)</string>
    <string name="dt_fpp_izq_desc">Amplitud de fase de potencia máxima izquierda, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_fpp_der">FP pico der. (°)</string>
    <string name="dt_fpp_der_desc">Amplitud de fase de potencia máxima derecha, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_pco_izq">PCO izq. (mm)</string>
    <string name="dt_pco_izq_desc">Desplazamiento del centro del pedal izquierdo, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_pco_der">PCO der. (mm)</string>
    <string name="dt_pco_der_desc">Desplazamiento del centro del pedal derecho, media 3 s (rec.: cualquier caja)</string>
    <string name="dt_pct_pie" formatted="false">% de pie</string>
    <string name="dt_pct_pie_desc" formatted="false">Porcentaje del tiempo de pedaleo de pie en la actividad (rec.: cualquier caja)</string>
    <string name="dt_veces_pie">Veces de pie</string>
    <string name="dt_veces_pie_desc">Número de veces que te has puesto de pie en la actividad (rec.: cualquier caja)</string>

    <string name="phase_crank_inner_title">Centro del círculo de biela</string>
    <string name="phase_crank_inner_label">Letra I / D (clásico)</string>
    <string name="phase_crank_inner_watts">Potencia en vatios (W)</string>
    <string name="phase_crank_inner_ftp_pct" formatted="false">% de FTP (ref. 50 % FTP/pierna)</string>
    <string name="phase_crank_inner_zone" formatted="false">Zona Z1–Z7 (ref. 50 % FTP/pierna)</string>

    <!-- Catálogo final (14 campos en orden, nombres cortos para 1x1) -->
    <!-- 1. Dinámica bilateral -->
    <string name="field_dyn_bilateral_carousel_name">Dinámica bilateral</string>
    <string name="field_dyn_bilateral_carousel_desc">Carrusel rotatorio de dinámicas entre ambas piernas. Conviene combinarlo con Ciclo dinámico arriba o abajo.</string>

    <!-- 2. Ciclo dinámico -->
    <string name="field_dyn_cycle_main_name">Ciclo dinámico</string>
    <string name="field_dyn_cycle_main_desc">Ángulos y arcos de potencia por pierna en gráfico circular (° y mm).</string>

    <!-- 3. PCO izquierda -->
    <string name="field_dyn_pco_left_name">PCO I (mm)</string>
    <string name="field_dyn_pco_left_desc">Desplazamiento lateral del centro de presión en milímetros (mm, pierna izquierda).</string>

    <!-- 4. PCO derecha -->
    <string name="field_dyn_pco_right_name">PCO D (mm)</string>
    <string name="field_dyn_pco_right_desc">Desplazamiento lateral del centro de presión en milímetros (mm, pierna derecha).</string>

    <!-- 5. Fase de potencia izquierda -->
    <string name="field_dyn_power_phase_left_name">FP I (ini/fin °)</string>
    <string name="field_dyn_power_phase_left_desc">Rango completo de inicio y fin de entrega de potencia en grados (°, pierna izquierda).</string>

    <!-- 6. Fase de potencia derecha -->
    <string name="field_dyn_power_phase_right_name">FP D (ini/fin °)</string>
    <string name="field_dyn_power_phase_right_desc">Rango completo de inicio y fin de entrega de potencia en grados (°, pierna derecha).</string>

    <!-- 7. Arco de fase izquierda -->
    <string name="field_dyn_power_phase_arc_left_name">Arco FP I (°)</string>
    <string name="field_dyn_power_phase_arc_left_desc">Amplitud angular total de la fase de potencia en grados (°, pierna izquierda).</string>

    <!-- 8. Arco de fase derecha -->
    <string name="field_dyn_power_phase_arc_right_name">Arco FP D (°)</string>
    <string name="field_dyn_power_phase_arc_right_desc">Amplitud angular total de la fase de potencia en grados (°, pierna derecha).</string>

    <!-- 9. Pico de potencia izquierda -->
    <string name="field_dyn_ppp_left_name">PPP I (ini/fin °)</string>
    <string name="field_dyn_ppp_left_desc">Rango completo de inicio y fin del pico de potencia en grados (°, pierna izquierda).</string>

    <!-- 10. Pico de potencia derecha -->
    <string name="field_dyn_ppp_right_name">PPP D (ini/fin °)</string>
    <string name="field_dyn_ppp_right_desc">Rango completo de inicio y fin del pico de potencia en grados (°, pierna derecha).</string>

    <!-- 11. Arco de pico de potencia izquierdo -->
    <string name="field_dyn_ppp_arc_left_name">Arco PPP I (°)</string>
    <string name="field_dyn_ppp_arc_left_desc">Amplitud angular del pico de potencia en grados (°, pierna izquierda).</string>

    <!-- 12. Arco de pico de potencia derecho -->
    <string name="field_dyn_ppp_arc_right_name">Arco PPP D (°)</string>
    <string name="field_dyn_ppp_arc_right_desc">Amplitud angular del pico de potencia en grados (°, pierna derecha).</string>

    <!-- 13. Tiempo de pie -->
    <string name="field_dyn_standing_time_name">T. de pie (h:mm)</string>
    <string name="field_dyn_standing_time_desc">Tiempo acumulado pedaleando de pie (horas:minutos).</string>

    <!-- 14. Porcentaje de tiempo de pie -->
    <string name="field_dyn_standing_time_pct_name" formatted="false">% de pie (%)</string>
    <string name="field_dyn_standing_time_pct_desc" formatted="false">Porcentaje del tiempo pedaleando de pie respecto al total (%).</string>
</resources>