package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.BalanceDisplayMode
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.PowerDialMode
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

private enum class PhaseSection {
    CRANKS,
    CENTER_MODES,
    FTP,
    GENERAL_PP,
    PEAK_PPP,
}

/** Configuración desplegable de diales interiores, auto-loop y líneas de fase. */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedSection: PhaseSection? = null
    private var expandedMode: CrankCenterMode? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val night = isNight()
        val labelColor = uiTheme().text
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("CICLO DINÁMICO"))
            addFull(
                bodyText(
                    "Pulsa en cada apartado para desplegar u ocultar sus opciones.",
                    quiet = true,
                ),
            )
        }
        root.addCard(topCard)

        addSectionBlock(
            root = root,
            section = PhaseSection.CRANKS,
            title = "Diales de biela (I / D)",
            summary = if (prefs.showCranks) {
                if (prefs.showLeftRightLabels) "Visibles · Etiquetas I/D ON" else "Visibles · Etiquetas I/D OFF"
            } else {
                "Ocultos"
            },
            accent = cyan,
        ) { box ->
            box.addFull(
                optionBlock(
                    label = "Gráficos de bielas",
                    help = "Muestra los círculos izquierdo y derecho con arco exterior de fase (FP) y arco interior de pico (P).",
                    initial = prefs.showCranks,
                    textColor = labelColor,
                    onChanged = {
                        prefs.showCranks = it
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                optionBlock(
                    label = "Mostrar Izquierda / Derecha",
                    help = "Muestra I y D en el centro de los círculos cuando el modo interior está en Izquierda / Derecha.",
                    initial = prefs.showLeftRightLabels,
                    textColor = labelColor,
                    onChanged = { checked ->
                        prefs.showLeftRightLabels = checked
                        if (checked) {
                            prefs.crankCenterMode = CrankCenterMode.LEFT_RIGHT
                            prefs.powerAutoLoop = false
                            prefs.balanceAutoLoop = false
                        }
                        refreshKeepingScroll()
                    },
                ),
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.CENTER_MODES,
            title = "Modo interior de círculos",
            summary = centerModeSummary(),
            accent = amber,
        ) { box ->
            val mainModes = listOf(
                CrankCenterMode.LEFT_RIGHT to "Izquierda / Derecha (I / D)",
                CrankCenterMode.POWER to "Potencia (zonas Karoo)",
                CrankCenterMode.BALANCE to "Equilibrio / Balance",
                CrankCenterMode.PCO to "PCO (mm por pierna)",
                CrankCenterMode.CADENCE to "Cadencia (Inst. izq. / Med. der.)",
            )
            mainModes.forEach { (mode, title) ->
                val isSelected = prefs.crankCenterMode == mode
                val isExpanded = expandedMode == mode
                val itemCard = innerAccordionCard(expanded = isExpanded, accent = cyan)

                val btn = modernButton(
                    text = "${if (isExpanded) "▾ " else "▸ "}${if (isSelected) "✓ " else ""}$title",
                    selected = isSelected || isExpanded,
                    accent = if (isSelected) cyan else amber,
                ) {
                    prefs.crankCenterMode = mode
                    if (mode != CrankCenterMode.LEFT_RIGHT) prefs.showLeftRightLabels = false
                    if (mode != CrankCenterMode.POWER) prefs.powerAutoLoop = false
                    if (mode != CrankCenterMode.BALANCE) prefs.balanceAutoLoop = false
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
                    when (mode) {
                        CrankCenterMode.LEFT_RIGHT -> {
                            detailBox.addFull(
                                optionBlock(
                                    label = "Mostrar etiquetas I / D",
                                    help = "Muestra las letras I y D dentro de cada círculo.",
                                    initial = prefs.showLeftRightLabels,
                                    textColor = labelColor,
                                    onChanged = {
                                        prefs.showLeftRightLabels = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                        }
                        CrankCenterMode.POWER -> {
                            detailBox.addFull(subSectionText("Submodo de Potencia", night, labelColor))
                            val powerModes = listOf(
                                PowerDialMode.INSTANT_BOTH to "1. Potencia instantánea en ambos",
                                PowerDialMode.INSTANT_AVG to "2. Instantánea (izq.) + Media (der.)",
                                PowerDialMode.INSTANT_NORMALIZED to "3. Instantánea (izq.) + Normalizada (der.)",
                            )
                            powerModes.forEach { (pMode, label) ->
                                val sel = prefs.powerDialMode == pMode && !prefs.powerAutoLoop
                                detailBox.addFull(
                                    LinearLayout(this).apply {
                                        orientation = LinearLayout.VERTICAL
                                        setPadding(0, dpi(2), 0, dpi(4))
                                        addView(
                                            modernButton(
                                                text = if (sel) "✓ $label" else label,
                                                selected = sel,
                                                accent = amber,
                                            ) {
                                                prefs.powerAutoLoop = false
                                                prefs.powerDialMode = pMode
                                                refreshKeepingScroll()
                                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                                        )
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop en Potencia",
                                    help = "Rota automáticamente cada X segundos entre los 3 submodos de potencia.",
                                    initial = prefs.powerAutoLoop,
                                    textColor = labelColor,
                                    onChanged = {
                                        prefs.powerAutoLoop = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (prefs.powerAutoLoop) {
                                detailBox.addFull(autoLoopStepper())
                            }
                        }
                        CrankCenterMode.BALANCE -> {
                            detailBox.addFull(subSectionText("Submodo de Equilibrio / Balance", night, labelColor))
                            val balModes = listOf(
                                BalanceDisplayMode.PERCENT to "Porcentaje (%) por pierna",
                                BalanceDisplayMode.WATTS to "Potencia (W) por pierna",
                            )
                            balModes.forEach { (bMode, label) ->
                                val sel = prefs.balanceDisplayMode == bMode && !prefs.balanceAutoLoop
                                detailBox.addFull(
                                    LinearLayout(this).apply {
                                        orientation = LinearLayout.VERTICAL
                                        setPadding(0, dpi(2), 0, dpi(4))
                                        addView(
                                            modernButton(
                                                text = if (sel) "✓ $label" else label,
                                                selected = sel,
                                                accent = amber,
                                            ) {
                                                prefs.balanceAutoLoop = false
                                                prefs.balanceDisplayMode = bMode
                                                refreshKeepingScroll()
                                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                                        )
                                    },
                                )
                            }
                            detailBox.addFull(
                                optionBlock(
                                    label = "Auto-loop en Balance",
                                    help = "Alterna automáticamente cada X segundos entre % por pierna y W por pierna.",
                                    initial = prefs.balanceAutoLoop,
                                    textColor = labelColor,
                                    onChanged = {
                                        prefs.balanceAutoLoop = it
                                        refreshKeepingScroll()
                                    },
                                ),
                            )
                            if (prefs.balanceAutoLoop) {
                                detailBox.addFull(autoLoopStepper())
                            }
                        }
                        CrankCenterMode.PCO -> {
                            detailBox.addFull(
                                bodyText(
                                    "Muestra el PCO instantáneo en mm dentro de cada círculo con aviso en rojo si supera el umbral.",
                                    quiet = true,
                                ),
                            )
                        }
                        CrankCenterMode.CADENCE -> {
                            detailBox.addFull(
                                bodyText(
                                    "Muestra la cadencia instantánea a la izquierda y la cadencia media a la derecha.",
                                    quiet = true,
                                ),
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
        ) { box ->
            box.addFull(
                stepperCard(
                    title = "FTP de referencia: ${prefs.ftpWatts} W",
                    subtitle = "Base para calcular zonas Z1–Z7 en los círculos",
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

        addSectionBlock(
            root = root,
            section = PhaseSection.GENERAL_PP,
            title = "Fase de potencia general (FP)",
            summary = generalPhaseSummary(),
            accent = cyan,
        ) { box ->
            box.addFull(subSectionText("Datos instantáneos", night, labelColor))
            box.addFull(optionBlock("FP instantánea", "Grados de arco FP actual (I y D).", prefs.showNowPp, labelColor) { prefs.showNowPp = it })
            box.addFull(optionBlock("Rango angular de FP instantánea", "Ángulo de inicio y fin de FP actual.", prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it })
            box.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
            box.addFull(optionBlock("Media FP", "Grados medios de FP en la sesión.", prefs.showAvgPp, labelColor) { prefs.showAvgPp = it })
            box.addFull(optionBlock("Rango angular de media FP", "Rango angular medio acumulado de FP.", prefs.showAvgPpRange, labelColor) { prefs.showAvgPpRange = it })
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.PEAK_PPP,
            title = "Fase de potencia pico (P)",
            summary = peakPhaseSummary(),
            accent = amber,
        ) { box ->
            box.addFull(subSectionText("Datos instantáneos", night, labelColor))
            box.addFull(optionBlock("Pico P instantáneo", "Grados de arco de pico actuales.", prefs.showNowPpp, labelColor) { prefs.showNowPpp = it })
            box.addFull(optionBlock("Rango angular de pico P instantáneo", "Ángulo de inicio y fin de pico actual.", prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it })
            box.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
            box.addFull(optionBlock("Media pico P", "Grados medios de pico en la sesión.", prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it })
            box.addFull(optionBlock("Rango angular de media pico P", "Rango angular medio acumulado de pico.", prefs.showAvgPppRange, labelColor) { prefs.showAvgPppRange = it })
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun centerModeSummary(): String = when (prefs.crankCenterMode) {
        CrankCenterMode.LEFT_RIGHT -> "I / D"
        CrankCenterMode.POWER -> if (prefs.powerAutoLoop) "Potencia · Auto-loop ${prefs.autoLoopSeconds}s" else "Potencia · ${prefs.powerDialMode.name}"
        CrankCenterMode.BALANCE -> if (prefs.balanceAutoLoop) "Balance · Auto-loop ${prefs.autoLoopSeconds}s" else "Balance · ${prefs.balanceDisplayMode.name}"
        CrankCenterMode.PCO -> "PCO (mm)"
        CrankCenterMode.CADENCE -> "Cadencia (rpm)"
    }

    private fun generalPhaseSummary(): String {
        val active = listOfNotNull(
            if (prefs.showNowPp) "FP" else null,
            if (prefs.showNowPpRange) "Rng" else null,
            if (prefs.showAvgPp) "Med" else null,
            if (prefs.showAvgPpRange) "MedRng" else null,
        )
        return if (active.isEmpty()) "Todo oculto" else active.joinToString(" · ")
    }

    private fun peakPhaseSummary(): String {
        val active = listOfNotNull(
            if (prefs.showNowPpp) "Pico" else null,
            if (prefs.showNowPppRange) "Rng" else null,
            if (prefs.showAvgPpp) "Med" else null,
            if (prefs.showAvgPppRange) "MedRng" else null,
        )
        return if (active.isEmpty()) "Todo oculto" else active.joinToString(" · ")
    }

    private fun autoLoopStepper(): LinearLayout = stepperCard(
        title = "Intervalo auto-loop: ${prefs.autoLoopSeconds} s",
        subtitle = "Tiempo entre rotaciones automáticas",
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
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val secCard = cardContainer(accentBorder = isOpen)

        val headerBtn = modernButton(
            text = "${if (isOpen) "▾ " else "▸ "}$title\n$summary",
            selected = isOpen,
            accent = accent,
        ) {
            expandedSection = if (expandedSection == section) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 3
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(56)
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
            setColor(if (night) Color.rgb(13, 18, 26) else Color.rgb(224, 230, 238))
            setStroke(
                max(1, dpi(1)),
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
        help: String,
        initial: Boolean,
        textColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(4), 0, dpi(6))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = textColor,
            onChanged = onChanged,
        )
        val desc = bodyText(help, quiet = true).apply {
            textSize = 13f
            setPadding(dpi(30), dpi(1), 0, dpi(2))
        }
        addView(cb)
        addView(desc)
    }
}