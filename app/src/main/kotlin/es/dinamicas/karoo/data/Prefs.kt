package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences

enum class AlertToneProfile(val label: String) {
    OFF("Silencio"),
    TONE_A("Doble pitido"),
    TONE_B("Ascendente"),
    TONE_C("Aviso grave"),
    TONE_D("Alerta guardia"),
}

enum class HeaderSpeedMode {
    SPEED_ONLY,
    AVG_SPEED_ONLY,
    AUTO_LOOP,
}

enum class CrankCenterMode {
    LEFT_RIGHT,
    POWER,
    BALANCE,
    PCO,
    CADENCE,
    PEAK,
}

enum class PowerDialMode {
    INSTANT_BOTH,
    INSTANT_AVG,
    INSTANT_NORMALIZED,
}

enum class BalanceDisplayMode {
    PERCENT,
    WATTS,
}

enum class PageRotationMode {
    TAP,
    AUTO_LOOP,
}

enum class BottomStripMetric(
    val label: String,
    val tag: String,
    val unit: String,
) {
    SPEED("Velocidad instantánea", "VEL", "km/h"),
    AVG_SPEED("Velocidad media", "MED", "km/h"),
    DISTANCE("Distancia recorrida", "DIST", "km"),
    ELEVATION("Desnivel acumulado", "ALT", "m"),
    TEMPERATURE("Temperatura", "TEMP", "°C"),
    HEART_RATE("Frecuencia cardíaca", "FC", "ppm"),
    GRADE("Pendiente / desnivel", "PEND", "%"),
    CADENCE("Cadencia", "CAD", "rpm"),
    POWER("Potencia", "POT", "W"),
    TIME("Tiempo actividad", "TIEMPO", "");

    companion object {
        val DEFAULT_TOP_STRIP: List<BottomStripMetric> = listOf(
            SPEED,
            AVG_SPEED,
            DISTANCE,
        )
        val DEFAULT_BOTTOM_STRIP: List<BottomStripMetric> = listOf(
            ELEVATION,
            TEMPERATURE,
            HEART_RATE,
        )
        val DEFAULT_STRIP: List<BottomStripMetric> = DEFAULT_TOP_STRIP + DEFAULT_BOTTOM_STRIP
        const val MAX_STRIP_METRICS = 6
    }
}

data class PhaseDisplayConfig(
    val ftpWatts: Int = 280,
    val showCranks: Boolean = true,
    val showEmbeddedRotaryInPhase: Boolean = true,
    val crankCenterMode: CrankCenterMode = CrankCenterMode.LEFT_RIGHT,
    val showLeftRightLabels: Boolean = false,
    val powerDialMode: PowerDialMode = PowerDialMode.INSTANT_BOTH,
    val powerAutoLoop: Boolean = false,
    val balanceDisplayMode: BalanceDisplayMode = BalanceDisplayMode.PERCENT,
    val balanceAutoLoop: Boolean = false,
    val autoLoopSeconds: Int = 4,
    val headerSpeedMode: HeaderSpeedMode = HeaderSpeedMode.AUTO_LOOP,
    val headerSpeedCycleSeconds: Int = 6,
    val headerSpeedAvgSeconds: Int = 3,
    val showPageFp: Boolean = true,
    val showPagePpp: Boolean = true,
    val showPageBalanceCadence: Boolean = true,
    val showPagePco: Boolean = true,
    val showPagePosition: Boolean = true,
    val showPageAvgPower: Boolean = true,
    val showPageNormalizedPower: Boolean = true,
    val showNowPp: Boolean = true,
    val showAvgPp: Boolean = true,
    val showNowPpRange: Boolean = true,
    val showAvgPpRange: Boolean = false,
    val showNowPpp: Boolean = true,
    val showAvgPpp: Boolean = true,
    val showNowPppRange: Boolean = true,
    val showAvgPppRange: Boolean = false,
    val pageTapRotation: Boolean = true,
    val pageRotationMode: PageRotationMode = PageRotationMode.TAP,
    val pageAutoLoop: Boolean = false,
    val pageAutoLoopSeconds: Int = 5,
    val manualPageIndex: Int = 0,
    val bottomStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_STRIP,
    val hrAlertEnabled: Boolean = true,
    val hrMaxBpm: Int = 175,
) {
    val activeMetricBlocksCount: Int
        get() = listOf(
            showPageFp,
            showPagePpp,
            showPageBalanceCadence,
            showPagePco,
            showPagePosition,
            showPageAvgPower,
            showPageNormalizedPower,
        ).count { it }

    companion object {
        const val MAX_RECOMMENDED_4L_BLOCKS = 4
    }
}

data class WarningThresholds(
    val pcoEnabled: Boolean = true,
    val pcoLeftMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val pcoRightMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val beepPcoEnabled: Boolean = false,
    val beepPcoTone: AlertToneProfile = AlertToneProfile.TONE_A,
    val arcsEnabled: Boolean = true,
    val ppLeftTolerancePct: Int = 15,
    val ppRightTolerancePct: Int = 15,
    val pppLeftTolerancePct: Int = 15,
    val pppRightTolerancePct: Int = 15,
    val beepArcPpEnabled: Boolean = false,
    val beepArcPppEnabled: Boolean = false,
    val beepArcTone: AlertToneProfile = AlertToneProfile.TONE_B,
    val balanceEnabled: Boolean = true,
    val balanceMaxImbalancePct: Int = 6,
    val beepBalanceEnabled: Boolean = false,
    val beepBalanceTone: AlertToneProfile = AlertToneProfile.TONE_C,
    val cadenceEnabled: Boolean = true,
    val cadenceMinRpm: Int = 70,
    val cadenceMaxRpm: Int = 110,
    val beepCadenceEnabled: Boolean = false,
    val beepCadenceTone: AlertToneProfile = AlertToneProfile.TONE_D,
) {
    companion object {
        const val DEFAULT_PCO_MAX_MM = 6
        const val STANDARD_PP_MIN_DEG = 135.0
        const val STANDARD_PP_MAX_DEG = 245.0
        const val STANDARD_PPP_MIN_DEG = 30.0
        const val STANDARD_PPP_MAX_DEG = 115.0
    }
}

class Prefs(private val context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun loadTone(key: String, default: AlertToneProfile): AlertToneProfile {
        val raw = sp.getString(key, default.name) ?: default.name
        return runCatching { AlertToneProfile.valueOf(raw) }.getOrDefault(default)
    }

    private fun saveTone(key: String, tone: AlertToneProfile) {
        sp.edit().putString(key, tone.name).apply()
    }

    var hrAlertEnabled: Boolean
        get() = sp.getBoolean(KEY_HR_ALERT_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_HR_ALERT_ENABLED, value).apply()

    var hrMaxBpm: Int
        get() = sp.getInt(KEY_HR_MAX_BPM, 175).coerceIn(80, 230)
        set(value) = sp.edit().putInt(KEY_HR_MAX_BPM, value.coerceIn(80, 230)).apply()

    var bottomStripMetrics: List<BottomStripMetric>
        get() {
            val raw = sp.getString(KEY_BOTTOM_STRIP_METRICS, null)
            if (raw.isNullOrBlank()) return BottomStripMetric.DEFAULT_STRIP
            val parsed = raw.split(",")
                .mapNotNull { item ->
                    runCatching { BottomStripMetric.valueOf(item.trim()) }.getOrNull()
                }
                .distinct()
                .take(BottomStripMetric.MAX_STRIP_METRICS)
            return if (parsed.isEmpty()) BottomStripMetric.DEFAULT_STRIP else parsed
        }
        set(value) {
            val cleaned = value
                .distinct()
                .take(BottomStripMetric.MAX_STRIP_METRICS)
                .ifEmpty { BottomStripMetric.DEFAULT_STRIP }
            sp.edit()
                .putString(KEY_BOTTOM_STRIP_METRICS, cleaned.joinToString(",") { it.name })
                .apply()
        }

    fun toggleBottomStripMetric(metric: BottomStripMetric): List<BottomStripMetric> {
        val cur = bottomStripMetrics.toMutableList()
        val updated = if (cur.contains(metric)) {
            if (cur.size > 1) cur.apply { remove(metric) } else cur
        } else {
            if (cur.size >= BottomStripMetric.MAX_STRIP_METRICS) {
                cur.apply {
                    removeAt(lastIndex)
                    add(metric)
                }
            } else {
                cur.apply { add(metric) }
            }
        }
        bottomStripMetrics = updated
        return bottomStripMetrics
    }

    var deviceUserFtpWatts: Int
        get() = sp.getInt(KEY_FTP_WATTS, 280).coerceAtLeast(50)
        set(value) = sp.edit().putInt(KEY_FTP_WATTS, value.coerceAtLeast(50)).apply()

    var currentRideId: Long
        get() = sp.getLong(KEY_CURRENT_RIDE_ID, 0L)
        set(value) = sp.edit().putLong(KEY_CURRENT_RIDE_ID, value).apply()

    var deviceNumber: Int
        get() = sp.getInt(KEY_DEVICE_NUMBER, 0)
        set(value) = sp.edit().putInt(KEY_DEVICE_NUMBER, value.coerceAtLeast(0)).apply()

    var deviceAutoLearned: Boolean
        get() = sp.getBoolean(KEY_DEVICE_AUTO_LEARNED, false)
        set(value) = sp.edit().putBoolean(KEY_DEVICE_AUTO_LEARNED, value).apply()

    var headerSpeedSeconds: Int
        get() = sp.getInt(KEY_HEADER_SPEED_CYCLE_SEC, 6).coerceIn(2, 60)
        set(value) = sp.edit().putInt(KEY_HEADER_SPEED_CYCLE_SEC, value.coerceIn(2, 60)).apply()

    var showEmbeddedRotaryInPhase: Boolean
        get() = sp.getBoolean(KEY_SHOW_EMBEDDED_ROTARY, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_EMBEDDED_ROTARY, value).apply()

    var showCranks: Boolean
        get() = sp.getBoolean(KEY_SHOW_CRANKS, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_CRANKS, value).apply()

    var showLeftRightLabels: Boolean
        get() = sp.getBoolean(KEY_SHOW_LR_LABELS, false)
        set(value) = sp.edit().putBoolean(KEY_SHOW_LR_LABELS, value).apply()

    var crankCenterMode: CrankCenterMode
        get() = CrankCenterMode.LEFT_RIGHT
        set(value) = sp.edit().putString(KEY_CRANK_CENTER_MODE, CrankCenterMode.LEFT_RIGHT.name).apply()

    var powerDialMode: PowerDialMode
        get() = runCatching {
            PowerDialMode.valueOf(sp.getString(KEY_POWER_DIAL_MODE, PowerDialMode.INSTANT_BOTH.name) ?: PowerDialMode.INSTANT_BOTH.name)
        }.getOrDefault(PowerDialMode.INSTANT_BOTH)
        set(value) = sp.edit().putString(KEY_POWER_DIAL_MODE, value.name).apply()

    var balanceDisplayMode: BalanceDisplayMode
        get() = runCatching {
            BalanceDisplayMode.valueOf(sp.getString(KEY_BALANCE_DISPLAY_MODE, BalanceDisplayMode.PERCENT.name) ?: BalanceDisplayMode.PERCENT.name)
        }.getOrDefault(BalanceDisplayMode.PERCENT)
        set(value) = sp.edit().putString(KEY_BALANCE_DISPLAY_MODE, value.name).apply()

    var powerAutoLoop: Boolean
        get() = sp.getBoolean(KEY_POWER_AUTO_LOOP, false)
        set(value) = sp.edit().putBoolean(KEY_POWER_AUTO_LOOP, value).apply()

    var balanceAutoLoop: Boolean
        get() = sp.getBoolean(KEY_BALANCE_AUTO_LOOP, false)
        set(value) = sp.edit().putBoolean(KEY_BALANCE_AUTO_LOOP, value).apply()

    var pageTapRotation: Boolean
        get() = sp.getBoolean(KEY_PAGE_TAP_ROTATION, !pageAutoLoop)
        set(value) = sp.edit().putBoolean(KEY_PAGE_TAP_ROTATION, value).apply()

    var pageAutoLoop: Boolean
        get() = sp.getBoolean(KEY_PAGE_AUTO_LOOP, false)
        set(value) {
            sp.edit()
                .putBoolean(KEY_PAGE_AUTO_LOOP, value)
                .putBoolean(KEY_PAGE_TAP_ROTATION, !value)
                .putString(KEY_PAGE_ROTATION_MODE, if (value) PageRotationMode.AUTO_LOOP.name else PageRotationMode.TAP.name)
                .apply()
        }

    var autoLoopSeconds: Int
        get() = sp.getInt(KEY_AUTO_LOOP_SEC, 4).coerceIn(2, 60)
        set(value) = sp.edit().putInt(KEY_AUTO_LOOP_SEC, value.coerceIn(2, 60)).apply()

    var showNowPp: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PP, value).apply()

    var showNowPpRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PP_RANGE, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PP_RANGE, value).apply()

    var showNowPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PPP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PPP, value).apply()

    var showNowPppRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PPP_RANGE, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PPP_RANGE, value).apply()

    var showAvgPp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PP, value).apply()

    var showAvgPpRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PP_RANGE, false)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PP_RANGE, value).apply()

    var showAvgPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PPP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PPP, value).apply()

    var showAvgPppRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PPP_RANGE, false)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PPP_RANGE, value).apply()

    var showPcoPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_PCO, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_PCO, value).apply()

    var showBalanceCadencePage: Boolean
        get() = sp.getBoolean(KEY_PAGE_BAL_CAD, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_BAL_CAD, value).apply()

    var showPositionPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POS, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POS, value).apply()

    var showAvgPowerPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_AVG_POWER, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_AVG_POWER, value).apply()

    var showNormalizedPowerPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_NP_POWER, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_NP_POWER, value).apply()

    var showCranks4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_CRANKS", showCranks)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_CRANKS", value).apply()

    var showLeftRightLabels4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_LR_LABELS", showLeftRightLabels)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_LR_LABELS", value).apply()

    var crankCenterMode4L: CrankCenterMode
        get() = CrankCenterMode.LEFT_RIGHT
        set(value) = sp.edit().putString("4l_$KEY_CRANK_CENTER_MODE", CrankCenterMode.LEFT_RIGHT.name).apply()

    var powerDialMode4L: PowerDialMode
        get() = runCatching {
            PowerDialMode.valueOf(sp.getString("4l_$KEY_POWER_DIAL_MODE", powerDialMode.name) ?: powerDialMode.name)
        }.getOrDefault(powerDialMode)
        set(value) = sp.edit().putString("4l_$KEY_POWER_DIAL_MODE", value.name).apply()

    var balanceDisplayMode4L: BalanceDisplayMode
        get() = runCatching {
            BalanceDisplayMode.valueOf(sp.getString("4l_$KEY_BALANCE_DISPLAY_MODE", balanceDisplayMode.name) ?: balanceDisplayMode.name)
        }.getOrDefault(balanceDisplayMode)
        set(value) = sp.edit().putString("4l_$KEY_BALANCE_DISPLAY_MODE", value.name).apply()

    var powerAutoLoop4L: Boolean
        get() = sp.getBoolean("4l_$KEY_POWER_AUTO_LOOP", powerAutoLoop)
        set(value) = sp.edit().putBoolean("4l_$KEY_POWER_AUTO_LOOP", value).apply()

    var balanceAutoLoop4L: Boolean
        get() = sp.getBoolean("4l_$KEY_BALANCE_AUTO_LOOP", balanceAutoLoop)
        set(value) = sp.edit().putBoolean("4l_$KEY_BALANCE_AUTO_LOOP", value).apply()

    var pageTapRotation4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_TAP_ROTATION", !pageAutoLoop4L)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_TAP_ROTATION", value).apply()

    var pageAutoLoop4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_AUTO_LOOP", pageAutoLoop)
        set(value) {
            sp.edit()
                .putBoolean("4l_$KEY_PAGE_AUTO_LOOP", value)
                .putBoolean("4l_$KEY_PAGE_TAP_ROTATION", !value)
                .apply()
        }

    var autoLoopSeconds4L: Int
        get() = sp.getInt("4l_$KEY_AUTO_LOOP_SEC", autoLoopSeconds).coerceIn(2, 60)
        set(value) = sp.edit().putInt("4l_$KEY_AUTO_LOOP_SEC", value.coerceIn(2, 60)).apply()

    var showNowPp4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_NOW_PP", showNowPp)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_NOW_PP", value).apply()

    var showNowPpRange4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_NOW_PP_RANGE", showNowPpRange)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_NOW_PP_RANGE", value).apply()

    var showNowPpp4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_NOW_PPP", showNowPpp)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_NOW_PPP", value).apply()

    var showNowPppRange4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_NOW_PPP_RANGE", showNowPppRange)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_NOW_PPP_RANGE", value).apply()

    var showAvgPp4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_AVG_PP", showAvgPp)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_AVG_PP", value).apply()

    var showAvgPpRange4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_AVG_PP_RANGE", showAvgPpRange)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_AVG_PP_RANGE", value).apply()

    var showAvgPpp4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_AVG_PPP", showAvgPpp)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_AVG_PPP", value).apply()

    var showAvgPppRange4L: Boolean
        get() = sp.getBoolean("4l_$KEY_SHOW_AVG_PPP_RANGE", showAvgPppRange)
        set(value) = sp.edit().putBoolean("4l_$KEY_SHOW_AVG_PPP_RANGE", value).apply()

    var showPcoPage4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_PCO", showPcoPage)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_PCO", value).apply()

    var showBalanceCadencePage4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_BAL_CAD", showBalanceCadencePage)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_BAL_CAD", value).apply()

    var showPositionPage4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_POS", showPositionPage)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_POS", value).apply()

    var showAvgPowerPage4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_AVG_POWER", showAvgPowerPage)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_AVG_POWER", value).apply()

    var showNormalizedPowerPage4L: Boolean
        get() = sp.getBoolean("4l_$KEY_PAGE_NP_POWER", showNormalizedPowerPage)
        set(value) = sp.edit().putBoolean("4l_$KEY_PAGE_NP_POWER", value).apply()

    var warnPcoEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_PCO_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_WARN_PCO_ENABLED, value).apply()

    var warnPcoLeftMaxMm: Int
        get() = sp.getInt(KEY_PCO_LEFT_MAX_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)
        set(value) = sp.edit().putInt(KEY_PCO_LEFT_MAX_MM, value).apply()

    var warnPcoRightMaxMm: Int
        get() = sp.getInt(KEY_PCO_RIGHT_MAX_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)
        set(value) = sp.edit().putInt(KEY_PCO_RIGHT_MAX_MM, value).apply()

    var beepPcoEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_PCO_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_BEEP_PCO_ENABLED, value).apply()

    var beepPcoTone: AlertToneProfile
        get() = loadTone(KEY_BEEP_PCO_TONE, AlertToneProfile.TONE_A)
        set(value) = saveTone(KEY_BEEP_PCO_TONE, value)

    var warnArcsEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_ARCS_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_WARN_ARCS_ENABLED, value).apply()

    var warnPpLeftTolerancePct: Int
        get() = sp.getInt(KEY_PP_LEFT_TOL_PCT, 15)
        set(value) = sp.edit().putInt(KEY_PP_LEFT_TOL_PCT, value).apply()

    var warnPpRightTolerancePct: Int
        get() = sp.getInt(KEY_PP_RIGHT_TOL_PCT, 15)
        set(value) = sp.edit().putInt(KEY_PP_RIGHT_TOL_PCT, value).apply()

    var warnPppLeftTolerancePct: Int
        get() = sp.getInt(KEY_PPP_LEFT_TOL_PCT, 15)
        set(value) = sp.edit().putInt(KEY_PPP_LEFT_TOL_PCT, value).apply()

    var warnPppRightTolerancePct: Int
        get() = sp.getInt(KEY_PPP_RIGHT_TOL_PCT, 15)
        set(value) = sp.edit().putInt(KEY_PPP_RIGHT_TOL_PCT, value).apply()

    var beepArcPpEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_ARC_PP_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_BEEP_ARC_PP_ENABLED, value).apply()

    var beepArcPppEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_ARC_PPP_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_BEEP_ARC_PPP_ENABLED, value).apply()

    var beepArcTone: AlertToneProfile
        get() = loadTone(KEY_BEEP_ARC_TONE, AlertToneProfile.TONE_B)
        set(value) = saveTone(KEY_BEEP_ARC_TONE, value)

    var warnBalanceEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_BALANCE_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_WARN_BALANCE_ENABLED, value).apply()

    var warnBalanceMaxImbalancePct: Int
        get() = sp.getInt(KEY_BALANCE_MAX_IMB_PCT, 6)
        set(value) = sp.edit().putInt(KEY_BALANCE_MAX_IMB_PCT, value).apply()

    var beepBalanceEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_BALANCE_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_BEEP_BALANCE_ENABLED, value).apply()

    var beepBalanceTone: AlertToneProfile
        get() = loadTone(KEY_BEEP_BALANCE_TONE, AlertToneProfile.TONE_C)
        set(value) = saveTone(KEY_BEEP_BALANCE_TONE, value)

    var warnCadenceEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_CADENCE_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_WARN_CADENCE_ENABLED, value).apply()

    var warnCadenceMinRpm: Int
        get() = sp.getInt(KEY_CADENCE_MIN_RPM, 70)
        set(value) = sp.edit().putInt(KEY_CADENCE_MIN_RPM, value).apply()

    var warnCadenceMaxRpm: Int
        get() = sp.getInt(KEY_CADENCE_MAX_RPM, 110)
        set(value) = sp.edit().putInt(KEY_CADENCE_MAX_RPM, value).apply()

    var beepCadenceEnabled: Boolean
        get() = sp.getBoolean(KEY_BEEP_CADENCE_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_BEEP_CADENCE_ENABLED, value).apply()

    var beepCadenceTone: AlertToneProfile
        get() = loadTone(KEY_BEEP_CADENCE_TONE, AlertToneProfile.TONE_D)
        set(value) = saveTone(KEY_BEEP_CADENCE_TONE, value)

    fun phaseDisplayConfig(): PhaseDisplayConfig {
        val headerMode = runCatching {
            HeaderSpeedMode.valueOf(sp.getString(KEY_HEADER_SPEED_MODE, HeaderSpeedMode.AUTO_LOOP.name) ?: HeaderSpeedMode.AUTO_LOOP.name)
        }.getOrDefault(HeaderSpeedMode.AUTO_LOOP)

        val storedAutoLoop = pageAutoLoop
        val fpEnabled = showNowPp || showAvgPp || showNowPpRange || showAvgPpRange
        val pppEnabled = showNowPpp || showAvgPpp || showNowPppRange || showAvgPppRange

        return PhaseDisplayConfig(
            ftpWatts = deviceUserFtpWatts,
            showCranks = showCranks,
            showEmbeddedRotaryInPhase = showEmbeddedRotaryInPhase,
            crankCenterMode = CrankCenterMode.LEFT_RIGHT,
            showLeftRightLabels = false,
            powerDialMode = powerDialMode,
            powerAutoLoop = powerAutoLoop,
            balanceDisplayMode = balanceDisplayMode,
            balanceAutoLoop = balanceAutoLoop,
            autoLoopSeconds = autoLoopSeconds,
            headerSpeedMode = headerMode,
            headerSpeedCycleSeconds = headerSpeedSeconds,
            headerSpeedAvgSeconds = maxOf(1, headerSpeedSeconds / 2),
            showPageFp = fpEnabled,
            showPagePpp = pppEnabled,
            showPageBalanceCadence = showBalanceCadencePage,
            showPagePco = showPcoPage,
            showPagePosition = showPositionPage,
            showPageAvgPower = showAvgPowerPage,
            showPageNormalizedPower = showNormalizedPowerPage,
            showNowPp = showNowPp,
            showAvgPp = showAvgPp,
            showNowPpRange = showNowPpRange,
            showAvgPpRange = showAvgPpRange,
            showNowPpp = showNowPpp,
            showAvgPpp = showAvgPpp,
            showNowPppRange = showNowPppRange,
            showAvgPppRange = showAvgPppRange,
            pageTapRotation = pageTapRotation && !storedAutoLoop,
            pageRotationMode = if (storedAutoLoop) PageRotationMode.AUTO_LOOP else PageRotationMode.TAP,
            pageAutoLoop = storedAutoLoop,
            pageAutoLoopSeconds = autoLoopSeconds,
            manualPageIndex = getManualPageIndex(),
            bottomStripMetrics = bottomStripMetrics,
            hrAlertEnabled = hrAlertEnabled,
            hrMaxBpm = hrMaxBpm,
        )
    }

    fun phase4LDisplayConfig(): PhaseDisplayConfig {
        val headerMode = runCatching {
            HeaderSpeedMode.valueOf(sp.getString(KEY_HEADER_SPEED_MODE, HeaderSpeedMode.AUTO_LOOP.name) ?: HeaderSpeedMode.AUTO_LOOP.name)
        }.getOrDefault(HeaderSpeedMode.AUTO_LOOP)

        val storedAutoLoop = pageAutoLoop4L
        val fpEnabled = showNowPp4L || showAvgPp4L || showNowPpRange4L || showAvgPpRange4L
        val pppEnabled = showNowPpp4L || showAvgPpp4L || showNowPppRange4L || showAvgPppRange4L

        return PhaseDisplayConfig(
            ftpWatts = deviceUserFtpWatts,
            showCranks = showCranks4L,
            showEmbeddedRotaryInPhase = showEmbeddedRotaryInPhase,
            crankCenterMode = CrankCenterMode.LEFT_RIGHT,
            showLeftRightLabels = false,
            powerDialMode = powerDialMode4L,
            powerAutoLoop = powerAutoLoop4L,
            balanceDisplayMode = balanceDisplayMode4L,
            balanceAutoLoop = balanceAutoLoop4L,
            autoLoopSeconds = autoLoopSeconds4L,
            headerSpeedMode = headerMode,
            headerSpeedCycleSeconds = headerSpeedSeconds,
            headerSpeedAvgSeconds = maxOf(1, headerSpeedSeconds / 2),
            showPageFp = fpEnabled,
            showPagePpp = pppEnabled,
            showPageBalanceCadence = showBalanceCadencePage4L,
            showPagePco = showPcoPage4L,
            showPagePosition = showPositionPage4L,
            showPageAvgPower = showAvgPowerPage4L,
            showPageNormalizedPower = showNormalizedPowerPage4L,
            showNowPp = showNowPp4L,
            showAvgPp = showAvgPp4L,
            showNowPpRange = showNowPpRange4L,
            showAvgPpRange = showAvgPpRange4L,
            showNowPpp = showNowPpp4L,
            showAvgPpp = showAvgPpp4L,
            showNowPppRange = showNowPppRange4L,
            showAvgPppRange = showAvgPppRange4L,
            pageTapRotation = pageTapRotation4L && !storedAutoLoop,
            pageRotationMode = if (storedAutoLoop) PageRotationMode.AUTO_LOOP else PageRotationMode.TAP,
            pageAutoLoop = storedAutoLoop,
            pageAutoLoopSeconds = autoLoopSeconds4L,
            manualPageIndex = getManualPageIndex(),
            bottomStripMetrics = bottomStripMetrics,
            hrAlertEnabled = hrAlertEnabled,
            hrMaxBpm = hrMaxBpm,
        )
    }

    fun warningThresholds(): WarningThresholds = WarningThresholds(
        pcoEnabled = warnPcoEnabled,
        pcoLeftMaxMm = warnPcoLeftMaxMm,
        pcoRightMaxMm = warnPcoRightMaxMm,
        beepPcoEnabled = beepPcoEnabled,
        beepPcoTone = beepPcoTone,
        arcsEnabled = warnArcsEnabled,
        ppLeftTolerancePct = warnPpLeftTolerancePct,
        ppRightTolerancePct = warnPpRightTolerancePct,
        pppLeftTolerancePct = warnPppLeftTolerancePct,
        pppRightTolerancePct = warnPppRightTolerancePct,
        beepArcPpEnabled = beepArcPpEnabled,
        beepArcPppEnabled = beepArcPppEnabled,
        beepArcTone = beepArcTone,
        balanceEnabled = warnBalanceEnabled,
        balanceMaxImbalancePct = warnBalanceMaxImbalancePct,
        beepBalanceEnabled = beepBalanceEnabled,
        beepBalanceTone = beepBalanceTone,
        cadenceEnabled = warnCadenceEnabled,
        cadenceMinRpm = warnCadenceMinRpm,
        cadenceMaxRpm = warnCadenceMaxRpm,
        beepCadenceEnabled = beepCadenceEnabled,
        beepCadenceTone = beepCadenceTone,
    )

    fun getManualPageIndex(): Int = sp.getInt(KEY_MANUAL_PAGE_INDEX, 0).coerceAtLeast(0)

    fun advanceManualPage(totalPages: Int): Int {
        val safeTotal = maxOf(1, totalPages)
        val next = (getManualPageIndex() + 1) % safeTotal
        sp.edit().putInt(KEY_MANUAL_PAGE_INDEX, next).apply()
        return next
    }

    fun resetManualPage() {
        sp.edit().putInt(KEY_MANUAL_PAGE_INDEX, 0).apply()
    }

    companion object {
        private const val PREFS_NAME = "karoo_biomech_prefs"

        private const val KEY_BOTTOM_STRIP_METRICS = "bottom_strip_metrics"
        private const val KEY_HR_ALERT_ENABLED = "hr_alert_enabled"
        private const val KEY_HR_MAX_BPM = "hr_max_bpm"
        private const val KEY_FTP_WATTS = "ftp_watts"
        private const val KEY_CURRENT_RIDE_ID = "current_ride_id"
        private const val KEY_DEVICE_NUMBER = "device_number"
        private const val KEY_DEVICE_AUTO_LEARNED = "device_auto_learned"

        private const val KEY_SHOW_CRANKS = "show_cranks"
        private const val KEY_SHOW_EMBEDDED_ROTARY = "show_embedded_rotary"
        private const val KEY_CRANK_CENTER_MODE = "crank_center_mode"
        private const val KEY_SHOW_LR_LABELS = "show_lr_labels"
        private const val KEY_POWER_DIAL_MODE = "power_dial_mode"
        private const val KEY_POWER_AUTO_LOOP = "power_auto_loop"
        private const val KEY_BALANCE_DISPLAY_MODE = "balance_display_mode"
        private const val KEY_BALANCE_AUTO_LOOP = "balance_auto_loop"
        private const val KEY_AUTO_LOOP_SEC = "auto_loop_sec"
        private const val KEY_HEADER_SPEED_MODE = "header_speed_mode"
        private const val KEY_HEADER_SPEED_CYCLE_SEC = "header_speed_cycle_sec"
        private const val KEY_HEADER_SPEED_AVG_SEC = "header_speed_avg_sec"

        private const val KEY_PAGE_BAL_CAD = "show_page_bal_cad"
        private const val KEY_PAGE_PCO = "show_page_pco"
        private const val KEY_PAGE_POS = "show_page_pos"
        private const val KEY_PAGE_AVG_POWER = "show_page_avg_power"
        private const val KEY_PAGE_NP_POWER = "show_page_np_power"

        private const val KEY_SHOW_NOW_PP = "show_now_pp"
        private const val KEY_SHOW_AVG_PP = "show_avg_pp"
        private const val KEY_SHOW_NOW_PP_RANGE = "show_now_pp_range"
        private const val KEY_SHOW_AVG_PP_RANGE = "show_avg_pp_range"
        private const val KEY_SHOW_NOW_PPP = "show_now_ppp"
        private const val KEY_SHOW_AVG_PPP = "show_avg_ppp"
        private const val KEY_SHOW_NOW_PPP_RANGE = "show_now_ppp_range"
        private const val KEY_SHOW_AVG_PPP_RANGE = "show_avg_ppp_range"

        private const val KEY_PAGE_TAP_ROTATION = "page_tap_rotation"
        private const val KEY_PAGE_ROTATION_MODE = "page_rotation_mode"
        private const val KEY_PAGE_AUTO_LOOP = "page_auto_loop"
        private const val KEY_MANUAL_PAGE_INDEX = "manual_page_index"

        private const val KEY_WARN_PCO_ENABLED = "warn_pco_enabled"
        private const val KEY_PCO_LEFT_MAX_MM = "pco_left_max_mm"
        private const val KEY_PCO_RIGHT_MAX_MM = "pco_right_max_mm"
        private const val KEY_BEEP_PCO_ENABLED = "beep_pco_enabled"
        private const val KEY_BEEP_PCO_TONE = "beep_pco_tone"

        private const val KEY_WARN_ARCS_ENABLED = "warn_arcs_enabled"
        private const val KEY_PP_LEFT_TOL_PCT = "pp_left_tol_pct"
        private const val KEY_PP_RIGHT_TOL_PCT = "pp_right_tol_pct"
        private const val KEY_PPP_LEFT_TOL_PCT = "ppp_left_tol_pct"
        private const val KEY_PPP_RIGHT_TOL_PCT = "ppp_right_tol_pct"
        private const val KEY_BEEP_ARC_PP_ENABLED = "beep_arc_pp_enabled"
        private const val KEY_BEEP_ARC_PPP_ENABLED = "beep_arc_ppp_enabled"
        private const val KEY_BEEP_ARC_TONE = "beep_arc_tone"

        private const val KEY_WARN_BALANCE_ENABLED = "warn_balance_enabled"
        private const val KEY_BALANCE_MAX_IMB_PCT = "balance_max_imb_pct"
        private const val KEY_BEEP_BALANCE_ENABLED = "beep_balance_enabled"
        private const val KEY_BEEP_BALANCE_TONE = "beep_balance_tone"

        private const val KEY_WARN_CADENCE_ENABLED = "warn_cadence_enabled"
        private const val KEY_CADENCE_MIN_RPM = "cadence_min_rpm"
        private const val KEY_CADENCE_MAX_RPM = "cadence_max_rpm"
        private const val KEY_BEEP_CADENCE_ENABLED = "beep_cadence_enabled"
        private const val KEY_BEEP_CADENCE_TONE = "beep_cadence_tone"

        const val MAX_RECOMMENDED_4L_BLOCKS = PhaseDisplayConfig.MAX_RECOMMENDED_4L_BLOCKS

        fun getManualPageIndex(context: Context): Int = Prefs(context).getManualPageIndex()

        fun advanceManualPage(context: Context, totalPages: Int): Int =
            Prefs(context).advanceManualPage(totalPages)

        fun resetManualPage(context: Context) {
            Prefs(context).resetManualPage()
        }
    }
}