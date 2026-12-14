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
    ROTATION_MODE,
    CRANKS,
    CENTER_MODES,
    PAGES_AND_METRICS,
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

    private var showEmbeddedRotaryProp: Boolean
        get() = prefs.showEmbeddedRotaryInPhase
        set(v) {
            prefs.showEmbeddedRotaryInPhase = v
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

    private var pageTapRotationProp: Boolean
        get() = if (isFourLineMode) prefs.pageTapRotation4L else prefs.pageTapRotation
        set(v) {
            if (isFourLineMode) prefs.pageTapRotation4L = v else prefs.pageTapRotation = v
        }

    private var pageAutoLoopProp: Boolean
        get() = if (isFourLineMode) prefs.pageAutoLoop4L else prefs.pageAutoLoop
        set(v) {
            if (isFourLineMode) prefs.pageAutoLoop4L = v else prefs.pageAutoLoop = v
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

    private var showPcoPageProp: Boolean
        get() = if (isFourLineMode) prefs.showPcoPage4L else prefs.showPcoPage
        set(v) {
            if (isFourLineMode) prefs.showPcoPage4L = v else prefs.showPcoPage = v
        }

    private var showBalanceCadencePageProp: Boolean
        get() = if (isFourLineMode) prefs.showBalanceCadencePage4L else prefs.showBalanceCadencePage
        set(v) {
            if (isFourLineMode) prefs.showBalanceCadencePage4L = v else prefs.showBalanceCadencePage = v
        }

    private var showPositionPageProp: Boolean
        get() = if (isFourLineMode) prefs.showPositionPage4L else prefs.showPositionPage
        set(v) {
            if (isFourLineMode) prefs.showPositionPage4L = v else prefs.showPositionPage = v
        }

    private var showAvgPowerPageProp: Boolean
        get() = if (isFourLineMode) prefs.showAvgPowerPage4L else prefs.showAvgPowerPage
        set(v) {
            if (isFourLineMode) prefs.showAvgPowerPage4L = v else prefs.showAvgPowerPage = v
        }

    private var showNormalizedPowerPageProp: Boolean
        get() = if (isFourLineMode) prefs.showNormalizedPowerPage4L else prefs.showNormalizedPowerPage
        set(v) {
            if (isFourLineMode) prefs.showNormalizedPowerPage4L = v else prefs.showNormalizedPowerPage = v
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
            addFull(
                bodyText(
                    "FTP usuario dispositivo: ${cfg.ftpWatts} W · Zonas Z1–Z7",
                    quiet = true,
                ).apply { setPadding(0, dpi(2), 0, dpi(2)) },
            )
            if (isFourLineMode) {
                val activeCount = cfg.activeMetricBlocksCount
                val exceeds = activeCount > PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS
                addFull(
                    bodyText(
                        if (exceeds) {
                            "Aviso: tienes $activeCount bloques activos. En 4 líneas, activar más de " +
                                "${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques oculta los diales."
                        } else {
                            "En 4 líneas mantén como máximo ${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques activos para conservar los diales."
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
            summary = if (pageAutoLoopProp) "Auto-loop (${autoLoopSecProp}s)" else "Rotación por toque",
            accent = cyan,
            hasActiveOption = false,
        ) { box ->
            val previewH = if (isFourLineMode) dpi(176) else dpi(244)
            box.addFull(
                LayoutPreviewView(this, cfg, isFourLineMode),
                heightPx = previewH,
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.ROTATION_MODE,
            title = "Avance de páginas y velocidad",
            summary = "VEL/MED ${prefs.headerSpeedSeconds}s · ${if (pageAutoLoopProp) "Auto-loop ${autoLoopSecProp}s" else "Toque"}",
            accent = green,
            hasActiveOption = true,
        ) { box ->
            box.addFull(
                optionBlock(
                    label = "Mostrar bloque rotatorio dentro del campo de diales",
                    help = "Desmárcalo si usas 'Rotación dinámica' como campo independiente en la pantalla del Karoo.",
                    initial = showEmbeddedRotaryProp,
                    textColor = labelColor,
                    onChanged = {
                        showEmbeddedRotaryProp = it
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                stepperCard(
                    title = "Frecuencia VEL / MED: ${prefs.headerSpeedSeconds} s",
                    subtitle = "Alterna velocidad instantánea y media cada X s",
                    onMinus = {
                        prefs.headerSpeedSeconds = (prefs.headerSpeedSeconds - 1).coerceIn(2, 60)
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.headerSpeedSeconds = (prefs.headerSpeedSeconds + 1).coerceIn(2, 60)
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                optionBlock(
                    label = "Rotación por toque (por defecto)",
                    help = "Avanza de página con un toque; si marcas Auto-loop, este modo se desmarca.",
                    initial = pageTapRotationProp && !pageAutoLoopProp,
                    textColor = labelColor,
                    onChanged = { checked ->
                        if (checked) {
                            pageAutoLoopProp = false
                            pageTapRotationProp = true
                            refreshKeepingScroll()
                        } else if (!pageAutoLoopProp) {
                            pageTapRotationProp = true
                            refreshKeepingScroll()
                        }
                    },
                ),
            )
            box.addFull(
                optionBlock(
                    label = "Auto-loop (exclusivo)",
                    help = "Rota las páginas automáticamente cada X segundos y desmarca el modo por toque.",
                    initial = pageAutoLoopProp,
                    textColor = labelColor,
                    onChanged = { checked ->
                        pageAutoLoopProp = checked
                        pageTapRotationProp = !checked
                        refreshKeepingScroll()
                    },
                ),
            )
            if (pageAutoLoopProp) {
                box.addFull(autoLoopStepper())
            }
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.CRANKS,
            title = "Diales circulares 360°",
            summary = if (showCranksProp) {
                if (showLrLabelsProp) "FP y Pico 360° · Etiquetas I/D ON" else "FP y Pico 360° · Etiquetas I/D OFF"
            } else {
                "Ocultos"
            },
            accent = cyan,
            hasActiveOption = showCranksProp,
        ) { box ->
            box.addFull(
                optionBlock(
                    label = "Gráficos de bielas (FP y Pico 360°)",
                    help = if (isFourLineMode) {
                        "Se muestran con un máximo de ${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques activos."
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
                CrankCenterMode.POWER to "Potencia (zonas FTP usuario)",
                CrankCenterMode.BALANCE to "Equilibrio / Balance",
                CrankCenterMode.PCO to "PCO (mm por pierna)",
                CrankCenterMode.CADENCE to "Cadencia (Inst. / Med.)",
                CrankCenterMode.PEAK to "Pico de potencia (arco)",
            )
            mainModes.forEach { (mode, title) ->
                val isSelected = centerModeProp == mode
                val isExpanded = expandedMode == mode
                val itemAccent = if (isSelected) green else amber
                val itemCard = innerAccordionCard(expanded = isExpanded || isSelected, accent = itemAccent)

                val cbMode = styledCheckBox(
                    label = title,
                    initial = isSelected,
                    textColor = if (isSelected) green else labelColor,
                    onChanged = { checked ->
                        if (checked) {
                            centerModeProp = mode
                            if (mode != CrankCenterMode.POWER) powerAutoLoopProp = false
                            if (mode != CrankCenterMode.BALANCE) balanceAutoLoopProp = false
                            expandedMode = mode
                        } else if (centerModeProp == mode) {
                            centerModeProp = CrankCenterMode.LEFT_RIGHT
                            powerAutoLoopProp = false
                            balanceAutoLoopProp = false
                        }
                        refreshKeepingScroll()
                    },
                ).apply {
                    setOnClickListener {
                        expandedMode = if (expandedMode == mode) null else mode
                        refreshKeepingScroll()
                    }
                }
                itemCard.addFull(cbMode)

                if (isExpanded) {
                    val detailBox = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dpi(4), dpi(6), dpi(4), dpi(2))
                    }
                    detailBox.addFull(
                        CenterModePreviewView(this, mode, powerDialProp, balanceModeProp, powerAutoLoopProp, balanceAutoLoopProp),
                        heightPx = dpi(74),
                    )
                    when (mode) {
                        CrankCenterMode.LEFT_RIGHT -> {
                            detailBox.addFull(
                                optionBlock("Mostrar letras I / D", null, showLrLabelsProp, labelColor) {
                                    showLrLabelsProp = it
                                    refreshKeepingScroll()
                                },
                            )
                        }
                        CrankCenterMode.POWER -> {
                            val powerModes = listOf(
                                PowerDialMode.INSTANT_BOTH to "Potencia instantánea en ambos (habilita Med/NP abajo)",
                                PowerDialMode.INSTANT_AVG to "Instantánea (izq.) + Media (der.)",
                                PowerDialMode.INSTANT_NORMALIZED to "Instantánea (izq.) + Normalizada (der.)",
                            )
                            powerModes.forEach { (pMode, label) ->
                                val sel = !powerAutoLoopProp && powerDialProp == pMode
                                detailBox.addFull(
                                    optionBlock(label, null, sel, labelColor) { checked ->
                                        if (checked) {
                                            centerModeProp = CrankCenterMode.POWER
                                            powerAutoLoopProp = false
                                            powerDialProp = pMode
                                            refreshKeepingScroll()
                                        }
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop (exclusivo)",
                                    help = "Al activarlo, rota entre los 3 modos y se desmarcan las opciones fijas.",
                                    initial = powerAutoLoopProp,
                                    textColor = labelColor,
                                    onChanged = { checked ->
                                        centerModeProp = CrankCenterMode.POWER
                                        powerAutoLoopProp = checked
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (powerAutoLoopProp) detailBox.addFull(autoLoopStepper())
                        }
                        CrankCenterMode.BALANCE -> {
                            val balModes = listOf(
                                BalanceDisplayMode.PERCENT to "Porcentaje (%) por pierna",
                                BalanceDisplayMode.WATTS to "Potencia (W) por pierna",
                            )
                            balModes.forEach { (bMode, label) ->
                                val sel = !balanceAutoLoopProp && balanceModeProp == bMode
                                detailBox.addFull(
                                    optionBlock(label, null, sel, labelColor) { checked ->
                                        if (checked) {
                                            centerModeProp = CrankCenterMode.BALANCE
                                            balanceAutoLoopProp = false
                                            balanceModeProp = bMode
                                            refreshKeepingScroll()
                                        }
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop (exclusivo)",
                                    help = "Al activarlo, alterna entre % y W y se desmarcan las opciones fijas.",
                                    initial = balanceAutoLoopProp,
                                    textColor = labelColor,
                                    onChanged = { checked ->
                                        centerModeProp = CrankCenterMode.BALANCE
                                        balanceAutoLoopProp = checked
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (balanceAutoLoopProp) detailBox.addFull(autoLoopStepper())
                        }
                        CrankCenterMode.PCO -> {
                            detailBox.addFull(bodyText("Resalta en rojo si supera el umbral y se excluye de abajo.", quiet = true))
                        }
                        CrankCenterMode.CADENCE -> {
                            detailBox.addFull(bodyText("Cadencia instantánea en diales y excluida de abajo.", quiet = true))
                        }
                        CrankCenterMode.PEAK -> {
                            detailBox.addFull(bodyText("Pico de potencia en diales y excluido de abajo.", quiet = true))
                        }
                    }
                    itemCard.addFull(detailBox)
                }

                box.addCard(itemCard, bottomMarginDp = 6)
            }
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.PAGES_AND_METRICS,
            title = "Páginas y datos en rotación",
            summary = pagesSummary(),
            accent = cyan,
            hasActiveOption = true,
        ) { box ->
            val center = centerModeProp
            val instantPowerInBoth = showCranksProp && center == CrankCenterMode.POWER && !powerAutoLoopProp && powerDialProp == PowerDialMode.INSTANT_BOTH

            box.addFull(subSectionText("Fase de potencia (FP)", night, labelColor))
            box.addFull(optionBlock("FP instantánea", null, showNowPpProp, labelColor) { showNowPpProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular FP instantánea", null, showNowPpRangeProp, labelColor) { showNowPpRangeProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Media FP", null, showAvgPpProp, labelColor) { showAvgPpProp = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Rango angular media FP", null, showAvgPpRangeProp, labelColor) { showAvgPpRangeProp = it; refreshKeepingScroll() })

            if (center != CrankCenterMode.PEAK) {
                box.addFull(subSectionText("Pico de potencia (PPP)", night, labelColor))
                box.addFull(optionBlock("Pico P instantáneo", null, showNowPppProp, labelColor) { showNowPppProp = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Rango angular Pico P instantáneo", null, showNowPppRangeProp, labelColor) { showNowPppRangeProp = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Media Pico P", null, showAvgPppProp, labelColor) { showAvgPppProp = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Rango angular media Pico P", null, showAvgPppRangeProp, labelColor) { showAvgPppRangeProp = it; refreshKeepingScroll() })
            } else {
                box.addFull(bodyText("Pico de potencia oculto abajo porque ya está en los diales.", quiet = true))
            }

            if (instantPowerInBoth) {
                box.addFull(subSectionText("Potencia adicional (con instantánea en ambos diales)", night, labelColor))
                box.addFull(optionBlock("Potencia media", null, showAvgPowerPageProp, labelColor) { showAvgPowerPageProp = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Potencia normalizada (NP)", null, showNormalizedPowerPageProp, labelColor) { showNormalizedPowerPageProp = it; refreshKeepingScroll() })
            }

            box.addFull(subSectionText("Otras páginas rotatorias", night, labelColor))
            if (center != CrankCenterMode.PCO) {
                box.addFull(optionBlock("Página PCO (mm)", null, showPcoPageProp, labelColor) { showPcoPageProp = it; refreshKeepingScroll() })
            } else {
                box.addFull(bodyText("PCO oculto abajo porque ya está en los diales.", quiet = true))
            }
            if (center != CrankCenterMode.BALANCE && center != CrankCenterMode.CADENCE) {
                box.addFull(optionBlock("Página Balance IZQ / DER", null, showBalanceCadencePageProp, labelColor) { showBalanceCadencePageProp = it; refreshKeepingScroll() })
            } else {
                box.addFull(bodyText("Balance oculto abajo porque ya está en los diales.", quiet = true))
            }
            box.addFull(optionBlock("Página Posición (sentado / de pie)", null, showPositionPageProp, labelColor) { showPositionPageProp = it; refreshKeepingScroll() })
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
        CrankCenterMode.POWER -> if (powerAutoLoopProp) "Auto-loop (${autoLoopSecProp}s)" else powerDialProp.name
        CrankCenterMode.BALANCE -> if (balanceAutoLoopProp) "Auto-loop (${autoLoopSecProp}s)" else balanceModeProp.name
        CrankCenterMode.PCO -> "PCO (mm)"
        CrankCenterMode.CADENCE -> "Cadencia (rpm)"
        CrankCenterMode.PEAK -> "Pico de potencia"
    }

    private fun pagesSummary(): String {
        val active = listOfNotNull(
            if (showNowPpProp || showAvgPpProp) "FP" else null,
            if ((showNowPppProp || showAvgPppProp) && centerModeProp != CrankCenterMode.PEAK) "Pico" else null,
            if (showPcoPageProp && centerModeProp != CrankCenterMode.PCO) "PCO" else null,
            if (showBalanceCadencePageProp && centerModeProp != CrankCenterMode.BALANCE && centerModeProp != CrankCenterMode.CADENCE) "Balance" else null,
            if (showPositionPageProp) "Posición" else null,
        )
        return if (active.isEmpty()) "Vista por defecto" else active.joinToString(" · ")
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
        root: LinearLayout, section: PhaseSection, title: String, summary: String,
        accent: Int, hasActiveOption: Boolean, buildContent: (LinearLayout) -> Unit,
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
        title: String, subtitle: String, onMinus: () -> Unit, onPlus: () -> Unit,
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

            addView(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER })
            addView(bodyText(subtitle, quiet = true).apply { textSize = 12.5f; gravity = Gravity.CENTER; setPadding(0, 0, 0, dpi(6)) })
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
        label: String, help: String?, initial: Boolean, textColor: Int, onChanged: (Boolean) -> Unit,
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
            addView(
                bodyText(help, quiet = true).apply {
                    textSize = 13f
                    setPadding(dpi(30), dpi(1), 0, dpi(2))
                },
            )
        }
    }

    private inner class LayoutPreviewView(
        context: Context, private val config: PhaseDisplayConfig, private val is4L: Boolean,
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
            canvas.drawText("CICLO DINÁMICO", dp(8f), dp(15f), text)

            text.textAlign = Paint.Align.RIGHT
            text.color = t.text
            canvas.drawText("VEL/MED", w - dp(8f), dp(15f), text)

            val contentTop = headerH + dp(4f)
            val contentBot = h - dp(6f)
            if (showDials) {
                val dialAreaBot = if (config.showEmbeddedRotaryInPhase) contentTop + (contentBot - contentTop) * 0.50f else contentBot
                val r = min((w * 0.21f), (dialAreaBot - contentTop) * 0.45f)
                val cy = (contentTop + dialAreaBot) * 0.5f
                val cxL = w * 0.28f
                val cxR = w * 0.72f

                stroke.strokeWidth = dp(3.5f)
                stroke.color = t.phase
                canvas.drawCircle(cxL, cy, r, stroke)
                canvas.drawCircle(cxR, cy, r, stroke)

                stroke.strokeWidth = dp(2.5f)
                stroke.color = t.peak
                rect.set(cxL - r * 0.74f, cy - r * 0.74f, cxL + r * 0.74f, cy + r * 0.74f)
                canvas.drawArc(rect, -90f, 120f, false, stroke)
                rect.set(cxR - r * 0.74f, cy - r * 0.74f, cxR + r * 0.74f, cy + r * 0.74f)
                canvas.drawArc(rect, -90f, 120f, false, stroke)

                text.textAlign = Paint.Align.CENTER
                text.color = t.text
                text.textSize = max(dp(9.5f), r * 0.46f)
                canvas.drawText(if (config.showLeftRightLabels) "I" else "FP", cxL, cy + text.textSize * 0.35f, text)
                canvas.drawText(if (config.showLeftRightLabels) "D" else "P", cxR, cy + text.textSize * 0.35f, text)

                if (config.showEmbeddedRotaryInPhase) {
                    val cardTop = dialAreaBot + dp(4f)
                    rect.set(dp(8f), cardTop, w - dp(8f), contentBot)
                    fill.color = t.surface
                    canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)

                    text.color = t.text
                    text.textSize = dp(12f)
                    canvas.drawText("144°–241°  |  148°–239°", w * 0.5f, rect.centerY() - dp(3f), text)
                    text.color = t.quiet
                    text.textSize = dp(10.5f)
                    val navLabel = if (config.pageAutoLoop) "AUTO-LOOP ${config.autoLoopSeconds}s" else "ROTACIÓN POR TOQUE"
                    canvas.drawText(navLabel, w * 0.5f, rect.centerY() + dp(13f), text)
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
                canvas.drawText("Solo datos (sin diales 360°)", w * 0.5f, rect.centerY() - dp(4f), text)
                text.color = t.quiet
                text.textSize = dp(10.5f)
                canvas.drawText("Máx. ${PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS} bloques para ver diales", w * 0.5f, rect.centerY() + dp(12f), text)
            }
        }
    }

    private inner class CenterModePreviewView(
        context: Context, private val mode: CrankCenterMode, private val powerMode: PowerDialMode,
        private val balanceMode: BalanceDisplayMode, private val powerLoop: Boolean, private val balanceLoop: Boolean,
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
                CrankCenterMode.POWER -> if (powerLoop) "Loop" to "Loop" else when (powerMode) {
                    PowerDialMode.INSTANT_BOTH -> "Inst." to "Inst."
                    PowerDialMode.INSTANT_AVG -> "Inst." to "Media"
                    PowerDialMode.INSTANT_NORMALIZED -> "Inst." to "NP"
                }
                CrankCenterMode.BALANCE -> if (balanceLoop) "Loop" to "Loop" else when (balanceMode) {
                    BalanceDisplayMode.PERCENT -> "% Izq" to "% Der"
                    BalanceDisplayMode.WATTS -> "W Izq" to "W Der"
                }
                CrankCenterMode.PCO -> "PCO I" to "PCO D"
                CrankCenterMode.CADENCE -> "Inst." to "Media"
                CrankCenterMode.PEAK -> "Pico I" to "Pico D"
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