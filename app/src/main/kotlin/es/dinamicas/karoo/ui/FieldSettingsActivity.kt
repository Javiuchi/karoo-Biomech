package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.WarningThresholds

/** Personalización de rangos/medias dinámicas y umbrales de aviso en rojo por pierna. */
class FieldSettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var pcoLeftLabel: TextView
    private lateinit var pcoRightLabel: TextView
    private lateinit var ppLeftLabel: TextView
    private lateinit var ppRightLabel: TextView
    private lateinit var pppLeftLabel: TextView
    private lateinit var pppRightLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val night = isNight()
        val theme = uiTheme()
        val root = vertical()
        val dayAccent = if (night) Color.rgb(0, 176, 255) else Color.rgb(0, 82, 204)
        val acceptAccent = if (night) Color.rgb(0, 230, 118) else Color.rgb(0, 128, 118)

        root.addCard(
            cardContainer(accentBorder = true).apply {
                addFull(titleText("Campos y avisos"))
                addFull(
                    bodyText(
                        "Configura qué rangos o medias se muestran en el bloque rotatorio y qué umbrales avisan en rojo " +
                            "en cada pierna.",
                        quiet = true,
                    ),
                )
            },
        )

        root.addFull(sectionText("Fase de potencia general (FP)"))
        root.addFull(subSectionText("Datos instantáneos y medios", night))
        root.addFull(
            optionBlock(
                label = "Rango angular de FP instantánea",
                help = "Muestra el ángulo de inicio y fin (ej. 359°–199°) del arco de FP instantáneo.",
                initial = prefs.showNowPpRange,
                onChanged = { prefs.showNowPpRange = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Media FP",
                help = "Muestra el valor medio acumulado de los grados de arco de FP a lo largo de la salida.",
                initial = prefs.showAvgPp,
                onChanged = { prefs.showAvgPp = it },
            ),
        )

        root.addFull(sectionText("Fase de potencia pico (P)"))
        root.addFull(subSectionText("Datos instantáneos y medios", night))
        root.addFull(
            optionBlock(
                label = "Rango angular de pico P instantáneo",
                help = "Muestra el ángulo de inicio y fin del pico de potencia instantáneo.",
                initial = prefs.showNowPppRange,
                onChanged = { prefs.showNowPppRange = it },
            ),
        )
        root.addFull(
            optionBlock(
                label = "Media pico P",
                help = "Muestra el valor medio acumulado de los grados del pico de potencia durante toda la salida.",
                initial = prefs.showAvgPpp,
                onChanged = { prefs.showAvgPpp = it },
            ),
        )

        root.addFull(sectionText("Avisos en rojo por pierna (0 = desactivado)"))

        pcoLeftLabel = thresholdTitle("")
        root.addFull(pcoLeftLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); refreshThresholds() },
                onResetZero = { prefs.warnPcoLeftMaxMm = 0; refreshThresholds() },
            ),
        )

        pcoRightLabel = thresholdTitle("")
        root.addFull(pcoRightLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); refreshThresholds() },
                onResetZero = { prefs.warnPcoRightMaxMm = 0; refreshThresholds() },
            ),
        )

        ppLeftLabel = thresholdTitle("")
        root.addFull(ppLeftLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPpLeftTolerancePct = 0; refreshThresholds() },
            ),
        )

        ppRightLabel = thresholdTitle("")
        root.addFull(ppRightLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPpRightTolerancePct = 0; refreshThresholds() },
            ),
        )

        pppLeftLabel = thresholdTitle("")
        root.addFull(pppLeftLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPppLeftTolerancePct = 0; refreshThresholds() },
            ),
        )

        pppRightLabel = thresholdTitle("")
        root.addFull(pppRightLabel)
        root.addFull(
            thresholdControls(
                accent = dayAccent,
                onMinus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPppRightTolerancePct = 0; refreshThresholds() },
            ),
        )

        root.addFull(
            bodyText(
                "Por qué se marcan estos rangos predeterminados (0 = desactivado por pierna):\n\n" +
                    "• PCO: el apoyo de referencia suele centrarse cerca de 0 mm y mantenerse dentro de unos ±6 mm; " +
                    "salirse de ahí suele relacionarse con posición de cala, factor Q o apoyo lateral.\n\n" +
                    "• Fase de potencia FP (15 % sobre 135°–245°): margen de tolerancia para evitar falsos avisos " +
                    "por variaciones normales de pedalada.\n\n" +
                    "• Fase de potencia pico P (15 % sobre 30°–115°): margen de tolerancia para el tramo de mayor fuerza.\n\n" +
                    "• Ajuste por pierna: configurar cada pierna por separado permite respetar adaptaciones morfológicas, " +
                    "asimetrías o posicionamientos de cala indicados en biomecánica sin generar avisos falsos en esa pierna.",
                quiet = true,
            ).apply {
                setPadding(0, dpi(12), 0, dpi(8))
                setLineSpacing(dp(2f), 1.15f)
            },
        )

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.background)
            addView(root)
        }
        val footerBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.surface)
            setPadding(dpi(10), dpi(6), dpi(10), dpi(10))
            addView(
                modernButton(
                    text = "Aceptar",
                    selected = true,
                    accent = acceptAccent,
                    onClick = {
                        setResult(RESULT_OK)
                        finish()
                    },
                ).apply {
                    textSize = 15f
                    minHeight = dpi(48)
                },
            )
        }

        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(theme.background)
                addView(scrollView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(footerBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            },
        )
        refreshThresholds()
    }

    private fun subSectionText(title: String, night: Boolean): TextView = bodyText("").apply {
        text = if (night) SpannableString(title).apply { setSpan(UnderlineSpan(), 0, length, 0) } else title
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (night) Color.WHITE else Color.rgb(15, 23, 36))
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
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = uiTheme().text,
            onChanged = onChanged,
        ).apply {
            textSize = 15f
        }
        val desc = bodyText(help, quiet = true).apply {
            setPadding(dpi(24), dpi(2), 0, dpi(2))
        }
        addView(cb)
        addView(desc)
    }

    private fun thresholdTitle(text: String): TextView = bodyText(text).apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dpi(10), 0, dpi(4))
    }

    private fun thresholdControls(
        accent: Int,
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        onResetZero: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val gap = dpi(4)
        val btnH = dpi(42)
        addView(
            modernButton("-", selected = false, accent = accent, onClick = onMinus).apply {
                minWidth = 0
                minimumWidth = 0
                textSize = 15f
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap },
        )
        addView(
            modernButton("+", selected = false, accent = accent, onClick = onPlus).apply {
                minWidth = 0
                minimumWidth = 0
                textSize = 15f
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap },
        )
        addView(
            modernButton("0 (Off)", selected = false, accent = accent, onClick = onResetZero).apply {
                minWidth = 0
                minimumWidth = 0
                textSize = 15f
            },
            LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap },
        )
    }

    private fun formatPcoLine(side: String, maxMm: Int): String =
        if (maxMm == 0) "PCO $side: desactivado (0 mm)"
        else "PCO $side: aviso si supera ±$maxMm mm"

    private fun formatArcLine(title: String, side: String, pct: Int, minDeg: Double, maxDeg: Double): String {
        if (pct == 0) return "$title $side: desactivado (0 %)"
        val factor = pct / 100.0
        val low = (minDeg * (1.0 - factor)).toInt()
        val high = (maxDeg * (1.0 + factor)).toInt()
        return "$title $side: ±$pct % (rango ${low}°–${high}°)"
    }

    private fun refreshThresholds() {
        val t = prefs.warningThresholds()
        pcoLeftLabel.text = formatPcoLine("Izq", t.pcoLeftMaxMm)
        pcoRightLabel.text = formatPcoLine("Der", t.pcoRightMaxMm)
        ppLeftLabel.text = formatArcLine("FP", "Izq", t.ppLeftTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)
        ppRightLabel.text = formatArcLine("FP", "Der", t.ppRightTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)
        pppLeftLabel.text = formatArcLine("Pico P", "Izq", t.pppLeftTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)
        pppRightLabel.text = formatArcLine("Pico P", "Der", t.pppRightTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)
    }
}