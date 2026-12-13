// KAROO BIOMECH - Renderizado de diales, PCO, posición y modos interiores con auto-loop
package es.dinamicas.karoo.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Colores duros y saturados (sin pastel) para día y noche con contraste alto en carretera. */
class Theme(val night: Boolean) {
    val background = if (night) Color.BLACK else Color.WHITE
    val surface = if (night) Color.rgb(18, 24, 34) else Color.rgb(232, 236, 242)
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
}

enum class FieldKind { FULL, PHASE, PCO, POSITION }

object DynamicsPainter {

    private const val MAX_PIXELS = 160_000

    private val sansRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val condensedBold: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val dashEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)

    // Objetos auxiliares reutilizados para evitar alocaciones continuas en el renderizado.
    private val reuseTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val reuseStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val reuseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val reuseRectF = RectF()
    private val reuseArcRectF = RectF()
    private val reuseCardRectF = RectF()
    private val reuseBadgeRectF = RectF()
    private val reusePath = Path()

    private data class ZoneStyle(
        val zoneLabel: String,
        val fillColor: Int,
        val textColor: Int,
    )

    private data class HeaderSpeedDisplay(
        val tag: String,
        val valueText: String,
        val isAvg: Boolean,
    )

    /** Zonas de potencia saturadas calculadas sobre el FTP. */
    private fun karooPowerZoneStyle(powerW: Double?, ftpWatts: Int): ZoneStyle? {
        val p = powerW ?: return null
        if (p <= 0.0) return null
        val pct = (p / max(1.0, ftpWatts.toDouble())) * 100.0
        return when {
            pct <= 55.0 -> ZoneStyle("Z1", Color.rgb(144, 164, 174), Color.rgb(10, 12, 15))
            pct <= 75.0 -> ZoneStyle("Z2", Color.rgb(21, 101, 192), Color.WHITE)
            pct <= 90.0 -> ZoneStyle("Z3", Color.rgb(46, 125, 50), Color.WHITE)
            pct <= 105.0 -> ZoneStyle("Z4", Color.rgb(255, 214, 0), Color.rgb(10, 12, 15))
            pct <= 120.0 -> ZoneStyle("Z5", Color.rgb(255, 109, 0), Color.WHITE)
            pct <= 150.0 -> ZoneStyle("Z6", Color.rgb(213, 0, 0), Color.WHITE)
            else -> ZoneStyle("Z7", Color.rgb(101, 31, 255), Color.WHITE)
        }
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

    fun anglesText(a: Angles?): String = a?.let { "${it.start.roundToInt()}°–${it.end.roundToInt()}°" } ?: "—"

    private fun rangeParensText(a: Angles?): String = a?.let { "(${it.start.roundToInt()}°–${it.end.roundToInt()}°)" } ?: "(—)"

    fun mmText(v: Double?): String =
        v?.let { String.format(Locale.US, "%+d mm", it.roundToInt()).replace('-', '−') } ?: "— mm"

    private fun formatSpeedValue(kmh: Double?): String {
        val v = kmh?.takeIf { it.isFinite() && it >= 0.0 } ?: return "—"
        return String.format(Locale.US, "%.1f", v)
    }

    /**
     * Resuelve qué mostrar en la cabecera de Ciclo Dinámico según el modo y el auto-loop asimétrico.
     * Gancho preparado para cuando se conecte velocidad instantánea / media en el hub de datos.
     */
    private fun resolveHeaderSpeed(
        state: LiveState,
        config: PhaseDisplayConfig,
        nowMs: Long,
    ): HeaderSpeedDisplay {
        // Gancho seguro: si más adelante se añaden campos de velocidad a LiveState/Snapshot, se leen aquí.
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
            sz *= 0.93f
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
        borderWidthPx: Float = 1.4f,
        fillAlpha: Int = 255,
        borderAlpha: Int = 180,
    ) {
        if (right - left <= 4f || bottom - top <= 4f) return
        reuseCardRectF.set(left, top, right, bottom)
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, fillPaint(fillColor, alpha = fillAlpha))
        c.drawRoundRect(reuseCardRectF, radiusPx, radiusPx, strokePaint(borderColor, borderWidthPx, alpha = borderAlpha))
    }

    /**
     * Insignia lateral "I" (izquierda) o "D" (derecha) junto a los diales.
     */
    private fun drawSideCrankBadge(
        c: Canvas,
        letter: String,
        centerX: Float,
        centerY: Float,
        badgeW: Float,
        badgeH: Float,
        accentColor: Int,
        theme: Theme,
    ) {
        if (badgeW < 10f || badgeH < 14f) return
        val halfW = badgeW * 0.5f
        val halfH = badgeH * 0.5f
        val r = min(halfW, min(8f, badgeH * 0.25f))
        reuseBadgeRectF.set(centerX - halfW, centerY - halfH, centerX + halfW, centerY + halfH)
        c.drawRoundRect(reuseBadgeRectF, r, r, fillPaint(theme.surface, alpha = 240))
        c.drawRoundRect(reuseBadgeRectF, r, r, strokePaint(accentColor, max(1.5f, badgeW * 0.08f), alpha = 230))
        val sz = fitTextSize(badgeH * 0.58f, 12f, letter, badgeW * 0.78f, bold = true, condensed = false)
        val p = textPaint(accentColor, sz, bold = true, condensed = false, align = Paint.Align.CENTER)
        c.drawText(letter, centerX, centerY + p.textSize * 0.35f, p)
    }

    /**
     * Círculo de biela: 0° arriba, sentido horario, con marcas radiales sutiles y arcos FP / Pico.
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
        showAngles: Boolean = true,
        maxTextWidth: Float = r * 2.8f,
        ppWarning: Boolean = false,
        pppWarning: Boolean = false,
        innerFillColor: Int? = null,
        innerTextColor: Int? = null,
        innerCustomText: String? = null,
    ) {
        val safeR = max(10f, r)
        val trackW = max(1.6f, safeR * 0.075f)
        val ri = safeR * 0.72f
        val innerTrackW = max(1.3f, safeR * 0.06f)

        val innerMax = ri - innerTrackW * 0.5f
        val pppW = max(2.6f, min(safeR * 0.12f, innerMax * 0.25f))
        val arcRi = max(2.5f, innerMax - pppW * 0.5f)
        val innerGap = max(1.2f, safeR * 0.03f)
        val innerFillR = max(3.0f, arcRi - pppW * 0.5f - innerGap)

        if (innerFillColor != null) {
            c.drawCircle(cx, cy, innerFillR, fillPaint(innerFillColor, alpha = 255))
        } else {
            c.drawCircle(cx, cy, innerFillR, fillPaint(theme.surface, alpha = 150))
        }

        c.drawCircle(cx, cy, safeR, strokePaint(theme.grid, trackW, alpha = 170))
        c.drawCircle(cx, cy, ri, strokePaint(theme.grid, innerTrackW, alpha = 150))

        // Marcas finas cada 30° y ejes principales cada 90°.
        for (a in 0 until 360 step 30) {
            val rad = Math.toRadians(a.toDouble() - 90.0)
            val isMajor = a % 90 == 0
            val isTop = a == 0
            val w = max(1.0f, safeR * (if (isTop) 0.042f else if (isMajor) 0.028f else 0.016f))
            val color = if (isTop) theme.text else theme.quiet
            val alpha = if (isTop) 240 else if (isMajor) 170 else 95
            val rIn = if (isTop) ri * 0.80f else if (isMajor) ri + (safeR - ri) * 0.20f else safeR - trackW * 0.85f
            val rOut = safeR - trackW * 0.45f
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            c.drawLine(
                cx + rIn * cosA,
                cy + rIn * sinA,
                cx + rOut * cosA,
                cy + rOut * sinA,
                strokePaint(color, w, alpha = alpha),
            )
        }

        pp?.let {
            val bandOuter = safeR - trackW * 0.5f
            val bandInner = ri + innerTrackW * 0.5f
            val maxBand = max(2.0f, bandOuter - bandInner)
            val w = max(2.8f, min(safeR * 0.125f, maxBand * 0.78f))
            val arcR = max(2.5f, bandOuter - w * 0.5f)
            reuseArcRectF.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            val ppColor = if (ppWarning) theme.warning else theme.phase
            c.drawArc(
                reuseArcRectF,
                (it.start - 90.0).toFloat(),
                max(2.0, it.arc).toFloat(),
                false,
                strokePaint(ppColor, w),
            )
        }

        ppp?.let {
            reuseArcRectF.set(cx - arcRi, cy - arcRi, cx + arcRi, cy + arcRi)
            val pppColor = if (pppWarning) theme.warning else theme.peak
            c.drawArc(
                reuseArcRectF,
                (it.start - 90.0).toFloat(),
                max(2.0, it.arc).toFloat(),
                false,
                strokePaint(pppColor, pppW),
            )
        }

        val textToDraw = innerCustomText ?: label
        if (textToDraw.isNotEmpty()) {
            val textColor = innerTextColor ?: theme.text
            val maxInnerW = innerFillR * 1.82f
            val baseInnerSize = max(13f, min(innerFillR * 0.95f, textPx * 1.02f))
            val fittedInnerSize = fitTextSize(
                desiredPx = baseInnerSize,
                minPx = 12f,
                text = textToDraw,
                maxWidth = maxInnerW,
                bold = true,
                condensed = textToDraw.length >= 5,
            )
            val lp = textPaint(textColor, fittedInnerSize, bold = true, condensed = textToDraw.length >= 5)
            c.drawText(textToDraw, cx, cy + lp.textSize * 0.35f, lp)
        }

        if (showAngles) {
            val angles = anglesText(pp)
            val peak = "pico " + anglesText(ppp)

            val apSize = fitTextSize(min(textPx * 0.82f, safeR * 0.48f), 12f, angles, maxTextWidth, bold = true, condensed = false)
            val pkSize = fitTextSize(min(textPx * 0.68f, safeR * 0.40f), 11f, peak, maxTextWidth, bold = true, condensed = false)

            val y1 = cy + safeR + trackW * 0.5f + apSize * 1.12f
            c.drawText(angles, cx, y1, textPaint(if (ppWarning) theme.warning else theme.text, apSize, bold = true, condensed = false))
            c.drawText(peak, cx, y1 + pkSize * 1.18f, textPaint(if (pppWarning) theme.warning else theme.peak, pkSize, bold = true, condensed = false))
        }
    }

    private data class DualColLine(
        val left: String,
        val right: String,
        val leftColor: Int,
        val rightColor: Int,
        val isSubRange: Boolean,
    )

    fun drawPhaseField(
        c: Canvas,
        area: RectF,
        state: LiveState,
        theme: Theme,
        textPx: Float,
        config: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(),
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

        val avgPpLeftWarn = isArcOutOfStandardRange(
            ride?.ppLeft,
            WarningThresholds.STANDARD_PP_MIN_DEG,
            WarningThresholds.STANDARD_PP_MAX_DEG,
            thresholds.ppLeftTolerancePct,
        )
        val avgPpRightWarn = isArcOutOfStandardRange(
            ride?.ppRight,
            WarningThresholds.STANDARD_PP_MIN_DEG,
            WarningThresholds.STANDARD_PP_MAX_DEG,
            thresholds.ppRightTolerancePct,
        )
        val avgPppLeftWarn = isArcOutOfStandardRange(
            ride?.pppLeft,
            WarningThresholds.STANDARD_PPP_MIN_DEG,
            WarningThresholds.STANDARD_PPP_MAX_DEG,
            thresholds.pppLeftTolerancePct,
        )
        val avgPppRightWarn = isArcOutOfStandardRange(
            ride?.pppRight,
            WarningThresholds.STANDARD_PPP_MIN_DEG,
            WarningThresholds.STANDARD_PPP_MAX_DEG,
            thresholds.pppRightTolerancePct,
        )

        val topLines = buildList {
            if (config.showNowPp) {
                val cL = if (ppLeftWarn) theme.warning else theme.phase
                val cR = if (ppRightWarn) theme.warning else theme.phase
                add(DualColLine("FP ${deg(nowSnap.ppLeft?.arc)}", "FP ${deg(nowSnap.ppRight?.arc)}", cL, cR, isSubRange = false))
                if (config.showNowPpRange) {
                    add(DualColLine(rangeParensText(nowSnap.ppLeft), rangeParensText(nowSnap.ppRight), cL, cR, isSubRange = true))
                }
            }
            if (config.showNowPpp) {
                val cL = if (pppLeftWarn) theme.warning else theme.peak
                val cR = if (pppRightWarn) theme.warning else theme.peak
                add(DualColLine("P ${deg(nowSnap.pppLeft?.arc)}", "P ${deg(nowSnap.pppRight?.arc)}", cL, cR, isSubRange = false))
                if (config.showNowPppRange) {
                    add(DualColLine(rangeParensText(nowSnap.pppLeft), rangeParensText(nowSnap.pppRight), cL, cR, isSubRange = true))
                }
            }
        }

        val botLines = buildList {
            if (config.showAvgPp) {
                val cL = if (avgPpLeftWarn) theme.warning else theme.avgPhase
                val cR = if (avgPpRightWarn) theme.warning else theme.avgPhase
                add(DualColLine("Med FP ${deg(ride?.ppLeft?.arc)}", "Med FP ${deg(ride?.ppRight?.arc)}", cL, cR, isSubRange = false))
                if (config.showAvgPpRange) {
                    add(DualColLine(rangeParensText(ride?.ppLeft), rangeParensText(ride?.ppRight), cL, cR, isSubRange = true))
                }
            }
            if (config.showAvgPpp) {
                val cL = if (avgPppLeftWarn) theme.warning else theme.avgPeak
                val cR = if (avgPppRightWarn) theme.warning else theme.avgPeak
                add(DualColLine("Med P ${deg(ride?.pppLeft?.arc)}", "Med P ${deg(ride?.pppRight?.arc)}", cL, cR, isSubRange = false))
                if (config.showAvgPppRange) {
                    add(DualColLine(rangeParensText(ride?.pppLeft), rangeParensText(ride?.pppRight), cL, cR, isSubRange = true))
                }
            }
        }

        val halfW = area.width() / 2f
        val colTextMaxW = max(24f, halfW * 0.88f)
        val cxL = area.left + halfW * 0.5f
        val cxR = area.left + halfW * 1.5f

        val nowMainSize = fitTextSize(
            desiredPx = textPx * 0.94f,
            minPx = 15f,
            text = "FP 188°",
            maxWidth = colTextMaxW,
            bold = true,
            condensed = false,
        )
        val nowSubSize = fitTextSize(
            desiredPx = nowMainSize * 0.85f,
            minPx = 13f,
            text = "(359°–199°)",
            maxWidth = colTextMaxW,
            bold = true,
            condensed = false,
        )
        val avgMainSize = fitTextSize(
            desiredPx = nowMainSize * 0.84f,
            minPx = 14f,
            text = "Med FP 188°",
            maxWidth = colTextMaxW,
            bold = true,
            condensed = false,
        )
        val avgSubSize = fitTextSize(
            desiredPx = avgMainSize * 0.86f,
            minPx = 12f,
            text = "(359°–199°)",
            maxWidth = colTextMaxW,
            bold = true,
            condensed = false,
        )

        fun heightOfLines(lines: List<DualColLine>, mainSz: Float, subSz: Float): Float {
            if (lines.isEmpty()) return 0f
            var total = 0f
            for (i in lines.indices) {
                val line = lines[i]
                val sz = if (line.isSubRange) subSz else mainSz
                total += if (i == 0) sz * 0.92f else sz * (if (line.isSubRange) 1.04f else 1.24f)
            }
            return total
        }

        fun drawLineList(lines: List<DualColLine>, startY: Float, mainSz: Float, subSz: Float) {
            var y = startY
            for (i in lines.indices) {
                val line = lines[i]
                val sz = if (line.isSubRange) subSz else mainSz
                y += if (i == 0) sz * 0.92f else sz * (if (line.isSubRange) 1.04f else 1.24f)
                c.drawText(line.left, cxL, y, textPaint(line.leftColor, sz, bold = true, condensed = false))
                c.drawText(line.right, cxR, y, textPaint(line.rightColor, sz, bold = true, condensed = false))
            }
        }

        val topPadCard = max(4f, nowMainSize * 0.22f)
        val botPadCard = max(6f, avgMainSize * 0.35f)
        val topTextH = heightOfLines(topLines, nowMainSize, nowSubSize)
        val botTextH = heightOfLines(botLines, avgMainSize, avgSubSize)
        val topGapToCrank = if (topLines.isNotEmpty()) max(8f, nowMainSize * 0.35f) else 0f
        val botGapToCrank = if (botLines.isNotEmpty()) max(8f, avgMainSize * 0.35f) else 0f

        val graphTop = area.top + topPadCard + topTextH + topGapToCrank
        val graphBottom = area.bottom - botPadCard - botTextH - botGapToCrank
        val availH = graphBottom - graphTop
        val minMeaningfulRadius = min(halfW * 0.24f, textPx * 0.88f)
        val canDrawMeaningfulCranks = config.showCranks && availH >= minMeaningfulRadius * 2.05f

        val cardPadX = max(4f, area.width() * 0.015f)
        val cardRadius = max(8f, min(14f, textPx * 0.55f))

        if (!canDrawMeaningfulCranks) {
            if (topLines.isNotEmpty()) {
                val topBoxBottom = area.top + topPadCard + topTextH + topPadCard * 0.6f
                drawCardSurface(c, area.left + cardPadX, area.top + 2f, area.right - cardPadX, topBoxBottom, cardRadius, theme.surface, theme.grid, fillAlpha = 140)
                drawLineList(topLines, area.top + topPadCard, nowMainSize * 0.88f, nowSubSize * 0.82f)
            }
            if (botLines.isNotEmpty()) {
                val botBoxTop = area.bottom - botPadCard - botTextH - topPadCard * 0.6f
                drawCardSurface(c, area.left + cardPadX, botBoxTop, area.right - cardPadX, area.bottom - 2f, cardRadius, theme.surface, theme.grid, fillAlpha = 140)
                drawLineList(botLines, area.bottom - botPadCard - botTextH, avgMainSize * 0.82f, avgSubSize * 0.84f)
            }
            return
        }

        // Reservamos espacio lateral para insignias I / D y margen seguro.
        val sideBadgeW = max(18f, min(32f, halfW * 0.14f))
        val sideBadgeGap = max(4f, halfW * 0.03f)
        val maxCircleRBySlot = (halfW - sideBadgeW - sideBadgeGap - max(6f, halfW * 0.04f)) * 0.5f
        val r = max(minMeaningfulRadius, min(maxCircleRBySlot, availH * 0.48f))

        val desiredGraphSpan = r * 2.06f
        val extraSpan = max(0f, availH - desiredGraphSpan)
        val hasTop = topLines.isNotEmpty()
        val hasBot = botLines.isNotEmpty()

        val topStartY = when {
            hasTop && hasBot -> area.top + topPadCard + extraSpan * 0.18f
            hasTop -> area.top + topPadCard + extraSpan * 0.25f
            else -> area.top + topPadCard
        }
        val botStartY = when {
            hasTop && hasBot -> area.bottom - botPadCard - botTextH - extraSpan * 0.18f
            hasBot -> area.bottom - botPadCard - botTextH - extraSpan * 0.25f
            else -> area.bottom - botPadCard - botTextH
        }

        val effectiveGraphTop = if (hasTop) topStartY + topTextH + topGapToCrank else area.top + topPadCard
        val effectiveGraphBottom = if (hasBot) botStartY - botGapToCrank else area.bottom - botPadCard
        val cy = (effectiveGraphTop + effectiveGraphBottom) * 0.5f

        // Tarjetas sutiles superiores e inferiores para separar bloques visualmente.
        if (hasTop) {
            drawCardSurface(
                c,
                area.left + cardPadX,
                max(area.top + 1f, topStartY - topPadCard * 0.5f),
                area.right - cardPadX,
                topStartY + topTextH + topPadCard * 0.55f,
                cardRadius,
                theme.surface,
                theme.grid,
                borderWidthPx = 1.2f,
                fillAlpha = 135,
                borderAlpha = 130,
            )
            drawLineList(topLines, topStartY, nowMainSize, nowSubSize)
        }

        if (hasBot) {
            drawCardSurface(
                c,
                area.left + cardPadX,
                botStartY - topPadCard * 0.55f,
                area.right - cardPadX,
                min(area.bottom - 1f, botStartY + botTextH + botPadCard * 0.65f),
                cardRadius,
                theme.surface,
                theme.grid,
                borderWidthPx = 1.2f,
                fillAlpha = 135,
                borderAlpha = 130,
            )
            drawLineList(botLines, botStartY, avgMainSize, avgSubSize)
        }

        val nowMs = System.currentTimeMillis()
        val nowPowerW = nowSnap.powerW?.takeIf { it > 0 }?.toDouble()
        val avgPowerW = ride?.avgPower?.takeIf { it > 0.0 }
        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val balWarn = isBalanceOutOfRange(balRight, thresholds.balanceMaxImbalancePct)

        val (leftFill, leftTextColor, leftInnerText) = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> Triple(null, theme.text, "")
            CrankCenterMode.POWER -> {
                val zL = karooPowerZoneStyle(nowPowerW, config.ftpWatts)
                Triple(
                    zL?.fillColor,
                    zL?.textColor ?: theme.text,
                    nowPowerW?.let { "${it.roundToInt()}W" } ?: "—",
                )
            }
            CrankCenterMode.BALANCE -> {
                val bSub = activeBalanceSubmode(config, nowMs)
                val txtL = when (bSub) {
                    BalanceDisplayMode.PERCENT -> balLeft?.let { "$it%" } ?: "—"
                    BalanceDisplayMode.WATTS -> if (nowPowerW != null && balLeft != null) {
                        "${(nowPowerW * balLeft / 100.0).roundToInt()}W"
                    } else "—"
                }
                if (balWarn) Triple(theme.warning, Color.WHITE, txtL) else Triple(null, theme.phase, txtL)
            }
            CrankCenterMode.PCO -> {
                val pcoL = nowSnap.pcoLeftMm?.toDouble()
                val warnL = isPcoOutOfRange(pcoL, thresholds.pcoLeftMaxMm)
                if (warnL) Triple(theme.warning, Color.WHITE, mmText(pcoL)) else Triple(null, theme.text, mmText(pcoL))
            }
            CrankCenterMode.CADENCE -> {
                val cadNow: Int? = null
                val cadWarn = isCadenceOutOfRange(cadNow, thresholds.cadenceMinRpm, thresholds.cadenceMaxRpm)
                if (cadWarn) Triple(theme.warning, Color.WHITE, cadNow?.let { "$it rpm" } ?: "— rpm")
                else Triple(null, theme.text, cadNow?.let { "$it rpm" } ?: "— rpm")
            }
        }

        val (rightFill, rightTextColor, rightInnerText) = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> Triple(null, theme.text, "")
            CrankCenterMode.POWER -> {
                val pSub = activePowerSubmode(config, nowMs)
                val rightValW: Double? = when (pSub) {
                    PowerDialMode.INSTANT_BOTH -> nowPowerW
                    PowerDialMode.INSTANT_AVG -> avgPowerW
                    PowerDialMode.INSTANT_NORMALIZED -> avgPowerW
                }
                val zR = karooPowerZoneStyle(rightValW, config.ftpWatts)
                Triple(
                    zR?.fillColor,
                    zR?.textColor ?: theme.text,
                    rightValW?.let { "${it.roundToInt()}W" } ?: "—",
                )
            }
            CrankCenterMode.BALANCE -> {
                val bSub = activeBalanceSubmode(config, nowMs)
                val txtR = when (bSub) {
                    BalanceDisplayMode.PERCENT -> balRight?.let { "$it%" } ?: "—"
                    BalanceDisplayMode.WATTS -> if (nowPowerW != null && balRight != null) {
                        "${(nowPowerW * balRight / 100.0).roundToInt()}W"
                    } else "—"
                }
                if (balWarn) Triple(theme.warning, Color.WHITE, txtR) else Triple(null, theme.peak, txtR)
            }
            CrankCenterMode.PCO -> {
                val pcoR = nowSnap.pcoRightMm?.toDouble()
                val warnR = isPcoOutOfRange(pcoR, thresholds.pcoRightMaxMm)
                if (warnR) Triple(theme.warning, Color.WHITE, mmText(pcoR)) else Triple(null, theme.text, mmText(pcoR))
            }
            CrankCenterMode.CADENCE -> {
                val cadAvg: Int? = null
                Triple(null, theme.avgPhase, cadAvg?.let { "$it rpm" } ?: "— rpm")
            }
        }

        // Posicionamos ambos diales hacia el centro y colocamos "I" a la izquierda y "D" a la derecha.
        val leftCircleCx = area.left + halfW - sideBadgeGap - r
        val rightCircleCx = area.left + halfW + sideBadgeGap + r
        val badgeH = min(r * 1.15f, max(24f, textPx * 1.35f))

        if (config.showLeftRightLabels) {
            val leftBadgeCx = max(area.left + sideBadgeW * 0.5f + 2f, leftCircleCx - r - sideBadgeGap - sideBadgeW * 0.5f)
            val rightBadgeCx = min(area.right - sideBadgeW * 0.5f - 2f, rightCircleCx + r + sideBadgeGap + sideBadgeW * 0.5f)
            drawSideCrankBadge(c, "I", leftBadgeCx, cy, sideBadgeW, badgeH, theme.phase, theme)
            drawSideCrankBadge(c, "D", rightBadgeCx, cy, sideBadgeW, badgeH, theme.peak, theme)
        }

        drawSingleCrankSlot(
            c,
            area.left,
            effectiveGraphTop,
            halfW,
            max(12f, effectiveGraphBottom - effectiveGraphTop),
            leftCircleCx,
            cy,
            r,
            nowSnap.ppLeft,
            nowSnap.pppLeft,
            "I",
            theme,
            textPx,
            showAngles = false,
            ppWarning = ppLeftWarn,
            pppWarning = pppLeftWarn,
            innerFillColor = leftFill,
            innerTextColor = leftTextColor,
            innerCustomText = leftInnerText,
        )
        drawSingleCrankSlot(
            c,
            area.left + halfW,
            effectiveGraphTop,
            halfW,
            max(12f, effectiveGraphBottom - effectiveGraphTop),
            rightCircleCx,
            cy,
            r,
            nowSnap.ppRight,
            nowSnap.pppRight,
            "D",
            theme,
            textPx,
            showAngles = false,
            ppWarning = ppRightWarn,
            pppWarning = pppRightWarn,
            innerFillColor = rightFill,
            innerTextColor = rightTextColor,
            innerCustomText = rightInnerText,
        )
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
            val rawStand = ride?.standingPct ?: ((standingSec.toDouble() * 100.0) / totalSec)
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

    /**
     * Dibuja la cabecera superior con el título a la izquierda y, cuando aplica (PHASE / FULL),
     * una cápsula destacada a la derecha con el valor numérico grande + etiqueta (VEL/MED) y km/h.
     */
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
        val baseTitleSize = max(12f, min(textPx * 0.62f, w * 0.085f))
        val pillAccent = if (speedDisplay?.isAvg == true) theme.avgPhase else theme.phase

        var pillRightX = w * 0.97f
        var pillLeftX = pillRightX
        var pillTopY = max(2f, baseTitleSize * 0.15f)
        var pillBottomY = pillTopY + baseTitleSize * 1.75f

        if (showSpeedPill && speedDisplay != null) {
            val numSize = fitTextSize(baseTitleSize * 1.28f, 15f, speedDisplay.valueText, w * 0.24f, bold = true, condensed = true)
            val tagSize = max(9f, numSize * 0.44f)
            val unitSize = max(9f, numSize * 0.42f)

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

        val fullPaint = textPaint(theme.quiet, baseTitleSize, bold = true, align = Paint.Align.LEFT)
        val chosen = if (fullPaint.measureText(titleText) <= titleMaxW) titleText else shortTitle
        val tp = textPaint(theme.quiet, baseTitleSize, bold = true, condensed = false, align = Paint.Align.LEFT)
        while (tp.measureText(chosen) > titleMaxW && tp.textSize > 11f) {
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
        return headerBottomY + max(4f, tp.textSize * 0.25f)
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
            resolveHeaderSpeed(state, phaseConfig, System.currentTimeMillis())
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
            FieldKind.PHASE -> drawPhaseField(c, area, state, theme, textPx, phaseConfig, thresholds)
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
        showAngles: Boolean = true,
        thresholds: WarningThresholds = WarningThresholds(),
    ) {
        val ppLeftWarn = isArcOutOfStandardRange(data.ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct)
        val ppRightWarn = isArcOutOfStandardRange(data.ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct)
        val pppLeftWarn = isArcOutOfStandardRange(data.pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct)
        val pppRightWarn = isArcOutOfStandardRange(data.pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct)

        val textBlock = if (showAngles) textPx * 0.82f * 1.12f + textPx * 0.68f * 1.18f + 4f else 0f
        val halfW = area.width() / 2f
        val availH = max(14f, area.height() - textBlock)
        val r = max(10f, min(halfW * 0.35f, availH * 0.43f))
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
    ) {
        c.save()
        c.clipRect(slotLeft, slotTop, slotLeft + slotW, slotTop + slotH)
        drawCrank(c, cx, cy, r, pp, ppp, label, theme, textPx, showAngles, slotW * 0.92f, ppWarning, pppWarning, innerFillColor, innerTextColor, innerCustomText)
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