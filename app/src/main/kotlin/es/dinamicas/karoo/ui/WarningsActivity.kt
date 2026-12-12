package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.WarningThresholds

/** Configuración de umbrales en rojo y perfiles de pitido diferenciados. */
class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var pcoLeftLabel: TextView
    private lateinit var pcoRightLabel: TextView
    private lateinit var ppLeftLabel: TextView
    private lateinit var ppRightLabel: TextView
    private lateinit var pppLeftLabel: TextView
    private lateinit var pppRightLabel: TextView
    private lateinit var balanceLabel: TextView
    private lateinit var cadenceMinLabel: TextView
    private lateinit var cadenceMaxLabel: TextView

    private lateinit var pcoBeepBtn: Button
    private lateinit var pcoToneBtn: Button
    private lateinit var arcPpBeepBtn: Button
    private lateinit var arcPppBeepBtn: Button
    private lateinit var arcToneBtn: Button
    private lateinit var balanceBeepBtn: Button
    private lateinit var balanceToneBtn: Button
    private lateinit var cadenceBeepBtn: Button
    private lateinit var cadenceToneBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val root = vertical()
        root.addFull(titleText("Avisos y pitidos de umbral"))
        root.addFull(
            bodyText(
                "Define cuándo se supera el umbral en PCO, arcos, equilibrio/balance y cadencia, " +
                    "y asigna un tono de pitido distinto a cada tipo de alerta.",
                quiet = true,
            ),
        )

        pcoLeftLabel = thresholdTitle("")
        root.addFull(pcoLeftLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); refreshThresholds() },
                onResetZero = { prefs.warnPcoLeftMaxMm = 0; refreshThresholds() },
            ),
        )

        pcoRightLabel = thresholdTitle("")
        root.addFull(pcoRightLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); refreshThresholds() },
                onResetZero = { prefs.warnPcoRightMaxMm = 0; refreshThresholds() },
            ),
        )

        ppLeftLabel = thresholdTitle("")
        root.addFull(ppLeftLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPpLeftTolerancePct = 0; refreshThresholds() },
            ),
        )

        ppRightLabel = thresholdTitle("")
        root.addFull(ppRightLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPpRightTolerancePct = 0; refreshThresholds() },
            ),
        )

        pppLeftLabel = thresholdTitle("")
        root.addFull(pppLeftLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPppLeftTolerancePct = 0; refreshThresholds() },
            ),
        )

        pppRightLabel = thresholdTitle("")
        root.addFull(pppRightLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); refreshThresholds() },
                onResetZero = { prefs.warnPppRightTolerancePct = 0; refreshThresholds() },
            ),
        )

        balanceLabel = thresholdTitle("")
        root.addFull(balanceLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); refreshThresholds() },
                onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; refreshThresholds() },
            ),
        )

        cadenceMinLabel = thresholdTitle("")
        root.addFull(cadenceMinLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); refreshThresholds() },
                onPlus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); refreshThresholds() },
                onResetZero = { prefs.warnCadenceMinRpm = 0; refreshThresholds() },
            ),
        )

        cadenceMaxLabel = thresholdTitle("")
        root.addFull(cadenceMaxLabel)
        root.addFull(
            thresholdControls(
                onMinus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); refreshThresholds() },
                onPlus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); refreshThresholds() },
                onResetZero = { prefs.warnCadenceMaxRpm = 0; refreshThresholds() },
            ),
        )

        root.addFull(thresholdTitle("Pitidos diferenciados por tipo de alerta"))

        pcoBeepBtn = equalStepButton("") {
            prefs.beepPcoEnabled = !prefs.beepPcoEnabled
            refreshThresholds()
        }
        pcoToneBtn = equalStepButton("") {
            prefs.beepPcoTone = nextTone(prefs.beepPcoTone)
            refreshThresholds()
        }
        root.addFull(dualRow(pcoBeepBtn, pcoToneBtn))

        arcPpBeepBtn = equalStepButton("") {
            prefs.beepArcPpEnabled = !prefs.beepArcPpEnabled
            refreshThresholds()
        }
        arcPppBeepBtn = equalStepButton("") {
            prefs.beepArcPppEnabled = !prefs.beepArcPppEnabled
            refreshThresholds()
        }
        root.addFull(dualRow(arcPpBeepBtn, arcPppBeepBtn))

        arcToneBtn = equalStepButton("") {
            prefs.beepArcTone = nextTone(prefs.beepArcTone)
            refreshThresholds()
        }
        root.addFull(arcToneBtn)

        balanceBeepBtn = equalStepButton("") {
            prefs.beepBalanceEnabled = !prefs.beepBalanceEnabled
            refreshThresholds()
        }
        balanceToneBtn = equalStepButton("") {
            prefs.beepBalanceTone = nextTone(prefs.beepBalanceTone)
            refreshThresholds()
        }
        root.addFull(dualRow(balanceBeepBtn, balanceToneBtn))

        cadenceBeepBtn = equalStepButton("") {
            prefs.beepCadenceEnabled = !prefs.beepCadenceEnabled
            refreshThresholds()
        }
        cadenceToneBtn = equalStepButton("") {
            prefs.beepCadenceTone = nextTone(prefs.beepCadenceTone)
            refreshThresholds()
        }
        root.addFull(dualRow(cadenceBeepBtn, cadenceToneBtn))

        setContentView(ScrollView(this).apply { addView(root) })
        refreshThresholds()
    }

    private fun nextTone(cur: AlertToneProfile): AlertToneProfile {
        val values = AlertToneProfile.entries
        return values[(cur.ordinal + 1) % values.size]
    }

    private fun dualRow(left: Button, right: Button): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val gap = dpi(4)
        val btnH = dpi(44)
        addView(left, LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        addView(right, LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap })
    }

    private fun thresholdTitle(text: String): TextView = bodyText(text).apply {
        setPadding(0, dpi(10), 0, dpi(4))
    }

    private fun equalStepButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        maxLines = 2
        gravity = Gravity.CENTER
        setTextColor(Color.BLACK)
        setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
        setOnClickListener { onClick() }
    }

    private fun thresholdControls(
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        onResetZero: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val gap = dpi(4)
        val btnH = dpi(42)
        addView(equalStepButton("-", onMinus), LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        addView(equalStepButton("+", onPlus), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap })
        addView(equalStepButton("0 (Off)", onResetZero), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap })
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
        balanceLabel.text = if (t.balanceMaxImbalancePct == 0) "Equilibrio / Balance: desactivado (0 %)"
        else "Equilibrio / Balance: aviso si desvía > ${t.balanceMaxImbalancePct} %"
        cadenceMinLabel.text = if (t.cadenceMinRpm == 0) "Cadencia mínima: desactivada"
        else "Cadencia mínima: aviso < ${t.cadenceMinRpm} rpm"
        cadenceMaxLabel.text = if (t.cadenceMaxRpm == 0) "Cadencia máxima: desactivada"
        else "Cadencia máxima: aviso > ${t.cadenceMaxRpm} rpm"

        pcoBeepBtn.text = if (t.beepPcoEnabled) "Pitido PCO: ON" else "Pitido PCO: OFF"
        pcoToneBtn.text = "Tono PCO: ${t.beepPcoTone.label}"
        arcPpBeepBtn.text = if (t.beepArcPpEnabled) "Pitido FP: ON" else "Pitido FP: OFF"
        arcPppBeepBtn.text = if (t.beepArcPppEnabled) "Pitido Pico: ON" else "Pitido Pico: OFF"
        arcToneBtn.text = "Tono Arcos: ${t.beepArcTone.label}"
        balanceBeepBtn.text = if (t.beepBalanceEnabled) "Pitido Balance: ON" else "Pitido Balance: OFF"
        balanceToneBtn.text = "Tono Balance: ${t.beepBalanceTone.label}"
        cadenceBeepBtn.text = if (t.beepCadenceEnabled) "Pitido Cadencia: ON" else "Pitido Cadencia: OFF"
        cadenceToneBtn.text = "Tono Cadencia: ${t.beepCadenceTone.label}"
    }
}