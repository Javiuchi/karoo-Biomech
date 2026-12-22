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
import android.text.TextUtils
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

private enum class AlertScreen {
    ROOT,
    PCO,
    PHASE_HUB,
    PHASE_SOUNDS,
    FP_HUB,
    FP_ARC,
    FP_EDGES,
    FP_DIFF,
    PPP_HUB,
    PPP_ARC,
    PPP_EDGES,
    PPP_DIFF,
    BALANCE,
    CADENCE,
    POWER,
    HR,
}

private enum class SectionState {
    OFF,
    PARTIAL,
    COMPLETE,
}

class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private var currentScreen: AlertScreen = AlertScreen.ROOT
    private var karooService: KarooSystemService? = null
    private var karooConnected: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        renderScreen()
        connectKarooBeepService()
    }

    override fun onDestroy() {
        runCatching { karooService?.disconnect() }
        karooService = null
        karooConnected = false
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val parent = parentScreen(currentScreen)
        if (parent != null) {
            currentScreen = parent
            renderScreen()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun parentScreen(screen: AlertScreen): AlertScreen? = when (screen) {
        AlertScreen.ROOT -> null
        AlertScreen.PCO,
        AlertScreen.PHASE_HUB,
        AlertScreen.BALANCE,
        AlertScreen.CADENCE,
        AlertScreen.POWER,
        AlertScreen.HR,
        -> AlertScreen.ROOT
        AlertScreen.PHASE_SOUNDS, AlertScreen.FP_HUB, AlertScreen.PPP_HUB -> AlertScreen.PHASE_HUB
        AlertScreen.FP_ARC, AlertScreen.FP_EDGES, AlertScreen.FP_DIFF -> AlertScreen.FP_HUB
        AlertScreen.PPP_ARC, AlertScreen.PPP_EDGES, AlertScreen.PPP_DIFF -> AlertScreen.PPP_HUB
    }

    private fun navigate(to: AlertScreen) {
        currentScreen = to
        renderScreen()
    }

    private fun renderScreen() {
        val theme = uiTheme()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.background)
            addView(buildScreenContent())
        }
        setContentView(scroll)
    }

    private fun connectKarooBeepService() {
        val svc = KarooSystemService(applicationContext)
        karooService = svc
        svc.connect { connected -> karooConnected = connected }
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

    private fun stateBg(state: SectionState): Int {
        val night = isNight()
        return when (state) {
            SectionState.COMPLETE -> if (night) Color.rgb(12, 48, 32) else Color.rgb(212, 236, 224)
            SectionState.PARTIAL -> if (night) Color.rgb(54, 40, 12) else Color.rgb(248, 234, 198)
            SectionState.OFF -> if (night) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244)
        }
    }

    private fun dayPrimaryAccent(): Int =
        if (isNight()) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)

    private fun inactiveCardBorder(): Int =
        if (isNight()) Color.rgb(64, 82, 110) else Color.rgb(92, 110, 134)

    private fun buildScreenContent(): LinearLayout {
        val theme = uiTheme()
        val t = prefs.warningThresholds()
        val root = vertical().apply { setPadding(dpi(10), dpi(6), dpi(10), dpi(10)) }
        val labelColor = theme.text

        when (currentScreen) {
            AlertScreen.ROOT -> buildRootMenu(root, t, labelColor)
            AlertScreen.PCO -> buildPcoScreen(root, t)
            AlertScreen.PHASE_HUB -> buildPhaseHubScreen(root, t)
            AlertScreen.PHASE_SOUNDS -> buildPhaseSoundsScreen(root, t)
            AlertScreen.FP_HUB -> buildSubHubScreen(
                root = root,
                title = "Fase de potencia (FP)",
                desc = "Tramo de empuje en el giro",
                arcSummary = "Izq ±${t.ppLeftTolerancePct}% · Der ±${t.ppRightTolerancePct}%",
                edgesSummary = "Inicio ${t.ppStartMaxOffsetDeg}° · Fin ${t.ppEndMaxOffsetDeg}°",
                diffSummary = "Inicio ${t.ppStartMaxDiffDeg}° · Fin ${t.ppEndMaxDiffDeg}° · Arco ${t.ppArcMaxDiffDeg}°",
                arcActive = prefs.warnArcsEnabled && (t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0),
                edgesActive = prefs.warnArcsEnabled && (t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0),
                diffActive = prefs.warnPhaseImbalanceEnabled && (t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0),
                onArc = { navigate(AlertScreen.FP_ARC) },
                onEdges = { navigate(AlertScreen.FP_EDGES) },
                onDiff = { navigate(AlertScreen.FP_DIFF) },
            )
            AlertScreen.FP_ARC -> buildFpArcScreen(root, t)
            AlertScreen.FP_EDGES -> buildFpEdgesScreen(root, t)
            AlertScreen.FP_DIFF -> buildFpDiffScreen(root, t)
            AlertScreen.PPP_HUB -> buildSubHubScreen(
                root = root,
                title = "Pico de potencia (PPP)",
                desc = "Núcleo de máxima fuerza",
                arcSummary = "Izq ±${t.pppLeftTolerancePct}% · Der ±${t.pppRightTolerancePct}%",
                edgesSummary = "Inicio ${t.pppStartMaxOffsetDeg}° · Fin ${t.pppEndMaxOffsetDeg}°",
                diffSummary = "Inicio ${t.pppStartMaxDiffDeg}° · Fin ${t.pppEndMaxDiffDeg}° · Arco ${t.pppArcMaxDiffDeg}°",
                arcActive = prefs.warnArcsEnabled && (t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0),
                edgesActive = prefs.warnArcsEnabled && (t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0),
                diffActive = prefs.warnPhaseImbalanceEnabled && (t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0),
                onArc = { navigate(AlertScreen.PPP_ARC) },
                onEdges = { navigate(AlertScreen.PPP_EDGES) },
                onDiff = { navigate(AlertScreen.PPP_DIFF) },
            )
            AlertScreen.PPP_ARC -> buildPppArcScreen(root, t)
            AlertScreen.PPP_EDGES -> buildPppEdgesScreen(root, t)
            AlertScreen.PPP_DIFF -> buildPppDiffScreen(root, t)
            AlertScreen.BALANCE -> buildBalanceScreen(root, t)
            AlertScreen.CADENCE -> buildCadenceScreen(root, t)
            AlertScreen.POWER -> buildPowerScreen(root, t)
            AlertScreen.HR -> buildHrScreen(root, t)
        }
        return root
    }

    private fun addHeader(root: LinearLayout, title: String, line1: String, line2: String? = null, showBack: Boolean) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            if (showBack) {
                addFull(
                    modernButton("← Volver", false, dayPrimaryAccent()) { onBackPressed() }.apply {
                        textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        minimumHeight = 0; setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
                    },
                    heightPx = dpi(32),
                )
            }
            addFull(titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(hintText(line1))
            if (line2 != null) addFull(hintText(line2))
        }, bottomMarginDp = 4)
    }

    private fun buildRootMenu(root: LinearLayout, t: WarningThresholds, labelColor: Int) {
        addHeader(
            root = root,
            title = "ALERTAS",
            line1 = "Avisos al salir de rango o desfase",
            line2 = "Guardado al instante",
            showBack = false,
        )

        val pcoTh = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
        val pcoSd = t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
        addMenuCard(
            root = root,
            title = "PCO (mm)",
            desc = "Apoyo lateral en el pedal",
            selection = if (pcoTh || pcoSd) "±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm · ${if (pcoSd) t.beepPcoTone.label else "Sin pitido"}" else "Sin configurar",
            state = sectionState(pcoTh, pcoSd),
            checked = t.pcoEnabled,
            labelColor = labelColor,
            onToggle = { prefs.warnPcoEnabled = it; renderScreen() },
            onOpen = { navigate(AlertScreen.PCO) },
        )

        val fpTh = (t.arcsEnabled && (t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 || t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0)) ||
            (t.phaseImbalanceEnabled && (t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0))
        val pppTh = (t.arcsEnabled && (t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 || t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0)) ||
            (t.phaseImbalanceEnabled && (t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0))
        val phaseTh = fpTh || pppTh
        val phaseSd = ((t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF) ||
            (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
        addMenuCard(
            root = root,
            title = "Fase y pico (FP / PPP)",
            desc = "Arco, inicio/fin y desfase I/D",
            selection = if (phaseTh || phaseSd) "FP · PPP · ${if (phaseSd) "Sonido ON" else "Sin pitido"}" else "Abrir submenú",
            state = sectionState(phaseTh, phaseSd),
            checked = t.arcsEnabled || t.phaseImbalanceEnabled,
            labelColor = labelColor,
            onToggle = {
                prefs.warnArcsEnabled = it
                prefs.warnPhaseImbalanceEnabled = it
                renderScreen()
            },
            onOpen = { navigate(AlertScreen.PHASE_HUB) },
        )

        val balTh = t.balanceEnabled && t.balanceMaxImbalancePct > 0
        val balSd = t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
        addMenuCard(
            root = root,
            title = "Balance I/D",
            desc = "Reparto de fuerza entre piernas",
            selection = if (balTh || balSd) "> ${t.balanceMaxImbalancePct}% · ${if (balSd) t.beepBalanceTone.label else "Sin pitido"}" else "Sin configurar",
            state = sectionState(balTh, balSd),
            checked = t.balanceEnabled,
            labelColor = labelColor,
            onToggle = { prefs.warnBalanceEnabled = it; renderScreen() },
            onOpen = { navigate(AlertScreen.BALANCE) },
        )

        val cadTh = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
        val cadSd = t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
        addMenuCard(
            root = root,
            title = "Cadencia (rpm)",
            desc = "Mínima y máxima de giro",
            selection = if (cadTh || cadSd) "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm" else "Sin configurar",
            state = sectionState(cadTh, cadSd),
            checked = t.cadenceEnabled,
            labelColor = labelColor,
            onToggle = { prefs.warnCadenceEnabled = it; renderScreen() },
            onOpen = { navigate(AlertScreen.CADENCE) },
        )

        val pwrSd = t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
        addMenuCard(
            root = root,
            title = "Potencia (W)",
            desc = "Tope de vatios en ruta",
            selection = if (t.powerAlertEnabled || pwrSd) "Máx. ${t.powerMaxWatts} W" else "Sin configurar",
            state = sectionState(t.powerAlertEnabled, pwrSd),
            checked = t.powerAlertEnabled,
            labelColor = labelColor,
            onToggle = { prefs.powerAlertEnabled = it; renderScreen() },
            onOpen = { navigate(AlertScreen.POWER) },
        )

        val hrSd = t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
        addMenuCard(
            root = root,
            title = "FC (ppm)",
            desc = "Tope de pulsaciones",
            selection = if (t.hrAlertEnabled || hrSd) "Máx. ${t.hrMaxBpm} ppm" else "Sin configurar",
            state = sectionState(t.hrAlertEnabled, hrSd),
            checked = t.hrAlertEnabled,
            labelColor = labelColor,
            onToggle = { prefs.hrAlertEnabled = it; renderScreen() },
            onOpen = { navigate(AlertScreen.HR) },
        )
    }

    private fun buildPhaseHubScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Fase y pico", "Elige bloque a ajustar", showBack = true)
        val fpActive = (prefs.warnArcsEnabled && (t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 || t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0)) ||
            (prefs.warnPhaseImbalanceEnabled && (t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0))
        val pppActive = (prefs.warnArcsEnabled && (t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 || t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0)) ||
            (prefs.warnPhaseImbalanceEnabled && (t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0))
        val soundActive = ((t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF) ||
            (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)

        addNavButton(root, "Fase de potencia (FP)", "Arco, inicio/fin y desfase", fpActive) { navigate(AlertScreen.FP_HUB) }
        addNavButton(root, "Pico de potencia (PPP)", "Arco, inicio/fin y desfase", pppActive) { navigate(AlertScreen.PPP_HUB) }
        addNavButton(root, "Sonidos y tonos", "Pitidos y perfiles (A–J)", soundActive) { navigate(AlertScreen.PHASE_SOUNDS) }
    }

    private fun buildSubHubScreen(
        root: LinearLayout,
        title: String,
        desc: String,
        arcSummary: String,
        edgesSummary: String,
        diffSummary: String,
        arcActive: Boolean,
        edgesActive: Boolean,
        diffActive: Boolean,
        onArc: () -> Unit,
        onEdges: () -> Unit,
        onDiff: () -> Unit,
    ) {
        addHeader(root, title, desc, showBack = true)
        addNavButton(root, "Tamaño del arco", arcSummary, arcActive, onArc)
        addNavButton(root, "Inicio y fin", edgesSummary, edgesActive, onEdges)
        addNavButton(root, "Desfase entre piernas", diffSummary, diffActive, onDiff)
    }

    private fun buildPhaseSoundsScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Sonidos y tonos", "Pitidos y vista previa", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(alertToggleButton(if (t.beepArcPpEnabled) "Pitido FP: ON" else "Pitido FP: OFF", t.beepArcPpEnabled) {
                prefs.beepArcPpEnabled = !t.beepArcPpEnabled; renderScreen()
            })
            addFull(alertToggleButton(if (t.beepArcPppEnabled) "Pitido PPP: ON" else "Pitido PPP: OFF", t.beepArcPppEnabled) {
                prefs.beepArcPppEnabled = !t.beepArcPppEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono FP/PPP: ${t.beepArcTone.label}", t.beepArcPpEnabled || t.beepArcPppEnabled) {
                prefs.beepArcTone = nextTone(t.beepArcTone); renderScreen()
            })
            addFull(testToneButton(t.beepArcTone))
            addFull(alertToggleButton(if (t.beepPhaseImbalanceEnabled) "Pitido desfase: ON" else "Pitido desfase: OFF", t.beepPhaseImbalanceEnabled) {
                prefs.beepPhaseImbalanceEnabled = !t.beepPhaseImbalanceEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono desfase: ${t.beepPhaseImbalanceTone.label}", t.beepPhaseImbalanceEnabled) {
                prefs.beepPhaseImbalanceTone = nextTone(t.beepPhaseImbalanceTone); renderScreen()
            })
            addFull(testToneButton(t.beepPhaseImbalanceTone))
        })
    }

    private fun buildFpArcScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Arco FP", "Margen de amplitud por pierna", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.FP_ARC, t), heightPx = dpi(48))
            addFull(thresholdTitle(formatArcLine("Izq", t.ppLeftTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPpLeftTolerancePct = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatArcLine("Der", t.ppRightTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPpRightTolerancePct = 0; renderScreen() },
            ))
        })
    }

    private fun buildFpEdgesScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Inicio y fin FP", "Margen angular de referencia", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(formatDiffLine("Inicio FP", t.ppStartMaxOffsetDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpStartMaxOffsetDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Fin FP", t.ppEndMaxOffsetDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpEndMaxOffsetDeg = 0; renderScreen() },
            ))
        })
    }

    private fun buildFpDiffScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Desfase FP (I/D)", "Distancia corta en 0°/360°", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(formatDiffLine("Inicio", t.ppStartMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpStartMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Fin", t.ppEndMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpEndMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Arco", t.ppArcMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpArcMaxDiffDeg = 0; renderScreen() },
            ))
        })
    }

    private fun buildPppArcScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Arco PPP", "Margen del pico por pierna", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(formatArcLine("Izq", t.pppLeftTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPppLeftTolerancePct = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatArcLine("Der", t.pppRightTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPppRightTolerancePct = 0; renderScreen() },
            ))
        })
    }

    private fun buildPppEdgesScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Inicio y fin PPP", "Margen angular del pico", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(formatDiffLine("Inicio PPP", t.pppStartMaxOffsetDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppStartMaxOffsetDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Fin PPP", t.pppEndMaxOffsetDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppEndMaxOffsetDeg = 0; renderScreen() },
            ))
        })
    }

    private fun buildPppDiffScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Desfase PPP (I/D)", "Distancia corta en 0°/360°", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(formatDiffLine("Inicio", t.pppStartMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppStartMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Fin", t.pppEndMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppEndMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Arco", t.pppArcMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppArcMaxDiffDeg = 0; renderScreen() },
            ))
        })
    }

    private fun buildPcoScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "PCO (mm)", "Apoyo lateral en pedal", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.PCO, t), heightPx = dpi(48))
            addFull(thresholdTitle(if (t.pcoLeftMaxMm == 0) "Izq: Off" else "Izq: > ±${t.pcoLeftMaxMm} mm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnPcoEnabled = true; prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPcoEnabled = true; prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); renderScreen() },
                onResetZero = { prefs.warnPcoLeftMaxMm = 0; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.pcoRightMaxMm == 0) "Der: Off" else "Der: > ±${t.pcoRightMaxMm} mm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnPcoEnabled = true; prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPcoEnabled = true; prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); renderScreen() },
                onResetZero = { prefs.warnPcoRightMaxMm = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPcoEnabled) "Pitido: ON" else "Pitido: OFF", t.beepPcoEnabled) {
                prefs.beepPcoEnabled = !t.beepPcoEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono: ${t.beepPcoTone.label}", t.beepPcoEnabled) {
                prefs.beepPcoTone = nextTone(t.beepPcoTone); renderScreen()
            })
            addFull(testToneButton(t.beepPcoTone))
        })
    }

    private fun buildBalanceScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Balance I/D", "Media corta pedaleando", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.BALANCE, t), heightPx = dpi(48))
            addFull(thresholdTitle(if (t.balanceMaxImbalancePct == 0) "Desvío: Off" else "Desvío: > ${t.balanceMaxImbalancePct} %"))
            addFull(thresholdControls(
                onMinus = { prefs.warnBalanceEnabled = true; prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnBalanceEnabled = true; prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); renderScreen() },
                onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepBalanceEnabled) "Pitido: ON" else "Pitido: OFF", t.beepBalanceEnabled) {
                prefs.beepBalanceEnabled = !t.beepBalanceEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono: ${t.beepBalanceTone.label}", t.beepBalanceEnabled) {
                prefs.beepBalanceTone = nextTone(t.beepBalanceTone); renderScreen()
            })
            addFull(testToneButton(t.beepBalanceTone))
        })
    }

    private fun buildCadenceScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Cadencia (rpm)", "Rango de giro", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle(if (t.cadenceMinRpm == 0) "Mínima: Off" else "Mínima: < ${t.cadenceMinRpm} rpm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); renderScreen() },
                onResetZero = { prefs.warnCadenceMinRpm = 0; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.cadenceMaxRpm == 0) "Máxima: Off" else "Máxima: > ${t.cadenceMaxRpm} rpm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); renderScreen() },
                onPlus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); renderScreen() },
                onResetZero = { prefs.warnCadenceMaxRpm = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepCadenceEnabled) "Pitido: ON" else "Pitido: OFF", t.beepCadenceEnabled) {
                prefs.beepCadenceEnabled = !t.beepCadenceEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono: ${t.beepCadenceTone.label}", t.beepCadenceEnabled) {
                prefs.beepCadenceTone = nextTone(t.beepCadenceTone); renderScreen()
            })
            addFull(testToneButton(t.beepCadenceTone))
        })
    }

    private fun buildPowerScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Potencia (W)", "Tope de vatios", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle("Máximo: ${t.powerMaxWatts} W"))
            addFull(thresholdControls(
                onMinus = { prefs.powerAlertEnabled = true; prefs.powerMaxWatts = (prefs.powerMaxWatts - 5).coerceIn(50, 1500); renderScreen() },
                onPlus = { prefs.powerAlertEnabled = true; prefs.powerMaxWatts = (prefs.powerMaxWatts + 5).coerceIn(50, 1500); renderScreen() },
                onResetZero = { prefs.powerMaxWatts = 50; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPowerEnabled) "Pitido: ON" else "Pitido: OFF", t.beepPowerEnabled) {
                prefs.beepPowerEnabled = !t.beepPowerEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono: ${t.beepPowerTone.label}", t.beepPowerEnabled) {
                prefs.beepPowerTone = nextTone(t.beepPowerTone); renderScreen()
            })
            addFull(testToneButton(t.beepPowerTone))
        })
    }

    private fun buildHrScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "FC (ppm)", "Tope de pulsaciones", showBack = true)
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(thresholdTitle("Máximo: ${t.hrMaxBpm} ppm"))
            addFull(thresholdControls(
                onMinus = { prefs.hrAlertEnabled = true; prefs.hrMaxBpm = (prefs.hrMaxBpm - 1).coerceIn(80, 230); renderScreen() },
                onPlus = { prefs.hrAlertEnabled = true; prefs.hrMaxBpm = (prefs.hrMaxBpm + 1).coerceIn(80, 230); renderScreen() },
                onResetZero = { prefs.hrMaxBpm = 80; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepHrEnabled) "Pitido: ON" else "Pitido: OFF", t.beepHrEnabled) {
                prefs.beepHrEnabled = !t.beepHrEnabled; renderScreen()
            })
            addFull(toneSelectorButton("Tono: ${t.beepHrTone.label}", t.beepHrEnabled) {
                prefs.beepHrTone = nextTone(t.beepHrTone); renderScreen()
            })
            addFull(testToneButton(t.beepHrTone))
        })
    }

    private fun sectionState(hasThreshold: Boolean, hasSound: Boolean): SectionState = when {
        hasThreshold && hasSound -> SectionState.COMPLETE
        hasThreshold || hasSound -> SectionState.PARTIAL
        else -> SectionState.OFF
    }

    private fun addMenuCard(
        root: LinearLayout,
        title: String,
        desc: String,
        selection: String,
        state: SectionState,
        checked: Boolean,
        labelColor: Int,
        onToggle: (Boolean) -> Unit,
        onOpen: () -> Unit,
    ) {
        val accent = stateColor(state)
        root.addCard(
            cardContainer(accentBorder = state != SectionState.OFF).apply {
                setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10f)
                    setColor(stateBg(state))
                    setStroke(
                        if (state != SectionState.OFF) max(2, dpi(2)) else max(1, dpi(1)),
                        if (state != SectionState.OFF) accent else inactiveCardBorder(),
                    )
                }
                addFull(styledCheckBox(title, checked, if (state != SectionState.OFF) accent else labelColor, onToggle))
                addFull(hintText(desc))
                addFull(
                    modernButton("$selection →", selected = state != SectionState.OFF, accent = accent, onClick = onOpen).apply {
                        textSize = 12.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        minHeight = 0
                        minimumHeight = 0
                        setPadding(dpi(8), dpi(4), dpi(8), dpi(4))
                    },
                    heightPx = dpi(34),
                )
            },
            bottomMarginDp = 4,
        )
    }

    private fun addNavButton(
        root: LinearLayout,
        title: String,
        selection: String,
        active: Boolean,
        onClick: () -> Unit,
    ) {
        val st = if (active) SectionState.COMPLETE else SectionState.OFF
        val accent = stateColor(st)
        root.addCard(
            cardContainer(accentBorder = active).apply {
                setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10f)
                    setColor(stateBg(st))
                    setStroke(if (active) max(2, dpi(2)) else max(1, dpi(1)), if (active) accent else inactiveCardBorder())
                }
                addFull(thresholdTitle(title))
                addFull(hintText(selection))
                addFull(
                    modernButton("Abrir →", selected = active, accent = accent, onClick = onClick).apply {
                        textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        minHeight = 0; minimumHeight = 0; setPadding(dpi(8), dpi(4), dpi(8), dpi(4))
                    },
                    heightPx = dpi(34),
                )
            },
            bottomMarginDp = 4,
        )
    }

    private fun hintText(text: String): TextView = bodyText(text, quiet = true).apply {
        textSize = 11.5f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpi(1), 0, dpi(4))
    }

    private fun thresholdTitle(text: String): TextView = bodyText(text).apply {
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpi(6), 0, dpi(2))
    }

    private fun alertToggleButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(label, selected = active, accent = stateColor(if (active) SectionState.COMPLETE else SectionState.OFF), onClick = onClick)
            .apply { minHeight = dpi(40) }

    private fun toneSelectorButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(if (active) label else "$label (OFF)", selected = false, accent = dayPrimaryAccent(), onClick = onClick)
            .apply { minHeight = dpi(42); alpha = if (active) 1f else 0.75f }

    private fun testToneButton(tone: AlertToneProfile): Button =
        modernButton(if (tone == AlertToneProfile.OFF) "Sin tono" else "▶ Probar tono", selected = false, accent = dayPrimaryAccent()) {
            playTonePreview(tone)
        }.apply { minHeight = dpi(38); isEnabled = tone != AlertToneProfile.OFF }

    private fun equalStepButton(label: String, onClick: () -> Unit): Button =
        modernButton(label, selected = false, accent = dayPrimaryAccent(), onClick = onClick).apply {
            minWidth = 0; minimumWidth = 0; textSize = 14f
        }

    private fun thresholdControls(onMinus: () -> Unit, onPlus: () -> Unit, onResetZero: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val gap = dpi(4); val h = dpi(40)
            addView(equalStepButton("−", onMinus), LinearLayout.LayoutParams(0, h, 1f).apply { rightMargin = gap })
            addView(equalStepButton("+", onPlus), LinearLayout.LayoutParams(0, h, 1f).apply { leftMargin = gap; rightMargin = gap })
            addView(equalStepButton("0 (Off)", onResetZero), LinearLayout.LayoutParams(0, h, 1f).apply { leftMargin = gap })
        }

    private fun formatArcLine(side: String, pct: Int, minDeg: Double, maxDeg: Double): String {
        if (pct == 0) return "$side: Off"
        val f = pct / 100.0
        return "$side: ±$pct% (${(minDeg * (1.0 - f)).toInt()}°–${(maxDeg * (1.0 + f)).toInt()}°)"
    }

    private fun formatDiffLine(label: String, deg: Int): String =
        if (deg == 0) "$label: Off" else "$label: > ${deg}°"

    private inner class AlertRangePreviewView(
        context: Context,
        private val screen: AlertScreen,
        private val t: WarningThresholds,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            if (w <= 8f || h <= 8f) return
            val theme = uiTheme()
            rect.set(0f, 0f, w, h)
            fill.color = theme.background; canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
            stroke.color = inactiveCardBorder(); stroke.strokeWidth = dp(1.5f); canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)
            val bar = RectF(dp(12f), h * 0.56f, w - dp(12f), h * 0.78f)
            fill.color = theme.surface; canvas.drawRoundRect(bar, dp(4f), dp(4f), fill)
            val frac = when (screen) {
                AlertScreen.PCO -> max(t.pcoLeftMaxMm, t.pcoRightMaxMm).coerceIn(0, 20) / 20f
                AlertScreen.FP_ARC -> max(t.ppLeftTolerancePct, t.ppRightTolerancePct).coerceIn(0, 100) / 100f
                AlertScreen.BALANCE -> t.balanceMaxImbalancePct.coerceIn(0, 25) / 25f
                else -> 0.5f
            }
            if (frac > 0f) {
                fill.color = stateColor(SectionState.COMPLETE)
                canvas.drawRoundRect(RectF(bar.left, bar.top, bar.left + bar.width() * min(1f, frac), bar.bottom), dp(4f), dp(4f), fill)
            }
            text.typeface = Typeface.DEFAULT_BOLD; text.textSize = dp(11f); text.color = theme.text
            canvas.drawText("Margen configurado", dp(12f), h * 0.36f, text)
        }
    }
}