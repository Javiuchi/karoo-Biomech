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
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideProfile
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
    private var activeProfile: RideProfile = RideProfile.ROAD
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
        activeProfile = prefs.activeRideProfile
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

    private fun selectProfile(profile: RideProfile) {
        activeProfile = profile
        prefs.applyRideProfile(profile)
        renderScreen(resetScroll = false)
    }

    private fun currentThresholds(): WarningThresholds =
        prefs.warningThresholdsForProfile(activeProfile)

    private fun mutateCurrentThresholds(transform: (WarningThresholds) -> WarningThresholds) {
        val updated = transform(currentThresholds())
        prefs.saveWarningThresholds(activeProfile, updated)
        if (prefs.activeRideProfile == activeProfile) {
            prefs.applyRideProfile(activeProfile)
        }
    }

    private fun profileHasConfiguredAlerts(profile: RideProfile): Boolean {
        val t = prefs.warningThresholdsForProfile(profile)
        val hasPower = t.powerAlertEnabled && t.powerMaxWatts > 0
        val hasHr = t.hrAlertEnabled && t.hrMaxBpm > 0
        val hasPco = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
        val hasBalance = t.balanceEnabled && t.balanceMaxImbalancePct > 0
        val hasCadence = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
        val hasPhaseTh = t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 ||
            t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 ||
            t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0 ||
            t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0 ||
            t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0 ||
            t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0
        val hasPhase = (t.arcsEnabled || t.phaseImbalanceEnabled) && hasPhaseTh
        return hasPower || hasHr || hasPco || hasBalance || hasCadence || hasPhase
    }

    private fun renderScreen(resetScroll: Boolean = false) {
        val prevY = if (resetScroll) 0 else (scrollView?.scrollY ?: 0)
        val theme = uiTheme()
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(theme.background)
            addView(buildScreenContent())
        }
        scrollView = scroll
        setContentView(scroll)
        scroll.post {
            if (resetScroll || prevY <= 0) {
                scroll.scrollTo(0, 0)
            } else {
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

    private fun configuredDotColor(): Int =
        if (isNight()) Color.rgb(132, 210, 255) else Color.rgb(28, 118, 184)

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
        val t = currentThresholds()
        val root = vertical().apply {
            clipToPadding = false
            clipChildren = false
            setPadding(dpi(10), dpi(10), dpi(10), dpi(10))
        }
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
        val es = isSpanish()
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), highlightCardBorder())
            }
            val top = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(
                titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            top.addView(
                TextView(this@WarningsActivity).apply {
                    text = activeProfile.badge(es)
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(configuredDotColor())
                    setPadding(dpi(7), dpi(2), dpi(7), dpi(2))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (night) Color.rgb(24, 52, 82) else Color.rgb(220, 234, 248))
                    }
                },
            )
            addFull(top)
            addFull(hintText(triggerLine))
        }, bottomMarginDp = 4)
    }

    private fun addHeaderWithProfilesAndTabs(
        root: LinearLayout,
        title: String,
        labelColor: Int,
        es: Boolean,
    ) {
        val night = isNight()
        val accent = dayPrimaryAccent()
        val profileBorder = highlightCardBorder()
        val dotColor = configuredDotColor()
        val tabs = listOf(
            Triple(if (es) "Esfuerzo" else "Effort", AlertTab.ESFUERZO, accent),
            Triple(if (es) "Simetría" else "Symmetry", AlertTab.SIMETRIA, stateColor(SectionState.COMPLETE)),
            Triple(if (es) "Fases" else "Phases", AlertTab.FASES, stateColor(SectionState.PARTIAL)),
        )

        // Bloque 1: Título, badge de perfil y pasos
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (night) Color.rgb(16, 22, 34) else Color.rgb(234, 240, 247))
                setStroke(max(2, dpi(2)), profileBorder)
            }
            val top = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(
                titleText(title).apply { textSize = 19f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            top.addView(
                TextView(this@WarningsActivity).apply {
                    text = activeProfile.badge(es)
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(dotColor)
                    setPadding(dpi(7), dpi(2), dpi(7), dpi(2))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (night) Color.rgb(24, 52, 82) else Color.rgb(220, 234, 248))
                    }
                },
            )
            addFull(top)
            addFull(
                bodyText(
                    if (es) {
                        "1. Selecciona el perfil a usar.\n2. Configura alarmas por perfil."
                    } else {
                        "1. Select the profile to use.\n2. Configure alerts per profile."
                    },
                    quiet = true,
                ).apply {
                    textSize = 11f
                    maxLines = 2
                    setLineSpacing(dp(2f), 1f)
                    setPadding(0, dpi(3), 0, 0)
                },
            )
        }, bottomMarginDp = 4)

        // Bloque 2: Selector de perfiles
        root.addCard(cardContainer(accentBorder = false).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(if (night) Color.rgb(20, 28, 42) else Color.rgb(240, 244, 249))
                setStroke(max(1, dpi(1)), inactiveCardBorder())
            }
            val rowA = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dpi(4))
            }
            val rowB = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            RideProfile.entries.forEachIndexed { idx, profile ->
                val selected = profile == activeProfile
                val hasAlerts = profileHasConfiguredAlerts(profile)
                val marker = if (hasAlerts) " •" else ""
                val btn = modernButton(
                    text = "${profile.label(es)} [${profile.badge(es)}]$marker",
                    selected = false,
                    accent = profileBorder,
                ) {
                    selectProfile(profile)
                }.apply {
                    textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(3), dpi(4), dpi(3))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(
                            when {
                                selected && night -> Color.rgb(22, 36, 54)
                                selected -> Color.rgb(224, 236, 248)
                                night -> Color.rgb(17, 23, 35)
                                else -> Color.rgb(242, 245, 250)
                            },
                        )
                        setStroke(
                            if (selected) max(2, dpi(2)) else max(1, dpi(1)),
                            if (selected) profileBorder else inactiveCardBorder(),
                        )
                    }
                    setTextColor(
                        when {
                            selected || hasAlerts -> dotColor
                            else -> labelColor
                        },
                    )
                }
                val lp = LinearLayout.LayoutParams(0, dpi(32), 1f).apply {
                    if (idx % 2 == 0) rightMargin = dpi(3) else leftMargin = dpi(3)
                }
                if (idx < 2) rowA.addView(btn, lp) else rowB.addView(btn, lp)
            }
            addFull(rowA)
            addFull(rowB)
        }, bottomMarginDp = 4)

        // Bloque 3: Pestañas de categorías de alarmas
        root.addCard(cardContainer(accentBorder = false).apply {
            setPadding(dpi(6), dpi(5), dpi(6), dpi(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(if (night) Color.rgb(20, 28, 42) else Color.rgb(240, 244, 249))
                setStroke(max(1, dpi(1)), inactiveCardBorder())
            }
            val barFrame = LinearLayout(this@WarningsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpi(3), dpi(3), dpi(3), dpi(3))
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
        addHeaderWithProfilesAndTabs(
            root = root,
            title = if (es) "ALERTAS" else "ALERTS",
            labelColor = labelColor,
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
                    onToggle = { enabled ->
                        if (pwrHasCfg) {
                            mutateCurrentThresholds { it.copy(powerAlertEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (hrHasCfg) {
                            mutateCurrentThresholds { it.copy(hrAlertEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (pcoHasCfg) {
                            mutateCurrentThresholds { it.copy(pcoEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (balHasCfg) {
                            mutateCurrentThresholds { it.copy(balanceEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (cadHasCfg) {
                            mutateCurrentThresholds { it.copy(cadenceEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (fpHasCfg) {
                            mutateCurrentThresholds { it.copy(arcsEnabled = enabled, phaseImbalanceEnabled = enabled) }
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
                    onToggle = { enabled ->
                        if (pppHasCfg) {
                            mutateCurrentThresholds { it.copy(arcsEnabled = enabled, phaseImbalanceEnabled = enabled) }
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
                            mutateCurrentThresholds { cur ->
                                val next = (if (isFp) cur.ppLeftTolerancePct else cur.pppLeftTolerancePct) - 5
                                val clamped = next.coerceIn(0, 100)
                                if (isFp) cur.copy(arcsEnabled = true, ppLeftTolerancePct = clamped)
                                else cur.copy(arcsEnabled = true, pppLeftTolerancePct = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val next = (if (isFp) cur.ppLeftTolerancePct else cur.pppLeftTolerancePct) + 5
                                val clamped = next.coerceIn(0, 100)
                                if (isFp) cur.copy(arcsEnabled = true, ppLeftTolerancePct = clamped)
                                else cur.copy(arcsEnabled = true, pppLeftTolerancePct = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppLeftTolerancePct = 0) else cur.copy(pppLeftTolerancePct = 0)
                            }
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Der" else "R"}: ${if (rightPct == 0) "Off" else "±$rightPct%"}",
                        sub = if (rightPct == 0) noAlert else (if (es) "Aviso fuera de ±$rightPct%" else "Alert outside ±$rightPct%"),
                        onMinus = {
                            mutateCurrentThresholds { cur ->
                                val next = (if (isFp) cur.ppRightTolerancePct else cur.pppRightTolerancePct) - 5
                                val clamped = next.coerceIn(0, 100)
                                if (isFp) cur.copy(arcsEnabled = true, ppRightTolerancePct = clamped)
                                else cur.copy(arcsEnabled = true, pppRightTolerancePct = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val next = (if (isFp) cur.ppRightTolerancePct else cur.pppRightTolerancePct) + 5
                                val clamped = next.coerceIn(0, 100)
                                if (isFp) cur.copy(arcsEnabled = true, ppRightTolerancePct = clamped)
                                else cur.copy(arcsEnabled = true, pppRightTolerancePct = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppRightTolerancePct = 0) else cur.copy(pppRightTolerancePct = 0)
                            }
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
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppStartMaxOffsetDeg else cur.pppStartMaxOffsetDeg) - 5).coerceIn(0, 90)
                                if (isFp) cur.copy(arcsEnabled = true, ppStartMaxOffsetDeg = clamped)
                                else cur.copy(arcsEnabled = true, pppStartMaxOffsetDeg = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppStartMaxOffsetDeg else cur.pppStartMaxOffsetDeg) + 5).coerceIn(0, 90)
                                if (isFp) cur.copy(arcsEnabled = true, ppStartMaxOffsetDeg = clamped)
                                else cur.copy(arcsEnabled = true, pppStartMaxOffsetDeg = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppStartMaxOffsetDeg = 0) else cur.copy(pppStartMaxOffsetDeg = 0)
                            }
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Fin" else "End"}: ${if (endDeg == 0) "Off" else "> $endDeg°"}",
                        sub = if (endDeg == 0) noAlert else (if (es) "Aviso si sale > $endDeg°" else "Alert if exit > $endDeg°"),
                        onMinus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppEndMaxOffsetDeg else cur.pppEndMaxOffsetDeg) - 5).coerceIn(0, 90)
                                if (isFp) cur.copy(arcsEnabled = true, ppEndMaxOffsetDeg = clamped)
                                else cur.copy(arcsEnabled = true, pppEndMaxOffsetDeg = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppEndMaxOffsetDeg else cur.pppEndMaxOffsetDeg) + 5).coerceIn(0, 90)
                                if (isFp) cur.copy(arcsEnabled = true, ppEndMaxOffsetDeg = clamped)
                                else cur.copy(arcsEnabled = true, pppEndMaxOffsetDeg = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppEndMaxOffsetDeg = 0) else cur.copy(pppEndMaxOffsetDeg = 0)
                            }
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
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppStartMaxDiffDeg else cur.pppStartMaxDiffDeg) - 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppStartMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppStartMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppStartMaxDiffDeg else cur.pppStartMaxDiffDeg) + 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppStartMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppStartMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppStartMaxDiffDeg = 0) else cur.copy(pppStartMaxDiffDeg = 0)
                            }
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Fin" else "End"}: ${if (endDiff == 0) "Off" else "> $endDiff°"}",
                        sub = if (endDiff == 0) noAlert else (if (es) "Desfase salida > $endDiff°" else "Exit diff > $endDiff°"),
                        onMinus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppEndMaxDiffDeg else cur.pppEndMaxDiffDeg) - 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppEndMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppEndMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppEndMaxDiffDeg else cur.pppEndMaxDiffDeg) + 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppEndMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppEndMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppEndMaxDiffDeg = 0) else cur.copy(pppEndMaxDiffDeg = 0)
                            }
                            renderScreen()
                        },
                    ))
                    addFull(compactStepperRow(
                        label = "${if (es) "Arco" else "Arc"}: ${if (arcDiff == 0) "Off" else "> $arcDiff°"}",
                        sub = if (arcDiff == 0) noAlert else (if (es) "Desfase arco > $arcDiff°" else "Arc diff > $arcDiff°"),
                        onMinus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppArcMaxDiffDeg else cur.pppArcMaxDiffDeg) - 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppArcMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppArcMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onPlus = {
                            mutateCurrentThresholds { cur ->
                                val clamped = ((if (isFp) cur.ppArcMaxDiffDeg else cur.pppArcMaxDiffDeg) + 5).coerceIn(0, 90)
                                if (isFp) cur.copy(phaseImbalanceEnabled = true, ppArcMaxDiffDeg = clamped)
                                else cur.copy(phaseImbalanceEnabled = true, pppArcMaxDiffDeg = clamped)
                            }
                            renderScreen()
                        },
                        onOff = {
                            mutateCurrentThresholds { cur ->
                                if (isFp) cur.copy(ppArcMaxDiffDeg = 0) else cur.copy(pppArcMaxDiffDeg = 0)
                            }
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
                    mutateCurrentThresholds { cur ->
                        when {
                            isDiff -> cur.copy(beepPhaseImbalanceEnabled = !beepEnabled)
                            isFp -> cur.copy(beepArcPpEnabled = !beepEnabled)
                            else -> cur.copy(beepArcPppEnabled = !beepEnabled)
                        }
                    }
                    renderScreen()
                }.apply { textSize = 12f; minHeight = dpi(36) },
                LinearLayout.LayoutParams(0, dpi(36), 1f).apply { rightMargin = dpi(3) },
            )
            row.addView(
                toneSelectorButton(toneLabel(tone, es), beepEnabled) {
                    val next = nextTone(tone)
                    mutateCurrentThresholds { cur ->
                        if (isDiff) cur.copy(beepPhaseImbalanceTone = next) else cur.copy(beepArcTone = next)
                    }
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
                onMinus = { mutateCurrentThresholds { it.copy(pcoEnabled = true, pcoLeftMaxMm = (it.pcoLeftMaxMm - 1).coerceIn(0, 20)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(pcoEnabled = true, pcoLeftMaxMm = (it.pcoLeftMaxMm + 1).coerceIn(0, 20)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(pcoLeftMaxMm = 0) }; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.pcoRightMaxMm == 0) "$rLbl: Off" else "$rLbl: > ±${t.pcoRightMaxMm} mm"))
            addFull(thresholdControls(
                onMinus = { mutateCurrentThresholds { it.copy(pcoEnabled = true, pcoRightMaxMm = (it.pcoRightMaxMm - 1).coerceIn(0, 20)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(pcoEnabled = true, pcoRightMaxMm = (it.pcoRightMaxMm + 1).coerceIn(0, 20)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(pcoRightMaxMm = 0) }; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPcoEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepPcoEnabled) {
                mutateCurrentThresholds { it.copy(beepPcoEnabled = !it.beepPcoEnabled) }; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepPcoTone, es)}", t.beepPcoEnabled) {
                mutateCurrentThresholds { it.copy(beepPcoTone = nextTone(it.beepPcoTone)) }; renderScreen()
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
                onMinus = { mutateCurrentThresholds { it.copy(balanceEnabled = true, balanceMaxImbalancePct = (it.balanceMaxImbalancePct - 1).coerceIn(0, 25)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(balanceEnabled = true, balanceMaxImbalancePct = (it.balanceMaxImbalancePct + 1).coerceIn(0, 25)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(balanceMaxImbalancePct = 0) }; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepBalanceEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepBalanceEnabled) {
                mutateCurrentThresholds { it.copy(beepBalanceEnabled = !it.beepBalanceEnabled) }; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepBalanceTone, es)}", t.beepBalanceEnabled) {
                mutateCurrentThresholds { it.copy(beepBalanceTone = nextTone(it.beepBalanceTone)) }; renderScreen()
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
                onMinus = { mutateCurrentThresholds { it.copy(cadenceEnabled = true, cadenceMinRpm = (it.cadenceMinRpm - 1).coerceIn(0, 130)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(cadenceEnabled = true, cadenceMinRpm = (it.cadenceMinRpm + 1).coerceIn(0, 130)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(cadenceMinRpm = 0) }; renderScreen() },
            ))
            addFull(thresholdTitle(if (t.cadenceMaxRpm == 0) "$maxLbl: Off" else "$maxLbl: > ${t.cadenceMaxRpm} rpm"))
            addFull(thresholdControls(
                onMinus = { mutateCurrentThresholds { it.copy(cadenceEnabled = true, cadenceMaxRpm = (it.cadenceMaxRpm - 1).coerceIn(50, 180)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(cadenceEnabled = true, cadenceMaxRpm = (it.cadenceMaxRpm + 1).coerceIn(50, 180)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(cadenceMaxRpm = 0) }; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepCadenceEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepCadenceEnabled) {
                mutateCurrentThresholds { it.copy(beepCadenceEnabled = !it.beepCadenceEnabled) }; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepCadenceTone, es)}", t.beepCadenceEnabled) {
                mutateCurrentThresholds { it.copy(beepCadenceTone = nextTone(it.beepCadenceTone)) }; renderScreen()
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
                onMinus = { mutateCurrentThresholds { it.copy(powerAlertEnabled = true, powerMaxWatts = (it.powerMaxWatts - 5).coerceIn(50, 1500)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(powerAlertEnabled = true, powerMaxWatts = (it.powerMaxWatts + 5).coerceIn(50, 1500)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(powerMaxWatts = 50) }; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepPowerEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepPowerEnabled) {
                mutateCurrentThresholds { it.copy(beepPowerEnabled = !it.beepPowerEnabled) }; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepPowerTone, es)}", t.beepPowerEnabled) {
                mutateCurrentThresholds { it.copy(beepPowerTone = nextTone(it.beepPowerTone)) }; renderScreen()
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
                onMinus = { mutateCurrentThresholds { it.copy(hrAlertEnabled = true, hrMaxBpm = (it.hrMaxBpm - 1).coerceIn(80, 230)) }; renderScreen() },
                onPlus = { mutateCurrentThresholds { it.copy(hrAlertEnabled = true, hrMaxBpm = (it.hrMaxBpm + 1).coerceIn(80, 230)) }; renderScreen() },
                onResetZero = { mutateCurrentThresholds { it.copy(hrMaxBpm = 80) }; renderScreen() },
            ))
            addFull(alertToggleButton(if (t.beepHrEnabled) (if (es) "Pitido: ON" else "Beep: ON") else (if (es) "Pitido: OFF" else "Beep: OFF"), t.beepHrEnabled) {
                mutateCurrentThresholds { it.copy(beepHrEnabled = !it.beepHrEnabled) }; renderScreen()
            })
            addFull(toneSelectorButton("${if (es) "Tono" else "Tone"}: ${toneLabel(t.beepHrTone, es)}", t.beepHrEnabled) {
                mutateCurrentThresholds { it.copy(beepHrTone = nextTone(it.beepHrTone)) }; renderScreen()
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