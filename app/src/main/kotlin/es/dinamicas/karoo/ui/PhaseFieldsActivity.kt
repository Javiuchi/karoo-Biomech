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
            PhaseScreen.ORDER, PhaseScreen.CONFIGS_HUB, PhaseScreen.STYLE, PhaseScreen.TOP_STRIP, PhaseScreen.BOTTOM_STRIP, PhaseScreen.ROTATION -> PhaseScreen.ROOT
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
        val root = vertical()
        val labelColor = theme.text
        val cyan = accentCyan(night)
        val amber = accentAmber(night)
        val green = accentGreen(night)
        val cfg = prefs.phaseDisplayConfig()

        when (currentScreen) {
            PhaseScreen.ROOT -> {
                addHeader(root, "CICLO Y CAMPO", "Guardado automático · Toca un menú", showBack = false)
                addNavCard(root, "Orden y activación", "Qué páginas entran en el carrusel (${cfg.enabledDynamicFields.size}/6)", cyan) { navigate(PhaseScreen.ORDER) }
                addNavCard(root, "Configuración de campos", "Definición y datos secundarios de cada métrica", green) { navigate(PhaseScreen.CONFIGS_HUB) }
                addNavCard(root, "Gráficos circulares", "Círculo 360° (0° arriba) · ${cycleStyleLabel(cfg.dynamicCycleStyle)}", cyan) { navigate(PhaseScreen.STYLE) }
                addNavCard(root, "Fila superior", stripSummary(cfg.topStripMetrics), cyan) { navigate(PhaseScreen.TOP_STRIP) }
                addNavCard(root, "Fila inferior", stripSummary(cfg.bottomStripMetrics), amber) { navigate(PhaseScreen.BOTTOM_STRIP) }
                addNavCard(root, "Avance de páginas", if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Por toque", green) { navigate(PhaseScreen.ROTATION) }
            }
            PhaseScreen.ORDER -> {
                addHeader(root, "Orden y activación", "Activa o reordena las páginas del carrusel", showBack = true)
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    root.addCard(cardContainer(accentBorder = enabled).apply {
                        addFull(circleOptionRow("${index + 1}. ${fieldId.title}", enabled, cyan, labelColor) {
                            prefs.setFieldEnabled(fieldId, !enabled); renderScreen()
                        })
                        val row = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.HORIZONTAL }
                        row.addView(modernButton("↑", false, cyan) { if (index > 0) { prefs.moveField(fieldId, -1); renderScreen() } }.apply { isEnabled = index > 0 }, LinearLayout.LayoutParams(0, dpi(38), 1f).apply { rightMargin = dpi(4) })
                        row.addView(modernButton("↓", false, cyan) { if (index < order.lastIndex) { prefs.moveField(fieldId, 1); renderScreen() } }.apply { isEnabled = index < order.lastIndex }, LinearLayout.LayoutParams(0, dpi(38), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    })
                }
            }
            PhaseScreen.CONFIGS_HUB -> {
                addHeader(root, "Campos", "Elige una métrica para ver qué mide y ajustar", showBack = true)
                addNavCard(root, "Balance", "Reparto I/D de fuerza (50/50 = simétrico)", cyan) { navigate(PhaseScreen.CFG_BALANCE) }
                addNavCard(root, "PCO", "Apoyo lateral en pedal (mm)", cyan) { navigate(PhaseScreen.CFG_PCO) }
                addNavCard(root, "Suavidad de pedaleo", "Uniformidad del empuje en 360°", cyan) { navigate(PhaseScreen.CFG_SMOOTH) }
                addNavCard(root, "Eficiencia del par", "% de fuerza útil en la biela", cyan) { navigate(PhaseScreen.CFG_TE) }
                addNavCard(root, "Fase de potencia (FP)", "Tramo donde la pierna empuja", amber) { navigate(PhaseScreen.CFG_FP) }
                addNavCard(root, "Pico de potencia (PPP)", "Tramo de máxima fuerza dentro de FP", amber) { navigate(PhaseScreen.CFG_PPP) }
            }
            PhaseScreen.CFG_BALANCE -> {
                addHeader(root, "Balance", "Reparto I/D de fuerza (50/50 = simétrico)", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(circleOptionRow("Mostrar % medio debajo", prefs.showSecBalance, cyan, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_PCO -> {
                addHeader(root, "PCO", "Apoyo lateral en pedal (mm)", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(bodyText("Sin opciones secundarias adicionales.", quiet = true))
                })
            }
            PhaseScreen.CFG_SMOOTH -> {
                addHeader(root, "Suavidad de pedaleo", "Uniformidad del empuje en 360°", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(circleOptionRow("Mostrar media debajo", prefs.showSecSmoothness, cyan, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_TE -> {
                addHeader(root, "Eficiencia del par", "% de fuerza útil en la biela", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(circleOptionRow("Mostrar media debajo", prefs.showSecTorqueEfficiency, cyan, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency; renderScreen()
                    })
                })
            }
            PhaseScreen.CFG_FP -> buildArcScreen(root, "Fase de potencia (FP)", "Tramo donde la pierna empuja", "Longitud del arco", prefs.fpSecondaryMode, amber, labelColor) {
                prefs.fpSecondaryMode = it; prefs.showSecFp = it != ArcSecondaryMode.NONE; renderScreen()
            }
            PhaseScreen.CFG_PPP -> buildArcScreen(root, "Pico de potencia (PPP)", "Tramo de máxima fuerza dentro de FP", "Longitud del pico", prefs.pppSecondaryMode, amber, labelColor) {
                prefs.pppSecondaryMode = it; prefs.showSecPpp = it != ArcSecondaryMode.NONE; renderScreen()
            }
            PhaseScreen.STYLE -> {
                addHeader(root, "Gráficos circulares", "Círculo 360° (0° arriba) · Umbrales en Alertas", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(bodyText("Estilo de arcos", quiet = true))
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(circleOptionRow(cycleStyleLabel(st), prefs.dynamicCycleStyle == st, cyan, labelColor) {
                            prefs.dynamicCycleStyle = st; renderScreen()
                        })
                    }
                    addFull(bodyText("Grados mostrados", quiet = true).apply { setPadding(0, dpi(10), 0, dpi(2)) })
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(circleOptionRow(angleModeLabel(mode), prefs.angleDisplayMode == mode, amber, labelColor) {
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
                addHeader(root, "Avance de páginas", "Cómo cambiar de campo en ruta", showBack = true)
                root.addCard(cardContainer(accentBorder = true).apply {
                    addFull(circleOptionRow("Avance por toque", prefs.pageTapRotation && !prefs.pageAutoLoop, green, labelColor) {
                        prefs.pageAutoLoop = false; prefs.pageTapRotation = true; renderScreen()
                    })
                    addFull(circleOptionRow("Auto-loop (${prefs.autoLoopSeconds} s)", prefs.pageAutoLoop, green, labelColor) {
                        val next = !prefs.pageAutoLoop; prefs.pageAutoLoop = next; prefs.pageTapRotation = !next; renderScreen()
                    })
                    if (prefs.pageAutoLoop) {
                        val row = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(8), 0, 0) }
                        row.addView(modernButton("−", false, cyan) { prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2); renderScreen() }, LinearLayout.LayoutParams(0, dpi(42), 1f).apply { rightMargin = dpi(4) })
                        row.addView(modernButton("+", false, cyan) { prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60); renderScreen() }, LinearLayout.LayoutParams(0, dpi(42), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    }
                })
            }
        }
        return root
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
        root.addCard(cardContainer(accentBorder = true).apply {
            addFull(circleOptionRow("Solo principal", mode == ArcSecondaryMode.NONE, accent, labelColor) { onModeChanged(ArcSecondaryMode.NONE) })
            addFull(circleOptionRow("Principal + Media", mode == ArcSecondaryMode.ONE_AVG, accent, labelColor) { onModeChanged(ArcSecondaryMode.ONE_AVG) })
            addFull(circleOptionRow("Principal + $secondaryLabel", mode == ArcSecondaryMode.ONE_LENGTH, accent, labelColor) { onModeChanged(ArcSecondaryMode.ONE_LENGTH) })
            addFull(circleOptionRow("Principal + 2 secundarios", mode == ArcSecondaryMode.TWO_BOTH, accent, labelColor) { onModeChanged(ArcSecondaryMode.TWO_BOTH) })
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
        addHeader(root, title, "Elige hueco y métrica", showBack = true)
        val safeSlot = currentSlot.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val slotsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until BottomStripMetric.MAX_STRIP_METRICS) {
            val tag = slotMetrics.getOrNull(i)?.tag ?: "—"
            slotsRow.addView(
                modernButton("${slotShortLabel(i)}\n$tag", safeSlot == i, accent) { onSelectSlot(i) }.apply {
                    textSize = 12f; minWidth = 0; minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpi(48), 1f).apply { if (i > 0) leftMargin = dpi(3) },
            )
        }
        root.addCard(cardContainer(accentBorder = true).apply { addFull(slotsRow) })

        val currentSlotMetric = slotMetrics.getOrNull(safeSlot)
        val usedInOtherSlots = buildSet {
            slotMetrics.forEachIndexed { idx, m -> if (idx != safeSlot) add(m) }
            addAll(otherRowMetrics)
        }
        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedInOtherSlots }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, accent, night)
            root.addCard(cardContainer(accentBorder = false).apply {
                addFull(bodyText(group.title).apply { typeface = Typeface.DEFAULT_BOLD; setTextColor(color) })
                available.forEach { metric ->
                    val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                    addFull(circleOptionRow("${metric.tag}$unitPart — ${metric.label}", currentSlotMetric == metric, color, labelColor) {
                        prefs.setStripSlotMetric(isTopRow, safeSlot, metric); renderScreen()
                    })
                }
            })
        }
    }

    private fun addHeader(root: LinearLayout, title: String, subtitle: String, showBack: Boolean) {
        root.addCard(cardContainer(accentBorder = true).apply {
            if (showBack) {
                addFull(modernButton("← Volver", false, accentCyan(isNight())) { onBackPressed() }.apply { minHeight = dpi(42) })
            }
            addFull(titleText(title))
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 12f })
        })
    }

    private fun addNavCard(root: LinearLayout, title: String, subtitle: String, accent: Int, onClick: () -> Unit) {
        root.addCard(cardContainer(accentBorder = true).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = dp(10f)
                setColor(if (isNight()) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244))
                setStroke(max(1, dpi(2)), accent)
            }
            addFull(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 15f })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 12f; setPadding(0, dpi(2), 0, dpi(6)) })
            addFull(modernButton("Abrir →", selected = false, accent = accent, onClick = onClick).apply { minHeight = dpi(42) })
        })
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}