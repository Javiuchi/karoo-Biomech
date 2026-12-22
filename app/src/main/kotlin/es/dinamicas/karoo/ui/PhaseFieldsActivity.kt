package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.AngleDisplayMode
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.BottomStripMetricGroup
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

private enum class PhaseScreen {
    ROOT,
    ORDER,
    CONFIGS_HUB,
    CFG_BALANCE,
    CFG_PCO,
    CFG_SMOOTH,
    CFG_TE,
    CFG_FP,
    CFG_PPP,
    STYLE,
    TOP_STRIP,
    BOTTOM_STRIP,
    ROTATION,
}

class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private var currentScreen: PhaseScreen = PhaseScreen.ROOT
    private var focusMode: String? = null
    private var activeTopSlot: Int = 0
    private var activeBottomSlot: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        focusMode = intent?.getStringExtra(EXTRA_FOCUS_SECTION)
        currentScreen = when (focusMode) {
            SECTION_DYNAMIC_CYCLE -> PhaseScreen.STYLE
            SECTION_DYNAMIC_FIELD -> PhaseScreen.CONFIGS_HUB
            else -> PhaseScreen.ROOT
        }
        renderScreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val parent = when (currentScreen) {
            PhaseScreen.ROOT -> null
            PhaseScreen.CONFIGS_HUB -> if (focusMode == SECTION_DYNAMIC_FIELD) null else PhaseScreen.ROOT
            PhaseScreen.STYLE -> if (focusMode == SECTION_DYNAMIC_CYCLE) null else PhaseScreen.ROOT
            PhaseScreen.ORDER, PhaseScreen.TOP_STRIP, PhaseScreen.BOTTOM_STRIP, PhaseScreen.ROTATION -> PhaseScreen.ROOT
            PhaseScreen.CFG_BALANCE, PhaseScreen.CFG_PCO, PhaseScreen.CFG_SMOOTH, PhaseScreen.CFG_TE, PhaseScreen.CFG_FP, PhaseScreen.CFG_PPP -> PhaseScreen.CONFIGS_HUB
        }
        if (parent != null) {
            currentScreen = parent
            renderScreen()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun navigate(to: PhaseScreen) {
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

    private fun accentCyan(night: Boolean): Int = if (night) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)
    private fun accentAmber(night: Boolean): Int = if (night) Color.rgb(255, 234, 0) else Color.rgb(184, 138, 0)
    private fun accentGreen(night: Boolean): Int = if (night) Color.rgb(0, 230, 118) else Color.rgb(0, 128, 118)

    private fun cycleStyleLabel(style: DynamicCycleStyle): String = when (style) {
        DynamicCycleStyle.MINIMAL_ARC -> "Arco minimal"
        DynamicCycleStyle.FILLED_SECTOR -> "Sector relleno"
        DynamicCycleStyle.CONCENTRIC_HALO -> "Halo concéntrico"
    }

    private fun angleModeLabel(mode: AngleDisplayMode): String = when (mode) {
        AngleDisplayMode.BOTH -> "Ambos (FP y PPP)"
        AngleDisplayMode.PP_ONLY -> "Solo FP"
        AngleDisplayMode.PPP_ONLY -> "Solo PPP"
        AngleDisplayMode.NONE -> "Sin grados"
    }

    private fun slotShortLabel(index: Int): String = when (index) {
        0 -> "IZQ"; 1 -> "C-I"; 2 -> "C-D"; else -> "DER"
    }

    private fun stripSummary(metrics: List<BottomStripMetric>): String =
        if (metrics.isEmpty()) "Sin asignar" else metrics.joinToString(" · ") { it.tag }

    private fun groupAccent(group: BottomStripMetricGroup, fallback: Int, night: Boolean): Int =
        if (night) {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(0, 176, 255)
                BottomStripMetricGroup.POSITION -> Color.rgb(0, 230, 118)
                BottomStripMetricGroup.SPEED -> Color.rgb(41, 121, 255)
                BottomStripMetricGroup.DISTANCE -> Color.rgb(0, 230, 180)
                BottomStripMetricGroup.ELEVATION -> Color.rgb(255, 234, 0)
                BottomStripMetricGroup.CADENCE -> Color.rgb(129, 212, 250)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(255, 23, 68)
                BottomStripMetricGroup.OTHER -> fallback
            }
        } else {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(0, 82, 204)
                BottomStripMetricGroup.POSITION -> Color.rgb(0, 128, 118)
                BottomStripMetricGroup.SPEED -> Color.rgb(13, 59, 140)
                BottomStripMetricGroup.DISTANCE -> Color.rgb(0, 106, 128)
                BottomStripMetricGroup.ELEVATION -> Color.rgb(184, 138, 0)
                BottomStripMetricGroup.CADENCE -> Color.rgb(42, 82, 132)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(213, 0, 0)
                BottomStripMetricGroup.OTHER -> fallback
            }
        }

    private fun buildScreenContent(): LinearLayout {
        val night = isNight()
        val theme = uiTheme()
        val root = vertical().apply { setPadding(dpi(10), dpi(6), dpi(10), dpi(10)) }
        val labelColor = theme.text
        val cyan = accentCyan(night)
        val amber = accentAmber(night)
        val green = accentGreen(night)
        val cfg = prefs.phaseDisplayConfig()

        when (currentScreen) {
            PhaseScreen.ROOT -> {
                addHeader(root, "CICLO Y CAMPO", "Autoguardado · Toca un menú", showBack = false)
                addNavCard(root, "Orden y activación", "Carrusel (${cfg.enabledDynamicFields.size}/6)", cyan) { navigate(PhaseScreen.ORDER) }
                addNavCard(root, "Configuración de campos", "Métricas y datos secundarios", green) { navigate(PhaseScreen.CONFIGS_HUB) }
                addNavCard(root, "Gráficos circulares", "360° · ${cycleStyleLabel(cfg.dynamicCycleStyle)}", cyan) { navigate(PhaseScreen.STYLE) }
                addNavCard(root, "Fila superior", stripSummary(cfg.topStripMetrics), cyan) { navigate(PhaseScreen.TOP_STRIP) }
                addNavCard(root, "Fila inferior", stripSummary(cfg.bottomStripMetrics), amber) { navigate(PhaseScreen.BOTTOM_STRIP) }
                addNavCard(root, "Avance de páginas", if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Por toque", green) { navigate(PhaseScreen.ROTATION) }
            }
            PhaseScreen.ORDER -> {
                addHeader(root, "Orden y activación", "Activa o reordena páginas", showBack = true)
                addFieldModeBar(root, activeOrder = true, cyan = cyan, green = green)
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    root.addCard(
                        cardContainer(accentBorder = enabled).apply {
                            setPadding(dpi(8), dpi(4), dpi(8), dpi(4))
                            addFull(
                                compactOrderRow(
                                    index = index,
                                    lastIndex = order.lastIndex,
                                    label = "${index + 1}. ${shortFieldTitle(fieldId)}",
                                    enabled = enabled,
                                    accent = cyan,
                                    labelColor = labelColor,
                                    onToggle = { prefs.setFieldEnabled(fieldId, !enabled); renderScreen() },
                                    onUp = { prefs.moveField(fieldId, -1); renderScreen() },
                                    onDown = { prefs.moveField(fieldId, 1); renderScreen() },
                                ),
                            )
                        },
                        bottomMarginDp = 4,
                    )
                }
            }
            PhaseScreen.CONFIGS_HUB -> {
                addHeader(root, "Campos", "Elige métrica y ajusta", showBack = focusMode != SECTION_DYNAMIC_FIELD)
                addFieldModeBar(root, activeOrder = false, cyan = cyan, green = green)
                addNavCard(root, "Balance", "Reparto I/D (50/50 = simétrico)", cyan) { navigate(PhaseScreen.CFG_BALANCE) }
                addNavCard(root, "PCO", "Apoyo lateral en pedal (mm)", cyan) { navigate(PhaseScreen.CFG_PCO) }
                addNavCard(root, "Suavidad de pedaleo", "Uniformidad en 360°", cyan) { navigate(PhaseScreen.CFG_SMOOTH) }
                addNavCard(root, "Eficiencia del par", "Fuerza útil sobre la biela", cyan) { navigate(PhaseScreen.CFG_TE) }
                addNavCard(root, "Fase de potencia (FP)", "Tramo de empuje", amber) { navigate(PhaseScreen.CFG_FP) }
                addNavCard(root, "Pico de potencia (PPP)", "Núcleo de máxima fuerza", amber) { navigate(PhaseScreen.CFG_PPP) }
            }
            PhaseScreen.CFG_BALANCE -> {
                addHeader(root, "Balance", "Opciones de visualización", showBack = true)
                root.addCard(compactOptionCard {
                    addFull(compactOptionRow("Mostrar % medio debajo", prefs.showSecBalance, cyan, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_PCO -> {
                addHeader(root, "PCO", "Opciones de visualización", showBack = true)
                root.addCard(compactOptionCard {
                    addFull(bodyText("Sin opciones secundarias.", quiet = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                })
            }
            PhaseScreen.CFG_SMOOTH -> {
                addHeader(root, "Suavidad de pedaleo", "Opciones de visualización", showBack = true)
                root.addCard(compactOptionCard {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecSmoothness, cyan, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_TE -> {
                addHeader(root, "Eficiencia del par", "Opciones de visualización", showBack = true)
                root.addCard(compactOptionCard {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecTorqueEfficiency, cyan, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_FP -> buildArcScreen(root, "Fase de potencia (FP)", "Datos secundarios", "Longitud arco", prefs.fpSecondaryMode, amber, labelColor) {
                prefs.fpSecondaryMode = it; prefs.showSecFp = it != ArcSecondaryMode.NONE; renderScreen()
            }
            PhaseScreen.CFG_PPP -> buildArcScreen(root, "Pico de potencia (PPP)", "Datos secundarios", "Longitud pico", prefs.pppSecondaryMode, amber, labelColor) {
                prefs.pppSecondaryMode = it; prefs.showSecPpp = it != ArcSecondaryMode.NONE; renderScreen()
            }
            PhaseScreen.STYLE -> {
                addHeader(root, "Gráficos circulares", "Estilo y grados del ciclo", showBack = focusMode != SECTION_DYNAMIC_CYCLE)
                root.addCard(compactOptionCard {
                    addFull(bodyText("Estilo de arcos", quiet = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(compactOptionRow(cycleStyleLabel(st), prefs.dynamicCycleStyle == st, cyan, labelColor) {
                            prefs.dynamicCycleStyle = st; renderScreen()
                        })
                    }
                    addFull(bodyText("Grados mostrados", quiet = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dpi(6), 0, dpi(2)) })
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(compactOptionRow(angleModeLabel(mode), prefs.angleDisplayMode == mode, amber, labelColor) {
                            prefs.angleDisplayMode = mode; renderScreen()
                        })
                    }
                })
            }
            PhaseScreen.TOP_STRIP -> buildStripScreen(root, "Fila superior", true, cfg.topStripMetrics, cfg.bottomStripMetrics, activeTopSlot, cyan, labelColor, night) {
                activeTopSlot = it; renderScreen()
            }
            PhaseScreen.BOTTOM_STRIP -> buildStripScreen(root, "Fila inferior", false, cfg.bottomStripMetrics, cfg.topStripMetrics, activeBottomSlot, amber, labelColor, night) {
                activeBottomSlot = it; renderScreen()
            }
            PhaseScreen.ROTATION -> {
                addHeader(root, "Avance de páginas", "Cambio en ruta", showBack = true)
                root.addCard(compactOptionCard {
                    addFull(compactOptionRow("Avance por toque", prefs.pageTapRotation && !prefs.pageAutoLoop, green, labelColor) {
                        prefs.pageAutoLoop = false; prefs.pageTapRotation = true; renderScreen()
                    })
                    addFull(compactOptionRow("Auto-loop (${prefs.autoLoopSeconds} s)", prefs.pageAutoLoop, green, labelColor) {
                        val next = !prefs.pageAutoLoop; prefs.pageAutoLoop = next; prefs.pageTapRotation = !next; renderScreen()
                    })
                    if (prefs.pageAutoLoop) {
                        val row = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(6), 0, 0) }
                        row.addView(miniBtn("−", cyan) { prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2); renderScreen() }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(4) })
                        row.addView(miniBtn("+", cyan) { prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60); renderScreen() }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    }
                })
            }
        }
        return root
    }

    private fun addFieldModeBar(root: LinearLayout, activeOrder: Boolean, cyan: Int, green: Int) {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(
            modernButton("Campos", selected = !activeOrder, accent = green) { navigate(PhaseScreen.CONFIGS_HUB) }.apply {
                textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minimumHeight = 0; setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
        )
        bar.addView(
            modernButton("Orden", selected = activeOrder, accent = cyan) { navigate(PhaseScreen.ORDER) }.apply {
                textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minimumHeight = 0; setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
        )
        root.addCard(compactOptionCard { addFull(bar) }, bottomMarginDp = 4)
    }

    private fun shortFieldTitle(id: DynamicFieldId): String = when (id) {
        DynamicFieldId.BALANCE -> "Balance I/D"
        DynamicFieldId.PCO -> "PCO"
        DynamicFieldId.SMOOTHNESS -> "Suavidad"
        DynamicFieldId.TORQUE_EFFICIENCY -> "Eficiencia par"
        DynamicFieldId.POWER_PHASE -> "Fase (FP)"
        DynamicFieldId.PEAK_POWER_PHASE -> "Pico (PPP)"
    }

    private fun compactOptionCard(buildInner: LinearLayout.() -> Unit): LinearLayout =
        cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            buildInner()
        }

    private fun compactOptionRow(
        label: String,
        selected: Boolean,
        accent: Int,
        labelColor: Int,
        onClick: () -> Unit,
    ): LinearLayout = circleOptionRow(label, selected, accent, labelColor, onClick = onClick).apply {
        setPadding(dpi(2), dpi(2), dpi(2), dpi(2))
        (getChildAt(1) as? TextView)?.apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = 13f
        }
    }

    private fun compactOrderRow(
        index: Int,
        lastIndex: Int,
        label: String,
        enabled: Boolean,
        accent: Int,
        labelColor: Int,
        onToggle: () -> Unit,
        onUp: () -> Unit,
        onDown: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        val opt = compactOptionRow(label, enabled, accent, labelColor, onToggle)
        addView(opt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val canUp = index > 0
        val canDown = index < lastIndex
        addView(
            miniBtn("↑", accent, enabled = canUp) { if (canUp) onUp() },
            LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(4) },
        )
        addView(
            miniBtn("↓", accent, enabled = canDown) { if (canDown) onDown() },
            LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(3) },
        )
    }

    private fun miniBtn(text: String, accent: Int, enabled: Boolean = true, onClick: () -> Unit) =
        modernButton(text, selected = false, accent = accent, onClick = onClick).apply {
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.35f
            textSize = 13f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
        }

    private fun buildArcScreen(
        root: LinearLayout,
        title: String,
        hint: String,
        secondaryLabel: String,
        mode: ArcSecondaryMode,
        accent: Int,
        labelColor: Int,
        onModeChanged: (ArcSecondaryMode) -> Unit,
    ) {
        addHeader(root, title, hint, showBack = true)
        root.addCard(compactOptionCard {
            addFull(compactOptionRow("Solo principal", mode == ArcSecondaryMode.NONE, accent, labelColor) { onModeChanged(ArcSecondaryMode.NONE) })
            addFull(compactOptionRow("Principal + Media", mode == ArcSecondaryMode.ONE_AVG, accent, labelColor) { onModeChanged(ArcSecondaryMode.ONE_AVG) })
            addFull(compactOptionRow("Principal + $secondaryLabel", mode == ArcSecondaryMode.ONE_LENGTH, accent, labelColor) { onModeChanged(ArcSecondaryMode.ONE_LENGTH) })
            addFull(compactOptionRow("Principal + 2 secundarios", mode == ArcSecondaryMode.TWO_BOTH, accent, labelColor) { onModeChanged(ArcSecondaryMode.TWO_BOTH) })
        })
    }

    private fun buildStripScreen(
        root: LinearLayout,
        title: String,
        isTopRow: Boolean,
        slotMetrics: List<BottomStripMetric>,
        otherRowMetrics: List<BottomStripMetric>,
        currentSlot: Int,
        accent: Int,
        labelColor: Int,
        night: Boolean,
        onSelectSlot: (Int) -> Unit,
    ) {
        addHeader(root, title, "Hueco y métrica", showBack = true)
        val safeSlot = currentSlot.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val slotsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until BottomStripMetric.MAX_STRIP_METRICS) {
            val tag = slotMetrics.getOrNull(i)?.tag ?: "—"
            slotsRow.addView(
                modernButton("${slotShortLabel(i)} $tag", safeSlot == i, accent) { onSelectSlot(i) }.apply {
                    textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0; setPadding(dpi(3), dpi(3), dpi(3), dpi(3))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (i > 0) leftMargin = dpi(3) },
            )
        }
        root.addCard(compactOptionCard { addFull(slotsRow) }, bottomMarginDp = 4)

        val currentSlotMetric = slotMetrics.getOrNull(safeSlot)
        val usedInOtherSlots = buildSet {
            slotMetrics.forEachIndexed { idx, m -> if (idx != safeSlot) add(m) }
            addAll(otherRowMetrics)
        }
        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedInOtherSlots }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, accent, night)
            root.addCard(compactOptionCard {
                addFull(bodyText(group.title).apply { typeface = Typeface.DEFAULT_BOLD; setTextColor(color); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                available.forEach { metric ->
                    val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                    addFull(compactOptionRow("${metric.tag}$unitPart · ${metric.label}", currentSlotMetric == metric, color, labelColor) {
                        prefs.setStripSlotMetric(isTopRow, safeSlot, metric); renderScreen()
                    })
                }
            }, bottomMarginDp = 4)
        }
    }

    private fun addHeader(root: LinearLayout, title: String, subtitle: String, showBack: Boolean) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            if (showBack) {
                addFull(
                    modernButton("← Volver", false, accentCyan(isNight())) { onBackPressed() }.apply {
                        textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        minimumHeight = 0; setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
                    },
                    heightPx = dpi(32),
                )
            }
            addFull(titleText(title).apply { textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dpi(3), 0, dpi(1)) })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, bottomMarginDp = 4)
    }

    private fun addNavCard(root: LinearLayout, title: String, subtitle: String, accent: Int, onClick: () -> Unit) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = dp(10f)
                setColor(if (isNight()) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244))
                setStroke(max(1, dpi(2)), accent)
            }
            addFull(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 14.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 0, 0, dpi(4)) })
            addFull(
                modernButton("Abrir →", selected = false, accent = accent, onClick = onClick).apply {
                    textSize = 12.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minimumHeight = 0; setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
                },
                heightPx = dpi(32),
            )
        }, bottomMarginDp = 4)
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}