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
    ESFUERZO,
    SIMETRIA,
    FASES,
}

private enum class AlertScreen {
    ROOT,
    PCO,
    BALANCE,
    CADENCE,
    POWER,
    HR,
    PHASE_FP,
    PHASE_PPP,
}

private enum class PhaseRuleMode {
    ARC,
    LIMITS,
    DIFF,
}

private enum class SectionState {
    OFF,
    PARTIAL,
    COMPLETE,
}

class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private var activeTab: AlertTab = AlertTab.ESFUERZO
    private var currentScreen: AlertScreen = AlertScreen.ROOT
    private var phaseRuleMode: PhaseRuleMode = PhaseRuleMode.ARC
    private var karooService: KarooSystemService? = null
    private var karooConnected: Boolean = false
    private var scrollView: ScrollView? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Prefs.wrapContext(newBase))
    }

    private fun isSpanish(): Boolean =
        resources.configuration.locales[0]?.language == "es"

    private fun toneLabel(tone: AlertToneProfile, es: Boolean): String = when (tone) {
        AlertToneProfile.OFF -> if (es) "Sin tono" else "No tone"
        AlertToneProfile.TONE_A -> if (es) "Tono A · Doble agudo" else "Tone A · Double high"
        AlertToneProfile.TONE_B -> if (es) "Tono B · Ascendente" else "Tone B · Rising"
        AlertToneProfile.TONE_C -> if (es) "Tono C · Grave largo" else "Tone C · Low long"
        AlertToneProfile.TONE_D -> if (es) "Tono D · Triple pulso" else "Tone D · Triple pulse"
        AlertToneProfile.TONE_E -> if (es) "Tono E · Campana corta" else "Tone E · Short bell"
        AlertToneProfile.TONE_F -> if (es) "Tono F · Aviso escalonado" else "Tone F · Stepped alert"
        AlertToneProfile.TONE_G -> if (es) "Tono G · Doble alarma" else "Tone G · Double alarm"
        AlertToneProfile.TONE_H -> if (es) "Tono H · Descendente" else "Tone H · Falling"
        AlertToneProfile.TONE_I -> if (es) "Tono I · Largo-corto" else "Tone I · Long-short"
        AlertToneProfile.TONE_J -> if (es) "Tono J · Ráfaga rápida" else "Tone J · Fast burst"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        renderScreen(resetScroll = true)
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
            renderScreen(resetScroll = true)
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun navigate(to: AlertScreen) {
        currentScreen = to
        renderScreen(resetScroll = true)
    }

    private fun renderScreen(resetScroll: Boolean = false) {
        val prevY = if (resetScroll) 0 else (scrollView?.scrollY ?: 0)
        val theme = uiTheme()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.background)
            addView(buildScreenContent())
        }
        scrollView = scroll
        setContentView(scroll)
        if (!resetScroll && prevY > 0) {
            scroll.post {
                val maxY = max(0, scroll.getChildAt(0).height - scroll.height)
                scroll.scrollTo(0, min(prevY, maxY))
            }
        }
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
        SectionState.OFF -> if (isNight()) Color.rgb(74, 188, 245) else Color.rgb(0, 82, 204)
    }

    private fun stateBg(state: SectionState): Int {
        val night = isNight()
        return when (state) {
            SectionState.COMPLETE -> if (night) Color.rgb(12, 48, 32) else Color.rgb(212, 236, 224)
            SectionState.PARTIAL -> if (night) Color.rgb(54, 40, 12) else Color.rgb(248, 234, 198)
            SectionState.OFF -> if (night) Color.rgb(20, 28, 42) else Color.rgb(240, 244, 249)
        }
    }

    private fun dayPrimaryAccent(): Int =
        if (isNight()) Color.rgb(74, 188, 245) else Color.rgb(0, 82, 204)

    private fun inactiveCardBorder(): Int =
        if (isNight()) Color.rgb(108, 136, 172) else Color.rgb(142, 158, 180)

    private fun highlightCardBorder(): Int =
        if (isNight()) Color.rgb(104, 152, 204) else Color.rgb(66, 114, 166)

    private fun submenuCardBackground(accent: Int, active: Boolean = false): GradientDrawable {
        val night = isNight()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f)
            setColor(
                when {
                    active && night -> Color.rgb(18, 60, 88)
                    active -> Color.rgb(220, 234, 248)
                    night -> Color.rgb(20, 28, 42)
                    else -> Color.rgb(240, 244, 249)
                },
            )
            setStroke(
                if (active) max(2, dpi(2)) else max(1, dpi(1)),
                if (active) accent else inactiveCardBorder(),
            )
        }
    }

    private fun buildScreenContent(): LinearLayout {
        val theme = uiTheme()
        val t = prefs.warningThresholds()
        val root = vertical().apply { setPadding(dpi(10), dpi(6), dpi(10), dpi(10)) }
        val labelColor = theme.text

        when (currentScreen) {
            AlertScreen.ROOT -> buildRootMenu(root, t, labelColor)
            AlertScreen.PCO -> buildPcoScreen(root, t)
            AlertScreen.BALANCE -> buildBalanceScreen(root, t)
            AlertScreen.CADENCE -> buildCadenceScreen(root, t)
            AlertScreen.POWER -> buildPowerScreen(root, t)
            AlertScreen.HR -> buildHrScreen(root, t)
            AlertScreen.PHASE_FP -> buildPhaseScreen(root, t, isFp = true)
            AlertScreen.PHASE_PPP -> buildPhaseScreen(root, t, isFp = false)
        }
        return root
    }

    private fun addHeader(root: LinearLayout, title: String, triggerLine: String) {
        val night = isNight()
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), highlightCardBorder())
            }
            addFull(titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(hintText(triggerLine))
        }, bottomMarginDp = 4)
    }

    private fun addHeaderWithTabs(root: LinearLayout, title: String, triggerLine: String, es: Boolean) {
        val night = isNight()
        val accent = dayPrimaryAccent()
        val tabs = listOf(
            Triple(if (es) "Esfuerzo" else "Effort", AlertTab.ESFUERZO, accent),
            Triple(if (es) "Simetría" else "Symmetry", AlertTab.SIMETRIA, stateColor(SectionState.COMPLETE)),
            Triple(if (es) "Fases" else "Phases", AlertTab.FASES, stateColor(SectionState.PARTIAL)),
        )

        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), highlightCardBorder())
            }
            addFull(titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(hintText(triggerLine).apply { setPadding(0, dpi(1), 0, dpi(6)) })

            val barFrame = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(7f)
                    setColor(if (night) Color.rgb(12, 16, 24) else Color.rgb(228, 234, 242))
                    setStroke(max(1, dpi(1)), inactiveCardBorder())
                }
            }

            tabs.forEachIndexed { idx, (label, tab, color) ->
                val isCurrent = activeTab == tab
                barFrame.addView(
                    modernButton(label, selected = isCurrent, accent = color) {
                        activeTab = tab
                        renderScreen(resetScroll = true)
                    }.apply {
                        textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        minWidth = 0; minimumWidth = 0; minimumHeight = 0
                        setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(6f)
                            setColor(if (isCurrent) color else if (night) Color.rgb(24, 34, 50) else Color.TRANSPARENT)
                            setStroke(max(1, dpi(1)), if (isCurrent) color else inactiveCardBorder())
                        }
                        setTextColor(if (isCurrent) Color.WHITE else uiTheme().text)
                    },
                    LinearLayout.LayoutParams(0, dpi(34), 1f).apply {
                        if (idx > 0) leftMargin = dpi(4)
                    },
                )
            }
            addFull(barFrame)
        }, bottomMarginDp = 4)
    }

    private fun buildRootMenu(root: LinearLayout, t: WarningThresholds, labelColor: Int) {
        val es = isSpanish()
        addHeaderWithTabs(
            root = root,
            title = if (es) "ALERTAS" else "ALERTS",
            triggerLine = if (es) "Aviso visual y sonoro al superar umbral" else "Visual and audio alert above threshold",
            es = es,
        )

        val noBeep = if (es) "Sin pitido" else "No beep"
        val unconfigured = if (es) "Sin configurar" else "Not configured"
        val onlySound = if (es) "Solo sonido" else "Sound only"

        when (activeTab) {
            AlertTab.ESFUERZO -> {
                val pwrHasCfg = t.powerMaxWatts > 0 || (t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF)
                val pwrSd = t.powerAlertEnabled && t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
                addMenuCard(
                    root = root,
                    title = if (es) "Potencia (W)" else "Power (W)",
                    trigger = if (t.powerMaxWatts > 0) {
                        if (es) "Salta si > ${t.powerMaxWatts} W" else "Triggers if > ${t.powerMaxWatts} W"
                    } else {
                        if (es) "Salta al superar el tope" else "Triggers above limit"
                    },
                    selection = if (pwrHasCfg) {
                        val maxLbl = if (es) "Máx." else "Max"
                        "$maxLbl ${t.powerMaxWatts} W · ${if (t.beepPowerEnabled) toneLabel(t.beepPowerTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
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
                    title = if (es) "FC (ppm)" else "HR (bpm)",
                    trigger = if (t.hrMaxBpm > 0) {
                        if (es) "Salta si > ${t.hrMaxBpm} ppm" else "Triggers if > ${t.hrMaxBpm} bpm"
                    } else {
                        if (es) "Salta al superar el tope" else "Triggers above limit"
                    },
                    selection = if (hrHasCfg) {
                        val maxLbl = if (es) "Máx." else "Max"
                        val unit = if (es) "ppm" else "bpm"
                        "$maxLbl ${t.hrMaxBpm} $unit · ${if (t.beepHrEnabled) toneLabel(t.beepHrTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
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

            AlertTab.SIMETRIA -> {
                val pcoHasCfg = t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0 || (t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF)
                val pcoTh = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
                val pcoSd = t.pcoEnabled && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
                addMenuCard(
                    root = root,
                    title = "PCO (mm)",
                    trigger = if (es) "Salta si > ±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm" else "Triggers if > ±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm",
                    selection = if (pcoHasCfg) {
                        "±${t.pcoLeftMaxMm}/±${t.pcoRightMaxMm} mm · ${if (t.beepPcoEnabled) toneLabel(t.beepPcoTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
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

                val balHasCfg = t.balanceMaxImbalancePct > 0 || (t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF)
                val balTh = t.balanceEnabled && t.balanceMaxImbalancePct > 0
                val balSd = t.balanceEnabled && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
                addMenuCard(
                    root = root,
                    title = if (es) "Balance I/D" else "Balance L/R",
                    trigger = if (es) "Salta si desvío > ${t.balanceMaxImbalancePct}%" else "Triggers if imbalance > ${t.balanceMaxImbalancePct}%",
                    selection = if (balHasCfg) {
                        "> ${t.balanceMaxImbalancePct}% · ${if (t.beepBalanceEnabled) toneLabel(t.beepBalanceTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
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

                val cadHasCfg = t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0 || (t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF)
                val cadTh = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
                val cadSd = t.cadenceEnabled && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
                addMenuCard(
                    root = root,
                    title = if (es) "Cadencia (rpm)" else "Cadence (rpm)",
                    trigger = if (es) "Salta fuera de ${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm" else "Triggers outside ${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm",
                    selection = if (cadHasCfg) {
                        "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm · ${if (t.beepCadenceEnabled) toneLabel(t.beepCadenceTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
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
            }

            AlertTab.FASES -> {
                val fpHasTh = t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 ||
                    t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0 ||
                    t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0
                val fpHasSd = (t.beepArcPpEnabled && t.beepArcTone != AlertToneProfile.OFF) ||
                    (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
                val fpHasCfg = fpHasTh || fpHasSd
                val fpTh = (t.arcsEnabled || t.phaseImbalanceEnabled) && fpHasTh
                val fpSd = (t.arcsEnabled || t.phaseImbalanceEnabled) && fpHasSd
                addMenuCard(
                    root = root,
                    title = if (es) "Fase de potencia (FP)" else "Power phase (PP)",
                    trigger = if (es) "Salta si sales del arco, límites o desfase" else "Triggers outside arc, limits or imbalance",
                    selection = if (fpHasCfg) {
                        val stateLbl = if (fpHasTh) (if (es) "Ajustada" else "Configured") else onlySound
                        "$stateLbl · ${if (fpHasSd) toneLabel(t.beepArcTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
                    state = sectionState(fpTh, fpSd),
                    canToggle = fpHasCfg,
                    checked = (t.arcsEnabled || t.phaseImbalanceEnabled) && fpHasCfg,
                    labelColor = labelColor,
                    onToggle = {
                        if (fpHasCfg) {
                            prefs.warnArcsEnabled = it
                            prefs.warnPhaseImbalanceEnabled = it
                            renderScreen()
                        } else {
                            navigate(AlertScreen.PHASE_FP)
                        }
                    },
                    onOpen = { navigate(AlertScreen.PHASE_FP) },
                )

                val pppHasTh = t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 ||
                    t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0 ||
                    t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0
                val pppHasSd = (t.beepArcPppEnabled && t.beepArcTone != AlertToneProfile.OFF) ||
                    (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
                val pppHasCfg = pppHasTh || pppHasSd
                val pppTh = (t.arcsEnabled || t.phaseImbalanceEnabled) && pppHasTh
                val pppSd = (t.arcsEnabled || t.phaseImbalanceEnabled) && pppHasSd
                addMenuCard(
                    root = root,
                    title = if (es) "Pico de potencia (PPP)" else "Peak power phase (PPP)",
                    trigger = if (es) "Salta si sales del arco, límites o desfase" else "Triggers outside arc, limits or imbalance",
                    selection = if (pppHasCfg) {
                        val stateLbl = if (pppHasTh) (if (es) "Ajustado" else "Configured") else onlySound
                        "$stateLbl · ${if (pppHasSd) toneLabel(t.beepArcTone, es) else noBeep}"
                    } else {
                        unconfigured
                    },
                    state = sectionState(pppTh, pppSd),
                    canToggle = pppHasCfg,
                    checked = (t.arcsEnabled || t.phaseImbalanceEnabled) && pppHasCfg,
                    labelColor = labelColor,
                    onToggle = {
                        if (pppHasCfg) {
                            prefs.warnArcsEnabled = it
                            prefs.warnPhaseImbalanceEnabled = it
                            renderScreen()
                        } else {
                            navigate(AlertScreen.PHASE_PPP)
                        }
                    },
                    onOpen = { navigate(AlertScreen.PHASE_PPP) },
                )
            }
        }
    }

    private fun buildPhaseScreen(root: LinearLayout, t: WarningThresholds, isFp: Boolean) {
        val es = isSpanish()
        val accent = if (isFp) dayPrimaryAccent() else stateColor(SectionState.PARTIAL)
        val tag = if (isFp) (if (es) "FP" else "PP") else "PPP"
        val triggerLine = when (phaseRuleMode) {
            PhaseRuleMode.ARC -> if (es) "Salta si te sales del arco de $tag" else "Triggers outside $tag arc"
            PhaseRuleMode.LIMITS -> if (es) "Salta si se desvía el inicio o el fin" else "Triggers if start or end shifts"
            PhaseRuleMode.DIFF -> if (es) "Evitar descompensación" else "Avoid imbalance"
        }

        addHeader(
            root = root,
            title = if (isFp) (if (es) "Alerta FP" else "PP Alert") else (if (es) "Alerta PPP" else "PPP Alert"),
            triggerLine = triggerLine,
        )

        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(accent, active = false)
            val ruleBar = LinearLayout(this@WarningsActivity).apply { orientation = LinearLayout.HORIZONTAL }
            val rules = listOf(
                Triple(if (es) "Arco" else "Arc", PhaseRuleMode.ARC, accent),
                Triple(if (es) "Límites" else "Limits", PhaseRuleMode.LIMITS, accent),
                Triple(if (es) "Desfase I/D" else "Diff L/R", PhaseRuleMode.DIFF, accent),
            )
            rules.forEachIndexed { idx, (label, mode, color) ->
                ruleBar.addView(
                    modernButton(label, selected = phaseRuleMode == mode, accent = color) {
                        phaseRuleMode = mode
                        renderScreen()
                    }.apply {
                        textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        minWidth = 0; minimumWidth = 0; minimumHeight = 0
                        setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                    },
                    LinearLayout.LayoutParams(0, dpi(32), 1f).apply {
                        if (idx > 0) leftMargin = dpi(3)
                    },
                )
            }
            addFull(ruleBar)
        }, bottomMarginDp = 4)

        val noAlert = if (es) "Sin aviso" else "No alert"
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(accent, active = false)
            when (phaseRuleMode) {
                PhaseRuleMode.ARC -> {
                    val leftPct = if (isFp) t.ppLeftTolerancePct else t.pppLeftTolerancePct
                    val rightPct = if (isFp) t.ppRightTolerancePct else t.pppRightTolerancePct

                    addFull(sectionLabel(if (es) "Fuera del arco: Izq o Der > ±%" else "Outside arc: L or R > ±%", accent))
                    addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.PHASE_FP, t, isFp), heightPx = dpi(44))
                    addFull(compactStepperRow(
                        label = "${if (es) "Izq" else "L"}: ${if (leftPct == 0) "Off" else "±$leftPct%"}",
                        sub = if (leftPct == 0) noAlert else (if (es) "Aviso fuera de ±$leftPct%" else "Alert outside ±$leftPct%"),
                        onMinus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0)
                            else prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100)
                            else prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpLeftTolerancePct = 0 else prefs.warnPppLeftTolerancePct = 0
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Der" else "R"}: ${if (rightPct == 0) "Off" else "±$rightPct%"}",
                        sub = if (rightPct == 0) noAlert else (if (es) "Aviso fuera de ±$rightPct%" else "Alert outside ±$rightPct%"),
                        onMinus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0)
                            else prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100)
                            else prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpRightTolerancePct = 0 else prefs.warnPppRightTolerancePct = 0
                            renderScreen()
                        },
                    ))
                }

                PhaseRuleMode.LIMITS -> {
                    val startDeg = if (isFp) t.ppStartMaxOffsetDeg else t.pppStartMaxOffsetDeg
                    val endDeg = if (isFp) t.ppEndMaxOffsetDeg else t.pppEndMaxOffsetDeg

                    addFull(sectionLabel(if (es) "Límite angular: inicio o fin > °" else "Angle limit: start or end > °", accent))
                    addFull(compactStepperRow(
                        label = "${if (es) "Inicio" else "Start"}: ${if (startDeg == 0) "Off" else "> $startDeg°"}",
                        sub = if (startDeg == 0) noAlert else (if (es) "Aviso si entra > $startDeg°" else "Alert if entry > $startDeg°"),
                        onMinus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg - 5).coerceAtLeast(0)
                            else prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpStartMaxOffsetDeg = (prefs.warnPpStartMaxOffsetDeg + 5).coerceAtMost(90)
                            else prefs.warnPppStartMaxOffsetDeg = (prefs.warnPppStartMaxOffsetDeg + 5).coerceAtMost(90)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpStartMaxOffsetDeg = 0 else prefs.warnPppStartMaxOffsetDeg = 0
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Fin" else "End"}: ${if (endDeg == 0) "Off" else "> $endDeg°"}",
                        sub = if (endDeg == 0) noAlert else (if (es) "Aviso si sale > $endDeg°" else "Alert if exit > $endDeg°"),
                        onMinus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg - 5).coerceAtLeast(0)
                            else prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnArcsEnabled = true
                            if (isFp) prefs.warnPpEndMaxOffsetDeg = (prefs.warnPpEndMaxOffsetDeg + 5).coerceAtMost(90)
                            else prefs.warnPppEndMaxOffsetDeg = (prefs.warnPppEndMaxOffsetDeg + 5).coerceAtMost(90)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpEndMaxOffsetDeg = 0 else prefs.warnPppEndMaxOffsetDeg = 0
                            renderScreen()
                        },
                    ))
                }

                PhaseRuleMode.DIFF -> {
                    val startDiff = if (isFp) t.ppStartMaxDiffDeg else t.pppStartMaxDiffDeg
                    val endDiff = if (isFp) t.ppEndMaxDiffDeg else t.pppEndMaxDiffDeg
                    val arcDiff = if (isFp) t.ppArcMaxDiffDeg else t.pppArcMaxDiffDeg

                    addFull(sectionLabel(if (es) "Evitar descompensación" else "Avoid imbalance", accent))
                    addFull(compactStepperRow(
                        label = "${if (es) "Inicio" else "Start"}: ${if (startDiff == 0) "Off" else "> $startDiff°"}",
                        sub = if (startDiff == 0) noAlert else (if (es) "Desfase entrada > $startDiff°" else "Entry diff > $startDiff°"),
                        onMinus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg - 5).coerceAtLeast(0)
                            else prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpStartMaxDiffDeg = (prefs.warnPpStartMaxDiffDeg + 5).coerceAtMost(90)
                            else prefs.warnPppStartMaxDiffDeg = (prefs.warnPppStartMaxDiffDeg + 5).coerceAtMost(90)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpStartMaxDiffDeg = 0 else prefs.warnPppStartMaxDiffDeg = 0
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Fin" else "End"}: ${if (endDiff == 0) "Off" else "> $endDiff°"}",
                        sub = if (endDiff == 0) noAlert else (if (es) "Desfase salida > $endDiff°" else "Exit diff > $endDiff°"),
                        onMinus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg - 5).coerceAtLeast(0)
                            else prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpEndMaxDiffDeg = (prefs.warnPpEndMaxDiffDeg + 5).coerceAtMost(90)
                            else prefs.warnPppEndMaxDiffDeg = (prefs.warnPppEndMaxDiffDeg + 5).coerceAtMost(90)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpEndMaxDiffDeg = 0 else prefs.warnPppEndMaxDiffDeg = 0
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Arco" else "Arc"}: ${if (arcDiff == 0) "Off" else "> $arcDiff°"}",
                        sub = if (arcDiff == 0) noAlert else (if (es) "Desfase arco > $arcDiff°" else "Arc diff > $arcDiff°"),
                        onMinus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg - 5).coerceAtLeast(0)
                            else prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg - 5).coerceAtLeast(0)
                            renderScreen()
                        },
                        onPlus = {
                            prefs.warnPhaseImbalanceEnabled = true
                            if (isFp) prefs.warnPpArcMaxDiffDeg = (prefs.warnPpArcMaxDiffDeg + 5).coerceAtMost(90)
                            else prefs.warnPppArcMaxDiffDeg = (prefs.warnPppArcMaxDiffDeg + 5).coerceAtMost(90)
                            renderScreen()
                        },
                        onOff = {
                            if (isFp) prefs.warnPpArcMaxDiffDeg = 0 else prefs.warnPppArcMaxDiffDeg = 0
                            renderScreen()
                        },
                    ))
                }
            }
        }, bottomMarginDp = 4)

        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(stateColor(SectionState.COMPLETE), active = false)
            val isDiff = phaseRuleMode == PhaseRuleMode.DIFF
            val beepEnabled = if (isDiff) t.beepPhaseImbalanceEnabled else if (isFp) t.beepArcPpEnabled else t.beepArcPppEnabled
            val tone = if (isDiff) t.beepPhaseImbalanceTone else t.beepArcTone

            val soundHdr = when {
                isDiff && es -> "Sonido desfase"
                isDiff -> "Imbalance sound"
                es -> "Sonido $tag"
                else -> "$tag sound"
            }
            addFull(sectionLabel(soundHdr, stateColor(SectionState.COMPLETE)))
            val row = LinearLayout(this@WarningsActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                alertToggleButton(if (beepEnabled) (if (es) "Pitido ON" else "Beep ON") else (if (es) "Pitido OFF" else "Beep OFF"), beepEnabled) {
                    if (isDiff) prefs.beepPhaseImbalanceEnabled = !beepEnabled
                    else if (isFp) prefs.beepArcPpEnabled = !beepEnabled
                    else prefs.beepArcPppEnabled = !beepEnabled
                    renderScreen()
                }.apply { textSize = 12f; minHeight = dpi(36) },
                LinearLayout.LayoutParams(0, dpi(36), 1f).apply { rightMargin = dpi(3) },
            )
            row.addView(
                toneSelectorButton(toneLabel(tone, es), beepEnabled) {
                    if (isDiff) prefs.beepPhaseImbalanceTone = nextTone(tone)
                    else prefs.beepArcTone = nextTone(tone)
                    renderScreen()
                }.apply { textSize = 12f; minHeight = dpi(36) },
                LinearLayout.LayoutParams(0, dpi(36), 1f).apply { leftMargin = dpi(3); rightMargin = dpi(3) },
            )
            row.addView(
                testToneButton(tone, es).apply { text = "▶"; textSize = 12f; minHeight = dpi(36) },
                LinearLayout.LayoutParams(dpi(46), dpi(36)).apply { leftMargin = dpi(3) },
            )
            addFull(row)
        }, bottomMarginDp = 4)
    }

    private fun compactStepperRow(
        label: String,
        sub: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        onOff: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dpi(4), 0, dpi(4))

        val info = LinearLayout(this@WarningsActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(bodyText(label).apply {
                typeface = Typeface.DEFAULT_BOLD
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(bodyText(sub, quiet = true).apply {
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dpi(4) })

        val gap = dpi(3)
        addView(equalStepButton("−", onMinus).apply { textSize = 13f }, LinearLayout.LayoutParams(dpi(36), dpi(34)).apply { rightMargin = gap })
        addView(equalStepButton("+", onPlus).apply { textSize = 13f }, LinearLayout.LayoutParams(dpi(36), dpi(34)).apply { rightMargin = gap })
        addView(equalStepButton("Off", onOff).apply { textSize = 11.5f }, LinearLayout.LayoutParams(dpi(42), dpi(34)))
    }

    private fun buildPcoScreen(root: LinearLayout, t: WarningThresholds) {
        val es = isSpanish()
        val active = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
        addHeader(root, if (es) "Alerta PCO" else "PCO Alert", if (es) "Salta si supera ±mm en Izq o Der" else "Triggers above ±mm on L or R")
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(stateColor(SectionState.COMPLETE), active = active)
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.PCO, t), heightPx = dpi(44))
            val lLbl = if (es) "Izq" else "L"
            val rLbl = if (es) "Der" else "R"
            addFull(thresholdTitle(if (t.pcoLeftMaxMm == 0) "$lLbl: Off" else "$lLbl: > ±${t.pcoLeftMaxMm} mm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnPcoEnabled = true; prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPcoEnabled = true; prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); renderScreen() },
                onResetZero = { prefs.warnPcoLeftMaxMm = 0; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.pcoRightMaxMm == 0) "$rLbl: Off" else "$rLbl: > ±${t.pcoRightMaxMm} mm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnPcoEnabled = true; prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnPcoEnabled = true; prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); renderScreen() },
                onResetZero = { prefs.warnPcoRightMaxMm = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPcoEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepPcoEnabled) {
                prefs.beepPcoEnabled = !t.beepPcoEnabled; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepPcoTone, es)}", t.beepPcoEnabled) {
                prefs.beepPcoTone = nextTone(t.beepPcoTone); renderScreen()
            })
            addFull(testToneButton(t.beepPcoTone, es))
        })
    }

    private fun buildBalanceScreen(root: LinearLayout, t: WarningThresholds) {
        val es = isSpanish()
        val active = t.balanceEnabled && t.balanceMaxImbalancePct > 0
        addHeader(root, if (es) "Alerta Balance" else "Balance Alert", if (es) "Salta si el desvío supera %" else "Triggers if imbalance exceeds %")
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(stateColor(SectionState.COMPLETE), active = active)
            addFull(AlertRangePreviewView(this@WarningsActivity, AlertScreen.BALANCE, t), heightPx = dpi(44))
            val devLbl = if (es) "Desvío" else "Imbalance"
            addFull(thresholdTitle(if (t.balanceMaxImbalancePct == 0) "$devLbl: Off" else "$devLbl: > ${t.balanceMaxImbalancePct} %"))
            addFull(thresholdControls(
                onMinus = { prefs.warnBalanceEnabled = true; prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnBalanceEnabled = true; prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); renderScreen() },
                onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepBalanceEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepBalanceEnabled) {
                prefs.beepBalanceEnabled = !t.beepBalanceEnabled; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepBalanceTone, es)}", t.beepBalanceEnabled) {
                prefs.beepBalanceTone = nextTone(t.beepBalanceTone); renderScreen()
            })
            addFull(testToneButton(t.beepBalanceTone, es))
        })
    }

    private fun buildCadenceScreen(root: LinearLayout, t: WarningThresholds) {
        val es = isSpanish()
        val active = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
        addHeader(root, if (es) "Alerta Cadencia" else "Cadence Alert", if (es) "Salta fuera del rango mín.–máx." else "Triggers outside min–max range")
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(stateColor(SectionState.COMPLETE), active = active)
            val minLbl = if (es) "Mínima" else "Min"
            val maxLbl = if (es) "Máxima" else "Max"
            addFull(thresholdTitle(if (t.cadenceMinRpm == 0) "$minLbl: Off" else "$minLbl: < ${t.cadenceMinRpm} rpm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); renderScreen() },
                onPlus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); renderScreen() },
                onResetZero = { prefs.warnCadenceMinRpm = 0; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.cadenceMaxRpm == 0) "$maxLbl: Off" else "$maxLbl: > ${t.cadenceMaxRpm} rpm"))
            addFull(thresholdControls(
                onMinus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); renderScreen() },
                onPlus = { prefs.warnCadenceEnabled = true; prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); renderScreen() },
                onResetZero = { prefs.warnCadenceMaxRpm = 0; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepCadenceEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepCadenceEnabled) {
                prefs.beepCadenceEnabled = !t.beepCadenceEnabled; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepCadenceTone, es)}", t.beepCadenceEnabled) {
                prefs.beepCadenceTone = nextTone(t.beepCadenceTone); renderScreen()
            })
            addFull(testToneButton(t.beepCadenceTone, es))
        })
    }

    private fun buildPowerScreen(root: LinearLayout, t: WarningThresholds) {
        val es = isSpanish()
        addHeader(root, if (es) "Alerta Potencia" else "Power Alert", if (es) "Salta al superar el tope de W" else "Triggers above W limit")
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(dayPrimaryAccent(), active = t.powerAlertEnabled)
            addFull(thresholdTitle("${if (es) "Máximo" else "Max"}: ${t.powerMaxWatts} W"))
            addFull(thresholdControls(
                onMinus = { prefs.powerAlertEnabled = true; prefs.powerMaxWatts = (prefs.powerMaxWatts - 5).coerceIn(50, 1500); renderScreen() },
                onPlus = { prefs.powerAlertEnabled = true; prefs.powerMaxWatts = (prefs.powerMaxWatts + 5).coerceIn(50, 1500); renderScreen() },
                onResetZero = { prefs.powerMaxWatts = 50; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPowerEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepPowerEnabled) {
                prefs.beepPowerEnabled = !t.beepPowerEnabled; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepPowerTone, es)}", t.beepPowerEnabled) {
                prefs.beepPowerTone = nextTone(t.beepPowerTone); renderScreen()
            })
            addFull(testToneButton(t.beepPowerTone, es))
        })
    }

    private fun buildHrScreen(root: LinearLayout, t: WarningThresholds) {
        val es = isSpanish()
        val unit = if (es) "ppm" else "bpm"
        addHeader(root, if (es) "Alerta FC" else "HR Alert", if (es) "Salta al superar el tope de ppm" else "Triggers above bpm limit")
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = submenuCardBackground(dayPrimaryAccent(), active = t.hrAlertEnabled)
            addFull(thresholdTitle("${if (es) "Máximo" else "Max"}: ${t.hrMaxBpm} $unit"))
            addFull(thresholdControls(
                onMinus = { prefs.hrAlertEnabled = true; prefs.hrMaxBpm = (prefs.hrMaxBpm - 1).coerceIn(80, 230); renderScreen() },
                onPlus = { prefs.hrAlertEnabled = true; prefs.hrMaxBpm = (prefs.hrMaxBpm + 1).coerceIn(80, 230); renderScreen() },
                onResetZero = { prefs.hrMaxBpm = 80; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepHrEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepHrEnabled) {
                prefs.beepHrEnabled = !t.beepHrEnabled; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepHrTone, es)}", t.beepHrEnabled) {
                prefs.beepHrTone = nextTone(t.beepHrTone); renderScreen()
            })
            addFull(testToneButton(t.beepHrTone, es))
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
        trigger: String,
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
                val row = circleOptionRow(
                    title,
                    checked,
                    if (state != SectionState.OFF) accent else labelColor,
                ) { onToggle(!checked) }.apply {
                    alpha = if (canToggle) 1f else 0.7f
                    (getChildAt(1) as? TextView)?.apply {
                        setTextColor(labelColor)
                        typeface = Typeface.DEFAULT_BOLD
                        textSize = 14.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                }
                addFull(row)
                addFull(hintText(trigger))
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
        textSize = 13f
        setTextColor(color)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dpi(1), 0, dpi(3))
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

    private fun testToneButton(tone: AlertToneProfile, es: Boolean): Button =
        modernButton(
            if (tone == AlertToneProfile.OFF) (if (es) "Sin tono" else "No tone") else (if (es) "▶ Probar tono" else "▶ Test tone"),
            selected = false,
            accent = dayPrimaryAccent(),
        ) {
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

    private inner class AlertRangePreviewView(
        context: Context,
        private val screen: AlertScreen,
        private val t: WarningThresholds,
        private val isFpTarget: Boolean = true,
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
            val es = isSpanish()
            rect.set(0f, 0f, w, h)
            fill.color = theme.background; canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
            stroke.color = inactiveCardBorder(); stroke.strokeWidth = dp(1.5f); canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)

            val halfW = (w - dp(18f)) * 0.5f
            val barY = h * 0.58f
            val barH = h * 0.22f
            val leftBar = RectF(dp(8f), barY, dp(8f) + halfW, barY + barH)
            val rightBar = RectF(w - dp(8f) - halfW, barY, w - dp(8f), barY + barH)

            fill.color = theme.surface
            canvas.drawRoundRect(leftBar, dp(3f), dp(3f), fill)
            canvas.drawRoundRect(rightBar, dp(3f), dp(3f), fill)

            val lLbl = if (es) "Izq" else "L"
            val rLbl = if (es) "Der" else "R"
            val (leftFrac, rightFrac, summary) = when (screen) {
                AlertScreen.PCO -> Triple(
                    t.pcoLeftMaxMm.coerceIn(0, 20) / 20f,
                    t.pcoRightMaxMm.coerceIn(0, 20) / 20f,
                    "$lLbl ±${t.pcoLeftMaxMm} · $rLbl ±${t.pcoRightMaxMm} mm",
                )
                AlertScreen.PHASE_FP, AlertScreen.PHASE_PPP -> {
                    val l = if (isFpTarget) t.ppLeftTolerancePct else t.pppLeftTolerancePct
                    val r = if (isFpTarget) t.ppRightTolerancePct else t.pppRightTolerancePct
                    Triple(
                        l.coerceIn(0, 100) / 100f,
                        r.coerceIn(0, 100) / 100f,
                        "$lLbl ±$l% · $rLbl ±$r%",
                    )
                }
                AlertScreen.BALANCE -> {
                    val f = t.balanceMaxImbalancePct.coerceIn(0, 25) / 25f
                    Triple(f, f, "${if (es) "Desvío" else "Imbalance"} ±${t.balanceMaxImbalancePct}%")
                }
                else -> Triple(0.5f, 0.5f, if (es) "Umbral activo" else "Threshold active")
            }

            val activeColor = stateColor(SectionState.COMPLETE)
            if (leftFrac > 0f) {
                fill.color = activeColor
                canvas.drawRoundRect(
                    RectF(leftBar.right - leftBar.width() * min(1f, leftFrac), leftBar.top, leftBar.right, leftBar.bottom),
                    dp(3f), dp(3f), fill,
                )
            }
            if (rightFrac > 0f) {
                fill.color = activeColor
                canvas.drawRoundRect(
                    RectF(rightBar.left, rightBar.top, rightBar.left + rightBar.width() * min(1f, rightFrac), rightBar.bottom),
                    dp(3f), dp(3f), fill,
                )
            }
            text.typeface = Typeface.DEFAULT_BOLD; text.textSize = dp(11f); text.color = theme.text
            canvas.drawText(summary, dp(10f), h * 0.36f, text)
        }
    }
}