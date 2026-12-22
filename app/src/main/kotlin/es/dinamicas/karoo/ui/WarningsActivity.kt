package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.WarningThresholds
import es.dinamicas.karoo.extension.DinamicasExtension
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.PlayBeepPattern
import kotlin.math.max
import kotlin.math.min

private enum class AlertGroup {
    PCO,
    PHASE_AND_PEAK,
    BALANCE,
    CADENCE,
    POWER,
    HR,
}

private enum class PhaseTab {
    FP,
    PPP,
}

private enum class SectionState {
    OFF,
    PARTIAL,
    COMPLETE,
}

/** Configuración unificada de umbrales, alertas visuales y alertas sonoras (autoguardado). */
class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedGroup: AlertGroup? = null
    private var activePhaseTab: PhaseTab = PhaseTab.FP
    private var soundsExpanded: Boolean = false
    private var karooService: KarooSystemService? = null
    private var karooConnected: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        expandedGroup = null
        scrollView = ScrollView(this)
        setContentView(buildScreenLayout(savedScrollY = 0))
        connectKarooBeepService()
    }

    override fun onDestroy() {
        runCatching { karooService?.disconnect() }
        karooService = null
        karooConnected = false
        super.onDestroy()
    }

    private fun connectKarooBeepService() {
        val svc = KarooSystemService(applicationContext)
        karooService = svc
        svc.connect { connected ->
            karooConnected = connected
        }
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        setContentView(buildScreenLayout(savedScrollY = currentY))
    }

    private fun nextTone(cur: AlertToneProfile): AlertToneProfile {
        val values = AlertToneProfile.entries
        return values[(cur.ordinal + 1) % values.size]
    }

    private fun playTonePreview(tone: AlertToneProfile) {
        if (tone == AlertToneProfile.OFF) return
        val pattern = DinamicasExtension.patternForTone(tone)
        val svc = karooService
        if (svc != null && karooConnected && pattern.isNotEmpty()) {
            runCatching { svc.dispatch(PlayBeepPattern(pattern)) }
        }
        DinamicasExtension.playToneGeneratorPreview(tone, "TEST")
    }

    private fun stateColor(state: SectionState): Int = when (state) {
        SectionState.COMPLETE -> if (isNight()) Color.rgb(0, 230, 118) else Color.rgb(0, 128, 118)
        SectionState.PARTIAL -> if (isNight()) Color.rgb(255, 196, 0) else Color.rgb(184, 112, 0)
        SectionState.OFF -> if (isNight()) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)
    }

    private fun stateBg(state: SectionState, isOpen: Boolean): Int {
        val night = isNight()
        return when (state) {
            SectionState.COMPLETE -> if (night) Color.rgb(12, 48, 32) else Color.rgb(212, 236, 224)
            SectionState.PARTIAL -> if (night) Color.rgb(54, 40, 12) else Color.rgb(248, 234, 198)
            SectionState.OFF -> if (isOpen) {
                if (night) Color.rgb(10, 34, 62) else Color.rgb(214, 228, 248)
            } else {
                if (night) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244)
            }
        }
    }

    private fun dayPrimaryAccent(): Int =
        if (isNight()) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)

    private fun inactiveCardBorder(): Int =
        if (isNight()) Color.rgb(64, 82, 110) else Color.rgb(92, 110, 134)

    private fun buildFoldButton(onClick: () -> Unit): TextView {
        val night = isNight()
        val stroke = if (night) Color.rgb(186, 200, 220) else Color.rgb(62, 76, 96)
        val fill = if (night) Color.rgb(32, 40, 52) else Color.rgb(212, 220, 232)
        val textColor = if (night) Color.rgb(238, 243, 250) else Color.rgb(20, 28, 40)
        return TextView(this).apply {
            text = "Listo / Plegar"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dpi(44)
            alpha = 1f
            setTextColor(textColor)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(fill)
                setStroke(max(2, dpi(2)), stroke)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildScreenLayout(savedScrollY: Int): LinearLayout {
        val theme = uiTheme()
        val t = prefs.warningThresholds()
        val root = vertical()
        val labelColor = theme.text

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("ALERTAS"))
            addFull(introText("Guardado automático al cambiar. Verde = umbral + sonido; ámbar = solo uno."))
        }
        root.addCard(headerCard)

        // 1. PCO
        val pcoThresholdSet = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
        val pcoSoundSet = t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
        val pcoState = when {
            pcoThresholdSet && pcoSoundSet -> SectionState.COMPLETE
            pcoThresholdSet || pcoSoundSet -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val pcoSummary = if (pcoState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm · ${if (pcoSoundSet) t.beepPcoTone.label else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.PCO,
            title = "PCO (mm)",
            state = pcoState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnPcoEnabled = checked
                if (checked) expandedGroup = AlertGroup.PCO
                refreshKeepingScroll()
            },
            summary = pcoSummary,
        ) { box ->
            box.addFull(introText("Desplazamiento lateral del apoyo respecto al centro del pedal."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.PCO, t), heightPx = dpi(50))
            box.addFull(thresholdTitle(if (t.pcoLeftMaxMm == 0) "Izq: 0 mm (Off)" else "Izq: > ±${t.pcoLeftMaxMm} mm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoLeftMaxMm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(if (t.pcoRightMaxMm == 0) "Der: 0 mm (Off)" else "Der: > ±${t.pcoRightMaxMm} mm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoRightMaxMm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(alertToggleButton(if (t.beepPcoEnabled) "Pitido: ON" else "Pitido: OFF", t.beepPcoEnabled) {
                prefs.beepPcoEnabled = !t.beepPcoEnabled
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepPcoTone.label}", t.beepPcoEnabled) {
                prefs.beepPcoTone = nextTone(t.beepPcoTone)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepPcoTone))
        }

        // 2. Bloque unificado: Fase de potencia (FP) y Pico de potencia (PPP)
        val fpArcSet = t.arcsEnabled && (t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0)
        val fpEdgeSet = t.arcsEnabled && (t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0)
        val fpImbSet = t.phaseImbalanceEnabled && (t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0)
        val fpThresholdSet = fpArcSet || fpEdgeSet || fpImbSet

        val pppArcSet = t.arcsEnabled && (t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0)
        val pppEdgeSet = t.arcsEnabled && (t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0)
        val pppImbSet = t.phaseImbalanceEnabled && (t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0)
        val pppThresholdSet = pppArcSet || pppEdgeSet || pppImbSet

        val anyPhaseThreshold = fpThresholdSet || pppThresholdSet
        val anyPhaseSound = (t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF ||
            (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
        val phaseState = when {
            anyPhaseThreshold && anyPhaseSound -> SectionState.COMPLETE
            anyPhaseThreshold || anyPhaseSound -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val phaseSummary = if (phaseState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "FP ${t.ppLeftTolerancePct}/${t.ppRightTolerancePct}% · PPP ${t.pppLeftTolerancePct}/${t.pppRightTolerancePct}% · ${if (anyPhaseSound) "Sonido ON" else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.PHASE_AND_PEAK,
            title = "Fase y pico (FP / PPP)",
            state = phaseState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnArcsEnabled = checked
                prefs.warnPhaseImbalanceEnabled = checked
                if (checked) expandedGroup = AlertGroup.PHASE_AND_PEAK
                refreshKeepingScroll()
            },
            summary = phaseSummary,
        ) { box ->
            box.addFull(introText("Configura por separado arco, inicio/fin y descompensación I/D."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.PHASE_AND_PEAK, t), heightPx = dpi(50))

            // Pestañas internas FP / PPP
            val tabsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val gap = dpi(6)
                addView(
                    modernButton(
                        text = "FP (Fase)",
                        selected = activePhaseTab == PhaseTab.FP,
                        accent = stateColor(if (fpThresholdSet) SectionState.COMPLETE else SectionState.OFF),
                        onClick = { activePhaseTab = PhaseTab.FP; refreshKeepingScroll() },
                    ).apply { minHeight = dpi(42) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = gap },
                )
                addView(
                    modernButton(
                        text = "PPP (Pico)",
                        selected = activePhaseTab == PhaseTab.PPP,
                        accent = stateColor(if (pppThresholdSet) SectionState.COMPLETE else SectionState.OFF),
                        onClick = { activePhaseTab = PhaseTab.PPP; refreshKeepingScroll() },
                    ).apply { minHeight = dpi(42) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = gap },
                )
            }
            box.addFull(tabsRow)

            if (activePhaseTab == PhaseTab.FP) {
                box.addFull(introText("Cuándo empujas y sueltas; separa arco, inicio/fin y Δ I/D."))

                box.addFull(sectionSubtitle("1. Arco FP (por pierna)"))
                box.addFull(thresholdTitle(formatArcLine("Arco FP", "Izq", t.ppLeftTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpLeftTolerancePct = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatArcLine("Arco FP", "Der", t.ppRightTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpRightTolerancePct = 0; refreshKeepingScroll() },
                    ),
                )

                box.addFull(sectionSubtitle("2. Inicio y fin FP (margen °)"))
                box.addFull(thresholdTitle(formatDiffLine("Inicio FP", t.ppStartMaxOffsetDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpStartMaxOffsetDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Fin FP", t.ppEndMaxOffsetDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpEndMaxOffsetDeg = 0; refreshKeepingScroll() },
                    ),
                )

                box.addFull(sectionSubtitle("3. Descompensación FP (Δ I/D)"))
                box.addFull(thresholdTitle(formatDiffLine("Δ inicio FP", t.ppStartMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpStartMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Δ fin FP", t.ppEndMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpEndMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Δ arco FP", t.ppArcMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPpArcMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
            } else {
                box.addFull(introText("Tramo de máxima fuerza; separa arco, inicio/fin y Δ I/D."))

                box.addFull(sectionSubtitle("1. Arco PPP (por pierna)"))
                box.addFull(thresholdTitle(formatArcLine("Arco PPP", "Izq", t.pppLeftTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppLeftTolerancePct = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatArcLine("Arco PPP", "Der", t.pppRightTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppRightTolerancePct = 0; refreshKeepingScroll() },
                    ),
                )

                box.addFull(sectionSubtitle("2. Inicio y fin PPP (margen °)"))
                box.addFull(thresholdTitle(formatDiffLine("Inicio PPP", t.pppStartMaxOffsetDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppStartMaxOffsetDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Fin PPP", t.pppEndMaxOffsetDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppEndMaxOffsetDeg = 0; refreshKeepingScroll() },
                    ),
                )

                box.addFull(sectionSubtitle("3. Descompensación PPP (Δ I/D)"))
                box.addFull(thresholdTitle(formatDiffLine("Δ inicio PPP", t.pppStartMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppStartMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Δ fin PPP", t.pppEndMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppEndMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
                box.addFull(thresholdTitle(formatDiffLine("Δ arco PPP", t.pppArcMaxDiffDeg)))
                box.addFull(
                    thresholdControls(
                        onMinus = { prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg - 5).coerceAtLeast(0); refreshKeepingScroll() },
                        onPlus = { prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg + 5).coerceAtMost(90); refreshKeepingScroll() },
                        onResetZero = { prefs.warnPppArcMaxDiffDeg = 0; refreshKeepingScroll() },
                    ),
                )
            }

            // Sub-bloque plegable de sonidos
            val soundsBtn = modernButton(
                text = if (soundsExpanded) "▼ Sonidos y tonos (plegar)" else "▶ Sonidos y tonos",
                selected = anyPhaseSound,
                accent = stateColor(if (anyPhaseSound) SectionState.COMPLETE else SectionState.OFF),
                onClick = { soundsExpanded = !soundsExpanded; refreshKeepingScroll() },
            ).apply { minHeight = dpi(44) }
            val lpBtn = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(10) }
            box.addView(soundsBtn, lpBtn)

            if (soundsExpanded) {
                box.addFull(alertToggleButton(if (t.beepArcPpEnabled) "Pitido FP: ON" else "Pitido FP: OFF", t.beepArcPpEnabled) {
                    prefs.beepArcPpEnabled = !t.beepArcPpEnabled
                    refreshKeepingScroll()
                })
                box.addFull(alertToggleButton(if (t.beepArcPppEnabled) "Pitido PPP: ON" else "Pitido PPP: OFF", t.beepArcPppEnabled) {
                    prefs.beepArcPppEnabled = !t.beepArcPppEnabled
                    refreshKeepingScroll()
                })
                box.addFull(toneSelectorButton("Tono FP/PPP: ${t.beepArcTone.label}", t.beepArcPpEnabled || t.beepArcPppEnabled) {
                    prefs.beepArcTone = nextTone(t.beepArcTone)
                    refreshKeepingScroll()
                })
                box.addFull(testToneButton(t.beepArcTone))
                box.addFull(alertToggleButton(if (t.beepPhaseImbalanceEnabled) "Pitido Δ I/D: ON" else "Pitido Δ I/D: OFF", t.beepPhaseImbalanceEnabled) {
                    prefs.beepPhaseImbalanceEnabled = !t.beepPhaseImbalanceEnabled
                    refreshKeepingScroll()
                })
                box.addFull(toneSelectorButton("Tono Δ I/D: ${t.beepPhaseImbalanceTone.label}", t.beepPhaseImbalanceEnabled) {
                    prefs.beepPhaseImbalanceTone = nextTone(t.beepPhaseImbalanceTone)
                    refreshKeepingScroll()
                })
                box.addFull(testToneButton(t.beepPhaseImbalanceTone))
            }
        }

        // 3. Balance
        val balThresholdSet = t.balanceEnabled && t.balanceMaxImbalancePct > 0
        val balSoundSet = t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
        val balState = when {
            balThresholdSet && balSoundSet -> SectionState.COMPLETE
            balThresholdSet || balSoundSet -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val balanceSummary = if (balState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "> ${t.balanceMaxImbalancePct}% · ${if (balSoundSet) t.beepBalanceTone.label else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.BALANCE,
            title = "Balance I/D",
            state = balState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnBalanceEnabled = checked
                if (checked) expandedGroup = AlertGroup.BALANCE
                refreshKeepingScroll()
            },
            summary = balanceSummary,
        ) { box ->
            box.addFull(introText("Reparto I/D de potencia; usa media corta para evitar picos."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.BALANCE, t), heightPx = dpi(50))
            box.addFull(thresholdTitle(if (t.balanceMaxImbalancePct == 0) "Desvío: 0 % (Off)" else "Desvío: > ${t.balanceMaxImbalancePct} %"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); refreshKeepingScroll() },
                    onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(alertToggleButton(if (t.beepBalanceEnabled) "Pitido: ON" else "Pitido: OFF", t.beepBalanceEnabled) {
                prefs.beepBalanceEnabled = !t.beepBalanceEnabled
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepBalanceTone.label}", t.beepBalanceEnabled) {
                prefs.beepBalanceTone = nextTone(t.beepBalanceTone)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepBalanceTone))
        }

        // 4. Cadencia
        val cadThresholdSet = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
        val cadSoundSet = t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
        val cadState = when {
            cadThresholdSet && cadSoundSet -> SectionState.COMPLETE
            cadThresholdSet || cadSoundSet -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val cadenceSummary = if (cadState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm · ${if (cadSoundSet) t.beepCadenceTone.label else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.CADENCE,
            title = "Cadencia (rpm)",
            state = cadState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnCadenceEnabled = checked
                if (checked) expandedGroup = AlertGroup.CADENCE
                refreshKeepingScroll()
            },
            summary = cadenceSummary,
        ) { box ->
            box.addFull(introText("Límites de cadencia mínima y máxima durante la ruta."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.CADENCE, t), heightPx = dpi(50))
            box.addFull(thresholdTitle(if (t.cadenceMinRpm == 0) "Mínima: Off" else "Mínima: < ${t.cadenceMinRpm} rpm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMinRpm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(if (t.cadenceMaxRpm == 0) "Máxima: Off" else "Máxima: > ${t.cadenceMaxRpm} rpm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMaxRpm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(alertToggleButton(if (t.beepCadenceEnabled) "Pitido: ON" else "Pitido: OFF", t.beepCadenceEnabled) {
                prefs.beepCadenceEnabled = !t.beepCadenceEnabled
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepCadenceTone.label}", t.beepCadenceEnabled) {
                prefs.beepCadenceTone = nextTone(t.beepCadenceTone)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepCadenceTone))
        }

        // 5. Potencia (W)
        val pwrThresholdSet = t.powerAlertEnabled
        val pwrSoundSet = t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
        val pwrState = when {
            pwrThresholdSet && pwrSoundSet -> SectionState.COMPLETE
            pwrThresholdSet || pwrSoundSet -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val powerSummary = if (pwrState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "Máx. ${t.powerMaxWatts} W · ${if (pwrSoundSet) t.beepPowerTone.label else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.POWER,
            title = "Potencia (W)",
            state = pwrState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.powerAlertEnabled = checked
                if (checked) expandedGroup = AlertGroup.POWER
                refreshKeepingScroll()
            },
            summary = powerSummary,
        ) { box ->
            box.addFull(introText("Aviso al superar el tope de vatios de la sesión."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.POWER, t), heightPx = dpi(50))
            box.addFull(thresholdTitle("Máximo: ${t.powerMaxWatts} W"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.powerMaxWatts = (prefs.powerMaxWatts - 5).coerceIn(50, 1500); refreshKeepingScroll() },
                    onPlus = { prefs.powerMaxWatts = (prefs.powerMaxWatts + 5).coerceIn(50, 1500); refreshKeepingScroll() },
                    onResetZero = { prefs.powerMaxWatts = 50; refreshKeepingScroll() },
                ),
            )
            box.addFull(alertToggleButton(if (t.beepPowerEnabled) "Pitido: ON" else "Pitido: OFF", t.beepPowerEnabled) {
                prefs.beepPowerEnabled = !t.beepPowerEnabled
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepPowerTone.label}", t.beepPowerEnabled) {
                prefs.beepPowerTone = nextTone(t.beepPowerTone)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepPowerTone))
        }

        // 6. Frecuencia cardíaca (ppm)
        val hrThresholdSet = t.hrAlertEnabled
        val hrSoundSet = t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
        val hrState = when {
            hrThresholdSet && hrSoundSet -> SectionState.COMPLETE
            hrThresholdSet || hrSoundSet -> SectionState.PARTIAL
            else -> SectionState.OFF
        }
        val hrSummary = if (hrState == SectionState.OFF) {
            "Sin configurar"
        } else {
            "Máx. ${t.hrMaxBpm} ppm · ${if (hrSoundSet) t.beepHrTone.label else "Sin pitido"}"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.HR,
            title = "FC (ppm)",
            state = hrState,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.hrAlertEnabled = checked
                if (checked) expandedGroup = AlertGroup.HR
                refreshKeepingScroll()
            },
            summary = hrSummary,
        ) { box ->
            box.addFull(introText("Aviso al superar el límite de pulsaciones."))
            box.addFull(AlertRangePreviewView(this, AlertGroup.HR, t), heightPx = dpi(50))
            box.addFull(thresholdTitle("Máximo: ${t.hrMaxBpm} ppm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.hrMaxBpm = (prefs.hrMaxBpm - 1).coerceIn(80, 230); refreshKeepingScroll() },
                    onPlus = { prefs.hrMaxBpm = (prefs.hrMaxBpm + 1).coerceIn(80, 230); refreshKeepingScroll() },
                    onResetZero = { prefs.hrMaxBpm = 80; refreshKeepingScroll() },
                ),
            )
            box.addFull(alertToggleButton(if (t.beepHrEnabled) "Pitido: ON" else "Pitido: OFF", t.beepHrEnabled) {
                prefs.beepHrEnabled = !t.beepHrEnabled
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepHrTone.label}", t.beepHrEnabled) {
                prefs.beepHrTone = nextTone(t.beepHrTone)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepHrTone))
        }

        scrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.background)
            addView(root)
        }
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.background)
            addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
        }
    }

    private fun introText(text: String): TextView = bodyText(text).apply {
        textSize = 12f
        alpha = 0.88f
        setPadding(0, dpi(2), 0, dpi(6))
    }

    private fun sectionSubtitle(text: String): TextView = bodyText(text).apply {
        textSize = 13.5f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dpi(10), 0, dpi(2))
    }

    private fun addGroupBlock(
        root: LinearLayout,
        group: AlertGroup,
        title: String,
        state: SectionState,
        textColor: Int,
        onCheckedChange: (Boolean) -> Unit,
        summary: String,
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedGroup == group
        val accent = stateColor(state)
        val groupCard = cardContainer(accentBorder = isOpen || state != SectionState.OFF).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(stateBg(state, isOpen))
                setStroke(
                    if (isOpen || state != SectionState.OFF) max(2, dpi(2)) else max(1, dpi(1)),
                    if (isOpen || state != SectionState.OFF) accent else inactiveCardBorder(),
                )
            }
        }

        val cb = styledCheckBox(
            label = title,
            initial = state != SectionState.OFF,
            textColor = if (state != SectionState.OFF) accent else textColor,
            onChanged = onCheckedChange,
        )
        groupCard.addFull(cb)

        val detailBtn = modernButton(
            text = summary,
            selected = isOpen || state != SectionState.OFF,
            accent = accent,
        ) {
            expandedGroup = if (expandedGroup == group) null else group
            refreshKeepingScroll()
        }.apply {
            textSize = 13f
            maxLines = 2
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(42)
            setPadding(dpi(10), dpi(6), dpi(10), dpi(6))
        }
        groupCard.addFull(detailBtn)

        if (isOpen) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(2), dpi(6), dpi(2), dpi(4))
            }
            buildContent(content)
            val foldBtn = buildFoldButton {
                expandedGroup = null
                refreshKeepingScroll()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(10) }
            content.addView(foldBtn, lp)
            groupCard.addFull(content)
        }

        root.addCard(groupCard)
    }

    private fun thresholdTitle(text: String): TextView = bodyText(text).apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dpi(8), 0, dpi(4))
    }

    private fun alertToggleButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(
            text = label,
            selected = active,
            accent = stateColor(if (active) SectionState.COMPLETE else SectionState.OFF),
            onClick = onClick,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.CENTER
            minHeight = dpi(46)
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
        }

    private fun toneSelectorButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(
            text = if (active) label else "$label (Pitido OFF)",
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = onClick,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.CENTER
            minHeight = dpi(48)
            alpha = if (active) 1.0f else 0.78f
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(6) }
            layoutParams = lp
        }

    private fun testToneButton(tone: AlertToneProfile): Button =
        modernButton(
            text = if (tone == AlertToneProfile.OFF) "Probar tono (Sin tono)" else "▶ Probar tono",
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = { playTonePreview(tone) },
        ).apply {
            textSize = 13.5f
            maxLines = 1
            gravity = Gravity.CENTER
            minHeight = dpi(42)
            isEnabled = tone != AlertToneProfile.OFF
            alpha = if (tone != AlertToneProfile.OFF) 1.0f else 0.55f
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(6) }
            layoutParams = lp
        }

    private fun equalStepButton(label: String, onClick: () -> Unit): Button =
        modernButton(
            text = label,
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = onClick,
        ).apply {
            minWidth = 0
            minimumWidth = 0
            textSize = 14.5f
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
        }

    private fun thresholdControls(
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        onResetZero: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val gap = dpi(4)
        val btnH = dpi(42)
        addView(equalStepButton("−", onMinus), LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        addView(equalStepButton("+", onPlus), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap })
        addView(equalStepButton("0 (Off)", onResetZero), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap })
    }

    private fun formatArcLine(title: String, side: String, pct: Int, minDeg: Double, maxDeg: Double): String {
        if (pct == 0) return "$title $side: 0 % (Off)"
        val factor = pct / 100.0
        val low = (minDeg * (1.0 - factor)).toInt()
        val high = (maxDeg * (1.0 + factor)).toInt()
        return "$title $side: ±$pct % (${low}°–${high}°)"
    }

    private fun formatDiffLine(label: String, deg: Int): String =
        if (deg == 0) "$label: 0° (Off)" else "$label: Δ > ${deg}°"

    private inner class AlertRangePreviewView(
        context: Context,
        private val group: AlertGroup,
        private val t: WarningThresholds,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 8f || h <= 8f) return
            val theme = uiTheme()

            rect.set(0f, 0f, w, h)
            fill.color = theme.background
            canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
            stroke.color = inactiveCardBorder()
            stroke.strokeWidth = dp(1.5f)
            canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)

            val barRect = RectF(dp(12f), h * 0.56f, w - dp(12f), h * 0.78f)
            fill.color = theme.surface
            canvas.drawRoundRect(barRect, dp(4f), dp(4f), fill)

            val frac = when (group) {
                AlertGroup.PCO -> max(t.pcoLeftMaxMm, t.pcoRightMaxMm).coerceIn(0, 20) / 20f
                AlertGroup.PHASE_AND_PEAK -> maxOf(
                    t.ppLeftTolerancePct,
                    t.ppRightTolerancePct,
                    t.pppLeftTolerancePct,
                    t.pppRightTolerancePct,
                    t.ppStartMaxOffsetDeg,
                    t.ppEndMaxOffsetDeg,
                    t.pppStartMaxOffsetDeg,
                    t.pppEndMaxOffsetDeg,
                    t.ppStartMaxDiffDeg,
                    t.ppEndMaxDiffDeg,
                    t.ppArcMaxDiffDeg,
                    t.pppStartMaxDiffDeg,
                    t.pppEndMaxDiffDeg,
                    t.pppArcMaxDiffDeg,
                ).coerceIn(0, 100) / 100f
                AlertGroup.BALANCE -> t.balanceMaxImbalancePct.coerceIn(0, 25) / 25f
                AlertGroup.CADENCE -> (t.cadenceMaxRpm - t.cadenceMinRpm).coerceIn(0, 120) / 120f
                AlertGroup.POWER -> (t.powerMaxWatts.coerceIn(50, 1500) - 50) / 1450f
                AlertGroup.HR -> (t.hrMaxBpm.coerceIn(80, 230) - 80) / 150f
            }

            if (frac > 0f) {
                val safeRect = RectF(barRect.left, barRect.top, barRect.left + barRect.width() * min(1f, frac), barRect.bottom)
                fill.color = stateColor(SectionState.COMPLETE)
                canvas.drawRoundRect(safeRect, dp(4f), dp(4f), fill)
            }

            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(11f)
            text.color = theme.text
            text.textAlign = Paint.Align.LEFT
            val summary = when (group) {
                AlertGroup.PCO -> "Seguro: ±${t.pcoLeftMaxMm} / ±${t.pcoRightMaxMm} mm"
                AlertGroup.PHASE_AND_PEAK -> "FP ±${t.ppLeftTolerancePct}/${t.ppRightTolerancePct}% · Δ ${t.ppStartMaxDiffDeg}/${t.ppEndMaxDiffDeg}° · PPP Δ ${t.pppStartMaxDiffDeg}/${t.pppEndMaxDiffDeg}°"
                AlertGroup.BALANCE -> "Desvío máx.: ${t.balanceMaxImbalancePct}%"
                AlertGroup.CADENCE -> "Rango: ${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm"
                AlertGroup.POWER -> "Límite: ${t.powerMaxWatts} W"
                AlertGroup.HR -> "Límite: ${t.hrMaxBpm} ppm"
            }
            canvas.drawText(summary, dp(12f), h * 0.36f, text)
        }
    }
}