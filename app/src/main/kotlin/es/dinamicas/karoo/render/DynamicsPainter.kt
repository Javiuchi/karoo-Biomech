package es.dinamicas.karoo.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.SegmentSummary
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.data.WarningThresholds
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class Theme(val night: Boolean) {
    val background = if (night) Color.BLACK else Color.WHITE
    val surface = if (night) Color.rgb(18, 24, 34) else Color.rgb(232, 236, 242)
    val surfaceDeep = if (night) Color.rgb(11, 16, 24) else Color.rgb(218, 224, 234)
    val text = if (night) Color.WHITE else Color.rgb(10, 12, 15)
    val quiet = if (night) Color.rgb(186, 195, 208) else Color.rgb(58, 66, 78)
    val grid = if (night) Color.rgb(64, 82, 110) else Color.rgb(156, 166, 180)
    val phase = if (night) Color.rgb(0, 229, 255) else Color.rgb(0, 119, 182)
    val peak = if (night) Color.rgb(255, 145, 0) else Color.rgb(230, 81, 0)
    val avgPhase = if (night) Color.rgb(41, 182, 246) else Color.rgb(2, 119, 189)
    val avgPeak = if (night) Color.rgb(255, 196, 0) else Color.rgb(216, 67, 21)
    val pcoNeg = if (night) Color.rgb(0, 230, 118) else Color.rgb(0, 137, 52)
    val standing = peak
    val seated = phase
    val warning = if (night) Color.rgb(255, 45, 85) else Color.rgb(198, 40, 40)
    val warningTint = if (night) Color.rgb(88, 16, 28) else Color.rgb(255, 218, 222)
}

enum class FieldKind { FULL, PHASE, ROTARY, PCO, POSITION }

enum class PhasePageKind {
    FP,
    PPP,
    BALANCE,
    CADENCE,
    PCO,
    POSITION_PCT,
    POSITION_TIME,
    POWER_INSTANT,
    POWER_AVG,
    POWER_NORM,
}

object DynamicsPainter {

    private const val MAX_PIXELS = 180_000

    private val sansRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val condensedBold: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val dashEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)

    private val reuseTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reuseStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val reuseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private fun textPaint(
        color: Int,
        sizePx: Float,
        bold: Boolean = false,
        condensed: Boolean = false,
        align: Paint.Align = Paint.Align.CENTER,
    ): Paint = reuseTextPaint.apply {
        reset()
        isAntiAlias = true
        this.color = color
        textSize = sizePx
        textAlign = align
        typeface = when {
            condensed -> condensedBold
            bold -> sansBold
            else -> sansRegular
        }
    }

    private fun strokePaint(
        color: Int,
        width: Float,
        dashed: Boolean = false,
        alpha: Int = 255,
    ): Paint = reuseStrokePaint.apply {
        reset()
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
        strokeWidth = width
        this.alpha = alpha
        pathEffect = if (dashed) dashEffect else null
    }

    private fun fillPaint(color: Int, alpha: Int = 255): Paint = reuseFillPaint.apply {
        reset()
        isAntiAlias = true
        style = Paint.Style.FILL
        this.color = color
        this.alpha = alpha
    }

    fun deg(v: Double?): String = v?.let { "${it.roundToInt()}°" } ?: "—"

    fun anglesText(a: Angles?): String =
        a?.let { "${it.start.roundToInt()}°–${it.end.roundToInt()}°" } ?: "—"

    fun mmText(v: Double?): String =
        v?.let { String.format(Locale.US, "%+d mm", it.roundToInt()).replace('-', '−') } ?: "— mm"

    private fun pcoDirectionalText(v: Double?): String {
        if (v == null || !v.isFinite()) return "— mm"
        val rounded = v.roundToInt()
        val absStr = "${abs(rounded)} mm"
        return when {
            rounded > 0 -> "← +$absStr"
            rounded < 0 -> "−$absStr →"
            else -> "• 0 mm"
        }
    }

    private fun metricHeaderLabel(metric: BottomStripMetric): String =
        if (metric.unit.isNotEmpty()) "${metric.tag} (${metric.unit})" else metric.tag

    private fun formatMetricValue(metric: BottomStripMetric, state: LiveState): String =
        when (metric) {
            BottomStripMetric.SPEED -> state.nativeMetrics.speedKmh
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
            BottomStripMetric.AVG_SPEED -> state.nativeMetrics.avgSpeedKmh
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
            BottomStripMetric.DISTANCE -> state.nativeMetrics.distanceKm
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.let { if (it >= 100.0) String.format(Locale.US, "%.0f", it) else String.format(Locale.US, "%.1f", it) } ?: "—"
            BottomStripMetric.GRADE -> state.nativeMetrics.gradePct
                ?.takeIf { it.isFinite() }
                ?.let { String.format(Locale.US, "%+.1f", it).replace('-', '−') } ?: "—"
            BottomStripMetric.ELEVATION -> state.nativeMetrics.elevationGainM
                ?.takeIf { it.isFinite() }
                ?.let { String.format(Locale.US, "%+d", it.roundToInt()).replace('-', '−') } ?: "—"
            BottomStripMetric.TEMPERATURE -> state.nativeMetrics.temperatureC
                ?.takeIf { it.isFinite() }
                ?.let { "${it.roundToInt()}" } ?: "—"
            BottomStripMetric.HEART_RATE -> state.nativeMetrics.heartRateBpm
                ?.takeIf { it > 0 }
                ?.toString() ?: "—"
            BottomStripMetric.CADENCE -> state.now.cadenceRpm?.toString() ?: "—"
            BottomStripMetric.POWER -> state.now.powerW?.toString() ?: "—"
            BottomStripMetric.TIME -> state.ride?.recordedS?.let { duration(it) } ?: "—"
        }

    private fun isMetricOutOfRange(
        metric: BottomStripMetric,
        state: LiveState,
        config: PhaseDisplayConfig,
    ): Boolean {
        if (metric == BottomStripMetric.HEART_RATE && config.hrAlertEnabled) {
            val hr = state.nativeMetrics.heartRateBpm
            if (hr != null && hr > config.hrMaxBpm) return true
        }
        if (metric == BottomStripMetric.POWER && config.powerAlertEnabled) {
            val pw = state.now.powerW
            if (pw != null && pw > config.powerMaxWatts) return true
        }
        return false
    }

    private fun isPowerOutOfRange(powerW: Int?, config: PhaseDisplayConfig): Boolean {
        if (!config.powerAlertEnabled || powerW == null) return false
        return powerW > config.powerMaxWatts
    }

    private fun isPcoOutOfRange(pcoMm: Double?, maxMm: Int, enabled: Boolean): Boolean {
        if (!enabled || pcoMm == null || maxMm <= 0) return false
        return abs(pcoMm) > maxMm.toDouble()
    }

    private fun isArcOutOfStandardRange(
        angles: Angles?,
        minDeg: Double,
        maxDeg: Double,
        tolerancePct: Int,
        enabled: Boolean,
    ): Boolean {
        if (!enabled || angles == null || tolerancePct <= 0) return false
        val factor = tolerancePct / 100.0
        val low = minDeg * (1.0 - factor)
        val high = maxDeg * (1.0 + factor)
        val arcDeg = angles.arc
        return arcDeg < low || arcDeg > high
    }

    private fun isBalanceOutOfRange(balRightPct: Int?, maxImbalancePct: Int, enabled: Boolean): Boolean {
        if (!enabled || balRightPct == null || maxImbalancePct <= 0) return false
        val diff = abs(balRightPct - 50) * 2
        return diff > maxImbalancePct
    }

    private fun isCadenceOutOfRange(cadRpm: Int?, thresholds: WarningThresholds): Boolean {
        if (!thresholds.cadenceEnabled || cadRpm == null || cadRpm <= 0) return false
        val lowWarn = thresholds.cadenceMinRpm > 0 && cadRpm < thresholds.cadenceMinRpm
        val highWarn = thresholds.cadenceMaxRpm > 0 && cadRpm > thresholds.cadenceMaxRpm
        return lowWarn || highWarn
    }

    fun buildEnabledPages(config: PhaseDisplayConfig): List<PhasePageKind> {
        val pages = mutableListOf<PhasePageKind>()
        if (config.showPageFp) pages += PhasePageKind.FP
        if (config.showPagePpp) pages += PhasePageKind.PPP
        if (config.showPageBalanceCadence) {
            pages += PhasePageKind.BALANCE
            pages += PhasePageKind.CADENCE
        }
        if (config.showPagePco) pages += PhasePageKind.PCO
        if (config.showPagePosition) pages += PhasePageKind.POSITION_PCT
        if (config.showPagePositionTime) pages += PhasePageKind.POSITION_TIME
        if (config.showPagePowerInstant) pages += PhasePageKind.POWER_INSTANT
        if (config.showPagePowerAvg) pages += PhasePageKind.POWER_AVG
        if (config.showPagePowerNorm) pages += PhasePageKind.POWER_NORM
        if (pages.isEmpty()) pages += PhasePageKind.FP
        return pages
    }

    fun pageCount(config: PhaseDisplayConfig): Int = buildEnabledPages(config).size

    fun resolveActivePage(
        config: PhaseDisplayConfig,
        nowMs: Long,
    ): Pair<PhasePageKind, Int> {
        val pages = buildEnabledPages(config)
        val total = pages.size
        val idx = if (config.pageRotationMode == PageRotationMode.AUTO_LOOP) {
            val intervalMs = max(2, config.pageAutoLoopSeconds) * 1000L
            ((nowMs / intervalMs) % total.toLong()).toInt()
        } else {
            ((config.manualPageIndex % total) + total) % total
        }
        return pages[idx] to idx
    }

    fun duration(s: Int): String {
        val safe = max(0, s)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val sec = safe % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%d:%02d", m, sec)
    }

    private fun readableDuration(s: Int): String {
        val safe = max(0, s)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val sec = safe % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, sec)
            else -> String.format(Locale.US, "%ds", sec)
        }
    }

    fun statusMessage(status: AntLinkStatus): String? = when (status) {
        AntLinkStatus.TRACKING -> null
        AntLinkStatus.SEARCHING -> "Buscando pedales por ANT+…"
        AntLinkStatus.STARTING -> "Conectando con ANT+…"
        AntLinkStatus.NO_CHANNEL -> "ANT+ ocupado. Vincula los pedales al Karoo por Bluetooth"
        AntLinkStatus.NO_ANT_SERVICE -> "Este dispositivo no tiene ANT+"
        AntLinkStatus.STOPPED -> "Dinámicas en pausa"
    }

    private fun fitTextSize(
        desiredPx: Float,
        minPx: Float,
        text: String,
        maxWidth: Float,
        bold: Boolean = true,
        condensed: Boolean = false,
    ): Float {
        var sz = max(minPx, desiredPx)
        val p = textPaint(Color.WHITE, sz, bold = bold, condensed = condensed)
        while (p.measureText(text) > maxWidth && sz > minPx) {
            sz *= 0.94f
            p.textSize = sz
        }
        return max(minPx, sz)
    }

    private fun drawCardSurface(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        radiusPx: Float, fillColor: Int, borderColor: Int, borderWidthPx: Float = 1.6f,
        fillAlpha: Int = 255, borderAlpha: Int = 210, secondColor: Int? = null,
    ) {
        if (right - left <= 4f || bottom - top <= 4f) return
        val rect = RectF(left, top, right, bottom)
        val p = fillPaint(fillColor, alpha = fillAlpha)
        if (secondColor != null) {
            p.shader = LinearGradient(left, top, right, bottom, fillColor, secondColor, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(rect, radiusPx, radiusPx, p)
        p.shader = null
        c.drawRoundRect(rect, radiusPx, radiusPx, strokePaint(borderColor, borderWidthPx, alpha = borderAlpha))
    }

    private fun drawVectorMetricIcon(
        c: Canvas,
        metric: BottomStripMetric,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Int,
    ) {
        val r = max(4.5f, sizePx * 0.45f)
        val sw = max(1.5f, sizePx * 0.15f)
        when (metric) {
            BottomStripMetric.POWER -> {
                val bolt = Path().apply {
                    moveTo(cx + r * 0.25f, cy - r)
                    lineTo(cx - r * 0.55f, cy + r * 0.08f)
                    lineTo(cx + r * 0.05f, cy + r * 0.08f)
                    lineTo(cx - r * 0.25f, cy + r)
                    lineTo(cx + r * 0.55f, cy - r * 0.08f)
                    lineTo(cx - r * 0.05f, cy - r * 0.08f)
                    close()
                }
                c.drawPath(bolt, fillPaint(color))
            }
            BottomStripMetric.CADENCE -> {
                c.drawCircle(cx, cy, r * 0.75f, strokePaint(color, sw))
                c.drawLine(cx - r * 0.55f, cy + r * 0.55f, cx + r * 0.65f, cy - r * 0.65f, strokePaint(color, sw))
            }
            BottomStripMetric.HEART_RATE -> {
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.85f)
                    cubicTo(cx - r * 1.15f, cy + r * 0.15f, cx - r * 0.95f, cy - r * 0.85f, cx, cy - r * 0.25f)
                    cubicTo(cx + r * 0.95f, cy - r * 0.85f, cx + r * 1.15f, cy + r * 0.15f, cx, cy + r * 0.85f)
                    close()
                }
                c.drawPath(heart, fillPaint(color))
            }
            BottomStripMetric.SPEED, BottomStripMetric.AVG_SPEED -> {
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 150f, 240f, false, strokePaint(color, sw))
                c.drawLine(cx, cy, cx + r * 0.55f, cy - r * 0.45f, strokePaint(color, sw))
            }
            BottomStripMetric.DISTANCE -> {
                c.drawLine(cx - r, cy, cx + r, cy, strokePaint(color, sw))
                c.drawLine(cx - r * 0.45f, cy - r * 0.5f, cx - r, cy, strokePaint(color, sw))
                c.drawLine(cx - r * 0.45f, cy + r * 0.5f, cx - r, cy, strokePaint(color, sw))
                c.drawLine(cx + r * 0.45f, cy - r * 0.5f, cx + r, cy, strokePaint(color, sw))
                c.drawLine(cx + r * 0.45f, cy + r * 0.5f, cx + r, cy, strokePaint(color, sw))
            }
            else -> {
                c.drawCircle(cx, cy, r * 0.55f, strokePaint(color, sw))
            }
        }
    }

    /** Banda superior fija con tamaño de texto constante y posición estable sin auto-escalado oscilante. */
    private fun drawFixedHeaderBanner(
        c: Canvas, left: Float, top: Float, right: Float, heightPx: Float,
        page: PhasePageKind, title: String, accentColor: Int, theme: Theme,
    ) {
        val bannerRect = RectF(left, top, right, top + heightPx)
        c.drawRoundRect(bannerRect, 6f, 6f, fillPaint(accentColor, alpha = 36))
        c.drawRoundRect(bannerRect, 6f, 6f, strokePaint(accentColor, 1.3f, alpha = 150))

        val iconSz = 13f
        val iconCx = left + 14f
        val iconCy = top + heightPx * 0.5f
        val r = iconSz * 0.44f
        val sw = 1.7f

        when (page) {
            PhasePageKind.FP, PhasePageKind.PPP -> {
                c.drawArc(RectF(iconCx - r, iconCy - r, iconCx + r, iconCy + r), -140f, 220f, false, strokePaint(accentColor, sw))
                c.drawCircle(iconCx, iconCy, max(1.6f, r * 0.25f), fillPaint(accentColor))
            }
            PhasePageKind.BALANCE -> {
                c.drawLine(iconCx, iconCy - r, iconCx, iconCy + r, strokePaint(accentColor, sw))
                c.drawLine(iconCx - r, iconCy - r * 0.35f, iconCx + r, iconCy - r * 0.35f, strokePaint(accentColor, sw))
            }
            PhasePageKind.CADENCE -> {
                c.drawCircle(iconCx, iconCy, r * 0.72f, strokePaint(accentColor, sw))
                c.drawLine(iconCx - r * 0.5f, iconCy + r * 0.5f, iconCx + r * 0.6f, iconCy - r * 0.6f, strokePaint(accentColor, sw))
            }
            PhasePageKind.PCO -> {
                c.drawLine(iconCx - r, iconCy, iconCx + r, iconCy, strokePaint(accentColor, sw))
                c.drawCircle(iconCx, iconCy, max(2f, r * 0.38f), fillPaint(accentColor))
            }
            PhasePageKind.POSITION_PCT, PhasePageKind.POSITION_TIME -> {
                c.drawCircle(iconCx - r * 0.5f, iconCy + r * 0.35f, max(2f, r * 0.35f), strokePaint(accentColor, sw * 0.9f))
                c.drawCircle(iconCx + r * 0.5f, iconCy + r * 0.35f, max(2f, r * 0.35f), strokePaint(accentColor, sw * 0.9f))
                c.drawLine(iconCx - r * 0.5f, iconCy + r * 0.35f, iconCx, iconCy - r * 0.35f, strokePaint(accentColor, sw * 0.9f))
                c.drawLine(iconCx, iconCy - r * 0.35f, iconCx + r * 0.5f, iconCy + r * 0.35f, strokePaint(accentColor, sw * 0.9f))
            }
            PhasePageKind.POWER_INSTANT, PhasePageKind.POWER_AVG, PhasePageKind.POWER_NORM -> {
                val bolt = Path().apply {
                    moveTo(iconCx + r * 0.25f, iconCy - r)
                    lineTo(iconCx - r * 0.55f, iconCy + r * 0.08f)
                    lineTo(iconCx + r * 0.05f, iconCy + r * 0.08f)
                    lineTo(iconCx - r * 0.25f, iconCy + r)
                    lineTo(iconCx + r * 0.55f, iconCy - r * 0.08f)
                    lineTo(iconCx - r * 0.05f, iconCy - r * 0.08f)
                    close()
                }
                c.drawPath(bolt, fillPaint(accentColor))
            }
        }

        val fixedSz = 14.5f
        val tp = textPaint(theme.text, fixedSz, bold = true, condensed = true, align = Paint.Align.LEFT)
        c.save()
        c.clipRect(left + 26f, top + 1f, right - 6f, top + heightPx - 1f)
        c.drawText(title, left + 26f, top + heightPx * 0.5f + fixedSz * 0.35f, tp)
        c.restore()
    }

    /** Indicador gráfico de métrica en el espacio libre inferior de la sección rotatoria. */
    private fun drawPageGraphicIndicator(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        page: PhasePageKind, accentColor: Int, theme: Theme,
    ) {
        if (bottom - top < 8f || right - left < 24f) return
        val midY = (top + bottom) * 0.5f
        val barLeft = left + 8f
        val barRight = right - 8f
        val barW = max(16f, barRight - barLeft)

        when (page) {
            PhasePageKind.BALANCE -> {
                val h = min(8f, max(5f, bottom - top - 3f))
                val r = RectF(barLeft, midY - h * 0.5f, barRight, midY + h * 0.5f)
                c.drawRoundRect(r, h * 0.45f, h * 0.45f, fillPaint(theme.surfaceDeep))
                c.drawRoundRect(RectF(barLeft, midY - h * 0.5f, barLeft + barW * 0.48f, midY + h * 0.5f), h * 0.45f, h * 0.45f, fillPaint(theme.phase, alpha = 210))
                c.drawRoundRect(RectF(barLeft + barW * 0.52f, midY - h * 0.5f, barRight, midY + h * 0.5f), h * 0.45f, h * 0.45f, fillPaint(theme.peak, alpha = 210))
                c.drawLine((barLeft + barRight) * 0.5f, r.top - 1f, (barLeft + barRight) * 0.5f, r.bottom + 1f, strokePaint(theme.text, 1.5f))
            }
            PhasePageKind.POSITION_PCT, PhasePageKind.POSITION_TIME -> {
                val h = min(8f, max(5f, bottom - top - 3f))
                val r = RectF(barLeft, midY - h * 0.5f, barRight, midY + h * 0.5f)
                c.drawRoundRect(r, h * 0.45f, h * 0.45f, fillPaint(theme.seated, alpha = 200))
                c.drawRoundRect(RectF(barRight - barW * 0.25f, midY - h * 0.5f, barRight, midY + h * 0.5f), h * 0.45f, h * 0.45f, fillPaint(theme.standing, alpha = 230))
            }
            PhasePageKind.CADENCE -> {
                val h = min(6f, max(4f, bottom - top - 4f))
                val r = RectF(barLeft, midY - h * 0.5f, barRight, midY + h * 0.5f)
                c.drawRoundRect(r, h * 0.45f, h * 0.45f, fillPaint(theme.surfaceDeep))
                c.drawRoundRect(RectF(barLeft + barW * 0.25f, midY - h * 0.5f, barLeft + barW * 0.78f, midY + h * 0.5f), h * 0.45f, h * 0.45f, fillPaint(accentColor, alpha = 210))
            }
            else -> {
                val h = min(5f, max(3f, bottom - top - 5f))
                c.drawRoundRect(RectF(barLeft, midY - h * 0.5f, barRight, midY + h * 0.5f), h * 0.45f, h * 0.45f, fillPaint(accentColor, alpha = 120))
            }
        }
    }

    private fun toCanvasSweep(angles: Angles): Pair<Float, Float> {
        val start = ((angles.start - 90.0) % 360.0 + 360.0) % 360.0
        val sweep = ((angles.end - angles.start) % 360.0 + 360.0) % 360.0
        return start.toFloat() to max(12f, sweep.toFloat())
    }

    private fun drawArcTipLabel(
        c: Canvas,
        cx: Float,
        cy: Float,
        arcRadius: Float,
        crankDeg: Double,
        labelText: String,
        color: Int,
        fontSize: Float,
        isOuterArc: Boolean,
        isStartTip: Boolean,
    ) {
        val rad = Math.toRadians(crankDeg - 90.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        val tickInner = if (isOuterArc) arcRadius + 2f else arcRadius - 2f
        val tickOuter = if (isOuterArc) arcRadius + 6.5f else arcRadius - 6.5f
        c.drawLine(
            cx + tickInner * cosA,
            cy + tickInner * sinA,
            cx + tickOuter * cosA,
            cy + tickOuter * sinA,
            strokePaint(color, 2.2f, alpha = 240),
        )

        val radialOffset = if (isOuterArc) {
            arcRadius + fontSize * 0.74f + 4f
        } else {
            max(15f, arcRadius - fontSize * 0.68f - 3f)
        }

        val tangentSign = if (isStartTip) -1f else 1f
        val tangentShift = fontSize * 0.22f * tangentSign
        val tx = -sinA * tangentShift
        val ty = cosA * tangentShift

        val px = cx + radialOffset * cosA + tx
        val py = cy + radialOffset * sinA + ty
        val p = textPaint(color, fontSize, bold = true, condensed = true)
        c.drawText(labelText, px, py + p.textSize * 0.35f, p)
    }

    fun drawCrank(
        c: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        pp: Angles?,
        ppp: Angles?,
        label: String,
        theme: Theme,
        textPx: Float,
        showAngles: Boolean = false,
        maxTextWidth: Float = r * 2.8f,
        ppWarning: Boolean = false,
        pppWarning: Boolean = false,
        innerFillColor: Int? = null,
        innerTextColor: Int? = null,
        innerCustomText: String? = null,
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    ) {
        val safeR = max(28f, r)
        val outerRingW = max(7.5f, min(safeR * 0.145f, 15.5f))
        val ringGap = max(4.0f, safeR * 0.05f)
        val innerRingR = max(16f, safeR - outerRingW - ringGap)
        val innerRingW = max(6.5f, min(safeR * 0.125f, 12.5f))
        val centerGap = max(4.5f, safeR * 0.065f)
        val innerFillR = max(14f, innerRingR - innerRingW * 0.5f - centerGap)

        val anyWarning = ppWarning || pppWarning
        val fillBg = innerFillColor ?: if (anyWarning) theme.warningTint else theme.surfaceDeep
        c.drawCircle(cx, cy, innerFillR, fillPaint(fillBg, alpha = 248))

        if (style == DynamicCycleStyle.CONCENTRIC_HALO) {
            val haloBorderColor = if (anyWarning) theme.warning else theme.phase
            c.drawCircle(cx, cy, innerFillR, strokePaint(haloBorderColor, 2.4f, alpha = 225))
        }

        val outerTrackR = safeR - outerRingW * 0.5f
        c.drawCircle(cx, cy, outerTrackR, strokePaint(theme.grid, outerRingW * 0.52f, alpha = 85))
        c.drawCircle(cx, cy, innerRingR, strokePaint(theme.grid, innerRingW * 0.52f, alpha = 75))

        val ppColor = if (ppWarning) theme.warning else theme.phase
        if (pp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(pp)
            val ppRect = RectF(cx - outerTrackR, cy - outerTrackR, cx + outerTrackR, cy + outerTrackR)

            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val sectorR = outerTrackR + outerRingW * 0.42f
                val sectorPath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(
                        RectF(cx - sectorR, cy - sectorR, cx + sectorR, cy + sectorR),
                        startDeg,
                        sweepDeg,
                        false,
                    )
                    close()
                }
                c.drawPath(sectorPath, fillPaint(ppColor, alpha = if (ppWarning) 95 else 56))
            }

            c.drawArc(ppRect, startDeg, sweepDeg, false, strokePaint(ppColor, outerRingW, alpha = 255))

            if (showAngles) {
                val degSz = max(19f, min(25f, safeR * 0.295f))
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.start, "${pp.start.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = true)
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.end, "${pp.end.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = false)
            }
        }

        val pppColor = if (pppWarning) theme.warning else theme.peak
        if (ppp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(ppp)
            val pppRect = RectF(cx - innerRingR, cy - innerRingR, cx + innerRingR, cy + innerRingR)

            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val innerSectorR = innerRingR + innerRingW * 0.40f
                val innerSectorPath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(
                        RectF(cx - innerSectorR, cy - innerSectorR, cx + innerSectorR, cy + innerSectorR),
                        startDeg,
                        sweepDeg,
                        false,
                    )
                    close()
                }
                c.drawPath(innerSectorPath, fillPaint(pppColor, alpha = if (pppWarning) 105 else 68))
            }

            c.drawArc(pppRect, startDeg, sweepDeg, false, strokePaint(pppColor, innerRingW, alpha = 255))

            if (showAngles) {
                val pppDegSz = max(17f, min(22.5f, safeR * 0.255f))
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.start, "${ppp.start.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = true)
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.end, "${ppp.end.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = false)
            }
        }

        val mainText = innerCustomText ?: label
        if (mainText.isNotEmpty()) {
            val maxW = min(maxTextWidth, innerFillR * 1.35f)
            val textColor = innerTextColor ?: if (anyWarning) theme.warning else theme.text
            val mainSize = fitTextSize(
                desiredPx = min(innerFillR * 0.90f, textPx * 1.70f),
                minPx = max(21f, innerFillR * 0.56f),
                text = mainText, maxWidth = maxW, bold = true, condensed = true,
            )
            val mainPaint = textPaint(textColor, mainSize, bold = true, condensed = true)
            c.drawText(mainText, cx, cy + mainPaint.textSize * 0.35f, mainPaint)
        }
    }

    /** Fila inferior de 3 campos nativos grandes con cabecera (campo + unidad + icono) arriba y valor abajo. */
    private fun drawMetricCardsRow(
        c: Canvas,
        rect: RectF,
        metrics: List<BottomStripMetric>,
        state: LiveState,
        config: PhaseDisplayConfig,
        theme: Theme,
    ) {
        if (rect.width() < 40f || rect.height() < 28f || metrics.isEmpty()) return
        val count = metrics.size
        val gap = max(5f, rect.width() * 0.015f)
        val cardW = (rect.width() - gap * (count - 1)) / count.toFloat()
        val h = rect.height()
        val radius = min(11f, h * 0.20f)

        val headerSz = 16.5f
        val valSz = min(38f, max(27f, h * 0.56f))
        val headerY = rect.top + headerSz * 0.95f + 3f
        val valY = rect.bottom - max(3f, h * 0.08f)

        metrics.forEachIndexed { idx, m ->
            val cardLeft = rect.left + idx * (cardW + gap)
            val cardRight = cardLeft + cardW
            val cardCx = (cardLeft + cardRight) * 0.5f

            val outOfRange = isMetricOutOfRange(m, state, config)
            drawCardSurface(
                c = c,
                left = cardLeft,
                top = rect.top,
                right = cardRight,
                bottom = rect.bottom,
                radiusPx = radius,
                fillColor = if (outOfRange) theme.warningTint else theme.surface,
                borderColor = if (outOfRange) theme.warning else theme.grid,
                borderWidthPx = if (outOfRange) 2.0f else 1.3f,
                fillAlpha = 248,
                borderAlpha = if (outOfRange) 255 else 155,
                secondColor = if (outOfRange) null else theme.surfaceDeep,
            )

            c.save()
            c.clipRect(cardLeft + 3f, rect.top + 1f, cardRight - 3f, rect.bottom - 1f)

            val rawVal = formatMetricValue(m, state)
            val headerTitle = metricHeaderLabel(m)
            val tagColor = when {
                outOfRange -> theme.warning
                m == BottomStripMetric.HEART_RATE -> theme.warning
                else -> theme.quiet
            }
            val valColor = if (outOfRange) theme.warning else theme.text

            val iconSz = 13f
            val iconGap = 4f
            val innerMaxW = max(14f, cardW - 10f)
            val hp = textPaint(tagColor, headerSz, bold = true, condensed = true, align = Paint.Align.LEFT)
            val hTextW = min(innerMaxW - iconSz - iconGap, hp.measureText(headerTitle))
            val hGroupW = iconSz + iconGap + hTextW
            val hStartX = cardCx - hGroupW * 0.5f
            drawVectorMetricIcon(c, m, hStartX + iconSz * 0.5f, headerY - headerSz * 0.34f, iconSz, tagColor)
            c.drawText(headerTitle, hStartX + iconSz + iconGap, headerY, hp)

            val fittedValSz = fitTextSize(valSz, 20f, rawVal, innerMaxW, bold = true, condensed = true)
            c.drawText(rawVal, cardCx, valY, textPaint(valColor, fittedValSz, bold = true, condensed = true))

            c.restore()
        }
    }

    fun drawPhaseField(
        c: Canvas, area: RectF, state: LiveState, theme: Theme, textPx: Float,
        config: PhaseDisplayConfig = PhaseDisplayConfig(), thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val nowSnap = state.now

        val ppLeftWarn = isArcOutOfStandardRange(nowSnap.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct, thresholds.arcsEnabled)
        val ppRightWarn = isArcOutOfStandardRange(nowSnap.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct, thresholds.arcsEnabled)
        val pppLeftWarn = isArcOutOfStandardRange(nowSnap.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct, thresholds.arcsEnabled)
        val pppRightWarn = isArcOutOfStandardRange(nowSnap.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct, thresholds.arcsEnabled)

        val pcoL = nowSnap.pcoLeftMm?.toDouble()
        val pcoR = nowSnap.pcoRightMm?.toDouble()
        val pcoLeftWarn = isPcoOutOfRange(pcoL, thresholds.pcoLeftMaxMm, thresholds.pcoEnabled)
        val pcoRightWarn = isPcoOutOfRange(pcoR, thresholds.pcoRightMaxMm, thresholds.pcoEnabled)

        val totalW = area.width()
        val totalH = area.height()
        if (totalW <= 24f || totalH <= 24f) return

        val padX = max(4f, totalW * 0.012f)
        val botStripMetrics = listOf(BottomStripMetric.SPEED, BottomStripMetric.AVG_SPEED, BottomStripMetric.DISTANCE)

        val botRowH = max(54f, min(64f, totalH * 0.175f))
        val botRowBottom = area.bottom - 2f
        val botRowTop = botRowBottom - botRowH

        val dialsTop = area.top + 4f
        val dialsBottom = botRowTop - 6f
        val dialsH = max(64f, dialsBottom - dialsTop)

        val halfW = totalW * 0.5f
        val cy = dialsTop + dialsH * 0.5f
        val r = max(32f, min(halfW * 0.44f, dialsH * 0.43f))
        val separationShift = min(r * 0.10f, halfW * 0.045f)

        drawSingleCrankSlot(
            c = c, slotLeft = area.left, slotTop = dialsTop, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 0.5f - separationShift, cy = cy, r = r,
            pp = nowSnap.ppLeft, ppp = nowSnap.pppLeft, label = "I",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppLeftWarn, pppWarning = pppLeftWarn,
            innerFillColor = if (pcoLeftWarn) theme.warningTint else null,
            innerTextColor = if (pcoLeftWarn) theme.warning else theme.text,
            innerCustomText = "I",
            style = config.dynamicCycleStyle,
        )

        drawSingleCrankSlot(
            c = c, slotLeft = area.left + halfW, slotTop = dialsTop, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 1.5f + separationShift, cy = cy, r = r,
            pp = nowSnap.ppRight, ppp = nowSnap.pppRight, label = "D",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppRightWarn, pppWarning = pppRightWarn,
            innerFillColor = if (pcoRightWarn) theme.warningTint else null,
            innerTextColor = if (pcoRightWarn) theme.warning else theme.text,
            innerCustomText = "D",
            style = config.dynamicCycleStyle,
        )

        drawMetricCardsRow(
            c = c,
            rect = RectF(area.left + padX, botRowTop, area.right - padX, botRowBottom),
            metrics = botStripMetrics,
            state = state,
            config = config,
            theme = theme,
        )
    }

    fun drawRotaryBlock(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        state: LiveState, config: PhaseDisplayConfig, thresholds: WarningThresholds,
        theme: Theme, textPx: Float,
    ) {
        val nowSnap = state.now
        val ride = state.ride

        val ppLeftWarn = isArcOutOfStandardRange(nowSnap.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct, thresholds.arcsEnabled)
        val ppRightWarn = isArcOutOfStandardRange(nowSnap.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct, thresholds.arcsEnabled)
        val pppLeftWarn = isArcOutOfStandardRange(nowSnap.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct, thresholds.arcsEnabled)
        val pppRightWarn = isArcOutOfStandardRange(nowSnap.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct, thresholds.arcsEnabled)

        val pcoL = nowSnap.pcoLeftMm?.toDouble()
        val pcoR = nowSnap.pcoRightMm?.toDouble()
        val pcoLeftWarn = isPcoOutOfRange(pcoL, thresholds.pcoLeftMaxMm, thresholds.pcoEnabled)
        val pcoRightWarn = isPcoOutOfRange(pcoR, thresholds.pcoRightMaxMm, thresholds.pcoEnabled)

        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val balWarn = isBalanceOutOfRange(balRight, thresholds.balanceMaxImbalancePct, thresholds.balanceEnabled)

        val (activePage, pageIdx) = resolveActivePage(config, System.currentTimeMillis())
        val totalPages = pageCount(config)

        drawPaginatedHeroCard(
            c = c, left = left, top = top, right = right, bottom = bottom,
            page = activePage, pageIdx = pageIdx, totalPages = totalPages,
            useAutoLoop = config.pageRotationMode == PageRotationMode.AUTO_LOOP,
            state = state, nowSnap = nowSnap, ride = ride,
            ppLeftWarn = ppLeftWarn, ppRightWarn = ppRightWarn,
            pppLeftWarn = pppLeftWarn, pppRightWarn = pppRightWarn,
            pcoLeftWarn = pcoLeftWarn, pcoRightWarn = pcoRightWarn,
            balLeft = balLeft, balRight = balRight, balWarn = balWarn,
            config = config, thresholds = thresholds, theme = theme, textPx = textPx,
        )
    }

    private fun drawPcoOffsetBar(
        c: Canvas,
        boxRect: RectF,
        pcoMm: Double?,
        isLeft: Boolean,
        warn: Boolean,
        theme: Theme,
    ) {
        val barW = max(36f, boxRect.width() * 0.86f)
        val barH = max(9f, min(12f, boxRect.height() * 0.16f))
        val barCx = boxRect.centerX()
        val barCy = boxRect.top + barH * 0.5f + 4f
        val barRect = RectF(barCx - barW * 0.5f, barCy - barH * 0.5f, barCx + barW * 0.5f, barCy + barH * 0.5f)
        val r = barH * 0.45f

        c.drawRoundRect(barRect, r, r, fillPaint(theme.surface))
        c.drawRoundRect(barRect, r, r, strokePaint(theme.grid, 1.3f))
        c.drawLine(barCx, barRect.top + 1f, barCx, barRect.bottom - 1f, strokePaint(theme.text, 1.3f, dashed = true, alpha = 160))

        if (pcoMm != null && pcoMm.isFinite()) {
            val outward = if (isLeft) -1f else 1f
            val clamped = pcoMm.coerceIn(-PCO_RANGE_MM.toDouble(), PCO_RANGE_MM.toDouble())
            val offsetPx = outward * ((clamped / PCO_RANGE_MM.toDouble()) * (barW * 0.44f)).toFloat()
            val activeColor = if (warn) theme.warning else theme.pcoNeg

            val fillStart = min(barCx, barCx + offsetPx)
            val fillEnd = max(barCx, barCx + offsetPx)
            if (fillEnd - fillStart > 1.5f) {
                c.drawRoundRect(
                    RectF(fillStart, barRect.top + 1.5f, fillEnd, barRect.bottom - 1.5f),
                    r * 0.7f,
                    r * 0.7f,
                    fillPaint(activeColor, alpha = 140),
                )
            }

            val dotX = barCx + offsetPx
            val dotR = max(4.5f, barH * 0.48f)
            c.drawCircle(dotX, barCy, dotR, fillPaint(activeColor))
            c.drawCircle(dotX, barCy, dotR, strokePaint(Color.WHITE, 1.5f))
        }
    }

    private fun drawPaginatedHeroCard(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        page: PhasePageKind, pageIdx: Int, totalPages: Int, useAutoLoop: Boolean,
        state: LiveState, nowSnap: Snapshot, ride: SegmentSummary?,
        ppLeftWarn: Boolean, ppRightWarn: Boolean, pppLeftWarn: Boolean, pppRightWarn: Boolean,
        pcoLeftWarn: Boolean, pcoRightWarn: Boolean, balLeft: Int?, balRight: Int?, balWarn: Boolean,
        config: PhaseDisplayConfig, thresholds: WarningThresholds, theme: Theme, textPx: Float,
    ) {
        val w = right - left
        val h = bottom - top
        val radius = min(12f, max(7f, h * 0.08f))

        val powerInstWarn = isPowerOutOfRange(nowSnap.powerW, config)
        val powerAvgWarn = isPowerOutOfRange(state.nativeMetrics.avgPowerW, config)
        val powerNormWarn = isPowerOutOfRange(state.nativeMetrics.normalizedPowerW, config)
        val cadWarn = isCadenceOutOfRange(nowSnap.cadenceRpm, thresholds)

        val cardAnyWarn = when (page) {
            PhasePageKind.FP -> ppLeftWarn || ppRightWarn
            PhasePageKind.PPP -> pppLeftWarn || pppRightWarn
            PhasePageKind.PCO -> pcoLeftWarn || pcoRightWarn
            PhasePageKind.BALANCE -> balWarn
            PhasePageKind.CADENCE -> cadWarn
            PhasePageKind.POSITION_PCT, PhasePageKind.POSITION_TIME -> false
            PhasePageKind.POWER_INSTANT -> powerInstWarn
            PhasePageKind.POWER_AVG -> powerInstWarn || powerAvgWarn
            PhasePageKind.POWER_NORM -> powerInstWarn || powerNormWarn
        }

        val accent = when (page) {
            PhasePageKind.FP -> theme.phase
            PhasePageKind.PPP -> theme.peak
            PhasePageKind.BALANCE -> theme.phase
            PhasePageKind.CADENCE -> theme.pcoNeg
            PhasePageKind.PCO -> theme.pcoNeg
            PhasePageKind.POSITION_PCT, PhasePageKind.POSITION_TIME -> theme.seated
            PhasePageKind.POWER_INSTANT, PhasePageKind.POWER_AVG, PhasePageKind.POWER_NORM -> theme.peak
        }

        drawCardSurface(
            c = c, left = left, top = top, right = right, bottom = bottom, radiusPx = radius,
            fillColor = theme.surface,
            borderColor = if (cardAnyWarn) theme.warning else accent,
            borderWidthPx = 1.8f, fillAlpha = 250, borderAlpha = 235,
            secondColor = theme.surfaceDeep,
        )

        val sideInset = max(10f, w * 0.035f)
        val gapCols = max(8f, w * 0.03f)
        val colW = max(32f, (w - sideInset * 2f - gapCols) * 0.5f)
        val leftCardLeft = left + sideInset
        val leftCardRight = leftCardLeft + colW
        val rightCardLeft = leftCardRight + gapCols
        val rightCardRight = rightCardLeft + colW
        val leftCx = (leftCardLeft + leftCardRight) * 0.5f
        val rightCx = (rightCardLeft + rightCardRight) * 0.5f

        val bannerH = 22f
        val bannerTop = top + 4f
        val footerH = 15f
        val footerBottom = bottom - 2f
        val footerTop = footerBottom - footerH

        val graphicH = 12f
        val graphicBottom = footerTop - 3f
        val graphicTop = graphicBottom - graphicH

        val availBoxH = max(30f, graphicTop - (bannerTop + bannerH + 5f))
        val compactBoxH = min(availBoxH, max(36f, availBoxH * 0.82f))
        val cardsTop = bannerTop + bannerH + 4f + max(0f, (availBoxH - compactBoxH) * 0.45f)
        val cardsBottom = cardsTop + compactBoxH

        val headerTitle = when (page) {
            PhasePageKind.FP -> "FASE DE POTENCIA (FP)"
            PhasePageKind.PPP -> "PICO DE POTENCIA (PPP)"
            PhasePageKind.CADENCE -> "CADENCIA"
            PhasePageKind.PCO -> "PCO"
            PhasePageKind.BALANCE -> "BALANCE IZQ / DER"
            PhasePageKind.POSITION_PCT -> "POSICIÓN"
            PhasePageKind.POSITION_TIME -> "TIEMPO SENTADO / DE PIE"
            PhasePageKind.POWER_INSTANT -> "POTENCIA INSTANTÁNEA"
            PhasePageKind.POWER_AVG -> "POTENCIA INST. / MEDIA"
            PhasePageKind.POWER_NORM -> "POTENCIA INST. / NORMALIZADA"
        }

        c.save()
        c.clipRect(left + 2f, top + 2f, right - 2f, footerTop - 1f)

        drawFixedHeaderBanner(
            c = c,
            left = left + sideInset,
            top = bannerTop,
            right = right - sideInset,
            heightPx = bannerH,
            page = page,
            title = headerTitle,
            accentColor = accent,
            theme = theme,
        )

        when (page) {
            PhasePageKind.FP -> {
                val lMain = if (config.showNowPpRange) anglesText(nowSnap.ppLeft) else deg(nowSnap.ppLeft?.arc)
                val rMain = if (config.showNowPpRange) anglesText(nowSnap.ppRight) else deg(nowSnap.ppRight?.arc)
                val lSub = if (config.showAvgPp) "MED: ${deg(ride?.ppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPp) "MED: ${deg(ride?.ppRight?.arc)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    ppLeftWarn, ppRightWarn, theme.avgPhase, theme,
                )
            }

            PhasePageKind.PPP -> {
                val lMain = if (config.showNowPppRange) anglesText(nowSnap.pppLeft) else deg(nowSnap.pppLeft?.arc)
                val rMain = if (config.showNowPppRange) anglesText(nowSnap.pppRight) else deg(nowSnap.pppRight?.arc)
                val lSub = if (config.showAvgPpp) "MED: ${deg(ride?.pppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPpp) "MED: ${deg(ride?.pppRight?.arc)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    pppLeftWarn, pppRightWarn, theme.avgPeak, theme,
                )
            }

            PhasePageKind.CADENCE -> {
                val cadNow = nowSnap.cadenceRpm?.let { "$it rpm" } ?: "— rpm"
                val avgRpm = state.avg3?.cadenceRpm ?: state.avg10?.cadenceRpm
                val cadAvg = avgRpm?.let { "MED: $it rpm" } ?: "MED: — rpm"
                val minTxt = if (thresholds.cadenceMinRpm > 0) "${thresholds.cadenceMinRpm}" else "—"
                val maxTxt = if (thresholds.cadenceMaxRpm > 0) "${thresholds.cadenceMaxRpm}" else "—"
                val cadTarget = "$minTxt–$maxTxt"
                val cadStatus = if (thresholds.cadenceEnabled) "OBJETIVO (RPM)" else "ALERTA OFF"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    cadNow, cadTarget, cadAvg, cadStatus,
                    cadWarn, false, theme.phase, theme,
                )
            }

            PhasePageKind.PCO -> {
                val lMm = nowSnap.pcoLeftMm?.toDouble()
                val rMm = nowSnap.pcoRightMm?.toDouble()
                val lMain = pcoDirectionalText(lMm)
                val rMain = pcoDirectionalText(rMm)
                val lSub = ride?.pcoLeft?.let { "MED: ${pcoDirectionalText(it)}" } ?: "MED: —"
                val rSub = ride?.pcoRight?.let { "MED: ${pcoDirectionalText(it)}" } ?: "MED: —"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    pcoLeftWarn, pcoRightWarn, theme.quiet, theme,
                    topReservePx = 14f,
                )
                drawPcoOffsetBar(c, RectF(leftCardLeft, cardsTop, leftCardRight, cardsBottom), lMm, isLeft = true, warn = pcoLeftWarn, theme = theme)
                drawPcoOffsetBar(c, RectF(rightCardLeft, cardsTop, rightCardRight, cardsBottom), rMm, isLeft = false, warn = pcoRightWarn, theme = theme)
            }

            PhasePageKind.BALANCE -> {
                val lMain = balLeft?.let { "$it %" } ?: "—"
                val rMain = balRight?.let { "$it %" } ?: "—"
                val avgBalR = state.avg3?.balanceRightPct ?: state.avg10?.balanceRightPct
                val avgBalL = avgBalR?.let { 100 - it }
                val lSub = avgBalL?.let { "MED: $it %" } ?: "MED: —"
                val rSub = avgBalR?.let { "MED: $it %" } ?: "MED: —"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    balWarn, balWarn, theme.quiet, theme,
                )
            }

            PhasePageKind.POSITION_PCT -> {
                val seatedS = state.nativeMetrics.seatedTimeS ?: ride?.seatedS ?: 0
                val standingS = state.nativeMetrics.standingTimeS ?: ride?.standingS ?: 0
                val totS = seatedS + standingS
                val standPct = if (totS > 0) ((standingS * 100.0) / totS).roundToInt().coerceIn(0, 100) else 0
                val seatPct = if (totS > 0) (100 - standPct).coerceIn(0, 100) else 0

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    if (totS > 0) "$seatPct %" else "—",
                    if (totS > 0) "$standPct %" else "—",
                    "SENTADO", "DE PIE",
                    false, false, theme.quiet, theme,
                )
            }

            PhasePageKind.POSITION_TIME -> {
                val seatedS = state.nativeMetrics.seatedTimeS ?: ride?.seatedS
                val standingS = state.nativeMetrics.standingTimeS ?: ride?.standingS

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    seatedS?.let { duration(it) } ?: "—",
                    standingS?.let { duration(it) } ?: "—",
                    "SENTADO", "DE PIE",
                    false, false, theme.quiet, theme,
                )
            }

            PhasePageKind.POWER_INSTANT -> {
                val fullLeft = left + sideInset
                val fullRight = right - sideInset
                val availH = max(24f, cardsBottom - cardsTop)
                val cardR = min(10f, max(6f, availH * 0.12f))

                drawCardSurface(
                    c = c,
                    left = fullLeft,
                    top = cardsTop,
                    right = fullRight,
                    bottom = cardsBottom,
                    radiusPx = cardR,
                    fillColor = if (powerInstWarn) theme.warningTint else theme.surfaceDeep,
                    borderColor = if (powerInstWarn) theme.warning else theme.grid,
                    borderWidthPx = if (powerInstWarn) 2.2f else 1.2f,
                    fillAlpha = 248,
                    borderAlpha = if (powerInstWarn) 255 else 140,
                )

                val pwText = nowSnap.powerW?.let { "$it W" } ?: "— W"
                val subText = if (config.powerAlertEnabled) "UMBRAL: ${config.powerMaxWatts} W" else "POTENCIA ACTIVA"
                val mainSz = fitTextSize(min(availH * 0.50f, 42f), 25f, pwText, (fullRight - fullLeft) * 0.88f, bold = true, condensed = true)
                val subSz = fitTextSize(min(availH * 0.24f, 18f), 14.5f, subText, (fullRight - fullLeft) * 0.88f, bold = true, condensed = true)

                val pairGap = max(2f, availH * 0.04f)
                val totalTextH = mainSz + pairGap + subSz
                val blockTop = cardsTop + (availH - totalTextH) * 0.5f
                val mainBaseline = blockTop + mainSz * 0.86f
                val subBaseline = mainBaseline + pairGap + subSz * 0.86f
                val centerX = (fullLeft + fullRight) * 0.5f

                c.drawText(pwText, centerX, mainBaseline, textPaint(if (powerInstWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
                c.drawText(subText, centerX, subBaseline, textPaint(if (powerInstWarn) theme.warning else theme.quiet, subSz, bold = true, condensed = true))
            }

            PhasePageKind.POWER_AVG -> {
                val instStr = nowSnap.powerW?.let { "$it W" } ?: "— W"
                val avgStr = state.nativeMetrics.avgPowerW?.let { "$it W" } ?: "— W"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    instStr, avgStr, "INSTANTÁNEA", "MEDIA",
                    powerInstWarn, powerAvgWarn, theme.quiet, theme,
                )
            }

            PhasePageKind.POWER_NORM -> {
                val instStr = nowSnap.powerW?.let { "$it W" } ?: "— W"
                val normStr = state.nativeMetrics.normalizedPowerW?.let { "$it W" } ?: "— W"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    instStr, normStr, "INSTANTÁNEA", "NORMALIZADA",
                    powerInstWarn, powerNormWarn, theme.quiet, theme,
                )
            }
        }

        drawPageGraphicIndicator(
            c = c,
            left = left + sideInset,
            top = graphicTop,
            right = right - sideInset,
            bottom = graphicBottom,
            page = page,
            accentColor = accent,
            theme = theme,
        )

        c.restore()

        val modeLabel = if (useAutoLoop) "AUTO-LOOP" else "TOQUE"
        val footerStr = "PAG ${pageIdx + 1}/$totalPages · $modeLabel"
        c.drawText(footerStr, (left + right) * 0.5f, footerBottom - 1f, textPaint(theme.quiet, 13f, bold = true, condensed = true))
    }

    private fun drawDualColumnValues(
        c: Canvas,
        leftCardLeft: Float,
        leftCardRight: Float,
        rightCardLeft: Float,
        rightCardRight: Float,
        leftCx: Float,
        rightCx: Float,
        colW: Float,
        topY: Float,
        bottomY: Float,
        leftMain: String,
        rightMain: String,
        leftSub: String,
        rightSub: String,
        leftWarn: Boolean,
        rightWarn: Boolean,
        subColor: Int,
        theme: Theme,
        topReservePx: Float = 0f,
    ) {
        val availH = max(24f, bottomY - topY)
        val maxW = max(24f, colW * 0.92f)
        val hasSub = leftSub.isNotEmpty() || rightSub.isNotEmpty()
        val cardR = min(10f, max(6f, availH * 0.12f))

        drawCardSurface(
            c = c,
            left = leftCardLeft,
            top = topY,
            right = leftCardRight,
            bottom = bottomY,
            radiusPx = cardR,
            fillColor = if (leftWarn) theme.warningTint else theme.surfaceDeep,
            borderColor = if (leftWarn) theme.warning else theme.grid,
            borderWidthPx = if (leftWarn) 2.2f else 1.2f,
            fillAlpha = 248,
            borderAlpha = if (leftWarn) 255 else 140,
        )

        drawCardSurface(
            c = c,
            left = rightCardLeft,
            top = topY,
            right = rightCardRight,
            bottom = bottomY,
            radiusPx = cardR,
            fillColor = if (rightWarn) theme.warningTint else theme.surfaceDeep,
            borderColor = if (rightWarn) theme.warning else theme.grid,
            borderWidthPx = if (rightWarn) 2.2f else 1.2f,
            fillAlpha = 248,
            borderAlpha = if (rightWarn) 255 else 140,
        )

        val innerTop = topY + 2f + topReservePx
        val innerBot = bottomY - 2f
        val innerH = max(18f, innerBot - innerTop)

        val subSz = if (hasSub) fitTextSize(min(innerH * 0.30f, 19.5f), 14.5f, maxOf(leftSub, rightSub), maxW, bold = true, condensed = true) else 0f
        val mainSz = fitTextSize(
            desiredPx = if (hasSub) min(innerH * 0.52f, 44f) else min(innerH * 0.58f, 50f),
            minPx = 22f, text = maxOf(leftMain, rightMain), maxWidth = maxW, bold = true, condensed = true,
        )

        val pairGap = if (hasSub) max(2f, innerH * 0.04f) else 0f
        val contentBlockH = if (hasSub) mainSz + pairGap + subSz else mainSz
        val blockTop = innerTop + max(0f, (innerH - contentBlockH) * 0.5f)
        val mainBaseline = blockTop + mainSz * 0.86f
        val subBaseline = mainBaseline + pairGap + subSz * 0.86f

        c.drawText(leftMain, leftCx, mainBaseline, textPaint(if (leftWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        c.drawText(rightMain, rightCx, mainBaseline, textPaint(if (rightWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))

        if (hasSub) {
            if (leftSub.isNotEmpty()) c.drawText(leftSub, leftCx, subBaseline, textPaint(if (leftWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
            if (rightSub.isNotEmpty()) c.drawText(rightSub, rightCx, subBaseline, textPaint(if (rightWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
        }
    }

    fun drawPedal(
        c: Canvas, rect: RectF, pcoMm: Double?, isLeft: Boolean, theme: Theme, textPx: Float,
        label: String = if (isLeft) "IZQ" else "DER",
        avgMm: Double? = null, pcoMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
    ) {
        val showDualLines = avgMm != null
        val colW = max(24f, rect.width() * 0.90f)
        val nowStr = pcoDirectionalText(pcoMm)
        val avgStr = avgMm?.let { "MED: ${pcoDirectionalText(it)}" } ?: ""
        val h = rect.height()

        val labelSize = fitTextSize(min(textPx * 0.54f, h * 0.12f), 10f, "EXT", colW * 0.34f, bold = true)
        val valueBaseSize = fitTextSize(if (showDualLines) min(textPx * 0.84f, h * 0.19f) else min(textPx * 0.86f, h * 0.24f), 12f, nowStr, colW, bold = true)
        val avgSize = if (showDualLines) fitTextSize(min(valueBaseSize * 0.76f, h * 0.145f), 10f, avgStr, colW, bold = true) else 0f

        val topPad = max(6f, labelSize * 0.42f)
        val botPad = max(16f, avgSize * 1.05f)
        val compactPedalH = max(12f, min(h * 0.15f, valueBaseSize * 0.78f))
        val textBlockH = if (showDualLines) valueBaseSize + avgSize * 1.15f else valueBaseSize
        val gapPedalToText = max(9f, valueBaseSize * 0.42f)
        val minTopForBody = rect.top + topPad + labelSize * 1.25f + 2f
        val maxBottomForBody = rect.bottom - botPad - textBlockH - gapPedalToText

        val bodyBottom = max(minTopForBody + 10f, maxBottomForBody)
        val bodyTop = max(minTopForBody, bodyBottom - compactPedalH)
        val topLabelY = bodyTop - max(2.5f, labelSize * 0.18f)

        val body = RectF(rect.left + rect.width() * 0.05f, bodyTop, rect.right - rect.width() * 0.05f, max(bodyTop + 10f, bodyBottom))
        if (body.height() < 6f || body.width() < 24f) return

        val nowOutOfRange = isPcoOutOfRange(pcoMm, pcoMaxMm, enabled = true)
        val avgOutOfRange = isPcoOutOfRange(avgMm, pcoMaxMm, enabled = true)

        val half = body.width() * 0.46f
        val scale = half / PCO_RANGE_MM
        fun xFor(mm: Double): Float {
            val outward = if (isLeft) -1f else 1f
            val clamped = mm.coerceIn(-PCO_RANGE_MM.toDouble(), PCO_RANGE_MM.toDouble())
            return body.centerX() + outward * (clamped * scale).toFloat()
        }

        val radius = min(body.height() * 0.32f, body.width() * 0.14f)
        c.drawRoundRect(body, radius, radius, fillPaint(theme.surface))
        c.drawRoundRect(body, radius, radius, strokePaint(theme.grid, max(1.8f, body.height() * 0.06f)))
        c.drawLine(body.centerX(), body.top + 2f, body.centerX(), body.bottom - 2f, strokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true))

        val leftTag = if (isLeft) "EXT (+)" else "INT (−)"
        val rightTag = if (isLeft) "INT (−)" else "EXT (+)"
        c.drawText(leftTag, body.left + 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.LEFT))
        c.drawText(rightTag, body.right - 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.RIGHT))
        c.drawText(label, body.centerX(), topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.CENTER))

        if (pcoMm != null) {
            val x = xFor(pcoMm)
            val rDot = max(5f, min(body.height() * 0.34f, 9f))
            val dotColor = if (nowOutOfRange) theme.warning else theme.text
            c.drawCircle(x, body.centerY(), rDot, fillPaint(dotColor))
            c.drawCircle(x, body.centerY(), rDot, strokePaint(theme.background, max(1.6f, rDot * 0.28f)))
        }

        val valueColor = when {
            pcoMm == null -> theme.quiet
            nowOutOfRange -> theme.warning
            else -> theme.text
        }
        val avgColor = if (avgOutOfRange) theme.warning else theme.phase
        val nowY = body.bottom + gapPedalToText + valueBaseSize * 0.90f
        val avgY = nowY + avgSize * 1.15f
        c.drawText(nowStr, body.centerX(), nowY, textPaint(valueColor, valueBaseSize, bold = true, align = Paint.Align.CENTER))
        if (showDualLines) {
            c.drawText(avgStr, body.centerX(), avgY, textPaint(avgColor, avgSize, bold = true, align = Paint.Align.CENTER))
        }
    }

    private fun drawRoadCyclistIcon(c: Canvas, iconRect: RectF, standing: Boolean, color: Int, gridColor: Int) {
        val w = iconRect.width()
        val h = iconRect.height()
        if (w < 10f || h < 10f) return

        val baseY = iconRect.bottom - h * 0.08f
        val wheelR = min(w * 0.17f, h * 0.24f)
        val rearX = iconRect.left + w * 0.18f + wheelR * 0.35f
        val frontX = iconRect.right - w * 0.18f - wheelR * 0.35f
        val wheelCy = baseY - wheelR

        val strokeW = max(1.6f, min(w, h) * 0.06f)
        c.drawCircle(rearX, wheelCy, wheelR, strokePaint(gridColor, strokeW * 0.9f))
        c.drawCircle(frontX, wheelCy, wheelR, strokePaint(gridColor, strokeW * 0.9f))

        val bbX = (rearX + frontX) * 0.52f
        val bbY = wheelCy + wheelR * 0.08f
        val seatPostTopX = rearX + (frontX - rearX) * 0.28f
        val seatPostTopY = wheelCy - wheelR * 1.55f
        val headTubeTopX = frontX - (frontX - rearX) * 0.16f
        val headTubeTopY = wheelCy - wheelR * 1.65f

        val framePath = Path().apply {
            moveTo(rearX, wheelCy)
            lineTo(bbX, bbY)
            lineTo(seatPostTopX, seatPostTopY)
            lineTo(headTubeTopX, headTubeTopY)
            lineTo(frontX, wheelCy)
            moveTo(seatPostTopX, seatPostTopY)
            lineTo(bbX, bbY)
        }
        c.drawPath(framePath, strokePaint(color, strokeW * 1.05f))

        val hipX = if (standing) seatPostTopX + w * 0.06f else seatPostTopX - w * 0.02f
        val hipY = if (standing) seatPostTopY - h * 0.14f else seatPostTopY - h * 0.05f
        val shoulderX = if (standing) headTubeTopX - w * 0.03f else headTubeTopX - w * 0.07f
        val shoulderY = if (standing) headTubeTopY - h * 0.20f else headTubeTopY - h * 0.17f
        val headR = max(2.6f, min(w, h) * 0.09f)
        val headX = shoulderX + w * 0.04f
        val headY = shoulderY - headR * 1.25f
        val handX = headTubeTopX + w * 0.045f
        val handY = headTubeTopY + h * 0.02f
        val footX = if (standing) bbX + w * 0.04f else bbX - w * 0.03f
        val footY = if (standing) bbY + wheelR * 0.28f else bbY + wheelR * 0.12f
        val kneeX = (hipX + footX) * 0.5f + w * 0.06f
        val kneeY = (hipY + footY) * 0.5f - h * 0.02f

        c.drawCircle(headX, headY, headR, fillPaint(color))
        val riderPath = Path().apply {
            moveTo(hipX, hipY)
            lineTo(shoulderX, shoulderY)
            lineTo(handX, handY)
            moveTo(hipX, hipY)
            lineTo(kneeX, kneeY)
            lineTo(footX, footY)
        }
        c.drawPath(riderPath, strokePaint(color, strokeW * 1.25f))
    }

    fun drawPosition(c: Canvas, rect: RectF, position: RiderPosition?, ride: SegmentSummary?, theme: Theme, textPx: Float) {
        if (rect.width() <= 8f || rect.height() <= 8f) return
        val standing = position?.isStanding == true
        val postureColor = when {
            position == null -> theme.quiet
            standing -> theme.standing
            else -> theme.seated
        }
        val postureWord = when (position) {
            null -> "—"
            RiderPosition.SEATED, RiderPosition.TRANSITION_TO_SEATED -> "SENTADO"
            RiderPosition.STANDING, RiderPosition.TRANSITION_TO_STANDING -> "DE PIE"
        }

        val seatedSec = max(0, ride?.seatedS ?: 0)
        val standingSec = max(0, ride?.standingS ?: 0)
        val totalSec = seatedSec + standingSec
        val hasSessionData = ride != null && totalSec > 0

        val seatedPct = if (hasSessionData) {
            val rawStand = ride.standingPct ?: ((standingSec.toDouble() * 100.0) / totalSec)
            (100.0 - rawStand).coerceIn(0.0, 100.0)
        } else 0.0
        val standingPct = if (hasSessionData) (100.0 - seatedPct).coerceIn(0.0, 100.0) else 0.0

        val padX = max(6f, rect.width() * 0.04f)
        val contentW = max(24f, rect.width() - padX * 2f)
        val h = rect.height()
        val compactBox = h < textPx * 5.2f

        val postureSize = fitTextSize(min(h * 0.18f, max(13f, textPx * 0.66f)), 11.5f, postureWord, contentW * 0.68f, bold = true)
        val twoLineBandH = max(postureSize * 1.85f, min(h * 0.28f, if (compactBox) 42f else 56f))
        val iconH = min(twoLineBandH * 0.78f, if (compactBox) 30f else 44f)
        val iconW = min(contentW * 0.27f, iconH * 1.42f)

        val barH = if (hasSessionData) max(7f, min(if (compactBox) 10f else 14f, h * 0.082f)) else 0f
        val barGapTop = if (compactBox) max(6f, h * 0.035f) else max(5f, h * 0.025f)
        val barGapBot = if (hasSessionData) (if (compactBox) max(3f, h * 0.018f) else max(4f, h * 0.03f)) else 0f

        val topPad = if (compactBox) max(2f, h * 0.012f) else max(4f, h * 0.025f)
        val botPad = if (compactBox) max(2f, h * 0.012f) else max(3f, h * 0.02f)
        val metricsAreaH = max(28f, h - (topPad + twoLineBandH + barGapTop + barH + barGapBot + botPad))
        val colGap = max(6f, contentW * 0.03f)
        val colW = (contentW - colGap) * 0.5f

        val seatedTimeStr = if (hasSessionData) readableDuration(seatedSec) else "—"
        val standingTimeStr = if (hasSessionData) readableDuration(standingSec) else "—"
        val seatedSubStr = if (hasSessionData) String.format(Locale.US, "%.0f%% tiempo", seatedPct) else "Sin datos"
        val standCount = ride?.standCount ?: 0
        val vecesWord = if (standCount == 1) "vez" else "veces"
        val standingSubStr = if (hasSessionData) String.format(Locale.US, "%.0f%% · %d %s", standingPct, standCount, vecesWord) else "0 veces"

        val colTitleSize = fitTextSize(min(metricsAreaH * 0.25f, max(10.5f, textPx * 0.54f)), 9.5f, "SENTADO", colW * 0.96f, bold = true)
        val timeValueSize = fitTextSize(min(metricsAreaH * 0.40f, max(13f, textPx * 0.84f)), 11f, "52m 10s", colW * 0.96f, bold = true)
        val subMetricSize = fitTextSize(min(metricsAreaH * 0.25f, max(10.5f, textPx * 0.54f)), 9f, standingSubStr, colW * 0.98f, bold = true, condensed = true)

        c.save()
        c.clipRect(rect)

        var cursorY = rect.top + topPad
        val bandRect = RectF(rect.left + padX, cursorY, rect.right - padX, cursorY + twoLineBandH)
        val textZoneRight = bandRect.right - iconW - max(6f, contentW * 0.02f)
        val textZoneCenterX = (bandRect.left + textZoneRight) * 0.5f
        c.drawText(postureWord, textZoneCenterX, bandRect.centerY() + postureSize * 0.35f, textPaint(postureColor, postureSize, bold = true))
        val iconRect = RectF(bandRect.right - iconW, bandRect.centerY() - iconH * 0.5f, bandRect.right, bandRect.centerY() + iconH * 0.5f)
        drawRoadCyclistIcon(c, iconRect, standing = standing, color = postureColor, gridColor = theme.grid)
        cursorY += twoLineBandH + barGapTop

        if (hasSessionData && barH > 0f) {
            val barRect = RectF(rect.left + padX, cursorY, rect.right - padX, cursorY + barH)
            val cornerR = barH * 0.45f
            c.drawRoundRect(barRect, cornerR, cornerR, fillPaint(theme.surface))
            val seatedW = barRect.width() * (seatedPct / 100.0).toFloat().coerceIn(0f, 1f)
            val standingW = barRect.width() * (standingPct / 100.0).toFloat().coerceIn(0f, 1f)
            val clipPath = Path().apply { addRoundRect(barRect, cornerR, cornerR, Path.Direction.CW) }
            c.save()
            c.clipPath(clipPath)
            if (seatedW > 0.5f) c.drawRect(RectF(barRect.left, barRect.top, barRect.left + seatedW, barRect.bottom), fillPaint(theme.seated, alpha = 240))
            if (standingW > 0.5f) c.drawRect(RectF(barRect.right - standingW, barRect.top, barRect.right, barRect.bottom), fillPaint(theme.standing, alpha = 240))
            c.restore()
            c.drawRoundRect(barRect, cornerR, cornerR, strokePaint(theme.grid, 1.3f))
            cursorY = barRect.bottom + barGapBot
        }

        val leftCenterX = rect.left + padX + colW * 0.5f
        val rightCenterX = rect.right - padX - colW * 0.5f
        val sepX = leftCenterX + colW * 0.5f + colGap * 0.5f
        val availMetricsH = max(24f, rect.bottom - botPad - cursorY)
        val rawBlockH = colTitleSize + timeValueSize + subMetricSize
        val interGap = max(1f, (availMetricsH - rawBlockH) * (if (compactBox) 0.22f else 0.35f))

        val rowTitleY = cursorY + colTitleSize * 0.88f
        val rowTimeY = rowTitleY + interGap + timeValueSize * 0.90f
        val rowSubY = min(rect.bottom - botPad, rowTimeY + interGap + subMetricSize * 0.90f)

        c.drawText("SENTADO", leftCenterX, rowTitleY, textPaint(theme.seated, colTitleSize, bold = true))
        c.drawText("DE PIE", rightCenterX, rowTitleY, textPaint(theme.standing, colTitleSize, bold = true))
        c.drawLine(sepX, rowTitleY - colTitleSize * 0.72f, sepX, min(rect.bottom - botPad, rowSubY + subMetricSize * 0.15f), strokePaint(theme.grid, 1.1f, alpha = 160))
        c.drawText(seatedTimeStr, leftCenterX, rowTimeY, textPaint(theme.text, timeValueSize, bold = true))
        c.drawText(standingTimeStr, rightCenterX, rowTimeY, textPaint(theme.text, timeValueSize, bold = true))
        c.drawText(seatedSubStr, leftCenterX, rowSubY, textPaint(theme.quiet, subMetricSize, bold = true, condensed = true))
        c.drawText(standingSubStr, rightCenterX, rowSubY, textPaint(theme.quiet, subMetricSize, bold = true, condensed = true))

        c.restore()
    }

    fun drawMessage(c: Canvas, rect: RectF, message: String, theme: Theme, textPx: Float, color: Int = theme.quiet) {
        if (rect.width() <= 12f || rect.height() <= 12f) return
        val maxLineW = max(16f, rect.width() * 0.88f)
        val maxCap = max(12f, min(rect.height() * 0.18f, rect.width() * 0.11f))
        var baseSize = max(11f, min(maxCap, textPx * 0.42f))
        val words = message.split(" ")
        val longestWord = words.maxByOrNull { it.length } ?: message
        baseSize = fitTextSize(baseSize, 10f, longestWord, maxLineW, bold = true, condensed = true)

        var lines = emptyList<String>()
        while (baseSize >= 10f) {
            val measureP = textPaint(color, baseSize, bold = true, condensed = true)
            val built = mutableListOf<String>()
            var cur = ""
            for (w in words) {
                val t = if (cur.isEmpty()) w else "$cur $w"
                if (measureP.measureText(t) > maxLineW && cur.isNotEmpty()) {
                    built += cur
                    cur = w
                } else {
                    cur = t
                }
            }
            if (cur.isNotEmpty()) built += cur
            val lh = baseSize * 1.22f
            if (built.size * lh <= rect.height() * 0.90f || baseSize <= 10f) {
                lines = built
                break
            }
            baseSize *= 0.92f
        }

        c.save()
        c.clipRect(rect)
        val p = textPaint(color, baseSize, bold = true, condensed = true)
        val lh = baseSize * 1.22f
        var y = rect.centerY() - ((lines.size - 1) * lh) * 0.5f + baseSize * 0.35f
        for (l in lines) {
            c.drawText(l, rect.centerX(), y, p)
            y += lh
        }
        c.restore()
    }

    fun renderField(
        kind: FieldKind, state: LiveState, widthPx: Int, heightPx: Int, textPx: Float,
        night: Boolean, phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
    ): Bitmap {
        val w0 = max(40, widthPx)
        val h0 = max(30, heightPx)
        val s = min(1.0, sqrt(MAX_PIXELS.toDouble() / (w0.toDouble() * h0))).toFloat()
        val bmp = Bitmap.createBitmap(max(1, (w0 * s).toInt()), max(1, (h0 * s).toInt()), Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        val theme = Theme(night)
        c.drawColor(theme.background)
        c.scale(s, s)
        drawFieldContent(c, kind, state, w0.toFloat(), h0.toFloat(), textPx, theme, phaseConfig, thresholds)
        return bmp
    }

    fun drawFieldContent(
        c: Canvas, kind: FieldKind, state: LiveState, w: Float, h: Float, textPx: Float,
        theme: Theme, phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val area = RectF(0f, 0f, w, h)
        val msg = statusMessage(state.status)
        if (msg != null) {
            drawMessage(c, area, msg, theme, textPx, if (state.status == AntLinkStatus.NO_CHANNEL) theme.warning else theme.quiet)
            return
        }
        val nowSnap: Snapshot = state.now
        when (kind) {
            FieldKind.PHASE, FieldKind.FULL -> drawPhaseField(c, area, state, theme, textPx, phaseConfig, thresholds)
            FieldKind.ROTARY -> {
                val padX = max(6f, w * 0.02f)
                drawRotaryBlock(
                    c = c, left = area.left + padX, top = area.top + 2f,
                    right = area.right - padX, bottom = area.bottom - max(4f, h * 0.02f),
                    state = state, config = phaseConfig, thresholds = thresholds,
                    theme = theme, textPx = textPx,
                )
            }
            FieldKind.PCO -> drawPedalPair(
                c, area, nowSnap.pcoLeftMm?.toDouble(), nowSnap.pcoRightMm?.toDouble(), theme, textPx,
                avgLeft = state.ride?.pcoLeft, avgRight = state.ride?.pcoRight,
                pcoLeftMaxMm = thresholds.pcoLeftMaxMm, pcoRightMaxMm = thresholds.pcoRightMaxMm,
            )
            FieldKind.POSITION -> drawPosition(c, area, nowSnap.position, state.ride, theme, textPx)
        }
    }

    fun drawCrankPair(
        c: Canvas, area: RectF, data: Snapshot, theme: Theme, textPx: Float,
        showAngles: Boolean = false, thresholds: WarningThresholds = WarningThresholds(),
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    ) {
        val ppLeftWarn = isArcOutOfStandardRange(data.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct, thresholds.arcsEnabled)
        val ppRightWarn = isArcOutOfStandardRange(data.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct, thresholds.arcsEnabled)
        val pppLeftWarn = isArcOutOfStandardRange(data.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct, thresholds.arcsEnabled)
        val pppRightWarn = isArcOutOfStandardRange(data.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct, thresholds.arcsEnabled)

        val halfW = area.width() / 2f
        val availH = max(14f, area.height())
        val r = max(28f, min(halfW * 0.44f, availH * 0.43f))
        val cy = area.top + availH * 0.50f

        drawSingleCrankSlot(c, area.left, area.top, halfW, area.height(), area.left + halfW * 0.5f, cy, r, data.ppLeft, data.pppLeft, "I", theme, textPx, showAngles, ppWarning = ppLeftWarn, pppWarning = pppLeftWarn, style = style)
        drawSingleCrankSlot(c, area.left + halfW, area.top, halfW, area.height(), area.left + halfW * 1.5f, cy, r, data.ppRight, data.pppRight, "D", theme, textPx, showAngles, ppWarning = ppRightWarn, pppWarning = pppRightWarn, style = style)
    }

    private fun drawSingleCrankSlot(
        c: Canvas, slotLeft: Float, slotTop: Float, slotW: Float, slotH: Float,
        cx: Float, cy: Float, r: Float, pp: Angles?, ppp: Angles?, label: String,
        theme: Theme, textPx: Float, showAngles: Boolean,
        ppWarning: Boolean = false, pppWarning: Boolean = false,
        innerFillColor: Int? = null, innerTextColor: Int? = null,
        innerCustomText: String? = null,
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    ) {
        c.save()
        c.clipRect(slotLeft, slotTop, slotLeft + slotW, slotTop + slotH)
        drawCrank(
            c, cx, cy, r, pp, ppp, label, theme, textPx, showAngles, slotW * 0.94f,
            ppWarning, pppWarning, innerFillColor, innerTextColor, innerCustomText, style,
        )
        c.restore()
    }

    fun drawPedalPair(
        c: Canvas, area: RectF, left: Double?, right: Double?, theme: Theme, textPx: Float,
        avgLeft: Double? = null, avgRight: Double? = null,
        pcoLeftMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
        pcoRightMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
    ) {
        val halfW = area.width() / 2f
        val pad = halfW * 0.03f
        drawPedal(c, RectF(area.left + pad, area.top, area.left + halfW - pad, area.bottom), left, true, theme, textPx, avgMm = avgLeft, pcoMaxMm = pcoLeftMaxMm)
        drawPedal(c, RectF(area.left + halfW + pad, area.top, area.right - pad, area.bottom), right, false, theme, textPx, avgMm = avgRight, pcoMaxMm = pcoRightMaxMm)
    }

    const val PCO_RANGE_MM = 15f
}