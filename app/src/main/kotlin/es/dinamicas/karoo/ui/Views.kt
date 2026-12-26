package es.dinamicas.karoo.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.DynamicsHub
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.render.DynamicsPainter
import es.dinamicas.karoo.render.FieldKind
import es.dinamicas.karoo.render.Theme
import kotlin.math.max
import kotlin.math.min

fun Context.dp(v: Float): Float = v * resources.displayMetrics.density
fun Context.dpi(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.isNight(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
fun Context.uiTheme(): Theme = Theme(isNight())
fun Context.bodyTextPx(): Float = 19f * resources.displayMetrics.scaledDensity
fun Context.isSpanishLocale(): Boolean =
    Prefs.wrapContext(this).resources.configuration.locales[0]?.language == "es"

private val accentCyan = Color.rgb(0, 229, 255)
private val accentDayPrimary = Color.rgb(21, 78, 138)
private val accentDaySelected = Color.rgb(15, 118, 110)
private val cardDarkBg = Color.rgb(18, 24, 34)
private val cardLightBg = Color.rgb(232, 237, 244)
private val cardDarkBorder = Color.rgb(42, 58, 82)
private val cardLightBorder = Color.rgb(138, 154, 176)
private val activeChipBg = Color.rgb(10, 54, 72)
private val inactiveChipBg = Color.rgb(26, 34, 48)

private fun Context.nightCheckBoxDrawable(checked: Boolean): Drawable {
    val boxSize = dpi(16)
    val strokeW = max(2, dpi(1))
    val radius = dp(3f)

    val box = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radius
        setSize(boxSize, boxSize)
        if (checked) {
            setColor(accentCyan)
            setStroke(strokeW, Color.WHITE)
        } else {
            setColor(Color.rgb(10, 14, 20))
            setStroke(strokeW, Color.WHITE)
        }
    }

    if (!checked) return box

    val mark = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = max(2f, dp(1.8f))
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            val p = Path().apply {
                moveTo(b.left + w * 0.22f, b.top + h * 0.52f)
                lineTo(b.left + w * 0.43f, b.top + h * 0.74f)
                lineTo(b.left + w * 0.80f, b.top + h * 0.28f)
            }
            canvas.drawPath(p, paint)
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        override fun getIntrinsicWidth(): Int = boxSize
        override fun getIntrinsicHeight(): Int = boxSize
    }

    return LayerDrawable(arrayOf(box, mark)).apply {
        setLayerInset(1, strokeW, strokeW, strokeW, strokeW)
    }
}

fun Context.styledCheckBox(
    label: String,
    initial: Boolean,
    textColor: Int = uiTheme().text,
    onChanged: (Boolean) -> Unit,
): CheckBox = CheckBox(this).apply {
    text = label
    textSize = 14f
    maxLines = 2
    setSingleLine(false)
    ellipsize = null
    setTextColor(textColor)
    gravity = Gravity.CENTER_VERTICAL
    compoundDrawablePadding = dpi(12)
    setPadding(dpi(4), dpi(6), dpi(4), dpi(6))
    isChecked = initial
    if (isNight()) {
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), nightCheckBoxDrawable(checked = true))
            addState(intArrayOf(), nightCheckBoxDrawable(checked = false))
        }
        buttonDrawable = states
        buttonTintList = ColorStateList.valueOf(Color.WHITE)
    } else {
        buttonTintList = ColorStateList.valueOf(accentDayPrimary)
    }
    setOnCheckedChangeListener { _, checked -> onChanged(checked) }
}

fun Context.circleOptionRow(
    label: String,
    selected: Boolean,
    accent: Int = accentCyan,
    textColor: Int = uiTheme().text,
    enabled: Boolean = true,
    onClick: () -> Unit,
): LinearLayout {
    val night = isNight()
    val outerSize = dpi(20)
    val ringStroke = max(2, dpi(2))
    val activeColor = if (night) Color.rgb(0, 230, 118) else accentDaySelected
    val ringColor = if (selected) activeColor else if (night) Color.rgb(165, 180, 200) else Color.rgb(65, 78, 96)

    val circleDrawable = object : Drawable() {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ringStroke.toFloat()
            color = ringColor
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = activeColor
        }

        override fun draw(canvas: Canvas) {
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val rOuter = min(bounds.width(), bounds.height()) * 0.5f - ringStroke * 0.5f
            canvas.drawCircle(cx, cy, max(4f, rOuter), ringPaint)
            if (selected) {
                canvas.drawCircle(cx, cy, max(2.5f, rOuter * 0.48f), dotPaint)
            }
        }

        override fun setAlpha(alpha: Int) {
            ringPaint.alpha = alpha
            dotPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            ringPaint.colorFilter = colorFilter
            dotPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        override fun getIntrinsicWidth(): Int = outerSize
        override fun getIntrinsicHeight(): Int = outerSize
    }

    return LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpi(4), dpi(6), dpi(4), dpi(6))
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.45f

        val indicator = View(this@circleOptionRow).apply {
            background = circleDrawable
            layoutParams = LinearLayout.LayoutParams(outerSize, outerSize).apply {
                rightMargin = dpi(10)
            }
        }

        val tv = TextView(this@circleOptionRow).apply {
            text = label
            textSize = 13.5f
            maxLines = 2
            setSingleLine(false)
            ellipsize = null
            setTextColor(if (selected) activeColor else textColor)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        addView(indicator)
        addView(tv)
        setOnClickListener {
            if (enabled) onClick()
        }
    }
}

fun Context.cardContainer(accentBorder: Boolean = false): LinearLayout {
    val night = isNight()
    val bg = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(10f)
        setColor(if (night) cardDarkBg else cardLightBg)
        setStroke(
            max(1, dpi(1)),
            if (night) {
                if (accentBorder) accentCyan else cardDarkBorder
            } else {
                if (accentBorder) accentDayPrimary else cardLightBorder
            },
        )
    }
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg
        setPadding(dpi(10), dpi(8), dpi(10), dpi(10))
    }
}

fun Context.modernButton(
    text: String,
    selected: Boolean = false,
    accent: Int = accentCyan,
    onClick: () -> Unit,
): Button {
    val night = isNight()
    val dayFill = if (selected) accentDayPrimary else Color.rgb(245, 247, 250)
    val dayStroke = if (selected) accentDayPrimary else Color.rgb(110, 126, 148)
    val bg = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(8f)
        if (night) {
            setColor(if (selected) activeChipBg else inactiveChipBg)
            setStroke(
                if (selected) max(2, dpi(2)) else max(1, dpi(1)),
                if (selected) accent else cardDarkBorder,
            )
        } else {
            setColor(dayFill)
            setStroke(if (selected) max(2, dpi(2)) else max(1, dpi(1)), dayStroke)
        }
    }
    return Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        background = bg
        setTextColor(
            when {
                night && selected -> Color.WHITE
                night -> uiTheme().text
                selected -> Color.WHITE
                else -> Color.rgb(15, 23, 36)
            },
        )
        setPadding(dpi(10), dpi(8), dpi(10), dpi(8))
        setOnClickListener { onClick() }
    }
}

fun Context.vertical(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setBackgroundColor(uiTheme().background)
    setPadding(dpi(12), dpi(8), dpi(12), dpi(14))
}

fun Context.titleText(text: String): TextView = TextView(this).apply {
    val night = isNight()
    this.text = text
    textSize = 23f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(if (night) Color.WHITE else Color.rgb(12, 18, 28))
    setPadding(0, dpi(6), 0, dpi(4))
}

fun Context.sectionText(text: String): TextView = TextView(this).apply {
    val night = isNight()
    this.text = text
    textSize = 16f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(if (night) accentCyan else accentDayPrimary)
    setPadding(0, dpi(4), 0, dpi(6))
}

fun Context.bodyText(text: String, quiet: Boolean = false): TextView = TextView(this).apply {
    this.text = text
    textSize = 14.5f
    val t = uiTheme()
    setTextColor(if (quiet) t.quiet else t.text)
    setPadding(0, dpi(2), 0, dpi(2))
}

fun Context.actionButton(text: String, onClick: () -> Unit): Button =
    modernButton(text = text, selected = false, accent = accentCyan, onClick = onClick)

fun LinearLayout.addFull(v: View, heightPx: Int = ViewGroup.LayoutParams.WRAP_CONTENT) {
    addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx))
}

fun LinearLayout.addCard(card: LinearLayout, bottomMarginDp: Int = 10) {
    addView(
        card,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = context.dpi(bottomMarginDp)
        },
    )
}

/** Arcos de fase de potencia (izquierda y derecha). */
class CranksView(context: Context) : View(context) {
    var data: Snapshot? = null
        set(v) { field = v; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val es = context.isSpanishLocale()
        DynamicsPainter.drawCrankPair(
            c = canvas,
            rect = RectF(0f, 0f, width.toFloat(), height.toFloat()),
            ppLeft = d.ppLeft,
            pppLeft = d.pppLeft,
            ppRight = d.ppRight,
            pppRight = d.pppRight,
            theme = context.uiTheme(),
            textPx = context.bodyTextPx(),
            leftLabel = if (es) "I" else "L",
            rightLabel = if (es) "D" else "R",
        )
    }
}

/** Pedales con el PCO medio y su distribución. */
class PedalsView(context: Context) : View(context) {
    var left: Double? = null
    var right: Double? = null

    override fun onDraw(canvas: Canvas) {
        DynamicsPainter.drawPedalPair(
            canvas,
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            left,
            right,
            context.uiTheme(),
            context.bodyTextPx(),
        )
    }
}

/** Vista en vivo para prueba y diagnóstico. */
class LiveFieldView(context: Context) : View(context) {
    var state: LiveState = LiveState()
        set(v) { field = v; invalidate() }

    private val diagPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val prefs = Prefs(context)

    override fun onDraw(canvas: Canvas) {
        val t = context.uiTheme()
        val es = context.isSpanishLocale()
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(t.background)

        val headerH = context.dp(36f)
        if (h > headerH + context.dp(40f)) {
            bgPaint.color = t.surface
            canvas.drawRect(0f, 0f, w, headerH, bgPaint)
            bgPaint.color = t.grid
            canvas.drawLine(0f, headerH, w, headerH, bgPaint)

            val stLabel = when (state.status) {
                AntLinkStatus.STARTING -> if (es) "ANT: iniciando" else "ANT: starting"
                AntLinkStatus.SEARCHING -> if (es) "ANT: buscando medidor" else "ANT: searching meter"
                AntLinkStatus.TRACKING -> if (es) "ANT: enganchado" else "ANT: locked"
                AntLinkStatus.NO_CHANNEL -> if (es) "ANT: sin canales libres" else "ANT: no free channels"
                AntLinkStatus.NO_ANT_SERVICE -> if (es) "ANT: sin servicio ANT+" else "ANT: no ANT+ service"
                AntLinkStatus.STOPPED -> if (es) "ANT: parado" else "ANT: stopped"
            }
            val n = state.now
            val dynTag = if (n.hasDynamics) (if (es) "SI" else "YES") else "NO"
            val info1 = "$stLabel · ${n.powerW ?: "—"} W · ${n.cadenceRpm ?: "—"} rpm · ${if (es) "din" else "dyn"}:$dynTag"
            val info2 = DynamicsHub.pageCountsSummary()
            diagPaint.textSize = context.dp(11f)
            diagPaint.color = t.quiet
            canvas.drawText(info1, context.dp(8f), context.dp(14f), diagPaint)
            canvas.drawText(info2, context.dp(8f), context.dp(28f), diagPaint)

            canvas.save()
            canvas.translate(0f, headerH)
            DynamicsPainter.drawFieldContent(
                canvas,
                FieldKind.PHASE,
                state,
                w,
                h - headerH,
                context.bodyTextPx(),
                t,
                prefs.phaseDisplayConfig(),
                prefs.warningThresholds(),
                spanish = es,
            )
            canvas.restore()
        } else {
            DynamicsPainter.drawFieldContent(
                canvas,
                FieldKind.PHASE,
                state,
                w,
                h,
                context.bodyTextPx(),
                t,
                prefs.phaseDisplayConfig(),
                prefs.warningThresholds(),
                spanish = es,
            )
        }
    }
}

/** Barra de reparto sentado / de pie. */
class SplitBarView(context: Context) : View(context) {
    var seatedS = 0
    var standingS = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val t = context.uiTheme()
        val total = seatedS + standingS
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        p.color = t.grid
        canvas.drawRoundRect(r, height / 4f, height / 4f, p)
        if (total == 0) return
        val split = width * seatedS.toFloat() / total
        p.color = t.seated
        canvas.drawRect(0f, 0f, split, height.toFloat(), p)
        p.color = t.standing
        canvas.drawRect(split, 0f, width.toFloat(), height.toFloat(), p)
    }
}

/** Gráfica temporal sencilla. */
class TimeSeriesView(context: Context) : View(context) {
    data class Series(val name: String, val values: FloatArray, val color: Int)

    var title: String = ""
    var unit: String = ""
    var series: List<Series> = emptyList()
    var yMin: Float? = null
    var yMax: Float? = null
    var positions: Array<RiderPosition?>? = null
    var durationS: Int = 0

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint()

    override fun onDraw(canvas: Canvas) {
        val t = context.uiTheme()
        val es = context.isSpanishLocale()
        val px = context.bodyTextPx()
        text.textSize = px * 0.7f
        text.color = t.text
        text.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(title, 0f, text.textSize, text)

        var lx = text.measureText(title) + px * 0.8f
        text.typeface = Typeface.DEFAULT
        for (s in series) {
            val wName = text.measureText(s.name)
            if (lx + wName <= width) {
                text.color = s.color
                canvas.drawText(s.name, lx, text.textSize, text)
            }
            lx += wName + px * 0.6f
        }

        val top = text.textSize * 1.6f
        val stripH = if (positions != null) context.dp(8f) else 0f
        val bottom = height - text.textSize * 1.4f - stripH
        val right = width.toFloat() - 4f
        if (bottom <= top) return

        val all = series.flatMap { s -> s.values.filter { !it.isNaN() } }
        if (all.isEmpty() && positions == null) {
            text.color = t.quiet
            canvas.drawText(if (es) "Sin datos" else "No data", 0f, (top + bottom) / 2f, text)
            return
        }

        var lo = yMin ?: (all.minOrNull() ?: 0f)
        var hi = yMax ?: (all.maxOrNull() ?: 1f)
        if (hi - lo < 1e-3f) { lo -= 1f; hi += 1f }
        val pad = (hi - lo) * 0.08f
        if (yMin == null) lo -= pad
        if (yMax == null) hi += pad

        val sampleLabel = "${lo.toInt()}$unit"
        val sampleLabelHi = "${hi.toInt()}$unit"
        val maxLabelW = max(text.measureText(sampleLabel), text.measureText(sampleLabelHi))
        val left = max(px * 2.2f, maxLabelW + context.dp(6f))
        if (right <= left + 10f) return

        fun y(v: Float) = bottom - (v - lo) / (hi - lo) * (bottom - top)

        fill.color = t.grid
        text.color = t.quiet
        text.textAlign = Paint.Align.RIGHT
        for (k in 0..2) {
            val v = lo + (hi - lo) * k / 2f
            val yy = y(v)
            canvas.drawLine(left, yy, right, yy, fill)
            canvas.drawText("${v.toInt()}$unit", left - context.dp(4f), yy + text.textSize * 0.35f, text)
        }
        text.textAlign = Paint.Align.LEFT

        for (s in series) {
            val n = s.values.size
            if (n < 2) continue
            line.color = s.color
            val path = Path()
            var started = false
            for (i in 0 until n) {
                val v = s.values[i]
                if (v.isNaN()) { started = false; continue }
                val x = left + (right - left) * i / (n - 1)
                if (!started) { path.moveTo(x, y(v)); started = true } else path.lineTo(x, y(v))
            }
            canvas.drawPath(path, line)
        }

        positions?.let { pos ->
            val n = pos.size
            if (n > 0) {
                val sy = bottom + 2f
                for (i in 0 until n) {
                    val p = pos[i] ?: continue
                    fill.color = if (p.isStanding) t.standing else t.seated
                    val x0 = left + (right - left) * i / n
                    val x1 = left + (right - left) * (i + 1) / n
                    canvas.drawRect(x0, sy, max(x1, x0 + 1f), sy + stripH, fill)
                }
            }
        }

        text.color = t.quiet
        canvas.drawText("0:00", left, height - 4f, text)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(DynamicsPainter.duration(durationS), right, height - 4f, text)
        text.textAlign = Paint.Align.LEFT
        fill.color = Color.TRANSPARENT
    }

    companion object {
        fun downsample(values: List<Float>, buckets: Int): FloatArray {
            if (values.isEmpty()) return FloatArray(0)
            val n = min(buckets, values.size)
            return FloatArray(n) { b ->
                val from = values.size * b / n
                val to = max(from + 1, values.size * (b + 1) / n)
                var sum = 0f
                var cnt = 0
                for (i in from until to) {
                    val v = values[i]
                    if (!v.isNaN()) { sum += v; cnt++ }
                }
                if (cnt == 0) Float.NaN else sum / cnt
            }
        }
    }
}