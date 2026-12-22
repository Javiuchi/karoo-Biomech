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

    private fun accentCyan(night: Boolean): Int =
        if (night) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)

    private fun accentAmber(night: Boolean): Int =
        if (night) Color.rgb(255, 234, 0) else Color.rgb(184, 138, 0)

    private fun accentGreen(night: Boolean): Int =
        if (night) Color.rgb(0, 230, 118) else Color.rgb(0, 128, 118)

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
            0 -> Color.rgb(79, 195, 247)    // Azul celeste
            1 -> Color.rgb(105, 240, 174)   // Verde menta
            2 -> Color.rgb(255, 213, 79)    // Ámbar / dorado
            else -> Color.rgb(206, 147, 216) // Lavanda
        }
    } else {
        when (index) {
            0 -> Color.rgb(2, 119, 189)
            1 -> Color.rgb(0, 121, 107)
            2 -> Color.rgb(178, 106, 0)
            else -> Color.rgb(106, 27, 154)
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
                addHeader(root, "DINÁMICAS", "Guardado al instante")
                addNavCard(
                    root = root,
                    title = "Campos dinámicos",
                    subtitle = "Selección · Campos · Avance (${cfg.enabledDynamicFields.size}/6)",
                    accent = green,
                ) { navigate(PhaseScreen.FIELD_CONFIGS_HUB) }
                addNavCard(
                    root = root,
                    title = "Ciclo dinámico",
                    subtitle = "Gráfico · Grados · Filas",
                    accent = cyan,
                ) { navigate(PhaseScreen.CYCLE_STYLE) }
            }

            PhaseScreen.FIELD_SELECTION -> {
                addHeader(root, "Selección", "Activa y ordena páginas")
                addFieldTabs(root, active = PhaseScreen.FIELD_SELECTION, cyan = cyan, green = green, amber = amber)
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
                addHeader(root, "Campos", "Métricas y opciones")
                addFieldTabs(root, active = PhaseScreen.FIELD_CONFIGS_HUB, cyan = cyan, green = green, amber = amber)

                addInlineMetricCard(root, "Balance", "Reparto I/D (50/50 = simétrico)", cyan) {
                    addFull(compactOptionRow("Mostrar % medio debajo", prefs.showSecBalance, cyan, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "PCO", "Apoyo lateral (mm)", cyan) {
                    addFull(bodyText("Sin dato secundario.", quiet = true).apply {
                        textSize = 11.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
                addInlineMetricCard(root, "Suavidad de pedaleo", "Uniformidad 360°", cyan) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecSmoothness, cyan, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Eficiencia del par", "Fuerza útil en biela", cyan) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecTorqueEfficiency, cyan, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Fase de potencia (FP)", "Tramo de empuje", amber) {
                    addArcModeChips("Longitud", prefs.fpSecondaryMode, amber) {
                        prefs.fpSecondaryMode = it
                        prefs.showSecFp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
                addInlineMetricCard(root, "Pico de potencia (PPP)", "Núcleo de fuerza", amber) {
                    addArcModeChips("Longitud", prefs.pppSecondaryMode, amber) {
                        prefs.pppSecondaryMode = it
                        prefs.showSecPpp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
            }

            PhaseScreen.FIELD_ROTATION -> {
                addHeader(root, "Avance", "Cambio en ruta")
                addFieldTabs(root, active = PhaseScreen.FIELD_ROTATION, cyan = cyan, green = green, amber = amber)
                root.addCard(compactOptionCard {
                    addFull(
                        compactOptionRow(
                            label = "Por toque",
                            selected = prefs.pageTapRotation && !prefs.pageAutoLoop,
                            accent = green,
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
                            accent = green,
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
                            textSize = 12.5f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(labelColor)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(dpi(2), dpi(8), dpi(2), dpi(4))
                        }
                        addFull(valueLabel)

                        val seek = SeekBar(this@PhaseFieldsActivity).apply {
                            max = 14
                            progress = currentSec - 1
                            progressTintList = ColorStateList.valueOf(cyan)
                            thumbTintList = ColorStateList.valueOf(cyan)
                            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                                    if (!fromUser) return
                                    val sec = (progress + 1).coerceIn(1, 15)
                                    valueLabel.text = "Intervalo: $sec s (1–15 s)"
                                    prefs.autoLoopSeconds = sec
                                }

                                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                                override fun onStopTrackingTouch(bar: SeekBar?) {
                                    renderScreen()
                                }
                            })
                        }
                        addFull(seek)

                        val row = LinearLayout(this@PhaseFieldsActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            setPadding(0, dpi(6), 0, 0)
                        }
                        row.addView(
                            miniBtn("− 1s", cyan) {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceIn(1, 15)
                                renderScreen()
                            },
                            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(4) },
                        )
                        row.addView(
                            miniBtn("+ 1s", cyan) {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceIn(1, 15)
                                renderScreen()
                            },
                            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(4) },
                        )
                        addFull(row)
                    }
                })
            }

            PhaseScreen.CYCLE_STYLE -> {
                addHeader(root, "Gráfico", "Estilo del círculo 360°")
                addCycleTabs(root, active = PhaseScreen.CYCLE_STYLE, cyan = cyan, amber = amber, green = green)
                root.addCard(compactOptionCard {
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(compactOptionRow(cycleStyleLabel(st), prefs.dynamicCycleStyle == st, cyan, labelColor) {
                            prefs.dynamicCycleStyle = st
                            renderScreen()
                        })
                    }
                })
                root.addCard(compactOptionCard {
                    addFull(bodyText("Vista previa 360°", quiet = true).apply {
                        textSize = 11.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = prefs.dynamicCycleStyle,
                            angleMode = prefs.angleDisplayMode,
                            showAngles = false,
                            cyan = cyan,
                            amber = amber,
                            textColor = labelColor,
                            surfaceColor = theme.surface,
                        ),
                        heightPx = dpi(180),
                    )
                })
            }

            PhaseScreen.CYCLE_ANGLES -> {
                addHeader(root, "Grados", "FP y PPP en pantalla")
                addCycleTabs(root, active = PhaseScreen.CYCLE_ANGLES, cyan = cyan, amber = amber, green = green)
                root.addCard(compactOptionCard {
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(compactOptionRow(angleModeLabel(mode), prefs.angleDisplayMode == mode, amber, labelColor) {
                            prefs.angleDisplayMode = mode
                            renderScreen()
                        })
                    }
                })
                root.addCard(compactOptionCard {
                    addFull(bodyText("Vista previa de grados (360°)", quiet = true).apply {
                        textSize = 11.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = prefs.dynamicCycleStyle,
                            angleMode = prefs.angleDisplayMode,
                            showAngles = true,
                            cyan = cyan,
                            amber = amber,
                            textColor = labelColor,
                            surfaceColor = theme.surface,
                        ),
                        heightPx = dpi(180),
                    )
                })
            }

            PhaseScreen.CYCLE_STRIPS -> {
                addHeader(root, "Filas", "Arriba y abajo")
                addCycleTabs(root, active = PhaseScreen.CYCLE_STRIPS, cyan = cyan, amber = amber, green = green)
                buildStripSwitcherAndList(
                    root = root,
                    cfgTop = cfg.topStripMetrics,
                    cfgBottom = cfg.bottomStripMetrics,
                    cyan = cyan,
                    amber = amber,
                    labelColor = labelColor,
                    night = night,
                )
            }
        }
        return root
    }

    private fun addInlineMetricCard(
        root: LinearLayout,
        title: String,
        subtitle: String,
        accent: Int,
        content: LinearLayout.() -> Unit,
    ) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (isNight()) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244))
                setStroke(max(1, dpi(2)), accent)
            }
            addFull(bodyText(title).apply {
                typeface = Typeface.DEFAULT_BOLD
                textSize = 14f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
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
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpi(4), 0, 0)
        }
        row2.addView(chipBtn("+ $secondaryLabel", current == ArcSecondaryMode.ONE_LENGTH, accent) { onSelect(ArcSecondaryMode.ONE_LENGTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { rightMargin = dpi(3) })
        row2.addView(chipBtn("+ Ambos", current == ArcSecondaryMode.TWO_BOTH, accent) { onSelect(ArcSecondaryMode.TWO_BOTH) }, LinearLayout.LayoutParams(0, dpi(32), 1f).apply { leftMargin = dpi(3) })
        addFull(row2)
    }

    private fun chipBtn(label: String, selected: Boolean, accent: Int, onClick: () -> Unit) =
        modernButton(label, selected = selected, accent = accent, onClick = onClick).apply {
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            minWidth = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding(dpi(4), dpi(2), dpi(4), dpi(2))
        }

    private fun addFieldTabs(
        root: LinearLayout,
        active: PhaseScreen,
        cyan: Int,
        green: Int,
        amber: Int,
    ) {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabs = listOf(
            Triple("Selección", PhaseScreen.FIELD_SELECTION, cyan),
            Triple("Campos", PhaseScreen.FIELD_CONFIGS_HUB, green),
            Triple("Avance", PhaseScreen.FIELD_ROTATION, amber),
        )
        tabs.forEachIndexed { idx, (label, target, accent) ->
            bar.addView(
                modernButton(label, selected = active == target, accent = accent) { navigate(target) }.apply {
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0
                    minimumWidth = 0
                    minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply {
                    if (idx > 0) leftMargin = dpi(3)
                },
            )
        }
        root.addCard(compactOptionCard { addFull(bar) }, bottomMarginDp = 4)
    }

    private fun addCycleTabs(
        root: LinearLayout,
        active: PhaseScreen,
        cyan: Int,
        amber: Int,
        green: Int,
    ) {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabs = listOf(
            Triple("Gráfico", PhaseScreen.CYCLE_STYLE, cyan),
            Triple("Grados", PhaseScreen.CYCLE_ANGLES, amber),
            Triple("Filas", PhaseScreen.CYCLE_STRIPS, green),
        )
        tabs.forEachIndexed { idx, (label, target, accent) ->
            bar.addView(
                modernButton(label, selected = active == target, accent = accent) { navigate(target) }.apply {
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0
                    minimumWidth = 0
                    minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply {
                    if (idx > 0) leftMargin = dpi(3)
                },
            )
        }
        root.addCard(compactOptionCard { addFull(bar) }, bottomMarginDp = 4)
    }

    private fun buildStripSwitcherAndList(
        root: LinearLayout,
        cfgTop: List<BottomStripMetric>,
        cfgBottom: List<BottomStripMetric>,
        cyan: Int,
        amber: Int,
        labelColor: Int,
        night: Boolean,
    ) {
        val switcher = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        switcher.addView(
            modernButton("Arriba", selected = editingTopStrip, accent = cyan) {
                editingTopStrip = true
                renderScreen()
            }.apply {
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minWidth = 0
                minimumWidth = 0
                minimumHeight = 0
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
        )
        switcher.addView(
            modernButton("Abajo", selected = !editingTopStrip, accent = amber) {
                editingTopStrip = false
                renderScreen()
            }.apply {
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minWidth = 0
                minimumWidth = 0
                minimumHeight = 0
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
            },
            LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
        )
        root.addCard(compactOptionCard { addFull(switcher) }, bottomMarginDp = 4)

        val activeRow = if (editingTopStrip) cfgTop else cfgBottom
        val otherRow = if (editingTopStrip) cfgBottom else cfgTop
        val accent = if (editingTopStrip) cyan else amber
        val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
            .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)

        val slotsGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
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
                    setPadding(dpi(5), dpi(4), dpi(5), dpi(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(8f)
                        setColor(if (night) Color.rgb(22, 29, 40) else Color.rgb(225, 232, 240))
                        setStroke(if (selected) max(2, dpi(3)) else max(1, dpi(2)), if (selected) slotAccent else accent)
                    }
                    addView(
                        TextView(this@PhaseFieldsActivity).apply {
                            text = slotShortLabel(i)
                            textSize = 12.5f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(slotAccent)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                    )
                    addView(
                        TextView(this@PhaseFieldsActivity).apply {
                            text = metric?.label ?: "Sin asignar"
                            textSize = 11.5f
                            setTextColor(labelColor)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        },
                    )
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
        root.addCard(compactOptionCard { addFull(slotsGrid) }, bottomMarginDp = 4)

        val currentSlotMetric = activeRow.getOrNull(safeSlot)
        val usedElsewhere = buildSet {
            activeRow.forEachIndexed { idx, m -> if (idx != safeSlot) add(m) }
            addAll(otherRow)
        }

        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedElsewhere }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, accent, night)
            root.addCard(compactOptionCard {
                addFull(bodyText(group.title).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(color)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                available.forEach { metric ->
                    val unitPart = if (metric.unit.isNotEmpty()) " (${metric.unit})" else ""
                    addFull(
                        compactOptionRow(
                            label = "${metric.tag}$unitPart · ${metric.label}",
                            selected = currentSlotMetric == metric,
                            accent = color,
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

        addView(
            compactOptionRow(label, enabled, accent, labelColor, onToggle),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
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
            textSize = 12.5f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
        }

    private fun addHeader(root: LinearLayout, title: String, subtitle: String) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(titleText(title).apply {
                textSize = 18f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dpi(1), 0, dpi(1))
            })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }, bottomMarginDp = 4)
    }

    private fun addNavCard(root: LinearLayout, title: String, subtitle: String, accent: Int, onClick: () -> Unit) {
        root.addCard(cardContainer(accentBorder = true).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(if (isNight()) Color.rgb(18, 24, 34) else Color.rgb(232, 237, 244))
                setStroke(max(1, dpi(2)), accent)
            }
            addFull(bodyText(title).apply {
                typeface = Typeface.DEFAULT_BOLD
                textSize = 14.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dpi(4))
            })
            addFull(
                modernButton("Abrir →", selected = false, accent = accent, onClick = onClick).apply {
                    textSize = 12.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    minimumHeight = 0
                    setPadding(dpi(6), dpi(2), dpi(6), dpi(2))
                },
                heightPx = dpi(32),
            )
        }, bottomMarginDp = 4)
    }

    private inner class CyclePreviewView(
        context: Context,
        private val style: DynamicCycleStyle,
        private val angleMode: AngleDisplayMode,
        private val showAngles: Boolean,
        private val cyan: Int,
        private val amber: Int,
        private val textColor: Int,
        private val surfaceColor: Int,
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

            val cx = w * 0.5f
            val cy = h * 0.53f
            val r = min(w * 0.34f, h * 0.33f)
            val ringStroke = max(4f, r * 0.14f)

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeWidth = ringStroke
            paint.color = Color.argb(120, Color.red(surfaceColor), Color.green(surfaceColor), Color.blue(surfaceColor))
            canvas.drawCircle(cx, cy, r, paint)

            paint.strokeWidth = max(1.5f, dp(1.2f))
            paint.color = Color.argb(110, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians(deg.toDouble())
                val inner = if (deg % 90 == 0) r - ringStroke * 0.9f else r - ringStroke * 0.45f
                val outer = r + ringStroke * 0.55f
                canvas.drawLine(
                    cx + (cos(rad) * inner).toFloat(),
                    cy + (sin(rad) * inner).toFloat(),
                    cx + (cos(rad) * outer).toFloat(),
                    cy + (sin(rad) * outer).toFloat(),
                    paint,
                )
            }

            val drawPp = !showAngles || angleMode == AngleDisplayMode.BOTH || angleMode == AngleDisplayMode.PP_ONLY
            val drawPpp = !showAngles || angleMode == AngleDisplayMode.BOTH || angleMode == AngleDisplayMode.PPP_ONLY

            val ppStart = -135f
            val ppSweep = 120f
            val pppStart = -108f
            val pppSweep = 56f

            when (style) {
                DynamicCycleStyle.MINIMAL_ARC -> {
                    if (drawPp) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = max(6f, r * 0.18f)
                        paint.color = cyan
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStart, ppSweep, false, paint)
                    }
                    if (drawPpp) {
                        val rInner = r * 0.70f
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = max(5f, r * 0.14f)
                        paint.color = amber
                        rect.set(cx - rInner, cy - rInner, cx + rInner, cy + rInner)
                        canvas.drawArc(rect, pppStart, pppSweep, false, paint)
                    }
                }

                DynamicCycleStyle.FILLED_SECTOR -> {
                    if (drawPp) {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(95, Color.red(cyan), Color.green(cyan), Color.blue(cyan))
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStart, ppSweep, true, paint)
                    }
                    if (drawPpp) {
                        val rSector = r * 0.76f
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(215, Color.red(amber), Color.green(amber), Color.blue(amber))
                        rect.set(cx - rSector, cy - rSector, cx + rSector, cy + rSector)
                        canvas.drawArc(rect, pppStart, pppSweep, true, paint)
                    }
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(2f, dp(1.5f))
                    paint.color = cyan
                    canvas.drawCircle(cx, cy, r, paint)
                }

                DynamicCycleStyle.CONCENTRIC_HALO -> {
                    if (drawPp) {
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = max(4.5f, r * 0.12f)
                        paint.color = cyan
                        rect.set(cx - r, cy - r, cx + r, cy + r)
                        canvas.drawArc(rect, ppStart, ppSweep, false, paint)
                    }
                    if (drawPpp) {
                        val rHalo = r * 0.62f
                        paint.style = Paint.Style.STROKE
                        paint.strokeCap = Paint.Cap.ROUND
                        paint.strokeWidth = max(5f, r * 0.13f)
                        paint.color = amber
                        rect.set(cx - rHalo, cy - rHalo, cx + rHalo, cy + rHalo)
                        canvas.drawArc(rect, pppStart, pppSweep, false, paint)
                    }
                }
            }

            if (showAngles && angleMode != AngleDisplayMode.NONE) {
                textPaint.textSize = dp(10.5f)
                if (drawPp) {
                    textPaint.color = cyan
                    drawAngleTag(canvas, cx, cy, r + ringStroke * 1.45f, ppStart, "15°")
                    drawAngleTag(canvas, cx, cy, r + ringStroke * 1.45f, ppStart + ppSweep, "135°")
                }
                if (drawPpp) {
                    textPaint.color = amber
                    canvas.drawText("PPP", cx, h - dp(4f), textPaint)
                }
            }
        }

        private fun drawAngleTag(canvas: Canvas, cx: Float, cy: Float, radius: Float, deg: Float, label: String) {
            val rad = Math.toRadians(deg.toDouble())
            val x = (cx + cos(rad) * radius).toFloat().coerceIn(dp(22f), width - dp(22f))
            val y = (cy + sin(rad) * radius + textPaint.textSize * 0.35f).toFloat()
                .coerceIn(dp(14f), height - dp(16f))
            canvas.drawText(label, x, y, textPaint)
        }
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}