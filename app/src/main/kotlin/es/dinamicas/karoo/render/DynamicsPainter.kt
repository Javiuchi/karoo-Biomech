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
import es.dinamicas.karoo.data.AlertChannelSoundState
import es.dinamicas.karoo.data.AlertMuteChannel
import es.dinamicas.karoo.data.AlertMuteState
import es.dinamicas.karoo.data.AngleDisplayMode
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.DynamicsHub
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.RideMuteSession
import es.dinamicas.karoo.data.RideProfile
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

    val boxFill = if (night) Color.rgb(16, 24, 36) else Color.rgb(220, 231, 242)
    val boxBorder = if (night) Color.rgb(66, 138, 196) else Color.rgb(30, 96, 152)
    val leftBoxFill = boxFill
    val rightBoxFill = boxFill
    val leftBoxBorder = boxBorder
    val rightBoxBorder = boxBorder

    val text = if (night) Color.WHITE else Color.rgb(10, 12, 15)
    val quiet = if (night) Color.rgb(186, 195, 208) else Color.rgb(52, 62, 76)
    val grid = if (night) Color.rgb(64, 82, 110) else Color.rgb(148, 160, 176)

    val stripCardBorder = if (night) Color.rgb(114, 164, 214) else Color.rgb(58, 108, 162)

    val phase = if (night) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)
    val peak = if (night) Color.rgb(255, 234, 0) else Color.rgb(186, 0, 150)
    val avgPhase = if (night) Color.rgb(41, 121, 255) else Color.rgb(13, 59, 140)
    val avgPeak = if (night) Color.rgb(255, 214, 0) else Color.rgb(142, 0, 114)

    val pcoNeg = if (night) Color.rgb(0, 210, 175) else Color.rgb(15, 106, 98)
    val standing = peak
    val seated = phase
    val warning = if (night) Color.rgb(255, 0, 55) else Color.rgb(213, 0, 0)
    val warningTint = if (night) Color.rgb(88, 16, 28) else Color.rgb(255, 218, 222)
}

enum class FieldKind { FULL, PHASE, ROTARY, PCO, POSITION }

enum class PhasePageKind(val fieldId: DynamicFieldId) {
    BALANCE(DynamicFieldId.BALANCE),
    PCO(DynamicFieldId.PCO),
    SMOOTHNESS(DynamicFieldId.SMOOTHNESS),
    TORQUE_EFFICIENCY(DynamicFieldId.TORQUE_EFFICIENCY),
    FP(DynamicFieldId.POWER_PHASE),
    PPP(DynamicFieldId.PEAK_POWER_PHASE),
}

object DynamicsPainter {

    private const val MAX_PIXELS = 180_000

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
        v?.takeIf { it.isFinite() }?.let { "${it.roundToInt()}" } ?: "—"

    private fun arcSecondaryLines(
        currentArc: Angles?,
        avgArc: Angles?,
        mode: ArcSecondaryMode,
        lengthPrefix: String,
        avgPrefix: String,
    ): Pair<String, String> {
        val avgStr = avgArc?.let { "$avgPrefix: ${deg(it.arc)}" } ?: "$avgPrefix: —"
        val lenStr = currentArc?.let { "$lengthPrefix: ${deg(it.arc)}" } ?: "$lengthPrefix: —"
        return when (mode) {
            ArcSecondaryMode.NONE -> "" to ""
            ArcSecondaryMode.ONE_AVG -> avgStr to ""
            ArcSecondaryMode.ONE_LENGTH -> lenStr to ""
            ArcSecondaryMode.TWO_BOTH -> avgStr to lenStr
        }
    }

    private fun pageKindForField(field: DynamicFieldId): PhasePageKind = when (field) {
        DynamicFieldId.BALANCE -> PhasePageKind.BALANCE
        DynamicFieldId.PCO -> PhasePageKind.PCO
        DynamicFieldId.SMOOTHNESS -> PhasePageKind.SMOOTHNESS
        DynamicFieldId.TORQUE_EFFICIENCY -> PhasePageKind.TORQUE_EFFICIENCY
        DynamicFieldId.POWER_PHASE -> PhasePageKind.FP
        DynamicFieldId.PEAK_POWER_PHASE -> PhasePageKind.PPP
    }

    private fun pageHeader(page: PhasePageKind, spanish: Boolean): String = when (page) {
        PhasePageKind.BALANCE -> if (spanish) "BALANCE (IZQ / DER)" else "BALANCE (L / R)"
        PhasePageKind.PCO -> if (spanish) "PCO (IZQ / DER)" else "PCO (L / R)"
        PhasePageKind.SMOOTHNESS -> if (spanish) "SUAVIDAD (IZQ / DER)" else "SMOOTHNESS (L / R)"
        PhasePageKind.TORQUE_EFFICIENCY -> if (spanish) "EFICIENCIA PAR (IZQ / DER)" else "TORQUE EFF. (L / R)"
        PhasePageKind.FP -> if (spanish) "FASE POTENCIA (IZQ / DER)" else "POWER PHASE (L / R)"
        PhasePageKind.PPP -> if (spanish) "PICO POTENCIA (IZQ / DER)" else "PEAK PHASE (L / R)"
    }

    private fun muteChannelForPage(page: PhasePageKind): AlertMuteChannel? = when (page) {
        PhasePageKind.BALANCE -> AlertMuteChannel.BALANCE
        PhasePageKind.PCO -> AlertMuteChannel.PCO
        PhasePageKind.FP -> AlertMuteChannel.FP_ARC
        PhasePageKind.PPP -> AlertMuteChannel.PPP_ARC
        PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> null
    }

    private fun isChannelRuleConfigured(channel: AlertMuteChannel, t: WarningThresholds): Boolean = when (channel) {
        AlertMuteChannel.POWER ->
            t.powerAlertEnabled && t.powerMaxWatts > 0 && t.beepPowerEnabled && t.beepPowerTone.name != "OFF"
        AlertMuteChannel.HR ->
            t.hrAlertEnabled && t.hrMaxBpm > 0 && t.beepHrEnabled && t.beepHrTone.name != "OFF"
        AlertMuteChannel.CADENCE ->
            t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0) && t.beepCadenceEnabled && t.beepCadenceTone.name != "OFF"
        AlertMuteChannel.BALANCE ->
            t.balanceEnabled && t.balanceMaxImbalancePct > 0 && t.beepBalanceEnabled && t.beepBalanceTone.name != "OFF"
        AlertMuteChannel.PCO ->
            t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0) && t.beepPcoEnabled && t.beepPcoTone.name != "OFF"
        AlertMuteChannel.FP_ARC ->
            t.arcsEnabled && t.beepArcPpEnabled && t.beepArcTone.name != "OFF"
        AlertMuteChannel.PPP_ARC ->
            t.arcsEnabled && t.beepArcPppEnabled && t.beepArcTone.name != "OFF"
        AlertMuteChannel.PHASE_IMBALANCE ->
            t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone.name != "OFF"
    }

    private fun resolvePageSoundState(
        page: PhasePageKind,
        thresholds: WarningThresholds,
        sessionMuted: Boolean,
    ): AlertChannelSoundState {
        val channel = muteChannelForPage(page) ?: return AlertChannelSoundState.NO_RULE
        if (!isChannelRuleConfigured(channel, thresholds)) return AlertChannelSoundState.NO_RULE
        if (sessionMuted || AlertMuteState.isMuted(channel)) return AlertChannelSoundState.SOUND_OFF
        return AlertChannelSoundState.SOUND_ON
    }

    private fun metricHeaderLabel(metric: BottomStripMetric, spanish: Boolean): String = when (metric) {
        BottomStripMetric.FTP_PCT -> "FTP (%)"
        BottomStripMetric.POSITION_PCT -> if (spanish) "PIE/SEN (%)" else "STD/SIT (%)"
        BottomStripMetric.STAND_COUNT -> if (spanish) "DE PIE" else "STANDS"
        BottomStripMetric.TIME -> if (spanish) "TIEMPO (t)" else "TIME (t)"
        else -> if (metric.unit.isNotEmpty()) "${metric.tag} (${metric.unit})" else metric.tag
    }

    private fun positionTotals(state: LiveState): Triple<Int, Int, Int> {
        val seatedS = max(0, state.nativeMetrics.seatedTimeS ?: state.ride?.seatedS ?: 0)
        val standingS = max(0, state.nativeMetrics.standingTimeS ?: state.ride?.standingS ?: 0)
        val totalS = seatedS + standingS
        return Triple(seatedS, standingS, totalS)
    }

    private fun formatMetricValue(
        metric: BottomStripMetric,
        state: LiveState,
        config: PhaseDisplayConfig,
    ): String = when (metric) {
        BottomStripMetric.POWER -> state.now.powerW?.toString() ?: "—"
        BottomStripMetric.POWER_3S -> (DynamicsHub.power3s(state.now.timeMs) ?: state.avg3?.powerW)?.toString() ?: "—"
        BottomStripMetric.AVG_POWER -> state.nativeMetrics.avgPowerW?.toString() ?: "—"
        BottomStripMetric.MAX_POWER -> state.nativeMetrics.maxPowerW?.toString() ?: "—"
        BottomStripMetric.NORM_POWER -> state.nativeMetrics.normalizedPowerW?.toString() ?: "—"
        BottomStripMetric.FTP_PCT -> {
            val pw = state.now.powerW
            if (pw == null || config.ftpWatts <= 0) "—"
            else "${((pw * 100.0) / config.ftpWatts).roundToInt()}"
        }
        BottomStripMetric.CADENCE -> state.now.cadenceRpm?.toString() ?: "—"
        BottomStripMetric.AVG_CADENCE -> (state.nativeMetrics.avgCadenceRpm ?: state.avg3?.cadenceRpm ?: state.avg10?.cadenceRpm)?.toString() ?: "—"
        BottomStripMetric.MAX_CADENCE -> state.nativeMetrics.maxCadenceRpm?.toString() ?: "—"
        BottomStripMetric.MIN_CADENCE -> state.nativeMetrics.minCadenceRpm?.toString() ?: "—"
        BottomStripMetric.POSITION_PCT -> {
            val (seatedS, standingS, totalS) = positionTotals(state)
            if (totalS <= 0) "—"
            else {
                val standPct = ((standingS * 100.0) / totalS).roundToInt().coerceIn(0, 100)
                val seatPct = 100 - standPct
                "$standPct/$seatPct"
            }
        }
        BottomStripMetric.STAND_COUNT -> (state.ride?.standCount ?: 0).toString()
        BottomStripMetric.HEART_RATE -> state.nativeMetrics.heartRateBpm?.takeIf { it > 0 }?.toString() ?: "—"
        BottomStripMetric.AVG_HR -> state.nativeMetrics.avgHeartRateBpm?.takeIf { it > 0 }?.toString() ?: "—"
        BottomStripMetric.MAX_HR -> state.nativeMetrics.maxHeartRateBpm?.takeIf { it > 0 }?.toString() ?: "—"
        BottomStripMetric.SPEED -> state.nativeMetrics.speedKmh?.takeIf { it.isFinite() && it >= 0.0 }?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        BottomStripMetric.AVG_SPEED -> state.nativeMetrics.avgSpeedKmh?.takeIf { it.isFinite() && it >= 0.0 }?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        BottomStripMetric.DISTANCE -> state.nativeMetrics.distanceKm?.takeIf { it.isFinite() && it >= 0.0 }?.let { if (it >= 100.0) String.format(Locale.US, "%.0f", it) else String.format(Locale.US, "%.1f", it) } ?: "—"
        BottomStripMetric.GRADE -> state.nativeMetrics.gradePct?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%+.1f", it).replace('-', '−') } ?: "—"
        BottomStripMetric.ELEVATION -> state.nativeMetrics.elevationGainM?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%+d", it.roundToInt()).replace('-', '−') } ?: "—"
        BottomStripMetric.TEMPERATURE -> state.nativeMetrics.temperatureC?.takeIf { it.isFinite() }?.let { "${it.roundToInt()}" } ?: "—"
        BottomStripMetric.TIME -> state.ride?.recordedS?.let { duration(it) } ?: "—"
    }

    private fun isMetricOutOfRange(
        metric: BottomStripMetric,
        state: LiveState,
        config: PhaseDisplayConfig,
        thresholds: WarningThresholds,
    ): Boolean {
        val hrEnabled = config.hrAlertEnabled || thresholds.hrAlertEnabled
        val hrMax = if (config.hrAlertEnabled) config.hrMaxBpm else thresholds.hrMaxBpm
        if ((metric == BottomStripMetric.HEART_RATE || metric == BottomStripMetric.AVG_HR || metric == BottomStripMetric.MAX_HR) && hrEnabled) {
            val hr = when (metric) {
                BottomStripMetric.MAX_HR -> state.nativeMetrics.maxHeartRateBpm
                BottomStripMetric.AVG_HR -> state.nativeMetrics.avgHeartRateBpm
                else -> state.nativeMetrics.heartRateBpm
            }
            if (hr != null && hr > hrMax) return true
        }

        val pwrEnabled = config.powerAlertEnabled || thresholds.powerAlertEnabled
        val pwrMax = if (config.powerAlertEnabled) config.powerMaxWatts else thresholds.powerMaxWatts
        val isPowerMetric = metric == BottomStripMetric.POWER ||
            metric == BottomStripMetric.POWER_3S ||
            metric == BottomStripMetric.AVG_POWER ||
            metric == BottomStripMetric.MAX_POWER ||
            metric == BottomStripMetric.NORM_POWER
        if (isPowerMetric && pwrEnabled) {
            val pw = when (metric) {
                BottomStripMetric.POWER -> state.now.powerW
                BottomStripMetric.POWER_3S -> DynamicsHub.power3s(state.now.timeMs) ?: state.avg3?.powerW
                BottomStripMetric.AVG_POWER -> state.nativeMetrics.avgPowerW
                BottomStripMetric.MAX_POWER -> state.nativeMetrics.maxPowerW
                BottomStripMetric.NORM_POWER -> state.nativeMetrics.normalizedPowerW
                else -> null
            }
            if (pw != null && pw > pwrMax) return true
        }

        if (thresholds.cadenceEnabled && metric == BottomStripMetric.CADENCE) {
            val cad = state.now.cadenceRpm
            if (cad != null && cad > 0) {
                if (thresholds.cadenceMinRpm > 0 && cad < thresholds.cadenceMinRpm) return true
                if (thresholds.cadenceMaxRpm > 0 && cad > thresholds.cadenceMaxRpm) return true
            }
        }
        return false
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

    fun buildEnabledPages(config: PhaseDisplayConfig): List<PhasePageKind> {
        val ordered = config.dynamicFieldOrder.filter { config.enabledDynamicFields.contains(it) }
        val pages = ordered.map { pageKindForField(it) }
        return pages.ifEmpty { listOf(PhasePageKind.BALANCE) }
    }

    fun pageCount(config: PhaseDisplayConfig): Int = buildEnabledPages(config).size

    fun resolveActivePageAtIndex(config: PhaseDisplayConfig, pageIndex: Int): Pair<PhasePageKind, Int> {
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

    fun statusMessage(status: AntLinkStatus, spanish: Boolean = true): String? = when (status) {
        AntLinkStatus.TRACKING -> null
        AntLinkStatus.SEARCHING -> if (spanish) "Buscando pedales por ANT+…" else "Searching ANT+ pedals…"
        AntLinkStatus.STARTING -> if (spanish) "Conectando con ANT+…" else "Connecting to ANT+…"
        AntLinkStatus.NO_CHANNEL -> if (spanish) "ANT+ ocupado. Vincula los pedales al Karoo por Bluetooth" else "ANT+ busy. Pair pedals to Karoo via Bluetooth"
        AntLinkStatus.NO_ANT_SERVICE -> if (spanish) "Este dispositivo no tiene ANT+" else "This device has no ANT+"
        AntLinkStatus.STOPPED -> if (spanish) "Dinámicas en pausa" else "Dynamics paused"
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

    private fun toCanvasSweep(angles: Angles): Pair<Float, Float> {
        val start = ((angles.start - 90.0) % 360.0 + 360.0) % 360.0
        val sweep = ((angles.end - angles.start) % 360.0 + 360.0) % 360.0
        return start.toFloat() to max(12f, sweep.toFloat())
    }

    private fun drawArcTipLabel(
        c: Canvas, cx: Float, cy: Float, arcRadius: Float, crankDeg: Double,
        labelText: String, color: Int, fontSize: Float, isOuterArc: Boolean, isStartTip: Boolean,
        theme: Theme,
    ) {
        val rad = Math.toRadians(crankDeg - 90.0)
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        val tickInner = if (isOuterArc) arcRadius + 2f else arcRadius - 2f
        val tickOuter = if (isOuterArc) arcRadius + 6.5f else arcRadius - 6.5f
        c.drawLine(
            cx + tickInner * cosA, cy + tickInner * sinA,
            cx + tickOuter * cosA, cy + tickOuter * sinA,
            makeStrokePaint(color, 2.2f, alpha = 240),
        )

        val radialOffset = if (isOuterArc) arcRadius + fontSize * 0.72f + 4f
        else max(15f, arcRadius - fontSize * 0.66f - 3f)
        val tangentShift = fontSize * 0.20f * (if (isStartTip) -1f else 1f)
        val px = cx + radialOffset * cosA - sinA * tangentShift
        val py = cy + radialOffset * sinA + cosA * tangentShift
        val y = py + fontSize * 0.35f

        val haloColor = if (theme.night) Color.BLACK else Color.WHITE
        val pHalo = makeTextPaint(haloColor, fontSize, bold = true, condensed = true).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            strokeJoin = Paint.Join.ROUND
        }
        c.drawText(labelText, px, y, pHalo)

        val p = makeTextPaint(color, fontSize, bold = true, condensed = true)
        c.drawText(labelText, px, y, p)
    }

    private fun drawActiveProfileBadge(
        c: Canvas,
        dialsRect: RectF,
        profile: RideProfile,
        theme: Theme,
        spanish: Boolean,
    ) {
        if (dialsRect.width() < 60f || dialsRect.height() < 36f) return
        val label = profile.badge(spanish)
        val textSz = min(24f, max(16f, dialsRect.height() * 0.115f))
        val tp = makeTextPaint(
            color = if (theme.night) Color.rgb(132, 210, 255) else Color.rgb(24, 96, 168),
            sizePx = textSz,
            bold = true,
            condensed = true,
        )
        val padH = max(10f, textSz * 0.52f)
        val padV = max(4f, textSz * 0.22f)
        val pillW = tp.measureText(label) + padH * 2f
        val pillH = textSz + padV * 2f
        val cx = dialsRect.centerX()
        val top = dialsRect.top + max(8f, dialsRect.height() * 0.045f)
        val pill = RectF(cx - pillW * 0.5f, top, cx + pillW * 0.5f, top + pillH)

        val bg = if (theme.night) Color.rgb(20, 40, 64) else Color.rgb(220, 234, 248)
        val border = if (theme.night) Color.rgb(74, 188, 245) else Color.rgb(24, 96, 168)

        c.save()
        c.drawRoundRect(pill, 8f, 8f, makeFillPaint(bg, alpha = 245))
        c.drawRoundRect(pill, 8f, 8f, makeStrokePaint(border, 2.0f, alpha = 235))
        c.drawText(label, cx, pill.centerY() + textSz * 0.35f, tp)
        c.restore()
    }

    fun drawCrank(
        c: Canvas, cx: Float, cy: Float, r: Float, pp: Angles?, ppp: Angles?,
        label: String, theme: Theme, textPx: Float,
        angleDisplayMode: AngleDisplayMode = AngleDisplayMode.BOTH,
        maxTextWidth: Float = r * 2.8f,
        ppWarning: Boolean = false, pppWarning: Boolean = false,
        innerFillColor: Int? = null, innerTextColor: Int? = null, innerCustomText: String? = null,
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    ) {
        val safeR = max(28f, r)
        val outerRingW = max(7.5f, min(safeR * 0.145f, 15.5f))
        val ringGap = max(4.0f, safeR * 0.05f)
        val innerRingR = max(16f, safeR - outerRingW - ringGap)
        val innerRingW = max(6.5f, min(safeR * 0.125f, 12.5f))
        val centerGap = max(4.5f, safeR * 0.065f)
        val innerFillR = max(14f, innerRingR - innerRingW * 0.5f - centerGap)

        val showPp = angleDisplayMode == AngleDisplayMode.BOTH || angleDisplayMode == AngleDisplayMode.PP_ONLY
        val showPpp = angleDisplayMode == AngleDisplayMode.BOTH || angleDisplayMode == AngleDisplayMode.PPP_ONLY

        val fillBg = innerFillColor ?: theme.surfaceDeep
        c.drawCircle(cx, cy, innerFillR, makeFillPaint(fillBg, alpha = 248))

        if (style == DynamicCycleStyle.CONCENTRIC_HALO) {
            val haloColor = if (ppWarning || pppWarning) theme.warning else theme.phase
            c.drawCircle(cx, cy, innerFillR, makeStrokePaint(haloColor, 2.4f, alpha = 225))
        }

        val outerTrackR = safeR - outerRingW * 0.5f
        c.drawCircle(cx, cy, outerTrackR, makeStrokePaint(theme.grid, outerRingW * 0.52f, alpha = 85))
        c.drawCircle(cx, cy, innerRingR, makeStrokePaint(theme.grid, innerRingW * 0.52f, alpha = 75))

        if (pp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(pp)
            val ppColor = if (ppWarning) theme.warning else theme.phase
            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val sectorR = outerTrackR + outerRingW * 0.42f
                val path = Path().apply {
                    moveTo(cx, cy)
                    arcTo(RectF(cx - sectorR, cy - sectorR, cx + sectorR, cy + sectorR), startDeg, sweepDeg, false)
                    close()
                }
                c.drawPath(path, makeFillPaint(ppColor, alpha = if (ppWarning) 105 else 68))
            }
            c.drawArc(RectF(cx - outerTrackR, cy - outerTrackR, cx + outerTrackR, cy + outerTrackR), startDeg, sweepDeg, false, makeStrokePaint(ppColor, outerRingW, alpha = 255))
            if (showPp) {
                val degSz = max(18f, min(24f, safeR * 0.28f))
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.start, "${pp.start.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = true, theme = theme)
                drawArcTipLabel(c, cx, cy, outerTrackR, pp.end, "${pp.end.roundToInt()}°", ppColor, degSz, isOuterArc = true, isStartTip = false, theme = theme)
            }
        }

        if (ppp != null) {
            val (startDeg, sweepDeg) = toCanvasSweep(ppp)
            val pppColor = if (pppWarning) theme.warning else theme.peak
            if (style == DynamicCycleStyle.FILLED_SECTOR) {
                val sectorR = innerRingR + innerRingW * 0.40f
                val path = Path().apply {
                    moveTo(cx, cy)
                    arcTo(RectF(cx - sectorR, cy - sectorR, cx + sectorR, cy + sectorR), startDeg, sweepDeg, false)
                    close()
                }
                c.drawPath(path, makeFillPaint(pppColor, alpha = if (pppWarning) 115 else 78))
            }
            c.drawArc(RectF(cx - innerRingR, cy - innerRingR, cx + innerRingR, cy + innerRingR), startDeg, sweepDeg, false, makeStrokePaint(pppColor, innerRingW, alpha = 255))
            if (showPpp) {
                val degSz = max(16.5f, min(22f, safeR * 0.24f))
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.start, "${ppp.start.roundToInt()}°", pppColor, degSz, isOuterArc = false, isStartTip = true, theme = theme)
                drawArcTipLabel(c, cx, cy, innerRingR, ppp.end, "${ppp.end.roundToInt()}°", pppColor, degSz, isOuterArc = false, isStartTip = false, theme = theme)
            }
        }

        val mainText = innerCustomText ?: label
        if (mainText.isNotEmpty()) {
            val maxW = min(maxTextWidth, innerFillR * 1.35f)
            val mainSize = fitTextSize(min(innerFillR * 0.90f, textPx * 1.70f), max(21f, innerFillR * 0.56f), mainText, maxW, bold = true, condensed = true)
            val p = makeTextPaint(innerTextColor ?: theme.text, mainSize, bold = true, condensed = true)
            c.drawText(mainText, cx, cy + p.textSize * 0.35f, p)
        }
    }

    fun drawCrankPair(
        c: Canvas, rect: RectF, ppLeft: Angles?, pppLeft: Angles?, ppRight: Angles?, pppRight: Angles?,
        theme: Theme, textPx: Float, angleDisplayMode: AngleDisplayMode = AngleDisplayMode.BOTH,
        ppLeftWarn: Boolean = false, pppLeftWarn: Boolean = false, ppRightWarn: Boolean = false, pppRightWarn: Boolean = false,
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
        leftLabel: String = "L",
        rightLabel: String = "R",
    ) {
        val halfW = rect.width() * 0.5f
        val cy = rect.centerY() + min(10f, rect.height() * 0.045f)
        val r = max(28f, min(halfW * 0.44f, rect.height() * 0.42f))
        val inwardShift = min(max(4f, halfW * 0.5f - r - 6f), halfW * 0.08f)
        drawSingleCrankSlot(c, rect.left, rect.top, halfW, rect.height(), rect.left + halfW * 0.5f + inwardShift, cy, r, ppLeft, pppLeft, leftLabel, theme, textPx, angleDisplayMode, ppLeftWarn, pppLeftWarn, leftLabel, style)
        drawSingleCrankSlot(c, rect.left + halfW, rect.top, halfW, rect.height(), rect.left + halfW * 1.5f - inwardShift, cy, r, ppRight, pppRight, rightLabel, theme, textPx, angleDisplayMode, ppRightWarn, pppRightWarn, rightLabel, style)
    }

    fun drawCrankPair(
        c: Canvas, rect: RectF, snapshot: Snapshot, theme: Theme, textPx: Float,
        angleDisplayMode: AngleDisplayMode = AngleDisplayMode.BOTH,
        style: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    ) {
        drawCrankPair(
            c = c, rect = rect,
            ppLeft = snapshot.ppLeft, pppLeft = snapshot.pppLeft,
            ppRight = snapshot.ppRight, pppRight = snapshot.pppRight,
            theme = theme, textPx = textPx, angleDisplayMode = angleDisplayMode, style = style,
        )
    }

    fun drawPedalPair(
        c: Canvas, rect: RectF, leftMm: Double?, rightMm: Double?, theme: Theme, textPx: Float,
    ) {
        val gap = max(8f, rect.width() * 0.03f)
        val colW = max(32f, (rect.width() - gap) * 0.5f)
        val leftRect = RectF(rect.left, rect.top, rect.left + colW, rect.bottom)
        val rightRect = RectF(rect.left + colW + gap, rect.top, rect.right, rect.bottom)

        drawCardSurface(c, leftRect.left, leftRect.top, leftRect.right, leftRect.bottom, 8f, theme.boxFill, theme.boxBorder, 1.6f, 250, 220)
        drawCardSurface(c, rightRect.left, rightRect.top, rightRect.right, rightRect.bottom, 8f, theme.boxFill, theme.boxBorder, 1.6f, 250, 220)

        val lText = pcoDirectionalText(leftMm)
        val rText = pcoDirectionalText(rightMm)
        val valSz = fitTextSize(min(rect.height() * 0.48f, textPx * 1.3f), 16f, maxOf(lText, rText), colW * 0.88f, bold = true, condensed = true)
        c.drawText(lText, leftRect.centerX(), leftRect.centerY() + valSz * 0.35f, makeTextPaint(theme.text, valSz, bold = true, condensed = true))
        c.drawText(rText, rightRect.centerX(), rightRect.centerY() + valSz * 0.35f, makeTextPaint(theme.text, valSz, bold = true, condensed = true))
        drawPcoBar(c, leftRect, leftMm, isLeft = true, warn = false, theme = theme)
        drawPcoBar(c, rightRect, rightMm, isLeft = false, warn = false, theme = theme)
    }

    private fun drawMetricCardsRow(
        c: Canvas, rect: RectF, metrics: List<BottomStripMetric>,
        state: LiveState, config: PhaseDisplayConfig, thresholds: WarningThresholds, theme: Theme,
        spanish: Boolean,
    ) {
        if (rect.width() < 40f || rect.height() < 28f || metrics.isEmpty()) return
        val count = metrics.size
        val gap = max(5f, rect.width() * 0.015f)
        val cardW = (rect.width() - gap * (count - 1)) / count.toFloat()
        val innerMaxW = max(14f, cardW - 6f)
        val h = rect.height()
        val radius = min(11f, h * 0.20f)

        val headerSz = 22f
        val valSz = min(46f, max(32f, h * 0.60f))
        val headerY = rect.top + headerSz * 0.94f + 2f
        val valY = rect.bottom - max(3f, h * 0.06f)

        val headers = metrics.map { metricHeaderLabel(it, spanish) }
        val values = metrics.map { formatMetricValue(it, state, config) }

        var sharedHeaderSz = headerSz
        headers.forEach { title ->
            val fitted = fitTextSize(sharedHeaderSz, 16f, title, innerMaxW, bold = true, condensed = true)
            if (fitted < sharedHeaderSz) sharedHeaderSz = fitted
        }

        var sharedValSz = valSz
        values.forEach { rawVal ->
            val fitted = fitTextSize(sharedValSz, 22f, rawVal, innerMaxW, bold = true, condensed = true)
            if (fitted < sharedValSz) sharedValSz = fitted
        }

        metrics.forEachIndexed { idx, m ->
            val cardLeft = rect.left + idx * (cardW + gap)
            val cardRight = cardLeft + cardW
            val cardCx = (cardLeft + cardRight) * 0.5f

            val outOfRange = isMetricOutOfRange(m, state, config, thresholds)
            drawCardSurface(
                c = c, left = cardLeft, top = rect.top, right = cardRight, bottom = rect.bottom,
                radiusPx = radius,
                fillColor = if (outOfRange) theme.warningTint else theme.surface,
                borderColor = if (outOfRange) theme.warning else theme.stripCardBorder,
                borderWidthPx = if (outOfRange) 2.4f else 2.2f,
                fillAlpha = 250, borderAlpha = 245,
                secondColor = if (outOfRange) null else theme.surfaceDeep,
            )

            c.save()
            c.clipRect(cardLeft + 2f, rect.top + 1f, cardRight - 2f, rect.bottom - 1f)

            val tagColor = if (outOfRange) theme.warning else theme.quiet
            val valColor = if (outOfRange) theme.warning else theme.text

            c.drawText(headers[idx], cardCx, headerY, makeTextPaint(tagColor, sharedHeaderSz, bold = true, condensed = true))
            c.drawText(values[idx], cardCx, valY, makeTextPaint(valColor, sharedValSz, bold = true, condensed = true))

            c.restore()
        }
    }

    fun drawPhaseField(
        c: Canvas, area: RectF, state: LiveState, theme: Theme, textPx: Float,
        config: PhaseDisplayConfig = PhaseDisplayConfig(), thresholds: WarningThresholds = WarningThresholds(),
        spanish: Boolean = true,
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
        val topStrip = config.topStripMetrics.distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        val botStrip = config.bottomStripMetrics.distinct().take(BottomStripMetric.MAX_STRIP_METRICS)

        val stripRowH = max(62f, min(72f, totalH * 0.195f))
        val stripGap = 4f
        val topRowTop = area.top + 2f
        val topRowBottom = topRowTop + stripRowH
        val botRowBottom = area.bottom - 2f
        val botRowTop = botRowBottom - stripRowH
        val dialsTop = topRowBottom + stripGap + 2f
        val dialsBottom = botRowTop - stripGap - 2f
        val dialsRect = RectF(area.left, dialsTop, area.right, dialsBottom)

        if (topStrip.isNotEmpty()) {
            drawMetricCardsRow(c, RectF(area.left + padX, topRowTop, area.right - padX, topRowBottom), topStrip, state, config, thresholds, theme, spanish)
        }
        drawCrankPair(
            c = c,
            rect = dialsRect,
            ppLeft = nowSnap.ppLeft,
            pppLeft = nowSnap.pppLeft,
            ppRight = nowSnap.ppRight,
            pppRight = nowSnap.pppRight,
            theme = theme,
            textPx = textPx,
            angleDisplayMode = config.angleDisplayMode,
            ppLeftWarn = ppLeftWarn,
            pppLeftWarn = pppLeftWarn,
            ppRightWarn = ppRightWarn,
            pppRightWarn = pppRightWarn,
            style = config.dynamicCycleStyle,
            leftLabel = if (spanish) "I" else "L",
            rightLabel = if (spanish) "D" else "R",
        )
        drawActiveProfileBadge(c, dialsRect, config.activeRideProfile, theme, spanish)
        if (botStrip.isNotEmpty()) {
            drawMetricCardsRow(c, RectF(area.left + padX, botRowTop, area.right - padX, botRowBottom), botStrip, state, config, thresholds, theme, spanish)
        }
    }

    fun drawRotaryBlock(
        c: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        state: LiveState, config: PhaseDisplayConfig, thresholds: WarningThresholds,
        theme: Theme, textPx: Float, activePageIndex: Int? = null, spanish: Boolean = true,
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

        val (activePage, pageIdx) = resolveActivePageAtIndex(config, activePageIndex ?: config.manualPageIndex)
        val totalPages = pageCount(config)
        val sessionMuted = RideMuteSession.isSessionMuted()
        val soundState = resolvePageSoundState(activePage, thresholds, sessionMuted)
        val isMuted = soundState == AlertChannelSoundState.SOUND_OFF

        val w = right - left
        val h = bottom - top
        val radius = min(12f, max(7f, h * 0.08f))

        val cardAnyWarn = when (activePage) {
            PhasePageKind.FP -> ppLeftWarn || ppRightWarn
            PhasePageKind.PPP -> pppLeftWarn || pppRightWarn
            PhasePageKind.PCO -> pcoLeftWarn || pcoRightWarn
            PhasePageKind.BALANCE -> balWarn
            PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> false
        }
        val accent = when (activePage) {
            PhasePageKind.BALANCE -> theme.pcoNeg
            PhasePageKind.PCO -> theme.pcoNeg
            PhasePageKind.SMOOTHNESS, PhasePageKind.TORQUE_EFFICIENCY -> theme.pcoNeg
            PhasePageKind.FP -> theme.avgPhase
            PhasePageKind.PPP -> theme.avgPeak
        }

        drawCardSurface(c, left, top, right, bottom, radius, theme.surface, if (cardAnyWarn) theme.warning else accent, 1.8f, 250, 235, theme.surfaceDeep)

        val sideInset = max(10f, w * 0.035f)
        val gapCols = max(8f, w * 0.03f)
        val colW = max(32f, (w - sideInset * 2f - gapCols) * 0.5f)
        val leftCardLeft = left + sideInset
        val leftCardRight = leftCardLeft + colW
        val rightCardLeft = leftCardRight + gapCols
        val rightCardRight = rightCardLeft + colW
        val leftCx = (leftCardLeft + leftCardRight) * 0.5f
        val rightCx = (rightCardLeft + rightCardRight) * 0.5f

        val bannerH = 42f
        val bannerTop = top + 3f
        val footerBottom = bottom - 2f
        val footerTop = footerBottom - 16f
        val availBoxH = max(24f, footerTop - (bannerTop + bannerH + 4f))
        val compactBoxH = min(availBoxH, max(40f, availBoxH * 0.78f))
        val cardsTop = bannerTop + bannerH + 3f + max(0f, (availBoxH - compactBoxH) * 0.42f)
        val cardsBottom = cardsTop + compactBoxH

        val headerTitle = pageHeader(activePage, spanish)
        val bannerRect = RectF(left + sideInset, bannerTop, right - sideInset, bannerTop + bannerH)
        c.drawRoundRect(bannerRect, 9f, 9f, makeFillPaint(accent, alpha = 52))
        c.drawRoundRect(bannerRect, 9f, 9f, makeStrokePaint(accent, 1.8f, alpha = 210))

        val soundLabel = if (spanish) "SONIDO" else "AUDIO"
        val soundPaint = makeTextPaint(theme.text, 16.5f, bold = true, condensed = true, align = Paint.Align.RIGHT)
        val dotRadius = 8.5f
        val dotGap = 6.5f
        val badgeW = soundPaint.measureText(soundLabel) + dotGap + dotRadius * 2f + 10f
        val fittedSz = fitTextSize(26f, 17f, headerTitle, max(32f, bannerRect.width() - badgeW - 22f), bold = true, condensed = true)
        val tp = makeTextPaint(theme.text, fittedSz, bold = true, condensed = true, align = Paint.Align.LEFT)
        c.drawText(headerTitle, bannerRect.left + 12f, bannerRect.centerY() + fittedSz * 0.35f, tp)

        val dotCx = bannerRect.right - 10f - dotRadius
        val dotCy = bannerRect.centerY()
        val dotColor = when (soundState) {
            AlertChannelSoundState.SOUND_ON -> if (theme.night) Color.rgb(0, 255, 102) else Color.rgb(0, 200, 55)
            AlertChannelSoundState.SOUND_OFF -> if (theme.night) Color.rgb(255, 0, 55) else Color.rgb(225, 0, 35)
            AlertChannelSoundState.NO_RULE -> theme.grid
        }
        c.drawText(soundLabel, dotCx - dotRadius - dotGap, dotCy + soundPaint.textSize * 0.35f, soundPaint)
        c.drawCircle(dotCx, dotCy, dotRadius + 1.6f, makeFillPaint(if (theme.night) Color.WHITE else Color.BLACK, alpha = 235))
        c.drawCircle(dotCx, dotCy, dotRadius, makeFillPaint(dotColor, alpha = 255))

        val avgPrefix = if (spanish) "MED" else "AVG"
        when (activePage) {
            PhasePageKind.BALANCE -> {
                val lMain = balLeft?.let { "$it%" } ?: "—"
                val rMain = balRight?.let { "$it%" } ?: "—"
                val avgBalR = state.avg3?.balanceRightPct ?: state.avg10?.balanceRightPct
                val avgBalL = avgBalR?.let { 100 - it }
                val lSub = if (config.showSecBalance) (avgBalL?.let { "$avgPrefix: $it%" } ?: "$avgPrefix: —") else ""
                val rSub = if (config.showSecBalance) (avgBalR?.let { "$avgPrefix: $it%" } ?: "$avgPrefix: —") else ""
                drawDualColumnValues(c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW, cardsTop, cardsBottom, lMain, rMain, lSub, rSub, balWarn, balWarn, theme.quiet, theme)
            }
            PhasePageKind.PCO -> {
                val lMain = pcoDirectionalText(pcoL)
                val rMain = pcoDirectionalText(pcoR)
                val lSub = if (config.showSecPosition) (ride?.pcoLeft?.let { "$avgPrefix: ${pcoDirectionalText(it)}" } ?: "") else ""
                val rSub = if (config.showSecPosition) (ride?.pcoRight?.let { "$avgPrefix: ${pcoDirectionalText(it)}" } ?: "") else ""
                drawDualColumnValues(c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW, cardsTop, cardsBottom, lMain, rMain, lSub, rSub, pcoLeftWarn, pcoRightWarn, theme.quiet, theme, bottomReservePx = 20f)
                drawPcoBar(c, RectF(leftCardLeft, cardsTop, leftCardRight, cardsBottom), pcoL, true, pcoLeftWarn, theme)
                drawPcoBar(c, RectF(rightCardLeft, cardsTop, rightCardRight, cardsBottom), pcoR, false, pcoRightWarn, theme)
            }
            PhasePageKind.SMOOTHNESS -> {
                val lVal = nowSnap.smoothnessLeftPct ?: state.avg3?.smoothnessLeftPct ?: state.avg10?.smoothnessLeftPct
                val rVal = nowSnap.smoothnessRightPct ?: state.avg3?.smoothnessRightPct ?: state.avg10?.smoothnessRightPct
                val lMain = formatPct(lVal)
                val rMain = formatPct(rVal)
                val avgL = state.avg10?.smoothnessLeftPct ?: state.avg3?.smoothnessLeftPct ?: nowSnap.smoothnessLeftPct
                val avgR = state.avg10?.smoothnessRightPct ?: state.avg3?.smoothnessRightPct ?: nowSnap.smoothnessRightPct
                val lSub = if (config.showSecSmoothness) "$avgPrefix: ${formatPct(avgL)}" else ""
                val rSub = if (config.showSecSmoothness) "$avgPrefix: ${formatPct(avgR)}" else ""
                drawDualColumnValues(c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW, cardsTop, cardsBottom, lMain, rMain, lSub, rSub, false, false, theme.pcoNeg, theme)
            }
            PhasePageKind.TORQUE_EFFICIENCY -> {
                val lVal = nowSnap.torqueEfficiencyLeftPct ?: state.avg3?.torqueEfficiencyLeftPct ?: state.avg10?.torqueEfficiencyLeftPct
                val rVal = nowSnap.torqueEfficiencyRightPct ?: state.avg3?.torqueEfficiencyRightPct ?: state.avg10?.torqueEfficiencyLeftPct
                val lMain = formatPct(lVal)
                val rMain = formatPct(rVal)
                val avgL = state.avg10?.torqueEfficiencyLeftPct ?: state.avg3?.torqueEfficiencyLeftPct ?: nowSnap.torqueEfficiencyLeftPct
                val avgR = state.avg10?.torqueEfficiencyRightPct ?: state.avg3?.torqueEfficiencyRightPct ?: nowSnap.torqueEfficiencyRightPct
                val lSub = if (config.showSecTorqueEfficiency) "$avgPrefix: ${formatPct(avgL)}" else ""
                val rSub = if (config.showSecTorqueEfficiency) "$avgPrefix: ${formatPct(avgR)}" else ""
                drawDualColumnValues(c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW, cardsTop, cardsBottom, lMain, rMain, lSub, rSub, false, false, theme.pcoNeg, theme)
            }
            PhasePageKind.FP -> {
                val lMain = anglesText(nowSnap.ppLeft)
                val rMain = anglesText(nowSnap.ppRight)
                val arcPrefix = if (spanish) "ARCO" else "ARC"
                val (lSub, _) = arcSecondaryLines(nowSnap.ppLeft, ride?.ppLeft, config.fpSecondaryMode, arcPrefix, avgPrefix)
                val (rSub, _) = arcSecondaryLines(nowSnap.ppRight, ride?.ppRight, config.fpSecondaryMode, arcPrefix, avgPrefix)
                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW,
                    cardsTop, cardsBottom, lMain, rMain, lSub, rSub, ppLeftWarn, ppRightWarn,
                    theme.avgPhase, theme, sizeReferenceText = "355°–210°", maxMainCapPx = 38f,
                )
            }
            PhasePageKind.PPP -> {
                val lMain = anglesText(nowSnap.pppLeft)
                val rMain = anglesText(nowSnap.pppRight)
                val peakPrefix = if (spanish) "PICO" else "PEAK"
                val (lSub, _) = arcSecondaryLines(nowSnap.pppLeft, ride?.pppLeft, config.pppSecondaryMode, peakPrefix, avgPrefix)
                val (rSub, _) = arcSecondaryLines(nowSnap.pppRight, ride?.pppRight, config.pppSecondaryMode, peakPrefix, avgPrefix)
                drawDualColumnValues(
                    c, leftCardLeft, leftCardRight, rightCardLeft, rightCardRight, leftCx, rightCx, colW,
                    cardsTop, cardsBottom, lMain, rMain, lSub, rSub, pppLeftWarn, pppRightWarn,
                    theme.avgPeak, theme, sizeReferenceText = "355°–210°", maxMainCapPx = 38f,
                )
            }
        }

        val modeLabel = if (config.pageRotationMode == PageRotationMode.AUTO_LOOP) "AUTO" else "MANUAL"
        val pagLabel = if (spanish) "PAG" else "PAGE"
        val footerText = "$pagLabel ${pageIdx + 1}/$totalPages · $modeLabel"
        val footerPaint = makeTextPaint(if (isMuted) theme.warning else theme.quiet, 12.5f, bold = true, condensed = true)
        c.drawText(footerText, (left + right) * 0.5f, footerBottom - 1f, footerPaint)
    }

    private fun drawPcoBar(c: Canvas, boxRect: RectF, pcoMm: Double?, isLeft: Boolean, warn: Boolean, theme: Theme) {
        val barW = max(36f, boxRect.width() * 0.86f)
        val barH = max(11f, min(14f, boxRect.height() * 0.17f))
        val barCx = boxRect.centerX()
        val barCy = boxRect.bottom - barH * 0.5f - 5f
        val barRect = RectF(barCx - barW * 0.5f, barCy - barH * 0.5f, barCx + barW * 0.5f, barCy + barH * 0.5f)
        c.drawRoundRect(barRect, barH * 0.45f, barH * 0.45f, makeFillPaint(theme.surface))
        c.drawRoundRect(barRect, barH * 0.45f, barH * 0.45f, makeStrokePaint(theme.grid, 1.4f))
        c.drawLine(barCx, barRect.top + 1.5f, barCx, barRect.bottom - 1.5f, makeStrokePaint(theme.text, 1.4f, dashed = true, alpha = 170))
        if (pcoMm != null && pcoMm.isFinite()) {
            val outward = if (isLeft) -1f else 1f
            val clamped = pcoMm.coerceIn(-PCO_RANGE_MM.toDouble(), PCO_RANGE_MM.toDouble())
            val offsetPx = outward * ((clamped / PCO_RANGE_MM.toDouble()) * (barW * 0.44f)).toFloat()
            val dotX = barCx + offsetPx
            val activeColor = if (warn) theme.warning else theme.pcoNeg
            c.drawCircle(dotX, barCy, max(4.8f, barH * 0.48f), makeFillPaint(activeColor))
            c.drawCircle(dotX, barCy, max(4.8f, barH * 0.48f), makeStrokePaint(Color.WHITE, 1.5f))
        }
    }

    private fun drawDualColumnValues(
        c: Canvas, leftCardLeft: Float, leftCardRight: Float, rightCardLeft: Float, rightCardRight: Float,
        leftCx: Float, rightCx: Float, colW: Float, topY: Float, bottomY: Float,
        leftMain: String, rightMain: String, leftSub: String, rightSub: String,
        leftWarn: Boolean, rightWarn: Boolean, subColor: Int, theme: Theme,
        bottomReservePx: Float = 0f,
        sizeReferenceText: String? = null,
        maxMainCapPx: Float = 54f,
    ) {
        val availH = max(22f, bottomY - topY)
        val maxW = max(24f, colW * 0.88f)
        val hasSub = leftSub.isNotEmpty() || rightSub.isNotEmpty()
        val cardR = min(9f, max(5f, availH * 0.12f))

        drawCardSurface(c, leftCardLeft, topY, leftCardRight, bottomY, cardR, if (leftWarn) theme.warningTint else theme.boxFill, if (leftWarn) theme.warning else theme.boxBorder, 1.8f, 252, 220)
        drawCardSurface(c, rightCardLeft, topY, rightCardRight, bottomY, cardR, if (rightWarn) theme.warningTint else theme.boxFill, if (rightWarn) theme.warning else theme.boxBorder, 1.8f, 252, 220)

        val innerTop = topY + 2f
        val innerBot = bottomY - 2f - bottomReservePx
        val innerH = max(16f, innerBot - innerTop)
        val subSz = if (hasSub) fitTextSize(min(innerH * 0.34f, 22f), 15f, maxOf(leftSub, rightSub), maxW, bold = true, condensed = true) else 0f
        val refText = listOfNotNull(leftMain, rightMain, sizeReferenceText).maxByOrNull { it.length } ?: "—"
        val desiredMain = if (hasSub) min(innerH * 0.54f, min(46f, maxMainCapPx)) else min(innerH * 0.64f, maxMainCapPx)
        val mainSz = fitTextSize(desiredMain, 20f, refText, maxW, bold = true, condensed = true)
        val pairGap = if (hasSub) max(2f, innerH * 0.04f) else 0f
        val blockTop = innerTop + max(0f, (innerH - (mainSz + pairGap + subSz)) * 0.5f)
        val mainY = blockTop + mainSz * 0.86f
        val subY = mainY + pairGap + subSz * 0.86f

        c.save()
        c.clipRect(leftCardLeft + 3f, topY + 2f, leftCardRight - 3f, bottomY - 2f)
        c.drawText(leftMain, leftCx, mainY, makeTextPaint(if (leftWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        if (hasSub && leftSub.isNotEmpty()) {
            c.drawText(leftSub, leftCx, subY, makeTextPaint(if (leftWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
        }
        c.restore()

        c.save()
        c.clipRect(rightCardLeft + 3f, topY + 2f, rightCardRight - 3f, bottomY - 2f)
        c.drawText(rightMain, rightCx, mainY, makeTextPaint(if (rightWarn) theme.warning else theme.text, mainSz, bold = true, condensed = true))
        if (hasSub && rightSub.isNotEmpty()) {
            c.drawText(rightSub, rightCx, subY, makeTextPaint(if (rightWarn) theme.warning else subColor, subSz, bold = true, condensed = true))
        }
        c.restore()
    }

    private fun drawSingleCrankSlot(
        c: Canvas, slotLeft: Float, slotTop: Float, slotW: Float, slotH: Float,
        cx: Float, cy: Float, r: Float, pp: Angles?, ppp: Angles?, label: String,
        theme: Theme, textPx: Float, angleDisplayMode: AngleDisplayMode,
        ppWarning: Boolean, pppWarning: Boolean, innerCustomText: String?,
        style: DynamicCycleStyle,
    ) {
        c.save()
        c.clipRect(slotLeft, slotTop, slotLeft + slotW, slotTop + slotH)
        drawCrank(c, cx, cy, r, pp, ppp, label, theme, textPx, angleDisplayMode, slotW * 0.94f, ppWarning, pppWarning, innerCustomText = innerCustomText, style = style)
        c.restore()
    }

    fun drawMessage(c: Canvas, rect: RectF, message: String, theme: Theme, textPx: Float, color: Int = theme.quiet) {
        val availW = rect.width() - 16f
        val availH = rect.height() - 12f
        if (availW <= 12f || availH <= 12f) return

        c.save()
        c.clipRect(rect.left + 4f, rect.top + 4f, rect.right - 4f, rect.bottom - 4f)

        val preferred = max(12f, min(rect.height() * 0.14f, textPx * 0.45f))
        val singleSize = fitTextSize(preferred, 11f, message, availW, bold = true, condensed = true)
        val pSingle = makeTextPaint(color, singleSize, bold = true, condensed = true)

        if (pSingle.measureText(message) <= availW) {
            c.drawText(message, rect.centerX(), rect.centerY() + singleSize * 0.35f, pSingle)
        } else {
            val words = message.split(" ")
            val mid = max(1, words.size / 2)
            val line1 = words.take(mid).joinToString(" ")
            val line2 = words.drop(mid).joinToString(" ")
            val lineSz = min(
                fitTextSize(preferred * 0.85f, 10f, line1, availW, bold = true, condensed = true),
                fitTextSize(preferred * 0.85f, 10f, line2, availW, bold = true, condensed = true),
            )
            val pLine = makeTextPaint(color, lineSz, bold = true, condensed = true)
            val gap = lineSz * 0.25f
            val totalH = lineSz * 2f + gap
            val y1 = rect.centerY() - totalH * 0.5f + lineSz * 0.85f
            val y2 = y1 + lineSz + gap
            c.drawText(line1, rect.centerX(), y1, pLine)
            c.drawText(line2, rect.centerX(), y2, pLine)
        }
        c.restore()
    }

    fun renderField(
        kind: FieldKind, state: LiveState, widthPx: Int, heightPx: Int, textPx: Float,
        night: Boolean, phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(), activePageIndex: Int? = null,
        spanish: Boolean = true,
    ): Bitmap {
        val w0 = max(40, widthPx)
        val h0 = max(30, heightPx)
        val s = min(1.0, sqrt(MAX_PIXELS.toDouble() / (w0.toDouble() * h0))).toFloat()
        val bmp = Bitmap.createBitmap(max(1, (w0 * s).toInt()), max(1, (h0 * s).toInt()), Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        val theme = Theme(night)
        c.drawColor(theme.background)
        c.scale(s, s)
        drawFieldContent(c, kind, state, w0.toFloat(), h0.toFloat(), textPx, theme, phaseConfig, thresholds, activePageIndex, spanish)
        return bmp
    }

    fun drawFieldContent(
        c: Canvas, kind: FieldKind, state: LiveState, w: Float, h: Float, textPx: Float,
        theme: Theme, phaseConfig: PhaseDisplayConfig = PhaseDisplayConfig(),
        thresholds: WarningThresholds = WarningThresholds(), activePageIndex: Int? = null,
        spanish: Boolean = true,
    ) {
        val area = RectF(0f, 0f, w, h)
        val msg = statusMessage(state.status, spanish)
        if (msg != null) {
            drawMessage(c, area, msg, theme, textPx, if (state.status == AntLinkStatus.NO_CHANNEL) theme.warning else theme.quiet)
            return
        }
        when (kind) {
            FieldKind.PHASE, FieldKind.FULL -> drawPhaseField(c, area, state, theme, textPx, phaseConfig, thresholds, spanish)
            FieldKind.ROTARY -> {
                val padX = max(6f, w * 0.02f)
                drawRotaryBlock(c, area.left + padX, area.top + 2f, area.right - padX, area.bottom - max(4f, h * 0.02f), state, phaseConfig, thresholds, theme, textPx, activePageIndex, spanish)
            }
            FieldKind.PCO -> drawRotaryBlock(c, area.left + 6f, area.top + 2f, area.right - 6f, area.bottom - 4f, state, phaseConfig.copy(manualPageIndex = phaseConfig.dynamicFieldOrder.indexOf(DynamicFieldId.PCO).coerceAtLeast(0)), thresholds, theme, textPx, activePageIndex, spanish)
            FieldKind.POSITION -> drawRotaryBlock(c, area.left + 6f, area.top + 2f, area.right - 6f, area.bottom - 4f, state, phaseConfig, thresholds, theme, textPx, activePageIndex, spanish)
        }
    }

    const val PCO_RANGE_MM = 15f
}