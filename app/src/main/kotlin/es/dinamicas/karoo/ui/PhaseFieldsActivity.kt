package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.BottomStripMetricGroup
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.PowerSecondaryMode
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

private enum class PhaseSection {
    FIELDS_ORDER_AND_ACTIVE,
    FIELD_CONFIGS,
    CYCLE_STYLE,
    TOP_STRIP_METRICS,
    BOTTOM_STRIP_METRICS,
    ROTATION_MODE,
}

class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var focusMode: String? = null
    private var expandedSection: PhaseSection? = PhaseSection.FIELDS_ORDER_AND_ACTIVE
    private var activeTopSlot: Int = 0
    private var activeBottomSlot: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        focusMode = intent?.getStringExtra(EXTRA_FOCUS_SECTION)
        expandedSection = when (focusMode) {
            SECTION_DYNAMIC_CYCLE -> PhaseSection.CYCLE_STYLE
            SECTION_DYNAMIC_FIELD -> PhaseSection.FIELDS_ORDER_AND_ACTIVE
            else -> PhaseSection.FIELDS_ORDER_AND_ACTIVE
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
        bottomDp: Int = 10,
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
        1 -> "Centro-izq"
        2 -> "Centro-der"
        else -> "Derecha"
    }

    private fun slotShortLabel(index: Int): String = when (index) {
        0 -> "IZQ"
        1 -> "C-I"
        2 -> "C-D"
        else -> "DER"
    }

    private fun cycleStyleLabel(style: DynamicCycleStyle): String = when (style) {
        DynamicCycleStyle.MINIMAL_ARC -> "Arco minimal"
        DynamicCycleStyle.FILLED_SECTOR -> "Sector relleno"
        DynamicCycleStyle.CONCENTRIC_HALO -> "Halo concéntrico"
    }

    private fun cycleStyleSubtitle(style: DynamicCycleStyle): String = when (style) {
        DynamicCycleStyle.MINIMAL_ARC -> "Trazos limpios para FP y PPP"
        DynamicCycleStyle.FILLED_SECTOR -> "Relleno angular suave en cada fase"
        DynamicCycleStyle.CONCENTRIC_HALO -> "Anillo interior con aviso de estado"
    }

    private fun groupAccent(group: BottomStripMetricGroup, fallback: Int): Int = when (group) {
        BottomStripMetricGroup.POWER -> Color.rgb(0, 229, 255)
        BottomStripMetricGroup.POSITION -> Color.rgb(0, 230, 118)
        BottomStripMetricGroup.ROUTE -> Color.rgb(255, 145, 0)
        BottomStripMetricGroup.CADENCE -> Color.rgb(41, 182, 246)
        BottomStripMetricGroup.HEART_RATE -> Color.rgb(255, 196, 0)
        else -> fallback
    }

    private fun hasAnyActiveRotation(): Boolean =
        (prefs.pageTapRotation && !prefs.pageAutoLoop) || prefs.pageAutoLoop

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val labelColor = uiTheme().text
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)
        val cfg = prefs.phaseDisplayConfig()
        val totalFields = DynamicFieldId.entries.size

        val isCycleOnly = focusMode == SECTION_DYNAMIC_CYCLE
        val isFieldOnly = focusMode == SECTION_DYNAMIC_FIELD

        val screenTitle = when {
            isCycleOnly -> "CICLO DINÁMICO"
            isFieldOnly -> "CAMPO DINÁMICO"
            else -> "CICLO Y CAMPO DINÁMICO"
        }

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText(screenTitle))
            addFull(
                bodyText(
                    "Activos: ${cfg.enabledDynamicFields.size}/$totalFields · Estilo: ${cycleStyleLabel(cfg.dynamicCycleStyle)}",
                    quiet = true,
                ).apply {
                    setPadding(0, dpi(2), 0, dpi(2))
                },
            )
        }
        root.addCard(topCard)

        if (!isCycleOnly) {
            addSectionBlock(
                root = root,
                section = PhaseSection.FIELDS_ORDER_AND_ACTIVE,
                title = "Orden y activación ($totalFields campos)",
                summary = "${cfg.enabledDynamicFields.size} activos",
                accent = cyan,
                checked = cfg.enabledDynamicFields.isNotEmpty(),
            ) { box ->
                box.addFull(
                    bodyText(
                        "Pulsa el circulito para activar/ocultar y usa ↑ / ↓ para ordenar.",
                        quiet = true,
                    ),
                )
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    box.addWithMargin(
                        fieldOrderRow(
                            positionNumber = index + 1,
                            fieldId = fieldId,
                            enabled = enabled,
                            canMoveUp = index > 0,
                            canMoveDown = index < order.lastIndex,
                            accent = cyan,
                            labelColor = labelColor,
                            onToggle = {
                                prefs.setFieldEnabled(fieldId, !enabled)
                                refreshKeepingScroll()
                            },
                            onMoveUp = {
                                prefs.moveField(fieldId, -1)
                                refreshKeepingScroll()
                            },
                            onMoveDown = {
                                prefs.moveField(fieldId, 1)
                                refreshKeepingScroll()
                            },
                        ),
                        topDp = 2,
                        bottomDp = 4,
                    )
                }
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.FIELD_CONFIGS,
                title = "Configuración por campo (1 a $totalFields)",
                summary = "Cajas y datos secundarios",
                accent = green,
                checked = true,
            ) { box ->
                buildPowerConfigBox(box, cyan, green, labelColor)
                buildBalanceConfigBox(box, cyan, labelColor)
                buildCadenceConfigBox(box, cyan, labelColor)
                buildPcoConfigBox(box, cyan, labelColor)
                buildPositionConfigBox(box, green, labelColor)
                buildSmoothnessConfigBox(box, cyan, labelColor)
                buildTorqueEfficiencyConfigBox(box, cyan, labelColor)
                buildArcConfigBox(
                    box = box,
                    title = "FASE DE POTENCIA (2 CAJAS: IZQ / DER)",
                    secondaryLabel = "Longitud del arco",
                    mode = prefs.fpSecondaryMode,
                    accent = amber,
                    labelColor = labelColor,
                    onModeChanged = {
                        prefs.fpSecondaryMode = it
                        prefs.showSecFp = it != ArcSecondaryMode.NONE
                        refreshKeepingScroll()
                    },
                )
                buildArcConfigBox(
                    box = box,
                    title = "PICO DE POTENCIA (2 CAJAS: IZQ / DER)",
                    secondaryLabel = "Longitud del pico",
                    mode = prefs.pppSecondaryMode,
                    accent = amber,
                    labelColor = labelColor,
                    onModeChanged = {
                        prefs.pppSecondaryMode = it
                        prefs.showSecPpp = it != ArcSecondaryMode.NONE
                        refreshKeepingScroll()
                    },
                )
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.ROTATION_MODE,
                title = "Avance de páginas",
                summary = if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Toque",
                accent = green,
                checked = hasAnyActiveRotation(),
            ) { box ->
                box.addFull(
                    circleOptionRow(
                        label = "Avance por toque",
                        selected = prefs.pageTapRotation && !prefs.pageAutoLoop,
                        accent = green,
                        textColor = labelColor,
                        onClick = {
                            prefs.pageAutoLoop = false
                            prefs.pageTapRotation = true
                            refreshKeepingScroll()
                        },
                    ),
                )
                box.addFull(
                    circleOptionRow(
                        label = "Auto-loop (${prefs.autoLoopSeconds} s)",
                        selected = prefs.pageAutoLoop,
                        accent = green,
                        textColor = labelColor,
                        onClick = {
                            val next = !prefs.pageAutoLoop
                            prefs.pageAutoLoop = next
                            prefs.pageTapRotation = !next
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
                summary = cycleStyleLabel(cfg.dynamicCycleStyle),
                accent = cyan,
                checked = true,
            ) { box ->
                DynamicCycleStyle.entries.forEach { styleOption ->
                    val isSelected = prefs.dynamicCycleStyle == styleOption
                    box.addWithMargin(
                        circleOptionRow(
                            label = "${cycleStyleLabel(styleOption)} — ${cycleStyleSubtitle(styleOption)}",
                            selected = isSelected,
                            accent = cyan,
                            textColor = labelColor,
                            onClick = {
                                prefs.dynamicCycleStyle = styleOption
                                refreshKeepingScroll()
                            },
                        ),
                        topDp = 2,
                        bottomDp = 2,
                    )
                }
            }

            addSectionBlock(
                root = root,
                section = PhaseSection.TOP_STRIP_METRICS,
                title = "Fila superior (${BottomStripMetric.MAX_STRIP_METRICS} huecos)",
                summary = cfg.topStripMetrics.joinToString(" · ") { it.tag },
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
                title = "Fila inferior (${BottomStripMetric.MAX_STRIP_METRICS} huecos)",
                summary = cfg.bottomStripMetrics.joinToString(" · ") { it.tag },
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

    private fun fieldOrderRow(
        positionNumber: Int,
        fieldId: DynamicFieldId,
        enabled: Boolean,
        canMoveUp: Boolean,
        canMoveDown: Boolean,
        accent: Int,
        labelColor: Int,
        onToggle: () -> Unit,
        onMoveUp: () -> Unit,
        onMoveDown: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(2), dpi(2), dpi(2), dpi(2))

        val opt = circleOptionRow(
            label = "$positionNumber. ${fieldId.title}",
            selected = enabled,
            accent = accent,
            textColor = labelColor,
            onClick = onToggle,
        )
        addView(opt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val upBtn = modernButton(
            text = "↑",
            selected = canMoveUp,
            accent = accent,
            onClick = { if (canMoveUp) onMoveUp() },
        ).apply {
            isEnabled = canMoveUp
            alpha = if (canMoveUp) 1f else 0.35f
            minWidth = dpi(38)
            minimumWidth = dpi(38)
            setPadding(dpi(6), dpi(4), dpi(6), dpi(4))
        }
        addView(
            upBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(36)).apply {
                leftMargin = dpi(4)
            },
        )

        val downBtn = modernButton(
            text = "↓",
            selected = canMoveDown,
            accent = accent,
            onClick = { if (canMoveDown) onMoveDown() },
        ).apply {
            isEnabled = canMoveDown
            alpha = if (canMoveDown) 1f else 0.35f
            minWidth = dpi(38)
            minimumWidth = dpi(38)
            setPadding(dpi(6), dpi(4), dpi(6), dpi(4))
        }
        addView(
            downBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(36)).apply {
                leftMargin = dpi(4)
            },
        )
    }

    private fun buildPowerConfigBox(
        box: LinearLayout,
        accent: Int,
        subAccent: Int,
        labelColor: Int,
    ) {
        val mode = prefs.powerSecondaryMode
        val isSingleSecondary = mode == PowerSecondaryMode.ONE_FTP_PCT || mode == PowerSecondaryMode.ONE_ZONE

        box.addWithMargin(
            categorySubBox("1. POTENCIA (3 CAJAS: INST / MED / NP)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Solo principal (W)",
                        selected = mode == PowerSecondaryMode.NONE,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.powerSecondaryMode = PowerSecondaryMode.NONE
                            prefs.showSecPower = false
                            refreshKeepingScroll()
                        },
                    ),
                )
                sub.addFull(
                    circleOptionRow(
                        label = "Principal + 1 secundario",
                        selected = isSingleSecondary,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            if (!isSingleSecondary) {
                                prefs.powerSecondaryMode = PowerSecondaryMode.ONE_FTP_PCT
                                prefs.showSecPower = true
                                refreshKeepingScroll()
                            }
                        },
                    ),
                )
                if (isSingleSecondary) {
                    sub.addFull(
                        bodyText("Elige cuál secundario mostrar:", quiet = true).apply {
                            setPadding(dpi(18), dpi(4), 0, dpi(2))
                        },
                    )
                    sub.addFull(
                        circleOptionRow(
                            label = "Solo % FTP",
                            selected = mode == PowerSecondaryMode.ONE_FTP_PCT,
                            accent = subAccent,
                            textColor = labelColor,
                            onClick = {
                                prefs.powerSecondaryMode = PowerSecondaryMode.ONE_FTP_PCT
                                refreshKeepingScroll()
                            },
                        ).apply { setPadding(dpi(18), dpi(4), dpi(4), dpi(4)) },
                    )
                    sub.addFull(
                        circleOptionRow(
                            label = "Solo Zona de potencia",
                            selected = mode == PowerSecondaryMode.ONE_ZONE,
                            accent = subAccent,
                            textColor = labelColor,
                            onClick = {
                                prefs.powerSecondaryMode = PowerSecondaryMode.ONE_ZONE
                                refreshKeepingScroll()
                            },
                        ).apply { setPadding(dpi(18), dpi(4), dpi(4), dpi(4)) },
                    )
                }
                sub.addFull(
                    circleOptionRow(
                        label = "Principal + 2 secundarios (% FTP y Zona)",
                        selected = mode == PowerSecondaryMode.TWO_BOTH,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.powerSecondaryMode = PowerSecondaryMode.TWO_BOTH
                            prefs.showSecPower = true
                            refreshKeepingScroll()
                        },
                    ),
                )
            },
        )
    }

    private fun buildBalanceConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        val showAvg = prefs.showSecBalance
        box.addWithMargin(
            categorySubBox("2. BALANCE (2 CAJAS: IZQ / DER)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Mostrar % medio debajo (secundario)",
                        selected = showAvg,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.showSecBalance = !showAvg
                            refreshKeepingScroll()
                        },
                    ),
                )
            },
        )
    }

    private fun buildCadenceConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        val showAvg = prefs.showSecCadence
        box.addWithMargin(
            categorySubBox("3. CADENCIA (3 CAJAS: INST / MÍN / MÁX)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Mostrar media debajo de la instantánea",
                        selected = showAvg,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.showSecCadence = !showAvg
                            refreshKeepingScroll()
                        },
                    ),
                )
            },
        )
    }

    private fun buildPcoConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        box.addWithMargin(
            categorySubBox("4. PCO", accent) { sub ->
                sub.addFull(
                    bodyText(
                        "Se mantiene tal como está configurado actualmente (sin campo secundario opcional).",
                        quiet = true,
                    ).apply {
                        setTextColor(labelColor)
                    },
                )
            },
        )
    }

    private fun buildPositionConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        val showTime = prefs.showSecPosition
        box.addWithMargin(
            categorySubBox("5. POSICIÓN (2 CAJAS: %·TIEMPO / VECES DE PIE)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Mostrar tiempo debajo del % (caja izquierda)",
                        selected = showTime,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.showSecPosition = !showTime
                            refreshKeepingScroll()
                        },
                    ),
                )
                sub.addFull(
                    bodyText(
                        "Caja derecha: veces que se ha estado de pie.",
                        quiet = true,
                    ),
                )
            },
        )
    }

    private fun buildSmoothnessConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        val showAvg = prefs.showSecSmoothness
        box.addWithMargin(
            categorySubBox("6. SUAVIDAD DE PEDALEO (2 CAJAS: IZQ / DER)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Mostrar media debajo en cada pierna",
                        selected = showAvg,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.showSecSmoothness = !showAvg
                            refreshKeepingScroll()
                        },
                    ),
                )
            },
        )
    }

    private fun buildTorqueEfficiencyConfigBox(
        box: LinearLayout,
        accent: Int,
        labelColor: Int,
    ) {
        val showAvg = prefs.showSecTorqueEfficiency
        box.addWithMargin(
            categorySubBox("7. EFICIENCIA DEL PAR (2 CAJAS: IZQ / DER)", accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Mostrar media debajo en cada pierna",
                        selected = showAvg,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            prefs.showSecTorqueEfficiency = !showAvg
                            refreshKeepingScroll()
                        },
                    ),
                )
            },
        )
    }

    private fun buildArcConfigBox(
        box: LinearLayout,
        title: String,
        secondaryLabel: String,
        mode: ArcSecondaryMode,
        accent: Int,
        labelColor: Int,
        onModeChanged: (ArcSecondaryMode) -> Unit,
    ) {
        val isSingleSecondary = mode == ArcSecondaryMode.ONE_AVG || mode == ArcSecondaryMode.ONE_LENGTH
        box.addWithMargin(
            categorySubBox(title, accent) { sub ->
                sub.addFull(
                    circleOptionRow(
                        label = "Solo principal (superior / inferior)",
                        selected = mode == ArcSecondaryMode.NONE,
                        accent = accent,
                        textColor = labelColor,
                        onClick = { onModeChanged(ArcSecondaryMode.NONE) },
                    ),
                )
                sub.addFull(
                    circleOptionRow(
                        label = "Principal + 1 secundario",
                        selected = isSingleSecondary,
                        accent = accent,
                        textColor = labelColor,
                        onClick = {
                            if (!isSingleSecondary) {
                                onModeChanged(ArcSecondaryMode.ONE_AVG)
                            }
                        },
                    ),
                )
                if (isSingleSecondary) {
                    sub.addFull(
                        bodyText("Elige cuál secundario mostrar:", quiet = true).apply {
                            setPadding(dpi(18), dpi(4), 0, dpi(2))
                        },
                    )
                    sub.addFull(
                        circleOptionRow(
                            label = "Solo Media",
                            selected = mode == ArcSecondaryMode.ONE_AVG,
                            accent = accent,
                            textColor = labelColor,
                            onClick = { onModeChanged(ArcSecondaryMode.ONE_AVG) },
                        ).apply { setPadding(dpi(18), dpi(4), dpi(4), dpi(4)) },
                    )
                    sub.addFull(
                        circleOptionRow(
                            label = "Solo $secondaryLabel",
                            selected = mode == ArcSecondaryMode.ONE_LENGTH,
                            accent = accent,
                            textColor = labelColor,
                            onClick = { onModeChanged(ArcSecondaryMode.ONE_LENGTH) },
                        ).apply { setPadding(dpi(18), dpi(4), dpi(4), dpi(4)) },
                    )
                }
                sub.addFull(
                    circleOptionRow(
                        label = "Principal + 2 secundarios (Media y $secondaryLabel)",
                        selected = mode == ArcSecondaryMode.TWO_BOTH,
                        accent = accent,
                        textColor = labelColor,
                        onClick = { onModeChanged(ArcSecondaryMode.TWO_BOTH) },
                    ),
                )
            },
        )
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
            topDp = 2,
            bottomDp = 10,
        )

        val currentSlotMetric = slotMetrics.getOrNull(safeSlot)
        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val groupColor = groupAccent(group, accent)
            box.addWithMargin(
                categorySubBox(group.title.uppercase(), groupColor) { sub ->
                    metrics.forEachIndexed { i, metric ->
                        val isInCurrentSlot = currentSlotMetric == metric
                        val sameRowPos = slotMetrics.indexOf(metric)
                        val blockedByOther = otherRowMetrics.contains(metric)
                        val suffix = when {
                            isInCurrentSlot -> " · ${slotName(safeSlot)}"
                            sameRowPos >= 0 -> " · En ${slotName(sameRowPos)}"
                            blockedByOther -> " · En otra fila"
                            else -> ""
                        }
                        val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                        val row = circleOptionRow(
                            label = "${metric.tag}$unitPart — ${metric.label}$suffix",
                            selected = isInCurrentSlot,
                            accent = groupColor,
                            textColor = labelColor,
                            enabled = !blockedByOther,
                            onClick = {
                                prefs.setStripSlotMetric(isTopRow = isTopRow, slotIndex = safeSlot, metric = metric)
                                refreshKeepingScroll()
                            },
                        )
                        sub.addView(
                            row,
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                topMargin = if (i == 0) dpi(2) else dpi(4)
                                bottomMargin = dpi(2)
                            },
                        )
                    }
                },
                topDp = 2,
                bottomDp = 10,
            )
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
            val btn = modernButton(
                text = "${slotShortLabel(i)}\n$tag",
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
                if (i > 0) leftMargin = dpi(3)
                if (i < BottomStripMetric.MAX_STRIP_METRICS - 1) rightMargin = dpi(3)
            }
            addView(btn, itemLp)
        }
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
        root: LinearLayout,
        section: PhaseSection,
        title: String,
        summary: String,
        accent: Int,
        checked: Boolean,
        buildContent: (LinearLayout) -> Unit,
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
        headerRow.addView(headerBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
        textSize = 13.5f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(0, dpi(2), 0, dpi(6))
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}