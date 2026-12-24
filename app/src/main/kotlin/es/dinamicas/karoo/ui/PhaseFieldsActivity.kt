package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import es.dinamicas.karoo.data.AngleDisplayMode
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.BottomStripMetricGroup
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.Prefs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private enum class PhaseScreen {
    ROOT,
    FIELD_SELECTION,
    FIELD_CONFIGS_HUB,
    FIELD_ROTATION,
    CYCLE_STYLE,
    CYCLE_ANGLES,
    CYCLE_STRIPS,
}

class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private var currentScreen: PhaseScreen = PhaseScreen.ROOT
    private var focusMode: String? = null
    private var editingTopStrip: Boolean = true
    private var activeTopSlot: Int = 0
    private var activeBottomSlot: Int = 0
    private var scrollView: ScrollView? = null
    private var pendingScrollY: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        focusMode = intent?.getStringExtra(EXTRA_FOCUS_SECTION)
        currentScreen = when (focusMode) {
            SECTION_DYNAMIC_FIELD -> PhaseScreen.FIELD_CONFIGS_HUB
            SECTION_DYNAMIC_CYCLE -> PhaseScreen.CYCLE_STYLE
            else -> PhaseScreen.ROOT
        }
        renderScreen(resetScroll = true)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val parent = when (currentScreen) {
            PhaseScreen.ROOT -> null
            PhaseScreen.FIELD_CONFIGS_HUB ->
                if (focusMode == SECTION_DYNAMIC_FIELD) null else PhaseScreen.ROOT
            PhaseScreen.FIELD_SELECTION, PhaseScreen.FIELD_ROTATION ->
                if (focusMode == SECTION_DYNAMIC_FIELD) PhaseScreen.FIELD_CONFIGS_HUB else PhaseScreen.ROOT
            PhaseScreen.CYCLE_STYLE ->
                if (focusMode == SECTION_DYNAMIC_CYCLE) null else PhaseScreen.ROOT
            PhaseScreen.CYCLE_ANGLES, PhaseScreen.CYCLE_STRIPS ->
                if (focusMode == SECTION_DYNAMIC_CYCLE) PhaseScreen.CYCLE_STYLE else PhaseScreen.ROOT
        }
        if (parent != null) {
            currentScreen = parent
            renderScreen(resetScroll = true)
        } else {
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun navigate(to: PhaseScreen) {
        currentScreen = to
        renderScreen(resetScroll = true)
    }

    private fun renderScreen(resetScroll: Boolean = false) {
        val prevY = if (resetScroll) 0 else (scrollView?.scrollY ?: pendingScrollY)
        pendingScrollY = prevY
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

    private fun accentNeutral(night: Boolean): Int =
        if (night) Color.rgb(112, 162, 206) else Color.rgb(52, 94, 148)

    private fun accentActive(night: Boolean): Int =
        if (night) Color.rgb(56, 166, 224) else Color.rgb(24, 96, 168)

    private fun mutedCardBorder(night: Boolean): Int =
        if (night) Color.rgb(74, 94, 122) else Color.rgb(148, 164, 186)

    private fun mutedHighlightBorder(night: Boolean): Int =
        if (night) Color.rgb(92, 148, 192) else Color.rgb(56, 114, 174)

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
        0 -> "Izquierda"
        1 -> "Centro izquierda"
        2 -> "Centro derecha"
        else -> "Derecha"
    }

    private fun slotLabelColor(index: Int, night: Boolean): Int = if (night) {
        when (index) {
            0 -> Color.rgb(110, 202, 247)
            1 -> Color.rgb(138, 226, 188)
            2 -> Color.rgb(245, 205, 112)
            else -> Color.rgb(198, 166, 232)
        }
    } else {
        when (index) {
            0 -> Color.rgb(24, 96, 158)
            1 -> Color.rgb(22, 112, 98)
            2 -> Color.rgb(154, 98, 18)
            else -> Color.rgb(98, 48, 142)
        }
    }

    private fun shortFieldTitle(id: DynamicFieldId): String = when (id) {
        DynamicFieldId.BALANCE -> "Balance I/D"
        DynamicFieldId.PCO -> "PCO"
        DynamicFieldId.SMOOTHNESS -> "Suavidad"
        DynamicFieldId.TORQUE_EFFICIENCY -> "Eficiencia par"
        DynamicFieldId.POWER_PHASE -> "Fase (FP)"
        DynamicFieldId.PEAK_POWER_PHASE -> "Pico (PPP)"
    }

    private fun groupAccent(group: BottomStripMetricGroup, fallback: Int, night: Boolean): Int =
        if (night) {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(110, 202, 247)
                BottomStripMetricGroup.POSITION -> Color.rgb(138, 226, 188)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(239, 120, 140)
                else -> fallback
            }
        } else {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(24, 96, 158)
                BottomStripMetricGroup.POSITION -> Color.rgb(22, 112, 98)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(176, 38, 62)
                else -> fallback
            }
        }

    private fun buildScreenContent(): LinearLayout {
        val night = isNight()
        val theme = uiTheme()
        val root = vertical().apply { setPadding(dpi(10), dpi(6), dpi(10), dpi(10)) }
        val labelColor = theme.text
        val active = accentActive(night)
        val neutral = accentNeutral(night)
        val fpColor = if (night) Color.rgb(96, 188, 232) else Color.rgb(28, 102, 168)
        val pppColor = if (night) Color.rgb(236, 184, 92) else Color.rgb(176, 118, 24)
        val cfg = prefs.phaseDisplayConfig()

        when (currentScreen) {
            PhaseScreen.ROOT -> {
                addHeader(root, "DINÁMICAS", "Definición y vista en ruta")
                addNavCard(
                    root = root,
                    title = "Campos dinámicos",
                    subtitle = "Selección · Campos · Avance (${cfg.enabledDynamicFields.size}/6)",
                    accent = active,
                ) { navigate(PhaseScreen.FIELD_CONFIGS_HUB) }
                addNavCard(
                    root = root,
                    title = "Ciclo dinámico",
                    subtitle = "Gráfico · Grados · Filas",
                    accent = neutral,
                ) { navigate(PhaseScreen.CYCLE_STYLE) }
            }

            PhaseScreen.FIELD_SELECTION -> {
                addHeader(root, "Selección", "Activa y ordena páginas")
                addFieldTabs(root, active = PhaseScreen.FIELD_SELECTION, accent = active)
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    root.addCard(
                        flatCard(highlight = enabled, night = night).apply {
                            setPadding(dpi(8), dpi(4), dpi(8), dpi(4))
                            addFull(
                                compactOrderRow(
                                    index = index,
                                    lastIndex = order.lastIndex,
                                    label = "${index + 1}. ${shortFieldTitle(fieldId)}",
                                    enabled = enabled,
                                    accent = active,
                                    labelColor = labelColor,
                                    onToggle = {
                                        prefs.setFieldEnabled(fieldId, !enabled)
                                        renderScreen()
                                    },
                                    onUp = {
                                        prefs.moveField(fieldId, -1)
                                        renderScreen()
                                    },
                                    onDown = {
                                        prefs.moveField(fieldId, 1)
                                        renderScreen()
                                    },
                                ),
                            )
                        },
                        bottomMarginDp = 4,
                    )
                }
            }

            PhaseScreen.FIELD_CONFIGS_HUB -> {
                addHeader(root, "Campos", "Qué mide cada página")
                addFieldTabs(root, active = PhaseScreen.FIELD_CONFIGS_HUB, accent = active)

                addInlineMetricCard(root, "Balance", "Reparto I/D (50/50 = simétrico)", active, night) {
                    addFull(compactOptionRow("Mostrar % medio debajo", prefs.showSecBalance, active, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "PCO", "Apoyo lateral en el pedal (mm)", neutral, night) {
                    addFull(bodyText("Sin dato secundario.", quiet = true).apply {
                        textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    })
                }
                addInlineMetricCard(root, "Suavidad de pedaleo", "Uniformidad 360°", neutral, night) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecSmoothness, active, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Eficiencia del par", "Fuerza útil en biela", neutral, night) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecTorqueEfficiency, active, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Fase de potencia (FP)", "Tramo de empuje en el giro", active, night) {
                    addArcModeChips("Longitud", prefs.fpSecondaryMode, active) {
                        prefs.fpSecondaryMode = it
                        prefs.showSecFp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
                addInlineMetricCard(root, "Pico de potencia (PPP)", "Núcleo de fuerza de la fase", active, night) {
                    addArcModeChips("Longitud", prefs.pppSecondaryMode, active) {
                        prefs.pppSecondaryMode = it
                        prefs.showSecPpp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
            }

            PhaseScreen.FIELD_ROTATION -> {
                addHeader(root, "Avance", "Cambio en ruta")
                addFieldTabs(root, active = PhaseScreen.FIELD_ROTATION, accent = active)
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    addFull(
                        compactOptionRow(
                            label = "Por toque",
                            selected = prefs.pageTapRotation && !prefs.pageAutoLoop,
                            accent = active,
                            labelColor = labelColor,
                        ) {
                            prefs.pageAutoLoop = false
                            prefs.pageTapRotation = true
                            renderScreen()
                        },
                    )
                    addFull(
                        compactOptionRow(
                            label = "Auto-loop (${prefs.autoLoopSeconds} s)",
                            selected = prefs.pageAutoLoop,
                            accent = active,
                            labelColor = labelColor,
                        ) {
                            val next = !prefs.pageAutoLoop
                            prefs.pageAutoLoop = next
                            prefs.pageTapRotation = !next
                            renderScreen()
                        },
                    )
                    if (prefs.pageAutoLoop) {
                        val currentSec = prefs.autoLoopSeconds.coerceIn(1, 15)
                        val valueLabel = TextView(this@PhaseFieldsActivity).apply {
                            text = "Intervalo: $currentSec s (1–15 s)"
                            textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(labelColor)
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            setPadding(dpi(2), dpi(8), dpi(2), dpi(4))
                        }
                        addFull(valueLabel)
                        val seek = SeekBar(this@PhaseFieldsActivity).apply {
                            max = 14
                            progress = currentSec - 1
                            progressTintList = ColorStateList.valueOf(active)
                            thumbTintList = ColorStateList.valueOf(active)
                            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                                    if (!fromUser) return
                                    val sec = (progress + 1).coerceIn(1, 15)
                                    valueLabel.text = "Intervalo: $sec s (1–15 s)"
                                    prefs.autoLoopSeconds = sec
                                }
                                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                                override fun onStopTrackingTouch(bar: SeekBar?) { renderScreen() }
                            })
                        }
                        addFull(seek)
                        val row = LinearLayout(this@PhaseFieldsActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(6), 0, 0)
                        }
                        row.addView(miniBtn("− 1s", active) {
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceIn(1, 15); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(4) })
                        row.addView(miniBtn("+ 1s", active) {
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceIn(1, 15); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    }
                })
            }

            PhaseScreen.CYCLE_STYLE -> {
                addHeader(root, "Gráfico", "Estilo del ciclo I/D en ruta")
                addCycleTabs(root, active = PhaseScreen.CYCLE_STYLE, accent = active)
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(compactOptionRow(cycleStyleLabel(st), prefs.dynamicCycleStyle == st, active, labelColor) {
                            prefs.dynamicCycleStyle = st; renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    addFull(bodyText("Vista previa · ${cycleStyleLabel(prefs.dynamicCycleStyle)}", quiet = true).apply {
                        textSize = 11.5f; maxLines = 1
                    })
                    addFull(CyclePreviewView(
                        this@PhaseFieldsActivity,
                        style = prefs.dynamicCycleStyle,
                        angleMode = prefs.angleDisplayMode,
                        overlayAngles = false,
                        fpColor = fpColor,
                        pppColor = pppColor,
                        textColor = labelColor,
                        surfaceColor = theme.surface,
                        borderColor = mutedCardBorder(night),
                    ), heightPx = dpi(168))
                })
            }

            PhaseScreen.CYCLE_ANGLES -> {
                addHeader(root, "Grados", "Arcos y cotas sobre el ciclo")
                addCycleTabs(root, active = PhaseScreen.CYCLE_ANGLES, accent = active)
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(compactOptionRow(angleModeLabel(mode), prefs.angleDisplayMode == mode, active, labelColor) {
                            prefs.angleDisplayMode = mode; renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                    addFull(bodyText("Vista previa · ${angleModeLabel(prefs.angleDisplayMode)}", quiet = true).apply {
                        textSize = 11.5f; maxLines = 1
                    })
                    addFull(CyclePreviewView(
                        this@PhaseFieldsActivity,
                        style = prefs.dynamicCycleStyle,
                        angleMode = prefs.angleDisplayMode,
                        overlayAngles = true,
                        fpColor = fpColor,
                        pppColor = pppColor,
                        textColor = labelColor,
                        surfaceColor = theme.surface,
                        borderColor = mutedCardBorder(night),
                    ), heightPx = dpi(176))
                })
            }

            PhaseScreen.CYCLE_STRIPS -> {
                addHeader(root, "Filas", "Arriba y abajo")
                addCycleTabs(root, active = PhaseScreen.CYCLE_STRIPS, accent = active)
                buildStripSwitcherAndList(
                    root = root,
                    cfgTop = cfg.topStripMetrics,
                    cfgBottom = cfg.bottomStripMetrics,
                    accent = active,
                    labelColor = labelColor,
                    night = night,
                )
            }
        }
        return root
    }

    private fun flatCard(highlight: Boolean, night: Boolean): LinearLayout =
        vertical().apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8f)
                setColor(if (night) Color.rgb(17, 22, 32) else Color.rgb(240, 244, 249))
                setStroke(
                    if (highlight) max(1, dpi(2)) else max(1, dpi(1)),
                    if (highlight) mutedHighlightBorder(night) else mutedCardBorder(night),
                )
            }
        }

    private fun addInlineMetricCard(
        root: LinearLayout,
        title: String,
        subtitle: String,
        accent: Int,
        night: Boolean,
        content: LinearLayout.() -> Unit,
    ) {
        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(bodyText(title).apply {
                typeface = Typeface.DEFAULT_BOLD; textSize = 14f; setTextColor(accent)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dpi(4))
            })
            content()
        }, bottomMarginDp = 4)
    }

    private fun LinearLayout.addArcModeChips(
        secondaryLabel: String,
        current: ArcSecondaryMode,
        accent: Int,
        onSelect: (ArcSecondaryMode) -> Unit,
    ) {
        val row1 = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(chipBtn("Solo", current == ArcSecondaryMode.NONE, accent) { onSelect(ArcSecondaryMode.NONE) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { rightMargin = dpi(3) })
        row1.addView(chipBtn("+ Media", current == ArcSecondaryMode.ONE_AVG, accent) { onSelect(ArcSecondaryMode.ONE_AVG) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { leftMargin = dpi(3) })
        addFull(row1)

        val row2 = LinearLayout(this@PhaseFieldsActivity).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(4), 0, 0)
        }
        row2.addView(chipBtn("+ $secondaryLabel", current == ArcSecondaryMode.ONE_LENGTH, accent) { onSelect(ArcSecondaryMode.ONE_LENGTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { rightMargin = dpi(3) })
        row2.addView(chipBtn("+ Ambos", current == ArcSecondaryMode.TWO_BOTH, accent) { onSelect(ArcSecondaryMode.TWO_BOTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { leftMargin = dpi(3) })
        addFull(row2)
    }

    private fun chipBtn(label: String, selected: Boolean, accent: Int, onClick: () -> Unit) =
        modernButton(label, selected = selected, accent = accent, onClick = onClick).apply {
            textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            minWidth = 0; minimumWidth = 0; minimumHeight = 0
            setPadding(dpi(4), dpi(2), dpi(4), dpi(2))
        }

    private fun addFieldTabs(root: LinearLayout, active: PhaseScreen, accent: Int) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpi(2), 0, dpi(6))
        }
        val tabs = listOf(
            Triple("Selección", PhaseScreen.FIELD_SELECTION, accent),
            Triple("Campos", PhaseScreen.FIELD_CONFIGS_HUB, accent),
            Triple("Avance", PhaseScreen.FIELD_ROTATION, accent),
        )
        tabs.forEachIndexed { idx, (label, target, color) ->
            bar.addView(
                modernButton(label, selected = active == target, accent = color) { navigate(target) }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (idx > 0) leftMargin = dpi(3) },
            )
        }
        root.addView(bar)
    }

    private fun addCycleTabs(root: LinearLayout, active: PhaseScreen, accent: Int) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpi(2), 0, dpi(6))
        }
        val tabs = listOf(
            Triple("Gráfico", PhaseScreen.CYCLE_STYLE, accent),
            Triple("Grados", PhaseScreen.CYCLE_ANGLES, accent),
            Triple("Filas", PhaseScreen.CYCLE_STRIPS, accent),
        )
        tabs.forEachIndexed { idx, (label, target, color) ->
            bar.addView(
                modernButton(label, selected = active == target, accent = color) { navigate(target) }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (idx > 0) leftMargin = dpi(3) },
            )
        }
        root.addView(bar)
    }

    private fun buildStripSwitcherAndList(
        root: LinearLayout,
        cfgTop: List<BottomStripMetric>,
        cfgBottom: List<BottomStripMetric>,
        accent: Int,
        labelColor: Int,
        night: Boolean,
    ) {
        val switcher = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dpi(6))
        }
        switcher.addView(
            modernButton("Arriba", selected = editingTopStrip, accent = accent) {
                editingTopStrip = true; renderScreen()
            }.apply {
                textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minWidth = 0; minimumWidth = 0; minimumHeight = 0
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
        )
        switcher.addView(
            modernButton("Abajo", selected = !editingTopStrip, accent = accent) {
                editingTopStrip = false; renderScreen()
            }.apply {
                textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                minWidth = 0; minimumWidth = 0; minimumHeight = 0
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
        )
        root.addView(switcher)

        val activeRow = if (editingTopStrip) cfgTop else cfgBottom
        val otherRow = if (editingTopStrip) cfgBottom else cfgTop
        val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
            .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)

        val slotsGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dpi(6))
        }
        for (rowStart in 0 until BottomStripMetric.MAX_STRIP_METRICS step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                if (rowStart > 0) setPadding(0, dpi(4), 0, 0)
            }
            for (offset in 0..1) {
                val i = rowStart + offset
                if (i >= BottomStripMetric.MAX_STRIP_METRICS) break
                val metric = activeRow.getOrNull(i)
                val slotAccent = slotLabelColor(i, night)
                val selected = safeSlot == i
                val slotBox = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpi(6), dpi(5), dpi(6), dpi(5))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(7f)
                        setColor(if (night) Color.rgb(17, 22, 32) else Color.rgb(240, 244, 249))
                        setStroke(
                            if (selected) max(1, dpi(2)) else max(1, dpi(1)),
                            if (selected) mutedHighlightBorder(night) else mutedCardBorder(night),
                        )
                    }
                    addView(TextView(this@PhaseFieldsActivity).apply {
                        text = slotShortLabel(i)
                        textSize = 12.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(slotAccent)
                        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(TextView(this@PhaseFieldsActivity).apply {
                        text = metric?.label ?: "Sin asignar"
                        textSize = 11.5f
                        setTextColor(labelColor)
                        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    })
                    setOnClickListener {
                        if (editingTopStrip) activeTopSlot = i else activeBottomSlot = i
                        renderScreen()
                    }
                }
                row.addView(
                    slotBox,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (offset == 0) rightMargin = dpi(3) else leftMargin = dpi(3)
                    },
                )
            }
            slotsGrid.addView(row)
        }
        root.addView(slotsGrid)

        val currentSlotMetric = activeRow.getOrNull(safeSlot)
        val usedElsewhere = buildSet {
            activeRow.forEachIndexed { idx, m -> if (idx != safeSlot) add(m) }
            addAll(otherRow)
        }

        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedElsewhere }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, accent, night)
            root.addCard(flatCard(highlight = false, night = night).apply {
                setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
                addFull(bodyText(group.title).apply {
                    typeface = Typeface.DEFAULT_BOLD; setTextColor(color)
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                })
                available.forEach { metric ->
                    val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                    addFull(
                        compactOptionRow(
                            label = "${metric.tag}$unitPart · ${metric.label}",
                            selected = currentSlotMetric == metric,
                            accent = accent,
                            labelColor = labelColor,
                        ) {
                            prefs.setStripSlotMetric(
                                isTopRow = editingTopStrip,
                                slotIndex = safeSlot,
                                metric = metric,
                            )
                            renderScreen()
                        },
                    )
                }
            }, bottomMarginDp = 4)
        }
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
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textSize = 13f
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
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(compactOptionRow(label, enabled, accent, labelColor, onToggle), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val canUp = index > 0; val canDown = index < lastIndex
        addView(miniBtn("↑", accent, enabled = canUp) { if (canUp) onUp() }, LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(4) })
        addView(miniBtn("↓", accent, enabled = canDown) { if (canDown) onDown() }, LinearLayout.LayoutParams(dpi(34), dpi(32)).apply { leftMargin = dpi(3) })
    }

    private fun miniBtn(text: String, accent: Int, enabled: Boolean = true, onClick: () -> Unit) =
        modernButton(text, selected = false, accent = accent, onClick = onClick).apply {
            isEnabled = enabled; alpha = if (enabled) 1f else 0.35f; textSize = 12.5f
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0; setPadding(0, 0, 0, 0)
        }

    private fun addHeader(root: LinearLayout, title: String, subtitle: String) {
        root.addCard(flatCard(highlight = false, night = isNight()).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(titleText(title).apply { textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, bottomMarginDp = 4)
    }

    private fun addNavCard(root: LinearLayout, title: String, subtitle: String, accent: Int, onClick: () -> Unit) {
        root.addCard(flatCard(highlight = false, night = isNight()).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 14.5f; maxLines = 1 })
            addFull(bodyText(subtitle, quiet = true).apply { textSize = 11.5f; maxLines = 1; setPadding(0, 0, 0, dpi(4)) })
            addFull(modernButton("Abrir →", selected = false, accent = accent, onClick = onClick).apply {
                textSize = 12.5f; maxLines = 1; minimumHeight = 0; setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
            }, heightPx = dpi(32))
        }, bottomMarginDp = 4)
    }

    private inner class CyclePreviewView(
        context: Context,
        private val style: DynamicCycleStyle,
        private val angleMode: AngleDisplayMode,
        private val overlayAngles: Boolean,
        private val fpColor: Int,
        private val pppColor: Int,
        private val textColor: Int,
        private val surfaceColor: Int,
        private val borderColor: Int,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 8f || h <= 8f) return

            val topPad = if (overlayAngles) dp(20f) else dp(12f)
            val bottomPad = if (overlayAngles) dp(22f) else dp(10f)
            val availH = max(dp(48f), h - topPad - bottomPad)
            val halfW = (w - dp(12f)) * 0.5f
            val r = min(halfW * 0.62f, availH * 0.44f)
            val cy = topPad + availH * 0.52f

            drawLegCycle(
                canvas = canvas,
                cx = dp(4f) + halfW * 0.5f,
                cy = cy,
                r = r,
                legTag = "I",
                ppStartDeg = 1f,
                ppSweepDeg = 185f,
                pppStartDeg = 48f,
                pppSweepDeg = 57f,
                startLabel = "1°",
                endLabel = "186°",
            )
            drawLegCycle(
                canvas = canvas,
                cx = w - dp(4f) - halfW * 0.5f,
                cy = cy,
                r = r,
                legTag = "D",
                ppStartDeg = 1f,
                ppSweepDeg = 192f,
                pppStartDeg = 53f,
                pppSweepDeg = 57f,
                startLabel = "1°",
                endLabel = "193°",
            )
        }

        private fun drawLegCycle(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
            legTag: String,
            ppStartDeg: Float,
            ppSweepDeg: Float,
            pppStartDeg: Float,
            pppSweepDeg: Float,
            startLabel: String,
            endLabel: String,
        ) {
            val baseStroke = max(4f, r * 0.14f)
            val showPp = !overlayAngles || angleMode == AngleDisplayMode.BOTH || angleMode == AngleDisplayMode.PP_ONLY
            val showPpp = !overlayAngles || angleMode == AngleDisplayMode.BOTH || angleMode == AngleDisplayMode.PPP_ONLY

            // Anillo base de referencia 360°
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeWidth = max(2f, baseStroke * 0.55f)
            paint.color = Color.argb(120, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            canvas.drawCircle(cx, cy, r, paint)

            val ppStartCanvas = ppStartDeg - 90f
            val pppStartCanvas = pppStartDeg - 90f

            when (style) {
                DynamicCycleStyle.MINIMAL_ARC -> {
                    if (showPp) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = baseStroke
                        paint.color = fpColor
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStartCanvas, ppSweepDeg, false, paint)
                    }
                    if (overlayAngles && showPpp) {
                        val rInner = r * 0.76f
                        paint.strokeWidth = max(3.5f, baseStroke * 0.78f)
                        paint.color = pppColor
                        rect.set(cx - rInner, cy - rInner, cx + rInner, cy + rInner)
                        canvas.drawArc(rect, pppStartCanvas, pppSweepDeg, false, paint)
                    }
                }

                DynamicCycleStyle.FILLED_SECTOR -> {
                    if (showPp) {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(85, Color.red(fpColor), Color.green(fpColor), Color.blue(fpColor))
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStartCanvas, ppSweepDeg, true, paint)

                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = max(3f, baseStroke * 0.75f)
                        paint.color = fpColor
                        canvas.drawArc(rect, ppStartCanvas, ppSweepDeg, false, paint)
                    }
                    if (overlayAngles && showPpp) {
                        val rSector = r * 0.78f
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(175, Color.red(pppColor), Color.green(pppColor), Color.blue(pppColor))
                        rect.set(cx - rSector, cy - rSector, cx + rSector, cy + rSector)
                        canvas.drawArc(rect, pppStartCanvas, pppSweepDeg, true, paint)
                    }
                }

                DynamicCycleStyle.CONCENTRIC_HALO -> {
                    paint.style = Paint.Style.STROKE
                    paint.color = Color.argb(95, Color.red(surfaceColor), Color.green(surfaceColor), Color.blue(surfaceColor))
                    paint.strokeWidth = max(2f, baseStroke * 0.5f)
                    canvas.drawCircle(cx, cy, r * 0.76f, paint)

                    if (showPp) {
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = baseStroke * 1.15f
                        paint.color = fpColor
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStartCanvas, ppSweepDeg, false, paint)
                    }
                    if (overlayAngles && showPpp) {
                        val rHalo = r * 0.76f
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = max(4f, baseStroke * 0.85f)
                        paint.color = pppColor
                        rect.set(cx - rHalo, cy - rHalo, cx + rHalo, cy + rHalo)
                        canvas.drawArc(rect, pppStartCanvas, pppSweepDeg, false, paint)
                    }
                }
            }

            // Letra central I / D
            textPaint.color = textColor
            textPaint.textSize = max(14f, r * 0.48f)
            canvas.drawText(legTag, cx, cy + textPaint.textSize * 0.35f, textPaint)

            // Superposición de grados en la pestaña Grados
            if (overlayAngles && angleMode != AngleDisplayMode.NONE) {
                textPaint.textSize = dp(10.5f)
                if (showPp) {
                    textPaint.color = fpColor
                    canvas.drawText(startLabel, cx, max(dp(12f), cy - r - dp(5f)), textPaint)
                    canvas.drawText(endLabel, cx, min(height - dp(4f), cy + r + dp(13f)), textPaint)
                }
                if (showPpp) {
                    val midRad = Math.toRadians((pppStartDeg + pppSweepDeg * 0.5 - 90.0))
                    val tx = cx + (cos(midRad) * (r * 0.55f)).toFloat()
                    val ty = cy + (sin(midRad) * (r * 0.55f)).toFloat() + dp(3f)
                    textPaint.color = pppColor
                    canvas.drawText("PPP", tx, ty, textPaint)
                }
            }
        }
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}