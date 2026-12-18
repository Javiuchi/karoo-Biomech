package es.dinamicas.karoo.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.WarningThresholds
import es.dinamicas.karoo.extension.DinamicasExtension
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.PlayBeepPattern
import kotlin.math.max
import kotlin.math.min

private enum class AlertGroup {
    PCO,
    ARCS,
    BALANCE,
    CADENCE,
    POWER,
    HR,
}

/** Configuración unificada de umbrales, alertas visuales y alertas sonoras. */
class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedGroup: AlertGroup? = null
    private var karooService: KarooSystemService? = null
    private var karooConnected: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
        connectKarooBeepService()
    }

    override fun onDestroy() {
        runCatching { karooService?.disconnect() }
        karooService = null
        karooConnected = false
        super.onDestroy()
    }

    private fun connectKarooBeepService() {
        val svc = KarooSystemService(applicationContext)
        karooService = svc
        svc.connect { connected ->
            karooConnected = connected
            if (!connected) {
                runOnUiThread {
                    Toast.makeText(this, "KarooSystemService no conectado (usando ToneGenerator)", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun nextTone(cur: AlertToneProfile): AlertToneProfile {
        val values = AlertToneProfile.entries
        return values[(cur.ordinal + 1) % values.size]
    }

    private fun playTonePreview(tone: AlertToneProfile, showToast: Boolean = false) {
        if (tone == AlertToneProfile.OFF) return
        val pattern = DinamicasExtension.patternForTone(tone)
        var dispatched = false
        val svc = karooService
        if (svc != null && karooConnected && pattern.isNotEmpty()) {
            dispatched = runCatching {
                svc.dispatch(PlayBeepPattern(pattern))
                true
            }.getOrDefault(false)
        }
        DinamicasExtension.playToneGeneratorPreview(tone, "TEST")
        if (showToast) {
            val via = if (dispatched) "PlayBeepPattern + ToneGenerator" else "ToneGenerator"
            Toast.makeText(this, "Probando ${tone.label} ($via)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun activeAccentColor(active: Boolean): Int =
        if (isNight()) {
            if (active) Color.rgb(0, 230, 118) else Color.rgb(255, 145, 0)
        } else {
            if (active) Color.rgb(15, 102, 96) else Color.rgb(148, 72, 10)
        }

    private fun dayPrimaryAccent(): Int =
        if (isNight()) Color.rgb(0, 229, 255) else Color.rgb(18, 68, 126)

    private fun inactiveCardBorder(): Int =
        if (isNight()) Color.rgb(64, 82, 110) else Color.rgb(92, 110, 134)

    private fun activeGroupBg(active: Boolean): Int {
        val night = isNight()
        return if (!night) {
            if (active) Color.rgb(212, 236, 224) else Color.rgb(245, 226, 200)
        } else {
            if (active) Color.rgb(12, 48, 32) else Color.rgb(58, 33, 8)
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val t = prefs.warningThresholds()
        val root = vertical()
        val labelColor = uiTheme().text

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("ALERTAS"))
        }
        root.addCard(headerCard)

        // 1. PCO
        val pcoHasSelection = t.pcoEnabled &&
            (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0 || (t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF))
        val pcoSummary = if (pcoHasSelection) {
            "Izq ±${t.pcoLeftMaxMm} mm · Der ±${t.pcoRightMaxMm} mm · ${t.beepPcoTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.PCO,
            title = "PCO (mm por pierna)",
            checked = pcoHasSelection,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnPcoEnabled = checked
                if (checked) expandedGroup = AlertGroup.PCO
                refreshKeepingScroll()
            },
            summary = pcoSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.PCO, t), heightPx = dpi(54))
            box.addFull(thresholdTitle(if (t.pcoLeftMaxMm == 0) "PCO Izq: desactivado (0 mm)" else "PCO Izq: aviso > ±${t.pcoLeftMaxMm} mm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoLeftMaxMm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(if (t.pcoRightMaxMm == 0) "PCO Der: desactivado (0 mm)" else "PCO Der: aviso > ±${t.pcoRightMaxMm} mm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoRightMaxMm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alerta sonora"))
            box.addFull(alertToggleButton(if (t.beepPcoEnabled) "Pitido PCO: ON" else "Pitido PCO: OFF", t.beepPcoEnabled) {
                val nextEnabled = !t.beepPcoEnabled
                prefs.beepPcoEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepPcoTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepPcoTone.label}", t.beepPcoEnabled) {
                val next = nextTone(t.beepPcoTone)
                prefs.beepPcoTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepPcoTone))
        }

        // 2. Arcos (FP y Pico)
        val arcsHasSound = (t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF
        val arcsHasSelection = t.arcsEnabled &&
            (t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 || t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 || arcsHasSound)
        val arcsSummary = if (arcsHasSelection) {
            "FP ±${t.ppLeftTolerancePct}%/${t.ppRightTolerancePct}% · Pico ±${t.pppLeftTolerancePct}%/${t.pppRightTolerancePct}% · ${t.beepArcTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.ARCS,
            title = "Fase de potencia (FP y Pico)",
            checked = arcsHasSelection,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnArcsEnabled = checked
                if (checked) expandedGroup = AlertGroup.ARCS
                refreshKeepingScroll()
            },
            summary = arcsSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.ARCS, t), heightPx = dpi(54))
            box.addFull(thresholdTitle(formatArcLine("FP", "Izq", t.ppLeftTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPpLeftTolerancePct = (prefs.warnPpLeftTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPpLeftTolerancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(formatArcLine("FP", "Der", t.ppRightTolerancePct, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG)))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPpRightTolerancePct = (prefs.warnPpRightTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPpRightTolerancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(formatArcLine("Pico P", "Izq", t.pppLeftTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPppLeftTolerancePct = (prefs.warnPppLeftTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPppLeftTolerancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(formatArcLine("Pico P", "Der", t.pppRightTolerancePct, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG)))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct - 5).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPppRightTolerancePct = (prefs.warnPppRightTolerancePct + 5).coerceAtMost(100); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPppRightTolerancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alertas sonoras de arcos"))
            box.addFull(alertToggleButton(if (t.beepArcPpEnabled) "Pitido FP: ON" else "Pitido FP: OFF", t.beepArcPpEnabled) {
                val nextEnabled = !t.beepArcPpEnabled
                prefs.beepArcPpEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepArcTone)
                refreshKeepingScroll()
            })
            box.addFull(alertToggleButton(if (t.beepArcPppEnabled) "Pitido Pico P: ON" else "Pitido Pico P: OFF", t.beepArcPppEnabled) {
                val nextEnabled = !t.beepArcPppEnabled
                prefs.beepArcPppEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepArcTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepArcTone.label}", t.beepArcPpEnabled || t.beepArcPppEnabled) {
                val next = nextTone(t.beepArcTone)
                prefs.beepArcTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepArcTone))
        }

        // 3. Balance
        val balanceHasSelection = t.balanceEnabled &&
            (t.balanceMaxImbalancePct > 0 || (t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF))
        val balanceSummary = if (balanceHasSelection) {
            "> ${t.balanceMaxImbalancePct}% · ${t.beepBalanceTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.BALANCE,
            title = "Equilibrio / Balance",
            checked = balanceHasSelection,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnBalanceEnabled = checked
                if (checked) expandedGroup = AlertGroup.BALANCE
                refreshKeepingScroll()
            },
            summary = balanceSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.BALANCE, t), heightPx = dpi(54))
            box.addFull(thresholdTitle(if (t.balanceMaxImbalancePct == 0) "Balance: desactivado (0 %)" else "Balance: aviso si desvía > ${t.balanceMaxImbalancePct} %"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); refreshKeepingScroll() },
                    onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alerta sonora"))
            box.addFull(alertToggleButton(if (t.beepBalanceEnabled) "Pitido Balance: ON" else "Pitido Balance: OFF", t.beepBalanceEnabled) {
                val nextEnabled = !t.beepBalanceEnabled
                prefs.beepBalanceEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepBalanceTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepBalanceTone.label}", t.beepBalanceEnabled) {
                val next = nextTone(t.beepBalanceTone)
                prefs.beepBalanceTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepBalanceTone))
        }

        // 4. Cadencia
        val cadenceHasSelection = t.cadenceEnabled &&
            (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0 || (t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF))
        val cadenceSummary = if (cadenceHasSelection) {
            "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm · ${t.beepCadenceTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.CADENCE,
            title = "Cadencia (rpm)",
            checked = cadenceHasSelection,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.warnCadenceEnabled = checked
                if (checked) expandedGroup = AlertGroup.CADENCE
                refreshKeepingScroll()
            },
            summary = cadenceSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.CADENCE, t), heightPx = dpi(54))
            box.addFull(thresholdTitle(if (t.cadenceMinRpm == 0) "Mínima: desactivada" else "Mínima: aviso < ${t.cadenceMinRpm} rpm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMinRpm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle(if (t.cadenceMaxRpm == 0) "Máxima: desactivada" else "Máxima: aviso > ${t.cadenceMaxRpm} rpm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMaxRpm = 0; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alerta sonora"))
            box.addFull(alertToggleButton(if (t.beepCadenceEnabled) "Pitido Cadencia: ON" else "Pitido Cadencia: OFF", t.beepCadenceEnabled) {
                val nextEnabled = !t.beepCadenceEnabled
                prefs.beepCadenceEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepCadenceTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepCadenceTone.label}", t.beepCadenceEnabled) {
                val next = nextTone(t.beepCadenceTone)
                prefs.beepCadenceTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepCadenceTone))
        }

        // 5. Potencia (W) independiente
        val powerActive = t.powerAlertEnabled || (t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF)
        val powerSummary = if (powerActive) {
            "Máx. ${t.powerMaxWatts} W · ${t.beepPowerTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.POWER,
            title = "Potencia (W)",
            checked = powerActive,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.powerAlertEnabled = checked
                if (checked) expandedGroup = AlertGroup.POWER
                refreshKeepingScroll()
            },
            summary = powerSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.POWER, t), heightPx = dpi(54))
            box.addFull(thresholdTitle("Umbral máximo: ${t.powerMaxWatts} W"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.powerMaxWatts = (prefs.powerMaxWatts - 5).coerceIn(50, 1500); refreshKeepingScroll() },
                    onPlus = { prefs.powerMaxWatts = (prefs.powerMaxWatts + 5).coerceIn(50, 1500); refreshKeepingScroll() },
                    onResetZero = { prefs.powerMaxWatts = 50; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alerta sonora de potencia"))
            box.addFull(alertToggleButton(if (t.beepPowerEnabled) "Pitido Potencia: ON" else "Pitido Potencia: OFF", t.beepPowerEnabled) {
                val nextEnabled = !t.beepPowerEnabled
                prefs.beepPowerEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepPowerTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepPowerTone.label}", t.beepPowerEnabled) {
                val next = nextTone(t.beepPowerTone)
                prefs.beepPowerTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepPowerTone))
        }

        // 6. Frecuencia cardíaca (ppm) independiente
        val hrActive = t.hrAlertEnabled || (t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF)
        val hrSummary = if (hrActive) {
            "Máx. ${t.hrMaxBpm} ppm · ${t.beepHrTone.label}"
        } else {
            "Sin alerta seleccionada"
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.HR,
            title = "Frecuencia cardíaca (ppm)",
            checked = hrActive,
            textColor = labelColor,
            onCheckedChange = { checked ->
                prefs.hrAlertEnabled = checked
                if (checked) expandedGroup = AlertGroup.HR
                refreshKeepingScroll()
            },
            summary = hrSummary,
        ) { box ->
            box.addFull(AlertRangePreviewView(this, AlertGroup.HR, t), heightPx = dpi(54))
            box.addFull(thresholdTitle("Umbral máximo: ${t.hrMaxBpm} ppm"))
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.hrMaxBpm = (prefs.hrMaxBpm - 1).coerceIn(80, 230); refreshKeepingScroll() },
                    onPlus = { prefs.hrMaxBpm = (prefs.hrMaxBpm + 1).coerceIn(80, 230); refreshKeepingScroll() },
                    onResetZero = { prefs.hrMaxBpm = 80; refreshKeepingScroll() },
                ),
            )
            box.addFull(thresholdTitle("Alerta sonora de FC"))
            box.addFull(alertToggleButton(if (t.beepHrEnabled) "Pitido FC: ON" else "Pitido FC: OFF", t.beepHrEnabled) {
                val nextEnabled = !t.beepHrEnabled
                prefs.beepHrEnabled = nextEnabled
                if (nextEnabled) playTonePreview(t.beepHrTone)
                refreshKeepingScroll()
            })
            box.addFull(toneSelectorButton("Tono: ${t.beepHrTone.label}", t.beepHrEnabled) {
                val next = nextTone(t.beepHrTone)
                prefs.beepHrTone = next
                playTonePreview(next)
                refreshKeepingScroll()
            })
            box.addFull(testToneButton(t.beepHrTone))
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun addGroupBlock(
        root: LinearLayout,
        group: AlertGroup,
        title: String,
        checked: Boolean,
        textColor: Int,
        onCheckedChange: (Boolean) -> Unit,
        summary: String,
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedGroup == group
        val accent = activeAccentColor(checked)
        val groupCard = cardContainer(accentBorder = isOpen || checked).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(
                    if (isOpen) activeGroupBg(checked)
                    else if (isNight()) Color.rgb(18, 24, 34)
                    else Color.rgb(232, 237, 244),
                )
                setStroke(
                    if (isOpen || checked) max(2, dpi(2)) else max(1, dpi(1)),
                    if (isOpen || checked) accent else inactiveCardBorder(),
                )
            }
        }

        val cb = styledCheckBox(
            label = title,
            initial = checked,
            textColor = if (checked) accent else textColor,
            onChanged = onCheckedChange,
        )
        groupCard.addFull(cb)

        val detailBtn = modernButton(
            text = summary,
            selected = isOpen || checked,
            accent = accent,
        ) {
            expandedGroup = if (expandedGroup == group) null else group
            refreshKeepingScroll()
        }.apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(44)
            setPadding(dpi(10), dpi(6), dpi(10), dpi(6))
        }
        groupCard.addFull(detailBtn)

        if (isOpen) {
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(2), dpi(6), dpi(2), dpi(4))
            }
            buildContent(content)
            groupCard.addFull(content)
        }

        root.addCard(groupCard)
    }

    private fun thresholdTitle(text: String): TextView = bodyText(text).apply {
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dpi(10), 0, dpi(4))
    }

    private fun alertToggleButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(
            text = label,
            selected = active,
            accent = activeAccentColor(active),
            onClick = onClick,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.CENTER
            minHeight = dpi(48)
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
        }

    private fun toneSelectorButton(label: String, active: Boolean, onClick: () -> Unit): Button =
        modernButton(
            text = if (active) label else "$label (Pitido OFF)",
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = onClick,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.CENTER
            minHeight = dpi(50)
            alpha = if (active) 1.0f else 0.78f
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(6) }
            layoutParams = lp
        }

    private fun testToneButton(tone: AlertToneProfile): Button =
        modernButton(
            text = if (tone == AlertToneProfile.OFF) "Probar tono (Sin tono)" else "▶ Probar tono",
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = { playTonePreview(tone, showToast = true) },
        ).apply {
            textSize = 13.5f
            maxLines = 1
            gravity = Gravity.CENTER
            minHeight = dpi(44)
            isEnabled = tone != AlertToneProfile.OFF
            alpha = if (tone != AlertToneProfile.OFF) 1.0f else 0.55f
            setPadding(dpi(8), dpi(6), dpi(8), dpi(6))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dpi(6) }
            layoutParams = lp
        }

    private fun equalStepButton(label: String, onClick: () -> Unit): Button =
        modernButton(
            text = label,
            selected = false,
            accent = dayPrimaryAccent(),
            onClick = onClick,
        ).apply {
            minWidth = 0
            minimumWidth = 0
            textSize = 14.5f
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding(dpi(4), dpi(4), dpi(4), dpi(4))
        }

    private fun thresholdControls(
        onMinus: () -> Unit,
        onPlus: () -> Unit,
        onResetZero: () -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val gap = dpi(4)
        val btnH = dpi(44)
        addView(equalStepButton("−", onMinus), LinearLayout.LayoutParams(0, btnH, 1f).apply { rightMargin = gap })
        addView(equalStepButton("+", onPlus), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap; rightMargin = gap })
        addView(equalStepButton("0 (Off)", onResetZero), LinearLayout.LayoutParams(0, btnH, 1f).apply { leftMargin = gap })
    }

    private fun formatArcLine(title: String, side: String, pct: Int, minDeg: Double, maxDeg: Double): String {
        if (pct == 0) return "$title $side: desactivado (0 %)"
        val factor = pct / 100.0
        val low = (minDeg * (1.0 - factor)).toInt()
        val high = (maxDeg * (1.0 + factor)).toInt()
        return "$title $side: ±$pct % (rango ${low}°–${high}°)"
    }

    private inner class AlertRangePreviewView(
        context: Context,
        private val group: AlertGroup,
        private val t: WarningThresholds,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 8f || h <= 8f) return
            val theme = uiTheme()

            rect.set(0f, 0f, w, h)
            fill.color = theme.background
            canvas.drawRoundRect(rect, dp(6f), dp(6f), fill)
            stroke.color = inactiveCardBorder()
            stroke.strokeWidth = dp(1.5f)
            canvas.drawRoundRect(rect, dp(6f), dp(6f), stroke)

            val barRect = RectF(dp(12f), h * 0.56f, w - dp(12f), h * 0.78f)
            fill.color = theme.surface
            canvas.drawRoundRect(barRect, dp(4f), dp(4f), fill)

            val frac = when (group) {
                AlertGroup.PCO -> max(t.pcoLeftMaxMm, t.pcoRightMaxMm).coerceIn(0, 20) / 20f
                AlertGroup.ARCS -> max(t.ppLeftTolerancePct, t.ppRightTolerancePct).coerceIn(0, 100) / 100f
                AlertGroup.BALANCE -> t.balanceMaxImbalancePct.coerceIn(0, 25) / 25f
                AlertGroup.CADENCE -> (t.cadenceMaxRpm - t.cadenceMinRpm).coerceIn(0, 120) / 120f
                AlertGroup.POWER -> (t.powerMaxWatts.coerceIn(50, 1500) - 50) / 1450f
                AlertGroup.HR -> (t.hrMaxBpm.coerceIn(80, 230) - 80) / 150f
            }

            if (frac > 0f) {
                val safeRect = RectF(barRect.left, barRect.top, barRect.left + barRect.width() * min(1f, frac), barRect.bottom)
                fill.color = activeAccentColor(active = true)
                canvas.drawRoundRect(safeRect, dp(4f), dp(4f), fill)
            }

            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(11f)
            text.color = theme.text
            text.textAlign = Paint.Align.LEFT
            val summary = when (group) {
                AlertGroup.PCO -> "Zona segura: ±${t.pcoLeftMaxMm} / ±${t.pcoRightMaxMm} mm"
                AlertGroup.ARCS -> "Tolerancia FP: ±${t.ppLeftTolerancePct}% / ±${t.ppRightTolerancePct}%"
                AlertGroup.BALANCE -> "Desviación máx.: ${t.balanceMaxImbalancePct}%"
                AlertGroup.CADENCE -> "Rango objetivo: ${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm"
                AlertGroup.POWER -> "Límite potencia: ${t.powerMaxWatts} W"
                AlertGroup.HR -> "Límite FC: ${t.hrMaxBpm} ppm"
            }
            canvas.drawText(summary, dp(12f), h * 0.36f, text)
        }
    }
}