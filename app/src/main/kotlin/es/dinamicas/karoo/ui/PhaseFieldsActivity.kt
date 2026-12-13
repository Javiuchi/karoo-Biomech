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
import es.dinamicas.karoo.data.HeaderSpeedMode
import es.dinamicas.karoo.data.PowerDialMode
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max

/** Configuración de cabecera de velocidad, diales interiores, auto-loop y líneas de fase. */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView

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
                    "Configura la cabecera de velocidad / media, el modo interior de los círculos, " +
                        "los intervalos de auto-loop y qué líneas de fase o pico aparecen.",
                    quiet = true,
                ),
            )
        }
        root.addCard(topCard)

        val speedCard = cardContainer(accentBorder = false)
        speedCard.addFull(sectionText("CABECERA · VELOCIDAD Y MEDIA"))
        speedCard.addFull(
            bodyText(
                "En auto-loop asimétrico, la velocidad instantánea permanece la mayor parte del tiempo " +
                    "y la velocidad media asoma periódicamente.",
                quiet = true,
            ).apply { setPadding(0, 0, 0, dpI(6)) },
        )

        val speedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpI(2), 0, dpI(6))
        }
        val speedModes = listOf(
            HeaderSpeedMode.SPEED_ONLY to "Velocidad",
            HeaderSpeedMode.AVG_SPEED_ONLY to "Vel. media",
            HeaderSpeedMode.AUTO_LOOP to "Auto-loop",
        )
        speedModes.forEachIndexed { idx, (mode, shortLabel) ->
            val btn = modernButton(
                text = shortLabel,
                selected = prefs.headerSpeedMode == mode,
                accent = cyan,
            ) {
                prefs.headerSpeedMode = mode
                refreshKeepingScroll()
            }.apply {
                minWidth = 0
                minimumWidth = 0
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(dpI(4), dpI(8), dpI(4), dpI(8))
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) leftMargin = dpI(4)
                if (idx < speedModes.lastIndex) rightMargin = dpI(4)
            }
            speedRow.addView(btn, lp)
        }
        speedCard.addFull(speedRow)

        if (prefs.headerSpeedMode == HeaderSpeedMode.AUTO_LOOP) {
            speedCard.addFull(
                stepperCard(
                    title = "Ciclo total (Vel + Media): ${prefs.headerSpeedCycleSeconds} s",
                    subtitle = "Mostrando media ${prefs.headerSpeedAvgSeconds} s cada ${prefs.headerSpeedCycleSeconds} s",
                    onMinus = {
                        prefs.headerSpeedCycleSeconds = (prefs.headerSpeedCycleSeconds - 5).coerceAtLeast(10)
                        if (prefs.headerSpeedAvgSeconds > prefs.headerSpeedCycleSeconds - 2) {
                            prefs.headerSpeedAvgSeconds = (prefs.headerSpeedCycleSeconds - 2).coerceAtLeast(2)
                        }
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.headerSpeedCycleSeconds = (prefs.headerSpeedCycleSeconds + 5).coerceAtMost(300)
                        refreshKeepingScroll()
                    },
                ),
            )
            speedCard.addFull(
                stepperCard(
                    title = "Duración de Vel. media: ${prefs.headerSpeedAvgSeconds} s",
                    subtitle = "Tiempo visible de la media dentro de cada ciclo",
                    onMinus = {
                        prefs.headerSpeedAvgSeconds = (prefs.headerSpeedAvgSeconds - 1).coerceAtLeast(2)
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        val maxAvg = max(2, prefs.headerSpeedCycleSeconds - 2)
                        prefs.headerSpeedAvgSeconds = (prefs.headerSpeedAvgSeconds + 1).coerceAtMost(maxAvg)
                        refreshKeepingScroll()
                    },
                ),
            )
        }
        root.addCard(speedCard)

        val cranksCard = cardContainer(accentBorder = false)
        cranksCard.addFull(sectionText("DIALES DE BIELA (I / D)"))
        cranksCard.addFull(
            optionBlock(
                label = "Gráficos de bielas",
                help = "Muestra los círculos izquierdo y derecho con arco exterior de fase (FP) y arco interior de pico (P).",
                initial = prefs.showCranks,
                textColor = labelColor,
                onChanged = { prefs.showCranks = it },
            ),
        )
        cranksCard.addFull(subSectionText("Etiquetas laterales I / D", night, labelColor))
        cranksCard.addFull(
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
                        refreshKeepingScroll()
                    }
                },
            ),
        )

        cranksCard.addFull(subSectionText("Modo interior de círculos", night, labelColor))
        val mainModes = listOf(
            CrankCenterMode.LEFT_RIGHT to "Izquierda / Derecha (I / D)",
            CrankCenterMode.POWER to "Potencia (zonas Karoo)",
            CrankCenterMode.BALANCE to "Equilibrio / Balance",
            CrankCenterMode.PCO to "PCO (mm por pierna)",
            CrankCenterMode.CADENCE to "Cadencia (Inst. izq. / Med. der.)",
        )
        mainModes.forEach { (mode, title) ->
            val active = prefs.crankCenterMode == mode
            val btn = modernButton(
                text = if (active) "✓ $title" else title,
                selected = active,
                accent = cyan,
            ) {
                prefs.crankCenterMode = mode
                if (mode != CrankCenterMode.LEFT_RIGHT) prefs.showLeftRightLabels = false
                if (mode != CrankCenterMode.POWER) prefs.powerAutoLoop = false
                if (mode != CrankCenterMode.BALANCE) prefs.balanceAutoLoop = false
                refreshKeepingScroll()
            }.apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            cranksCard.addFull(
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dpI(2), 0, dpI(4))
                    addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                },
            )
        }

        if (prefs.crankCenterMode == CrankCenterMode.POWER) {
            cranksCard.addFull(subSectionText("Submodo de Potencia", night, labelColor))
            val powerModes = listOf(
                PowerDialMode.INSTANT_BOTH to "1. Potencia instantánea en ambos",
                PowerDialMode.INSTANT_AVG to "2. Instantánea (izq.) + Media (der.)",
                PowerDialMode.INSTANT_NORMALIZED to "3. Instantánea (izq.) + Normalizada (der.)",
            )
            powerModes.forEach { (pMode, label) ->
                val sel = prefs.powerDialMode == pMode && !prefs.powerAutoLoop
                cranksCard.addFull(
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, dpI(2), 0, dpI(4))
                        addView(
                            modernButton(text = if (sel) "✓ $label" else label, selected = sel, accent = amber) {
                                prefs.powerAutoLoop = false
                                prefs.powerDialMode = pMode
                                refreshKeepingScroll()
                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                        )
                    },
                )
            }
            cranksCard.addFull(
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
        }

        if (prefs.crankCenterMode == CrankCenterMode.BALANCE) {
            cranksCard.addFull(subSectionText("Submodo de Equilibrio / Balance", night, labelColor))
            val balModes = listOf(
                BalanceDisplayMode.PERCENT to "Porcentaje (%) por pierna",
                BalanceDisplayMode.WATTS to "Potencia (W) por pierna",
            )
            balModes.forEach { (bMode, label) ->
                val sel = prefs.balanceDisplayMode == bMode && !prefs.balanceAutoLoop
                cranksCard.addFull(
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, dpI(2), 0, dpI(4))
                        addView(
                            modernButton(text = if (sel) "✓ $label" else label, selected = sel, accent = amber) {
                                prefs.balanceAutoLoop = false
                                prefs.balanceDisplayMode = bMode
                                refreshKeepingScroll()
                            }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
                        )
                    },
                )
            }
            cranksCard.addFull(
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
        }

        if (prefs.powerAutoLoop || prefs.balanceAutoLoop) {
            cranksCard.addFull(
                stepperCard(
                    title = "Intervalo auto-loop diales: ${prefs.autoLoopSeconds} s",
                    subtitle = "Tiempo entre rotaciones de potencia o balance",
                    onMinus = {
                        prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2)
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60)
                        refreshKeepingScroll()
                    },
                ),
            )
        }

        cranksCard.addFull(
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
        root.addCard(cranksCard)

        val ppCard = cardContainer(accentBorder = false)
        ppCard.addFull(sectionText("FASE DE POTENCIA GENERAL (FP)"))
        ppCard.addFull(subSectionText("Datos instantáneos", night, labelColor))
        ppCard.addFull(optionBlock("FP instantánea", "Grados de arco FP actual (I y D).", prefs.showNowPp, labelColor) { prefs.showNowPp = it })
        ppCard.addFull(optionBlock("Rango angular de FP instantánea", "Ángulo de inicio y fin de FP actual.", prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it })
        ppCard.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
        ppCard.addFull(optionBlock("Media FP", "Grados medios de FP en la sesión.", prefs.showAvgPp, labelColor) { prefs.showAvgPp = it })
        ppCard.addFull(optionBlock("Rango angular de media FP", "Rango angular medio acumulado de FP.", prefs.showAvgPpRange, labelColor) { prefs.showAvgPpRange = it })
        root.addCard(ppCard)

        val pppCard = cardContainer(accentBorder = false)
        pppCard.addFull(sectionText("FASE DE POTENCIA PICO (P)"))
        pppCard.addFull(subSectionText("Datos instantáneos", night, labelColor))
        pppCard.addFull(optionBlock("Pico P instantáneo", "Grados de arco de pico actuales.", prefs.showNowPpp, labelColor) { prefs.showNowPpp = it })
        pppCard.addFull(optionBlock("Rango angular de pico P instantáneo", "Ángulo de inicio y fin de pico actual.", prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it })
        pppCard.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
        pppCard.addFull(optionBlock("Media pico P", "Grados medios de pico en la sesión.", prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it })
        pppCard.addFull(optionBlock("Rango angular de media pico P", "Rango angular medio acumulado de pico.", prefs.showAvgPppRange, labelColor) { prefs.showAvgPppRange = it })
        root.addCard(pppCard, bottomMarginDp = 8)

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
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
            cornerRadius = dpF(8f)
            setColor(if (night) Color.rgb(13, 18, 26) else Color.rgb(224, 230, 238))
            setStroke(max(1, dpI(1)), if (night) Color.rgb(38, 52, 74) else Color.rgb(176, 188, 204))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = boxBg
            setPadding(dpI(8), dpI(6), dpI(8), dpI(8))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpI(4)
                bottomMargin = dpI(4)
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
                    setPadding(0, 0, 0, dpI(6))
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
                LinearLayout.LayoutParams(0, dpI(42), 1f).apply { rightMargin = dpI(6) },
            )
            row.addView(
                modernButton("+", selected = false, accent = Color.rgb(0, 229, 255), onClick = onPlus).apply {
                    textSize = 16f
                    minWidth = 0
                    minimumWidth = 0
                },
                LinearLayout.LayoutParams(0, dpI(42), 1f).apply { leftMargin = dpI(6) },
            )
            addView(row)
        }
    }

    private fun subSectionText(title: String, night: Boolean, color: Int): TextView = bodyText("").apply {
        text = if (night) SpannableString(title).apply { setSpan(UnderlineSpan(), 0, length, 0) } else title
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(0, dpI(8), 0, dpI(2))
    }

    private fun optionBlock(
        label: String,
        help: String,
        initial: Boolean,
        textColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpI(4), 0, dpI(6))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = textColor,
            onChanged = onChanged,
        )
        val desc = bodyText(help, quiet = true).apply {
            textSize = 13f
            setPadding(dpI(30), dpI(1), 0, dpI(2))
        }
        addView(cb)
        addView(desc)
    }
}