package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.BalanceDisplayMode
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.PowerDialMode
import es.dinamicas.karoo.data.Prefs

/** Configuración de los diales interiores (Potencia, Balance, PCO, Cadencia), auto-loop y líneas de fase. */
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
        val buttonTextColor = Color.BLACK

        root.addFull(titleText("Ciclo Dinámico / Fase de Potencia"))
        root.addFull(
            bodyText(
                "Selecciona un único modo interior para los círculos (exclusión mutua), activa el auto-loop " +
                    "si quieres rotación automática por segundos y ajusta qué líneas de fase se muestran.",
                quiet = true,
            ),
        )

        root.addFull(sectionText("Gráficos de bielas"))
        root.addFull(
            optionBlock(
                label = "Gráficos de bielas",
                help = "Muestra los círculos izquierdo y derecho con el arco exterior de fase (FP) y el arco interior de pico (P).",
                initial = prefs.showCranks,
                textColor = labelColor,
                onChanged = { prefs.showCranks = it },
            ),
        )

        root.addFull(subSectionText("1. Izquierda / Derecha", night, labelColor))
        root.addFull(
            optionBlock(
                label = "Mostrar Izquierda / Derecha (Sí / No)",
                help = "Activa o desactiva las etiquetas I / D en el centro de los círculos.",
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

        root.addFull(subSectionText("Modo de círculos (selección única)", night, labelColor))
        val mainModes = listOf(
            CrankCenterMode.LEFT_RIGHT to "Izquierda / Derecha (I / D)",
            CrankCenterMode.POWER to "Potencia (zonas Karoo)",
            CrankCenterMode.BALANCE to "Equilibrio / Balance",
            CrankCenterMode.PCO to "PCO (mm por pierna)",
            CrankCenterMode.CADENCE to "Cadencia (Inst. izq. / Med. der.)",
        )
        mainModes.forEach { (mode, title) ->
            val active = prefs.crankCenterMode == mode
            root.addFull(
                Button(this).apply {
                    text = if (active) "✓ $title" else title
                    isAllCaps = false
                    textSize = 14f
                    setTextColor(buttonTextColor)
                    setOnClickListener {
                        prefs.crankCenterMode = mode
                        if (mode != CrankCenterMode.LEFT_RIGHT) prefs.showLeftRightLabels = false
                        if (mode != CrankCenterMode.POWER) prefs.powerAutoLoop = false
                        if (mode != CrankCenterMode.BALANCE) prefs.balanceAutoLoop = false
                        refreshKeepingScroll()
                    }
                },
            )
        }

        if (prefs.crankCenterMode == CrankCenterMode.POWER) {
            root.addFull(subSectionText("2. Potencia (en orden)", night, labelColor))
            val powerModes = listOf(
                PowerDialMode.INSTANT_BOTH to "1. Potencia instantánea en ambos círculos",
                PowerDialMode.INSTANT_AVG to "2. Potencia instantánea (izq.) + Media (der.)",
                PowerDialMode.INSTANT_NORMALIZED to "3. Potencia instantánea (izq.) + Normalizada (der.)",
            )
            powerModes.forEach { (pMode, label) ->
                val sel = prefs.powerDialMode == pMode && !prefs.powerAutoLoop
                root.addFull(
                    Button(this).apply {
                        text = if (sel) "✓ $label" else label
                        isAllCaps = false
                        textSize = 14f
                        setTextColor(buttonTextColor)
                        setOnClickListener {
                            prefs.powerAutoLoop = false
                            prefs.powerDialMode = pMode
                            refreshKeepingScroll()
                        }
                    },
                )
            }
            root.addFull(
                optionBlock(
                    label = "Auto-loop en Potencia",
                    help = "Rota automáticamente cada X segundos entre: 1) Inst. en ambos, 2) Inst. + Media y 3) Inst. + Normalizada.",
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
            root.addFull(subSectionText("3. Equilibrio / Balance", night, labelColor))
            val balModes = listOf(
                BalanceDisplayMode.PERCENT to "Porcentaje (%) de cada pierna",
                BalanceDisplayMode.WATTS to "Potencia (W) desarrollada por cada pierna",
            )
            balModes.forEach { (bMode, label) ->
                val sel = prefs.balanceDisplayMode == bMode && !prefs.balanceAutoLoop
                root.addFull(
                    Button(this).apply {
                        text = if (sel) "✓ $label" else label
                        isAllCaps = false
                        textSize = 14f
                        setTextColor(buttonTextColor)
                        setOnClickListener {
                            prefs.balanceAutoLoop = false
                            prefs.balanceDisplayMode = bMode
                            refreshKeepingScroll()
                        }
                    },
                )
            }
            root.addFull(
                optionBlock(
                    label = "Auto-loop en Equilibrio / Balance",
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
            val loopLabel = bodyText("Intervalo auto-loop: ${prefs.autoLoopSeconds} s").apply {
                setTextColor(labelColor)
                gravity = Gravity.CENTER
                setPadding(dpi(6), dpi(6), dpi(6), 0)
            }
            root.addFull(
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dpi(6), 0, dpi(8))
                    addView(
                        Button(this@PhaseFieldsActivity).apply {
                            text = "-1 s"
                            isAllCaps = false
                            setTextColor(buttonTextColor)
                            setOnClickListener {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2)
                                loopLabel.text = "Intervalo auto-loop: ${prefs.autoLoopSeconds} s"
                            }
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.75f),
                    )
                    addView(
                        loopLabel,
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f),
                    )
                    addView(
                        Button(this@PhaseFieldsActivity).apply {
                            text = "+1 s"
                            isAllCaps = false
                            setTextColor(buttonTextColor)
                            setOnClickListener {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60)
                                loopLabel.text = "Intervalo auto-loop: ${prefs.autoLoopSeconds} s"
                            }
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.75f),
                    )
                },
            )
        }

        val ftpLabel = bodyText("FTP para zonas: ${prefs.ftpWatts} W").apply {
            setTextColor(labelColor)
            gravity = Gravity.CENTER
            setPadding(dpi(6), dpi(6), dpi(6), 0)
        }
        root.addFull(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dpi(6), 0, dpi(8))
                addView(
                    Button(this@PhaseFieldsActivity).apply {
                        text = "-5 W"
                        isAllCaps = false
                        setTextColor(buttonTextColor)
                        setOnClickListener {
                            prefs.ftpWatts = (prefs.ftpWatts - 5).coerceAtLeast(50)
                            ftpLabel.text = "FTP para zonas: ${prefs.ftpWatts} W"
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
                )
                addView(
                    ftpLabel,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f),
                )
                addView(
                    Button(this@PhaseFieldsActivity).apply {
                        text = "+5 W"
                        isAllCaps = false
                        setTextColor(buttonTextColor)
                        setOnClickListener {
                            prefs.ftpWatts = (prefs.ftpWatts + 5).coerceAtMost(600)
                            ftpLabel.text = "FTP para zonas: ${prefs.ftpWatts} W"
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
                )
            },
        )

        root.addFull(sectionText("Fase de potencia general (FP)"))
        root.addFull(subSectionText("Datos instantáneos", night, labelColor))
        root.addFull(optionBlock("FP instantánea", "Grados de arco FP actual (I y D).", prefs.showNowPp, labelColor) { prefs.showNowPp = it })
        root.addFull(optionBlock("Rango angular de FP instantánea", "Ángulo de inicio y fin de FP actual.", prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it })
        root.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
        root.addFull(optionBlock("Media FP", "Grados medios de FP en la sesión.", prefs.showAvgPp, labelColor) { prefs.showAvgPp = it })
        root.addFull(optionBlock("Rango angular de media FP", "Rango angular medio acumulado de FP.", prefs.showAvgPpRange, labelColor) { prefs.showAvgPpRange = it })

        root.addFull(sectionText("Fase de potencia pico (P)"))
        root.addFull(subSectionText("Datos instantáneos", night, labelColor))
        root.addFull(optionBlock("Pico P instantáneo", "Grados de arco de pico actuales.", prefs.showNowPpp, labelColor) { prefs.showNowPpp = it })
        root.addFull(optionBlock("Rango angular de pico P instantáneo", "Ángulo de inicio y fin de pico actual.", prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it })
        root.addFull(subSectionText("Datos medios de la sesión", night, labelColor))
        root.addFull(optionBlock("Media pico P", "Grados medios de pico en la sesión.", prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it })
        root.addFull(optionBlock("Rango angular de media pico P", "Rango angular medio acumulado de pico.", prefs.showAvgPppRange, labelColor) { prefs.showAvgPppRange = it })

        scrollView.removeAllViews()
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun subSectionText(title: String, night: Boolean, color: Int): TextView = bodyText("").apply {
        text = if (night) SpannableString(title).apply { setSpan(UnderlineSpan(), 0, length, 0) } else title
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(0, dpi(10), 0, dpi(2))
    }

    private fun optionBlock(
        label: String,
        help: String,
        initial: Boolean,
        textColor: Int,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(6), 0, dpi(8))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = textColor,
            onChanged = onChanged,
        )
        val desc = bodyText(help, quiet = true).apply {
            setPadding(dpi(24), dpi(2), 0, dpi(2))
        }
        addView(cb)
        addView(desc)
    }
}