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
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.PowerSecondaryMode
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
    val leftBoxFill = if (night) Color.rgb(14, 28, 42) else Color.rgb(214, 232, 246)
    val rightBoxFill = if (night) Color.rgb(34, 22, 16) else Color.rgb(246, 226, 210)
    val leftBoxBorder = if (night) Color.rgb(52, 138, 196) else Color.rgb(24, 112, 168)
    val rightBoxBorder = if (night) Color.rgb(196, 114, 48) else Color.rgb(186, 86, 18)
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

enum class PhasePageKind(val fieldId: DynamicFieldId) {
    POWER(DynamicFieldId.POWER),
    BALANCE(DynamicFieldId.BALANCE),
    CADENCE(DynamicFieldId.CADENCE),
    PCO(DynamicFieldId.PCO),
    POSITION(DynamicFieldId.POSITION),
    SMOOTHNESS(DynamicFieldId.SMOOTHNESS),
    TORQUE_EFFICIENCY(DynamicFieldId.TORQUE_EFFICIENCY),
    FP(DynamicFieldId.POWER_PHASE),
    PPP(DynamicFieldId.PEAK_POWER_PHASE),
}

object DynamicsPainter {

    private const val MAX_PIXELS = 180_000
    private const val DEFAULT_REFERENCE_FTP_W = 280

    private val sansRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val condensedBold: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val dashEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)

    private fun makeTextPaint(
        color: Int,
        sizePx: Float,
        bold: Boolean = false,
        condensed: Boolean = false,
        align: Paint.Align = Paint.Align.CENTER,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizePx
        textAlign = align
        typeface = when {
            condensed -> condensedBold
            bold -> sansBold
            else -> sansRegular
        }
    }

    private fun makeStrokePaint(
        color: Int,
        width: Float,
        dashed: Boolean = false,
        alpha: Int = 255,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
        strokeWidth = width
        this.alpha = alpha
        pathEffect = if (dashed) dashEffect else null
    }

    private fun makeFillPaint(color: Int, alpha: Int = 255): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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

    private fun formatPct(v: Double?): String =
        v?.takeIf { it.isFinite() }?.let { "${it.roundToInt()} %" } ?: "— %"

    private fun ftpPctText(powerW: Int?, ftpW: Int = DEFAULT_REFERENCE_FTP_W): String {
        val p = powerW ?: return "%FTP: —"
        if (ftpW <= 0) return "%FTP: —"
        val pct = ((p * 100.0) / ftpW).roundToInt()
        return "$pct% FTP"
    }

    private fun powerZoneText(powerW: Int?, ftpW: Int = DEFAULT_REFERENCE_FTP_W): String {
        val p = powerW ?: return "Z—"
        if (ftpW <= 0) return "Z—"
        val ratio = p.toDouble() / ftpW.toDouble()
        val zone = when {
            ratio < 0.55 -> 1
            ratio < 0.75 -> 2
            ratio < 0.90 -> 3
            ratio < 1.05 -> 4
            ratio < 1.20 -> 5
            else -> 6
        }
        return "Z$zone"
    }

    private fun powerSecondarySummary(powerW: Int?, mode: PowerSecondaryMode): Pair<String, String> =
        when (mode) {
            PowerSecondaryMode.NONE -> "" to ""
            PowerSecondaryMode.ONE_FTP_PCT -> ftpPctText(powerW) to ""
            PowerSecondaryMode.ONE_ZONE -> powerZoneText(powerW) to ""
            PowerSecondaryMode.TWO_BOTH -> ftpPctText(powerW) to powerZoneText(powerW)
        }

    private fun arcSecondaryLines(
        currentArc: Angles?,
        avgArc: Angles?,
        mode: ArcSecondaryMode,
        lengthPrefix: String,
    ): Pair<String, String> {
        val avgStr = avgArc?.let { "MED: ${deg(it.arc)}" } ?: "MED: —"
        val lenStr = currentArc?.let { "$lengthPrefix: ${deg(it.arc)}" } ?: "$lengthPrefix: —"
        return when (mode) {
            ArcSecondaryMode.NONE -> "" to ""
            ArcSecondaryMode.ONE_AVG -> avgStr to ""
            ArcSecondaryMode.ONE_LENGTH -> lenStr to ""
            ArcSecondaryMode.TWO_BOTH -> avgStr to lenStr
        }
    }

    private fun pageKindForField(field: DynamicFieldId): PhasePageKind = when (field) {
        DynamicFieldId.POWER -> PhasePageKind.POWER
        DynamicFieldId.BALANCE -> PhasePageKind.BALANCE
        DynamicFieldId.CADENCE -> PhasePageKind.CADENCE
        DynamicFieldId.PCO -> PhasePageKind.PCO
        DynamicFieldId.POSITION -> PhasePageKind.POSITION
        DynamicFieldId.SMOOTHNESS -> PhasePageKind.SMOOTHNESS
        DynamicFieldId.TORQUE_EFFICIENCY -> PhasePageKind.TORQUE_EFFICIENCY
        DynamicFieldId.POWER_PHASE -> PhasePageKind.FP
        DynamicFieldId.PEAK_POWER_PHASE -> PhasePageKind.PPP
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
        val orderedEnabledFields = config.dynamicFieldOrder.filter { config.enabledDynamicFields.contains(it) }
        val pages = orderedEnabledFields.map { pageKindForField(it) }
        return pages.ifEmpty { listOf(PhasePageKind.POWER) }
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

    fun resolveActivePageAtIndex(
        config: PhaseDisplayConfig,
        pageIndex: Int,
    ): Pair<PhasePageKind, Int> {
        val pages = buildEnabledPages(config)
        val total = pages.size
        val idx = ((pageIndex % total) + total) % total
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
        val p = makeTextPaint(Color.WHITE, sz, bold = bold, condensed = condensed)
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
        val p = makeFillPaint(fillColor, alpha = fillAlpha)
        if (secondColor != null) {
            p.shader = LinearGradient(left, top, right, bottom, fillColor, secondColor, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(rect, radiusPx, radiusPx, p)
        p.shader = null
        c.drawRoundRect(rect, radiusPx, radiusPx, makeStrokePaint(borderColor, borderWidthPx, alpha = borderAlpha))
    }

    private fun drawPageSymbol(
        c: Canvas,
        page: PhasePageKind,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Int,
    ) {
        val r = max(8f, sizePx * 0.45f)
        val sw = max(2.4f, sizePx * 0.14f)
        when (page) {
            PhasePageKind.FP -> {
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -140f, 220f, false, makeStrokePaint(color, sw))
                c.drawCircle(cx, cy, max(2.8f, r * 0.25f), makeFillPaint(color))
            }
            PhasePageKind.PPP, PhasePageKind.POWER -> {
                val path = Path().apply {
                    moveTo(cx + r * 0.25f, cy - r)
                    lineTo(cx - r * 0.55f, cy + r * 0.08f)
                    lineTo(cx + r * 0.05f, cy + r * 0.08f)
                    lineTo(cx - r * 0.25f, cy + r)
                    lineTo(cx + r * 0.55f, cy - r * 0.08f)
                    lineTo(cx - r * 0.05f, cy - r * 0.08f)
                    close()
                }
                c.drawPath(path, makeFillPaint(color))
            }
            PhasePageKind.BALANCE -> {
                c.drawLine(cx, cy - r, cx, cy + r, makeStrokePaint(color, sw))
                c.drawLine(cx - r, cy - r * 0.35f, cx + r, cy - r * 0.35f, makeStrokePaint(color, sw))
                c.drawLine(cx - r * 0.55f, cy + r, cx + r * 0.55f, cy + r, makeStrokePaint(color, sw))
            }
            PhasePageKind.CADENCE, PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> {
                c.drawCircle(cx, cy, r * 0.78f, makeStrokePaint(color, sw))
                c.drawLine(cx - r * 0.55f, cy + r * 0.55f, cx + r * 0.65f, cy - r * 0.65f, makeStrokePaint(color, sw))
            }
            PhasePageKind.PCO -> {
                c.drawLine(cx - r, cy, cx + r, cy, makeStrokePaint(color, sw))
                c.drawCircle(cx, cy, max(3.2f, r * 0.42f), makeFillPaint(color))
            }
            PhasePageKind.POSITION -> {
                val wr = max(2.8f, r * 0.38f)
                c.drawCircle(cx - r * 0.52f, cy + r * 0.35f, wr, makeStrokePaint(color, sw * 0.95f))
                c.drawCircle(cx + r * 0.52f, cy + r * 0.35f, wr, makeStrokePaint(color, sw * 0.95f))
                c.drawLine(cx - r * 0.52f, cy + r * 0.35f, cx, cy - r * 0.35f, makeStrokePaint(color, sw * 0.95f))
                c.drawLine(cx, cy - r * 0.35f, cx + r * 0.52f, cy + r * 0.35f, makeStrokePaint(color, sw * 0.95f))
            }
        }
    }

    private fun drawFixedHeaderBanner(
        c: Canvas, left: Float, top: Float, right: Float, heightPx: Float,
        page: PhasePageKind, title: String, accentColor: Int, theme: Theme,
    ) {
        val bannerRect = RectF(left, top, right, top + heightPx)
        c.drawRoundRect(bannerRect, 9f, 9f, makeFillPaint(accentColor, alpha = 52))
        c.drawRoundRect(bannerRect, 9f, 9f, makeStrokePaint(accentColor, 1.8f, alpha = 210))

        val iconSz = 32f
        val iconCx = left + 25f
        val iconCy = top + heightPx * 0.5f
        drawPageSymbol(c, page, iconCx, iconCy, iconSz, accentColor)

        val textLeft = left + 50f
        val maxTextW = max(32f, right - textLeft - 8f)
        val fittedSz = fitTextSize(34f, 22f, title, maxTextW, bold = true, condensed = true)
        val tp = makeTextPaint(theme.text, fittedSz, bold = true, condensed = true, align = Paint.Align.LEFT)
        c.save()
        c.clipRect(textLeft, top + 1f, right - 6f, top + heightPx - 1f)
        c.drawText(title, textLeft, top + heightPx * 0.5f + fittedSz * 0.35f, tp)
        c.restore()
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
            makeStrokePaint(color, 2.2f, alpha = 240),
        )

        val radialOffset = if (isOuterArc) {
            arcRadius + fontSize * 0.72f + 4f
        } else {
            max(15f, arcRadius - fontSize * 0.66f - 3f)
        }

        val tangentSign = if (isStartTip) -1f else 1f
        val tangentShift = fontSize * 0.20f * tangentSign
        val tx = -sinA * tangentShift
        val ty = cosA * tangentShift

        val px = cx + radialOffset * cosA + tx
        val py = cy + radialOffset * sinA + ty
        val p = makeTextPaint(color, fontSize, bold = true, condensed = true)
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
        val fillBg = innerFillColor ?: theme.surfaceDeep
        c.drawCircle(cx, cy, innerFillR, makeFillPaint(fillBg, alpha = 248))

        if (style == DynamicCycleStyle.CONCENTRIC_HALO) {
            val haloBorderColor = if (anyWarning) theme.warning else theme.phase
            c.drawCircle(cx, cy, innerFillR, makeStrokePaint(haloBorderColor, 2.4f, alpha = 225))
        }

        val outerTrackR = safeR - outerRingW * 0.5f
        c.drawCircle(cx, cy, outerTrackR, makeStrokePaint(theme.grid, outerRingW * 0.52f, alpha = 85))
        c.drawCircle(cx, cy, innerRingR, makeStrokePaint(theme.grid, innerRingW * 0.52f, alpha = 75))

        val ppColor = if (ppWarning) theme.warning else theme.phase
        if (pp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(pp)

            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val sectorR = outerTrackR + outerRingW * 0.42f
                val sectorPath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(RectF(cx - sectorR, cy - sectorR, cx + sectorR, cy + sectorR), startDeg, sweepDeg, false)
                    close()
                }
                c.drawPath(sectorPath, makeFillPaint(ppColor, alpha = if (ppWarning) 95 else 56))
            }

            c.drawArc(RectF(cx - outerTrackR, cy - outerTrackR, cx + outerTrackR, cy + outerTrackR), startDeg, sweepDeg, false, makeStrokePaint(ppColor, outerRingW, alpha = 255))

            if (showAngles) {
                val degSz = max(19f, min(25f, safeR * 0.29f))
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.start, "${pp.start.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = true)
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.end, "${pp.end.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = false)
            }
        }

        val pppColor = if (pppWarning) theme.warning else theme.peak
        if (ppp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(ppp)

            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val innerSectorR = innerRingR + innerRingW * 0.40f
                val innerSectorPath = Path().apply {
                    moveTo(cx, cy)
                    arcTo(RectF(cx - innerSectorR, cy - innerSectorR, cx + innerSectorR, cy + innerSectorR), startDeg, sweepDeg, false)
                    close()
                }
                c.drawPath(innerSectorPath, makeFillPaint(pppColor, alpha = if (pppWarning) 105 else 68))
            }

            c.drawArc(RectF(cx - innerRingR, cy - innerRingR, cx + innerRingR, cy + innerRingR), startDeg, sweepDeg, false, makeStrokePaint(pppColor, innerRingW, alpha = 255))

            if (showAngles) {
                val pppDegSz = max(17f, min(22.5f, safeR * 0.25f))
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.start, "${ppp.start.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = true)
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.end, "${ppp.end.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = false)
            }
        }

        val mainText = innerCustomText ?: label
        if (mainText.isNotEmpty()) {
            val maxW = min(maxTextWidth, innerFillR * 1.35f)
            val textColor = innerTextColor ?: theme.text
            val mainSize = fitTextSize(
                desiredPx = min(innerFillR * 0.90f, textPx * 1.70f),
                minPx = max(21f, innerFillR * 0.56f),
                text = mainText, maxWidth = maxW, bold = true, condensed = true,
            )
            val mainPaint = makeTextPaint(textColor, mainSize, bold = true, condensed = true)
            c.drawText(mainText, cx, cy + mainPaint.textSize * 0.35f, mainPaint)
        }
    }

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

        val headerSz = 23f
        val valSz = min(48f, max(34f, h * 0.62f))
        val headerY = rect.top + headerSz * 0.94f + 2f
        val valY = rect.bottom - max(3f, h * 0.06f)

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
            c.clipRect(cardLeft + 2f, rect.top + 1f, cardRight - 2f, rect.bottom - 1f)

            val rawVal = formatMetricValue(m, state)
            val headerTitle = metricHeaderLabel(m)
            val tagColor = when {
                outOfRange -> theme.warning
                m == BottomStripMetric.HEART_RATE -> theme.warning
                else -> theme.quiet
            }
            val valColor = if (outOfRange) theme.warning else theme.text

            val innerMaxW = max(14f, cardW - 6f)
            val fittedHeaderSz = fitTextSize(headerSz, 17f, headerTitle, innerMaxW, bold = true, condensed = true)
            c.drawText(headerTitle, cardCx, headerY, makeTextPaint(tagColor, fittedHeaderSz, bold = true, condensed = true))

            val fittedValSz = fitTextSize(valSz, 24f, rawVal, innerMaxW, bold = true, condensed = true)
            c.drawText(rawVal, cardCx, valY, makeTextPaint(valColor, fittedValSz, bold = true, condensed = true))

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

        val totalW = area.width()
        val totalH = area.height()
        if (totalW <= 24f || totalH <= 24f) return

        val padX = max(4f, totalW * 0.012f)
        val topStripMetrics = config.topStripMetrics
            .distinct()
            .take(BottomStripMetric.MAX_STRIP_METRICS)
            .ifEmpty { BottomStripMetric.DEFAULT_TOP_STRIP }
        val botStripMetrics = config.bottomStripMetrics
            .distinct()
            .filter { !topStripMetrics.contains(it) }
            .take(BottomStripMetric.MAX_STRIP_METRICS)
            .ifEmpty {
                BottomStripMetric.DEFAULT_BOTTOM_STRIP.filter { !topStripMetrics.contains(it) }
            }

        val stripRowH = max(62f, min(72f, totalH * 0.195f))
        val stripGap = 4f

        val topRowTop = area.top + 2f
        val topRowBottom = topRowTop + stripRowH

        val botRowBottom = area.bottom - 2f
        val botRowTop = botRowBottom - stripRowH

        val dialsTop = topRowBottom + stripGap + 2f
        val dialsBottom = botRowTop - stripGap - 2f
        val dialsH = max(60f, dialsBottom - dialsTop)

        val halfW = totalW * 0.5f
        val cy = dialsTop + dialsH * 0.50f
        val maxSideR = halfW * 0.44f
        val r = max(32f, min(maxSideR, dialsH * 0.45f))
        val inwardShift = min(max(4f, halfW * 0.5f - r - 8f), halfW * 0.09f)

        drawMetricCardsRow(
            c = c,
            rect = RectF(area.left + padX, topRowTop, area.right - padX, topRowBottom),
            metrics = topStripMetrics,
            state = state,
            config = config,
            theme = theme,
        )

        drawSingleCrankSlot(
            c = c, slotLeft = area.left, slotTop = dialsTop, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 0.5f + inwardShift, cy = cy, r = r,
            pp = nowSnap.ppLeft, ppp = nowSnap.pppLeft, label = "I",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppLeftWarn, pppWarning = pppLeftWarn,
            innerFillColor = null,
            innerTextColor = theme.text,
            innerCustomText = "I",
            style = config.dynamicCycleStyle,
        )

        drawSingleCrankSlot(
            c = c, slotLeft = area.left + halfW, slotTop = dialsTop, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 1.5f - inwardShift, cy = cy, r = r,
            pp = nowSnap.ppRight, ppp = nowSnap.pppRight, label = "D",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppRightWarn, pppWarning = pppRightWarn,
            innerFillColor = null,
            innerTextColor = theme.text,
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
        theme: Theme, textPx: Float, activePageIndex: Int? = null,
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

        val resolvedIdx = activePageIndex ?: config.manualPageIndex
        val (activePage, pageIdx) = resolveActivePageAtIndex(config, resolvedIdx)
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

    private fun drawPcoBottomBar(
        c: Canvas,
        boxRect: RectF,
        pcoMm: Double?,
        isLeft: Boolean,
        warn: Boolean,
        theme: Theme,
    ) {
        val barW = max(36f, boxRect.width() * 0.86f)
        val barH = max(11f, min(14f, boxRect.height() * 0.17f))
        val barCx = boxRect.centerX()
        val barCy = boxRect.bottom - barH * 0.5f - 6f
        val barRect = RectF(barCx - barW * 0.5f, barCy - barH * 0.5f, barCx + barW * 0.5f, barCy + barH * 0.5f)
        val r = barH * 0.45f

        c.drawRoundRect(barRect, r, r, makeFillPaint(theme.surface))
        c.drawRoundRect(barRect, r, r, makeStrokePaint(theme.grid, 1.4f))
        c.drawLine(barCx, barRect.top + 1.5f, barCx, barRect.bottom - 1.5f, makeStrokePaint(theme.text, 1.4f, dashed = true, alpha = 170))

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
                    r * 0.75f,
                    r * 0.75f,
                    makeFillPaint(activeColor, alpha = 150),
                )
            }

            val dotX = barCx + offsetPx
            val dotR = max(4.8f, barH * 0.48f)
            c.drawCircle(dotX, barCy, dotR, makeFillPaint(activeColor))
            c.drawCircle(dotX, barCy, dotR, makeStrokePaint(Color.WHITE, 1.5f))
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
            PhasePageKind.POSITION, PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> false
            PhasePageKind.POWER -> powerInstWarn || powerAvgWarn || powerNormWarn
        }

        val accent = when (page) {
            PhasePageKind.FP -> theme.phase
            PhasePageKind.PPP -> theme.peak
            PhasePageKind.BALANCE -> theme.phase
            PhasePageKind.CADENCE -> theme.pcoNeg
            PhasePageKind.PCO -> theme.pcoNeg
            PhasePageKind.POSITION -> theme.seated
            PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> theme.phase
            PhasePageKind.POWER -> theme.peak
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

        val bannerH = 44f
        val bannerTop = top + 3f
        val footerH = 14f
        val footerBottom = bottom - 2f
        val footerTop = footerBottom - footerH

        val isPcoPage = page == PhasePageKind.PCO
        val availBoxH = max(24f, footerTop - (bannerTop + bannerH + 4f))
        val compactBoxH = if (isPcoPage) {
            min(availBoxH, max(44f, availBoxH * 0.80f))
        } else {
            min(availBoxH, max(32f, availBoxH * 0.72f))
        }
        val cardsTop = bannerTop + bannerH + 3f + max(0f, (availBoxH - compactBoxH) * 0.42f)
        val cardsBottom = cardsTop + compactBoxH

        val headerTitle = when (page) {
            PhasePageKind.POWER -> "1. POTENCIA"
            PhasePageKind.BALANCE -> "2. BALANCE"
            PhasePageKind.CADENCE -> "3. CADENCIA"
            PhasePageKind.PCO -> "4. PCO"
            PhasePageKind.POSITION -> "5. POSICIÓN"
            PhasePageKind.SMOOTHNESS -> "6. SUAVIDAD DE PEDALEO"
            PhasePageKind.TORQUE_EFFICIENCY -> "7. EFICIENCIA DEL PAR"
            PhasePageKind.FP -> "8. FASE DE POTENCIA"
            PhasePageKind.PPP -> "9. PICO DE POTENCIA"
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
            PhasePageKind.POWER -> {
                val (s1, s2) = powerSecondarySummary(nowSnap.powerW, config.powerSecondaryMode)
                val secCombined = listOf(s1, s2).filter { it.isNotEmpty() }.joinToString(" · ")
                val pInst = nowSnap.powerW?.let { "$it W" } ?: "— W"
                val pAvg = state.nativeMetrics.avgPowerW?.let { "$it W" } ?: "— W"
                val pNorm = state.nativeMetrics.normalizedPowerW?.let { "$it W" } ?: "— W"

                drawTripleColumnValues(
                    c = c,
                    left = left + sideInset,
                    right = right - sideInset,
                    topY = cardsTop,
                    bottomY = cardsBottom,
                    headers = listOf("INST", "MED", "NP"),
                    mains = listOf(pInst, pAvg, pNorm),
                    subs = listOf(secCombined, secCombined, secCombined),
                    warns = listOf(powerInstWarn, powerAvgWarn, powerNormWarn),
                    subColor = theme.quiet,
                    theme = theme,
                )
            }

            PhasePageKind.BALANCE -> {
                val showAvg = config.showSecBalance
                val lMain = balLeft?.let { "$it %" } ?: "—"
                val rMain = balRight?.let { "$it %" } ?: "—"
                val avgBalR = state.avg3?.balanceRightPct ?: state.avg10?.balanceRightPct
                val avgBalL = avgBalR?.let { 100 - it }
                val lSub = if (showAvg) (avgBalL?.let { "MED: $it %" } ?: "MED: —") else ""
                val rSub = if (showAvg) (avgBalR?.let { "MED: $it %" } ?: "MED: —") else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    balWarn, balWarn, theme.quiet, theme,
                )
            }

            PhasePageKind.CADENCE -> {
                val showAvg = config.showSecCadence
                val cadNow = nowSnap.cadenceRpm?.let { "$it rpm" } ?: "— rpm"
                val avgRpm = state.avg3?.cadenceRpm ?: state.avg10?.cadenceRpm
                val cadAvg = if (showAvg) (avgRpm?.let { "MED: $it rpm" } ?: "MED: — rpm") else ""

                drawTripleColumnValues(
                    c = c,
                    left = left + sideInset,
                    right = right - sideInset,
                    topY = cardsTop,
                    bottomY = cardsBottom,
                    headers = listOf("INST", "MÍN", "MÁX"),
                    mains = listOf(cadNow, "— rpm", "— rpm"),
                    subs = listOf(cadAvg, "", ""),
                    warns = listOf(cadWarn, false, false),
                    subColor = theme.phase,
                    theme = theme,
                )
            }

            PhasePageKind.PCO -> {
                val lMm = nowSnap.pcoLeftMm?.toDouble()
                val rMm = nowSnap.pcoRightMm?.toDouble()
                val lMain = pcoDirectionalText(lMm)
                val rMain = pcoDirectionalText(rMm)
                val lSub = ride?.pcoLeft?.let { "MED: ${pcoDirectionalText(it)}" } ?: ""
                val rSub = ride?.pcoRight?.let { "MED: ${pcoDirectionalText(it)}" } ?: ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    pcoLeftWarn, pcoRightWarn, theme.quiet, theme,
                    bottomReservePx = 22f,
                )
                drawPcoBottomBar(c, RectF(leftCardLeft, cardsTop, leftCardRight, cardsBottom), lMm, isLeft = true, warn = pcoLeftWarn, theme = theme)
                drawPcoBottomBar(c, RectF(rightCardLeft, cardsTop, rightCardRight, cardsBottom), rMm, isLeft = false, warn = pcoRightWarn, theme = theme)
            }

            PhasePageKind.POSITION -> {
                val showTime = config.showSecPosition
                val seatedS = state.nativeMetrics.seatedTimeS ?: ride?.seatedS ?: 0
                val standingS = state.nativeMetrics.standingTimeS ?: ride?.standingS ?: 0
                val totS = seatedS + standingS
                val standPct = if (totS > 0) ((standingS * 100.0) / totS).roundToInt().coerceIn(0, 100) else 0
                val seatPct = if (totS > 0) (100 - standPct).coerceIn(0, 100) else 0
                val standing = nowSnap.position?.isStanding == true
                val leftMain = if (totS > 0) {
                    if (standing) "PIE $standPct %" else "SENT $seatPct %"
                } else "—"
                val leftSub = if (showTime) {
                    val activeSec = if (standing) standingS else seatedS
                    "T: ${duration(activeSec)}"
                } else ""
                val standCount = ride?.standCount ?: 0
                val rightMain = "$standCount"
                val rightSub = if (standCount == 1) "VEZ DE PIE" else "VECES DE PIE"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    leftMain, rightMain, leftSub, rightSub,
                    false, false, theme.quiet, theme,
                )
            }

            PhasePageKind.SMOOTHNESS -> {
                val showAvg = config.showSecSmoothness
                val lMain = formatPct(nowSnap.smoothnessLeftPct)
                val rMain = formatPct(nowSnap.smoothnessRightPct)
                val avgL = state.avg10?.smoothnessLeftPct ?: state.avg3?.smoothnessLeftPct
                val avgR = state.avg10?.smoothnessRightPct ?: state.avg3?.smoothnessRightPct
                val lSub = if (showAvg) "MED: ${formatPct(avgL)}" else ""
                val rSub = if (showAvg) "MED: ${formatPct(avgR)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    false, false, theme.phase, theme,
                )
            }

            PhasePageKind.TORQUE_EFFICIENCY -> {
                val showAvg = config.showSecTorqueEfficiency
                val lMain = formatPct(nowSnap.torqueEfficiencyLeftPct)
                val rMain = formatPct(nowSnap.torqueEfficiencyRightPct)
                val avgL = state.avg10?.torqueEfficiencyLeftPct ?: state.avg3?.torqueEfficiencyLeftPct
                val avgR = state.avg10?.torqueEfficiencyRightPct ?: state.avg3?.torqueEfficiencyRightPct
                val lSub = if (showAvg) "MED: ${formatPct(avgL)}" else ""
                val rSub = if (showAvg) "MED: ${formatPct(avgR)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    false, false, theme.phase, theme,
                )
            }

            PhasePageKind.FP -> {
                val lMain = anglesText(nowSnap.ppLeft)
                val rMain = anglesText(nowSnap.ppRight)
                val (lSub, _) = arcSecondaryLines(nowSnap.ppLeft, ride?.ppLeft, config.fpSecondaryMode, "ARCO")
                val (rSub, _) = arcSecondaryLines(nowSnap.ppRight, ride?.ppRight, config.fpSecondaryMode, "ARCO")

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    ppLeftWarn, ppRightWarn, theme.avgPhase, theme,
                )
            }

            PhasePageKind.PPP -> {
                val lMain = anglesText(nowSnap.pppLeft)
                val rMain = anglesText(nowSnap.pppRight)
                val (lSub, _) = arcSecondaryLines(nowSnap.pppLeft, ride?.pppLeft, config.pppSecondaryMode, "PICO")
                val (rSub, _) = arcSecondaryLines(nowSnap.pppRight, ride?.pppRight, config.pppSecondaryMode, "PICO")

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, cardsTop, cardsBottom,
                    lMain, rMain, lSub, rSub,
                    pppLeftWarn, pppRightWarn, theme.avgPeak, theme,
                )
            }
        }

        c.restore()

        val modeLabel = if (useAutoLoop) "AUTO-LOOP" else "TOQUE"
        val footerStr = "PAG ${pageIdx + 1}/$totalPages · $modeLabel"
        c.drawText(footerStr, (left + right) * 0.5f, footerBottom - 1f, makeTextPaint(theme.quiet, 13f, bold = true, condensed = true))
    }

    private fun drawTripleColumnValues(
        c: Canvas,
        left: Float,
        right: Float,
        topY: Float,
        bottomY: Float,
        headers: List<String>,
        mains: List<String>,
        subs: List<String>,
        warns: List<Boolean>,
        subColor: Int,
        theme: Theme,
    ) {
        val availH = max(24f, bottomY - topY)
        val totalW = max(60f, right - left)
        val gap = max(5f, totalW * 0.015f)
        val colW = (totalW - gap * 2f) / 3f
        val maxW = max(20f, colW * 0.90f)
        val hasSub = subs.any { it.isNotEmpty() }
        val cardR = min(9f, max(5f, availH * 0.12f))

        val headSz = fitTextSize(min(availH * 0.22f, 17f), 12f, "INST", maxW, bold = true, condensed = true)
        val subSz = if (hasSub) fitTextSize(min(availH * 0.22f, 17f), 12f, subs.maxByOrNull { it.length } ?: "", maxW, bold = true, condensed = true) else 0f
        val mainSz = fitTextSize(
            desiredPx = if (hasSub) min(availH * 0.44f, 36f) else min(availH * 0.54f, 44f),
            minPx = 18f,
            text = mains.maxByOrNull { it.length } ?: "—",
            maxWidth = maxW,
            bold = true,
            condensed = true,
        )

        for (i in 0..2) {
            val cLeft = left + i * (colW + gap)
            val cRight = cLeft + colW
            val cCx = (cLeft + cRight) * 0.5f
            val warn = warns.getOrElse(i) { false }

            drawCardSurface(
                c = c,
                left = cLeft,
                top = topY,
                right = cRight,
                bottom = bottomY,
                radiusPx = cardR,
                fillColor = if (warn) theme.warningTint else theme.surfaceDeep,
                borderColor = if (warn) theme.warning else theme.grid,
                borderWidthPx = if (warn) 2.0f else 1.5f,
                fillAlpha = 250,
                borderAlpha = 215,
            )

            val hTitle = headers.getOrElse(i) { "" }
            val mText = mains.getOrElse(i) { "—" }
            val sText = subs.getOrElse(i) { "" }

            val headY = topY + headSz * 0.95f + 2f
            val mainY = topY + availH * (if (hasSub) 0.56f else 0.64f)
            val subY = bottomY - 4f

            c.drawText(hTitle, cCx, headY, makeTextPaint(if (warn) theme.warning else theme.quiet, headSz, bold = true, condensed = true))
            c.drawText(mText, cCx, mainY, makeTextPaint(if (warn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
            if (sText.isNotEmpty()) {
                c.drawText(sText, cCx, subY, makeTextPaint(if (warn) theme.warning else subColor, subSz, bold = true, condensed = true))
            }
        }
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
        bottomReservePx: Float = 0f,
    ) {
        val availH = max(22f, bottomY - topY)
        val maxW = max(24f, colW * 0.90f)
        val hasSub = leftSub.isNotEmpty() || rightSub.isNotEmpty()
        val cardR = min(9f, max(5f, availH * 0.12f))

        drawCardSurface(
            c = c,
            left = leftCardLeft,
            top = topY,
            right = leftCardRight,
            bottom = bottomY,
            radiusPx = cardR,
            fillColor = if (leftWarn) theme.warningTint else theme.leftBoxFill,
            borderColor = if (leftWarn) theme.warning else theme.leftBoxBorder,
            borderWidthPx = if (leftWarn) 2.2f else 1.8f,
            fillAlpha = 252,
            borderAlpha = if (leftWarn) 255 else 220,
        )

        drawCardSurface(
            c = c,
            left = rightCardLeft,
            top = topY,
            right = rightCardRight,
            bottom = bottomY,
            radiusPx = cardR,
            fillColor = if (rightWarn) theme.warningTint else theme.rightBoxFill,
            borderColor = if (rightWarn) theme.warning else theme.rightBoxBorder,
            borderWidthPx = if (rightWarn) 2.2f else 1.8f,
            fillAlpha = 252,
            borderAlpha = if (rightWarn) 255 else 220,
        )

        val innerTop = topY + 2f + topReservePx
        val innerBot = bottomY - 2f - bottomReservePx
        val innerH = max(16f, innerBot - innerTop)

        val subSz = if (hasSub) fitTextSize(min(innerH * 0.34f, 22f), 15.5f, maxOf(leftSub, rightSub), maxW, bold = true, condensed = true) else 0f
        val mainSz = fitTextSize(
            desiredPx = if (hasSub) min(innerH * 0.56f, 46f) else min(innerH * 0.64f, 54f),
            minPx = 22f, text = maxOf(leftMain, rightMain), maxWidth = maxW, bold = true, condensed = true,
        )

        val pairGap = if (hasSub) max(2f, innerH * 0.04f) else 0f
        val contentBlockH = if (hasSub) mainSz + pairGap + subSz else mainSz
        val blockTop = innerTop + max(0f, (innerH - contentBlockH) * 0.5f)
        val mainBaseline = blockTop + mainSz * 0.86f
        val subBaseline = mainBaseline + pairGap + subSz * 0.86f

        c.drawText(leftMain, leftCx, mainBaseline, makeTextPaint(if (leftWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        c.drawText(rightMain, rightCx, mainBaseline, makeTextPaint(if (rightWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))

        if (hasSub) {
            if (leftSub.isNotEmpty()) c.drawText(leftSub, leftCx, subBaseline, makeTextPaint(if (leftWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
            if (rightSub.isNotEmpty()) c.drawText(rightSub, rightCx, subBaseline, makeTextPaint(if (rightWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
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
        c.drawRoundRect(body, radius, radius, makeFillPaint(theme.surface))
        c.drawRoundRect(body, radius, radius, makeStrokePaint(theme.grid, max(1.8f, body.height() * 0.06f)))
        c.drawLine(body.centerX(), body.top + 2f, body.centerX(), body.bottom - 2f, makeStrokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true))

        val leftTag = if (isLeft) "EXT (+)" else "INT (−)"
        val rightTag = if (isLeft) "INT (−)" else "EXT (+)"
        c.drawText(leftTag, body.left + 2f, topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.LEFT))
        c.drawText(rightTag, body.right - 2f, topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.RIGHT))
        c.drawText(label, body.centerX(), topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.CENTER))

        if (pcoMm != null) {
            val x = xFor(pcoMm)
            val rDot = max(5f, min(body.height() * 0.34f, 9f))
            val dotColor = if (nowOutOfRange) theme.warning else theme.text
            c.drawCircle(x, body.centerY(), rDot, makeFillPaint(dotColor))
            c.drawCircle(x, body.centerY(), rDot, makeStrokePaint(theme.background, max(1.6f, rDot * 0.28f)))
        }

        val valueColor = when {
            pcoMm == null -> theme.quiet
            nowOutOfRange -> theme.warning
            else -> theme.text
        }
        val avgColor = if (avgOutOfRange) theme.warning else theme.phase
        val nowY = body.bottom + gapPedalToText + valueBaseSize * 0.90f
        val avgY = nowY + avgSize * 1.15f
        c.drawText(nowStr, body.centerX(), nowY, makeTextPaint(valueColor, valueBaseSize, bold = true, align = Paint.Align.CENTER))
        if (showDualLines) {
            c.drawText(avgStr, body.centerX(), avgY, makeTextPaint(avgColor, avgSize, bold = true, align = Paint.Align.CENTER))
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
        c.drawCircle(rearX, wheelCy, wheelR, makeStrokePaint(gridColor, strokeW * 0.9f))
        c.drawCircle(frontX, wheelCy, wheelR, makeStrokePaint(gridColor, strokeW * 0.9f))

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
        c.drawPath(framePath, makeStrokePaint(color, strokeW * 1.05f))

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

        c.drawCircle(headX, headY, headR, makeFillPaint(color))
        val riderPath = Path().apply {
            moveTo(hipX, hipY)
            lineTo(shoulderX, shoulderY)
            lineTo(handX, handY)
            moveTo(hipX, hipY)
            lineTo(kneeX, kneeY)
            lineTo(footX, footY)
        }
        c.drawPath(riderPath, makeStrokePaint(color, strokeW * 1.25f))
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
        c.drawText(postureWord, textZoneCenterX, bandRect.centerY() + postureSize * 0.35f, makeTextPaint(postureColor, postureSize, bold = true))
        val iconRect = RectF(bandRect.right - iconW, bandRect.centerY() - iconH * 0.5f, bandRect.right, bandRect.centerY() + iconH * 0.5f)
        drawRoadCyclistIcon(c, iconRect, standing = standing, color = postureColor, gridColor = theme.grid)
        cursorY += twoLineBandH + barGapTop

        if (hasSessionData && barH > 0f) {
            val barRect = RectF(rect.left + padX, cursorY, rect.right - padX, cursorY + barH)
            val cornerR = barH * 0.45f
            c.drawRoundRect(barRect, cornerR, cornerR, makeFillPaint(theme.surface))
            val seatedW = barRect.width() * (seatedPct / 100.0).toFloat().coerceIn(0f, 1f)
            val standingW = barRect.width() * (standingPct / 100.0).toFloat().coerceIn(0f, 1f)
            val clipPath = Path().apply { addRoundRect(barRect, cornerR, cornerR, Path.Direction.CW) }
            c.save()
            c.clipPath(clipPath)
            if (seatedW > 0.5f) c.drawRect(RectF(barRect.left, barRect.top, barRect.left + seatedW, barRect.bottom), makeFillPaint(theme.seated, alpha = 240))
            if (standingW > 0.5f) c.drawRect(RectF(barRect.right - standingW, barRect.top, barRect.right, barRect.bottom), makeFillPaint(theme.standing, alpha = 240))
            c.restore()
            c.drawRoundRect(barRect, cornerR, cornerR, makeStrokePaint(theme.grid, 1.3f))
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

        c.drawText("SENTADO", leftCenterX, rowTitleY, makeTextPaint(theme.seated, colTitleSize, bold = true))
        c.drawText("DE PIE", rightCenterX, rowTitleY, makeTextPaint(theme.standing, colTitleSize, bold = true))
        c.drawLine(sepX, rowTitleY - colTitleSize * 0.72f, sepX, min(rect.bottom - botPad, rowSubY + subMetricSize * 0.15f), makeStrokePaint(theme.grid, 1.1f, alpha = 160))
        c.drawText(seatedTimeStr, leftCenterX, rowTimeY, makeTextPaint(theme.text, timeValueSize, bold = true))
        c.drawText(standingTimeStr, rightCenterX, rowTimeY, makeTextPaint(theme.text, timeValueSize, bold = true))
        c.drawText(seatedSubStr, leftCenterX, rowSubY, makeTextPaint(theme.quiet, subMetricSize, bold = true, condensed = true))
        c.drawText(standingSubStr, rightCenterX, rowSubY, makeTextPaint(theme.quiet, subMetricSize, bold = true, condensed = true))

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
            val measureP = makeTextPaint(color, baseSize, bold = true, condensed = true)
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
        val p = makeTextPaint(color, baseSize, bold = true, condensed = true)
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
        thresholds: WarningThresholds = WarningThresholds(), activePageIndex: Int? = null,
    ): Bitmap {
        val w0 = max(40, widthPx)
        val h0 = max(30, heightPx)
        val s = min(1.0, sqrt(MAX_PIXELS.toDouble() / (w0.toDouble() * h0))).toFloat()
        val bmp = Bitmap.createBitmap(max(1, (w0 * s).toInt()), max(1, (h0 * s).toInt()), Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        val theme = Theme(night)
        c.drawColor(theme.background)
        c.scale(s, s)
        drawFieldContent(c, kind, state, w0.toFloat(), h0.toFloat(), textPx, theme, phaseConfig, thresholds, activePageIndex)
        return bmp
    }

    fun drawFieldContent(
        c: Canvas, kind: FieldKind, state: LiveState, w: Float, h: Float, textPx: Float,
        theme: Theme, phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(), activePageIndex: Int? = null,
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
                    theme = theme, textPx = textPx, activePageIndex = activePageIndex,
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