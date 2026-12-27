package es.dinamicas.karoo.extension

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.RemoteViews
import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.RiderPosition
import es.dinamicas.karoo.data.AlertMuteChannel
import es.dinamicas.karoo.data.AlertMuteState
import es.dinamicas.karoo.data.AlertToneProfile
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.AntController
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.LiveState
import es.dinamicas.karoo.data.PageRotationMode
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideMuteSession
import es.dinamicas.karoo.data.RideProfile
import es.dinamicas.karoo.data.SegmentSummary
import es.dinamicas.karoo.data.Snapshot
import es.dinamicas.karoo.data.WarningThresholds
import es.dinamicas.karoo.render.DynamicsPainter
import es.dinamicas.karoo.render.FieldKind
import es.dinamicas.karoo.v2.R
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val ACTION_CYCLE_ROTARY_PAGE = "es.dinamicas.karoo.action.CYCLE_ROTARY_PAGE"
const val EXTRA_ROTATE_DIR = "rotate_dir"

const val ACTION_CYCLE_RIDE_PROFILE = "es.dinamicas.karoo.action.CYCLE_RIDE_PROFILE"

const val ACTION_TOGGLE_ALERT_MUTE = "es.dinamicas.karoo.action.TOGGLE_ALERT_MUTE"
const val EXTRA_MUTE_CHANNEL_TYPE_ID = "mute_channel_type_id"

private fun isSpanish(context: Context): Boolean =
    Prefs.wrapContext(context).resources.configuration.locales[0]?.language == "es"

class CycleRotaryPageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CYCLE_ROTARY_PAGE) return
        val dir = intent.getIntExtra(EXTRA_ROTATE_DIR, 1)
        val prefs = Prefs(context)
        val cfg = prefs.phaseDisplayConfig()
        val totalPages = DynamicsPainter.pageCount(cfg)
        Timber.i("TOUCH_ROTATE dir=%d totalPages=%d prevIdx=%d", dir, totalPages, cfg.manualPageIndex)
        if (totalPages <= 1) return
        val nextIndex = if (dir < 0) {
            (cfg.manualPageIndex - 1 + totalPages) % totalPages
        } else {
            (cfg.manualPageIndex + 1) % totalPages
        }
        prefs.manualPageIndex = nextIndex
        Timber.i("TOUCH_ROTATE nuevoIdx=%d/%d", nextIndex + 1, totalPages)
    }
}

class CycleRideProfileReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CYCLE_RIDE_PROFILE) return
        val prefs = Prefs(context)
        val prev = prefs.activeRideProfile
        val next = prefs.nextConfiguredRideProfile(context, prev)
        if (next == prev) {
            Timber.i("PROFILE_ROTATE sin otros perfiles configurados (%s)", prev.key)
            return
        }
        prefs.applyRideProfile(next)
        Timber.i("PROFILE_ROTATE %s -> %s", prev.key, next.key)
    }
}

class ToggleAlertMuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE_ALERT_MUTE) return
        val typeId = intent.getStringExtra(EXTRA_MUTE_CHANNEL_TYPE_ID) ?: return
        val channel = AlertMuteChannel.fromTypeId(typeId) ?: return
        val t = Prefs(context).warningThresholds()
        if (!isRuleConfigured(channel, t)) {
            Timber.i("MUTE_TOGGLE ignorado por falta de regla previa: %s", channel.typeId)
            return
        }
        val mutedNow = AlertMuteState.toggle(channel)
        Timber.i("MUTE_TOGGLE %s -> muted=%b", channel.typeId, mutedNow)
    }
}

private fun isRuleConfigured(channel: AlertMuteChannel, t: WarningThresholds): Boolean = when (channel) {
    AlertMuteChannel.POWER ->
        t.powerAlertEnabled && t.powerMaxWatts > 0 && t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
    AlertMuteChannel.HR ->
        t.hrAlertEnabled && t.hrMaxBpm > 0 && t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
    AlertMuteChannel.CADENCE ->
        t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0) && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
    AlertMuteChannel.BALANCE ->
        t.balanceEnabled && t.balanceMaxImbalancePct > 0 && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
    AlertMuteChannel.PCO ->
        t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0) && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
    AlertMuteChannel.FP_ARC ->
        t.arcsEnabled && t.beepArcPpEnabled && t.beepArcTone != AlertToneProfile.OFF
    AlertMuteChannel.PPP_ARC ->
        t.arcsEnabled && t.beepArcPppEnabled && t.beepArcTone != AlertToneProfile.OFF
    AlertMuteChannel.PHASE_IMBALANCE ->
        t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF
}

class RideProfileRotaryType(
    extension: String,
    typeId: String = "dyn_ride_profile_rotary",
) : DataTypeImpl(extension, typeId) {

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val mutex = Mutex()
        var lastSig: String? = null

        fun buildCycleProfilePendingIntent(): PendingIntent {
            val intent = Intent(context, CycleRideProfileReceiver::class.java).apply {
                action = ACTION_CYCLE_RIDE_PROFILE
                setPackage(context.packageName)
            }
            return PendingIntent.getBroadcast(
                context,
                "dyn_ride_profile_rotary".hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        suspend fun render(force: Boolean = false) {
            mutex.withLock {
                val (w, h) = config.viewSize
                if (w <= 8 || h <= 8) return
                val localized = Prefs.wrapContext(context)
                val es = isSpanish(localized)
                val night = (localized.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val prefs = Prefs(context)
                val configuredProfiles = prefs.configuredRideProfiles(context)
                val profile = if (config.preview) {
                    RideProfile.ROAD
                } else {
                    val current = prefs.activeRideProfile
                    if (current in configuredProfiles) current else configuredProfiles.first()
                }
                val posIndex = configuredProfiles.indexOf(profile).coerceAtLeast(0)
                val totalCount = configuredProfiles.size
                val sig = "$w|$h|$night|${profile.key}|$posIndex/$totalCount|$es"
                if (!force && sig == lastSig) return

                val bmp = drawProfileBitmap(
                    widthPx = w,
                    heightPx = h,
                    night = night,
                    profile = profile,
                    positionIndex = posIndex,
                    totalCount = totalCount,
                    es = es,
                )
                val rv = RemoteViews(context.packageName, R.layout.field_image)
                rv.setImageViewBitmap(R.id.field_image, bmp)
                if (!config.preview && totalCount > 1) {
                    rv.setOnClickPendingIntent(R.id.field_image, buildCycleProfilePendingIntent())
                }
                emitter.updateView(rv)
                lastSig = sig
            }
        }

        scope.launch {
            render(force = true)
            while (true) {
                delay(400L)
                render(force = false)
            }
        }

        emitter.setCancellable {
            scope.cancel()
        }
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, preferred: Float, minSize: Float): Float {
        if (maxWidth <= 4f) return minSize
        var size = preferred
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.5f
            paint.textSize = size
        }
        return size
    }

    private fun drawProfileBitmap(
        widthPx: Int,
        heightPx: Int,
        night: Boolean,
        profile: RideProfile,
        positionIndex: Int,
        totalCount: Int,
        es: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = if (night) Color.rgb(16, 28, 44) else Color.rgb(228, 238, 250)
        val accent = if (night) Color.rgb(74, 188, 245) else Color.rgb(24, 96, 168)
        val fg = if (night) Color.rgb(242, 246, 250) else Color.rgb(18, 24, 32)
        val muted = if (night) Color.rgb(154, 174, 198) else Color.rgb(76, 94, 118)
        canvas.drawColor(bg)

        val padX = widthPx * 0.06f
        val padY = heightPx * 0.08f
        val maxTextW = max(12f, widthPx - padX * 2f)

        val headerText = if (es) {
            "PERFIL · ${positionIndex + 1}/$totalCount"
        } else {
            "PROFILE · ${positionIndex + 1}/$totalCount"
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val headerSize = fitTextSize(headerPaint, headerText, maxTextW, heightPx * 0.17f, heightPx * 0.10f)
        headerPaint.textSize = headerSize
        val headerBottomY = padY + headerSize * 0.9f
        canvas.drawText(headerText, padX, headerBottomY, headerPaint)

        val badgeText = profile.badge(es)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val badgeSize = fitTextSize(badgePaint, badgeText, maxTextW, heightPx * 0.42f, heightPx * 0.22f)
        badgePaint.textSize = badgeSize
        val badgeY = heightPx * 0.62f + badgeSize * 0.25f
        canvas.drawText(badgeText, widthPx * 0.5f, badgeY, badgePaint)

        val subText = profile.label(es)
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }
        val subSize = fitTextSize(subPaint, subText, maxTextW, heightPx * 0.18f, heightPx * 0.11f)
        subPaint.textSize = subSize
        canvas.drawText(subText, widthPx * 0.5f, heightPx - padY, subPaint)

        return bmp
    }
}

class MuteToggleDynamicsType(
    extension: String,
    private val channel: AlertMuteChannel,
) : DataTypeImpl(extension, channel.typeId) {

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val mutex = Mutex()
        var lastSig: String? = null

        fun buildTogglePendingIntent(): PendingIntent {
            val intent = Intent(context, ToggleAlertMuteReceiver::class.java).apply {
                action = ACTION_TOGGLE_ALERT_MUTE
                setPackage(context.packageName)
                putExtra(EXTRA_MUTE_CHANNEL_TYPE_ID, channel.typeId)
            }
            return PendingIntent.getBroadcast(
                context,
                channel.typeId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        suspend fun render(force: Boolean = false) {
            mutex.withLock {
                val (w, h) = config.viewSize
                if (w <= 8 || h <= 8) return
                val localized = Prefs.wrapContext(context)
                val es = isSpanish(localized)
                val night = (localized.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val t = Prefs(context).warningThresholds()
                val configured = isRuleConfigured(channel, t)
                val muted = AlertMuteState.isMuted(channel) || RideMuteSession.isSessionMuted()
                val sig = "$w|$h|$night|$configured|$muted|$es"
                if (!force && sig == lastSig) return

                val bmp = drawMuteBitmap(
                    widthPx = w,
                    heightPx = h,
                    night = night,
                    configured = configured,
                    muted = muted,
                    es = es,
                )
                val rv = RemoteViews(context.packageName, R.layout.field_image)
                rv.setImageViewBitmap(R.id.field_image, bmp)
                if (!config.preview && configured) {
                    rv.setOnClickPendingIntent(R.id.field_image, buildTogglePendingIntent())
                }
                emitter.updateView(rv)
                lastSig = sig
            }
        }

        scope.launch {
            render(force = true)
            while (true) {
                delay(500L)
                render(force = false)
            }
        }

        emitter.setCancellable {
            scope.cancel()
        }
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, preferred: Float, minSize: Float): Float {
        if (maxWidth <= 4f) return minSize
        var size = preferred
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.5f
            paint.textSize = size
        }
        return size
    }

    private fun drawMuteBitmap(
        widthPx: Int,
        heightPx: Int,
        night: Boolean,
        configured: Boolean,
        muted: Boolean,
        es: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = when {
            !configured -> if (night) Color.rgb(28, 32, 38) else Color.rgb(220, 226, 232)
            muted -> if (night) Color.rgb(72, 26, 26) else Color.rgb(252, 224, 224)
            else -> if (night) Color.rgb(20, 56, 38) else Color.rgb(218, 246, 228)
        }
        val accent = when {
            !configured -> if (night) Color.rgb(140, 150, 162) else Color.rgb(100, 112, 126)
            muted -> if (night) Color.rgb(255, 118, 118) else Color.rgb(176, 32, 32)
            else -> if (night) Color.rgb(92, 224, 148) else Color.rgb(20, 128, 68)
        }
        val mutedText = if (night) Color.rgb(168, 180, 194) else Color.rgb(78, 92, 110)
        canvas.drawColor(bg)

        val padX = widthPx * 0.06f
        val padY = heightPx * 0.08f
        val maxTextW = max(12f, widthPx - padX * 2f)

        val headerText = "${channel.nucleus.label(es).uppercase(Locale.US)} · ${channel.label(es)}"
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val headerSize = fitTextSize(headerPaint, headerText, maxTextW, heightPx * 0.14f, heightPx * 0.09f)
        headerPaint.textSize = headerSize
        val headerBottomY = padY + headerSize * 0.9f
        canvas.drawText(headerText, padX, headerBottomY, headerPaint)

        val lines = if (!configured) {
            if (es) listOf("SIN REGLA", "SONORA") else listOf("NO AUDIO", "RULE")
        } else if (muted) {
            if (es) listOf("SONIDO", "OFF") else listOf("AUDIO", "OFF")
        } else {
            if (es) listOf("SONIDO", "ON") else listOf("AUDIO", "ON")
        }

        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val longestLine = lines.maxByOrNull { statusPaint.apply { textSize = heightPx * 0.28f }.measureText(it) } ?: "AUDIO"
        val sharedSize = fitTextSize(
            statusPaint,
            longestLine,
            maxTextW,
            preferred = heightPx * 0.28f,
            minSize = heightPx * 0.15f,
        )
        statusPaint.textSize = sharedSize

        val lineGap = sharedSize * 1.12f
        val totalBlockH = sharedSize + lineGap * (lines.size - 1)
        val availableTop = headerBottomY + heightPx * 0.05f
        val availableBottom = heightPx - padY
        val startBaselineY = max(
            availableTop + sharedSize * 0.85f,
            availableTop + ((availableBottom - availableTop - totalBlockH) * 0.5f) + sharedSize * 0.85f,
        )

        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, widthPx * 0.5f, startBaselineY + idx * lineGap, statusPaint)
        }
        return bmp
    }
}

data class MetricText(
    val header: String,
    val value: String,
    val unit: String = "",
    val compactRange: Boolean = false,
)

class SingleMetricDynamicsType(
    extension: String,
    typeId: String,
    private val headerHint: String,
    private val formatter: (LiveState) -> MetricText?,
) : DataTypeImpl(extension, typeId) {

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val holder = "metric-$typeId-${UUID.randomUUID()}"
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val mutex = Mutex()
        var lastSig: String? = null

        suspend fun render(state: LiveState, force: Boolean = false) {
            mutex.withLock {
                val (w, h) = config.viewSize
                if (w <= 8 || h <= 8) return
                val localized = Prefs.wrapContext(context)
                val es = isSpanish(localized)
                val night = (localized.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val metric = formatter(state)
                val sig = "$w|$h|$night|${state.status}|${metric?.header}|${metric?.value}|${metric?.unit}|$es"
                if (!force && sig == lastSig) return

                val bmp = drawMetricBitmap(
                    widthPx = w,
                    heightPx = h,
                    night = night,
                    status = state.status,
                    metric = metric,
                    es = es,
                )
                val rv = RemoteViews(context.packageName, R.layout.field_image)
                rv.setImageViewBitmap(R.id.field_image, bmp)
                emitter.updateView(rv)
                lastSig = sig
            }
        }

        if (config.preview) {
            scope.launch {
                render(GraphicDynamicsType.PREVIEW, force = true)
                while (true) {
                    delay(1_000L)
                    render(GraphicDynamicsType.PREVIEW, force = false)
                }
            }
        } else {
            AntController.acquire(context, holder)
            scope.launch {
                AntController.live.collect { render(it, force = false) }
            }
        }

        emitter.setCancellable {
            scope.cancel()
            if (!config.preview) AntController.release(holder)
        }
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, preferred: Float, minSize: Float): Float {
        if (maxWidth <= 4f) return minSize
        var size = preferred
        paint.textSize = size
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.5f
            paint.textSize = size
        }
        return size
    }

    private fun drawMetricBitmap(
        widthPx: Int,
        heightPx: Int,
        night: Boolean,
        status: AntLinkStatus,
        metric: MetricText?,
        es: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = if (night) Color.rgb(14, 18, 24) else Color.rgb(240, 244, 248)
        val fg = if (night) Color.rgb(242, 246, 250) else Color.rgb(18, 24, 32)
        val muted = if (night) Color.rgb(154, 168, 186) else Color.rgb(92, 106, 124)
        canvas.drawColor(bg)

        val padX = widthPx * 0.06f
        val padY = heightPx * 0.08f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
        val headerText = metric?.header ?: headerHint
        val headerSize = fitTextSize(headerPaint, headerText, widthPx - padX * 2f, heightPx * 0.20f, heightPx * 0.11f)
        headerPaint.textSize = headerSize
        canvas.drawText(headerText, padX, padY + headerSize * 0.85f, headerPaint)

        if (metric == null) {
            val statusText = when (status) {
                AntLinkStatus.TRACKING -> "—"
                AntLinkStatus.SEARCHING, AntLinkStatus.STARTING -> if (es) "Buscando" else "Searching"
                else -> if (es) "Inactivo" else "Inactive"
            }
            val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = muted
                typeface = Typeface.DEFAULT
                textAlign = Paint.Align.CENTER
            }
            val maxStatusW = max(12f, widthPx - padX * 2f)
            val statusSize = fitTextSize(statusPaint, statusText, maxStatusW, heightPx * 0.24f, heightPx * 0.14f)
            statusPaint.textSize = statusSize
            val centerY = heightPx * 0.64f + statusSize * 0.35f
            canvas.drawText(statusText, widthPx * 0.5f, centerY, statusPaint)
            return bmp
        }

        val valueStr = metric.value
        val unitStr = metric.unit

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }

        val unitSize = if (unitStr.isNotEmpty()) heightPx * 0.24f else 0f
        unitPaint.textSize = unitSize
        val unitGap = if (unitStr.isNotEmpty()) widthPx * 0.03f else 0f
        val unitWidth = if (unitStr.isNotEmpty()) unitPaint.measureText(unitStr) + unitGap else 0f

        val maxValueWidth = max(12f, widthPx - padX * 2f - unitWidth)
        val preferredValue = if (metric.compactRange) heightPx * 0.36f else heightPx * 0.48f
        val minValue = heightPx * 0.18f
        val valueSize = fitTextSize(valuePaint, valueStr, maxValueWidth, preferredValue, minValue)
        valuePaint.textSize = valueSize

        val baselineY = heightPx - padY - (heightPx * 0.04f)
        if (unitStr.isNotEmpty()) {
            canvas.drawText(unitStr, widthPx - padX, baselineY, unitPaint)
        }
        canvas.drawText(valueStr, widthPx - padX - unitWidth, baselineY, valuePaint)
        return bmp
    }
}

class GraphicDynamicsType(
    extension: String,
    typeId: String,
    private val kind: FieldKind,
) : DataTypeImpl(extension, typeId) {

    private class SampleCache {
        var lastValidSnap: Snapshot? = null
        var lastValidMs: Long = 0L

        fun stabilize(state: LiveState, nowMs: Long): LiveState {
            if (state.status != AntLinkStatus.TRACKING) {
                lastValidSnap = null
                return state
            }
            val cur = state.now
            val prev = lastValidSnap
            val withinGrace = prev != null && (nowMs - lastValidMs) <= 2_500L

            val merged = if (withinGrace && prev != null) {
                Snapshot(
                    timeMs = cur.timeMs,
                    powerW = cur.powerW ?: prev.powerW,
                    cadenceRpm = cur.cadenceRpm ?: prev.cadenceRpm,
                    balanceRightPct = cur.balanceRightPct ?: prev.balanceRightPct,
                    position = cur.position ?: prev.position,
                    pcoLeftMm = cur.pcoLeftMm ?: prev.pcoLeftMm,
                    pcoRightMm = cur.pcoRightMm ?: prev.pcoRightMm,
                    ppLeft = cur.ppLeft ?: prev.ppLeft,
                    pppLeft = cur.pppLeft ?: prev.pppLeft,
                    ppRight = cur.ppRight ?: prev.ppRight,
                    pppRight = cur.pppRight ?: prev.pppRight,
                )
            } else {
                cur
            }

            if (cur.pcoLeftMm != null || cur.pcoRightMm != null || cur.ppLeft != null || cur.ppRight != null || cur.powerW != null) {
                lastValidSnap = merged
                lastValidMs = nowMs
            }

            return if (merged === cur) state else state.copy(now = merged)
        }
    }

    private fun stateSignature(
        state: LiveState,
        profileKey: String,
        cycleStyleName: String,
        angleModeName: String,
        pageIdx: Int,
        muteSig: String,
        night: Boolean,
        w: Int,
        h: Int,
        topStripSig: String,
        botStripSig: String,
        hrAlertEnabled: Boolean,
        hrMaxBpm: Int,
    ): String {
        val n = state.now
        val r = state.ride
        val nm = state.nativeMetrics
        return buildString {
            append(w).append('x').append(h).append('|')
            append(night).append('|')
            append(profileKey).append('|')
            append(cycleStyleName).append('|')
            append(angleModeName).append('|')
            append(pageIdx).append('|')
            append(muteSig).append('|')
            append(topStripSig).append('|')
            append(botStripSig).append('|')
            append(hrAlertEnabled).append(':').append(hrMaxBpm).append('|')
            append(state.status).append('|')
            append(n.powerW).append('|')
            append(n.cadenceRpm).append('|')
            append(n.balanceRightPct).append('|')
            append(n.position).append('|')
            append(n.pcoLeftMm).append('|')
            append(n.pcoRightMm).append('|')
            append(n.ppLeft?.start?.roundToInt()).append(':').append(n.ppLeft?.end?.roundToInt()).append('|')
            append(n.ppRight?.start?.roundToInt()).append(':').append(n.ppRight?.end?.roundToInt()).append('|')
            append(n.pppLeft?.start?.roundToInt()).append(':').append(n.pppLeft?.end?.roundToInt()).append('|')
            append(n.pppRight?.start?.roundToInt()).append(':').append(n.pppRight?.end?.roundToInt()).append('|')
            append(r?.seatedS).append(':').append(r?.standingS).append(':').append(r?.standCount).append('|')
            append(r?.ppLeft?.arc?.roundToInt()).append(':').append(r?.ppRight?.arc?.roundToInt()).append('|')
            append(r?.pppLeft?.arc?.roundToInt()).append(':').append(r?.pppRight?.arc?.roundToInt()).append('|')
            append(r?.pcoLeft?.roundToInt()).append(':').append(r?.pcoRight?.roundToInt()).append('|')
            append(nm.speedKmh?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.avgSpeedKmh?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.distanceKm?.let { (it * 10.0).roundToInt() }).append(':')
            append(nm.elevationGainM?.roundToInt()).append(':')
            append(nm.temperatureC?.roundToInt()).append(':')
            append(nm.heartRateBpm).append(':')
            append(nm.gradePct?.let { (it * 10.0).roundToInt() })
        }
    }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        val holder = "view-$typeId-${UUID.randomUUID()}"
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val renderMutex = Mutex()
        val cache = SampleCache()
        var latestState: LiveState = if (config.preview) PREVIEW else AntController.live.value
        var lastRenderedSig: String? = null
        val isRotaryInteractive = (kind == FieldKind.ROTARY || kind == FieldKind.PHASE)

        fun buildRotatePendingIntent(): PendingIntent {
            val intent = Intent(context, CycleRotaryPageReceiver::class.java).apply {
                action = ACTION_CYCLE_ROTARY_PAGE
                setPackage(context.packageName)
                putExtra(EXTRA_ROTATE_DIR, 1)
            }
            return PendingIntent.getBroadcast(
                context,
                typeId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        fun currentMuteSig(): String = buildString {
            append(RideMuteSession.isSessionMuted())
            DynamicFieldId.entries.forEach { field ->
                append('|').append(field.name).append(':').append(RideMuteSession.isMuted(field))
            }
            AlertMuteChannel.entries.forEach { ch ->
                append('|').append(ch.typeId).append(':').append(AlertMuteState.isMuted(ch))
            }
        }

        suspend fun render(rawState: LiveState, force: Boolean = false) {
            renderMutex.withLock {
                latestState = rawState
                val nowMs = System.currentTimeMillis()
                val stableState = if (config.preview) rawState else cache.stabilize(rawState, nowMs)
                val localized = Prefs.wrapContext(context)
                val density = localized.resources.displayMetrics.scaledDensity
                val textPx = config.textSize * density
                val (w, h) = config.viewSize
                val night = (localized.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val prefs = Prefs(context)
                val cfg = prefs.phaseDisplayConfig()
                val targetPageIndex = if (cfg.pageRotationMode == PageRotationMode.AUTO_LOOP) {
                    (nowMs / (max(2, cfg.pageAutoLoopSeconds) * 1000L)).toInt()
                } else {
                    cfg.manualPageIndex
                }
                val (activePage, pageIdx) = DynamicsPainter.resolveActivePageAtIndex(cfg, targetPageIndex)
                val muteSig = currentMuteSig()
                val topStripSig = cfg.topStripMetrics.joinToString(",") { it.name }
                val botStripSig = cfg.bottomStripMetrics.joinToString(",") { it.name }
                val sig = stateSignature(
                    state = stableState,
                    profileKey = cfg.activeRideProfile.key,
                    cycleStyleName = cfg.dynamicCycleStyle.name,
                    angleModeName = cfg.angleDisplayMode.name,
                    pageIdx = pageIdx,
                    muteSig = muteSig,
                    night = night,
                    w = w,
                    h = h,
                    topStripSig = topStripSig,
                    botStripSig = botStripSig,
                    hrAlertEnabled = cfg.hrAlertEnabled,
                    hrMaxBpm = cfg.hrMaxBpm,
                ) + "|" + prefs.appLanguage

                if (!force && sig == lastRenderedSig) return

                runCatching {
                    val bmp = DynamicsPainter.renderField(
                        kind = kind,
                        state = stableState,
                        widthPx = w,
                        heightPx = h,
                        textPx = textPx,
                        night = night,
                        phaseConfig = cfg,
                        thresholds = prefs.warningThresholds(),
                        activePageIndex = pageIdx,
                        spanish = isSpanish(localized),
                    )
                    val rv = RemoteViews(context.packageName, R.layout.field_image)
                    rv.setImageViewBitmap(R.id.field_image, bmp)
                    if (kind == FieldKind.ROTARY && !config.preview) {
                        rv.setOnClickPendingIntent(R.id.field_image, buildRotatePendingIntent())
                    }
                    emitter.updateView(rv)
                    lastRenderedSig = sig
                    Timber.v("Página activa %s (%d) profile=%s muteSig=%s", activePage.name, pageIdx, cfg.activeRideProfile.key, muteSig)
                }.onFailure { Timber.w(it, "No se pudo dibujar el campo %s", typeId) }
            }
        }

        if (config.preview) {
            scope.launch {
                render(PREVIEW, force = true)
                while (true) {
                    delay(1000L)
                    render(PREVIEW, force = false)
                }
            }
        } else {
            AntController.acquire(context, holder)
            scope.launch {
                AntController.live.collect { render(it, force = false) }
            }
            if (isRotaryInteractive) {
                scope.launch {
                    var lastPageIdx = -1
                    var lastLoopBucket = -1L
                    var lastMuteSig = ""
                    var lastProfileKey = ""
                    while (true) {
                        delay(250L)
                        val cfg = Prefs(context).phaseDisplayConfig()
                        val nowMs = System.currentTimeMillis()
                        val autoPageBucket = if (cfg.pageRotationMode == PageRotationMode.AUTO_LOOP) {
                            nowMs / (max(2, cfg.pageAutoLoopSeconds) * 1000L)
                        } else {
                            -1L
                        }
                        val muteSig = currentMuteSig()
                        val profileKey = cfg.activeRideProfile.key
                        if (autoPageBucket != lastLoopBucket ||
                            cfg.manualPageIndex != lastPageIdx ||
                            muteSig != lastMuteSig ||
                            profileKey != lastProfileKey
                        ) {
                            lastLoopBucket = autoPageBucket
                            lastPageIdx = cfg.manualPageIndex
                            lastMuteSig = muteSig
                            lastProfileKey = profileKey
                            render(latestState, force = true)
                        } else {
                            render(latestState, force = false)
                        }
                    }
                }
            }
        }

        emitter.setCancellable {
            scope.cancel()
            if (!config.preview) AntController.release(holder)
        }
    }

    companion object {
        val PREVIEW: LiveState by lazy {
            val s = Snapshot(
                timeMs = 0L, powerW = 235, cadenceRpm = 88, balanceRightPct = 51, position = RiderPosition.SEATED,
                pcoLeftMm = -3, pcoRightMm = 2,
                ppLeft = Angles(338.0, 205.0), pppLeft = Angles(55.0, 152.0),
                ppRight = Angles(342.0, 202.0), pppRight = Angles(60.0, 148.0),
            )
            LiveState(
                status = AntLinkStatus.TRACKING, now = s, avg3 = s, avg10 = s,
                ride = SegmentSummary(recordedS = 3600, pedalingS = 3400, seatedS = 3100, standingS = 252, standCount = 14),
            )
        }
    }
}

private fun formatPco(header: String, mm: Int?): MetricText? {
    mm ?: return null
    val sign = if (mm > 0) "+" else ""
    return MetricText(header = header, value = "$sign$mm", unit = "mm")
}

private fun formatRange(header: String, angles: Angles?): MetricText? {
    angles ?: return null
    val start = angles.start.roundToInt()
    val end = angles.end.roundToInt()
    return MetricText(header = header, value = "${start}°/${end}°", compactRange = true)
}

private fun formatArc(header: String, deg: Double?): MetricText? {
    deg ?: return null
    return MetricText(header = header, value = "${deg.roundToInt()}°")
}

private fun formatDurationHm(seconds: Int?): String {
    val s = (seconds ?: 0).coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    return String.format(Locale.US, "%d:%02d", hours, minutes)
}

fun dinamicasTypes(context: Context, extension: String): List<DataTypeImpl> {
    val es = isSpanish(context)
    fun metric(id: String, header: String, f: (LiveState) -> MetricText?) =
        SingleMetricDynamicsType(extension, id, header, f)

    val pcoL = if (es) "PCO I (mm)" else "PCO L (mm)"
    val pcoR = if (es) "PCO D (mm)" else "PCO R (mm)"
    val ppL = if (es) "FP I (ini/fin)" else "PP L (start/end)"
    val ppR = if (es) "FP D (ini/fin)" else "PP R (start/end)"
    val ppArcL = if (es) "ARCO FP I (°)" else "PP ARC L (°)"
    val ppArcR = if (es) "ARCO FP D (°)" else "PP ARC R (°)"
    val pppL = if (es) "PPP I (ini/fin)" else "PPP L (start/end)"
    val pppR = if (es) "PPP D (ini/fin)" else "PPP R (start/end)"
    val pppArcL = if (es) "ARCO PPP I (°)" else "PPP ARC L (°)"
    val pppArcR = if (es) "ARCO PPP D (°)" else "PPP ARC R (°)"
    val standTime = if (es) "TIEMPO DE PIE" else "STANDING TIME"
    val standPct = if (es) "% DE PIE" else "% STANDING"

    return listOf(
        GraphicDynamicsType(extension, "dyn_bilateral_carousel", FieldKind.ROTARY),
        GraphicDynamicsType(extension, "dyn_cycle_main", FieldKind.PHASE),
        RideProfileRotaryType(extension),
        metric("dyn_pco_left", pcoL) { formatPco(pcoL, it.avg3?.pcoLeftMm) },
        metric("dyn_pco_right", pcoR) { formatPco(pcoR, it.avg3?.pcoRightMm) },
        metric("dyn_power_phase_left", ppL) { formatRange(ppL, it.avg3?.ppLeft) },
        metric("dyn_power_phase_right", ppR) { formatRange(ppR, it.avg3?.ppRight) },
        metric("dyn_power_phase_arc_left", ppArcL) { formatArc(ppArcL, it.avg3?.ppLeft?.arc) },
        metric("dyn_power_phase_arc_right", ppArcR) { formatArc(ppArcR, it.avg3?.ppRight?.arc) },
        metric("dyn_ppp_left", pppL) { formatRange(pppL, it.avg3?.pppLeft) },
        metric("dyn_ppp_right", pppR) { formatRange(pppR, it.avg3?.pppRight) },
        metric("dyn_ppp_arc_left", pppArcL) { formatArc(pppArcL, it.avg3?.pppLeft?.arc) },
        metric("dyn_ppp_arc_right", pppArcR) { formatArc(pppArcR, it.avg3?.pppRight?.arc) },
        metric("dyn_standing_time", standTime) {
            val s = it.ride?.standingS ?: return@metric null
            MetricText(header = standTime, value = formatDurationHm(s), unit = "h")
        },
        metric("dyn_standing_time_pct", standPct) {
            val pct = it.ride?.standingPct ?: return@metric null
            MetricText(header = standPct, value = String.format(Locale.US, "%.1f", pct), unit = "%")
        },
        MuteToggleDynamicsType(extension, AlertMuteChannel.POWER),
        MuteToggleDynamicsType(extension, AlertMuteChannel.HR),
        MuteToggleDynamicsType(extension, AlertMuteChannel.CADENCE),
        MuteToggleDynamicsType(extension, AlertMuteChannel.BALANCE),
        MuteToggleDynamicsType(extension, AlertMuteChannel.PCO),
        MuteToggleDynamicsType(extension, AlertMuteChannel.FP_ARC),
        MuteToggleDynamicsType(extension, AlertMuteChannel.PPP_ARC),
        MuteToggleDynamicsType(extension, AlertMuteChannel.PHASE_IMBALANCE),
    )
}