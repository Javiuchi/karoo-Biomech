// KAROO BIOMECH - Renderizado de diales 360°, tarjeta paginada con toque/auto-loop y alertas en rojo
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

/** Colores duros y saturados (sin pastel) para día y noche con contraste alto en carretera. */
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
    val warningTint = if (night) Color.rgb(74, 14, 24) else Color.rgb(255, 218, 222)
}

enum class FieldKind { FULL, PHASE, PCO, POSITION }

enum class PhasePageKind {
    FP,
    PPP,
    BALANCE_CADENCE,
    PCO,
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

    fun anglesText(a: Angles?): String =
        a?.let { "${it.start.roundToInt()}°–${it.end.roundToInt()}°" } ?: "—"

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
                val avgMs = max(2, config.headerSpeedAvgSeconds)
                    .coerceAtMost(max(2, (cycleMs / 1000L).toInt() - 2)) * 1000L
                val posInCycle = ((nowMs % cycleMs) + cycleMs) % cycleMs
                posInCycle >= (cycleMs - avgMs)
            }
        }

        return if (showAvgNow) {
            HeaderSpeedDisplay(
                tag = "MED",
                valueText = formatSpeedValue(avgSpeedKmh),
                isAvg = true,
            )
        } else {
            HeaderSpeedDisplay(
                tag = "VEL",
                valueText = formatSpeedValue(speedKmh),
                isAvg = false,
            )
        }
    }

    private fun isPcoOutOfRange(pcoMm: Double?, maxMm: Int): Boolean {
        if (pcoMm == null || maxMm <= 0) return false
        return abs(pcoMm) > maxMm.toDouble()
    }

    private fun isArcOutOfStandardRange(
        angles: Angles?,
        minDeg: Double,
        maxDeg: Double,
        tolerancePct: Int,
    ): Boolean {
        if (angles == null || tolerancePct <= 0) return false
        val factor = tolerancePct / 100.0
        val low = minDeg * (1.0 - factor)
        val high = maxDeg * (1.0 + factor)
        val arcDeg = angles.arc
        return arcDeg < low || arcDeg > high
    }

    private fun isBalanceOutOfRange(balRightPct: Int?, maxImbalancePct: Int): Boolean {
        if (balRightPct == null || maxImbalancePct <= 0) return false
        val diff = abs(balRightPct - 50) * 2
        return diff > maxImbalancePct
    }

    private fun isCadenceOutOfRange(cadenceRpm: Int?, minRpm: Int, maxRpm: Int): Boolean {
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

    private fun buildEnabledPages(config: PhaseDisplayConfig): List<PhasePageKind> {
        val pages = mutableListOf<PhasePageKind>()
        if (config.showNowPp || config.showAvgPp || config.showNowPpRange || config.showAvgPpRange) {
            pages += PhasePageKind.FP
        }
        if (config.showNowPpp || config.showAvgPpp || config.showNowPppRange || config.showAvgPppRange) {
            pages += PhasePageKind.PPP
        }
        pages += PhasePageKind.BALANCE_CADENCE
        pages += PhasePageKind.PCO
        pages += PhasePageKind.POSITION
        return pages
    }

    fun resolveActivePage(
        config: PhaseDisplayConfig,
        manualPageIndex: Int,
        nowMs: Long,
        useAutoLoop: Boolean = false,
    ): Pair<PhasePageKind, Int> {
        val pages = buildEnabledPages(config)
        val total = max(1, pages.size)
        val idx = if (useAutoLoop) {
            val intervalMs = max(2, config.autoLoopSeconds) * 1000L
            ((nowMs / intervalMs) % total.toLong()).toInt()
        } else {
            ((manualPageIndex % total) + total) % total
        }
        return pages[idx] to idx
    }

    fun pageCount(config: PhaseDisplayConfig): Int = max(1, buildEnabledPages(config).size)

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
            p.shader = LinearGradient(
                left,
                top,
                right,
                bottom,
                fillColor,
                secondColor,
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, p)
        p.shader = null
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, strokePaint(borderColor, borderWidthPx, alpha = borderAlpha))
    }

    /**
     * Dial circular completo de 360°:
     * - Órbita exterior completa de 360° para Fase de Potencia (FP), teñida en rojo si está fuera de rango.
     * - Órbita interior completa de 360° para Pico de Potencia (P), teñida en rojo si está fuera de rango.
     * - Centro amplio con cifra principal y subdato (PCO o etiqueta I/D).
     */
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
        val outerRingW = max(3.6f, min(safeR * 0.13f, 9f))
        val ringGap = max(2.2f, safeR * 0.045f)
        val innerRingR = max(6f, safeR - outerRingW - ringGap)
        val innerRingW = max(3.2f, min(safeR * 0.11f, 8f))
        val centerGap = max(2.5f, safeR * 0.055f)
        val innerFillR = max(5f, innerRingR - innerRingW * 0.5f - centerGap)

        val anyWarning = ppWarning || pppWarning
        val fillBg = innerFillColor ?: if (anyWarning) theme.warningTint else theme.surfaceDeep
        c.drawCircle(cx, cy, innerFillR, fillPaint(fillBg, alpha = 240))

        // Círculo completo de 360° para FP (exterior)
        val outerColor = when {
            ppWarning -> theme.warning
            pp != null -> theme.phase
            else -> theme.grid
        }
        c.drawCircle(
            cx,
            cy,
            safeR - outerRingW * 0.5f,
            strokePaint(outerColor, outerRingW, alpha = if (pp != null || ppWarning) 255 else 150),
        )

        // Círculo completo de 360° para Pico P (interior)
        val innerColor = when {
            pppWarning -> theme.warning
            ppp != null -> theme.peak
            else -> theme.grid
        }
        c.drawCircle(
            cx,
            cy,
            innerRingR,
            strokePaint(innerColor, innerRingW, alpha = if (ppp != null || pppWarning) 255 else 140),
        )

        val mainText = innerCustomText ?: label
        if (mainText.isNotEmpty()) {
            val maxW = min(maxTextWidth, innerFillR * 1.82f)
            val hasSub = !secondaryInnerText.isNullOrEmpty()
            val textColor = innerTextColor ?: if (anyWarning) theme.warning else theme.text

            val mainSize = fitTextSize(
                desiredPx = if (hasSub) min(innerFillR * 0.62f, textPx * 1.15f) else min(innerFillR * 0.86f, textPx * 1.32f),
                minPx = max(12f, innerFillR * 0.42f),
                text = mainText,
                maxWidth = maxW,
                bold = true,
                condensed = true,
            )
            val mainPaint = textPaint(textColor, mainSize, bold = true, condensed = true)

            if (hasSub) {
                val subTxt = secondaryInnerText
                val subSize = fitTextSize(
                    desiredPx = mainSize * 0.62f,
                    minPx = max(10f, innerFillR * 0.32f),
                    text = subTxt,
                    maxWidth = maxW,
                    bold = true,
                    condensed = true,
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

    /**
     * Vista principal de Ciclo Dinámico:
     * - Arriba: diales circulares completos de 360° (Izquierda / Derecha).
     * - Abajo: una única tarjeta amplia con una página activa a la vez (rotación por toque o auto-loop)
     *   y reserva de margen inferior para no chocar con los botones flotantes del Karoo.
     */
    fun drawPhaseField(
        c: Canvas,
        area: RectF,
        state: LiveState,
        theme: Theme,
        textPx: Float,
        config: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
        manualPageIndex: Int = 0,
        useAutoLoop: Boolean = false,
    ) {
        val nowSnap = state.now
        val ride = state.ride

        val ppLeftWarn = isArcOutOfStandardRange(
            nowSnap.ppLeft,
            WarningThresholds.STANDARD_PP_MIN_DEG,
            WarningThresholds.STANDARD_PP_MAX_DEG,
            thresholds.ppLeftTolerancePct,
        )
        val ppRightWarn = isArcOutOfStandardRange(
            nowSnap.ppRight,
            WarningThresholds.STANDARD_PP_MIN_DEG,
            WarningThresholds.STANDARD_PP_MAX_DEG,
            thresholds.ppRightTolerancePct,
        )
        val pppLeftWarn = isArcOutOfStandardRange(
            nowSnap.pppLeft,
            WarningThresholds.STANDARD_PPP_MIN_DEG,
            WarningThresholds.STANDARD_PPP_MAX_DEG,
            thresholds.pppLeftTolerancePct,
        )
        val pppRightWarn = isArcOutOfStandardRange(
            nowSnap.pppRight,
            WarningThresholds.STANDARD_PPP_MIN_DEG,
            WarningThresholds.STANDARD_PPP_MAX_DEG,
            thresholds.pppRightTolerancePct,
        )

        val pcoL = nowSnap.pcoLeftMm?.toDouble()
        val pcoR = nowSnap.pcoRightMm?.toDouble()
        val pcoLeftWarn = isPcoOutOfRange(pcoL, thresholds.pcoLeftMaxMm)
        val pcoRightWarn = isPcoOutOfRange(pcoR, thresholds.pcoRightMaxMm)

        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val balWarn = isBalanceOutOfRange(balRight, thresholds.balanceMaxImbalancePct)
        val cadNow = nowSnap.cadenceRpm
        val cadWarn = isCadenceOutOfRange(cadNow, thresholds.cadenceMinRpm, thresholds.cadenceMaxRpm)

        val totalW = area.width()
        val totalH = area.height()
        if (totalW <= 24f || totalH <= 24f) return

        // Reserva inferior para evitar que los botones flotantes del Karoo pisen el texto o paginador.
        val bottomGuard = max(24f, min(58f, totalH * 0.13f))
        val usableH = max(40f, totalH - bottomGuard)
        val padX = max(6f, totalW * 0.02f)
        val gapY = max(6f, usableH * 0.02f)

        val dialsH = if (config.showCranks) usableH * 0.44f else 0f
        val cardTop = area.top + dialsH + (if (config.showCranks) gapY else 0f)
        val cardBottom = area.top + usableH

        // 1. Diales superiores 360°
        if (config.showCranks && dialsH >= 36f) {
            val halfW = totalW * 0.5f
            val cy = area.top + dialsH * 0.5f
            val r = max(14f, min(halfW * 0.38f, dialsH * 0.45f))

            val nowPowerW = nowSnap.powerW?.takeIf { it > 0 }?.toDouble()
            val activeSubmode = activePowerSubmode(config, System.currentTimeMillis())

            val leftMain: String = when (config.crankCenterMode) {
                CrankCenterMode.POWER -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
                CrankCenterMode.BALANCE -> balLeft?.let { "$it%" } ?: "—"
                CrankCenterMode.PCO -> mmText(pcoL)
                CrankCenterMode.CADENCE -> cadNow?.let { "$it rpm" } ?: "—"
                CrankCenterMode.LEFT_RIGHT -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
            }
            val rightMain: String = when (config.crankCenterMode) {
                CrankCenterMode.POWER -> when (activeSubmode) {
                    PowerDialMode.INSTANT_BOTH -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
                    PowerDialMode.INSTANT_AVG -> "—"
                    PowerDialMode.INSTANT_NORMALIZED -> "—"
                }
                CrankCenterMode.BALANCE -> balRight?.let { "$it%" } ?: "—"
                CrankCenterMode.PCO -> mmText(pcoR)
                CrankCenterMode.CADENCE -> "—"
                CrankCenterMode.LEFT_RIGHT -> nowPowerW?.let { "${it.roundToInt()} W" } ?: "—"
            }

            val leftSub: String? = when (config.crankCenterMode) {
                CrankCenterMode.PCO -> if (config.showLeftRightLabels) "IZQ" else null
                else -> if (config.showLeftRightLabels) "IZQ" else null
            }
            val rightSub: String? = when (config.crankCenterMode) {
                CrankCenterMode.PCO -> if (config.showLeftRightLabels) "DER" else null
                else -> if (config.showLeftRightLabels) "DER" else null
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
                textPx = textPx,
                showAngles = false,
                ppWarning = ppLeftWarn,
                pppWarning = pppLeftWarn,
                innerFillColor = if (pcoLeftWarn) theme.warningTint else null,
                innerTextColor = if (pcoLeftWarn) theme.warning else theme.text,
                innerCustomText = leftMain,
                secondaryInnerText = leftSub,
                secondaryInnerColor = if (pcoLeftWarn) theme.warning else theme.phase,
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
                textPx = textPx,
                showAngles = false,
                ppWarning = ppRightWarn,
                pppWarning = pppRightWarn,
                innerFillColor = if (pcoRightWarn) theme.warningTint else null,
                innerTextColor = if (pcoRightWarn) theme.warning else theme.text,
                innerCustomText = rightMain,
                secondaryInnerText = rightSub,
                secondaryInnerColor = if (pcoRightWarn) theme.warning else theme.peak,
            )
        }

        // 2. Tarjeta única paginada inferior
        if (cardBottom - cardTop >= 36f) {
            val (activePage, pageIdx) = resolveActivePage(
                config = config,
                manualPageIndex = manualPageIndex,
                nowMs = System.currentTimeMillis(),
                useAutoLoop = useAutoLoop,
            )
            val totalPages = pageCount(config)

            drawPaginatedHeroCard(
                c = c,
                left = area.left + padX,
                top = cardTop,
                right = area.right - padX,
                bottom = cardBottom,
                page = activePage,
                pageIdx = pageIdx,
                totalPages = totalPages,
                useAutoLoop = useAutoLoop,
                nowSnap = nowSnap,
                ride = ride,
                ppLeftWarn = ppLeftWarn,
                ppRightWarn = ppRightWarn,
                pppLeftWarn = pppLeftWarn,
                pppRightWarn = pppRightWarn,
                pcoLeftWarn = pcoLeftWarn,
                pcoRightWarn = pcoRightWarn,
                balLeft = balLeft,
                balRight = balRight,
                balWarn = balWarn,
                cadNow = cadNow,
                cadWarn = cadWarn,
                config = config,
                theme = theme,
                textPx = textPx,
            )
        }
    }

    private fun drawPaginatedHeroCard(
        c: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        page: PhasePageKind,
        pageIdx: Int,
        totalPages: Int,
        useAutoLoop: Boolean,
        nowSnap: Snapshot,
        ride: SegmentSummary?,
        ppLeftWarn: Boolean,
        ppRightWarn: Boolean,
        pppLeftWarn: Boolean,
        pppRightWarn: Boolean,
        pcoLeftWarn: Boolean,
        pcoRightWarn: Boolean,
        balLeft: Int?,
        balRight: Int?,
        balWarn: Boolean,
        cadNow: Int?,
        cadWarn: Boolean,
        config: PhaseDisplayConfig,
        theme: Theme,
        textPx: Float,
    ) {
        val w = right - left
        val h = bottom - top
        val radius = min(14f, max(8f, h * 0.07f))

        val cardAnyWarn = when (page) {
            PhasePageKind.FP -> ppLeftWarn || ppRightWarn
            PhasePageKind.PPP -> pppLeftWarn || pppRightWarn
            PhasePageKind.PCO -> pcoLeftWarn || pcoRightWarn
            PhasePageKind.BALANCE_CADENCE -> balWarn || cadWarn
            PhasePageKind.POSITION -> false
        }

        val accent = when (page) {
            PhasePageKind.FP -> theme.phase
            PhasePageKind.PPP -> theme.peak
            PhasePageKind.BALANCE_CADENCE -> theme.phase
            PhasePageKind.PCO -> theme.pcoNeg
            PhasePageKind.POSITION -> theme.seated
        }

        drawCardSurface(
            c = c,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            radiusPx = radius,
            fillColor = if (cardAnyWarn) theme.warningTint else theme.surface,
            borderColor = if (cardAnyWarn) theme.warning else accent,
            borderWidthPx = 1.8f,
            fillAlpha = 248,
            borderAlpha = 225,
            secondColor = if (cardAnyWarn) theme.warningTint else theme.surfaceDeep,
        )

        val footerH = max(18f, min(28f, h * 0.14f))
        val bodyBottom = bottom - footerH - 4f
        val bodyTop = top + 6f
        val colW = (w - 18f) * 0.5f
        val leftCx = left + 8f + colW * 0.5f
        val rightCx = left + 10f + colW + colW * 0.5f

        c.save()
        c.clipRect(left + 2f, top + 2f, right - 2f, bodyBottom)

        when (page) {
            PhasePageKind.FP -> {
                val titleSz = fitTextSize(min(h * 0.11f, 20f), 13f, "FASE DE POTENCIA (FP)", w * 0.9f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.92f
                c.drawText("FASE DE POTENCIA (FP)", (left + right) * 0.5f, titleY, textPaint(if (cardAnyWarn) theme.warning else theme.phase, titleSz, bold = true, condensed = true))

                val lMain = if (config.showNowPp || config.showNowPpRange) anglesText(nowSnap.ppLeft) else deg(ride?.ppLeft?.arc)
                val rMain = if (config.showNowPp || config.showNowPpRange) anglesText(nowSnap.ppRight) else deg(ride?.ppRight?.arc)
                val lSub = if (config.showAvgPp || config.showAvgPpRange) "MED: ${deg(ride?.ppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPp || config.showAvgPpRange) "MED: ${deg(ride?.ppRight?.arc)}" else ""

                drawDualColumnValues(
                    c = c,
                    leftCx = leftCx,
                    rightCx = rightCx,
                    colW = colW,
                    topY = titleY + 6f,
                    bottomY = bodyBottom - 4f,
                    leftLabel = "IZQUIERDA",
                    rightLabel = "DERECHA",
                    leftMain = lMain,
                    rightMain = rMain,
                    leftSub = lSub,
                    rightSub = rSub,
                    leftWarn = ppLeftWarn,
                    rightWarn = ppRightWarn,
                    subColor = theme.avgPhase,
                    theme = theme,
                )
            }

            PhasePageKind.PPP -> {
                val titleSz = fitTextSize(min(h * 0.11f, 20f), 13f, "PICO DE POTENCIA (P)", w * 0.9f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.92f
                c.drawText("PICO DE POTENCIA (P)", (left + right) * 0.5f, titleY, textPaint(if (cardAnyWarn) theme.warning else theme.peak, titleSz, bold = true, condensed = true))

                val lMain = if (config.showNowPpp || config.showNowPppRange) anglesText(nowSnap.pppLeft) else deg(ride?.pppLeft?.arc)
                val rMain = if (config.showNowPpp || config.showNowPppRange) anglesText(nowSnap.pppRight) else deg(ride?.pppRight?.arc)
                val lSub = if (config.showAvgPpp || config.showAvgPppRange) "MED: ${deg(ride?.pppLeft?.arc)}" else ""
                val rSub = if (config.showAvgPpp || config.showAvgPppRange) "MED: ${deg(ride?.pppRight?.arc)}" else ""

                drawDualColumnValues(
                    c = c,
                    leftCx = leftCx,
                    rightCx = rightCx,
                    colW = colW,
                    topY = titleY + 6f,
                    bottomY = bodyBottom - 4f,
                    leftLabel = "IZQUIERDA",
                    rightLabel = "DERECHA",
                    leftMain = lMain,
                    rightMain = rMain,
                    leftSub = lSub,
                    rightSub = rSub,
                    leftWarn = pppLeftWarn,
                    rightWarn = pppRightWarn,
                    subColor = theme.avgPeak,
                    theme = theme,
                )
            }

            PhasePageKind.PCO -> {
                val titleSz = fitTextSize(min(h * 0.11f, 20f), 13f, "PUNTO CENTRO PEDALEO (PCO)", w * 0.9f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.92f
                c.drawText("PUNTO CENTRO PEDALEO (PCO)", (left + right) * 0.5f, titleY, textPaint(if (cardAnyWarn) theme.warning else theme.pcoNeg, titleSz, bold = true, condensed = true))

                val lMain = mmText(nowSnap.pcoLeftMm?.toDouble())
                val rMain = mmText(nowSnap.pcoRightMm?.toDouble())
                val lSub = ride?.pcoLeft?.let { "MED: ${mmText(it)}" } ?: "MED: —"
                val rSub = ride?.pcoRight?.let { "MED: ${mmText(it)}" } ?: "MED: —"

                // Sombreado rojo localizado solo en la mitad del recuadro del pedal desviado.
                if (pcoLeftWarn) {
                    c.drawRect(RectF(left + 2f, titleY + 4f, (left + right) * 0.5f, bodyBottom), fillPaint(theme.warning, alpha = 75))
                }
                if (pcoRightWarn) {
                    c.drawRect(RectF((left + right) * 0.5f, titleY + 4f, right - 2f, bodyBottom), fillPaint(theme.warning, alpha = 75))
                }

                drawDualColumnValues(
                    c = c,
                    leftCx = leftCx,
                    rightCx = rightCx,
                    colW = colW,
                    topY = titleY + 6f,
                    bottomY = bodyBottom - 4f,
                    leftLabel = "IZQ (EXT/INT)",
                    rightLabel = "DER (INT/EXT)",
                    leftMain = lMain,
                    rightMain = rMain,
                    leftSub = lSub,
                    rightSub = rSub,
                    leftWarn = pcoLeftWarn,
                    rightWarn = pcoRightWarn,
                    subColor = theme.quiet,
                    theme = theme,
                )
            }

            PhasePageKind.BALANCE_CADENCE -> {
                val titleSz = fitTextSize(min(h * 0.11f, 20f), 13f, "BALANCE Y CADENCIA", w * 0.9f, bold = true, condensed = true)
                val titleY = bodyTop + titleSz * 0.92f
                c.drawText("BALANCE Y CADENCIA", (left + right) * 0.5f, titleY, textPaint(if (cardAnyWarn) theme.warning else theme.phase, titleSz, bold = true, condensed = true))

                val balMain = if (balLeft != null && balRight != null) "$balLeft% / $balRight%" else "—"
                val balSub = if (balLeft != null && balRight != null) {
                    val diff = balLeft - balRight
                    when {
                        diff > 0 -> "DIF: +$diff% IZQ"
                        diff < 0 -> "DIF: +${abs(diff)}% DER"
                        else -> "DIF: 0%"
                    }
                } else "DIF: —"

                val cadMain = cadNow?.let { "$it rpm" } ?: "—"
                val cadSub = "MEDIA: —"

                drawDualColumnValues(
                    c = c,
                    leftCx = leftCx,
                    rightCx = rightCx,
                    colW = colW,
                    topY = titleY + 6f,
                    bottomY = bodyBottom - 4f,
                    leftLabel = "BALANCE",
                    rightLabel = "CADENCIA",
                    leftMain = balMain,
                    rightMain = cadMain,
                    leftSub = balSub,
                    rightSub = cadSub,
                    leftWarn = balWarn,
                    rightWarn = cadWarn,
                    subColor = theme.quiet,
                    theme = theme,
                )
            }

            PhasePageKind.POSITION -> {
                drawPosition(
                    c = c,
                    rect = RectF(left + 4f, bodyTop, right - 4f, bodyBottom),
                    position = nowSnap.position,
                    ride = ride,
                    theme = theme,
                    textPx = textPx * 1.15f,
                )
            }
        }

        c.restore()

        // Indicador inferior de página y modo (Toque / Auto-loop)
        val modeLabel = if (useAutoLoop) "AUTO-LOOP" else "TOQUE"
        val footerStr = "PAG ${pageIdx + 1}/$totalPages · $modeLabel"
        val footerSz = fitTextSize(min(footerH * 0.72f, 15f), 11f, footerStr, w * 0.9f, bold = true, condensed = true)
        c.drawText(
            footerStr,
            (left + right) * 0.5f,
            bottom - 5f,
            textPaint(theme.quiet, footerSz, bold = true, condensed = true),
        )
    }

    private fun drawDualColumnValues(
        c: Canvas,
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
        val maxW = max(24f, colW * 0.94f)
        val hasSub = leftSub.isNotEmpty() || rightSub.isNotEmpty()

        val lblSz = fitTextSize(min(availH * 0.18f, 16f), 11f, maxOf(leftLabel, rightLabel), maxW, bold = true, condensed = true)
        val subSz = if (hasSub) fitTextSize(min(availH * 0.20f, 18f), 11.5f, maxOf(leftSub, rightSub), maxW, bold = true, condensed = true) else 0f
        val mainSz = fitTextSize(
            desiredPx = if (hasSub) min(availH * 0.44f, 44f) else min(availH * 0.52f, 52f),
            minPx = 16f,
            text = maxOf(leftMain, rightMain),
            maxWidth = maxW,
            bold = true,
            condensed = true,
        )

        val lblY = topY + lblSz * 0.92f
        val subY = if (hasSub) bottomY - 4f else bottomY
        val mainY = if (hasSub) {
            (lblY + lblSz * 0.25f + (subY - subSz * 0.95f)) * 0.5f + mainSz * 0.35f
        } else {
            (lblY + lblSz * 0.25f + bottomY) * 0.5f + mainSz * 0.35f
        }

        c.drawText(leftLabel, leftCx, lblY, textPaint(if (leftWarn) theme.warning else theme.quiet, lblSz, bold = true, condensed = true))
        c.drawText(rightLabel, rightCx, lblY, textPaint(if (rightWarn) theme.warning else theme.quiet, lblSz, bold = true, condensed = true))

        c.drawText(leftMain, leftCx, mainY, textPaint(if (leftWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        c.drawText(rightMain, rightCx, mainY, textPaint(if (rightWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))

        if (hasSub) {
            if (leftSub.isNotEmpty()) {
                c.drawText(leftSub, leftCx, subY, textPaint(if (leftWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
            }
            if (rightSub.isNotEmpty()) {
                c.drawText(rightSub, rightCx, subY, textPaint(if (rightWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
            }
        }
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
    ) {
        val showDualLines = avgMm != null
        val colW = max(24f, rect.width() * 0.90f)
        val nowStr = mmText(pcoMm)
        val avgStr = avgMm?.let { "Med ${mmText(it)}" } ?: ""
        val h = rect.height()

        val labelSize = fitTextSize(
            desiredPx = min(textPx * 0.54f, h * 0.12f),
            minPx = 10f,
            text = "EXT",
            maxWidth = colW * 0.34f,
            bold = true,
            condensed = false,
        )
        val valueBaseSize = fitTextSize(
            desiredPx = if (showDualLines) min(textPx * 0.84f, h * 0.19f) else min(textPx * 0.86f, h * 0.24f),
            minPx = 12f,
            text = nowStr,
            maxWidth = colW,
            bold = true,
            condensed = false,
        )
        val avgSize = if (showDualLines) {
            fitTextSize(
                desiredPx = min(valueBaseSize * 0.76f, h * 0.145f),
                minPx = 10f,
                text = avgStr,
                maxWidth = colW,
                bold = true,
                condensed = false,
            )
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

        val body = RectF(
            rect.left + rect.width() * 0.05f,
            bodyTop,
            rect.right - rect.width() * 0.05f,
            max(bodyTop + 10f, bodyBottom),
        )
        if (body.height() < 6f || body.width() < 24f) return

        val nowOutOfRange = isPcoOutOfRange(pcoMm, pcoMaxMm)
        val avgOutOfRange = isPcoOutOfRange(avgMm, pcoMaxMm)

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
            val warnRect = RectF(
                min(centerX, xDot).coerceIn(leftBound, rightBound),
                topBound,
                max(centerX, xDot).coerceIn(leftBound, rightBound),
                botBound,
            )
            if (warnRect.width() > 0.5f && warnRect.height() > 0.5f) {
                c.save()
                c.clipRect(leftBound, topBound, rightBound, botBound)
                c.drawRect(warnRect, fillPaint(theme.warning, alpha = 150))
                c.restore()
            }
        }

        c.drawRoundRect(
            body,
            radius,
            radius,
            strokePaint(theme.grid, max(1.8f, body.height() * 0.06f)),
        )

        c.drawLine(
            body.centerX(),
            body.top + 2f,
            body.centerX(),
            body.bottom - 2f,
            strokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true),
        )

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
                    val mm = (i - 20).toDouble()
                    val x = xFor(mm)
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

    private fun drawRoadCyclistIcon(
        c: Canvas,
        iconRect: RectF,
        standing: Boolean,
        color: Int,
        gridColor: Int,
    ) {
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
        c: Canvas,
        titleText: String,
        shortTitle: String,
        showSpeedPill: Boolean,
        speedDisplay: HeaderSpeedDisplay?,
        w: Float,
        theme: Theme,
        textPx: Float,
    ): Float {
        val baseTitleSize = max(14f, min(textPx * 0.72f, w * 0.094f))
        val pillAccent = if (speedDisplay?.isAvg == true) theme.avgPhase else theme.phase

        var pillRightX = w * 0.97f
        var pillLeftX = pillRightX
        val pillTopY = max(2f, baseTitleSize * 0.15f)
        var pillBottomY = pillTopY + baseTitleSize * 1.75f

        if (showSpeedPill && speedDisplay != null) {
            val numSize = fitTextSize(baseTitleSize * 1.32f, 16f, speedDisplay.valueText, w * 0.25f, bold = true, condensed = true)
            val tagSize = max(10f, numSize * 0.45f)
            val unitSize = max(10f, numSize * 0.43f)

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
        while (tp.measureText(chosen) > titleMaxW && tp.textSize > 13f) {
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
        manualPageIndex: Int = 0,
        useAutoLoop: Boolean = false,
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
            FieldKind.PHASE -> drawPhaseField(
                c = c,
                area = area,
                state = state,
                theme = theme,
                textPx = textPx,
                config = phaseConfig,
                thresholds = thresholds,
                manualPageIndex = manualPageIndex,
                useAutoLoop = useAutoLoop,
            )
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
        val ppLeftWarn = isArcOutOfStandardRange(data.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct)
        val ppRightWarn = isArcOutOfStandardRange(data.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct)
        val pppLeftWarn = isArcOutOfStandardRange(data.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct)
        val pppRightWarn = isArcOutOfStandardRange(data.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct)

        val halfW = area.width() / 2f
        val availH = max(14f, area.height())
        val r = max(10f, min(halfW * 0.36f, availH * 0.46f))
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
    ) {
        val halfW = area.width() / 2f
        val pad = halfW * 0.03f
        drawPedal(c, RectF(area.left + pad, area.top, area.left + halfW - pad, area.bottom), left, true, theme, textPx, histL, avgMm = avgLeft, pcoMaxMm = pcoLeftMaxMm)
        drawPedal(c, RectF(area.left + halfW + pad, area.top, area.right - pad, area.bottom), right, false, theme, textPx, histR, avgMm = avgRight, pcoMaxMm = pcoRightMaxMm)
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
        drawPedalPair(c, pedalArea, data.pcoLeftMm?.toDouble(), data.pcoRightMm?.toDouble(), theme, textPx * 0.85f, pcoLeftMaxMm = thresholds.pcoLeftMaxMm, pcoRightMaxMm = thresholds.pcoRightMaxMm)
    }

    const val PCO_RANGE_MM = 15f
}