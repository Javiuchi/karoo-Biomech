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
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.ArcSecondaryMode
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.BottomStripMetricGroup
import es.dinamicas.karoo.data.DynamicCycleStyle
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.render.DynamicsPainter
import es.dinamicas.karoo.render.Theme
import kotlin.math.max
import kotlin.math.min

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
        if (focusMode != null) {
            setResult(RESULT_OK)
            finish()
            return
        }
        val parent = when (currentScreen) {
            PhaseScreen.ROOT -> null
            PhaseScreen.FIELD_CONFIGS_HUB -> PhaseScreen.ROOT
            PhaseScreen.FIELD_SELECTION, PhaseScreen.FIELD_ROTATION -> PhaseScreen.FIELD_CONFIGS_HUB
            PhaseScreen.CYCLE_STYLE -> PhaseScreen.ROOT
            PhaseScreen.CYCLE_ANGLES, PhaseScreen.CYCLE_STRIPS -> PhaseScreen.CYCLE_STYLE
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
        if (night) Color.rgb(138, 186, 232) else Color.rgb(48, 92, 146)

    private fun accentActive(night: Boolean): Int =
        if (night) Color.rgb(74, 188, 245) else Color.rgb(24, 96, 168)

    private fun skyBlueLabel(night: Boolean): Int =
        if (night) Color.rgb(132, 210, 255) else Color.rgb(28, 118, 184)

    private fun mutedCardBorder(night: Boolean): Int =
        if (night) Color.rgb(108, 136, 172) else Color.rgb(142, 158, 180)

    private fun mutedHighlightBorder(night: Boolean): Int =
        if (night) Color.rgb(104, 152, 204) else Color.rgb(66, 114, 166)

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
                BottomStripMetricGroup.POWER -> Color.rgb(138, 202, 245)
                BottomStripMetricGroup.POSITION -> Color.rgb(148, 224, 198)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(238, 148, 164)
                else -> fallback
            }
        } else {
            when (group) {
                BottomStripMetricGroup.POWER -> Color.rgb(34, 92, 148)
                BottomStripMetricGroup.POSITION -> Color.rgb(32, 104, 94)
                BottomStripMetricGroup.HEART_RATE -> Color.rgb(156, 48, 66)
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
        val cfg = prefs.phaseDisplayConfig()

        when (currentScreen) {
            PhaseScreen.ROOT -> {
                addHeader(root, "DINÁMICAS", "Definición y vista en ruta")
                addNavCard(
                    root = root,
                    title = "Dinámica bilateral",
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
                addHeaderWithTabs(
                    root = root,
                    title = "Selección",
                    subtitle = "Activa y ordena páginas",
                    tabs = listOf(
                        Triple("Selección", PhaseScreen.FIELD_SELECTION, active),
                        Triple("Campos", PhaseScreen.FIELD_CONFIGS_HUB, neutral),
                        Triple("Avance", PhaseScreen.FIELD_ROTATION, neutral),
                    ),
                    active = PhaseScreen.FIELD_SELECTION,
                    night = night,
                )
                val order = cfg.dynamicFieldOrder
                order.forEachIndexed { index, fieldId ->
                    val enabled = cfg.enabledDynamicFields.contains(fieldId)
                    root.addCard(
                        flatCard(highlight = false, night = night).apply {
                            setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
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
                addHeaderWithTabs(
                    root = root,
                    title = "Campos",
                    subtitle = "Qué mide cada página",
                    tabs = listOf(
                        Triple("Selección", PhaseScreen.FIELD_SELECTION, neutral),
                        Triple("Campos", PhaseScreen.FIELD_CONFIGS_HUB, active),
                        Triple("Avance", PhaseScreen.FIELD_ROTATION, neutral),
                    ),
                    active = PhaseScreen.FIELD_CONFIGS_HUB,
                    night = night,
                )

                addInlineMetricCard(root, "Balance", "Reparto I/D (50/50 = simétrico)", labelColor, night) {
                    addFull(compactOptionRow("Mostrar % medio debajo", prefs.showSecBalance, active, labelColor) {
                        prefs.showSecBalance = !prefs.showSecBalance
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "PCO", "Apoyo lateral en el pedal (mm)", labelColor, night) {
                    addFull(bodyText("Sin dato secundario.", quiet = true).apply {
                        textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    })
                }
                addInlineMetricCard(root, "Suavidad de pedaleo", "Uniformidad 360°", labelColor, night) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecSmoothness, active, labelColor) {
                        prefs.showSecSmoothness = !prefs.showSecSmoothness
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Eficiencia del par", "Fuerza útil en biela", labelColor, night) {
                    addFull(compactOptionRow("Mostrar media debajo", prefs.showSecTorqueEfficiency, active, labelColor) {
                        prefs.showSecTorqueEfficiency = !prefs.showSecTorqueEfficiency
                        renderScreen()
                    })
                }
                addInlineMetricCard(root, "Fase de potencia (FP)", "Tramo de empuje en el giro", labelColor, night) {
                    addArcModeChips("Longitud", prefs.fpSecondaryMode, active) {
                        prefs.fpSecondaryMode = it
                        prefs.showSecFp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
                addInlineMetricCard(root, "Pico de potencia (PPP)", "Núcleo de fuerza de la fase", labelColor, night) {
                    addArcModeChips("Longitud", prefs.pppSecondaryMode, active) {
                        prefs.pppSecondaryMode = it
                        prefs.showSecPpp = it != ArcSecondaryMode.NONE
                        renderScreen()
                    }
                }
            }

            PhaseScreen.FIELD_ROTATION -> {
                addHeaderWithTabs(
                    root = root,
                    title = "Avance",
                    subtitle = "Cambio en ruta",
                    tabs = listOf(
                        Triple("Selección", PhaseScreen.FIELD_SELECTION, neutral),
                        Triple("Campos", PhaseScreen.FIELD_CONFIGS_HUB, neutral),
                        Triple("Avance", PhaseScreen.FIELD_ROTATION, active),
                    ),
                    active = PhaseScreen.FIELD_ROTATION,
                    night = night,
                )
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
                        val currentSec = prefs.autoLoopSeconds.coerceIn(2, 60)
                        val valueLabel = TextView(this@PhaseFieldsActivity).apply {
                            text = "Intervalo: $currentSec s (2–60 s)"
                            textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(labelColor)
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            setPadding(dpi(2), dpi(8), dpi(2), dpi(4))
                        }
                        addFull(valueLabel)
                        val seek = SeekBar(this@PhaseFieldsActivity).apply {
                            max = 58
                            progress = currentSec - 2
                            progressTintList = ColorStateList.valueOf(active)
                            thumbTintList = ColorStateList.valueOf(active)
                            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                                    if (!fromUser) return
                                    val sec = (progress + 2).coerceIn(2, 60)
                                    valueLabel.text = "Intervalo: $sec s (2–60 s)"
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
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceIn(2, 60); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(4) })
                        row.addView(miniBtn("+ 1s", active) {
                            prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceIn(2, 60); renderScreen()
                        }, LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(4) })
                        addFull(row)
                    }
                })
            }

            PhaseScreen.CYCLE_STYLE -> {
                addHeaderWithTabs(
                    root = root,
                    title = "Gráfico",
                    subtitle = "Estilo del ciclo I/D en ruta",
                    tabs = listOf(
                        Triple("Gráfico", PhaseScreen.CYCLE_STYLE, active),
                        Triple("Grados", PhaseScreen.CYCLE_ANGLES, neutral),
                        Triple("Filas", PhaseScreen.CYCLE_STRIPS, neutral),
                    ),
                    active = PhaseScreen.CYCLE_STYLE,
                    night = night,
                )
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    DynamicCycleStyle.entries.forEach { st ->
                        addFull(compactOptionRow(cycleStyleLabel(st), prefs.dynamicCycleStyle == st, active, labelColor) {
                            prefs.dynamicCycleStyle = st; renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    addFull(bodyText("Vista previa · ${cycleStyleLabel(prefs.dynamicCycleStyle)}", quiet = true).apply {
                        textSize = 11f; maxLines = 1
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = prefs.dynamicCycleStyle,
                            angleMode = AngleDisplayMode.NONE,
                            night = night,
                        ),
                        heightPx = dpi(132),
                    )
                })
            }

            PhaseScreen.CYCLE_ANGLES -> {
                addHeaderWithTabs(
                    root = root,
                    title = "Grados",
                    subtitle = "Arcos y cotas sobre el ciclo",
                    tabs = listOf(
                        Triple("Gráfico", PhaseScreen.CYCLE_STYLE, neutral),
                        Triple("Grados", PhaseScreen.CYCLE_ANGLES, active),
                        Triple("Filas", PhaseScreen.CYCLE_STRIPS, neutral),
                    ),
                    active = PhaseScreen.CYCLE_ANGLES,
                    night = night,
                )
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    AngleDisplayMode.entries.forEach { mode ->
                        addFull(compactOptionRow(angleModeLabel(mode), prefs.angleDisplayMode == mode, active, labelColor) {
                            prefs.angleDisplayMode = mode; renderScreen()
                        })
                    }
                })
                root.addCard(flatCard(highlight = false, night = night).apply {
                    setPadding(dpi(8), dpi(5), dpi(8), dpi(5))
                    addFull(bodyText("Vista previa · ${angleModeLabel(prefs.angleDisplayMode)}", quiet = true).apply {
                        textSize = 11f; maxLines = 1
                    })
                    addFull(
                        CyclePreviewView(
                            context = this@PhaseFieldsActivity,
                            style = prefs.dynamicCycleStyle,
                            angleMode = prefs.angleDisplayMode,
                            night = night,
                        ),
                        heightPx = dpi(132),
                    )
                })
            }

            PhaseScreen.CYCLE_STRIPS -> {
                addHeaderWithTabs(
                    root = root,
                    title = "Filas",
                    subtitle = "Arriba y abajo",
                    tabs = listOf(
                        Triple("Gráfico", PhaseScreen.CYCLE_STYLE, neutral),
                        Triple("Grados", PhaseScreen.CYCLE_ANGLES, neutral),
                        Triple("Filas", PhaseScreen.CYCLE_STRIPS, active),
                    ),
                    active = PhaseScreen.CYCLE_STRIPS,
                    night = night,
                )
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

    private fun addHeaderWithTabs(
        root: LinearLayout,
        title: String,
        subtitle: String,
        tabs: List<Triple<String, PhaseScreen, Int>>,
        active: PhaseScreen,
        night: Boolean,
    ) {
        val activeColor = accentActive(night)
        root.addCard(flatCard(highlight = true, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(7))
            addFull(titleText(title).apply { textSize = 18f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addFull(bodyText(subtitle, quiet = true).apply {
                textSize = 11.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 0, 0, dpi(6))
            })
            val barFrame = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(7f)
                    setColor(if (night) Color.rgb(14, 20, 30) else Color.rgb(228, 234, 242))
                    setStroke(max(1, dpi(1)), mutedCardBorder(night))
                }
            }
            tabs.forEachIndexed { idx, (label, target, _) ->
                val isCurrent = active == target
                val tabBtn = modernButton(label, selected = isCurrent, accent = activeColor) { navigate(target) }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(2), dpi(4), dpi(2), dpi(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(6f)
                        setColor(if (isCurrent) activeColor else if (night) Color.rgb(24, 34, 50) else Color.TRANSPARENT)
                        setStroke(max(1, dpi(2)), if (isCurrent) activeColor else mutedCardBorder(night))
                    }
                    setTextColor(if (isCurrent) Color.WHITE else uiTheme().text)
                }
                barFrame.addView(
                    tabBtn,
                    LinearLayout.LayoutParams(0, dpi(34), 1f).apply { if (idx > 0) leftMargin = dpi(4) },
                )
            }
            addFull(barFrame)
        }, bottomMarginDp = 4)
    }

    private fun flatCard(highlight: Boolean, night: Boolean): LinearLayout =
        vertical().apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(if (highlight) 10f else 8f)
                setColor(
                    when {
                        highlight && night -> Color.rgb(16, 22, 34)
                        highlight -> Color.rgb(234, 240, 247)
                        night -> Color.rgb(20, 28, 42)
                        else -> Color.rgb(240, 244, 249)
                    },
                )
                setStroke(
                    if (highlight) max(2, dpi(2)) else max(1, dpi(1)),
                    if (highlight) mutedHighlightBorder(night) else mutedCardBorder(night),
                )
            }
        }

    private fun addInlineMetricCard(
        root: LinearLayout,
        title: String,
        subtitle: String,
        titleColor: Int,
        night: Boolean,
        content: LinearLayout.() -> Unit,
    ) {
        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(5), dpi(8), dpi(6))
            addFull(bodyText(title).apply {
                typeface = Typeface.DEFAULT_BOLD; textSize = 14f; setTextColor(titleColor)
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

    private fun buildStripSwitcherAndList(
        root: LinearLayout,
        cfgTop: List<BottomStripMetric>,
        cfgBottom: List<BottomStripMetric>,
        accent: Int,
        labelColor: Int,
        night: Boolean,
    ) {
        val neutral = accentNeutral(night)
        val slotHeaderColor = skyBlueLabel(night)

        root.addCard(flatCard(highlight = false, night = night).apply {
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val switcher = LinearLayout(this@PhaseFieldsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dpi(7))
            }
            switcher.addView(
                modernButton("Arriba", selected = editingTopStrip, accent = if (editingTopStrip) accent else neutral) {
                    editingTopStrip = true; renderScreen()
                }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { rightMargin = dpi(3) },
            )
            switcher.addView(
                modernButton("Abajo", selected = !editingTopStrip, accent = if (!editingTopStrip) accent else neutral) {
                    editingTopStrip = false; renderScreen()
                }.apply {
                    textSize = 12f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    minWidth = 0; minimumWidth = 0; minimumHeight = 0
                    setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
                },
                LinearLayout.LayoutParams(0, dpi(34), 1f).apply { leftMargin = dpi(3) },
            )
            addFull(switcher)

            val activeRow = if (editingTopStrip) cfgTop else cfgBottom
            val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
                .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)

            val slotsGrid = LinearLayout(this@PhaseFieldsActivity).apply { orientation = LinearLayout.VERTICAL }
            for (rowStart in 0 until BottomStripMetric.MAX_STRIP_METRICS step 2) {
                val row = LinearLayout(this@PhaseFieldsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    if (rowStart > 0) setPadding(0, dpi(5), 0, 0)
                }
                for (offset in 0..1) {
                    val i = rowStart + offset
                    if (i >= BottomStripMetric.MAX_STRIP_METRICS) break
                    val metric = activeRow.getOrNull(i)
                    val selected = safeSlot == i
                    val slotBox = LinearLayout(this@PhaseFieldsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = dpi(54)
                        setPadding(dpi(7), dpi(7), dpi(7), dpi(7))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(7f)
                            setColor(
                                when {
                                    selected && night -> Color.rgb(24, 52, 82)
                                    selected -> Color.rgb(220, 234, 248)
                                    night -> Color.rgb(18, 25, 38)
                                    else -> Color.rgb(240, 244, 249)
                                },
                            )
                            setStroke(
                                if (selected) max(1, dpi(2)) else max(1, dpi(1)),
                                if (selected) mutedHighlightBorder(night) else mutedCardBorder(night),
                            )
                        }
                        addView(TextView(this@PhaseFieldsActivity).apply {
                            text = slotShortLabel(i)
                            textSize = 12.5f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(slotHeaderColor)
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        })
                        addView(TextView(this@PhaseFieldsActivity).apply {
                            text = metric?.label ?: "Sin asignar"
                            textSize = 11.5f
                            typeface = Typeface.DEFAULT
                            setTextColor(labelColor)
                            alpha = 0.85f
                            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dpi(5), 0, 0)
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
            addFull(slotsGrid)
        }, bottomMarginDp = 4)

        val activeRow = if (editingTopStrip) cfgTop else cfgBottom
        val otherRow = if (editingTopStrip) cfgBottom else cfgTop
        val safeSlot = (if (editingTopStrip) activeTopSlot else activeBottomSlot)
            .coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val currentSlotMetric = activeRow.getOrNull(safeSlot)
        val usedElsewhere = buildSet {
            activeRow.forEachIndexed { idx, m -> if (idx != safeSlot) add(m) }
            addAll(otherRow)
        }

        BottomStripMetric.grouped().forEach { (group, metrics) ->
            val available = metrics.filter { it == currentSlotMetric || it !in usedElsewhere }
            if (available.isEmpty()) return@forEach
            val color = groupAccent(group, neutral, night)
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
        root.addCard(flatCard(highlight = true, night = isNight()).apply {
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
        private val night: Boolean,
    ) : View(context) {
        private val painterTheme = Theme(night)
        private val samplePpLeft = Angles(1.0, 186.0)
        private val samplePppLeft = Angles(48.0, 105.0)
        private val samplePpRight = Angles(1.0, 193.0)
        private val samplePppRight = Angles(53.0, 110.0)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 16f || h <= 16f) return

            rect.set(dp(4f), dp(4f), w - dp(4f), h - dp(4f))
            DynamicsPainter.drawCrankPair(
                c = canvas,
                rect = rect,
                ppLeft = samplePpLeft,
                pppLeft = samplePppLeft,
                ppRight = samplePpRight,
                pppRight = samplePppRight,
                theme = painterTheme,
                textPx = dp(12f),
                angleDisplayMode = angleMode,
                style = style,
            )
        }
    }

    companion object {
        const val EXTRA_FOCUS_SECTION = "extra_focus_section"
        const val SECTION_DYNAMIC_CYCLE = "section_dynamic_cycle"
        const val SECTION_DYNAMIC_FIELD = "section_dynamic_field"
    }
}