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

private enum class AlertTab {
    PEDALEO,
    ESFUERZO,
}

private enum class AlertScreen {
    ROOT,
    PCO,
    PHASE_ALL,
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
    private var activeTab: AlertTab = AlertTab.PEDALEO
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
        if (currentScreen != AlertScreen.ROOT) {
            currentScreen = AlertScreen.ROOT
            renderScreen()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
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
            AlertScreen.PHASE_ALL -> buildPhaseAllScreen(root, t)
            AlertScreen.BALANCE -> buildBalanceScreen(root, t)
            AlertScreen.CADENCE -> buildCadenceScreen(root, t)
            AlertScreen.POWER -> buildPowerScreen(root, t)
            AlertScreen.HR -> buildHrScreen(root, t)
        }
        return root
    }

    private fun addHeader(root: LinearLayout, title: String, line1: String, line2: String? = null) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(hintText(line1))
            if (line2 != null) addFull(hintText(line2))
        }, bottomMarginDp = 4)
    }

    private fun addAlertTabs(root: LinearLayout) {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val accent = dayPrimaryAccent()
        bar.addView(
            modernButton("Pedaleo", selected = activeTab == AlertTab.PEDALEO, accent = accent) {
                activeTab = AlertTab.PEDALEO
                renderScreen()
            }.apply {
                textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minimumHeight = 0; setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
        )
        bar.addView(
            modernButton("Esfuerzo", selected = activeTab == AlertTab.ESFUERZO, accent = accent) {
                activeTab = AlertTab.ESFUERZO
                renderScreen()
            }.apply {
                textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minimumHeight = 0; setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
        )
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            addFull(bar)
        }, bottomMarginDp = 4)
    }

    private fun buildRootMenu(root: LinearLayout, t: WarningThresholds, labelColor: Int) {
        addHeader(
            root = root,
            title = "ALERTAS",
            line1 = "Avisos al salir de rango o desfase",
            line2 = "Guardado al instante",
        )
        addAlertTabs(root)

        if (activeTab == AlertTab.PEDALEO) {
            val pcoHasCfg = t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0 || (t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF)
            val pcoTh = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
            val pcoSd = t.pcoEnabled && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
            addMenuCard(
                root = root,
                title = "PCO (mm)",
                desc = "Apoyo lateral en el pedal",
                selection = if (pcoHasCfg) "±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm · ${if (t.beepPcoEnabled) t.beepPcoTone.label else "Sin pitido"}" else "Sin configurar",
                state = sectionState(pcoTh, pcoSd),
                canToggle = pcoHasCfg,
                checked = t.pcoEnabled && pcoHasCfg,
                labelColor = labelColor,
                onToggle = {
                    if (pcoHasCfg) {
                        prefs.warnPcoEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.PCO)
                    }
                },
                onOpen = { navigate(AlertScreen.PCO) },
            )

            val fpHasTh = t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 ||
                t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0 ||
                t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0
            val pppHasTh = t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 ||
                t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0 ||
                t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0
            val phaseHasSd = ((t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF) ||
                (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
            val phaseHasCfg = fpHasTh || pppHasTh || phaseHasSd
            val phaseTh = (t.arcsEnabled || t.phaseImbalanceEnabled) && (fpHasTh || pppHasTh)
            val phaseSd = (t.arcsEnabled || t.phaseImbalanceEnabled) && phaseHasSd
            addMenuCard(
                root = root,
                title = "Fase y pico (FP / PPP)",
                desc = "Arco, inicio/fin y desfase I/D",
                selection = if (phaseHasCfg) "FP · PPP · ${if (phaseHasSd) "Sonido ON" else "Sin pitido"}" else "Sin configurar",
                state = sectionState(phaseTh, phaseSd),
                canToggle = phaseHasCfg,
                checked = (t.arcsEnabled || t.phaseImbalanceEnabled) && phaseHasCfg,
                labelColor = labelColor,
                onToggle = {
                    if (phaseHasCfg) {
                        prefs.warnArcsEnabled = it
                        prefs.warnPhaseImbalanceEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.PHASE_ALL)
                    }
                },
                onOpen = { navigate(AlertScreen.PHASE_ALL) },
            )

            val balHasCfg = t.balanceMaxImbalancePct > 0 || (t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF)
            val balTh = t.balanceEnabled && t.balanceMaxImbalancePct > 0
            val balSd = t.balanceEnabled && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
            addMenuCard(
                root = root,
                title = "Balance I/D",
                desc = "Reparto de fuerza entre piernas",
                selection = if (balHasCfg) "> ${t.balanceMaxImbalancePct}% · ${if (t.beepBalanceEnabled) t.beepBalanceTone.label else "Sin pitido"}" else "Sin configurar",
                state = sectionState(balTh, balSd),
                canToggle = balHasCfg,
                checked = t.balanceEnabled && balHasCfg,
                labelColor = labelColor,
                onToggle = {
                    if (balHasCfg) {
                        prefs.warnBalanceEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.BALANCE)
                    }
                },
                onOpen = { navigate(AlertScreen.BALANCE) },
            )
        } else {
            val cadHasCfg = t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0 || (t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF)
            val cadTh = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
            val cadSd = t.cadenceEnabled && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
            addMenuCard(
                root = root,
                title = "Cadencia (rpm)",
                desc = "Mínima y máxima de giro",
                selection = if (cadHasCfg) "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm · ${if (t.beepCadenceEnabled) t.beepCadenceTone.label else "Sin pitido"}" else "Sin configurar",
                state = sectionState(cadTh, cadSd),
                canToggle = cadHasCfg,
                checked = t.cadenceEnabled && cadHasCfg,
                labelColor = labelColor,
                onToggle = {
                    if (cadHasCfg) {
                        prefs.warnCadenceEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.CADENCE)
                    }
                },
                onOpen = { navigate(AlertScreen.CADENCE) },
            )

            val pwrHasCfg = t.powerMaxWatts > 0 || (t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF)
            val pwrSd = t.powerAlertEnabled && t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
            addMenuCard(
                root = root,
                title = "Potencia (W)",
                desc = "Tope de vatios en ruta",
                selection = if (pwrHasCfg) "Máx. ${t.powerMaxWatts} W · ${if (t.beepPowerEnabled) t.beepPowerTone.label else "Sin pitido"}" else "Sin configurar",
                state = sectionState(t.powerAlertEnabled, pwrSd),
                canToggle = pwrHasCfg,
                checked = t.powerAlertEnabled,
                labelColor = labelColor,
                onToggle = {
                    if (pwrHasCfg) {
                        prefs.powerAlertEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.POWER)
                    }
                },
                onOpen = { navigate(AlertScreen.POWER) },
            )

            val hrHasCfg = t.hrMaxBpm > 0 || (t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF)
            val hrSd = t.hrAlertEnabled && t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
            addMenuCard(
                root = root,
                title = "FC (ppm)",
                desc = "Tope de pulsaciones",
                selection = if (hrHasCfg) "Máx. ${t.hrMaxBpm} ppm · ${if (t.beepHrEnabled) t.beepHrTone.label else "Sin pitido"}" else "Sin configurar",
                state = sectionState(t.hrAlertEnabled, hrSd),
                canToggle = hrHasCfg,
                checked = t.hrAlertEnabled,
                labelColor = labelColor,
                onToggle = {
                    if (hrHasCfg) {
                        prefs.hrAlertEnabled = it
                        renderScreen()
                    } else {
                        navigate(AlertScreen.HR)
                    }
                },
                onOpen = { navigate(AlertScreen.HR) },
            )
        }
    }

    private fun buildPhaseAllScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "Fase y pico", "FP, PPP y sonidos")

        // Bloque FP
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(sectionLabel("Fase de potencia (FP)", dayPrimaryAccent()))
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.PHASE_ALL, t), heightPx = dpi(42))
            addFull(thresholdTitle(formatArcLine("Arco Izq", t.ppLeftTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPpLeftTolerancePct = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatArcLine("Arco Der", t.ppRightTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPpRightTolerancePct = 0; renderScreen() },
            ))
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
            addFull(thresholdTitle(formatDiffLine("Desfase inicio", t.ppStartMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpStartMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Desfase fin", t.ppEndMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpEndMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Desfase arco", t.ppArcMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPpArcMaxDiffDeg = 0; renderScreen() },
            ))
        }, bottomMarginDp = 4)

        // Bloque PPP
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(sectionLabel("Pico de potencia (PPP)", stateColor(SectionState.PARTIAL)))
            addFull(thresholdTitle(formatArcLine("Arco Izq", t.pppLeftTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPppLeftTolerancePct = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatArcLine("Arco Der", t.pppRightTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            addFull(thresholdControls(
                onMinus = { prefs.warnArcsEnabled = true; prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnArcsEnabled = true; prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); renderScreen() },
                onResetZero = { prefs.warnPppRightTolerancePct = 0; renderScreen() },
            ))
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
            addFull(thresholdTitle(formatDiffLine("Desfase inicio", t.pppStartMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppStartMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Desfase fin", t.pppEndMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppEndMaxDiffDeg = 0; renderScreen() },
            ))
            addFull(thresholdTitle(formatDiffLine("Desfase arco", t.pppArcMaxDiffDeg)))
            addFull(thresholdControls(
                onMinus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg - 5).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPhaseImbalanceEnabled = true; prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg + 5).coerceAtMost(90); renderScreen() },
                onResetZero = { prefs.warnPppArcMaxDiffDeg = 0; renderScreen() },
            ))
        }, bottomMarginDp = 4)

        // Bloque Tonos FP / PPP
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(sectionLabel("Tonos FP / PPP", stateColor(SectionState.COMPLETE)))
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
        }, bottomMarginDp = 4)
    }

    private fun buildPcoScreen(root: LinearLayout, t: WarningThresholds) {
        addHeader(root, "PCO (mm)", "Apoyo lateral en pedal")
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.PCO, t), heightPx = dpi(44))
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
        addHeader(root, "Balance I/D", "Media corta pedaleando")
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.BALANCE, t), heightPx = dpi(44))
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
        addHeader(root, "Cadencia (rpm)", "Rango de giro")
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
        addHeader(root, "Potencia (W)", "Tope de vatios")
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
        addHeader(root, "FC (ppm)", "Tope de pulsaciones")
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
        canToggle: Boolean,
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
                addFull(
                    circleOptionRow(
                        label = title,
                        selected = checked,
                        accent = if (state != SectionState.OFF) accent else labelColor,
                        labelColor = labelColor,
                    ) { onToggle(!checked) }.apply {
                        alpha = if (canToggle) 1f else 0.7f
                        (getChildAt(1) as? TextView)?.apply {
                            typeface = Typeface.DEFAULT_BOLD
                            textSize = 14.5f
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }
                    },
                )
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

    private fun sectionLabel(text: String, color: Int): TextView = bodyText(text).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14f
        setTextColor(color)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpi(2), 0, dpi(4))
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
            .apply { minHeight = dpi(38) }

    private fun toneSelectorButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(if (active) label else "$label (OFF)", selected = false, accent = dayPrimaryAccent(), onClick = onClick)
            .apply { minHeight = dpi(40); alpha = if (active) 1f else 0.75f }

    private fun testToneButton(tone: AlertToneProfile): Button =
        modernButton(if (tone == AlertToneProfile.OFF) "Sin tono" else "▶ Probar tono", selected = false, accent = dayPrimaryAccent()) {
            playTonePreview(tone)
        }.apply { minHeight = dpi(36); isEnabled = tone != AlertToneProfile.OFF }

    private fun equalStepButton(label: String, onClick: () -> Unit): Button =
        modernButton(label, selected = false, accent = dayPrimaryAccent(), onClick = onClick).apply {
            minWidth = 0; minimumWidth = 0; textSize = 14f
        }

    private fun thresholdControls(onMinus: () -> Unit, onPlus: () -> Unit, onResetZero: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val gap = dpi(4); val h = dpi(38)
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
                AlertScreen.PHASE_ALL -> max(t.ppLeftTolerancePct, t.ppRightTolerancePct).coerceIn(0, 100) / 100f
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