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
import android.text.SpannableString
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import es.dinamicas.karoo.data.BottomStripMetric
import es.dinamicas.karoo.data.PhaseDisplayConfig
import es.dinamicas.karoo.data.Prefs
import kotlin.math.max
import kotlin.math.min

private enum class PhaseSection {
    PREVIEW,
    ROTATION_MODE,
    CRANKS,
    STRIP_METRICS,
    PAGES,
}

/** Configuración de Ciclo Dinámico y bloque rotatorio de Datos Dinámicos. */
class PhaseFieldsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var scrollView: ScrollView
    private var expandedSection: PhaseSection? = PhaseSection.PREVIEW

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

    private fun activeBlockBg(accent: Int): Int {
        val night = isNight()
        if (!night) {
            return if (accent == Color.rgb(255, 145, 0)) {
                Color.rgb(255, 236, 210)
            } else {
                Color.rgb(212, 244, 255)
            }
        }
        return if (accent == Color.rgb(255, 145, 0)) {
            Color.rgb(58, 33, 8)
        } else {
            Color.rgb(10, 40, 60)
        }
    }

    private fun rebuildUi(savedScrollY: Int) {
        val root = vertical()
        val night = isNight()
        val labelColor = uiTheme().text
        val cyan = Color.rgb(0, 229, 255)
        val amber = Color.rgb(255, 145, 0)
        val green = Color.rgb(0, 230, 118)
        val cfg = prefs.phaseDisplayConfig()

        val topCard = cardContainer(accentBorder = true).apply {
            addFull(titleText("CICLO DINÁMICO"))
            addFull(
                bodyText(
                    "Diales fijos I / D · Hasta ${BottomStripMetric.MAX_STRIP_METRICS} campos (3 arriba / 3 abajo) · Alerta FC ${cfg.hrMaxBpm} ppm",
                    quiet = true,
                ).apply { setPadding(0, dpi(2), 0, dpi(2)) },
            )
        }
        root.addCard(topCard)

        addSectionBlock(
            root = root,
            section = PhaseSection.PREVIEW,
            title = "Vista previa de pantalla",
            summary = if (prefs.pageAutoLoop) "Auto-loop (${prefs.autoLoopSeconds}s)" else "Rotación por toque",
            accent = cyan,
            hasActiveOption = false,
        ) { box ->
            box.addFull(
                LayoutPreviewView(this, cfg),
                heightPx = dpi(220),
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.ROTATION_MODE,
            title = "Avance de páginas (Datos Dinámicos)",
            summary = if (prefs.pageAutoLoop) "Auto-loop ${prefs.autoLoopSeconds}s" else "Toque",
            accent = green,
            hasActiveOption = true,
        ) { box ->
            box.addFull(
                optionBlock(
                    label = "Rotación por toque (por defecto)",
                    help = "Avanza de página al pulsar Datos Dinámicos; si marcas Auto-loop, este modo se desmarca.",
                    initial = prefs.pageTapRotation && !prefs.pageAutoLoop,
                    textColor = labelColor,
                    onChanged = { checked ->
                        if (checked) {
                            prefs.pageAutoLoop = false
                            prefs.pageTapRotation = true
                            refreshKeepingScroll()
                        } else if (!prefs.pageAutoLoop) {
                            prefs.pageTapRotation = true
                            refreshKeepingScroll()
                        }
                    },
                ),
            )
            box.addFull(
                optionBlock(
                    label = "Auto-loop (exclusivo)",
                    help = "Rota las páginas automáticamente cada X segundos y desmarca el modo por toque.",
                    initial = prefs.pageAutoLoop,
                    textColor = labelColor,
                    onChanged = { checked ->
                        prefs.pageAutoLoop = checked
                        prefs.pageTapRotation = !checked
                        refreshKeepingScroll()
                    },
                ),
            )
            if (prefs.pageAutoLoop) {
                box.addFull(autoLoopStepper())
            }
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.CRANKS,
            title = "Diales circulares 360°",
            summary = "FP y Pico 360° · Bielas I / D",
            accent = cyan,
            hasActiveOption = true,
        ) { box ->
            box.addFull(
                bodyText(
                    "Los diales muestran siempre I (izquierda) y D (derecha) con FP (arco exterior) y Pico de potencia (arco interior).",
                    quiet = true,
                ),
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.STRIP_METRICS,
            title = "Campos nativos (2 filas de 3) y alerta FC",
            summary = "${cfg.bottomStripMetrics.size}/${BottomStripMetric.MAX_STRIP_METRICS} · ${cfg.bottomStripMetrics.joinToString(" ") { it.tag }}",
            accent = amber,
            hasActiveOption = true,
        ) { box ->
            val selected = prefs.bottomStripMetrics
            box.addFull(
                bodyText(
                    "Selecciona hasta ${BottomStripMetric.MAX_STRIP_METRICS} campos: los 3 primeros van arriba de los diales y los 3 siguientes debajo.",
                    quiet = true,
                ),
            )
            BottomStripMetric.entries.forEach { metric ->
                val isChecked = selected.contains(metric)
                val slotHint = when (val idx = selected.indexOf(metric)) {
                    in 0..2 -> " · Fila superior (${idx + 1}/3)"
                    in 3..5 -> " · Fila inferior (${idx - 2}/3)"
                    else -> ""
                }
                box.addFull(
                    optionBlock(
                        label = "${metric.tag} — ${metric.label}$slotHint",
                        help = null,
                        initial = isChecked,
                        textColor = labelColor,
                        onChanged = {
                            prefs.toggleBottomStripMetric(metric)
                            refreshKeepingScroll()
                        },
                    ),
                )
            }

            box.addFull(subSectionText("Alerta de frecuencia cardíaca (FC)", night, labelColor))
            box.addFull(
                optionBlock(
                    label = "Sombrear caja FC en rojo al superar umbral",
                    help = "Resalta en rojo la caja de FC cuando supere el límite indicado.",
                    initial = prefs.hrAlertEnabled,
                    textColor = labelColor,
                    onChanged = {
                        prefs.hrAlertEnabled = it
                        refreshKeepingScroll()
                    },
                ),
            )
            box.addFull(
                stepperCard(
                    title = "Umbral máximo FC: ${prefs.hrMaxBpm} ppm",
                    subtitle = "Rango 80–230 ppm",
                    onMinus = {
                        prefs.hrMaxBpm = (prefs.hrMaxBpm - 1).coerceIn(80, 230)
                        refreshKeepingScroll()
                    },
                    onPlus = {
                        prefs.hrMaxBpm = (prefs.hrMaxBpm + 1).coerceIn(80, 230)
                        refreshKeepingScroll()
                    },
                ),
            )
        }

        addSectionBlock(
            root = root,
            section = PhaseSection.PAGES,
            title = "Páginas en rotación (Datos Dinámicos)",
            summary = pagesSummary(),
            accent = cyan,
            hasActiveOption = true,
        ) { box ->
            box.addFull(subSectionText("Fase de potencia (FP)", night, labelColor))
            box.addFull(optionBlock("Rango angular FP instantánea", null, prefs.showNowPpRange, labelColor) { prefs.showNowPpRange = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Media FP", null, prefs.showAvgPp, labelColor) { prefs.showAvgPp = it; refreshKeepingScroll() })

            box.addFull(subSectionText("Pico de potencia (PPP)", night, labelColor))
            box.addFull(optionBlock("Rango angular Pico P instantáneo", null, prefs.showNowPppRange, labelColor) { prefs.showNowPppRange = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Media Pico P", null, prefs.showAvgPpp, labelColor) { prefs.showAvgPpp = it; refreshKeepingScroll() })

            box.addFull(subSectionText("Otras páginas", night, labelColor))
            box.addFull(optionBlock("Página Balance IZQ / DER", null, prefs.showBalanceCadencePage, labelColor) { prefs.showBalanceCadencePage = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Página PCO (mm)", null, prefs.showPcoPage, labelColor) { prefs.showPcoPage = it; refreshKeepingScroll() })
            box.addFull(optionBlock("Página Posición (sentado / de pie)", null, prefs.showPositionPage, labelColor) { prefs.showPositionPage = it; refreshKeepingScroll() })
        }

        scrollView.removeAllViews()
        scrollView.setBackgroundColor(uiTheme().background)
        scrollView.addView(root)
        if (savedScrollY > 0) {
            scrollView.post { scrollView.scrollTo(0, savedScrollY) }
        }
    }

    private fun pagesSummary(): String {
        val active = listOfNotNull(
            if (prefs.showNowPpRange || prefs.showAvgPp) "FP" else null,
            if (prefs.showNowPppRange || prefs.showAvgPpp) "Pico" else null,
            if (prefs.showBalanceCadencePage) "Balance" else null,
            if (prefs.showPcoPage) "PCO" else null,
            if (prefs.showPositionPage) "Posición" else null,
        )
        return if (active.isEmpty()) "FP" else active.joinToString(" · ")
    }

    private fun autoLoopStepper(): LinearLayout = stepperCard(
        title = "Intervalo auto-loop: ${prefs.autoLoopSeconds} s",
        subtitle = "Rango 2–60 s",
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
        root: LinearLayout, section: PhaseSection, title: String, summary: String,
        accent: Int, hasActiveOption: Boolean, buildContent: (LinearLayout) -> Unit,
    ) {
        val isOpen = expandedSection == section
        val secCard = cardContainer(accentBorder = isOpen).apply {
            if (isOpen) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10f)
                    setColor(activeBlockBg(accent))
                    setStroke(max(2, dpi(2)), accent)
                }
            }
        }

        val headerBtn = modernButton(
            text = "$title\n$summary",
            selected = isOpen || hasActiveOption,
            accent = if (hasActiveOption && !isOpen) Color.rgb(0, 230, 118) else accent,
        ) {
            expandedSection = if (expandedSection == section) null else section
            refreshKeepingScroll()
        }.apply {
            textSize = 14f
            maxLines = 2
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dpi(54)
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

    private fun stepperCard(
        title: String, subtitle: String, onMinus: () -> Unit, onPlus: () -> Unit,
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

            addView(bodyText(title).apply { typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER })
            addView(bodyText(subtitle, quiet = true).apply { textSize = 12.5f; gravity = Gravity.CENTER; setPadding(0, 0, 0, dpi(6)) })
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
        label: String, help: String?, initial: Boolean, textColor: Int, onChanged: (Boolean) -> Unit,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dpi(4), 0, dpi(4))
        val cb = styledCheckBox(
            label = label,
            initial = initial,
            textColor = if (initial) Color.rgb(0, 230, 118) else textColor,
            onChanged = onChanged,
        )
        addView(cb)
        if (!help.isNullOrBlank()) {
            addView(
                bodyText(help, quiet = true).apply {
                    textSize = 13f
                    setPadding(dpi(30), dpi(1), 0, dpi(2))
                },
            )
        }
    }

    private inner class LayoutPreviewView(
        context: Context, private val config: PhaseDisplayConfig,
    ) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 12f || h <= 12f) return
            val t = uiTheme()

            rect.set(0f, 0f, w, h)
            fill.color = t.background
            canvas.drawRoundRect(rect, dp(8f), dp(8f), fill)

            val headerH = dp(20f)
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = dp(11.5f)
            text.color = t.phase
            text.textAlign = Paint.Align.LEFT
            canvas.drawText("CICLO DINÁMICO", dp(8f), dp(14f), text)

            val contentTop = headerH + dp(4f)
            val contentBot = h - dp(6f)
            val r = min(w * 0.20f, (contentBot - contentTop) * 0.28f)
            val cy = (contentTop + contentBot) * 0.5f
            val cxL = w * 0.27f
            val cxR = w * 0.73f

            stroke.strokeWidth = dp(3.5f)
            stroke.color = t.phase
            canvas.drawCircle(cxL, cy, r, stroke)
            canvas.drawCircle(cxR, cy, r, stroke)

            stroke.strokeWidth = dp(2.5f)
            stroke.color = t.peak
            rect.set(cxL - r * 0.74f, cy - r * 0.74f, cxL + r * 0.74f, cy + r * 0.74f)
            canvas.drawArc(rect, -90f, 110f, false, stroke)
            rect.set(cxR - r * 0.74f, cy - r * 0.74f, cxR + r * 0.74f, cy + r * 0.74f)
            canvas.drawArc(rect, -90f, 110f, false, stroke)

            text.textAlign = Paint.Align.CENTER
            text.color = t.text
            text.textSize = max(dp(11f), r * 0.55f)
            canvas.drawText("I", cxL, cy + text.textSize * 0.35f, text)
            canvas.drawText("D", cxR, cy + text.textSize * 0.35f, text)

            text.textSize = dp(10.5f)
            text.color = t.quiet
            val stripSummary = config.bottomStripMetrics.joinToString(" · ") { it.tag }
            canvas.drawText(stripSummary, w * 0.5f, contentBot, text)
        }
    }

    companion object {
        const val EXTRA_LAYOUT_4L = "extra_layout_4l"
    }
}