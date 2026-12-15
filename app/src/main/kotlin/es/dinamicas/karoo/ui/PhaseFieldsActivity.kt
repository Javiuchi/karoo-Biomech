package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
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
            SECTION_DYNAMIC_FIELD -> PhaseSection.PAGES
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
        val screenSubtitle = when {
            isCycleOnly -> "Gráficos circulares I / D y 3+3 campos nativos · ${cfg.dynamicCycleStyle.title}"
            isFieldOnly -> "Páginas dinámicas y avance · ${if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Toque"}"
            else -> "Ciclo Dinámico: ${cfg.dynamicCycleStyle.title} · Campo Dinámico: ${if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Toque"}"
        }

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(screenTitle))
            addFull(
                bodyText(screenSubtitle, quiet = true).apply {
                    setPadding(0, dpi(2), 0, dpi(2))
                },
            )
        }
        root.addCard(topCard)

        if (!isCycleOnly) {
            addSectionBlock(
                root = root,
                section = PhaseSection.PAGES,
                title = "Páginas dinámicas",
                summary = pagesSummary(),
                accent = cyan,
                checked = hasAnyActivePage(),
            ) { box ->
                box.addFull(subSectionText("Fase de potencia (FP)", labelColor))
                box.addFull(optionBlock("Rango angular FP instantánea", null, prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Media FP", null, prefs.showAvgPp, labelColor) { prefs.showAvgPp = it; refreshKeepingScroll() })

                box.addFull(subSectionText("Pico de potencia (PPP)", labelColor))
                box.addFull(optionBlock("Rango angular Pico P instantáneo", null, prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Media Pico P", null, prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it; refreshKeepingScroll() })

                box.addFull(subSectionText("Potencia", labelColor))
                box.addFull(optionBlock("Potencia instantánea", null, prefs.showPowerInstantPage, labelColor) { prefs.showPowerInstantPage = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Potencia instantánea + Media", null, prefs.showPowerAvgPage, labelColor) { prefs.showPowerAvgPage = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Potencia instantánea + Normalizada", null, prefs.showPowerNormPage, labelColor) { prefs.showPowerNormPage = it; refreshKeepingScroll() })

                box.addFull(subSectionText("Balance, cadencia, PCO y posición", labelColor))
                box.addFull(optionBlock("Balance IZQ / DER y Cadencia", null, prefs.showBalanceCadencePage, labelColor) { prefs.showBalanceCadencePage = it; refreshKeepingScroll() })
                box.addFull(optionBlock("PCO (mm y dirección)", null, prefs.showPcoPage, labelColor) { prefs.showPcoPage = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Posición (% sentado / de pie)", null, prefs.showPositionPage, labelColor) { prefs.showPositionPage = it; refreshKeepingScroll() })
                box.addFull(optionBlock("Tiempo sentado / de pie", null, prefs.showPositionTimePage, labelColor) { prefs.showPositionTimePage = it; refreshKeepingScroll() })
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.ROTATION_MODE,
                title = "Avance de páginas",
                summary = if (prefs.pageAutoLoop) "Auto-loop ${prefs.autoLoopSeconds}s" else "Toque",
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
                    box.addFull(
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
                    )
                }
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.TOP_STRIP_METRICS,
                title = "Fila superior (Izq · Centro · Der)",
                summary = cfg.topStripMetrics.joinToString(" · ") { it.tag },
                accent = cyan,
                checked = cfg.topStripMetrics.isNotEmpty(),
            ) { box ->
                val topList = cfg.topStripMetrics
                val bottomList = cfg.bottomStripMetrics
                val safeSlot = activeTopSlot.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
                activeTopSlot = safeSlot

                box.addFull(
                    bodyText(
                        "Elige el hueco (Izquierda, Centro o Derecha) y luego la métrica. No se repiten entre arriba y abajo.",
                        quiet = true,
                    ),
                )
                box.addFull(
                    slotSelectorRow(
                        selectedSlot = safeSlot,
                        slotMetrics = topList,
                        accent = cyan,
                        onSelectSlot = { idx ->
                            activeTopSlot = idx
                            refreshKeepingScroll()
                        },
                    ),
                )
                val currentSlotMetric = topList.getOrNull(safeSlot)
                BottomStripMetric.entries.forEach { metric ->
                    val isInCurrentSlot = currentSlotMetric == metric
                    val topPos = topList.indexOf(metric)
                    val blockedByBottom = bottomList.contains(metric)
                    val statusHint = when {
                        isInCurrentSlot -> " · En ${slotName(safeSlot)}"
                        topPos >= 0 -> " · En ${slotName(topPos)} (intercambia)"
                        blockedByBottom -> " · En fila inferior (no disponible)"
                        else -> ""
                    }
                    box.addFull(
                        exclusiveMetricBlock(
                            label = "${metric.tag} — ${metric.label}$statusHint",
                            checked = isInCurrentSlot,
                            enabled = !blockedByBottom,
                            textColor = labelColor,
                            onChanged = {
                                prefs.setStripSlotMetric(isTopRow = true, slotIndex = safeSlot, metric = metric)
                                refreshKeepingScroll()
                            },
                        ),
                    )
                }
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.BOTTOM_STRIP_METRICS,
                title = "Fila inferior (Izq · Centro · Der)",
                summary = cfg.bottomStripMetrics.joinToString(" · ") { it.tag },
                accent = amber,
                checked = cfg.bottomStripMetrics.isNotEmpty(),
            ) { box ->
                val topList = cfg.topStripMetrics
                val bottomList = cfg.bottomStripMetrics
                val safeSlot = activeBottomSlot.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
                activeBottomSlot = safeSlot

                box.addFull(
                    bodyText(
                        "Elige el hueco (Izquierda, Centro o Derecha) y luego la métrica. No se repiten entre arriba y abajo.",
                        quiet = true,
                    ),
                )
                box.addFull(
                    slotSelectorRow(
                        selectedSlot = safeSlot,
                        slotMetrics = bottomList,
                        accent = amber,
                        onSelectSlot = { idx ->
                            activeBottomSlot = idx
                            refreshKeepingScroll()
                        },
                    ),
                )
                val currentSlotMetric = bottomList.getOrNull(safeSlot)
                BottomStripMetric.entries.forEach { metric ->
                    val isInCurrentSlot = currentSlotMetric == metric
                    val botPos = bottomList.indexOf(metric)
                    val blockedByTop = topList.contains(metric)
                    val statusHint = when {
                        isInCurrentSlot -> " · En ${slotName(safeSlot)}"
                        botPos >= 0 -> " · En ${slotName(botPos)} (intercambia)"
                        blockedByTop -> " · En fila superior (no disponible)"
                        else -> ""
                    }
                    box.addFull(
                        exclusiveMetricBlock(
                            label = "${metric.tag} — ${metric.label}$statusHint",
                            checked = isInCurrentSlot,
                            enabled = !blockedByTop,
                            textColor = labelColor,
                            onChanged = {
                                prefs.setStripSlotMetric(isTopRow = false, slotIndex = safeSlot, metric = metric)
                                refreshKeepingScroll()
                            },
                        ),
                    )
                }
            }
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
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
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpi(3)
                bottomMargin = dpi(3)
            }
            layoutParams = lp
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
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dpi(4)
            bottomMargin = dpi(6)
        }
        layoutParams = lp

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
        setPadding(0, dpi(4), 0, dpi(4))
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
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.48f
            maxLines = 3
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
        return if (active.isEmpty()) "FP" else active.joinToString(" · ")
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
                setPadding(dpi(2), dpi(6), dpi(2), dpi(2))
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
        ).apply {
            maxLines = 3
            ellipsize = null
        }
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

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}