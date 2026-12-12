package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val root = vertical()
        val darkText = Color.rgb(18, 22, 28)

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
                onChanged = { prefs.showCranks = it },
            ),
        )

        root.addFull(subSectionText("1. Izquierda / Derecha"))
        root.addFull(
            optionBlock(
                label = "Mostrar Izquierda / Derecha (Sí / No)",
                help = "Activa o desactiva las etiquetas I / D en el centro de los círculos.",
                initial = prefs.showLeftRightLabels,
                onChanged = { checked ->
                    prefs.showLeftRightLabels = checked
                    if (checked) {
                        prefs.crankCenterMode = CrankCenterMode.LEFT_RIGHT
                        prefs.powerAutoLoop = false
                        prefs.balanceAutoLoop = false
                    }
                    recreate()
                },
            ),
        )

        root.addFull(subSectionText("Modo de círculos (selección única)"))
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
                    textSize = 14f
                    setTextColor(darkText)
                    setOnClickListener {
                        prefs.crankCenterMode = mode
                        if (mode != CrankCenterMode.LEFT_RIGHT) prefs.showLeftRightLabels = false
                        if (mode != CrankCenterMode.POWER) prefs.powerAutoLoop = false
                        if (mode != CrankCenterMode.BALANCE) prefs.balanceAutoLoop = false
                        recreate()
                    }
                },
            )
        }

        if (prefs.crankCenterMode == CrankCenterMode.POWER) {
            root.addFull(subSectionText("2. Potencia (en orden)"))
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
                        textSize = 14f
                        setTextColor(darkText)
                        setOnClickListener {
                            prefs.powerAutoLoop = false
                            prefs.powerDialMode = pMode
                            recreate()
                        }
                    },
                )
            }
            root.addFull(
                optionBlock(
                    label = "Auto-loop en Potencia",
                    help = "Rota automáticamente cada X segundos entre: 1) Inst. en ambos, 2) Inst. + Media y 3) Inst. + Normalizada.",
                    initial = prefs.powerAutoLoop,
                    onChanged = {
                        prefs.powerAutoLoop = it
                        recreate()
                    },
                ),
            )
        }

        if (prefs.crankCenterMode == CrankCenterMode.BALANCE) {
            root.addFull(subSectionText("3. Equilibrio / Balance"))
            val balModes = listOf(
                BalanceDisplayMode.PERCENT to "Porcentaje (%) de cada pierna",
                BalanceDisplayMode.WATTS to "Potencia (W) desarrollada por cada pierna",
            )
            balModes.forEach { (bMode, label) ->
                val sel = prefs.balanceDisplayMode == bMode && !prefs.balanceAutoLoop
                root.addFull(
                    Button(this).apply {
                        text = if (sel) "✓ $label" else label
                        textSize = 14f
                        setTextColor(darkText)
                        setOnClickListener {
                            prefs.balanceAutoLoop = false
                            prefs.balanceDisplayMode = bMode
                            recreate()
                        }
                    },
                )
            }
            root.addFull(
                optionBlock(
                    label = "Auto-loop en Equilibrio / Balance",
                    help = "Alterna automáticamente cada X segundos entre % por pierna y W por pierna.",
                    initial = prefs.balanceAutoLoop,
                    onChanged = {
                        prefs.balanceAutoLoop = it
                        recreate()
                    },
                ),
            )
        }

        if (prefs.powerAutoLoop || prefs.balanceAutoLoop) {
            root.addFull(
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dpi(6), 0, dpi(8))
                    addView(
                        Button(this@PhaseFieldsActivity).apply {
                            text = "-1 s"
                            setTextColor(darkText)
                            setOnClickListener {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds - 1).coerceAtLeast(2)
                                recreate()
                            }
                        },
                    )
                    addView(
                        bodyText("Intervalo auto-loop: ${prefs.autoLoopSeconds} s").apply {
                            setTextColor(darkText)
                            setPadding(dpi(10), dpi(10), dpi(10), 0)
                        },
                    )
                    addView(
                        Button(this@PhaseFieldsActivity).apply {
                            text = "+1 s"
                            setTextColor(darkText)
                            setOnClickListener {
                                prefs.autoLoopSeconds = (prefs.autoLoopSeconds + 1).coerceAtMost(60)
                                recreate()
                            }
                        },
                    )
                },
            )
        }

        root.addFull(
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dpi(6), 0, dpi(8))
                addView(
                    Button(this@PhaseFieldsActivity).apply {
                        text = "-5 W"
                        setTextColor(darkText)
                        setOnClickListener {
                            prefs.ftpWatts = (prefs.ftpWatts - 5).coerceAtLeast(50)
                            recreate()
                        }
                    },
                )
                addView(
                    bodyText("FTP para zonas: ${prefs.ftpWatts} W").apply {
                        setTextColor(darkText)
                        setPadding(dpi(10), dpi(10), dpi(10), 0)
                    },
                )
                addView(
                    Button(this@PhaseFieldsActivity).apply {
                        text = "+5 W"
                        setTextColor(darkText)
                        setOnClickListener {
                            prefs.ftpWatts = (prefs.ftpWatts + 5).coerceAtMost(600)
                            recreate()
                        }
                    },
                )
            },
        )

        root.addFull(sectionText("Fase de potencia general (FP)"))
        root.addFull(subSectionText("Datos instantáneos"))
        root.addFull(optionBlock("FP instantánea", "Grados de arco FP actual (I y D).", prefs.showNowPp) { prefs.showNowPp = it })
        root.addFull(optionBlock("Rango angular de FP instantánea", "Ángulo de inicio y fin de FP actual.", prefs.showNowPpRange) { prefs.showNowPpRange = it })
        root.addFull(subSectionText("Datos medios de la sesión"))
        root.addFull(optionBlock("Media FP", "Grados medios de FP en la sesión.", prefs.showAvgPp) { prefs.showAvgPp = it })
        root.addFull(optionBlock("Rango angular de media FP", "Rango angular medio acumulado de FP.", prefs.showAvgPpRange) { prefs.showAvgPpRange = it })

        root.addFull(sectionText("Fase de potencia pico (P)"))
        root.addFull(subSectionText("Datos instantáneos"))
        root.addFull(optionBlock("Pico P instantáneo", "Grados de arco de pico actuales.", prefs.showNowPpp) { prefs.showNowPpp = it })
        root.addFull(optionBlock("Rango angular de pico P instantáneo", "Ángulo de inicio y fin de pico actual.", prefs.showNowPppRange) { prefs.showNowPppRange = it })
        root.addFull(subSectionText("Datos medios de la sesión"))
        root.addFull(optionBlock("Media pico P", "Grados medios de pico en la sesión.", prefs.showAvgPpp) { prefs.showAvgPpp = it })
        root.addFull(optionBlock("Rango angular de media pico P", "Rango angular medio acumulado de pico.", prefs.showAvgPppRange) { prefs.showAvgPppRange = it })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun subSectionText(title: String): TextView = bodyText(title).apply {
        textSize = 16f
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.rgb(18, 22, 28))
        setPadding(0, dpi(10), 0, dpi(2))
    }

    private fun optionBlock(
        label: String,
        help: String,
        initial: Boolean,
        onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(6), 0, dpi(8))
        val cb = CheckBox(this@PhaseFieldsActivity).apply {
            text = label
            textSize = 15f
            setTextColor(Color.rgb(18, 22, 28))
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        val desc = bodyText(help, quiet = true).apply {
            setPadding(dpi(24), dpi(2), 0, dpi(2))
        }
        addView(cb)
        addView(desc)
    }
}