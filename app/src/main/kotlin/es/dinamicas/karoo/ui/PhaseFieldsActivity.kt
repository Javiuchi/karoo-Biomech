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
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.BalanceDisplayMode
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.PowerDialMode
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max
import kotlin.math.min

private enum class PhaseSection {
    PREVIEW,
    CRANKS,
    CENTER_MODES,
    FTP,
    GENERAL_PP,
    PEAK_PPP,
}

/** Configuración desplegable independiente para Ciclo Dinámico (6L) y Fase / Dinámica (4L). */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var isFourLineMode: Boolean = false
    private var expandedSection: PhaseSection? = PhaseSection.PREVIEW
    private var expandedMode: CrankCenterMode? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        isFourLineMode = intent.getBooleanExtra(EXTRA_LAYOUT_4L, false)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun currentConfig(): PhaseDisplayConfig =
        if (isFourLineMode) prefs.phase4LDisplayConfig() else prefs.phaseDisplayConfig()

    private var showCranksProp: Boolean
        get() = if (isFourLineMode) prefs.showCranks4L else prefs.showCranks
        set(v) {
            if (isFourLineMode) prefs.showCranks4L = v else prefs.showCranks = v
        }

    private var showLrLabelsProp: Boolean
        get() = if (isFourLineMode) prefs.showLeftRightLabels4L else prefs.showLeftRightLabels
        set(v) {
            if (isFourLineMode) prefs.showLeftRightLabels4L = v else prefs.showLeftRightLabels = v
        }

    private var centerModeProp: CrankCenterMode
        get() = if (isFourLineMode) prefs.crankCenterMode4L else prefs.crankCenterMode
        set(v) {
            if (isFourLineMode) prefs.crankCenterMode4L = v else prefs.crankCenterMode = v
        }

    private var powerDialProp: PowerDialMode
        get() = if (isFourLineMode) prefs.powerDialMode4L else prefs.powerDialMode
        set(v) {
            if (isFourLineMode) prefs.powerDialMode4L = v else prefs.powerDialMode = v
        }

    private var balanceModeProp: BalanceDisplayMode
        get() = if (isFourLineMode) prefs.balanceDisplayMode4L else prefs.balanceDisplayMode
        set(v) {
            if (isFourLineMode) prefs.balanceDisplayMode4L = v else prefs.balanceDisplayMode = v
        }

    private var powerAutoLoopProp: Boolean
        get() = if (isFourLineMode) prefs.powerAutoLoop4L else prefs.powerAutoLoop
        set(v) {
            if (isFourLineMode) prefs.powerAutoLoop4L = v else prefs.powerAutoLoop = v
        }

    private var balanceAutoLoopProp: Boolean
        get() = if (isFourLineMode) prefs.balanceAutoLoop4L else prefs.balanceAutoLoop
        set(v) {
            if (isFourLineMode) prefs.balanceAutoLoop4L = v else prefs.balanceAutoLoop = v
        }

    private var autoLoopSecProp: Int
        get() = if (isFourLineMode) prefs.autoLoopSeconds4L else prefs.autoLoopSeconds
        set(v) {
            if (isFourLineMode) prefs.autoLoopSeconds4L = v else prefs.autoLoopSeconds = v
        }

    private var showNowPpProp: Boolean
        get() = if (isFourLineMode) prefs.showNowPp4L else prefs.showNowPp
        set(v) {
            if (isFourLineMode) prefs.showNowPp4L = v else prefs.showNowPp = v
        }

    private var showNowPpRangeProp: Boolean
        get() = if (isFourLineMode) prefs.showNowPpRange4L else prefs.showNowPpRange
        set(v) {
            if (isFourLineMode) prefs.showNowPpRange4L = v else prefs.showNowPpRange = v
        }

    private var showNowPppProp: Boolean
        get() = if (isFourLineMode) prefs.showNowPpp4L else prefs.showNowPpp
        set(v) {
            if (isFourLineMode) prefs.showNowPpp4L = v else prefs.showNowPpp = v
        }

    private var showNowPppRangeProp: Boolean
        get() = if (isFourLineMode) prefs.showNowPppRange4L else prefs.showNowPppRange
        set(v) {
            if (isFourLineMode) prefs.showNowPppRange4L = v else prefs.showNowPppRange = v
        }

    private var showAvgPpProp: Boolean
        get() = if (isFourLineMode) prefs.showAvgPp4L else prefs.showAvgPp
        set(v) {
            if (isFourLineMode) prefs.showAvgPp4L = v else prefs.showAvgPp = v
        }

    private var showAvgPpRangeProp: Boolean
        get() = if (isFourLineMode) prefs.showAvgPpRange4L else prefs.showAvgPpRange
        set(v) {
            if (isFourLineMode) prefs.showAvgPpRange4L = v else prefs.showAvgPpRange = v
        }

    private var showAvgPppProp: Boolean
        get() = if (isFourLineMode) prefs.showAvgPpp4L else prefs.showAvgPpp
        set(v) {
            if (isFourLineMode) prefs.showAvgPpp4L = v else prefs.showAvgPpp = v
        }

    private var showAvgPppRangeProp: Boolean
        get() = if (isFourLineMode) prefs.showAvgPppRange4L else prefs.showAvgPppRange
        set(v) {
            if (isFourLineMode) prefs.showAvgPppRange4L = v else prefs.showAvgPppRange = v
        }

    private fun activeBlockBg(accent: Int): Int {
        val night = isNight()
        if (!night) {
            return if (accent == Color.rgb(255, 145, 0)) {
                Color.rgb(255, 236, 210)
            } else {
                Color.rgb(212, 244, 255)
            }
        }
        return if (accent == Color.rgb(255, 145, 0)) {
            Color.rgb(58, 33, 8)
        } else {
            Color.rgb(10, 40, 60)
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val night = isNight()
        val labelColor = uiTheme().text
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)
        val cfg = currentConfig()

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(if (isFourLineMode) "FASE / DINÁMICA (4L)" else "CICLO DINÁMICO (6L)"))
            if (isFourLineMode) {
                val activeCount = cfg.activeMetricBlocksCount
                val exceeds = activeCount > PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS
                addFull(
                    bodyText(
                        if (exceeds) {
                            "Aviso: tienes $activeCount bloques activos. En 4 líneas, activar más de " +
                                "${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques oculta las gráficas para mantener la legibilidad."
                        } else {
                            "En 4 líneas el espacio es reducido: mantén un máximo de " +
                                "${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques de datos activos para conservar las gráficas; si activas todos, las gráficas no saldrán."
                        },
                        quiet = !exceeds,
                    ).apply {
                        if (exceeds) {
                            setTextColor(uiTheme().warning)
                            typeface = Typeface.DEFAULT_BOLD
                        }
                        setPadding(0, dpi(2), 0, dpi(2))
                    },
                )
            }
        }
        root.addCard(topCard)

        addSectionBlock(
            root = root,
            section = PhaseSection.PREVIEW,
            title = "Vista previa de pantalla",
            summary = if (isFourLineMode) {
                val blocks = cfg.activeMetricBlocksCount
                if (blocks > PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS || !cfg.showCranks) {
                    "Modo solo texto ($blocks bloques)"
                } else {
                    "Gráficas + $blocks bloques"
                }
            } else {
                "${cfg.activeMetricBlocksCount} bloques activos · ${if (cfg.showCranks) "Con diales" else "Sin diales"}"
            },
            accent = cyan,
            hasActiveOption = false,
        ) { box ->
            val previewH = if (isFourLineMode) dpi(168) else dpi(236)
            box.addFull(
                LayoutPreviewView(this, cfg, isFourLineMode),
                heightPx = previewH,
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.CRANKS,
            title = "Diales de biela",
            summary = if (showCranksProp) {
                if (showLrLabelsProp) "Visibles · Etiquetas I/D ON" else "Visibles · Etiquetas I/D OFF"
            } else {
                "Ocultos"
            },
            accent = cyan,
            hasActiveOption = showCranksProp,
        ) { box ->
            box.addFull(
                optionBlock(
                    label = "Gráficos de bielas",
                    help = if (isFourLineMode) {
                        "Solo se dibujan si mantienes como máximo ${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques de datos activos."
                    } else null,
                    initial = showCranksProp,
                    textColor = labelColor,
                    onChanged = {
                        showCranksProp = it
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                optionBlock(
                    label = "Etiquetas Izquierda / Derecha",
                    help = null,
                    initial = showLrLabelsProp,
                    textColor = labelColor,
                    onChanged = { checked ->
                        showLrLabelsProp = checked
                        if (checked) {
                            centerModeProp = CrankCenterMode.LEFT_RIGHT
                            powerAutoLoopProp = false
                            balanceAutoLoopProp = false
                        }
                        refreshKeepingScroll()
                    },
                ),
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.CENTER_MODES,
            title = "Dato interior de diales",
            summary = centerModeSummary(),
            accent = amber,
            hasActiveOption = centerModeProp != CrankCenterMode.LEFT_RIGHT || powerAutoLoopProp || balanceAutoLoopProp,
        ) { box ->
            val mainModes = listOf(
                CrankCenterMode.LEFT_RIGHT to "Izquierda / Derecha (I / D)",
                CrankCenterMode.POWER to "Potencia (zonas Karoo)",
                CrankCenterMode.BALANCE to "Equilibrio / Balance",
                CrankCenterMode.PCO to "PCO (mm por pierna)",
                CrankCenterMode.CADENCE to "Cadencia (Inst. / Med.)",
            )
            mainModes.forEach { (mode, title) ->
                val isSelected = centerModeProp == mode
                val isExpanded = expandedMode == mode
                val itemAccent = if (isSelected) green else amber
                val itemCard = innerAccordionCard(expanded = isExpanded || isSelected, accent = itemAccent)

                val btn = modernButton(
                    text = if (isSelected) "$title · Activo" else title,
                    selected = isSelected || isExpanded,
                    accent = itemAccent,
                ) {
                    centerModeProp = mode
                    if (mode != CrankCenterMode.LEFT_RIGHT) showLrLabelsProp = false
                    if (mode != CrankCenterMode.POWER) powerAutoLoopProp = false
                    if (mode != CrankCenterMode.BALANCE) balanceAutoLoopProp = false
                    expandedMode = if (expandedMode == mode) null else mode
                    refreshKeepingScroll()
                }.apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                }
                itemCard.addFull(btn)

                if (isExpanded) {
                    val detailBox = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dpi(4), dpi(6), dpi(4), dpi(2))
                    }
                    detailBox.addFull(
                        CenterModePreviewView(this, mode, powerDialProp, balanceModeProp),
                        heightPx = dpi(74),
                    )
                    when (mode) {
                        CrankCenterMode.LEFT_RIGHT -> {
                            detailBox.addFull(
                                optionBlock(
                                    label = "Mostrar letras I / D",
                                    help = null,
                                    initial = showLrLabelsProp,
                                    textColor = labelColor,
                                    onChanged = {
                                        showLrLabelsProp = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                        }
                        CrankCenterMode.POWER -> {
                            val powerModes = listOf(
                                PowerDialMode.INSTANT_BOTH to "Potencia instantánea en ambos",
                                PowerDialMode.INSTANT_AVG to "Instantánea (izq.) + Media (der.)",
                                PowerDialMode.INSTANT_NORMALIZED to "Instantánea (izq.) + Normalizada (der.)",
                            )
                            powerModes.forEach { (pMode, label) ->
                                val sel = powerDialProp == pMode && !powerAutoLoopProp
                                detailBox.addFull(
                                    LinearLayout(this).apply {
                                        orientation = LinearLayout.VERTICAL
                                        setPadding(0, dpi(2), 0, dpi(4))
                                        addView(
                                            modernButton(
                                                text = if (sel) "$label · Activo" else label,
                                                selected = sel,
                                                accent = if (sel) green else amber,
                                            ) {
                                                powerAutoLoopProp = false
                                                powerDialProp = pMode
                                                refreshKeepingScroll()
                                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                                        )
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop",
                                    help = "Rota automáticamente entre los 3 modos de potencia.",
                                    initial = powerAutoLoopProp,
                                    textColor = labelColor,
                                    onChanged = {
                                        powerAutoLoopProp = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (powerAutoLoopProp) {
                                detailBox.addFull(autoLoopStepper())
                            }
                        }
                        CrankCenterMode.BALANCE -> {
                            val balModes = listOf(
                                BalanceDisplayMode.PERCENT to "Porcentaje (%) por pierna",
                                BalanceDisplayMode.WATTS to "Potencia (W) por pierna",
                            )
                            balModes.forEach { (bMode, label) ->
                                val sel = balanceModeProp == bMode && !balanceAutoLoopProp
                                detailBox.addFull(
                                    LinearLayout(this).apply {
                                        orientation = LinearLayout.VERTICAL
                                        setPadding(0, dpi(2), 0, dpi(4))
                                        addView(
                                            modernButton(
                                                text = if (sel) "$label · Activo" else label,
                                                selected = sel,
                                                accent = if (sel) green else amber,
                                            ) {
                                                balanceAutoLoopProp = false
                                                balanceModeProp = bMode
                                                refreshKeepingScroll()
                                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                                        )
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop",
                                    help = "Alterna automáticamente entre % y W por pierna.",
                                    initial = balanceAutoLoopProp,
                                    textColor = labelColor,
                                    onChanged = {
                                        balanceAutoLoopProp = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (balanceAutoLoopProp) {
                                detailBox.addFull(autoLoopStepper())
                            }
                        }
                        CrankCenterMode.PCO -> {
                            detailBox.addFull(
                                bodyText("Resalta en rojo si supera el umbral configurado.", quiet = true),
                            )
                        }
                        CrankCenterMode.CADENCE -> {
                            detailBox.addFull(
                                bodyText("Cadencia instantánea a la izquierda y media a la derecha.", quiet = true),
                            )
                        }
                    }
                    itemCard.addFull(detailBox)
                }

                box.addCard(itemCard, bottomMarginDp = 6)
            }
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.FTP,
            title = "FTP de referencia",
            summary = "${prefs.ftpWatts} W · Zonas Z1–Z7",
            accent = cyan,
            hasActiveOption = prefs.ftpWatts != PhaseDisplayConfig.DEFAULT_FTP_WATTS,
        ) { box ->
            box.addFull(
                stepperCard(
                    title = "FTP de referencia: ${prefs.ftpWatts} W",
                    subtitle = "Paso de 1 W (50–600 W)",
                    onMinus = {
                        prefs.ftpWatts = (prefs.ftpWatts - 1).coerceAtLeast(50)
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.ftpWatts = (prefs.ftpWatts + 1).coerceAtMost(600)
                        refreshKeepingScroll()
                    },
                ),
            )
        }

        val hasAnyPp = showNowPpProp || showNowPpRangeProp || showAvgPpProp || showAvgPpRangeProp
        addSectionBlock(
            root = root,
            section = PhaseSection.GENERAL_PP,
            title = "Fase de potencia (FP)",
            summary = generalPhaseSummary(),
            accent = cyan,
            hasActiveOption = hasAnyPp,
        ) { box ->
            box.addFull(subSectionText("Instantánea", night, labelColor))
            box.addFull(optionBlock("FP instantánea", null, showNowPpProp, labelColor) { showNowPpProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular FP instantánea", null, showNowPpRangeProp, labelColor) { showNowPpRangeProp = it; refreshKeepingScroll() })
            box.addFull(subSectionText("Media de sesión", night, labelColor))
            box.addFull(optionBlock("Media FP", null, showAvgPpProp, labelColor) { showAvgPpProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular media FP", null, showAvgPpRangeProp, labelColor) { showAvgPpRangeProp = it; refreshKeepingScroll() })
        }

        val hasAnyPpp = showNowPppProp || showNowPppRangeProp || showAvgPppProp || showAvgPppRangeProp
        addSectionBlock(
            root = root,
            section = PhaseSection.PEAK_PPP,
            title = "Pico de potencia (P)",
            summary = peakPhaseSummary(),
            accent = amber,
            hasActiveOption = hasAnyPpp,
        ) { box ->
            box.addFull(subSectionText("Instantáneo", night, labelColor))
            box.addFull(optionBlock("Pico P instantáneo", null, showNowPppProp, labelColor) { showNowPppProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular Pico P instantáneo", null, showNowPppRangeProp, labelColor) { showNowPppRangeProp = it; refreshKeepingScroll() })
            box.addFull(subSectionText("Media de sesión", night, labelColor))
            box.addFull(optionBlock("Media Pico P", null, showAvgPppProp, labelColor) { showAvgPppProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular media Pico P", null, showAvgPppRangeProp, labelColor) { showAvgPppRangeProp = it; refreshKeepingScroll() })
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun centerModeSummary(): String = when (centerModeProp) {
        CrankCenterMode.LEFT_RIGHT -> "I / D"
        CrankCenterMode.POWER -> if (powerAutoLoopProp) "Potencia · Auto-loop ${autoLoopSecProp}s" else "Potencia · ${powerDialProp.name}"
        CrankCenterMode.BALANCE -> if (balanceAutoLoopProp) "Balance · Auto-loop ${autoLoopSecProp}s" else "Balance · ${balanceModeProp.name}"
        CrankCenterMode.PCO -> "PCO (mm)"
        CrankCenterMode.CADENCE -> "Cadencia (rpm)"
    }

    private fun generalPhaseSummary(): String {
        val active = listOfNotNull(
            if (showNowPpProp) "FP" else null,
            if (showNowPpRangeProp) "Rng" else null,
            if (showAvgPpProp) "Med" else null,
            if (showAvgPpRangeProp) "MedRng" else null,
        )
        return if (active.isEmpty()) "Todo oculto" else active.joinToString(" · ")
    }

    private fun peakPhaseSummary(): String {
        val active = listOfNotNull(
            if (showNowPppProp) "Pico" else null,
            if (showNowPppRangeProp) "Rng" else null,
            if (showAvgPppProp) "Med" else null,
            if (showAvgPppRangeProp) "MedRng" else null,
        )
        return if (active.isEmpty()) "Todo oculto" else active.joinToString(" · ")
    }

    private fun autoLoopStepper(): LinearLayout = stepperCard(
        title = "Intervalo auto-loop: ${autoLoopSecProp} s",
        subtitle = "Rango 2–60 s",
        onMinus = {
            autoLoopSecProp = (autoLoopSecProp - 1).coerceAtLeast(2)
            refreshKeepingScroll()
        },
        onPlus = {
            autoLoopSecProp = (autoLoopSecProp + 1).coerceAtMost(60)
            refreshKeepingScroll()
        },
    )

    private fun addSectionBlock(
        root: LinearLayout,
        section: PhaseSection,
        title: String,
        summary: String,
        accent: Int,
        hasActiveOption: Boolean,
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val secCard = cardContainer(accentBorder = isOpen).apply {
            if (isOpen) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10f)
                    setColor(activeBlockBg(accent))
                    setStroke(max(2, dpi(2)), accent)
                }
            }
        }

        val headerBtn = modernButton(
            text = "$title\n$summary",
            selected = isOpen || hasActiveOption,
            accent = if (hasActiveOption && !isOpen) Color.rgb(0, 230, 118) else accent,
        ) {
            expandedSection = if (expandedSection == section) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 2
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(54)
            setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
        }
        secCard.addFull(headerBtn)

        if (isOpen) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(2), dpi(6), dpi(2), dpi(2))
            }
            buildContent(content)
            secCard.addFull(content)
        }

        root.addCard(secCard)
    }

    private fun innerAccordionCard(expanded: Boolean, accent: Int): LinearLayout {
        val night = isNight()
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8f)
            setColor(
                if (expanded) {
                    if (night) Color.rgb(22, 42, 58) else Color.rgb(210, 238, 250)
                } else {
                    if (night) Color.rgb(13, 18, 26) else Color.rgb(224, 230, 238)
                },
            )
            setStroke(
                if (expanded) max(2, dpi(2)) else max(1, dpi(1)),
                if (expanded) accent else if (night) Color.rgb(38, 52, 74) else Color.rgb(176, 188, 204),
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dpi(6), dpi(6), dpi(6), dpi(6))
        }
    }

    private fun stepperCard(
        title: String,
        subtitle: String,
        onMinus: () -> Unit,
        onPlus: () -> Unit,
    ): LinearLayout {
        val night = isNight()
        val boxBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8f)
            setColor(if (night) Color.rgb(13, 18, 26) else Color.rgb(224, 230, 238))
            setStroke(max(1, dpi(1)), if (night) Color.rgb(38, 52, 74) else Color.rgb(176, 188, 204))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg
            setPadding(dpi(8), dpi(6), dpi(8), dpi(8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpi(4)
                bottomMargin = dpi(4)
            }
            layoutParams = lp

            addView(
                bodyText(title).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                },
            )
            addView(
                bodyText(subtitle, quiet = true).apply {
                    textSize = 12.5f
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dpi(6))
                },
            )
            val row = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(
                modernButton("−", selected = false, accent = Color.rgb(0, 229, 255), onClick = onMinus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { rightMargin = dpi(6) },
            )
            row.addView(
                modernButton("+", selected = false, accent = Color.rgb(0, 229, 255), onClick = onPlus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(42), 1f).apply { leftMargin = dpi(6) },
            )
            addView(row)
        }
    }

    private fun subSectionText(title: String, night: Boolean, color: Int): TextView = bodyText("").apply {
        text = if (night) SpannableString(title).apply { setSpan(UnderlineSpan(), 0, length, 0) } else title
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(0, dpi(6), 0, dpi(2))
    }

    private fun optionBlock(
        label: String,
        help: String?,
        initial: Boolean,
        textColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(4), 0, dpi(4))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = if (initial) Color.rgb(0, 230, 118) else textColor,
            onChanged = onChanged,
        )
        addView(cb)
        if (!help.isNullOrBlank()) {
            val desc = bodyText(help, quiet = true).apply {
                textSize = 13f
                setPadding(dpi(30), dpi(1), 0, dpi(2))
            }
            addView(desc)
        }
    }

    private inner class LayoutPreviewView(
        context: Context,
        private val config: PhaseDisplayConfig,
        private val is4L: Boolean,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 12f || h <= 12f) return
            val t = uiTheme()

            rect.set(0f, 0f, w, h)
            fill.color = t.background
            canvas.drawRoundRect(rect, dp(8f), dp(8f), fill)

            val showDials = config.showCranks && (!is4L || config.activeMetricBlocksCount <= PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS)
            val headerH = dp(22f)
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(11.5f)
            text.color = t.phase
            text.textAlign = Paint.Align.LEFT
            canvas.drawText(if (is4L) "FASE / DINÁMICA (4L)" else "CICLO DINÁMICO (6L)", dp(8f), dp(15f), text)

            text.textAlign = Paint.Align.RIGHT
            text.color = t.text
            canvas.drawText("VEL", w - dp(8f), dp(15f), text)

            val contentTop = headerH + dp(4f)
            val contentBot = h - dp(6f)
            if (showDials) {
                val dialAreaBot = contentTop + (contentBot - contentTop) * 0.44f
                val r = min((w * 0.19f), (dialAreaBot - contentTop) * 0.44f)
                val cy = (contentTop + dialAreaBot) * 0.5f
                val cxL = w * 0.28f
                val cxR = w * 0.72f

                stroke.strokeWidth = dp(3.5f)
                stroke.color = t.phase
                canvas.drawCircle(cxL, cy, r, stroke)
                canvas.drawCircle(cxR, cy, r, stroke)

                stroke.strokeWidth = dp(2.5f)
                stroke.color = t.peak
                rect.set(cxL - r * 0.72f, cy - r * 0.72f, cxL + r * 0.72f, cy + r * 0.72f)
                canvas.drawArc(rect, -90f, 95f, false, stroke)
                rect.set(cxR - r * 0.72f, cy - r * 0.72f, cxR + r * 0.72f, cy + r * 0.72f)
                canvas.drawArc(rect, -90f, 95f, false, stroke)

                text.textAlign = Paint.Align.CENTER
                text.color = t.text
                text.textSize = max(dp(9f), r * 0.44f)
                canvas.drawText(if (config.showLeftRightLabels) "I" else "FP", cxL, cy + text.textSize * 0.35f, text)
                canvas.drawText(if (config.showLeftRightLabels) "D" else "P", cxR, cy + text.textSize * 0.35f, text)

                val lines = buildList {
                    if (config.showNowPp || config.showNowPpRange) {
                        val rng = if (config.showNowPpRange) " (144°–241°)" else ""
                        add("FP$rng" to t.phase)
                    }
                    if (config.showAvgPp || config.showAvgPpRange) {
                        val rng = if (config.showAvgPpRange) " (142°–238°)" else ""
                        add("Med FP$rng" to t.avgPhase)
                    }
                    if (config.showNowPpp || config.showNowPppRange) {
                        val rng = if (config.showNowPppRange) " (33°–106°)" else ""
                        add("Pico$rng" to t.peak)
                    }
                    if (config.showAvgPpp || config.showAvgPppRange) {
                        val rng = if (config.showAvgPppRange) " (35°–104°)" else ""
                        add("Med Pico$rng" to t.avgPeak)
                    }
                }

                val cardTop = dialAreaBot + dp(4f)
                rect.set(dp(8f), cardTop, w - dp(8f), contentBot)
                fill.color = t.surface
                canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)

                if (lines.isEmpty()) {
                    text.color = t.quiet
                    text.textSize = dp(11f)
                    canvas.drawText("Sin bloques de fase o pico activos", w * 0.5f, rect.centerY() + dp(3f), text)
                } else {
                    val stepY = rect.height() / (lines.size + 0.4f)
                    text.textSize = min(dp(11.5f), max(dp(9.5f), stepY * 0.72f))
                    lines.forEachIndexed { idx, (label, col) ->
                        text.color = col
                        val ly = rect.top + stepY * (idx + 0.85f)
                        canvas.drawText(label, w * 0.5f, ly, text)
                    }
                }
            } else {
                rect.set(dp(8f), contentTop, w - dp(8f), contentBot)
                fill.color = t.surface
                canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
                stroke.color = t.warning
                stroke.strokeWidth = dp(1.5f)
                canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)
                text.textAlign = Paint.Align.CENTER
                text.color = t.text
                text.textSize = dp(11.5f)
                canvas.drawText("Solo datos (sin gráficas)", w * 0.5f, rect.centerY() - dp(4f), text)
                text.color = t.quiet
                text.textSize = dp(10.5f)
                canvas.drawText("Máx. ${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques para ver diales", w * 0.5f, rect.centerY() + dp(12f), text)
            }
        }
    }

    private inner class CenterModePreviewView(
        context: Context,
        private val mode: CrankCenterMode,
        private val powerMode: PowerDialMode,
        private val balanceMode: BalanceDisplayMode,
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
            val t = uiTheme()

            rect.set(0f, 0f, w, h)
            fill.color = t.background
            canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
            stroke.color = t.grid
            stroke.strokeWidth = dp(1f)
            canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)

            val (lText, rText) = when (mode) {
                CrankCenterMode.LEFT_RIGHT -> "I" to "D"
                CrankCenterMode.POWER -> when (powerMode) {
                    PowerDialMode.INSTANT_BOTH -> "Inst." to "Inst."
                    PowerDialMode.INSTANT_AVG -> "Inst." to "Media"
                    PowerDialMode.INSTANT_NORMALIZED -> "Inst." to "NP"
                }
                CrankCenterMode.BALANCE -> when (balanceMode) {
                    BalanceDisplayMode.PERCENT -> "% Izq" to "% Der"
                    BalanceDisplayMode.WATTS -> "W Izq" to "W Der"
                }
                CrankCenterMode.PCO -> "PCO I" to "PCO D"
                CrankCenterMode.CADENCE -> "Inst." to "Media"
            }

            val cy = h * 0.5f
            val r = min(h * 0.36f, w * 0.14f)
            val cxL = w * 0.30f
            val cxR = w * 0.70f

            stroke.strokeWidth = dp(2.5f)
            stroke.color = t.phase
            canvas.drawCircle(cxL, cy, r, stroke)
            stroke.color = t.peak
            canvas.drawCircle(cxR, cy, r, stroke)

            text.textAlign = Paint.Align.CENTER
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(12f)
            text.color = t.text
            canvas.drawText(lText, cxL, cy + dp(4f), text)
            canvas.drawText(rText, cxR, cy + dp(4f), text)
        }
    }

    companion object {
        const val EXTRA_LAYOUT_4L = "extra_layout_4l"
    }
}