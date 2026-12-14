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
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.HeaderSpeedMode
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.PowerDialMode
import es.dinamicas.karoo.data.SegmentSummary
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.data.WarningThresholds
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Colores duros y saturados para día y noche con contraste alto en carretera. */
class Theme(val night: Boolean) {
    val background = if (night) Color.BLACK else Color.WHITE
    val surface = if (night) Color.rgb(18, 24, 34) else Color.rgb(232, 236, 242)
    val surfaceDeep = if (night) Color.rgb(11, 16, 24) else Color.rgb(218, 224, 234)
    val text = if (night) Color.WHITE else Color.rgb(10, 12, 15)
    val quiet = if (night) Color.rgb(176, 184, 196) else Color.rgb(64, 72, 84)
    val grid = if (night) Color.rgb(64, 82, 110) else Color.rgb(156, 166, 180)
    val phase = if (night) Color.rgb(0, 229, 255) else Color.rgb(0, 119, 182)
    val peak = if (night) Color.rgb(255, 145, 0) else Color.rgb(230, 81, 0)
    val avgPhase = if (night) Color.rgb(41, 182, 246) else Color.rgb(2, 119, 189)
    val avgPeak = if (night) Color.rgb(255, 196, 0) else Color.rgb(216, 67, 21)
    val pcoNeg = if (night) Color.rgb(0, 230, 118) else Color.rgb(0, 137, 52)
    val pcoPos = if (night) Color.rgb(255, 109, 0) else Color.rgb(216, 67, 21)
    val standing = peak
    val seated = phase
    val warning = if (night) Color.rgb(255, 23, 68) else Color.rgb(198, 40, 40)
    val warningSoftBg = if (night) Color.rgb(68, 12, 22) else Color.rgb(255, 218, 224)
}

enum class FieldKind { FULL, PHASE, PCO, POSITION }

private enum class RotatingPageKind {
    FP,
    PPP,
    PCO,
    BALANCE_CADENCE,
    POSITION,
}

object DynamicsPainter {

    private const val MAX_PIXELS = 160_000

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

    fun anglesText(a: Angles?): String = a?.let { "${it.start.roundToInt()}°–${it.end.roundToInt()}°" } ?: "—"

    fun mmText(v: Double?): String =
        v?.let { String.format(Locale.US, "%+d mm", it.roundToInt()).replace('-', '−') } ?: "— mm"

    private fun formatSpeedValue(kmh: Double?): String {
        val v = kmh?.takeIf { it.isFinite() && it >= 0.0 } ?: return "—"
        return String.format(Locale.US, "%.1f", v)
    }

    private fun resolveHeaderSpeed(
        config: PhaseDisplayConfig,
        nowMs: Long,
    ): HeaderSpeedDisplay {
        val speedKmh: Double? = null
        val avgSpeedKmh: Double? = null

        val showAvgNow = when (config.headerSpeedMode) {
            HeaderSpeedMode.SPEED_ONLY -> false
            HeaderSpeedMode.AVG_SPEED_ONLY -> true
            HeaderSpeedMode.AUTO_LOOP -> {
                val cycleMs = max(10, config.headerSpeedCycleSeconds) * 1000L
                val avgMs = max(2, config.headerSpeedAvgSeconds).coerceAtMost((cycleMs / 1000L).toInt() - 2) * 1000L
                val posInCycle = ((nowMs % cycleMs) + cycleMs) % cycleMs
                posInCycle >= (cycleMs - avgMs)
            }
        }

        return if (showAvgNow) {
            HeaderSpeedDisplay("MED", formatSpeedValue(avgSpeedKmh), isAvg = true)
        } else {
            HeaderSpeedDisplay("VEL", formatSpeedValue(speedKmh), isAvg = false)
        }
    }

    private fun isPcoOutOfRange(enabled: Boolean, pcoMm: Double?, maxMm: Int): Boolean {
        if (!enabled || pcoMm == null || maxMm <= 0) return false
        return abs(pcoMm) > maxMm.toDouble()
    }

    private fun isArcOutOfStandardRange(
        enabled: Boolean,
        angles: Angles?,
        minDeg: Double,
        maxDeg: Double,
        tolerancePct: Int,
    ): Boolean {
        if (!enabled || angles == null || tolerancePct <= 0) return false
        val factor = tolerancePct / 100.0
        val low = minDeg * (1.0 - factor)
        val high = maxDeg * (1.0 + factor)
        val arcDeg = angles.arc
        return arcDeg < low || arcDeg > high
    }

    private fun isBalanceOutOfRange(enabled: Boolean, balRightPct: Int?, maxImbalancePct: Int): Boolean {
        if (!enabled || balRightPct == null || maxImbalancePct <= 0) return false
        val diff = abs(balRightPct - 50) * 2
        return diff > maxImbalancePct
    }

    private fun isCadenceOutOfRange(enabled: Boolean, cadenceRpm: Int?, minRpm: Int, maxRpm: Int): Boolean {
        if (!enabled) return false
        val c = cadenceRpm ?: return false
        if (c <= 0) return false
        if (minRpm > 0 && c < minRpm) return true
        if (maxRpm > 0 && c > maxRpm) return true
        return false
    }

    private fun activePowerSubmode(config: PhaseDisplayConfig, nowMs: Long): PowerDialMode {
        if (!config.powerAutoLoop) return config.powerDialMode
        val intervalMs = max(2, config.autoLoopSeconds) * 1000L
        val step = ((nowMs / intervalMs) % 3L).toInt()
        return when (step) {
            0 -> PowerDialMode.INSTANT_BOTH
            1 -> PowerDialMode.INSTANT_AVG
            else -> PowerDialMode.INSTANT_NORMALIZED
        }
    }

    private fun activeBalanceSubmode(config: PhaseDisplayConfig, nowMs: Long): BalanceDisplayMode {
        if (!config.balanceAutoLoop) return config.balanceDisplayMode
        val intervalMs = max(2, config.autoLoopSeconds) * 1000L
        val step = ((nowMs / intervalMs) % 2L).toInt()
        return if (step == 0) BalanceDisplayMode.PERCENT else BalanceDisplayMode.WATTS
    }

    private fun activePagesFor(config: PhaseDisplayConfig, is4L: Boolean): List<RotatingPageKind> {
        val pages = mutableListOf<RotatingPageKind>()
        if (config.showNowPp || config.showAvgPp) pages += RotatingPageKind.FP
        if (config.showNowPpp || config.showAvgPpp) pages += RotatingPageKind.PPP
        if (config.showPcoPage) pages += RotatingPageKind.PCO
        if (config.showBalanceCadencePage) pages += RotatingPageKind.BALANCE_CADENCE
        if (config.showPositionPage) pages += RotatingPageKind.POSITION
        if (pages.isEmpty()) {
            pages += if (is4L) RotatingPageKind.FP else RotatingPageKind.BALANCE_CADENCE
        }
        return pages
    }

    private fun currentRotatingPage(config: PhaseDisplayConfig, is4L: Boolean, nowMs: Long): Pair<RotatingPageKind, Int> {
        val pages = activePagesFor(config, is4L)
        val idx = if (config.pageAutoLoop && pages.size > 1) {
            val stepMs = max(2, config.autoLoopSeconds) * 1000L
            ((nowMs / stepMs) % pages.size).toInt()
        } else {
            0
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
        c: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radiusPx: Float,
        fillColor: Int,
        borderColor: Int,
        borderWidthPx: Float = 1.6f,
        fillAlpha: Int = 255,
        borderAlpha: Int = 210,
        secondColor: Int? = null,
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

    /** Círculo completo de 360° con arcos de FP y Pico sobre la circunferencia completa. */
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
        secondaryInnerText: String? = null,
        secondaryInnerColor: Int? = null,
    ) {
        val safeR = max(12f, r)
        val outerRingW = max(3.6f, safeR * 0.11f)
        val innerRingW = max(3.0f, safeR * 0.095f)
        val ringGap = max(2.2f, safeR * 0.045f)

        val outerR = safeR - outerRingW * 0.5f
        val innerR = outerR - outerRingW * 0.5f - ringGap - innerRingW * 0.5f
        val centerFillR = max(4f, innerR - innerRingW * 0.5f - ringGap)

        c.drawCircle(cx, cy, centerFillR, fillPaint(innerFillColor ?: theme.surfaceDeep, alpha = 240))

        // Circunferencia completa de 360° para el arco de Fase (FP)
        c.drawCircle(cx, cy, outerR, strokePaint(theme.grid, outerRingW, alpha = 120))
        val ppColor = if (ppWarning) theme.warning else theme.phase
        val ppSweep = pp?.let { max(18f, it.arc.toFloat().coerceIn(0f, 360f)) } ?: 255f
        val ppStart = pp?.let { (it.start - 90.0).toFloat() } ?: -135f
        reuseArcRectF.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        c.drawArc(reuseArcRectF, ppStart, ppSweep, false, strokePaint(ppColor, outerRingW, alpha = 255))

        // Circunferencia completa de 360° para el arco de Pico (PPP)
        c.drawCircle(cx, cy, innerR, strokePaint(theme.grid, innerRingW, alpha = 110))
        val pppColor = if (pppWarning) theme.warning else theme.peak
        val pppSweep = ppp?.let { max(14f, it.arc.toFloat().coerceIn(0f, 360f)) } ?: 135f
        val pppStart = ppp?.let { (it.start - 90.0).toFloat() } ?: -90f
        reuseArcRectF.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        c.drawArc(reuseArcRectF, pppStart, pppSweep, false, strokePaint(pppColor, innerRingW, alpha = 255))

        val textToDraw = innerCustomText ?: label
        if (textToDraw.isNotEmpty()) {
            val textColor = innerTextColor ?: theme.text
            val maxInnerW = centerFillR * 1.78f
            val hasSub = !secondaryInnerText.isNullOrEmpty()
            val baseInnerSize = if (hasSub) {
                min(centerFillR * 0.68f, textPx * 1.15f)
            } else {
                min(centerFillR * 0.92f, textPx * 1.25f)
            }
            val fittedInnerSize = fitTextSize(
                desiredPx = baseInnerSize,
                minPx = min(14f, centerFillR * 0.56f),
                text = textToDraw,
                maxWidth = maxInnerW,
                bold = true,
                condensed = true,
            )
            val lp = textPaint(textColor, fittedInnerSize, bold = true, condensed = true)
            if (hasSub) {
                val subTxt = secondaryInnerText!!
                val subSize = fitTextSize(
                    desiredPx = fittedInnerSize * 0.64f,
                    minPx = min(12f, centerFillR * 0.44f),
                    text = subTxt,
                    maxWidth = maxInnerW,
                    bold = true,
                    condensed = true,
                )
                val sp = textPaint(secondaryInnerColor ?: theme.phase, subSize, bold = true, condensed = true)
                val totalH = lp.textSize + sp.textSize * 1.15f
                val mainBaseY = cy - totalH * 0.5f + lp.textSize * 0.86f
                val subBaseY = mainBaseY + sp.textSize * 1.22f
                c.drawText(textToDraw, cx, mainBaseY, lp)
                c.drawText(subTxt, cx, subBaseY, sp)
            } else {
                c.drawText(textToDraw, cx, cy + lp.textSize * 0.35f, lp)
            }
        }
    }

    /** Pantalla con diales de 360° arriba y tarjeta paginada de gran formato abajo (toque o auto-loop). */
    fun drawPhaseField(
        c: Canvas,
        area: RectF,
        state: LiveState,
        theme: Theme,
        textPx: Float,
        config: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
        isFourLineMode: Boolean = false,
    ) {
        val nowSnap = state.now
        val ride = state.ride
        val nowMs = System.currentTimeMillis()

        val ppLeftWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, nowSnap.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct)
        val ppRightWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, nowSnap.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct)
        val pppLeftWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, nowSnap.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct)
        val pppRightWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, nowSnap.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct)

        val pcoL = nowSnap.pcoLeftMm?.toDouble()
        val pcoR = nowSnap.pcoRightMm?.toDouble()
        val warnPcoL = isPcoOutOfRange(thresholds.pcoEnabled, pcoL, thresholds.pcoLeftMaxMm)
        val warnPcoR = isPcoOutOfRange(thresholds.pcoEnabled, pcoR, thresholds.pcoRightMaxMm)

        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val warnBal = isBalanceOutOfRange(thresholds.balanceEnabled, balRight, thresholds.balanceMaxImbalancePct)
        val warnCad = isCadenceOutOfRange(thresholds.cadenceEnabled, nowSnap.cadenceRpm, thresholds.cadenceMinRpm, thresholds.cadenceMaxRpm)

        val totalH = max(0f, area.height())
        if (totalH <= 12f || area.width() <= 24f) return

        val padX = max(6f, area.width() * 0.02f)
        val gapY = max(6f, totalH * 0.02f)
        val allowDials = config.showCranks && (!isFourLineMode || config.activeMetricBlocksCount <= PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS)

        val dialsH = if (allowDials) max(76f, totalH * 0.44f) else 0f
        val cardTop = area.top + (if (allowDials) dialsH + gapY else 0f)
        val cardBottom = area.bottom - max(2f, totalH * 0.01f)

        if (allowDials) {
            val halfW = area.width() * 0.5f
            val cy = area.top + dialsH * 0.5f
            val r = max(20f, min(halfW * 0.42f, dialsH * 0.46f))
            val powerMode = activePowerSubmode(config, nowMs)
            val balMode = activeBalanceSubmode(config, nowMs)
            val nowW = nowSnap.powerW?.takeIf { it > 0 }?.toDouble()
            val avgW = ride?.avgPowerW?.takeIf { it > 0.0 }
            val npW = ride?.normPowerW?.takeIf { it > 0.0 }

            val leftMain = when (config.crankCenterMode) {
                CrankCenterMode.POWER -> nowW?.let { "${it.roundToInt()} W" } ?: "—"
                CrankCenterMode.BALANCE -> if (balMode == BalanceDisplayMode.PERCENT) {
                    balLeft?.let { "$it%" } ?: "—"
                } else {
                    if (nowW != null && balLeft != null) "${(nowW * balLeft / 100.0).roundToInt()} W" else "—"
                }
                CrankCenterMode.PCO -> mmText(pcoL)
                CrankCenterMode.CADENCE -> nowSnap.cadenceRpm?.let { "$it" } ?: "—"
                CrankCenterMode.LEFT_RIGHT -> if (config.showLeftRightLabels) "I" else ""
            }
            val rightMain = when (config.crankCenterMode) {
                CrankCenterMode.POWER -> when (powerMode) {
                    PowerDialMode.INSTANT_BOTH -> nowW?.let { "${it.roundToInt()} W" } ?: "—"
                    PowerDialMode.INSTANT_AVG -> avgW?.let { "${it.roundToInt()} W" } ?: "—"
                    PowerDialMode.INSTANT_NORMALIZED -> npW?.let { "${it.roundToInt()} W" } ?: "—"
                }
                CrankCenterMode.BALANCE -> if (balMode == BalanceDisplayMode.PERCENT) {
                    balRight?.let { "$it%" } ?: "—"
                } else {
                    if (nowW != null && balRight != null) "${(nowW * balRight / 100.0).roundToInt()} W" else "—"
                }
                CrankCenterMode.PCO -> mmText(pcoR)
                CrankCenterMode.CADENCE -> ride?.avgCadenceRpm?.let { "${it.roundToInt()}" } ?: "—"
                CrankCenterMode.LEFT_RIGHT -> if (config.showLeftRightLabels) "D" else ""
            }

            val leftSub = when (config.crankCenterMode) {
                CrankCenterMode.PCO -> if (config.showLeftRightLabels) "IZQ" else null
                CrankCenterMode.POWER -> mmText(pcoL)
                CrankCenterMode.BALANCE -> if (balMode == BalanceDisplayMode.WATTS && balLeft != null) "$balLeft%" else null
                CrankCenterMode.CADENCE -> "INST"
                CrankCenterMode.LEFT_RIGHT -> nowW?.let { "${it.roundToInt()} W" }
            }
            val rightSub = when (config.crankCenterMode) {
                CrankCenterMode.PCO -> if (config.showLeftRightLabels) "DER" else null
                CrankCenterMode.POWER -> when (powerMode) {
                    PowerDialMode.INSTANT_BOTH -> mmText(pcoR)
                    PowerDialMode.INSTANT_AVG -> "MED"
                    PowerDialMode.INSTANT_NORMALIZED -> "NP"
                }
                CrankCenterMode.BALANCE -> if (balMode == BalanceDisplayMode.WATTS && balRight != null) "$balRight%" else null
                CrankCenterMode.CADENCE -> "MED"
                CrankCenterMode.LEFT_RIGHT -> nowW?.let { "${it.roundToInt()} W" }
            }

            drawSingleCrankSlot(
                c = c,
                slotLeft = area.left,
                slotTop = area.top,
                slotW = halfW,
                slotH = dialsH,
                cx = area.left + halfW * 0.5f,
                cy = cy,
                r = r,
                pp = nowSnap.ppLeft,
                ppp = nowSnap.pppLeft,
                label = "I",
                theme = theme,
                textPx = textPx * 1.15f,
                showAngles = false,
                ppWarning = ppLeftWarn,
                pppWarning = pppLeftWarn,
                innerFillColor = if (warnPcoL) theme.warningSoftBg else theme.surfaceDeep,
                innerTextColor = if (warnPcoL) theme.warning else theme.text,
                innerCustomText = leftMain,
                secondaryInnerText = leftSub,
                secondaryInnerColor = if (warnPcoL) theme.warning else theme.phase,
            )
            drawSingleCrankSlot(
                c = c,
                slotLeft = area.left + halfW,
                slotTop = area.top,
                slotW = halfW,
                slotH = dialsH,
                cx = area.left + halfW * 1.5f,
                cy = cy,
                r = r,
                pp = nowSnap.ppRight,
                ppp = nowSnap.pppRight,
                label = "D",
                theme = theme,
                textPx = textPx * 1.15f,
                showAngles = false,
                ppWarning = ppRightWarn,
                pppWarning = pppRightWarn,
                innerFillColor = if (warnPcoR) theme.warningSoftBg else theme.surfaceDeep,
                innerTextColor = if (warnPcoR) theme.warning else theme.text,
                innerCustomText = rightMain,
                secondaryInnerText = rightSub,
                secondaryInnerColor = if (warnPcoR) theme.warning else theme.peak,
            )
        }

        if (cardBottom - cardTop < 28f) return

        val pages = activePagesFor(config, isFourLineMode)
        val (page, pageIdx) = currentRotatingPage(config, isFourLineMode, nowMs)
        val modeTag = if (config.pageAutoLoop) "AUTO ${config.autoLoopSeconds}s" else "TOQUE"
        val footerText = "PAG ${pageIdx + 1}/${pages.size} · $modeTag"

        when (page) {
            RotatingPageKind.FP -> {
                val mainL = if (config.showNowPp) anglesText(nowSnap.ppLeft) else deg(ride?.ppLeft?.arc)
                val mainR = if (config.showNowPp) anglesText(nowSnap.ppRight) else deg(ride?.ppRight?.arc)
                val subL = if (config.showAvgPp) "MED: ${deg(ride?.ppLeft?.arc)}" else ""
                val subR = if (config.showAvgPp) "MED: ${deg(ride?.ppRight?.arc)}" else ""
                drawBigHeroCard(
                    c = c,
                    left = area.left + padX,
                    top = cardTop,
                    right = area.right - padX,
                    bottom = cardBottom,
                    header = "FASE DE POTENCIA (FP)",
                    colTitleL = "IZQUIERDA",
                    colTitleR = "DERECHA",
                    mainL = mainL,
                    mainR = mainR,
                    subL = subL,
                    subR = subR,
                    accent = theme.phase,
                    subColor = theme.avgPhase,
                    warnL = ppLeftWarn,
                    warnR = ppRightWarn,
                    footer = footerText,
                    theme = theme,
                )
            }
            RotatingPageKind.PPP -> {
                val mainL = if (config.showNowPpp) anglesText(nowSnap.pppLeft) else deg(ride?.pppLeft?.arc)
                val mainR = if (config.showNowPpp) anglesText(nowSnap.pppRight) else deg(ride?.pppRight?.arc)
                val subL = if (config.showAvgPpp) "MED: ${deg(ride?.pppLeft?.arc)}" else ""
                val subR = if (config.showAvgPpp) "MED: ${deg(ride?.pppRight?.arc)}" else ""
                drawBigHeroCard(
                    c = c,
                    left = area.left + padX,
                    top = cardTop,
                    right = area.right - padX,
                    bottom = cardBottom,
                    header = "PICO DE POTENCIA (PPP)",
                    colTitleL = "IZQUIERDA",
                    colTitleR = "DERECHA",
                    mainL = mainL,
                    mainR = mainR,
                    subL = subL,
                    subR = subR,
                    accent = theme.peak,
                    subColor = theme.avgPeak,
                    warnL = pppLeftWarn,
                    warnR = pppRightWarn,
                    footer = footerText,
                    theme = theme,
                )
            }
            RotatingPageKind.PCO -> {
                val mainL = mmText(pcoL)
                val mainR = mmText(pcoR)
                val subL = ride?.pcoLeft?.let { "MED: ${mmText(it)}" } ?: ""
                val subR = ride?.pcoRight?.let { "MED: ${mmText(it)}" } ?: ""
                drawBigHeroCard(
                    c = c,
                    left = area.left + padX,
                    top = cardTop,
                    right = area.right - padX,
                    bottom = cardBottom,
                    header = "PUNTO CENTRO PEDALEO (PCO)",
                    colTitleL = "IZQUIERDA",
                    colTitleR = "DERECHA",
                    mainL = mainL,
                    mainR = mainR,
                    subL = subL,
                    subR = subR,
                    accent = theme.phase,
                    subColor = theme.quiet,
                    warnL = warnPcoL,
                    warnR = warnPcoR,
                    footer = footerText,
                    theme = theme,
                )
            }
            RotatingPageKind.BALANCE_CADENCE -> {
                val balTxt = if (balLeft != null && balRight != null) "$balLeft% / $balRight%" else "—"
                val cadTxt = nowSnap.cadenceRpm?.let { "$it rpm" } ?: "—"
                val balSub = if (balLeft != null && balRight != null) {
                    val diff = abs(balLeft - balRight)
                    if (diff == 0) "EQUILIBRADO" else "DIF: $diff%"
                } else ""
                val cadSub = ride?.avgCadenceRpm?.let { "MED: ${it.roundToInt()} rpm" } ?: ""
                drawBigHeroCard(
                    c = c,
                    left = area.left + padX,
                    top = cardTop,
                    right = area.right - padX,
                    bottom = cardBottom,
                    header = "BALANCE Y CADENCIA",
                    colTitleL = "BALANCE I/D",
                    colTitleR = "CADENCIA",
                    mainL = balTxt,
                    mainR = cadTxt,
                    subL = balSub,
                    subR = cadSub,
                    accent = theme.phase,
                    subColor = theme.quiet,
                    warnL = warnBal,
                    warnR = warnCad,
                    footer = footerText,
                    theme = theme,
                )
            }
            RotatingPageKind.POSITION -> {
                val cardRect = RectF(area.left + padX, cardTop, area.right - padX, cardBottom)
                drawCardSurface(
                    c = c,
                    left = cardRect.left,
                    top = cardRect.top,
                    right = cardRect.right,
                    bottom = cardRect.bottom,
                    radiusPx = min(14f, cardRect.height() * 0.08f),
                    fillColor = theme.surface,
                    borderColor = theme.phase,
                    borderWidthPx = 1.6f,
                    fillAlpha = 248,
                    borderAlpha = 210,
                    secondColor = theme.surfaceDeep,
                )
                drawPosition(
                    c = c,
                    rect = RectF(cardRect.left + 4f, cardRect.top + 4f, cardRect.right - 4f, cardRect.bottom - 18f),
                    position = nowSnap.position,
                    ride = ride,
                    theme = theme,
                    textPx = textPx * 1.15f,
                )
                val fp = textPaint(theme.quiet, max(11f, min(14f, cardRect.height() * 0.06f)), bold = true, condensed = true)
                c.drawText(footerText, cardRect.centerX(), cardRect.bottom - 5f, fp)
            }
        }
    }

    /** Tarjeta única amplia de gran legibilidad; sombrea en rojo la mitad que exceda el rango. */
    private fun drawBigHeroCard(
        c: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        header: String,
        colTitleL: String,
        colTitleR: String,
        mainL: String,
        mainR: String,
        subL: String,
        subR: String,
        accent: Int,
        subColor: Int,
        warnL: Boolean,
        warnR: Boolean,
        footer: String,
        theme: Theme,
    ) {
        val w = right - left
        val h = bottom - top
        if (w <= 20f || h <= 24f) return

        val radius = min(14f, h * 0.08f)
        val anyWarn = warnL || warnR
        drawCardSurface(
            c = c,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            radiusPx = radius,
            fillColor = theme.surface,
            borderColor = if (anyWarn) theme.warning else accent,
            borderWidthPx = if (anyWarn) 2.2f else 1.6f,
            fillAlpha = 248,
            borderAlpha = 225,
            secondColor = theme.surfaceDeep,
        )

        val midX = (left + right) * 0.5f
        val inset = max(3f, radius * 0.45f)
        val bodyTop = top + max(24f, h * 0.21f)
        val bodyBottom = bottom - max(18f, h * 0.12f)

        if (warnL) {
            c.save()
            c.clipRect(left + inset, bodyTop, midX - 2f, bodyBottom)
            c.drawRoundRect(RectF(left + inset, bodyTop, midX - 2f, bodyBottom), radius * 0.7f, radius * 0.7f, fillPaint(theme.warningSoftBg, alpha = 235))
            c.restore()
        }
        if (warnR) {
            c.save()
            c.clipRect(midX + 2f, bodyTop, right - inset, bodyBottom)
            c.drawRoundRect(RectF(midX + 2f, bodyTop, right - inset, bodyBottom), radius * 0.7f, radius * 0.7f, fillPaint(theme.warningSoftBg, alpha = 235))
            c.restore()
        }

        val headerSize = fitTextSize(min(h * 0.11f, 18f), 12f, header, w * 0.90f, bold = true, condensed = true)
        val hp = textPaint(if (anyWarn) theme.warning else accent, headerSize, bold = true, condensed = true)
        c.drawText(header, midX, top + headerSize + max(4f, h * 0.025f), hp)

        val colW = max(24f, w * 0.45f)
        val cxL = left + w * 0.25f
        val cxR = left + w * 0.75f

        val colTitleSize = fitTextSize(min(h * 0.095f, 16f), 11f, maxOf(colTitleL, colTitleR), colW * 0.95f, bold = true, condensed = true)
        val subSize = if (subL.isNotEmpty() || subR.isNotEmpty()) {
            fitTextSize(min(h * 0.11f, 19f), 11.5f, maxOf(subL, subR), colW * 0.95f, bold = true, condensed = true)
        } else 0f
        val mainSize = fitTextSize(
            desiredPx = min(h * 0.26f, 46f),
            minPx = 16f,
            text = maxOf(mainL, mainR),
            maxWidth = colW * 0.96f,
            bold = true,
            condensed = true,
        )

        val colTitleY = bodyTop + colTitleSize + 2f
        val subY = if (subSize > 0f) bodyBottom - max(4f, h * 0.015f) else bodyBottom
        val mainAreaTop = colTitleY + 4f
        val mainAreaBottom = if (subSize > 0f) subY - subSize - 4f else bodyBottom - 4f
        val mainY = (mainAreaTop + mainAreaBottom) * 0.5f + mainSize * 0.35f

        c.drawLine(midX, bodyTop + 2f, midX, bodyBottom - 2f, strokePaint(theme.grid, 1.3f, alpha = 150))

        c.drawText(colTitleL, cxL, colTitleY, textPaint(if (warnL) theme.warning else theme.quiet, colTitleSize, bold = true, condensed = true))
        c.drawText(colTitleR, cxR, colTitleY, textPaint(if (warnR) theme.warning else theme.quiet, colTitleSize, bold = true, condensed = true))

        c.drawText(mainL, cxL, mainY, textPaint(if (warnL) theme.warning else theme.text, mainSize, bold = true, condensed = true))
        c.drawText(mainR, cxR, mainY, textPaint(if (warnR) theme.warning else theme.text, mainSize, bold = true, condensed = true))

        if (subSize > 0f) {
            if (subL.isNotEmpty()) {
                c.drawText(subL, cxL, subY, textPaint(if (warnL) theme.warning else subColor, subSize, bold = true, condensed = true))
            }
            if (subR.isNotEmpty()) {
                c.drawText(subR, cxR, subY, textPaint(if (warnR) theme.warning else subColor, subSize, bold = true, condensed = true))
            }
        }

        val footSize = fitTextSize(min(h * 0.075f, 13.5f), 10.5f, footer, w * 0.90f, bold = true, condensed = true)
        c.drawText(footer, midX, bottom - max(4f, h * 0.018f), textPaint(theme.quiet, footSize, bold = true, condensed = true))
    }

    fun drawPedal(
        c: Canvas,
        rect: RectF,
        pcoMm: Double?,
        isLeft: Boolean,
        theme: Theme,
        textPx: Float,
        hist: IntArray? = null,
        label: String = if (isLeft) "IZQ" else "DER",
        avgMm: Double? = null,
        pcoMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
        pcoEnabled: Boolean = true,
    ) {
        val showDualLines = avgMm != null
        val colW = max(24f, rect.width() * 0.90f)
        val nowStr = mmText(pcoMm)
        val avgStr = avgMm?.let { "Med ${mmText(it)}" } ?: ""
        val h = rect.height()

        val labelSize = fitTextSize(desiredPx = min(textPx * 0.56f, h * 0.12f), minPx = 10f, text = "EXT", maxWidth = colW * 0.34f, bold = true)
        val valueBaseSize = fitTextSize(desiredPx = min(textPx * 0.92f, h * 0.24f), minPx = 13f, text = nowStr, maxWidth = colW, bold = true)
        val avgSize = if (showDualLines) {
            fitTextSize(desiredPx = min(valueBaseSize * 0.76f, h * 0.145f), minPx = 10f, text = avgStr, maxWidth = colW, bold = true)
        } else 0f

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

        val nowOutOfRange = isPcoOutOfRange(pcoEnabled, pcoMm, pcoMaxMm)
        val avgOutOfRange = isPcoOutOfRange(pcoEnabled, avgMm, pcoMaxMm)

        val half = body.width() * 0.46f
        val scale = half / PCO_RANGE_MM
        fun xFor(mm: Double): Float {
            val outward = if (isLeft) -1f else 1f
            val clamped = mm.coerceIn(-PCO_RANGE_MM.toDouble(), PCO_RANGE_MM.toDouble())
            return body.centerX() + outward * (clamped * scale).toFloat()
        }

        val radius = min(body.height() * 0.32f, body.width() * 0.14f)
        c.drawRoundRect(body, radius, radius, fillPaint(if (nowOutOfRange) theme.warningSoftBg else theme.surface))

        if (nowOutOfRange && pcoMm != null) {
            val xDot = xFor(pcoMm)
            val strokeInset = max(1.8f, body.height() * 0.06f) * 0.5f
            val leftBound = body.left + strokeInset
            val rightBound = body.right - strokeInset
            val topBound = body.top + strokeInset
            val botBound = body.bottom - strokeInset
            val centerX = body.centerX()
            val warnRect = RectF(
                min(centerX, xDot).coerceIn(leftBound, rightBound),
                topBound,
                max(centerX, xDot).coerceIn(leftBound, rightBound),
                botBound,
            )
            if (warnRect.width() > 0.5f && warnRect.height() > 0.5f) {
                c.save()
                c.clipRect(leftBound, topBound, rightBound, botBound)
                c.drawRect(warnRect, fillPaint(theme.warning, alpha = 155))
                c.restore()
            }
        }

        c.drawRoundRect(body, radius, radius, strokePaint(if (nowOutOfRange) theme.warning else theme.grid, max(1.8f, body.height() * 0.06f)))
        c.drawLine(body.centerX(), body.top + 2f, body.centerX(), body.bottom - 2f, strokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true))

        val leftTag = if (isLeft) "EXT" else "INT"
        val rightTag = if (isLeft) "INT" else "EXT"
        c.drawText(leftTag, body.left + 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.LEFT))
        c.drawText(rightTag, body.right - 2f, topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.RIGHT))
        c.drawText(label, body.centerX(), topLabelY, textPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.CENTER))

        if (hist != null) {
            val maxBin = hist.maxOrNull()?.takeIf { it > 0 }
            if (maxBin != null) {
                val barPaint = fillPaint(theme.pcoNeg, alpha = 135)
                val bw = max(1.5f, scale * 0.85f)
                for (i in hist.indices) {
                    val count = hist[i]
                    if (count == 0) continue
                    val x = xFor((i - 20).toDouble())
                    val barH = body.height() * 0.78f * count / maxBin
                    c.drawRect(x - bw / 2f, body.centerY() - barH / 2f, x + bw / 2f, body.centerY() + barH / 2f, barPaint)
                }
            }
        }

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
        val wheelPaint = strokePaint(gridColor, strokeW * 0.9f)
        val bikePaint = strokePaint(color, strokeW * 1.05f)
        val riderPaint = strokePaint(color, strokeW * 1.25f)
        val headFill = fillPaint(color)

        c.drawCircle(rearX, wheelCy, wheelR, wheelPaint)
        c.drawCircle(frontX, wheelCy, wheelR, wheelPaint)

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
        c.drawPath(reusePath, bikePaint)

        c.drawLine(seatPostTopX - w * 0.055f, seatPostTopY, seatPostTopX + w * 0.055f, seatPostTopY, bikePaint)
        reusePath.apply {
            reset()
            moveTo(headTubeTopX, headTubeTopY)
            lineTo(headTubeTopX + w * 0.055f, headTubeTopY - h * 0.03f)
            quadTo(headTubeTopX + w * 0.12f, headTubeTopY + h * 0.06f, headTubeTopX + w * 0.045f, headTubeTopY + h * 0.14f)
        }
        c.drawPath(reusePath, bikePaint)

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

        c.drawCircle(headX, headY, headR, headFill)
        reusePath.apply {
            reset()
            moveTo(hipX, hipY)
            lineTo(shoulderX, shoulderY)
            lineTo(handX, handY)
            moveTo(hipX, hipY)
            lineTo(kneeX, kneeY)
            lineTo(footX, footY)
        }
        c.drawPath(reusePath, riderPaint)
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
            val rawStand = ride?.standingPct ?: ((standingSec.toDouble() * 100.0) / totalSec)
            (100.0 - rawStand).coerceIn(0.0, 100.0)
        } else 0.0
        val standingPct = if (hasSessionData) (100.0 - seatedPct).coerceIn(0.0, 100.0) else 0.0

        val padX = max(6f, rect.width() * 0.04f)
        val contentW = max(24f, rect.width() - padX * 2f)
        val h = rect.height()
        val compactBox = h < textPx * 5.2f

        val postureSize = fitTextSize(min(h * 0.18f, max(14f, textPx * 0.72f)), 12f, postureWord, contentW * 0.68f, bold = true)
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

        val colTitleSize = fitTextSize(min(metricsAreaH * 0.25f, max(11f, textPx * 0.56f)), 10f, "SENTADO", colW * 0.96f, bold = true)
        val timeValueSize = fitTextSize(min(metricsAreaH * 0.42f, max(15f, textPx * 0.92f)), 12f, "52m 10s", colW * 0.96f, bold = true)
        val subMetricSize = fitTextSize(min(metricsAreaH * 0.25f, max(11f, textPx * 0.56f)), 9.5f, standingSubStr, colW * 0.98f, bold = true, condensed = true)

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
        val maxCap = max(13f, min(rect.height() * 0.18f, rect.width() * 0.11f))
        var baseSize = max(12f, min(maxCap, textPx * 0.46f))
        val words = message.split(" ")
        val longestWord = words.maxByOrNull { it.length } ?: message
        baseSize = fitTextSize(baseSize, 11f, longestWord, maxLineW, bold = true, condensed = true)

        var lines = emptyList<String>()
        while (baseSize >= 11f) {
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
            if (built.size * lh <= rect.height() * 0.90f || baseSize <= 11f) {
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
        c: Canvas,
        titleText: String,
        shortTitle: String,
        showSpeedPill: Boolean,
        speedDisplay: HeaderSpeedDisplay?,
        w: Float,
        theme: Theme,
        textPx: Float,
    ): Float {
        val baseTitleSize = max(15f, min(textPx * 0.78f, w * 0.098f))
        val pillAccent = if (speedDisplay?.isAvg == true) theme.avgPhase else theme.phase

        var pillRightX = w * 0.97f
        var pillLeftX = pillRightX
        val pillTopY = max(2f, baseTitleSize * 0.15f)
        var pillBottomY = pillTopY + baseTitleSize * 1.75f

        if (showSpeedPill && speedDisplay != null) {
            val numSize = fitTextSize(baseTitleSize * 1.35f, 17f, speedDisplay.valueText, w * 0.25f, bold = true, condensed = true)
            val tagSize = max(11f, numSize * 0.45f)
            val unitSize = max(11f, numSize * 0.43f)

            val numW = textPaint(theme.text, numSize, bold = true, condensed = true).measureText(speedDisplay.valueText)
            val metaW = max(
                textPaint(pillAccent, tagSize, bold = true, condensed = true).measureText(speedDisplay.tag),
                textPaint(theme.quiet, unitSize, bold = true, condensed = true).measureText("km/h"),
            )
            val padH = max(8f, numSize * 0.32f)
            val gapNumMeta = max(4f, numSize * 0.16f)
            val pillW = padH * 2f + numW + gapNumMeta + metaW

            val innerH = max(numSize * 1.05f, tagSize + unitSize + 2f)
            val padV = max(4f, innerH * 0.22f)
            pillBottomY = pillTopY + innerH + padV * 2f
            pillLeftX = max(w * 0.48f, pillRightX - pillW)

            val r = (pillBottomY - pillTopY) * 0.36f
            drawCardSurface(
                c = c,
                left = pillLeftX,
                top = pillTopY,
                right = pillRightX,
                bottom = pillBottomY,
                radiusPx = r,
                fillColor = theme.surface,
                borderColor = pillAccent,
                borderWidthPx = 1.6f,
                fillAlpha = 245,
                borderAlpha = 225,
                secondColor = theme.surfaceDeep,
            )

            val pillCenterY = (pillTopY + pillBottomY) * 0.5f
            val numPaint = textPaint(theme.text, numSize, bold = true, condensed = true, align = Paint.Align.LEFT)
            val numX = pillLeftX + padH
            c.drawText(speedDisplay.valueText, numX, pillCenterY + numPaint.textSize * 0.35f, numPaint)

            val metaX = numX + numW + gapNumMeta
            val tagPaint = textPaint(pillAccent, tagSize, bold = true, condensed = true, align = Paint.Align.LEFT)
            val unitPaint = textPaint(theme.quiet, unitSize, bold = true, condensed = true, align = Paint.Align.LEFT)
            c.drawText(speedDisplay.tag, metaX, pillCenterY - 1f, tagPaint)
            c.drawText("km/h", metaX, pillCenterY + unitPaint.textSize * 0.92f, unitPaint)
        }

        val titleMaxW = if (showSpeedPill && speedDisplay != null) {
            max(40f, (pillLeftX - w * 0.05f))
        } else {
            w * 0.94f
        }

        val fullPaint = textPaint(theme.text, baseTitleSize, bold = true, align = Paint.Align.LEFT)
        val chosen = if (fullPaint.measureText(titleText) <= titleMaxW) titleText else shortTitle
        val tp = textPaint(theme.text, baseTitleSize, bold = true, condensed = true, align = Paint.Align.LEFT)
        while (tp.measureText(chosen) > titleMaxW && tp.textSize > 14f) {
            tp.textSize *= 0.92f
        }

        val headerBottomY = if (showSpeedPill && speedDisplay != null) {
            max(pillBottomY, pillTopY + tp.textSize * 1.45f)
        } else {
            tp.textSize * 1.35f
        }
        val titleY = if (showSpeedPill && speedDisplay != null) {
            (pillTopY + pillBottomY) * 0.5f + tp.textSize * 0.35f
        } else {
            tp.textSize * 1.15f
        }

        c.drawText(chosen, w * 0.03f, titleY, tp)
        return headerBottomY + max(4f, tp.textSize * 0.22f)
    }

    fun renderField(
        kind: FieldKind,
        state: LiveState,
        widthPx: Int,
        heightPx: Int,
        textPx: Float,
        night: Boolean,
        phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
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
        c: Canvas,
        kind: FieldKind,
        state: LiveState,
        w: Float,
        h: Float,
        textPx: Float,
        theme: Theme,
        phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val (titleText, shortTitle) = when (kind) {
            FieldKind.FULL -> "CICLO DINÁMICO" to "CICLO DIN."
            FieldKind.PHASE -> "CICLO DINÁMICO" to "CICLO DIN."
            FieldKind.PCO -> "PCO" to "PCO"
            FieldKind.POSITION -> "POSICIÓN" to "POSICIÓN"
        }
        val showSpeedPill = kind == FieldKind.PHASE || kind == FieldKind.FULL
        val speedDisplay = if (showSpeedPill) {
            resolveHeaderSpeed(phaseConfig, System.currentTimeMillis())
        } else {
            null
        }
        val top = drawHeaderBar(c, titleText, shortTitle, showSpeedPill, speedDisplay, w, theme, textPx)
        val area = RectF(0f, top, w, h)
        val msg = statusMessage(state.status)
        if (msg != null) {
            drawMessage(c, area, msg, theme, textPx, if (state.status == AntLinkStatus.NO_CHANNEL) theme.warning else theme.quiet)
            return
        }
        val nowSnap: Snapshot = state.now
        when (kind) {
            FieldKind.PHASE -> drawPhaseField(c, area, state, theme, textPx, phaseConfig, thresholds, isFourLineMode = false)
            FieldKind.PCO -> drawPedalPair(
                c,
                area,
                nowSnap.pcoLeftMm?.toDouble(),
                nowSnap.pcoRightMm?.toDouble(),
                theme,
                textPx,
                avgLeft = state.ride?.pcoLeft,
                avgRight = state.ride?.pcoRight,
                pcoLeftMaxMm = thresholds.pcoLeftMaxMm,
                pcoRightMaxMm = thresholds.pcoRightMaxMm,
                pcoEnabled = thresholds.pcoEnabled,
            )
            FieldKind.POSITION -> drawPosition(c, area, nowSnap.position, state.ride, theme, textPx)
            FieldKind.FULL -> drawFull(c, area, nowSnap, theme, textPx, thresholds)
        }
    }

    fun drawCrankPair(
        c: Canvas,
        area: RectF,
        data: Snapshot,
        theme: Theme,
        textPx: Float,
        showAngles: Boolean = false,
        thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val ppLeftWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, data.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct)
        val ppRightWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, data.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct)
        val pppLeftWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, data.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct)
        val pppRightWarn = isArcOutOfStandardRange(thresholds.arcsEnabled, data.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct)

        val halfW = area.width() / 2f
        val availH = max(14f, area.height())
        val r = max(12f, min(halfW * 0.40f, availH * 0.46f))
        val cy = max(area.top + r + 3f, area.top + availH * 0.50f)

        drawSingleCrankSlot(c, area.left, area.top, halfW, area.height(), area.left + halfW * 0.5f, cy, r, data.ppLeft, data.pppLeft, "I", theme, textPx, showAngles, ppWarning = ppLeftWarn, pppWarning = pppLeftWarn)
        drawSingleCrankSlot(c, area.left + halfW, area.top, halfW, area.height(), area.left + halfW * 1.5f, cy, r, data.ppRight, data.pppRight, "D", theme, textPx, showAngles, ppWarning = ppRightWarn, pppWarning = pppRightWarn)
    }

    private fun drawSingleCrankSlot(
        c: Canvas,
        slotLeft: Float,
        slotTop: Float,
        slotW: Float,
        slotH: Float,
        cx: Float,
        cy: Float,
        r: Float,
        pp: Angles?,
        ppp: Angles?,
        label: String,
        theme: Theme,
        textPx: Float,
        showAngles: Boolean,
        ppWarning: Boolean = false,
        pppWarning: Boolean = false,
        innerFillColor: Int? = null,
        innerTextColor: Int? = null,
        innerCustomText: String? = null,
        secondaryInnerText: String? = null,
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
        c: Canvas,
        area: RectF,
        left: Double?,
        right: Double?,
        theme: Theme,
        textPx: Float,
        histL: IntArray? = null,
        histR: IntArray? = null,
        avgLeft: Double? = null,
        avgRight: Double? = null,
        pcoLeftMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
        pcoRightMaxMm: Int = WarningThresholds.DEFAULT_PCO_MAX_MM,
        pcoEnabled: Boolean = true,
    ) {
        val halfW = area.width() / 2f
        val pad = halfW * 0.03f
        drawPedal(c, RectF(area.left + pad, area.top, area.left + halfW - pad, area.bottom), left, true, theme, textPx, histL, avgMm = avgLeft, pcoMaxMm = pcoLeftMaxMm, pcoEnabled = pcoEnabled)
        drawPedal(c, RectF(area.left + halfW + pad, area.top, area.right - pad, area.bottom), right, false, theme, textPx, histR, avgMm = avgRight, pcoMaxMm = pcoRightMaxMm, pcoEnabled = pcoEnabled)
    }

    private fun drawFull(
        c: Canvas,
        area: RectF,
        data: Snapshot,
        theme: Theme,
        textPx: Float,
        thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val h = area.height()
        if (h < textPx * 4.5f) {
            drawCrankPair(c, area, data, theme, textPx, showAngles = false, thresholds = thresholds)
            return
        }
        val crankH = h * 0.58f
        val pedalH = h * 0.36f
        val crankArea = RectF(area.left, area.top, area.right, area.top + crankH)
        val pedalArea = RectF(area.left, crankArea.bottom + h * 0.02f, area.right, crankArea.bottom + h * 0.02f + pedalH)

        drawCrankPair(c, crankArea, data, theme, textPx, thresholds = thresholds)
        drawPedalPair(c, pedalArea, data.pcoLeftMm?.toDouble(), data.pcoRightMm?.toDouble(), theme, textPx * 0.85f, pcoLeftMaxMm = thresholds.pcoLeftMaxMm, pcoRightMaxMm = thresholds.pcoRightMaxMm, pcoEnabled = thresholds.pcoEnabled)
    }

    const val PCO_RANGE_MM = 15f
}