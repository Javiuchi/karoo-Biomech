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
import es.dinamicas.karoo.data.BalanceDisplayMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.HeaderSpeedMode
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.PowerDialMode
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
    val pcoPos = if (night) Color.rgb(255, 109, 0) else Color.rgb(216, 67, 21)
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
    PCO,
    POSITION,
    AVG_POWER,
    NORMALIZED_POWER,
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
    private val reuseArcRectF = RectF()
    private val reuseCardRectF = RectF()
    private val reusePath = Path()

    private data class HeaderSpeedDisplay(
        val tag: String,
        val valueText: String,
        val isAvg: Boolean,
    )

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

    private fun formatSpeedValue(kmh: Double?): String {
        val v = kmh?.takeIf { it.isFinite() && it >= 0.0 } ?: return "—"
        return String.format(Locale.US, "%.1f", v)
    }

    private fun formatBottomMetricValue(metric: BottomStripMetric, state: LiveState): String =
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
            BottomStripMetric.ELEVATION -> state.nativeMetrics.elevationGainM
                ?.takeIf { it.isFinite() }
                ?.let { String.format(Locale.US, "%+d", it.roundToInt()).replace('-', '−') } ?: "—"
            BottomStripMetric.TEMPERATURE -> state.nativeMetrics.temperatureC
                ?.takeIf { it.isFinite() }
                ?.let { "${it.roundToInt()}" } ?: "—"
            BottomStripMetric.HEART_RATE -> state.nativeMetrics.heartRateBpm
                ?.takeIf { it > 0 }
                ?.toString() ?: "—"
            BottomStripMetric.GRADE -> state.nativeMetrics.gradePct
                ?.takeIf { it.isFinite() }
                ?.let { String.format(Locale.US, "%+.1f", it).replace('-', '−') } ?: "—"
            BottomStripMetric.CADENCE -> state.now.cadenceRpm?.toString() ?: "—"
            BottomStripMetric.POWER -> state.now.powerW?.toString() ?: "—"
            BottomStripMetric.TIME -> state.ride?.recordedS?.let { duration(it) } ?: "—"
        }

    private fun resolveHeaderSpeed(
        state: LiveState,
        config: PhaseDisplayConfig,
        nowMs: Long,
    ): HeaderSpeedDisplay {
        val showAvgNow = when (config.headerSpeedMode) {
            HeaderSpeedMode.SPEED_ONLY -> false
            HeaderSpeedMode.AVG_SPEED_ONLY -> true
            HeaderSpeedMode.AUTO_LOOP -> {
                val periodMs = max(2, config.headerSpeedCycleSeconds) * 1000L
                (((nowMs / periodMs) % 2L).toInt()) == 1
            }
        }

        return if (showAvgNow) {
            HeaderSpeedDisplay("MED", formatSpeedValue(state.nativeMetrics.avgSpeedKmh), true)
        } else {
            HeaderSpeedDisplay("VEL", formatSpeedValue(state.nativeMetrics.speedKmh), false)
        }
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

    private fun activePowerSubmode(config: PhaseDisplayConfig, nowMs: Long): PowerDialMode {
        if (!config.powerAutoLoop) return config.powerDialMode
        val intervalMs = max(2, config.autoLoopSeconds) * 1000L
        return when (((nowMs / intervalMs) % 3L).toInt()) {
            0 -> PowerDialMode.INSTANT_BOTH
            1 -> PowerDialMode.INSTANT_AVG
            else -> PowerDialMode.INSTANT_NORMALIZED
        }
    }

    private fun activeBalanceSubmode(config: PhaseDisplayConfig, nowMs: Long): BalanceDisplayMode {
        if (!config.balanceAutoLoop) return config.balanceDisplayMode
        val intervalMs = max(2, config.autoLoopSeconds) * 1000L
        return if (((nowMs / intervalMs) % 2L).toInt() == 0) BalanceDisplayMode.PERCENT else BalanceDisplayMode.WATTS
    }

    fun buildEnabledPages(config: PhaseDisplayConfig): List<PhasePageKind> {
        val center = config.crankCenterMode
        val pages = mutableListOf<PhasePageKind>()

        if (config.showPageFp) pages += PhasePageKind.FP
        if (config.showPagePpp && center != CrankCenterMode.PEAK) pages += PhasePageKind.PPP

        if (config.showPageBalanceCadence && center != CrankCenterMode.BALANCE) {
            pages += PhasePageKind.BALANCE
        }

        if (config.showPagePco && center != CrankCenterMode.PCO) {
            pages += PhasePageKind.PCO
        }

        if (config.showPagePosition) {
            pages += PhasePageKind.POSITION
        }

        val instantPowerInBothDials = config.showCranks &&
            center == CrankCenterMode.POWER &&
            !config.powerAutoLoop &&
            config.powerDialMode == PowerDialMode.INSTANT_BOTH

        if (instantPowerInBothDials) {
            if (config.showPageAvgPower) pages += PhasePageKind.AVG_POWER
            if (config.showPageNormalizedPower) pages += PhasePageKind.NORMALIZED_POWER
        }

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
        reuseCardRectF.set(left, top, right, bottom)
        val p = fillPaint(fillColor, alpha = fillAlpha)
        if (secondColor != null) {
            p.shader = LinearGradient(left, top, right, bottom, fillColor, secondColor, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, p)
        p.shader = null
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, strokePaint(borderColor, borderWidthPx, alpha = borderAlpha))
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
        val tickOuter = if (isOuterArc) arcRadius + 7f else arcRadius - 7f
        c.drawLine(
            cx + tickInner * cosA,
            cy + tickInner * sinA,
            cx + tickOuter * cosA,
            cy + tickOuter * sinA,
            strokePaint(color, 2.0f, alpha = 230),
        )

        val radialOffset = if (isOuterArc) {
            arcRadius + fontSize * 0.78f + 5f
        } else {
            max(14f, arcRadius - fontSize * 0.72f - 4f)
        }

        val tangentSign = if (isStartTip) -1f else 1f
        val tangentShift = fontSize * 0.28f * tangentSign
        val tx = -sinA * tangentShift
        val ty = cosA * tangentShift

        val px = cx + radialOffset * cosA + tx
        val py = cy + radialOffset * sinA + ty
        val p = textPaint(color, fontSize, bold = true, condensed = true)
        c.drawText(labelText, px, py + p.textSize * 0.35f, p)
    }

    fun drawCrank(
        c: Canvas, cx: Float, cy: Float, r: Float, pp: Angles?, ppp: Angles?,
        label: String, theme: Theme, textPx: Float, showAngles: Boolean = false,
        maxTextWidth: Float = r * 2.8f, ppWarning: Boolean = false, pppWarning: Boolean = false,
        innerFillColor: Int? = null, innerTextColor: Int? = null, innerCustomText: String? = null,
        secondaryInnerText: String? = null, secondaryInnerColor: Int? = null,
    ) {
        val safeR = max(20f, r)
        val outerRingW = max(6.0f, min(safeR * 0.145f, 13.0f))
        val ringGap = max(3.5f, safeR * 0.055f)
        val innerRingR = max(12f, safeR - outerRingW - ringGap)
        val innerRingW = max(5.0f, min(safeR * 0.125f, 10.5f))
        val centerGap = max(4.0f, safeR * 0.07f)
        val innerFillR = max(10f, innerRingR - innerRingW * 0.5f - centerGap)

        val anyWarning = ppWarning || pppWarning
        val fillBg = innerFillColor ?: if (anyWarning) theme.warningTint else theme.surfaceDeep
        c.drawCircle(cx, cy, innerFillR, fillPaint(fillBg, alpha = 245))

        val outerTrackR = safeR - outerRingW * 0.5f
        c.drawCircle(cx, cy, outerTrackR, strokePaint(theme.grid, outerRingW * 0.55f, alpha = 85))
        c.drawCircle(cx, cy, innerRingR, strokePaint(theme.grid, innerRingW * 0.55f, alpha = 75))

        val ppColor = if (ppWarning) theme.warning else theme.phase
        if (pp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(pp)
            reuseArcRectF.set(cx - outerTrackR, cy - outerTrackR, cx + outerTrackR, cy + outerTrackR)
            c.drawArc(reuseArcRectF, startDeg, sweepDeg, false, strokePaint(ppColor, outerRingW, alpha = 255))

            if (showAngles) {
                val degSz = max(14.5f, min(19.5f, safeR * 0.25f))
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.start, "${pp.start.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = true)
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.end, "${pp.end.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = false)
            }
        }

        val pppColor = if (pppWarning) theme.warning else theme.peak
        if (ppp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(ppp)
            reuseArcRectF.set(cx - innerRingR, cy - innerRingR, cx + innerRingR, cy + innerRingR)
            c.drawArc(reuseArcRectF, startDeg, sweepDeg, false, strokePaint(pppColor, innerRingW, alpha = 255))

            if (showAngles) {
                val pppDegSz = max(13.0f, min(17.5f, safeR * 0.22f))
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.start, "${ppp.start.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = true)
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.end, "${ppp.end.roundToInt()}°", pppColor, pppDegSz, isOuterArc = false, isStartTip = false)
            }
        }

        val mainText = innerCustomText ?: label
        if (mainText.isNotEmpty()) {
            val maxW = min(maxTextWidth, innerFillR * 1.45f)
            val hasSub = !secondaryInnerText.isNullOrEmpty()
            val textColor = innerTextColor ?: if (anyWarning) theme.warning else theme.text

            val mainSize = fitTextSize(
                desiredPx = if (hasSub) min(innerFillR * 0.66f, textPx * 1.35f) else min(innerFillR * 0.88f, textPx * 1.65f),
                minPx = max(18f, innerFillR * 0.48f),
                text = mainText, maxWidth = maxW, bold = true, condensed = true,
            )
            val mainPaint = textPaint(textColor, mainSize, bold = true, condensed = true)

            if (hasSub) {
                val subTxt = secondaryInnerText
                val subSize = fitTextSize(
                    desiredPx = mainSize * 0.60f,
                    minPx = max(12f, innerFillR * 0.34f),
                    text = subTxt, maxWidth = maxW, bold = true, condensed = true,
                )
                val subColor = secondaryInnerColor ?: if (anyWarning) theme.warning else theme.phase
                val subPaint = textPaint(subColor, subSize, bold = true, condensed = true)
                val totalH = mainPaint.textSize + subPaint.textSize * 1.15f
                val mainY = cy - totalH * 0.5f + mainPaint.textSize * 0.86f
                val subY = mainY + subPaint.textSize * 1.18f
                c.drawText(mainText, cx, mainY, mainPaint)
                c.drawText(subTxt, cx, subY, subPaint)
            } else {
                c.drawText(mainText, cx, cy + mainPaint.textSize * 0.35f, mainPaint)
            }
        }
    }

    private fun drawBottomRideStrip(
        c: Canvas,
        rect: RectF,
        state: LiveState,
        theme: Theme,
        metrics: List<BottomStripMetric>,
    ) {
        if (rect.width() < 60f || rect.height() < 26f || metrics.isEmpty()) return
        val visibleMetrics = metrics.take(BottomStripMetric.MAX_STRIP_METRICS)
        val radius = min(10f, rect.height() * 0.22f)
        drawCardSurface(
            c = c,
            left = rect.left,
            top = rect.top,
            right = rect.right,
            bottom = rect.bottom,
            radiusPx = radius,
            fillColor = theme.surface,
            borderColor = theme.grid,
            borderWidthPx = 1.2f,
            fillAlpha = 240,
            borderAlpha = 140,
            secondColor = theme.surfaceDeep,
        )

        val count = visibleMetrics.size
        val cellW = rect.width() / count.toFloat()
        val h = rect.height()

        val tagSz = fitTextSize(min(h * 0.28f, 13.5f), 10f, "TIEMPO", cellW * 0.90f, bold = true, condensed = true)
        val valSz = fitTextSize(min(h * 0.44f, 20f), 13f, "26.8", cellW * 0.86f, bold = true, condensed = true)
        val unitSz = fitTextSize(min(h * 0.24f, 11.5f), 9.5f, "km/h", cellW * 0.40f, bold = true, condensed = true)

        val tagY = rect.top + tagSz * 1.05f + 2f
        val valY = rect.bottom - max(4f, h * 0.14f)

        visibleMetrics.forEachIndexed { idx, m ->
            val cellLeft = rect.left + idx * cellW
            val cellCx = cellLeft + cellW * 0.5f

            if (idx > 0) {
                c.drawLine(
                    cellLeft,
                    rect.top + 5f,
                    cellLeft,
                    rect.bottom - 5f,
                    strokePaint(theme.grid, 1.0f, alpha = 120),
                )
            }

            val rawVal = formatBottomMetricValue(m, state)
            val tagColor = if (m == BottomStripMetric.HEART_RATE) theme.warning else theme.quiet

            c.drawText(m.tag, cellCx, tagY, textPaint(tagColor, tagSz, bold = true, condensed = true))

            if (m.unit.isNotEmpty() && rawVal != "—") {
                val vp = textPaint(theme.text, valSz, bold = true, condensed = true, align = Paint.Align.LEFT)
                val up = textPaint(theme.quiet, unitSz, bold = true, condensed = true, align = Paint.Align.LEFT)
                val vw = vp.measureText(rawVal)
                val uw = up.measureText(m.unit)
                val totalW = vw + 2f + uw
                val startX = cellCx - totalW * 0.5f
                c.drawText(rawVal, startX, valY, vp)
                c.drawText(m.unit, startX + vw + 2f, valY, up)
            } else {
                c.drawText(rawVal, cellCx, valY, textPaint(theme.text, valSz, bold = true, condensed = true))
            }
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

        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val cadNow = nowSnap.cadenceRpm

        val totalW = area.width()
        val totalH = area.height()
        if (totalW <= 24f || totalH <= 24f) return

        val padX = max(6f, totalW * 0.02f)
        val showBottomStrip = totalH >= 155f && config.bottomStripMetrics.isNotEmpty()
        val stripH = if (showBottomStrip) max(38f, min(48f, totalH * 0.19f)) else 0f
        val stripGap = if (showBottomStrip) 6f else 0f
        val dialsH = max(54f, totalH - stripH - stripGap - 4f)

        val halfW = totalW * 0.5f
        val cy = area.top + dialsH * 0.5f
        val r = max(22f, min(halfW * 0.34f, dialsH * 0.35f))

        val nowPowerW = nowSnap.powerW?.takeIf { it > 0 }?.toDouble()
        val pwrSubmode = activePowerSubmode(config, System.currentTimeMillis())
        val balSubmode = activeBalanceSubmode(config, System.currentTimeMillis())

        val leftMain: String = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> "I"
            CrankCenterMode.POWER -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
            CrankCenterMode.BALANCE -> when (balSubmode) {
                BalanceDisplayMode.PERCENT -> balLeft?.let { "$it%" } ?: "—"
                BalanceDisplayMode.WATTS -> if (nowPowerW != null && balLeft != null) "${(nowPowerW * balLeft / 100.0).roundToInt()} W" else "—"
            }
            CrankCenterMode.PCO -> mmText(pcoL)
            CrankCenterMode.CADENCE -> cadNow?.let { "$it rpm" } ?: "—"
            CrankCenterMode.PEAK -> deg(nowSnap.pppLeft?.arc)
        }
        val rightMain: String = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> "D"
            CrankCenterMode.POWER -> when (pwrSubmode) {
                PowerDialMode.INSTANT_BOTH -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
                PowerDialMode.INSTANT_AVG -> "—"
                PowerDialMode.INSTANT_NORMALIZED -> "—"
            }
            CrankCenterMode.BALANCE -> when (balSubmode) {
                BalanceDisplayMode.PERCENT -> balRight?.let { "$it%" } ?: "—"
                BalanceDisplayMode.WATTS -> if (nowPowerW != null && balRight != null) "${(nowPowerW * balRight / 100.0).roundToInt()} W" else "—"
            }
            CrankCenterMode.PCO -> mmText(pcoR)
            CrankCenterMode.CADENCE -> "—"
            CrankCenterMode.PEAK -> deg(nowSnap.pppRight?.arc)
        }

        val leftSub: String? = if (config.showLeftRightLabels && config.crankCenterMode != CrankCenterMode.LEFT_RIGHT) "IZQ" else null
        val rightSub: String? = if (config.showLeftRightLabels && config.crankCenterMode != CrankCenterMode.LEFT_RIGHT) "DER" else null

        drawSingleCrankSlot(
            c = c, slotLeft = area.left, slotTop = area.top, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 0.5f, cy = cy, r = r,
            pp = nowSnap.ppLeft, ppp = nowSnap.pppLeft, label = "I",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppLeftWarn, pppWarning = pppLeftWarn,
            innerFillColor = if (pcoLeftWarn) theme.warningTint else null,
            innerTextColor = if (pcoLeftWarn) theme.warning else theme.text,
            innerCustomText = leftMain, secondaryInnerText = leftSub,
            secondaryInnerColor = if (pcoLeftWarn) theme.warning else theme.phase,
        )

        drawSingleCrankSlot(
            c = c, slotLeft = area.left + halfW, slotTop = area.top, slotW = halfW, slotH = dialsH,
            cx = area.left + halfW * 1.5f, cy = cy, r = r,
            pp = nowSnap.ppRight, ppp = nowSnap.pppRight, label = "D",
            theme = theme, textPx = textPx, showAngles = true,
            ppWarning = ppRightWarn, pppWarning = pppRightWarn,
            innerFillColor = if (pcoRightWarn) theme.warningTint else null,
            innerTextColor = if (pcoRightWarn) theme.warning else theme.text,
            innerCustomText = rightMain, secondaryInnerText = rightSub,
            secondaryInnerColor = if (pcoRightWarn) theme.warning else theme.peak,
        )

        if (showBottomStrip) {
            val stripRect = RectF(
                area.left + padX,
                area.bottom - stripH - 2f,
                area.right - padX,
                area.bottom - 2f,
            )
            drawBottomRideStrip(c, stripRect, state, theme, config.bottomStripMetrics)
        }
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
            nowSnap = nowSnap, ride = ride,
            ppLeftWarn = ppLeftWarn, ppRightWarn = ppRightWarn,
            pppLeftWarn = pppLeftWarn, pppRightWarn = pppRightWarn,
            pcoLeftWarn = pcoLeftWarn, pcoRightWarn = pcoRightWarn,
            balLeft = balLeft, balRight = balRight, balWarn = balWarn,
            config = config, theme = theme, textPx = textPx,
        )
    }

    private fun drawPaginatedHeroCard(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        page: PhasePageKind, pageIdx: Int, totalPages: Int, useAutoLoop: Boolean,
        nowSnap: Snapshot, ride: SegmentSummary?,
        ppLeftWarn: Boolean, ppRightWarn: Boolean, pppLeftWarn: Boolean, pppRightWarn: Boolean,
        pcoLeftWarn: Boolean, pcoRightWarn: Boolean, balLeft: Int?, balRight: Int?, balWarn: Boolean,
        config: PhaseDisplayConfig, theme: Theme, textPx: Float,
    ) {
        val w = right - left
        val h = bottom - top
        val radius = min(12f, max(7f, h * 0.08f))

        val cardAnyWarn = when (page) {
            PhasePageKind.FP -> ppLeftWarn || ppRightWarn
            PhasePageKind.PPP -> pppLeftWarn || pppRightWarn
            PhasePageKind.PCO -> pcoLeftWarn || pcoRightWarn
            PhasePageKind.BALANCE -> balWarn
            PhasePageKind.POSITION, PhasePageKind.AVG_POWER, PhasePageKind.NORMALIZED_POWER -> false
        }

        val accent = when (page) {
            PhasePageKind.FP -> theme.phase
            PhasePageKind.PPP -> theme.peak
            PhasePageKind.BALANCE -> theme.phase
            PhasePageKind.PCO -> theme.pcoNeg
            PhasePageKind.POSITION -> theme.seated
            PhasePageKind.AVG_POWER -> theme.avgPhase
            PhasePageKind.NORMALIZED_POWER -> theme.avgPeak
        }

        drawCardSurface(
            c = c, left = left, top = top, right = right, bottom = bottom, radiusPx = radius,
            fillColor = theme.surface,
            borderColor = if (cardAnyWarn) theme.warning else accent,
            borderWidthPx = 1.8f, fillAlpha = 250, borderAlpha = 235,
            secondColor = theme.surfaceDeep,
        )

        val footerH = max(16f, min(22f, h * 0.14f))
        val bodyBottom = bottom - footerH - 2f
        val bodyTop = top + 5f
        val gapCols = max(8f, w * 0.025f)
        val colW = (w - 16f - gapCols) * 0.5f
        val leftCardLeft = left + 8f
        val leftCardRight = leftCardLeft + colW
        val rightCardLeft = leftCardRight + gapCols
        val rightCardRight = rightCardLeft + colW
        val leftCx = (leftCardLeft + leftCardRight) * 0.5f
        val rightCx = (rightCardLeft + rightCardRight) * 0.5f

        c.save()
        c.clipRect(left + 2f, top + 2f, right - 2f, bodyBottom)

        when (page) {
            PhasePageKind.FP -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "FASE DE POTENCIA (FP)", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("FASE DE POTENCIA (FP)", (left + right) * 0.5f, titleY, textPaint(theme.phase, titleSz, bold = true, condensed = true))

                val lMain = if (config.showNowPpRange) anglesText(nowSnap.ppLeft) else deg(nowSnap.ppLeft?.arc)
                val rMain = if (config.showNowPpRange) anglesText(nowSnap.ppRight) else deg(nowSnap.ppRight?.arc)
                val lSub = if (config.showAvgPp) "MED: ${deg(ride?.ppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPp) "MED: ${deg(ride?.ppRight?.arc)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, titleY + 4f, bodyBottom - 2f,
                    "IZQUIERDA", "DERECHA", lMain, rMain, lSub, rSub,
                    ppLeftWarn, ppRightWarn, theme.avgPhase, theme,
                )
            }

            PhasePageKind.PPP -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "PICO DE POTENCIA (PPP)", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("PICO DE POTENCIA (PPP)", (left + right) * 0.5f, titleY, textPaint(theme.peak, titleSz, bold = true, condensed = true))

                val lMain = if (config.showNowPppRange) anglesText(nowSnap.pppLeft) else deg(nowSnap.pppLeft?.arc)
                val rMain = if (config.showNowPppRange) anglesText(nowSnap.pppRight) else deg(nowSnap.pppRight?.arc)
                val lSub = if (config.showAvgPpp) "MED: ${deg(ride?.pppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPpp) "MED: ${deg(ride?.pppRight?.arc)}" else ""

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, titleY + 4f, bodyBottom - 2f,
                    "IZQUIERDA", "DERECHA", lMain, rMain, lSub, rSub,
                    pppLeftWarn, pppRightWarn, theme.avgPeak, theme,
                )
            }

            PhasePageKind.PCO -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "PUNTO CENTRO PEDALEO (PCO)", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("PUNTO CENTRO PEDALEO (PCO)", (left + right) * 0.5f, titleY, textPaint(theme.pcoNeg, titleSz, bold = true, condensed = true))

                val lMain = mmText(nowSnap.pcoLeftMm?.toDouble())
                val rMain = mmText(nowSnap.pcoRightMm?.toDouble())
                val lSub = ride?.pcoLeft?.let { "MED: ${mmText(it)}" } ?: "MED: —"
                val rSub = ride?.pcoRight?.let { "MED: ${mmText(it)}" } ?: "MED: —"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, titleY + 4f, bodyBottom - 2f,
                    "IZQUIERDA", "DERECHA", lMain, rMain, lSub, rSub,
                    pcoLeftWarn, pcoRightWarn, theme.quiet, theme,
                )
            }

            PhasePageKind.BALANCE -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "BALANCE IZQ / DER", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("BALANCE IZQ / DER", (left + right) * 0.5f, titleY, textPaint(theme.phase, titleSz, bold = true, condensed = true))

                val lMain = balLeft?.let { "$it%" } ?: "—"
                val rMain = balRight?.let { "$it%" } ?: "—"
                val diffSub = if (balLeft != null && balRight != null) {
                    val diff = balLeft - balRight
                    when {
                        diff > 0 -> "DIF: +$diff% IZQ"
                        diff < 0 -> "DIF: +${abs(diff)}% DER"
                        else -> "DIF: 0%"
                    }
                } else "DIF: —"

                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight,
                    leftCx, rightCx, colW, titleY + 4f, bodyBottom - 2f,
                    "IZQUIERDA", "DERECHA", lMain, rMain, diffSub, "",
                    balWarn, balWarn, theme.quiet, theme,
                )
            }

            PhasePageKind.AVG_POWER -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "POTENCIA MEDIA", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("POTENCIA MEDIA", (left + right) * 0.5f, titleY, textPaint(theme.avgPhase, titleSz, bold = true, condensed = true))
                val mainVal = "— W"
                val mainSz = fitTextSize(min((bodyBottom - titleY) * 0.62f, 52f), 24f, mainVal, w * 0.85f, bold = true, condensed = true)
                c.drawText(mainVal, (left + right) * 0.5f, (titleY + bodyBottom) * 0.5f + mainSz * 0.35f, textPaint(theme.text, mainSz, bold = true, condensed = true))
            }

            PhasePageKind.NORMALIZED_POWER -> {
                val titleSz = fitTextSize(min(h * 0.14f, 18.5f), 13.5f, "POTENCIA NORMALIZADA", w * 0.92f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.90f
                c.drawText("POTENCIA NORMALIZADA", (left + right) * 0.5f, titleY, textPaint(theme.avgPeak, titleSz, bold = true, condensed = true))
                val mainVal = "— W"
                val mainSz = fitTextSize(min((bodyBottom - titleY) * 0.62f, 52f), 24f, mainVal, w * 0.85f, bold = true, condensed = true)
                c.drawText(mainVal, (left + right) * 0.5f, (titleY + bodyBottom) * 0.5f + mainSz * 0.35f, textPaint(theme.text, mainSz, bold = true, condensed = true))
            }

            PhasePageKind.POSITION -> {
                drawPosition(
                    c = c, rect = RectF(left + 4f, bodyTop, right - 4f, bodyBottom),
                    position = nowSnap.position, ride = ride, theme = theme, textPx = textPx * 1.15f,
                )
            }
        }

        c.restore()

        val modeLabel = if (useAutoLoop) "AUTO-LOOP" else "TOQUE"
        val footerStr = "PAG ${pageIdx + 1}/$totalPages · $modeLabel"
        val footerSz = fitTextSize(min(footerH * 0.82f, 15f), 11.5f, footerStr, w * 0.9f, bold = true, condensed = true)
        c.drawText(footerStr, (left + right) * 0.5f, bottom - 3f, textPaint(theme.quiet, footerSz, bold = true, condensed = true))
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
        leftLabel: String,
        rightLabel: String,
        leftMain: String,
        rightMain: String,
        leftSub: String,
        rightSub: String,
        leftWarn: Boolean,
        rightWarn: Boolean,
        subColor: Int,
        theme: Theme,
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

        val lblSz = fitTextSize(min(availH * 0.21f, 16f), 12f, maxOf(leftLabel, rightLabel), maxW, bold = true, condensed = true)
        val subSz = if (hasSub) fitTextSize(min(availH * 0.23f, 17.5f), 12.5f, maxOf(leftSub, rightSub), maxW, bold = true, condensed = true) else 0f
        val mainSz = fitTextSize(
            desiredPx = if (hasSub) min(availH * 0.54f, 46f) else min(availH * 0.62f, 52f),
            minPx = 21f, text = maxOf(leftMain, rightMain), maxWidth = maxW, bold = true, condensed = true,
        )

        val innerTop = topY + 3f
        val innerBot = bottomY - 3f
        val lblY = innerTop + lblSz * 0.90f
        val subY = if (hasSub) innerBot - 2f else innerBot
        val mainY = if (hasSub) (lblY + lblSz * 0.20f + (subY - subSz * 0.95f)) * 0.5f + mainSz * 0.35f
        else (lblY + lblSz * 0.20f + innerBot) * 0.5f + mainSz * 0.35f

        c.drawText(leftLabel, leftCx, lblY, textPaint(if (leftWarn) theme.warning else theme.quiet, lblSz, bold = true, condensed = true))
        c.drawText(rightLabel, rightCx, lblY, textPaint(if (rightWarn) theme.warning else theme.quiet, lblSz, bold = true, condensed = true))
        c.drawText(leftMain, leftCx, mainY, textPaint(if (leftWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        c.drawText(rightMain, rightCx, mainY, textPaint(if (rightWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))

        if (hasSub) {
            if (leftSub.isNotEmpty()) c.drawText(leftSub, leftCx, subY, textPaint(if (leftWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
            if (rightSub.isNotEmpty()) c.drawText(rightSub, rightCx, subY, textPaint(if (rightWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
        }
    }

    fun drawPedal(
        c: Canvas, rect: RectF, pcoMm: Double?, isLeft: Boolean, theme: Theme, textPx: Float,
        hist: IntArray? = null, label: String = if (isLeft) "IZQ" else "DER",
        avgMm: Double? = null, pcoMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
    ) {
        val showDualLines = avgMm != null
        val colW = max(24f, rect.width() * 0.90f)
        val nowStr = mmText(pcoMm)
        val avgStr = avgMm?.let { "Med ${mmText(it)}" } ?: ""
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

        if (nowOutOfRange && pcoMm != null) {
            val xDot = xFor(pcoMm)
            val strokeInset = max(1.8f, body.height() * 0.06f) * 0.5f
            val leftBound = body.left + strokeInset
            val rightBound = body.right - strokeInset
            val topBound = body.top + strokeInset
            val botBound = body.bottom - strokeInset
            val centerX = body.centerX()
            val warnRect = RectF(min(centerX, xDot).coerceIn(leftBound, rightBound), topBound, max(centerX, xDot).coerceIn(leftBound, rightBound), botBound)
            if (warnRect.width() > 0.5f && warnRect.height() > 0.5f) {
                c.save()
                c.clipRect(leftBound, topBound, rightBound, botBound)
                c.drawRect(warnRect, fillPaint(theme.warning, alpha = 150))
                c.restore()
            }
        }

        c.drawRoundRect(body, radius, radius, strokePaint(theme.grid, max(1.8f, body.height() * 0.06f)))
        c.drawLine(body.centerX(), body.top + 2f, body.centerX(), body.bottom - 2f, strokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true))

        val leftTag = if (isLeft) "EXT" else "INT"
        val rightTag = if (isLeft) "INT" else "EXT"
        c.drawText(leftTag, body.left + 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.LEFT))
        c.drawText(rightTag, body.right - 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.RIGHT))
        c.drawText(label, body.centerX(), topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.CENTER))

        if (pcoMm != null) {
            val x = xFor(pcoMm)
            val rDot = max(5f, min(body.height() * 0.34f, 9f))
            val dotColor = when {
                nowOutOfRange -> theme.warning
                pcoMm > 0.0 -> theme.pcoPos
                pcoMm < 0.0 -> theme.pcoNeg
                else -> theme.text
            }
            c.drawCircle(x, body.centerY(), rDot, fillPaint(dotColor))
            c.drawCircle(x, body.centerY(), rDot, strokePaint(theme.background, max(1.6f, rDot * 0.28f)))
        }

        val valueColor = when {
            pcoMm == null -> theme.quiet
            nowOutOfRange -> theme.warning
            pcoMm > 0.0 -> theme.pcoPos
            pcoMm < 0.0 -> theme.pcoNeg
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

        reusePath.apply {
            reset()
            moveTo(rearX, wheelCy)
            lineTo(bbX, bbY)
            lineTo(seatPostTopX, seatPostTopY)
            lineTo(headTubeTopX, headTubeTopY)
            lineTo(frontX, wheelCy)
            moveTo(seatPostTopX, seatPostTopY)
            lineTo(bbX, bbY)
        }
        c.drawPath(reusePath, strokePaint(color, strokeW * 1.05f))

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
        reusePath.apply {
            reset()
            moveTo(hipX, hipY)
            lineTo(shoulderX, shoulderY)
            lineTo(handX, handY)
            moveTo(hipX, hipY)
            lineTo(kneeX, kneeY)
            lineTo(footX, footY)
        }
        c.drawPath(reusePath, strokePaint(color, strokeW * 1.25f))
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

    private fun drawHeaderBar(
        c: Canvas, titleText: String, accentColor: Int, w: Float, theme: Theme, textPx: Float,
    ): Float {
        val baseTitleSize = max(14f, min(textPx * 0.62f, w * 0.068f))
        val titleLeftX = w * 0.03f
        val titleMaxW = w * 0.94f
        val fittedSize = fitTextSize(baseTitleSize, 12f, titleText, titleMaxW, bold = true, condensed = true)
        val tp = textPaint(accentColor, fittedSize, bold = true, condensed = true, align = Paint.Align.LEFT)
        val titleY = fittedSize * 1.12f
        c.drawText(titleText, titleLeftX, titleY, tp)
        val lineY = titleY + max(4f, fittedSize * 0.25f)
        c.drawLine(titleLeftX, lineY, w * 0.97f, lineY, strokePaint(theme.grid, 1.1f, alpha = 130))
        return lineY + 4f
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
        val (titleText, accentColor) = when (kind) {
            FieldKind.FULL, FieldKind.PHASE -> "CICLO DINÁMICO" to theme.text
            FieldKind.ROTARY -> "DATOS DINÁMICOS" to theme.phase
            FieldKind.PCO -> "PCO" to theme.pcoNeg
            FieldKind.POSITION -> "POSICIÓN" to theme.seated
        }
        val top = drawHeaderBar(c, titleText, accentColor, w, theme, textPx)
        val area = RectF(0f, top, w, h)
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
    ) {
        val ppLeftWarn = isArcOutOfStandardRange(data.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct, thresholds.arcsEnabled)
        val ppRightWarn = isArcOutOfStandardRange(data.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct, thresholds.arcsEnabled)
        val pppLeftWarn = isArcOutOfStandardRange(data.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct, thresholds.arcsEnabled)
        val pppRightWarn = isArcOutOfStandardRange(data.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct, thresholds.arcsEnabled)

        val halfW = area.width() / 2f
        val availH = max(14f, area.height())
        val r = max(20f, min(halfW * 0.34f, availH * 0.35f))
        val cy = area.top + availH * 0.50f

        drawSingleCrankSlot(c, area.left, area.top, halfW, area.height(), area.left + halfW * 0.5f, cy, r, data.ppLeft, data.pppLeft, "I", theme, textPx, showAngles, ppWarning = ppLeftWarn, pppWarning = pppLeftWarn)
        drawSingleCrankSlot(c, area.left + halfW, area.top, halfW, area.height(), area.left + halfW * 1.5f, cy, r, data.ppRight, data.pppRight, "D", theme, textPx, showAngles, ppWarning = ppRightWarn, pppWarning = pppRightWarn)
    }

    private fun drawSingleCrankSlot(
        c: Canvas, slotLeft: Float, slotTop: Float, slotW: Float, slotH: Float,
        cx: Float, cy: Float, r: Float, pp: Angles?, ppp: Angles?, label: String,
        theme: Theme, textPx: Float, showAngles: Boolean,
        ppWarning: Boolean = false, pppWarning: Boolean = false,
        innerFillColor: Int? = null, innerTextColor: Int? = null,
        innerCustomText: String? = null, secondaryInnerText: String? = null,
        secondaryInnerColor: Int? = null,
    ) {
        c.save()
        c.clipRect(slotLeft, slotTop, slotLeft + slotW, slotTop + slotH)
        drawCrank(
            c, cx, cy, r, pp, ppp, label, theme, textPx, showAngles, slotW * 0.92f,
            ppWarning, pppWarning, innerFillColor, innerTextColor, innerCustomText,
            secondaryInnerText, secondaryInnerColor,
        )
        c.restore()
    }

    fun drawPedalPair(
        c: Canvas, area: RectF, left: Double?, right: Double?, theme: Theme, textPx: Float,
        histL: IntArray? = null, histR: IntArray? = null, avgLeft: Double? = null, avgRight: Double? = null,
        pcoLeftMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
        pcoRightMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
    ) {
        val halfW = area.width() / 2f
        val pad = halfW * 0.03f
        drawPedal(c, RectF(area.left + pad, area.top, area.left + halfW - pad, area.bottom), left, true, theme, textPx, histL, avgMm = avgLeft, pcoMaxMm = pcoLeftMaxMm)
        drawPedal(c, RectF(area.left + halfW + pad, area.top, area.right - pad, area.bottom), right, false, theme, textPx, histR, avgMm = avgRight, pcoMaxMm = pcoRightMaxMm)
    }

    const val PCO_RANGE_MM = 15f
}