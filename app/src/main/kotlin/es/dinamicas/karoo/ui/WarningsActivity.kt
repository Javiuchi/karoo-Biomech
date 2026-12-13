package es.dinamicas.karoo.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.WarningThresholds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AlertGroup {
    PCO,
    ARCS,
    BALANCE,
    CADENCE,
}

/** Configuración modular de umbrales y alertas agrupada por métrica. */
class WarningsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedGroup: AlertGroup? = null
    private val previewScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var previewJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        scrollView = ScrollView(this)
        rebuildUi(savedScrollY = 0)
        setContentView(scrollView)
    }

    override fun onDestroy() {
        previewJob?.cancel()
        previewScope.cancel()
        super.onDestroy()
    }

    private fun refreshKeepingScroll() {
        val currentY = if (::scrollView.isInitialized) scrollView.scrollY else 0
        rebuildUi(savedScrollY = currentY)
    }

    private fun nextTone(cur: AlertToneProfile): AlertToneProfile {
        val values = AlertToneProfile.entries
        return values[(cur.ordinal + 1) % values.size]
    }

    private fun playTonePreview(tone: AlertToneProfile) {
        if (tone == AlertToneProfile.OFF) return
        previewJob?.cancel()
        previewJob = previewScope.launch {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                try {
                    when (tone) {
                        AlertToneProfile.OFF -> Unit
                        AlertToneProfile.TONE_A -> {
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                            delay(140)
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                            delay(120)
                        }
                        AlertToneProfile.TONE_B -> {
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                            delay(120)
                            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 130)
                            delay(150)
                        }
                        AlertToneProfile.TONE_C -> {
                            tg.startTone(ToneGenerator.TONE_SUP_ERROR, 220)
                            delay(240)
                        }
                        AlertToneProfile.TONE_D -> {
                            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 120)
                            delay(140)
                        }
                    }
                } finally {
                    tg.release()
                }
            }
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val t = prefs.warningThresholds()
        val root = vertical()

        val headerCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("UMBRALES Y ALERTAS"))
            addFull(
                bodyText(
                    "Pulsa en una métrica para ajustar sus umbrales, activar o desactivar el pitido " +
                        "y escuchar el tono seleccionado.",
                    quiet = true,
                ),
            )
        }
        root.addCard(headerCard)

        addGroupBlock(
            root = root,
            group = AlertGroup.PCO,
            title = "PCO (mm por pierna)",
            summary = statusSummary(
                enabled = t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF,
                detail = "Izq ±${t.pcoLeftMaxMm} mm · Der ±${t.pcoRightMaxMm} mm · ${t.beepPcoTone.label}",
            ),
        ) { box ->
            box.addFull(
                thresholdTitle(
                    if (t.pcoLeftMaxMm == 0) "PCO Izq: desactivado (0 mm)"
                    else "PCO Izq: aviso si supera ±${t.pcoLeftMaxMm} mm",
                ),
            )
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoLeftMaxMm = (prefs.warnPcoLeftMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoLeftMaxMm = 0; refreshKeepingScroll() },
                ),
            )

            box.addFull(
                thresholdTitle(
                    if (t.pcoRightMaxMm == 0) "PCO Der: desactivado (0 mm)"
                    else "PCO Der: aviso si supera ±${t.pcoRightMaxMm} mm",
                ),
            )
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnPcoRightMaxMm = (prefs.warnPcoRightMaxMm + 1).coerceAtMost(20); refreshKeepingScroll() },
                    onResetZero = { prefs.warnPcoRightMaxMm = 0; refreshKeepingScroll() },
                ),
            )

            box.addFull(thresholdTitle("Alerta sonora PCO"))
            box.addFull(
                alertToggleButton(
                    label = if (t.beepPcoEnabled) "Pitido PCO: ACTIVADO (ON)" else "Pitido PCO: DESACTIVADO (OFF)",
                    active = t.beepPcoEnabled,
                ) {
                    prefs.beepPcoEnabled = !prefs.beepPcoEnabled
                    refreshKeepingScroll()
                },
            )
            box.addFull(
                toneSelectorButton(
                    label = "Tono PCO (pulsa para oír): ${t.beepPcoTone.label}",
                    active = t.beepPcoEnabled,
                ) {
                    val next = nextTone(t.beepPcoTone)
                    prefs.beepPcoTone = next
                    if (t.beepPcoEnabled) playTonePreview(next)
                    refreshKeepingScroll()
                },
            )
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.ARCS,
            title = "Fase de potencia (FP y Pico P)",
            summary = statusSummary(
                enabled = (t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF,
                detail = "FP ±${t.ppLeftTolerancePct}%/${t.ppRightTolerancePct}% · Pico ±${t.pppLeftTolerancePct}%/${t.pppRightTolerancePct}% · ${t.beepArcTone.label}",
            ),
        ) { box ->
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
            box.addFull(
                alertToggleButton(
                    label = if (t.beepArcPpEnabled) "Pitido FP: ACTIVADO (ON)" else "Pitido FP: DESACTIVADO (OFF)",
                    active = t.beepArcPpEnabled,
                ) {
                    prefs.beepArcPpEnabled = !prefs.beepArcPpEnabled
                    refreshKeepingScroll()
                },
            )
            box.addFull(
                alertToggleButton(
                    label = if (t.beepArcPppEnabled) "Pitido Pico P: ACTIVADO (ON)" else "Pitido Pico P: DESACTIVADO (OFF)",
                    active = t.beepArcPppEnabled,
                ) {
                    prefs.beepArcPppEnabled = !prefs.beepArcPppEnabled
                    refreshKeepingScroll()
                },
            )
            box.addFull(
                toneSelectorButton(
                    label = "Tono Arcos (pulsa para oír): ${t.beepArcTone.label}",
                    active = t.beepArcPpEnabled || t.beepArcPppEnabled,
                ) {
                    val next = nextTone(t.beepArcTone)
                    prefs.beepArcTone = next
                    if (t.beepArcPpEnabled || t.beepArcPppEnabled) playTonePreview(next)
                    refreshKeepingScroll()
                },
            )
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.BALANCE,
            title = "Equilibrio / Balance",
            summary = statusSummary(
                enabled = t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF,
                detail = if (t.balanceMaxImbalancePct == 0) "Off · ${t.beepBalanceTone.label}" else "> ${t.balanceMaxImbalancePct}% · ${t.beepBalanceTone.label}",
            ),
        ) { box ->
            box.addFull(
                thresholdTitle(
                    if (t.balanceMaxImbalancePct == 0) "Equilibrio / Balance: desactivado (0 %)"
                    else "Equilibrio / Balance: aviso si desvía > ${t.balanceMaxImbalancePct} %",
                ),
            )
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnBalanceMaxImbalancePct = (prefs.warnBalanceMaxImbalancePct + 1).coerceAtMost(25); refreshKeepingScroll() },
                    onResetZero = { prefs.warnBalanceMaxImbalancePct = 0; refreshKeepingScroll() },
                ),
            )

            box.addFull(thresholdTitle("Alerta sonora Equilibrio / Balance"))
            box.addFull(
                alertToggleButton(
                    label = if (t.beepBalanceEnabled) "Pitido Balance: ACTIVADO (ON)" else "Pitido Balance: DESACTIVADO (OFF)",
                    active = t.beepBalanceEnabled,
                ) {
                    prefs.beepBalanceEnabled = !prefs.beepBalanceEnabled
                    refreshKeepingScroll()
                },
            )
            box.addFull(
                toneSelectorButton(
                    label = "Tono Balance (pulsa para oír): ${t.beepBalanceTone.label}",
                    active = t.beepBalanceEnabled,
                ) {
                    val next = nextTone(t.beepBalanceTone)
                    prefs.beepBalanceTone = next
                    if (t.beepBalanceEnabled) playTonePreview(next)
                    refreshKeepingScroll()
                },
            )
        }

        addGroupBlock(
            root = root,
            group = AlertGroup.CADENCE,
            title = "Cadencia (rpm)",
            summary = statusSummary(
                enabled = t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF,
                detail = "${t.cadenceMinRpm}–${t.cadenceMaxRpm} rpm · ${t.beepCadenceTone.label}",
            ),
        ) { box ->
            box.addFull(
                thresholdTitle(
                    if (t.cadenceMinRpm == 0) "Cadencia mínima: desactivada"
                    else "Cadencia mínima: aviso < ${t.cadenceMinRpm} rpm",
                ),
            )
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm - 1).coerceAtLeast(0); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMinRpm = (prefs.warnCadenceMinRpm + 1).coerceAtMost(130); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMinRpm = 0; refreshKeepingScroll() },
                ),
            )

            box.addFull(
                thresholdTitle(
                    if (t.cadenceMaxRpm == 0) "Cadencia máxima: desactivada"
                    else "Cadencia máxima: aviso > ${t.cadenceMaxRpm} rpm",
                ),
            )
            box.addFull(
                thresholdControls(
                    onMinus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm - 1).coerceAtLeast(50); refreshKeepingScroll() },
                    onPlus = { prefs.warnCadenceMaxRpm = (prefs.warnCadenceMaxRpm + 1).coerceAtMost(180); refreshKeepingScroll() },
                    onResetZero = { prefs.warnCadenceMaxRpm = 0; refreshKeepingScroll() },
                ),
            )

            box.addFull(thresholdTitle("Alerta sonora Cadencia"))
            box.addFull(
                alertToggleButton(
                    label = if (t.beepCadenceEnabled) "Pitido Cadencia: ACTIVADO (ON)" else "Pitido Cadencia: DESACTIVADO (OFF)",
                    active = t.beepCadenceEnabled,
                ) {
                    prefs.beepCadenceEnabled = !prefs.beepCadenceEnabled
                    refreshKeepingScroll()
                },
            )
            box.addFull(
                toneSelectorButton(
                    label = "Tono Cadencia (pulsa para oír): ${t.beepCadenceTone.label}",
                    active = t.beepCadenceEnabled,
                ) {
                    val next = nextTone(t.beepCadenceTone)
                    prefs.beepCadenceTone = next
                    if (t.beepCadenceEnabled) playTonePreview(next)
                    refreshKeepingScroll()
                },
            )
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun statusSummary(enabled: Boolean, detail: String): String {
        val stateText = if (enabled) "ON" else "OFF"
        return "[$stateText] $detail"
    }

    private fun addGroupBlock(
        root: LinearLayout,
        group: AlertGroup,
        title: String,
        summary: String,
        buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedGroup == group
        val amber = Color.rgb(255, 145, 0)
        val groupCard = cardContainer(accentBorder = isOpen)

        val headerBtn = modernButton(
            text = "${if (isOpen) "▾ " else "▸ "}$title\n$summary",
            selected = isOpen,
            accent = amber,
        ) {
            expandedGroup = if (expandedGroup == group) null else group
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 3
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(56)
            setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
        }
        groupCard.addFull(headerBtn)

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
            accent = if (active) Color.rgb(0, 230, 118) else Color.rgb(255, 145, 0),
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
            accent = Color.rgb(0, 229, 255),
            onClick = onClick,
        ).apply {
            textSize = 13.5f
            maxLines = 2
            gravity = Gravity.CENTER
            minHeight = dpi(50)
            alpha = if (active) 1.0f else 0.65f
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
            accent = Color.rgb(0, 229, 255),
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
}