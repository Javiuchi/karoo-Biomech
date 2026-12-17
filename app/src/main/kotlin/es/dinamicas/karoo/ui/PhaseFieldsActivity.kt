package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

private enum class PhaseSection {
    CYCLE_STYLE,
    TOP_STRIP_METRICS,
    BOTTOM_STRIP_METRICS,
    ROTATION_MODE,
    PAGES,
}

/** Configuración de Ciclo Dinámico y Campo Dinámico sin mezclar ambos bloques. */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var focusMode: String? = null
    private var expandedSection: PhaseSection? = null
    private var activeTopSlot: Int = 0
    private var activeBottomSlot: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        focusMode = intent?.getStringExtra(EXTRA_FOCUS_SECTION)
        expandedSection = when (focusMode) {
            SECTION_DYNAMIC_CYCLE -> PhaseSection.CYCLE_STYLE
            SECTION_DYNAMIC_FIELD -> PhaseSection.ROTATION_MODE
            else -> PhaseSection.CYCLE_STYLE
        }
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun LinearLayout.addWithMargin(
        v: View,
        topDp: Int = 0,
        bottomDp: Int = 12,
    ) {
        addView(
            v,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = context.dpi(topDp)
                bottomMargin = context.dpi(bottomDp)
            },
        )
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

    private fun slotName(index: Int): String = when (index) {
        0 -> "Izquierda"
        1 -> "Centro"
        else -> "Derecha"
    }

    private fun hasAnyActivePage(): Boolean =
        prefs.showNowPpRange ||
            prefs.showAvgPp ||
            prefs.showNowPppRange ||
            prefs.showAvgPpp ||
            prefs.showPowerInstantPage ||
            prefs.showPowerAvgPage ||
            prefs.showPowerNormPage ||
            prefs.showBalanceCadencePage ||
            prefs.showPcoPage ||
            prefs.showPositionPage ||
            prefs.showPositionTimePage

    private fun hasAnyActiveRotation(): Boolean =
        (prefs.pageTapRotation && !prefs.pageAutoLoop) || prefs.pageAutoLoop

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val labelColor = uiTheme().text
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)
        val cfg = prefs.phaseDisplayConfig()

        val isCycleOnly = focusMode == SECTION_DYNAMIC_CYCLE
        val isFieldOnly = focusMode == SECTION_DYNAMIC_FIELD

        val screenTitle = when {
            isCycleOnly -> "CICLO DINÁMICO"
            isFieldOnly -> "CAMPO DINÁMICO"
            else -> "CICLO Y CAMPO DINÁMICO"
        }
        val rotationSummary = if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Toque"

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(screenTitle))
            if (isFieldOnly) {
                addFull(
                    TextView(this@PhaseFieldsActivity).apply {
                        text = buildDynamicFieldSummarySpannable(
                            advanceText = rotationSummary,
                            pagesText = pagesSummary(),
                            labelAccent = cyan,
                            bodyColor = uiTheme().quiet,
                        )
                        textSize = 13f
                        setPadding(0, dpi(4), 0, dpi(2))
                    },
                )
            } else {
                val screenSubtitle = if (isCycleOnly) {
                    "Gráficos circulares I / D y 3+3 campos nativos · ${cfg.dynamicCycleStyle.title}"
                } else {
                    "Ciclo Dinámico: ${cfg.dynamicCycleStyle.title} · Campo Dinámico: $rotationSummary"
                }
                addFull(
                    bodyText(screenSubtitle, quiet = true).apply {
                        setPadding(0, dpi(2), 0, dpi(2))
                    },
                )
            }
        }
        root.addCard(topCard)

        if (!isCycleOnly) {
            // 1) Avance de páginas arriba
            addSectionBlock(
                root = root,
                section = PhaseSection.ROTATION_MODE,
                title = "Avance de páginas",
                summary = rotationSummary,
                accent = green,
                checked = hasAnyActiveRotation(),
            ) { box ->
                box.addFull(
                    optionBlock(
                        label = "Avance por toque",
                        help = "Cambia de página al tocar el campo; si activas Auto-loop, se desmarca este modo.",
                        initial = prefs.pageTapRotation && !prefs.pageAutoLoop,
                        textColor = labelColor,
                        onChanged = { checked ->
                            if (checked) {
                                prefs.pageAutoLoop = false
                                prefs.pageTapRotation = true
                                refreshKeepingScroll()
                            } else if (!prefs.pageAutoLoop) {
                                prefs.pageTapRotation = true
                                refreshKeepingScroll()
                            }
                        },
                    ),
                )
                box.addFull(
                    optionBlock(
                        label = "Auto-loop",
                        help = "Rota las páginas automáticamente cada X segundos.",
                        initial = prefs.pageAutoLoop,
                        textColor = labelColor,
                        onChanged = { checked ->
                            prefs.pageAutoLoop = checked
                            prefs.pageTapRotation = !checked
                            refreshKeepingScroll()
                        },
                    ),
                )
                if (prefs.pageAutoLoop) {
                    box.addFull(autoLoopStepper())
                }
            }

            // 2) Páginas dinámicas debajo, con el interruptor de campo secundario en CADA caja
            addSectionBlock(
                root = root,
                section = PhaseSection.PAGES,
                title = "Páginas dinámicas",
                summary = pagesSummary(),
                accent = cyan,
                checked = hasAnyActivePage(),
            ) { box ->
                box.addWithMargin(
                    categorySubBox("POTENCIA", cyan) { sub ->
                        sub.addFull(optionBlock("Potencia instantánea", null, prefs.showPowerInstantPage, labelColor) { prefs.showPowerInstantPage = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Pot. inst. + Media", null, prefs.showPowerAvgPage, labelColor) { prefs.showPowerAvgPage = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Pot. inst. + Normalizada", null, prefs.showPowerNormPage, labelColor) { prefs.showPowerNormPage = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecPower, labelColor) { prefs.showSecPower = it; refreshKeepingScroll() })
                    },
                    topDp = 2,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("BALANCE", cyan) { sub ->
                        sub.addFull(optionBlock("Balance IZQ / DER", null, prefs.showBalanceCadencePage, labelColor) { prefs.showBalanceCadencePage = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Balance % IZQ / DER", null, prefs.showBalanceCadencePage, labelColor) { prefs.showBalanceCadencePage = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecBalance, labelColor) { prefs.showSecBalance = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("CADENCIA", cyan) { sub ->
                        sub.addFull(optionBlock("Cadencia (rpm) + balance", null, prefs.showBalanceCadencePage, labelColor) { prefs.showBalanceCadencePage = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecCadence, labelColor) { prefs.showSecCadence = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("PCO", cyan) { sub ->
                        sub.addFull(optionBlock("PCO (mm y dirección)", null, prefs.showPcoPage, labelColor) { prefs.showPcoPage = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecPco, labelColor) { prefs.showSecPco = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("POSICIÓN", green) { sub ->
                        sub.addFull(optionBlock("Posición (% sent/pie)", null, prefs.showPositionPage, labelColor) { prefs.showPositionPage = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Tiempo sent / pie", null, prefs.showPositionTimePage, labelColor) { prefs.showPositionTimePage = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Veces de pie (cambios)", null, prefs.showPositionTimePage, labelColor) { prefs.showPositionTimePage = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecPosition, labelColor) { prefs.showSecPosition = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("FASE DE POTENCIA (FP)", amber) { sub ->
                        sub.addFull(optionBlock("Rango FP instantánea", null, prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Media FP", null, prefs.showAvgPp, labelColor) { prefs.showAvgPp = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecFp, labelColor) { prefs.showSecFp = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 12,
                )

                box.addWithMargin(
                    categorySubBox("PICO DE POTENCIA (PPP)", amber) { sub ->
                        sub.addFull(optionBlock("Rango Pico P instantáneo", null, prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it; refreshKeepingScroll() })
                        sub.addFull(optionBlock("Media Pico P", null, prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it; refreshKeepingScroll() })
                        sub.addFull(secondaryFieldToggle(prefs.showSecPpp, labelColor) { prefs.showSecPpp = it; refreshKeepingScroll() })
                    },
                    topDp = 0,
                    bottomDp = 6,
                )
            }
        }

        if (!isFieldOnly) {
            addSectionBlock(
                root = root,
                section = PhaseSection.CYCLE_STYLE,
                title = "Gráficos circulares (I / D)",
                summary = cfg.dynamicCycleStyle.title,
                accent = cyan,
                checked = true,
            ) { box ->
                box.addFull(
                    bodyText(
                        "Estilo visual de los diales de ciclo izquierdo y derecho.",
                        quiet = true,
                    ),
                )
                DynamicCycleStyle.entries.forEach { styleOption ->
                    val isSelected = prefs.dynamicCycleStyle == styleOption
                    box.addWithMargin(
                        selectableStyleRow(
                            text = "${styleOption.title} — ${styleOption.subtitle}",
                            selected = isSelected,
                            accent = cyan,
                            textColor = labelColor,
                            onClick = {
                                prefs.dynamicCycleStyle = styleOption
                                refreshKeepingScroll()
                            },
                        ),
                        topDp = 3,
                        bottomDp = 3,
                    )
                }
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.TOP_STRIP_METRICS,
                title = "Fila superior (Izq · Centro · Der)",
                summary = if (cfg.topStripMetrics.isEmpty()) "Sin selección" else cfg.topStripMetrics.joinToString(" · ") { it.tag },
                accent = cyan,
                checked = cfg.topStripMetrics.isNotEmpty(),
            ) { box ->
                buildGroupedStripSelector(
                    box = box,
                    isTopRow = true,
                    slotMetrics = cfg.topStripMetrics,
                    otherRowMetrics = cfg.bottomStripMetrics,
                    currentSlot = activeTopSlot,
                    onSelectSlot = { activeTopSlot = it },
                    accent = cyan,
                    labelColor = labelColor,
                )
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.BOTTOM_STRIP_METRICS,
                title = "Fila inferior (Izq · Centro · Der)",
                summary = if (cfg.bottomStripMetrics.isEmpty()) "Sin selección" else cfg.bottomStripMetrics.joinToString(" · ") { it.tag },
                accent = amber,
                checked = cfg.bottomStripMetrics.isNotEmpty(),
            ) { box ->
                buildGroupedStripSelector(
                    box = box,
                    isTopRow = false,
                    slotMetrics = cfg.bottomStripMetrics,
                    otherRowMetrics = cfg.topStripMetrics,
                    currentSlot = activeBottomSlot,
                    onSelectSlot = { activeBottomSlot = it },
                    accent = amber,
                    labelColor = labelColor,
                )
            }
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun secondaryFieldToggle(
        initial: Boolean,
        labelColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(6), 0, dpi(2))
        addView(
            View(this@PhaseFieldsActivity).apply {
                setBackgroundColor(uiTheme().grid)
                alpha = 0.45f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    max(1, dpi(1)),
                ).apply {
                    bottomMargin = dpi(6)
                }
            },
        )
        addView(
            styledCheckBox(
                label = "Campo secundario debajo",
                initial = initial,
                textColor = if (initial) Color.rgb(0, 230, 118) else labelColor,
                onChanged = onChanged,
            ).apply {
                textSize = 13.5f
                maxLines = 2
                ellipsize = null
            },
        )
    }

    private fun buildDynamicFieldSummarySpannable(
        advanceText: String,
        pagesText: String,
        labelAccent: Int,
        bodyColor: Int,
    ): SpannableStringBuilder {
        val sb = SpannableStringBuilder()

        fun appendLabeledLine(prefix: String, content: String, addNewLine: Boolean) {
            val start = sb.length
            sb.append(prefix)
            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(labelAccent), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

            val valStart = sb.length
            sb.append(content)
            sb.setSpan(ForegroundColorSpan(bodyColor), valStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (addNewLine) {
                sb.append("\n")
            }
        }

        appendLabeledLine("Avance: ", advanceText, addNewLine = true)
        appendLabeledLine("Páginas: ", pagesText, addNewLine = false)
        return sb
    }

    private fun buildGroupedStripSelector(
        box: LinearLayout,
        isTopRow: Boolean,
        slotMetrics: List<BottomStripMetric>,
        otherRowMetrics: List<BottomStripMetric>,
        currentSlot: Int,
        onSelectSlot: (Int) -> Unit,
        accent: Int,
        labelColor: Int,
    ) {
        val safeSlot = currentSlot.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        onSelectSlot(safeSlot)

        box.addFull(
            bodyText(
                "Elige el hueco (Izquierda, Centro o Derecha) y luego la métrica. No se repiten entre arriba y abajo.",
                quiet = true,
            ),
        )
        box.addWithMargin(
            slotSelectorRow(
                selectedSlot = safeSlot,
                slotMetrics = slotMetrics,
                accent = accent,
                onSelectSlot = { idx ->
                    onSelectSlot(idx)
                    refreshKeepingScroll()
                },
            ),
            topDp = 4,
            bottomDp = 8,
        )

        val currentSlotMetric = slotMetrics.getOrNull(safeSlot)
        val categories = linkedMapOf<String, MutableList<BottomStripMetric>>()
        BottomStripMetric.entries.forEach { metric ->
            val cat = metricCategoryName(metric)
            categories.getOrPut(cat) { mutableListOf() }.add(metric)
        }

        categories.forEach { (catTitle, metricsInCat) ->
            box.addWithMargin(
                categorySubBox(catTitle, accent) { sub ->
                    metricsInCat.forEach { metric ->
                        val isInCurrentSlot = currentSlotMetric == metric
                        val sameRowPos = slotMetrics.indexOf(metric)
                        val blockedByOther = otherRowMetrics.contains(metric)
                        val otherLabel = if (isTopRow) "fila inferior" else "fila superior"
                        val statusHint = when {
                            isInCurrentSlot -> " · En ${slotName(safeSlot)}"
                            sameRowPos >= 0 -> " · En ${slotName(sameRowPos)} (intercambia)"
                            blockedByOther -> " · En $otherLabel (no disponible)"
                            else -> ""
                        }
                        sub.addFull(
                            exclusiveMetricBlock(
                                label = "${metric.tag} — ${metric.label}$statusHint",
                                checked = isInCurrentSlot,
                                enabled = !blockedByOther,
                                textColor = labelColor,
                                onChanged = {
                                    prefs.setStripSlotMetric(isTopRow = isTopRow, slotIndex = safeSlot, metric = metric)
                                    refreshKeepingScroll()
                                },
                            ),
                        )
                    }
                },
                topDp = 0,
                bottomDp = 10,
            )
        }
    }

    private fun metricCategoryName(metric: BottomStripMetric): String {
        val n = metric.name.uppercase()
        val l = metric.label.lowercase()
        return when {
            n.contains("VEL") || n.contains("SPEED") || n.contains("MED") || l.contains("velocidad") -> "VELOCIDAD"
            n.contains("DIST") || l.contains("distancia") -> "DISTANCIA"
            n.contains("PEND") || n.contains("ALT") || n.contains("ASC") || n.contains("SLOPE") || l.contains("pendiente") || l.contains("ascenso") -> "ALTIMETRÍA"
            n.contains("CAD") || l.contains("cadencia") || n.contains("rpm") -> "CADENCIA"
            n.contains("HR") || n.contains("FC") || n.contains("cardíaca") || n.contains("pulso") || l.contains("ppm") -> "FRECUENCIA CARDÍACA"
            n.contains("POW") || n.contains("POT") || n.contains("potencia") || n.contains("watts") -> "POTENCIA"
            n.contains("TIME") || n.contains("TIEMPO") || n.contains("DUR") || l.contains("tiempo") || l.contains("hora") -> "TIEMPO"
            else -> "OTRAS MÉTRICAS"
        }
    }

    private fun categorySubBox(
        title: String,
        accent: Int,
        buildInner: (LinearLayout) -> Unit,
    ): LinearLayout {
        val night = isNight()
        val subBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8f)
            setColor(if (night) Color.rgb(14, 24, 38) else Color.rgb(228, 236, 246))
            setStroke(max(1, dpi(1)), accent)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = subBg
            setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
            addView(subSectionText(title, accent))
            buildInner(this)
        }
    }

    private fun selectableStyleRow(
        text: String,
        selected: Boolean,
        accent: Int,
        textColor: Int,
        onClick: () -> Unit,
    ): LinearLayout {
        val night = isNight()
        val rowBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8f)
            setColor(
                when {
                    selected && night -> Color.rgb(16, 48, 68)
                    selected -> Color.rgb(218, 245, 255)
                    night -> Color.rgb(15, 21, 31)
                    else -> Color.rgb(232, 238, 245)
                },
            )
            setStroke(
                max(1, dpi(if (selected) 2 else 1)),
                if (selected) accent else if (night) Color.rgb(42, 58, 82) else Color.rgb(182, 194, 210),
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rowBg
            setPadding(dpi(8), dpi(6), dpi(10), dpi(6))
            val cb = styledCheckBox(
                label = text,
                initial = selected,
                textColor = if (selected) Color.rgb(0, 230, 118) else textColor,
                onChanged = { onClick() },
            ).apply {
                maxLines = 3
                ellipsize = null
            }
            addView(cb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            setOnClickListener { onClick() }
        }
    }

    private fun slotSelectorRow(
        selectedSlot: Int,
        slotMetrics: List<BottomStripMetric>,
        accent: Int,
        onSelectSlot: (Int) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        for (i in 0 until BottomStripMetric.MAX_STRIP_METRICS) {
            val tag = slotMetrics.getOrNull(i)?.tag ?: "—"
            val prefix = if (selectedSlot == i) "✓ " else ""
            val btn = modernButton(
                text = "$prefix${slotName(i).take(3).uppercase()}\n$tag",
                selected = selectedSlot == i,
                accent = accent,
                onClick = { onSelectSlot(i) },
            ).apply {
                textSize = 12.5f
                maxLines = 2
                ellipsize = null
                minWidth = 0
                minimumWidth = 0
            }
            val itemLp = LinearLayout.LayoutParams(0, dpi(48), 1f).apply {
                if (i > 0) leftMargin = dpi(4)
                if (i < BottomStripMetric.MAX_STRIP_METRICS - 1) rightMargin = dpi(4)
            }
            addView(btn, itemLp)
        }
    }

    private fun exclusiveMetricBlock(
        label: String,
        checked: Boolean,
        enabled: Boolean,
        textColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(5), 0, dpi(5))
        val effectiveColor = when {
            checked -> Color.rgb(0, 230, 118)
            !enabled -> uiTheme().quiet
            else -> textColor
        }
        val cb = styledCheckBox(
            label = label,
            initial = checked,
            textColor = effectiveColor,
            onChanged = { newChecked ->
                if (enabled) onChanged(newChecked)
            },
        ).apply {
            textSize = 13.5f
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.48f
            maxLines = 2
            ellipsize = null
        }
        addView(cb)
    }

    private fun pagesSummary(): String {
        val active = listOfNotNull(
            if (prefs.showNowPpRange || prefs.showAvgPp) "FP" else null,
            if (prefs.showNowPppRange || prefs.showAvgPpp) "Pico" else null,
            if (prefs.showBalanceCadencePage) "Balance·Cadencia" else null,
            if (prefs.showPcoPage) "PCO" else null,
            if (prefs.showPositionPage) "Pos %" else null,
            if (prefs.showPositionTimePage) "Tiempo" else null,
            if (prefs.showPowerInstantPage) "Pot" else null,
            if (prefs.showPowerAvgPage) "Pot+Med" else null,
            if (prefs.showPowerNormPage) "Pot+NP" else null,
        )
        return if (active.isEmpty()) "Sin páginas seleccionadas" else active.joinToString(" · ")
    }

    private fun autoLoopStepper(): LinearLayout = stepperCard(
        title = "Intervalo auto-loop: ${prefs.autoLoopSeconds} s",
        subtitle = "Rango 2–60 s",
        onMinus = {
            prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2)
            refreshKeepingScroll()
        },
        onPlus = {
            prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60)
            refreshKeepingScroll()
        },
    )

    private fun addSectionBlock(
        root: LinearLayout, section: PhaseSection, title: String, summary: String,
        accent: Int, checked: Boolean, buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val secCard = cardContainer(accentBorder = isOpen || checked).apply {
            if (isOpen) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10f)
                    setColor(activeBlockBg(accent))
                    setStroke(max(2, dpi(2)), accent)
                }
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(4), dpi(2), dpi(4), dpi(2))
        }
        val sectionCheck = styledCheckBox(
            label = "",
            initial = checked,
            textColor = if (checked) Color.rgb(0, 230, 118) else uiTheme().text,
            onChanged = {
                expandedSection = if (expandedSection == section) null else section
                refreshKeepingScroll()
            },
        ).apply {
            minWidth = 0
            minimumWidth = 0
        }
        headerRow.addView(sectionCheck, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val headerBtn = modernButton(
            text = "$title\n$summary",
            selected = isOpen || checked,
            accent = if (checked && !isOpen) Color.rgb(0, 230, 118) else accent,
        ) {
            expandedSection = if (expandedSection == section) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 3
            ellipsize = null
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(58)
            setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
        }
        headerRow.addView(headerBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        secCard.addFull(headerRow)

        if (isOpen) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(2), dpi(8), dpi(2), dpi(4))
            }
            buildContent(content)
            secCard.addFull(content)
        }

        root.addCard(secCard)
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

    private fun subSectionText(title: String, color: Int): TextView = bodyText(title).apply {
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(0, dpi(2), 0, dpi(6))
    }

    private fun optionBlock(
        label: String, help: String?, initial: Boolean, textColor: Int, onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(5), 0, dpi(5))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = if (initial) Color.rgb(0, 230, 118) else textColor,
            onChanged = onChanged,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            ellipsize = null
        }
        addView(cb)
        if (!help.isNullOrBlank()) {
            addView(
                bodyText(help, quiet = true).apply {
                    textSize = 13f
                    setPadding(dpi(30), dpi(2), 0, dpi(2))
                },
            )
        }
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}