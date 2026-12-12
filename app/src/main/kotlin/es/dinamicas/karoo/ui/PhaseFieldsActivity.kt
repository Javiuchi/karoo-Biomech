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
import es.dinamicas.karoo.data.CrankCenterMode
import es.dinamicas.karoo.data.Prefs

/** Selección de qué elementos y datos se muestran en el campo de Fase de Potencia (Power Phase). */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val root = vertical()
        val darkText = Color.rgb(20, 24, 28)

        root.addFull(titleText("Campos de fase de potencia"))
        root.addFull(
            bodyText(
                "Estos ajustes afectan únicamente al campo de Fase de Potencia (Power Phase); no modifican " +
                    "el campo de PCO ni el de posición (Sentado / De pie). El diseño se redimensiona " +
                    "automáticamente según lo que marques o desmarques.",
                quiet = true,
            ),
        )

        root.addFull(sectionText("Gráficos de bielas"))
        root.addFull(
            optionBlock(
                label = "Gráficos de bielas",
                help = "Muestra los círculos izquierdo y derecho con el arco exterior de fase (FP) y el arco interior de pico (P) en tiempo real.",
                initial = prefs.showCranks,
                onChanged = { prefs.showCranks = it },
            ),
        )

        root.addFull(subSectionText("1. Izquierda / Derecha"))
        root.addFull(
            optionBlock(
                label = "Mostrar Izquierda / Derecha (Sí / No)",
                help = "Activa o desactiva la etiqueta I / D en el centro de los círculos cuando no uses otro modo.",
                initial = prefs.showLeftRightLabels,
                onChanged = {
                    prefs.showLeftRightLabels = it
                    if (it) {
                        prefs.crankCenterMode = CrankCenterMode.LEFT_RIGHT
                    }
                    recreate()
                },
            ),
        )

        root.addFull(subSectionText("2. Potencia y 3. Equilibrio / Balance"))
        root.addFull(
            bodyText(
                "• Potencia: izquierda = potencia instantánea (W) con color de su zona Karoo; derecha = potencia media (W) con color de su zona Karoo.\n" +
                    "• Equilibrio / Balance: muestra el reparto de fuerza/potencia entre pierna izquierda y derecha (%).",
                quiet = true,
            ),
        )

        val modeOptions = listOf(
            CrankCenterMode.LEFT_RIGHT to "Izquierda / Derecha (I / D)",
            CrankCenterMode.POWER to "Potencia (Izq: instantánea · Der: media)",
            CrankCenterMode.BALANCE to "Equilibrio / Balance (Izq / Der %)",
        )
        modeOptions.forEach { (mode, title) ->
            val selected = prefs.crankCenterMode == mode
            val btn = Button(this).apply {
                text = if (selected) "✓ $title" else title
                textSize = 14f
                setTextColor(darkText)
                setOnClickListener {
                    prefs.crankCenterMode = mode
                    recreate()
                }
            }
            root.addFull(btn)
        }

        val ftpRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpi(6), 0, dpi(8))
            val minusBtn = Button(this@PhaseFieldsActivity).apply {
                text = "-5 W"
                setTextColor(darkText)
                setOnClickListener {
                    prefs.ftpWatts = (prefs.ftpWatts - 5).coerceAtLeast(50)
                    recreate()
                }
            }
            val labelTv = bodyText("FTP para colores de zona: ${prefs.ftpWatts} W").apply {
                setTextColor(darkText)
                setPadding(dpi(10), dpi(10), dpi(10), 0)
            }
            val plusBtn = Button(this@PhaseFieldsActivity).apply {
                text = "+5 W"
                setTextColor(darkText)
                setOnClickListener {
                    prefs.ftpWatts = (prefs.ftpWatts + 5).coerceAtMost(600)
                    recreate()
                }
            }
            addView(minusBtn)
            addView(labelTv)
            addView(plusBtn)
        }
        root.addFull(ftpRow)

        root.addFull(sectionText("Fase de potencia general (FP)"))
        root.addFull(subSectionText("Datos instantáneos (en tiempo real)"))
        root.addFull(
            optionBlock(
                label = "FP instantánea",
                help = "Muestra los grados totales de arco propulsor (FP) de cada pedalada en el instante actual (piernas I y D).",
                initial = prefs.showNowPp,
                onChanged = { prefs.showNowPp = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Rango angular de FP instantánea",
                help = "Muestra el ángulo de inicio y fin (ej. 359°–199°) del arco de FP instantáneo.",
                initial = prefs.showNowPpRange,
                onChanged = { prefs.showNowPpRange = it },
            ),
        )

        root.addFull(subSectionText("Datos medios de la sesión"))
        root.addFull(
            optionBlock(
                label = "Media FP",
                help = "Muestra el valor medio acumulado de los grados de arco de FP a lo largo de la salida.",
                initial = prefs.showAvgPp,
                onChanged = { prefs.showAvgPp = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Rango angular de media FP",
                help = "Muestra el ángulo medio de inicio y fin acumulado durante la sesión para FP.",
                initial = prefs.showAvgPpRange,
                onChanged = { prefs.showAvgPpRange = it },
            ),
        )

        root.addFull(sectionText("Fase de potencia pico (P)"))
        root.addFull(subSectionText("Datos instantáneos (en tiempo real)"))
        root.addFull(
            optionBlock(
                label = "Pico P instantáneo",
                help = "Muestra los grados del tramo de mayor fuerza aplicada (pico de potencia) en el instante actual.",
                initial = prefs.showNowPpp,
                onChanged = { prefs.showNowPpp = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Rango angular de pico P instantáneo",
                help = "Muestra el ángulo de inicio y fin del pico de potencia instantáneo.",
                initial = prefs.showNowPppRange,
                onChanged = { prefs.showNowPppRange = it },
            ),
        )

        root.addFull(subSectionText("Datos medios de la sesión"))
        root.addFull(
            optionBlock(
                label = "Media pico P",
                help = "Muestra el valor medio acumulado de los grados del pico de potencia durante toda la salida.",
                initial = prefs.showAvgPpp,
                onChanged = { prefs.showAvgPpp = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Rango angular de media pico P",
                help = "Muestra el ángulo medio de inicio y fin acumulado del pico de potencia.",
                initial = prefs.showAvgPppRange,
                onChanged = { prefs.showAvgPppRange = it },
            ),
        )

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun subSectionText(title: String): TextView = bodyText(title).apply {
        textSize = 16f
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.rgb(20, 24, 28))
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
            setTextColor(Color.rgb(20, 24, 28))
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