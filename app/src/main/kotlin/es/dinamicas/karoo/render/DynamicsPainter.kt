// Caru Biomech - Renderizado de diales, PCO, posición y modos interiores con auto-loop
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
import es.dinamicas.karoo.data.DynamicsHub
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
    val surface = if (night) Color.rgb(18, 20, 24) else Color.rgb(232, 236, 242)
    val text = if (night) Color.WHITE else Color.rgb(10, 12, 15)
    val quiet = if (night) Color.rgb(176, 184, 196) else Color.rgb(64, 72, 84)
    val grid = if (night) Color.rgb(88, 96, 110) else Color.rgb(156, 166, 180)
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

    private data class ZoneStyle(
        val zoneLabel: String,
        val fillColor: Int,
        val textColor: Int,
    )

    private data class SpeedBoxStyle(
        val fillColor: Int,
        val borderColor: Int,
        val labelColor: Int,
        val valueColor: Int,
    )

    /**
     * Gancho preparado para futuras reglas de color por rango de velocidad
     * o comparación de velocidad instantánea frente a velocidad media.
     */
    private fun speedBoxStyle(
        theme: Theme,
        speedKmh: Double?,
        avgSpeedKmh: Double?,
        isAverageBox: Boolean,
    ): SpeedBoxStyle {
        val _unusedRuleInputs = speedKmh to avgSpeedKmh
        return SpeedBoxStyle(
            fillColor = theme.surface,
            borderColor = theme.grid,
            labelColor = theme.quiet,
            valueColor = if (isAverageBox) theme.avgPhase else theme.text,
        )
    }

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
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = width
        if (dashed) pathEffect = dashEffect
    }

    private fun makeFillPaint(color: Int, alpha: Int = 255): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
        this.alpha = alpha
    }

    fun deg(v: Double?): String = v?.let { "${it.roundToInt()}°" } ?: "—"

    fun anglesText(a: Angles?): String = a?.let { "${it.start.roundToInt()}°–${it.end.roundToInt()}°" } ?: "—"

    private fun rangeParensText(a: Angles?): String = a?.let { "(${it.start.roundToInt()}°–${it.end.roundToInt()}°)" } ?: "(—)"

    fun mmText(v: Double?): String =
        v?.let { String.format(Locale.US, "%+d mm", it.roundToInt()).replace('-', '−') } ?: "— mm"

    private fun formatSpeedValue(v: Double?): String =
        v?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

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
        val p = makeTextPaint(Color.WHITE, sz, bold = bold, condensed = condensed)
        while (p.measureText(text) > maxWidth && sz > minPx) {
            sz *= 0.93f
            p.textSize = sz
        }
        return max(minPx, sz)
    }

    /**
     * Círculo de biela: 0° arriba, sentido horario.
     * Trazos finos para dar mayor diámetro útil y legibilidad al dato del círculo interior.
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
        val trackW = max(1.4f, safeR * 0.065f)
        val ri = safeR * 0.72f
        val innerTrackW = max(1.2f, safeR * 0.055f)

        val innerMax = ri - innerTrackW * 0.5f
        val pppW = max(2.4f, min(safeR * 0.11f, innerMax * 0.24f))
        val arcRi = max(2.5f, innerMax - pppW * 0.5f)
        val innerGap = max(1.2f, safeR * 0.03f)
        val innerFillR = max(3.0f, arcRi - pppW * 0.5f - innerGap)

        if (innerFillColor != null) {
            c.drawCircle(cx, cy, innerFillR, makeFillPaint(innerFillColor, alpha = 255))
        }

        c.drawCircle(cx, cy, safeR, makeStrokePaint(theme.grid, trackW))
        c.drawCircle(cx, cy, ri, makeStrokePaint(theme.grid, innerTrackW))

        for (a in 0 until 360 step 90) {
            val rad = Math.toRadians(a.toDouble() - 90.0)
            val isTop = a == 0
            val w = max(1.2f, safeR * (if (isTop) 0.04f else 0.025f))
            val color = if (isTop) theme.text else theme.quiet
            val rIn = if (isTop) ri * 0.80f else ri + (safeR - ri) * 0.20f
            val rOut = safeR - trackW * 0.5f
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            c.drawLine(
                cx + rIn * cosA,
                cy + rIn * sinA,
                cx + rOut * cosA,
                cy + rOut * sinA,
                makeStrokePaint(color, w),
            )
        }

        pp?.let {
            val bandOuter = safeR - trackW * 0.5f
            val bandInner = ri + innerTrackW * 0.5f
            val maxBand = max(2.0f, bandOuter - bandInner)
            val w = max(2.4f, min(safeR * 0.11f, maxBand * 0.72f))
            val arcR = max(2.5f, bandOuter - w * 0.5f)
            val oval = RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            val ppColor = if (ppWarning) theme.warning else theme.phase
            c.drawArc(
                oval,
                (it.start - 90.0).toFloat(),
                max(2.0, it.arc).toFloat(),
                false,
                makeStrokePaint(ppColor, w),
            )
        }

        ppp?.let {
            val oval = RectF(cx - arcRi, cy - arcRi, cx + arcRi, cy + arcRi)
            val pppColor = if (pppWarning) theme.warning else theme.peak
            c.drawArc(
                oval,
                (it.start - 90.0).toFloat(),
                max(2.0, it.arc).toFloat(),
                false,
                makeStrokePaint(pppColor, pppW),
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
            val lp = makeTextPaint(textColor, fittedInnerSize, bold = true, condensed = textToDraw.length >= 5)
            c.drawText(textToDraw, cx, cy + lp.textSize * 0.35f, lp)
        }

        if (showAngles) {
            val angles = anglesText(pp)
            val peak = "pico " + anglesText(ppp)

            val apSize = fitTextSize(min(textPx * 0.82f, safeR * 0.48f), 12f, angles, maxTextWidth, bold = true, condensed = false)
            val pkSize = fitTextSize(min(textPx * 0.68f, safeR * 0.40f), 11f, peak, maxTextWidth, bold = true, condensed = false)

            val y1 = cy + safeR + trackW * 0.5f + apSize * 1.12f
            c.drawText(angles, cx, y1, makeTextPaint(if (ppWarning) theme.warning else theme.text, apSize, bold = true, condensed = false))
            c.drawText(peak, cx, y1 + pkSize * 1.18f, makeTextPaint(if (pppWarning) theme.warning else theme.peak, pkSize, bold = true, condensed = false))
        }
    }

    private data class DualColLine(
        val left: String,
        val right: String,
        val leftColor: Int,
        val rightColor: Int,
        val isSubRange: Boolean,
    )

    private fun drawSpeedBox(
        c: Canvas,
        box: RectF,
        title: String,
        valueText: String,
        unitText: String,
        style: SpeedBoxStyle,
    ) {
        if (box.width() < 12f || box.height() < 16f) return
        val r = min(8f, min(box.width(), box.height()) * 0.14f)
        c.drawRoundRect(box, r, r, makeFillPaint(style.fillColor))
        c.drawRoundRect(box, r, r, makeStrokePaint(style.borderColor, 1.5f))

        val innerW = max(12f, box.width() - 8f)
        val innerH = max(12f, box.height() - 8f)
        val titleSize = fitTextSize(
            desiredPx = min(innerH * 0.22f, 14f),
            minPx = 9.5f,
            text = title,
            maxWidth = innerW,
            bold = true,
            condensed = true,
        )
        val valSize = fitTextSize(
            desiredPx = min(innerH * 0.42f, 26f),
            minPx = 12f,
            text = valueText,
            maxWidth = innerW,
            bold = true,
            condensed = true,
        )
        val unitSize = fitTextSize(
            desiredPx = min(innerH * 0.18f, 12f),
            minPx = 9f,
            text = unitText,
            maxWidth = innerW,
            bold = true,
            condensed = true,
        )

        c.save()
        c.clipRect(box)
        val cx = box.centerX()
        val titleY = box.top + max(6f, innerH * 0.10f) + titleSize * 0.85f
        val valY = box.centerY() + valSize * 0.34f
        val unitY = min(box.bottom - max(4f, innerH * 0.08f), valY + valSize * 0.25f + unitSize * 0.90f)

        c.drawText(title, cx, titleY, makeTextPaint(style.labelColor, titleSize, bold = true, condensed = true))
        c.drawText(valueText, cx, valY, makeTextPaint(style.valueColor, valSize, bold = true, condensed = true))
        c.drawText(unitText, cx, unitY, makeTextPaint(style.labelColor, unitSize, bold = true, condensed = true))
        c.restore()
    }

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

        val nowMs = System.currentTimeMillis()
        val speedNow = DynamicsHub.currentSpeedKmh(nowMs)
        val speedAvg = DynamicsHub.averageSpeedKmh(nowMs) ?: ride?.avgSpeedKmh

        val sidePanelW = if (area.width() >= 150f) min(area.width() * 0.24f, max(54f, area.width() * 0.21f)) else 0f
        val gapToPanel = if (sidePanelW > 0f) max(4f, area.width() * 0.015f) else 0f
        val mainArea = RectF(area.left, area.top, max(area.left + 40f, area.right - sidePanelW - gapToPanel), area.bottom)

        if (sidePanelW > 0f) {
            val panelTop = area.top + max(4f, area.height() * 0.02f)
            val panelBot = area.bottom - max(6f, area.height() * 0.03f)
            val panelLeft = mainArea.right + gapToPanel
            val panelRight = area.right - max(2f, area.width() * 0.01f)
            val boxGap = max(6f, (panelBot - panelTop) * 0.03f)
            val boxH = max(24f, (panelBot - panelTop - boxGap) * 0.5f)

            val topBox = RectF(panelLeft, panelTop, panelRight, panelTop + boxH)
            val botBox = RectF(panelLeft, topBox.bottom + boxGap, panelRight, panelBot)

            drawSpeedBox(
                c = c,
                box = topBox,
                title = "VELOCIDAD",
                valueText = formatSpeedValue(speedNow),
                unitText = "km/h",
                style = speedBoxStyle(theme, speedNow, speedAvg, isAverageBox = false),
            )
            drawSpeedBox(
                c = c,
                box = botBox,
                title = "VEL. MEDIA",
                valueText = formatSpeedValue(speedAvg),
                unitText = "km/h",
                style = speedBoxStyle(theme, speedNow, speedAvg, isAverageBox = true),
            )
        }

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

        val halfW = mainArea.width() / 2f
        val colTextMaxW = max(24f, halfW * 0.90f)
        val cxL = mainArea.left + halfW * 0.5f
        val cxR = mainArea.left + halfW * 1.5f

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
                c.drawText(line.left, cxL, y, makeTextPaint(line.leftColor, sz, bold = true, condensed = false))
                c.drawText(line.right, cxR, y, makeTextPaint(line.rightColor, sz, bold = true, condensed = false))
            }
        }

        val topGapFromTitle = if (topLines.isNotEmpty()) max(6f, nowMainSize * 0.35f) else max(4f, textPx * 0.15f)
        val botMarginFromBottom = if (botLines.isNotEmpty()) max(10f, avgMainSize * 0.55f) else max(6f, textPx * 0.20f)
        val topTextH = heightOfLines(topLines, nowMainSize, nowSubSize)
        val botTextH = heightOfLines(botLines, avgMainSize, avgSubSize)
        val topGapToCrank = if (topLines.isNotEmpty()) max(4f, nowMainSize * 0.20f) else 0f
        val botGapToCrank = if (botLines.isNotEmpty()) max(4f, avgMainSize * 0.20f) else 0f

        val graphTop = mainArea.top + topGapFromTitle + topTextH + topGapToCrank
        val graphBottom = mainArea.bottom - botMarginFromBottom - botTextH - botGapToCrank
        val availH = graphBottom - graphTop
        val minMeaningfulRadius = min(halfW * 0.28f, textPx * 0.95f)
        val canDrawMeaningfulCranks = config.showCranks && availH >= minMeaningfulRadius * 2.1f

        if (!canDrawMeaningfulCranks) {
            if (topLines.isNotEmpty()) drawLineList(topLines, mainArea.top + topGapFromTitle, nowMainSize * 0.88f, nowSubSize * 0.82f)
            if (botLines.isNotEmpty()) drawLineList(botLines, mainArea.bottom - botMarginFromBottom - botTextH, avgMainSize * 0.82f, avgSubSize * 0.84f)
            return
        }

        val sideMargin = max(4f, halfW * 0.05f)
        val maxRadiusByWidth = max(minMeaningfulRadius, halfW - sideMargin)
        val r = max(minMeaningfulRadius, min(maxRadiusByWidth, min(halfW * 0.45f, availH * 0.49f)))
        val desiredGraphSpan = r * 2.06f
        val extraSpan = max(0f, availH - desiredGraphSpan)
        val hasTop = topLines.isNotEmpty()
        val hasBot = botLines.isNotEmpty()

        val topStartY = when {
            hasTop && hasBot -> mainArea.top + topGapFromTitle + extraSpan * 0.22f
            hasTop -> mainArea.top + topGapFromTitle + extraSpan * 0.30f
            else -> mainArea.top + topGapFromTitle
        }
        val botStartY = when {
            hasTop && hasBot -> mainArea.bottom - botMarginFromBottom - botTextH - extraSpan * 0.22f
            hasBot -> mainArea.bottom - botMarginFromBottom - botTextH - extraSpan * 0.30f
            else -> mainArea.bottom - botMarginFromBottom - botTextH
        }

        val effectiveGraphTop = if (hasTop) topStartY + topTextH + topGapToCrank else mainArea.top + topGapFromTitle
        val effectiveGraphBottom = if (hasBot) botStartY - botGapToCrank else mainArea.bottom - botMarginFromBottom
        val cy = (effectiveGraphTop + effectiveGraphBottom) * 0.5f

        if (hasTop) drawLineList(topLines, topStartY, nowMainSize, nowSubSize)

        val nowPowerW = nowSnap.powerW?.takeIf { it > 0 }?.toDouble()
        val avgPowerW = ride?.avgPower?.takeIf { it > 0.0 }
        val balRight = nowSnap.balanceRightPct?.coerceIn(0, 100)
        val balLeft = balRight?.let { 100 - it }
        val balWarn = isBalanceOutOfRange(balRight, thresholds.balanceMaxImbalancePct)

        val (leftFill, leftTextColor, leftInnerText) = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> Triple(
                null,
                theme.text,
                if (config.showLeftRightLabels) "I" else "",
            )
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
                if (balWarn) {
                    Triple(theme.warning, Color.WHITE, txtL)
                } else {
                    Triple(null, theme.phase, txtL)
                }
            }
            CrankCenterMode.PCO -> {
                val pcoL = nowSnap.pcoLeftMm?.toDouble()
                val warnL = isPcoOutOfRange(pcoL, thresholds.pcoLeftMaxMm)
                if (warnL) {
                    Triple(theme.warning, Color.WHITE, mmText(pcoL))
                } else {
                    Triple(null, theme.text, mmText(pcoL))
                }
            }
            CrankCenterMode.CADENCE -> {
                val cadNow: Int? = null
                val cadWarn = isCadenceOutOfRange(cadNow, thresholds.cadenceMinRpm, thresholds.cadenceMaxRpm)
                if (cadWarn) {
                    Triple(theme.warning, Color.WHITE, cadNow?.let { "$it rpm" } ?: "— rpm")
                } else {
                    Triple(null, theme.text, cadNow?.let { "$it rpm" } ?: "— rpm")
                }
            }
        }

        val (rightFill, rightTextColor, rightInnerText) = when (config.crankCenterMode) {
            CrankCenterMode.LEFT_RIGHT -> Triple(
                null,
                theme.text,
                if (config.showLeftRightLabels) "D" else "",
            )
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
                if (balWarn) {
                    Triple(theme.warning, Color.WHITE, txtR)
                } else {
                    Triple(null, theme.peak, txtR)
                }
            }
            CrankCenterMode.PCO -> {
                val pcoR = nowSnap.pcoRightMm?.toDouble()
                val warnR = isPcoOutOfRange(pcoR, thresholds.pcoRightMaxMm)
                if (warnR) {
                    Triple(theme.warning, Color.WHITE, mmText(pcoR))
                } else {
                    Triple(null, theme.text, mmText(pcoR))
                }
            }
            CrankCenterMode.CADENCE -> {
                val cadAvg: Int? = null
                Triple(null, theme.avgPhase, cadAvg?.let { "$it rpm" } ?: "— rpm")
            }
        }

        drawSingleCrankSlot(
            c,
            mainArea.left,
            effectiveGraphTop,
            halfW,
            max(12f, effectiveGraphBottom - effectiveGraphTop),
            cxL,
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
            mainArea.left + halfW,
            effectiveGraphTop,
            halfW,
            max(12f, effectiveGraphBottom - effectiveGraphTop),
            cxR,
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

        if (hasBot) drawLineList(botLines, botStartY, avgMainSize, avgSubSize)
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
        c.drawRoundRect(body, radius, radius, makeFillPaint(theme.surface))

        if (nowOutOfRange && pcoMm != null) {
            val xDot = xFor(pcoMm)
            val strokeInset = max(1.8f, body.height() * 0.06f) * 0.5f
            val leftBound = body.left + strokeInset
            val rightBound = body.right - strokeInset
            val topBound = body.top + strokeInset
            val botBound = body.bottom - strokeInset
            val centerX = body.centerX()
            val warnRect = if (xDot >= centerX) {
                RectF(centerX, topBound, xDot.coerceIn(centerX, rightBound), botBound)
            } else {
                RectF(xDot.coerceIn(leftBound, centerX), topBound, centerX, botBound)
            }
            if (warnRect.width() > 0.5f && warnRect.height() > 0.5f) {
                c.save()
                c.clipRect(leftBound, topBound, rightBound, botBound)
                c.drawRect(warnRect, makeFillPaint(theme.warning, alpha = 150))
                c.restore()
            }
        }

        c.drawRoundRect(
            body,
            radius,
            radius,
            makeStrokePaint(theme.grid, max(1.8f, body.height() * 0.06f)),
        )

        c.drawLine(
            body.centerX(),
            body.top + 2f,
            body.centerX(),
            body.bottom - 2f,
            makeStrokePaint(theme.quiet, max(1.4f, body.height() * 0.045f), dashed = true),
        )

        val leftTag = if (isLeft) "EXT" else "INT"
        val rightTag = if (isLeft) "INT" else "EXT"

        c.drawText(leftTag, body.left + 2f, topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.LEFT))
        c.drawText(rightTag, body.right - 2f, topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.RIGHT))
        c.drawText(label, body.centerX(), topLabelY, makeTextPaint(theme.quiet, labelSize, bold = true, align = Paint.Align.CENTER))

        if (hist != null) {
            val maxBin = hist.maxOrNull()?.takeIf { it > 0 }
            if (maxBin != null) {
                val barPaint = makeFillPaint(theme.pcoNeg, alpha = 135)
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
            c.drawCircle(x, body.centerY(), rDot, makeFillPaint(dotColor))
            c.drawCircle(x, body.centerY(), rDot, makeStrokePaint(theme.background, max(1.6f, rDot * 0.28f)))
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

        c.drawText(nowStr, body.centerX(), nowY, makeTextPaint(valueColor, valueBaseSize, bold = true, align = Paint.Align.CENTER))
        if (showDualLines) {
            c.drawText(avgStr, body.centerX(), avgY, makeTextPaint(avgColor, avgSize, bold = true, align = Paint.Align.CENTER))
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
        val wheelPaint = makeStrokePaint(gridColor, strokeW * 0.9f)
        val bikePaint = makeStrokePaint(color, strokeW * 1.05f)
        val riderPaint = makeStrokePaint(color, strokeW * 1.25f)
        val headFill = makeFillPaint(color)

        c.drawCircle(rearX, wheelCy, wheelR, wheelPaint)
        c.drawCircle(frontX, wheelCy, wheelR, wheelPaint)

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
        c.drawPath(framePath, bikePaint)

        c.drawLine(seatPostTopX - w * 0.055f, seatPostTopY, seatPostTopX + w * 0.055f, seatPostTopY, bikePaint)
        val dropPath = Path().apply {
            moveTo(headTubeTopX, headTubeTopY)
            lineTo(headTubeTopX + w * 0.055f, headTubeTopY - h * 0.03f)
            quadTo(headTubeTopX + w * 0.12f, headTubeTopY + h * 0.06f, headTubeTopX + w * 0.045f, headTubeTopY + h * 0.14f)
        }
        c.drawPath(dropPath, bikePaint)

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
        val bodyPath = Path().apply {
            moveTo(hipX, hipY)
            lineTo(shoulderX, shoulderY)
            lineTo(handX, handY)
            moveTo(hipX, hipY)
            lineTo(kneeX, kneeY)
            lineTo(footX, footY)
        }
        c.drawPath(bodyPath, riderPaint)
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
        c.drawLine(sepX, rowTitleY - colTitleSize * 0.72f, sepX, min(rect.bottom - botPad, rowSubY + subMetricSize * 0.15f), makeStrokePaint(theme.grid, 1.1f).apply { alpha = 160 })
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

    private fun title(c: Canvas, text: String, shortText: String, w: Float, theme: Theme, textPx: Float): Float {
        val baseSize = max(11f, min(textPx * 0.58f, w * 0.088f))
        val maxW = w * 0.94f
        val fullPaint = makeTextPaint(theme.quiet, baseSize, bold = true, align = Paint.Align.LEFT)
        val chosen = if (fullPaint.measureText(text) <= maxW) text else shortText
        val p = makeTextPaint(theme.quiet, baseSize, bold = true, align = Paint.Align.LEFT)
        while (p.measureText(chosen) > maxW && p.textSize > 10f) p.textSize *= 0.92f
        c.drawText(chosen, w * 0.03f, p.textSize * 1.15f, p)
        return p.textSize * 1.35f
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
        val top = title(c, titleText, shortTitle, w, theme, textPx)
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