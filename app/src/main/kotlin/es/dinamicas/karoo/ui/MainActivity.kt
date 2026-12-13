package es.dinamicas.karoo.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.UnderlineSpan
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
fun Context.bodyTextPx(): Float = 18f * resources.displayMetrics.scaledDensity

private val accentCyan = Color.rgb(0, 229, 255)
private val accentAmber = Color.rgb(255, 145, 0)
private val cardDarkBg = Color.rgb(18, 24, 34)
private val cardLightBg = Color.rgb(236, 240, 246)
private val cardDarkBorder = Color.rgb(42, 58, 82)
private val cardLightBorder = Color.rgb(176, 188, 204)
private val activeChipBg = Color.rgb(10, 54, 72)
private val inactiveChipBg = Color.rgb(26, 34, 48)

private fun underlined(text: String, night: Boolean): CharSequence {
    if (!night) return text
    return SpannableString(text).apply {
        setSpan(UnderlineSpan(), 0, length, 0)
    }
}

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

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT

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
    textSize = 14.5f
    maxLines = 1
    setSingleLine(true)
    ellipsize = TextUtils.TruncateAt.END
    setTextColor(textColor)
    gravity = Gravity.CENTER_VERTICAL
    compoundDrawablePadding = dpi(14)
    setPadding(dpi(4), dpi(6), dpi(4), dpi(6))
    isChecked = initial
    if (isNight()) {
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), nightCheckBoxDrawable(checked = true))
            addState(intArrayOf(), nightCheckBoxDrawable(checked = false))
        }
        buttonDrawable = states
        buttonTintList = ColorStateList.valueOf(Color.WHITE)
    }
    setOnCheckedChangeListener { _, checked -> onChanged(checked) }
}

fun Context.cardContainer(
    accentBorder: Boolean = false,
): LinearLayout {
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
                if (accentBorder) uiTheme().phase else cardLightBorder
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
            setColor(if (selected) accent else cardLightBg)
            setStroke(max(1, dpi(1)), if (selected) accent else cardLightBorder)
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
                else -> uiTheme().text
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
    this.text = underlined(text, night)
    textSize = 23f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(if (night) Color.WHITE else uiTheme().text)
    setPadding(0, dpi(6), 0, dpi(4))
}

fun Context.sectionText(text: String): TextView = TextView(this).apply {
    val night = isNight()
    this.text = underlined(text, night)
    textSize = 16f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(if (night) accentCyan else uiTheme().phase)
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
        DynamicsPainter.drawCrankPair(canvas, RectF(0f, 0f, width.toFloat(), height.toFloat()), d, context.uiTheme(), context.bodyTextPx())
    }
}

/** Pedales con el PCO medio y su distribución. */
class PedalsView(context: Context) : View(context) {
    var left: Double? = null
    var right: Double? = null
    var histLeft: IntArray? = null
    var histRight: IntArray? = null

    override fun onDraw(canvas: Canvas) {
        DynamicsPainter.drawPedalPair(
            canvas, RectF(0f, 0f, width.toFloat(), height.toFloat()), left, right,
            context.uiTheme(), context.bodyTextPx(), histLeft, histRight,
        )
    }
}

/** El campo completo en vivo, para probar los pedales sin empezar una actividad. */
class LiveFieldView(context: Context) : View(context) {
    var state: LiveState = LiveState()
        set(v) { field = v; invalidate() }

    private val diagPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val t = context.uiTheme()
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
                AntLinkStatus.STARTING -> "ANT: iniciando"
                AntLinkStatus.SEARCHING -> "ANT: buscando medidor"
                AntLinkStatus.TRACKING -> "ANT: enganchado"
                AntLinkStatus.NO_CHANNEL -> "ANT: sin canales libres"
                AntLinkStatus.NO_ANT_SERVICE -> "ANT: sin servicio ANT+"
                AntLinkStatus.STOPPED -> "ANT: parado"
            }
            val n = state.now
            val info1 = "$stLabel · ${n.powerW ?: "—"} W · ${n.cadenceRpm ?: "—"} rpm · din:${if (n.hasDynamics) "SI" else "NO"}"
            val info2 = DynamicsHub.pageCountsSummary()
            diagPaint.textSize = context.dp(11f)
            diagPaint.color = t.quiet
            canvas.drawText(info1, context.dp(8f), context.dp(14f), diagPaint)
            canvas.drawText(info2, context.dp(8f), context.dp(28f), diagPaint)

            canvas.save()
            canvas.translate(0f, headerH)
            DynamicsPainter.drawFieldContent(canvas, FieldKind.FULL, state, w, h - headerH, context.bodyTextPx(), t)
            canvas.restore()
        } else {
            DynamicsPainter.drawFieldContent(canvas, FieldKind.FULL, state, w, h, context.bodyTextPx(), t)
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

/**
 * Gráfica temporal sencilla: varias series con huecos (NaN), eje Y automático o fijo y, opcionalmente,
 * una franja inferior con la posición (sentado / de pie).
 */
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
            canvas.drawText("Sin datos", 0f, (top + bottom) / 2f, text)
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

fun Context.centered(text: String): TextView = bodyText(text, quiet = true).apply { gravity = Gravity.CENTER }
```[cite: 1, 18]

---

### Archivo 2: `Prefs.kt`

```kotlin
package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences

/** Modos principales del interior de los círculos en Ciclo Dinámico (mutuamente excluyentes). */
enum class CrankCenterMode {
    LEFT_RIGHT, // Muestra "I" y "D" si está activado
    POWER,      // 1) Inst. en ambos | 2) Inst. (izq) + Media (der) | 3) Inst. (izq) + NP (der)
    BALANCE,    // Equilibrio / balance entre pierna izquierda y derecha (% o W)
    PCO,        // PCO instantáneo (mm) por pierna con aviso en rojo independiente
    CADENCE,    // Cadencia instantánea (izq) + Cadencia media (der) en rpm
}

/** Submodos de Potencia en el orden acordado. */
enum class PowerDialMode {
    INSTANT_BOTH,       // 1. Potencia instantánea en ambos círculos (cada uno con su zona Karoo)
    INSTANT_AVG,        // 2. Potencia instantánea (izq) + Potencia media (der)
    INSTANT_NORMALIZED, // 3. Potencia instantánea (izq) + Normalizada (der)
}

/** Submodos de Equilibrio / Balance. */
enum class BalanceDisplayMode {
    PERCENT, // Porcentaje (%) por pierna
    WATTS,   // Potencia (W) desarrollada por cada pierna
}

/** Modo de visualización de velocidad en la cabecera de Ciclo Dinámico. */
enum class HeaderSpeedMode(val label: String) {
    SPEED_ONLY("Velocidad"),
    AVG_SPEED_ONLY("Velocidad media"),
    AUTO_LOOP("Auto-loop (Vel / Media)"),
}

/** Perfiles diferenciados de pitido para distinguir cada tipo de alerta sin mirar la pantalla. */
enum class AlertToneProfile(val label: String) {
    OFF("Sin pitido"),
    TONE_A("Tono 1 · Doble corto"),
    TONE_B("Tono 2 · Ascendente"),
    TONE_C("Tono 3 · Pulso grave"),
    TONE_D("Tono 4 · Alerta aguda"),
}

/** Configuración granular del campo Ciclo Dinámico / Fase de Potencia. */
data class PhaseDisplayConfig(
    val showCranks: Boolean = true,
    val showLeftRightLabels: Boolean = true,
    val crankCenterMode: CrankCenterMode = CrankCenterMode.LEFT_RIGHT,
    val powerDialMode: PowerDialMode = PowerDialMode.INSTANT_BOTH,
    val balanceDisplayMode: BalanceDisplayMode = BalanceDisplayMode.PERCENT,
    val powerAutoLoop: Boolean = false,
    val balanceAutoLoop: Boolean = false,
    val autoLoopSeconds: Int = DEFAULT_AUTO_LOOP_SECONDS,
    val headerSpeedMode: HeaderSpeedMode = HeaderSpeedMode.AUTO_LOOP,
    val headerSpeedCycleSeconds: Int = DEFAULT_HEADER_SPEED_CYCLE_SECONDS,
    val headerSpeedAvgSeconds: Int = DEFAULT_HEADER_SPEED_AVG_SECONDS,
    val ftpWatts: Int = DEFAULT_FTP_WATTS,
    val showNowPp: Boolean = true,
    val showNowPpRange: Boolean = true,
    val showNowPpp: Boolean = true,
    val showNowPppRange: Boolean = true,
    val showAvgPp: Boolean = true,
    val showAvgPpRange: Boolean = true,
    val showAvgPpp: Boolean = true,
    val showAvgPppRange: Boolean = true,
) {
    val hasAnyNowText: Boolean get() = showNowPp || showNowPpp
    val hasAnyAvgText: Boolean get() = showAvgPp || showAvgPpp

    companion object {
        const val DEFAULT_FTP_WATTS = 278
        const val DEFAULT_AUTO_LOOP_SECONDS = 5
        const val DEFAULT_HEADER_SPEED_CYCLE_SECONDS = 60
        const val DEFAULT_HEADER_SPEED_AVG_SECONDS = 8
    }
}

/**
 * Umbrales de aviso y configuración de pitidos diferenciados:
 * - PCO por pierna (mm): |PCO| > límite.
 * - Arcos FP y Pico (tolerancia % sobre rangos estándar).
 * - Equilibrio / balance entre piernas (% de desviación respecto al 50/50 o diferencia).
 * - Cadencia inapropiada (rango rpm mínimo y máximo).
 */
data class WarningThresholds(
    val pcoLeftMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val pcoRightMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val ppLeftTolerancePct: Int = DEFAULT_PP_TOLERANCE_PCT,
    val ppRightTolerancePct: Int = DEFAULT_PP_TOLERANCE_PCT,
    val pppLeftTolerancePct: Int = DEFAULT_PPP_TOLERANCE_PCT,
    val pppRightTolerancePct: Int = DEFAULT_PPP_TOLERANCE_PCT,
    val balanceMaxImbalancePct: Int = DEFAULT_BALANCE_MAX_IMBALANCE_PCT,
    val cadenceMinRpm: Int = DEFAULT_CADENCE_MIN_RPM,
    val cadenceMaxRpm: Int = DEFAULT_CADENCE_MAX_RPM,
    val beepPcoEnabled: Boolean = true,
    val beepPcoTone: AlertToneProfile = AlertToneProfile.TONE_A,
    val beepArcPpEnabled: Boolean = true,
    val beepArcPppEnabled: Boolean = true,
    val beepArcTone: AlertToneProfile = AlertToneProfile.TONE_B,
    val beepBalanceEnabled: Boolean = true,
    val beepBalanceTone: AlertToneProfile = AlertToneProfile.TONE_C,
    val beepCadenceEnabled: Boolean = true,
    val beepCadenceTone: AlertToneProfile = AlertToneProfile.TONE_D,
) {
    companion object {
        const val DEFAULT_PCO_MAX_MM = 5
        const val STANDARD_PP_CENTER_DEG = 190.0
        const val STANDARD_PP_MIN_DEG = 170.0
        const val STANDARD_PP_MAX_DEG = 210.0
        const val DEFAULT_PP_TOLERANCE_PCT = 15

        const val STANDARD_PPP_CENTER_DEG = 65.0
        const val STANDARD_PPP_MIN_DEG = 45.0
        const val STANDARD_PPP_MAX_DEG = 85.0
        const val DEFAULT_PPP_TOLERANCE_PCT = 25

        const val DEFAULT_BALANCE_MAX_IMBALANCE_PCT = 4
        const val DEFAULT_CADENCE_MIN_RPM = 75
        const val DEFAULT_CADENCE_MAX_RPM = 105
    }
}

/** Ajustes de KAROO BIOMECH (variante v2 independiente). */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("dinamicas_v2", Context.MODE_PRIVATE)

    var deviceNumber: Int
        get() = sp.getInt(KEY_DEVICE, 0)
        set(v) = sp.edit().putInt(KEY_DEVICE, v).apply()

    var deviceAutoLearned: Boolean
        get() = sp.getBoolean(KEY_AUTO, false)
        set(v) = sp.edit().putBoolean(KEY_AUTO, v).apply()

    var currentRideId: Long
        get() = sp.getLong(KEY_CURRENT, 0L)
        set(v) = sp.edit().putLong(KEY_CURRENT, v).apply()

    var showCranks: Boolean
        get() = sp.getBoolean(KEY_SHOW_CRANKS, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_CRANKS, v).apply()

    var showLeftRightLabels: Boolean
        get() = sp.getBoolean(KEY_SHOW_LR_LABELS, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_LR_LABELS, v).apply()

    var crankCenterMode: CrankCenterMode
        get() {
            val raw = sp.getString(KEY_CRANK_CENTER_MODE, CrankCenterMode.LEFT_RIGHT.name)
            return runCatching { CrankCenterMode.valueOf(raw ?: CrankCenterMode.LEFT_RIGHT.name) }
                .getOrDefault(CrankCenterMode.LEFT_RIGHT)
        }
        set(v) = sp.edit().putString(KEY_CRANK_CENTER_MODE, v.name).apply()

    var powerDialMode: PowerDialMode
        get() {
            val raw = sp.getString(KEY_POWER_DIAL_MODE, PowerDialMode.INSTANT_BOTH.name)
            return runCatching { PowerDialMode.valueOf(raw ?: PowerDialMode.INSTANT_BOTH.name) }
                .getOrDefault(PowerDialMode.INSTANT_BOTH)
        }
        set(v) = sp.edit().putString(KEY_POWER_DIAL_MODE, v.name).apply()

    var balanceDisplayMode: BalanceDisplayMode
        get() {
            val raw = sp.getString(KEY_BALANCE_DISPLAY_MODE, BalanceDisplayMode.PERCENT.name)
            return runCatching { BalanceDisplayMode.valueOf(raw ?: BalanceDisplayMode.PERCENT.name) }
                .getOrDefault(BalanceDisplayMode.PERCENT)
        }
        set(v) = sp.edit().putString(KEY_BALANCE_DISPLAY_MODE, v.name).apply()

    var powerAutoLoop: Boolean
        get() = sp.getBoolean(KEY_POWER_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_POWER_AUTO_LOOP, v).apply()

    var balanceAutoLoop: Boolean
        get() = sp.getBoolean(KEY_BALANCE_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_BALANCE_AUTO_LOOP, v).apply()

    var autoLoopSeconds: Int
        get() = sp.getInt(KEY_AUTO_LOOP_SECONDS, PhaseDisplayConfig.DEFAULT_AUTO_LOOP_SECONDS).coerceIn(2, 60)
        set(v) = sp.edit().putInt(KEY_AUTO_LOOP_SECONDS, v.coerceIn(2, 60)).apply()

    var headerSpeedMode: HeaderSpeedMode
        get() {
            val raw = sp.getString(KEY_HEADER_SPEED_MODE, HeaderSpeedMode.AUTO_LOOP.name)
            return runCatching { HeaderSpeedMode.valueOf(raw ?: HeaderSpeedMode.AUTO_LOOP.name) }
                .getOrDefault(HeaderSpeedMode.AUTO_LOOP)
        }
        set(v) = sp.edit().putString(KEY_HEADER_SPEED_MODE, v.name).apply()

    var headerSpeedCycleSeconds: Int
        get() = sp.getInt(KEY_HEADER_SPEED_CYCLE_S, PhaseDisplayConfig.DEFAULT_HEADER_SPEED_CYCLE_SECONDS).coerceIn(10, 300)
        set(v) = sp.edit().putInt(KEY_HEADER_SPEED_CYCLE_S, v.coerceIn(10, 300)).apply()

    var headerSpeedAvgSeconds: Int
        get() = sp.getInt(KEY_HEADER_SPEED_AVG_S, PhaseDisplayConfig.DEFAULT_HEADER_SPEED_AVG_SECONDS)
            .coerceIn(2, maxOf(2, headerSpeedCycleSeconds - 2))
        set(v) = sp.edit().putInt(KEY_HEADER_SPEED_AVG_S, v.coerceIn(2, maxOf(2, headerSpeedCycleSeconds - 2))).apply()

    var ftpWatts: Int
        get() = sp.getInt(KEY_FTP_WATTS, PhaseDisplayConfig.DEFAULT_FTP_WATTS).coerceIn(50, 600)
        set(v) = sp.edit().putInt(KEY_FTP_WATTS, v.coerceIn(50, 600)).apply()

    var showNowPp: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PP, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_NOW_PP, v).apply()

    var showNowPpRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PP_RANGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_NOW_PP_RANGE, v).apply()

    var showNowPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PPP, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_NOW_PPP, v).apply()

    var showNowPppRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PPP_RANGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_NOW_PPP_RANGE, v).apply()

    var showAvgPp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PP, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_AVG_PP, v).apply()

    var showAvgPpRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PP_RANGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_AVG_PP_RANGE, v).apply()

    var showAvgPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PPP, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_AVG_PPP, v).apply()

    var showAvgPppRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PPP_RANGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_AVG_PPP_RANGE, v).apply()

    var warnPcoLeftMaxMm: Int
        get() = sp.getInt(KEY_WARN_PCO_L_MM, sp.getInt(KEY_WARN_PCO_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PCO_L_MM, v.coerceAtLeast(0)).apply()

    var warnPcoRightMaxMm: Int
        get() = sp.getInt(KEY_WARN_PCO_R_MM, sp.getInt(KEY_WARN_PCO_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PCO_R_MM, v.coerceAtLeast(0)).apply()

    var warnPpLeftTolerancePct: Int
        get() = sp.getInt(KEY_WARN_PP_L_PCT, sp.getInt(KEY_WARN_PP_PCT, WarningThresholds.DEFAULT_PP_TOLERANCE_PCT)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PP_L_PCT, v.coerceAtLeast(0)).apply()

    var warnPpRightTolerancePct: Int
        get() = sp.getInt(KEY_WARN_PP_R_PCT, sp.getInt(KEY_WARN_PP_PCT, WarningThresholds.DEFAULT_PP_TOLERANCE_PCT)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PP_R_PCT, v.coerceAtLeast(0)).apply()

    var warnPppLeftTolerancePct: Int
        get() = sp.getInt(KEY_WARN_PPP_L_PCT, sp.getInt(KEY_WARN_PPP_PCT, WarningThresholds.DEFAULT_PPP_TOLERANCE_PCT)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PPP_L_PCT, v.coerceAtLeast(0)).apply()

    var warnPppRightTolerancePct: Int
        get() = sp.getInt(KEY_WARN_PPP_R_PCT, sp.getInt(KEY_WARN_PPP_PCT, WarningThresholds.DEFAULT_PPP_TOLERANCE_PCT)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PPP_R_PCT, v.coerceAtLeast(0)).apply()

    var warnBalanceMaxImbalancePct: Int
        get() = sp.getInt(KEY_WARN_BALANCE_PCT, WarningThresholds.DEFAULT_BALANCE_MAX_IMBALANCE_PCT).coerceIn(0, 30)
        set(v) = sp.edit().putInt(KEY_WARN_BALANCE_PCT, v.coerceIn(0, 30)).apply()

    var warnCadenceMinRpm: Int
        get() = sp.getInt(KEY_WARN_CAD_MIN_RPM, WarningThresholds.DEFAULT_CADENCE_MIN_RPM).coerceIn(0, 150)
        set(v) = sp.edit().putInt(KEY_WARN_CAD_MIN_RPM, v.coerceIn(0, 150)).apply()

    var warnCadenceMaxRpm: Int
        get() = sp.getInt(KEY_WARN_CAD_MAX_RPM, WarningThresholds.DEFAULT_CADENCE_MAX_RPM).coerceIn(40, 200)
        set(v) = sp.edit().putInt(KEY_WARN_CAD_MAX_RPM, v.coerceIn(40, 200)).apply()

    var beepPcoEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_PCO_ON, true)
        set(v) = sp.edit().putBoolean(KEY_BEEP_PCO_ON, v).apply()

    var beepPcoTone: AlertToneProfile
        get() = readTone(KEY_BEEP_PCO_TONE, AlertToneProfile.TONE_A)
        set(v) = sp.edit().putString(KEY_BEEP_PCO_TONE, v.name).apply()

    var beepArcPpEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_ARC_PP_ON, true)
        set(v) = sp.edit().putBoolean(KEY_BEEP_ARC_PP_ON, v).apply()

    var beepArcPppEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_ARC_PPP_ON, true)
        set(v) = sp.edit().putBoolean(KEY_BEEP_ARC_PPP_ON, v).apply()

    var beepArcTone: AlertToneProfile
        get() = readTone(KEY_BEEP_ARC_TONE, AlertToneProfile.TONE_B)
        set(v) = sp.edit().putString(KEY_BEEP_ARC_TONE, v.name).apply()

    var beepBalanceEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_BAL_ON, true)
        set(v) = sp.edit().putBoolean(KEY_BEEP_BAL_ON, v).apply()

    var beepBalanceTone: AlertToneProfile
        get() = readTone(KEY_BEEP_BAL_TONE, AlertToneProfile.TONE_C)
        set(v) = sp.edit().putString(KEY_BEEP_BAL_TONE, v.name).apply()

    var beepCadenceEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_CAD_ON, true)
        set(v) = sp.edit().putBoolean(KEY_BEEP_CAD_ON, v).apply()

    var beepCadenceTone: AlertToneProfile
        get() = readTone(KEY_BEEP_CAD_TONE, AlertToneProfile.TONE_D)
        set(v) = sp.edit().putString(KEY_BEEP_CAD_TONE, v.name).apply()

    private fun readTone(key: String, default: AlertToneProfile): AlertToneProfile {
        val raw = sp.getString(key, default.name)
        return runCatching { AlertToneProfile.valueOf(raw ?: default.name) }.getOrDefault(default)
    }

    fun phaseDisplayConfig(): PhaseDisplayConfig = PhaseDisplayConfig(
        showCranks = showCranks,
        showLeftRightLabels = showLeftRightLabels,
        crankCenterMode = crankCenterMode,
        powerDialMode = powerDialMode,
        balanceDisplayMode = balanceDisplayMode,
        powerAutoLoop = powerAutoLoop,
        balanceAutoLoop = balanceAutoLoop,
        autoLoopSeconds = autoLoopSeconds,
        headerSpeedMode = headerSpeedMode,
        headerSpeedCycleSeconds = headerSpeedCycleSeconds,
        headerSpeedAvgSeconds = headerSpeedAvgSeconds,
        ftpWatts = ftpWatts,
        showNowPp = showNowPp,
        showNowPpRange = showNowPpRange,
        showNowPpp = showNowPpp,
        showNowPppRange = showNowPppRange,
        showAvgPp = showAvgPp,
        showAvgPpRange = showAvgPpRange,
        showAvgPpp = showAvgPpp,
        showAvgPppRange = showAvgPppRange,
    )

    fun warningThresholds(): WarningThresholds = WarningThresholds(
        pcoLeftMaxMm = warnPcoLeftMaxMm,
        pcoRightMaxMm = warnPcoRightMaxMm,
        ppLeftTolerancePct = warnPpLeftTolerancePct,
        ppRightTolerancePct = warnPpRightTolerancePct,
        pppLeftTolerancePct = warnPppLeftTolerancePct,
        pppRightTolerancePct = warnPppRightTolerancePct,
        balanceMaxImbalancePct = warnBalanceMaxImbalancePct,
        cadenceMinRpm = warnCadenceMinRpm,
        cadenceMaxRpm = warnCadenceMaxRpm,
        beepPcoEnabled = beepPcoEnabled,
        beepPcoTone = beepPcoTone,
        beepArcPpEnabled = beepArcPpEnabled,
        beepArcPppEnabled = beepArcPppEnabled,
        beepArcTone = beepArcTone,
        beepBalanceEnabled = beepBalanceEnabled,
        beepBalanceTone = beepBalanceTone,
        beepCadenceEnabled = beepCadenceEnabled,
        beepCadenceTone = beepCadenceTone,
    )

    companion object {
        private const val KEY_DEVICE = "device_number"
        private const val KEY_AUTO = "device_auto"
        private const val KEY_CURRENT = "current_ride"

        private const val KEY_SHOW_CRANKS = "phase_show_cranks"
        private const val KEY_SHOW_LR_LABELS = "phase_show_lr_labels"
        private const val KEY_CRANK_CENTER_MODE = "phase_crank_center_mode"
        private const val KEY_POWER_DIAL_MODE = "phase_power_dial_mode"
        private const val KEY_BALANCE_DISPLAY_MODE = "phase_balance_display_mode"
        private const val KEY_POWER_AUTO_LOOP = "phase_power_auto_loop"
        private const val KEY_BALANCE_AUTO_LOOP = "phase_balance_auto_loop"
        private const val KEY_AUTO_LOOP_SECONDS = "phase_auto_loop_seconds"
        private const val KEY_HEADER_SPEED_MODE = "header_speed_mode"
        private const val KEY_HEADER_SPEED_CYCLE_S = "header_speed_cycle_s"
        private const val KEY_HEADER_SPEED_AVG_S = "header_speed_avg_s"
        private const val KEY_FTP_WATTS = "ftp_watts"

        private const val KEY_SHOW_NOW_PP = "phase_show_now_pp"
        private const val KEY_SHOW_NOW_PP_RANGE = "phase_show_now_pp_range"
        private const val KEY_SHOW_NOW_PPP = "phase_show_now_ppp"
        private const val KEY_SHOW_NOW_PPP_RANGE = "phase_show_now_ppp_range"
        private const val KEY_SHOW_AVG_PP = "phase_show_avg_pp"
        private const val KEY_SHOW_AVG_PP_RANGE = "phase_show_avg_pp_range"
        private const val KEY_SHOW_AVG_PPP = "phase_show_avg_ppp"
        private const val KEY_SHOW_AVG_PPP_RANGE = "phase_show_avg_ppp_range"

        private const val KEY_WARN_PCO_MM = "warn_pco_max_mm"
        private const val KEY_WARN_PP_PCT = "warn_pp_tolerance_pct"
        private const val KEY_WARN_PPP_PCT = "warn_ppp_tolerance_pct"

        private const val KEY_WARN_PCO_L_MM = "warn_pco_l_max_mm"
        private const val KEY_WARN_PCO_R_MM = "warn_pco_r_max_mm"
        private const val KEY_WARN_PP_L_PCT = "warn_pp_l_tolerance_pct"
        private const val KEY_WARN_PP_R_PCT = "warn_pp_r_tolerance_pct"
        private const val KEY_WARN_PPP_L_PCT = "warn_ppp_l_tolerance_pct"
        private const val KEY_WARN_PPP_R_PCT = "warn_ppp_r_tolerance_pct"

        private const val KEY_WARN_BALANCE_PCT = "warn_balance_max_imbalance_pct"
        private const val KEY_WARN_CAD_MIN_RPM = "warn_cadence_min_rpm"
        private const val KEY_WARN_CAD_MAX_RPM = "warn_cadence_max_rpm"

        private const val KEY_BEEP_PCO_ON = "beep_pco_enabled"
        private const val KEY_BEEP_PCO_TONE = "beep_pco_tone"
        private const val KEY_BEEP_ARC_PP_ON = "beep_arc_pp_enabled"
        private const val KEY_BEEP_ARC_PPP_ON = "beep_arc_ppp_enabled"
        private const val KEY_BEEP_ARC_TONE = "beep_arc_tone"
        private const val KEY_BEEP_BAL_ON = "beep_balance_enabled"
        private const val KEY_BEEP_BAL_TONE = "beep_balance_tone"
        private const val KEY_BEEP_CAD_ON = "beep_cadence_enabled"
        private const val KEY_BEEP_CAD_TONE = "beep_cadence_tone"
    }
}
```[cite: 3, 4]

¿Te pego ahora **`MainActivity.kt`**, **`PhaseFieldsActivity.kt`** y **`WarningsActivity.kt`** también uno por uno en bloques separados?