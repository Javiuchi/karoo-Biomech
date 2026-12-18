package es.dinamicas.karoo.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import es.dinamicas.karoo.data.Angles
import es.dinamicas.karoo.data.WarningThresholds
import kotlin.math.max

enum class ArcTone(val label: String, val toneType: Int) {
    TONO_A("Tono A", ToneGenerator.TONE_PROP_BEEP),
    TONO_B("Tono B", ToneGenerator.TONE_PROP_BEEP2),
    TONO_C("Tono C", ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD),
}

object AlertasArcos {
    private const val COOLDOWN_MS = 2500L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBeepMs: Long = 0L
    private var toneGen: ToneGenerator? = null

    private fun ensureToneGen(): ToneGenerator? {
        if (toneGen != null) return toneGen
        return runCatching {
            ToneGenerator(AudioAttributes.USAGE_NOTIFICATION_EVENT, 90).also { toneGen = it }
        }.getOrNull()
    }

    fun playPreview(tone: ArcTone) {
        mainHandler.post {
            val tg = ensureToneGen() ?: return@post
            runCatching { tg.startTone(tone.toneType, 220) }
        }
    }

    fun evaluateAndBeep(
        context: Context,
        ppLeft: Angles?,
        ppRight: Angles?,
        pppLeft: Angles?,
        pppRight: Angles?,
        thresholds: WarningThresholds,
        tone: ArcTone = ArcTone.TONO_C,
    ): Boolean {
        val ppAlert = thresholds.arcsEnabled && (
            outOfRange(ppLeft, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppLeftTolerancePct) ||
                outOfRange(ppRight, WarningThresholds.STANDARD_PP_MIN_DEG, WarningThresholds.STANDARD_PP_MAX_DEG, thresholds.ppRightTolerancePct)
            )
        val pppAlert = thresholds.arcsEnabled && (
            outOfRange(pppLeft, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppLeftTolerancePct) ||
                outOfRange(pppRight, WarningThresholds.STANDARD_PPP_MIN_DEG, WarningThresholds.STANDARD_PPP_MAX_DEG, thresholds.pppRightTolerancePct)
            )

        val anyAlert = ppAlert || pppAlert
        if (!anyAlert) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastBeepMs < COOLDOWN_MS) return true
        lastBeepMs = now
        playPreview(tone)
        return true
    }

    private fun outOfRange(angles: Angles?, minDeg: Double, maxDeg: Double, tolerancePct: Int): Boolean {
        if (angles == null || tolerancePct <= 0) return false
        val factor = tolerancePct / 100.0
        val low = minDeg * (1.0 - factor)
        val high = maxDeg * (1.0 + factor)
        val arcDeg = max(0.0, angles.arc)
        return arcDeg < low || arcDeg > high
    }

    fun release() {
        runCatching { toneGen?.release() }
        toneGen = null
    }
}