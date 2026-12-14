package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences

enum class HeaderSpeedMode {
    SPEED_ONLY,
    AVG_SPEED_ONLY,
    AUTO_LOOP,
}

enum class CrankCenterMode {
    POWER,
    BALANCE,
    PCO,
    CADENCE,
    LEFT_RIGHT,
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

data class PhaseDisplayConfig(
    val showCranks: Boolean = true,
    val crankCenterMode: CrankCenterMode = CrankCenterMode.POWER,
    val showLeftRightLabels: Boolean = true,
    val powerDialMode: PowerDialMode = PowerDialMode.INSTANT_BOTH,
    val powerAutoLoop: Boolean = false,
    val balanceDisplayMode: BalanceDisplayMode = BalanceDisplayMode.PERCENT,
    val balanceAutoLoop: Boolean = false,
    val autoLoopSeconds: Int = 4,
    val headerSpeedMode: HeaderSpeedMode = HeaderSpeedMode.AUTO_LOOP,
    val headerSpeedCycleSeconds: Int = 12,
    val headerSpeedAvgSeconds: Int = 3,
    val showPageFp: Boolean = true,
    val showPagePpp: Boolean = true,
    val showPageBalanceCadence: Boolean = true,
    val showPagePco: Boolean = true,
    val showPagePosition: Boolean = true,
    val showNowPp: Boolean = true,
    val showAvgPp: Boolean = true,
    val showNowPpRange: Boolean = true,
    val showAvgPpRange: Boolean = false,
    val showNowPpp: Boolean = true,
    val showAvgPpp: Boolean = true,
    val showNowPppRange: Boolean = true,
    val showAvgPppRange: Boolean = false,
    val pageRotationMode: PageRotationMode = PageRotationMode.TAP,
    val pageAutoLoopSeconds: Int = 5,
    val manualPageIndex: Int = 0,
)

data class WarningThresholds(
    val pcoAlertEnabled: Boolean = true,
    val pcoLeftMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val pcoRightMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val phaseAlertEnabled: Boolean = true,
    val ppLeftTolerancePct: Int = 15,
    val ppRightTolerancePct: Int = 15,
    val pppLeftTolerancePct: Int = 15,
    val pppRightTolerancePct: Int = 15,
    val balanceAlertEnabled: Boolean = true,
    val balanceMaxImbalancePct: Int = 6,
    val cadenceAlertEnabled: Boolean = true,
    val cadenceMinRpm: Int = 70,
    val cadenceMaxRpm: Int = 110,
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

    fun phaseDisplayConfig(): PhaseDisplayConfig {
        val headerMode = runCatching {
            HeaderSpeedMode.valueOf(sp.getString(KEY_HEADER_SPEED_MODE, HeaderSpeedMode.AUTO_LOOP.name) ?: HeaderSpeedMode.AUTO_LOOP.name)
        }.getOrDefault(HeaderSpeedMode.AUTO_LOOP)

        val centerMode = runCatching {
            CrankCenterMode.valueOf(sp.getString(KEY_CRANK_CENTER_MODE, CrankCenterMode.POWER.name) ?: CrankCenterMode.POWER.name)
        }.getOrDefault(CrankCenterMode.POWER)

        val powerMode = runCatching {
            PowerDialMode.valueOf(sp.getString(KEY_POWER_DIAL_MODE, PowerDialMode.INSTANT_BOTH.name) ?: PowerDialMode.INSTANT_BOTH.name)
        }.getOrDefault(PowerDialMode.INSTANT_BOTH)

        val balanceMode = runCatching {
            BalanceDisplayMode.valueOf(sp.getString(KEY_BALANCE_DISPLAY_MODE, BalanceDisplayMode.PERCENT.name) ?: BalanceDisplayMode.PERCENT.name)
        }.getOrDefault(BalanceDisplayMode.PERCENT)

        val rotationMode = runCatching {
            PageRotationMode.valueOf(sp.getString(KEY_PAGE_ROTATION_MODE, PageRotationMode.TAP.name) ?: PageRotationMode.TAP.name)
        }.getOrDefault(PageRotationMode.TAP)

        return PhaseDisplayConfig(
            showCranks = sp.getBoolean(KEY_SHOW_CRANKS, true),
            crankCenterMode = centerMode,
            showLeftRightLabels = sp.getBoolean(KEY_SHOW_LR_LABELS, true),
            powerDialMode = powerMode,
            powerAutoLoop = sp.getBoolean(KEY_POWER_AUTO_LOOP, false),
            balanceDisplayMode = balanceMode,
            balanceAutoLoop = sp.getBoolean(KEY_BALANCE_AUTO_LOOP, false),
            autoLoopSeconds = sp.getInt(KEY_AUTO_LOOP_SEC, 4).coerceAtLeast(2),
            headerSpeedMode = headerMode,
            headerSpeedCycleSeconds = sp.getInt(KEY_HEADER_SPEED_CYCLE_SEC, 12).coerceAtLeast(10),
            headerSpeedAvgSeconds = sp.getInt(KEY_HEADER_SPEED_AVG_SEC, 3).coerceAtLeast(2),
            showPageFp = sp.getBoolean(KEY_PAGE_FP, true),
            showPagePpp = sp.getBoolean(KEY_PAGE_PPP, true),
            showPageBalanceCadence = sp.getBoolean(KEY_PAGE_BAL_CAD, true),
            showPagePco = sp.getBoolean(KEY_PAGE_PCO, true),
            showPagePosition = sp.getBoolean(KEY_PAGE_POS, true),
            showNowPp = sp.getBoolean(KEY_SHOW_NOW_PP, true),
            showAvgPp = sp.getBoolean(KEY_SHOW_AVG_PP, true),
            showNowPpRange = sp.getBoolean(KEY_SHOW_NOW_PP_RANGE, true),
            showAvgPpRange = sp.getBoolean(KEY_SHOW_AVG_PP_RANGE, false),
            showNowPpp = sp.getBoolean(KEY_SHOW_NOW_PPP, true),
            showAvgPpp = sp.getBoolean(KEY_SHOW_AVG_PPP, true),
            showNowPppRange = sp.getBoolean(KEY_SHOW_NOW_PPP_RANGE, true),
            showAvgPppRange = sp.getBoolean(KEY_SHOW_AVG_PPP_RANGE, false),
            pageRotationMode = rotationMode,
            pageAutoLoopSeconds = sp.getInt(KEY_PAGE_AUTO_LOOP_SEC, 5).coerceAtLeast(2),
            manualPageIndex = sp.getInt(KEY_MANUAL_PAGE_INDEX, 0).coerceAtLeast(0),
        )
    }

    fun savePhaseDisplayConfig(config: PhaseDisplayConfig) {
        sp.edit()
            .putBoolean(KEY_SHOW_CRANKS, config.showCranks)
            .putString(KEY_CRANK_CENTER_MODE, config.crankCenterMode.name)
            .putBoolean(KEY_SHOW_LR_LABELS, config.showLeftRightLabels)
            .putString(KEY_POWER_DIAL_MODE, config.powerDialMode.name)
            .putBoolean(KEY_POWER_AUTO_LOOP, config.powerAutoLoop)
            .putString(KEY_BALANCE_DISPLAY_MODE, config.balanceDisplayMode.name)
            .putBoolean(KEY_BALANCE_AUTO_LOOP, config.balanceAutoLoop)
            .putInt(KEY_AUTO_LOOP_SEC, config.autoLoopSeconds.coerceAtLeast(2))
            .putString(KEY_HEADER_SPEED_MODE, config.headerSpeedMode.name)
            .putInt(KEY_HEADER_SPEED_CYCLE_SEC, config.headerSpeedCycleSeconds.coerceAtLeast(10))
            .putInt(KEY_HEADER_SPEED_AVG_SEC, config.headerSpeedAvgSeconds.coerceAtLeast(2))
            .putBoolean(KEY_PAGE_FP, config.showPageFp)
            .putBoolean(KEY_PAGE_PPP, config.showPagePpp)
            .putBoolean(KEY_PAGE_BAL_CAD, config.showPageBalanceCadence)
            .putBoolean(KEY_PAGE_PCO, config.showPagePco)
            .putBoolean(KEY_PAGE_POS, config.showPagePosition)
            .putBoolean(KEY_SHOW_NOW_PP, config.showNowPp)
            .putBoolean(KEY_SHOW_AVG_PP, config.showAvgPp)
            .putBoolean(KEY_SHOW_NOW_PP_RANGE, config.showNowPpRange)
            .putBoolean(KEY_SHOW_AVG_PP_RANGE, config.showAvgPpRange)
            .putBoolean(KEY_SHOW_NOW_PPP, config.showNowPpp)
            .putBoolean(KEY_SHOW_AVG_PPP, config.showAvgPpp)
            .putBoolean(KEY_SHOW_NOW_PPP_RANGE, config.showNowPppRange)
            .putBoolean(KEY_SHOW_AVG_PPP_RANGE, config.showAvgPppRange)
            .putString(KEY_PAGE_ROTATION_MODE, config.pageRotationMode.name)
            .putInt(KEY_PAGE_AUTO_LOOP_SEC, config.pageAutoLoopSeconds.coerceAtLeast(2))
            .putInt(KEY_MANUAL_PAGE_INDEX, config.manualPageIndex.coerceAtLeast(0))
            .apply()
    }

    fun warningThresholds(): WarningThresholds = WarningThresholds(
        pcoAlertEnabled = sp.getBoolean(KEY_ALERT_PCO_ENABLED, true),
        pcoLeftMaxMm = sp.getInt(KEY_PCO_LEFT_MAX_MM, WarningThresholds.DEFAULT_PCO_MAX_MM),
        pcoRightMaxMm = sp.getInt(KEY_PCO_RIGHT_MAX_MM, WarningThresholds.DEFAULT_PCO_MAX_MM),
        phaseAlertEnabled = sp.getBoolean(KEY_ALERT_PHASE_ENABLED, true),
        ppLeftTolerancePct = sp.getInt(KEY_PP_LEFT_TOL_PCT, 15),
        ppRightTolerancePct = sp.getInt(KEY_PP_RIGHT_TOL_PCT, 15),
        pppLeftTolerancePct = sp.getInt(KEY_PPP_LEFT_TOL_PCT, 15),
        pppRightTolerancePct = sp.getInt(KEY_PPP_RIGHT_TOL_PCT, 15),
        balanceAlertEnabled = sp.getBoolean(KEY_ALERT_BALANCE_ENABLED, true),
        balanceMaxImbalancePct = sp.getInt(KEY_BALANCE_MAX_IMB_PCT, 6),
        cadenceAlertEnabled = sp.getBoolean(KEY_ALERT_CADENCE_ENABLED, true),
        cadenceMinRpm = sp.getInt(KEY_CADENCE_MIN_RPM, 70),
        cadenceMaxRpm = sp.getInt(KEY_CADENCE_MAX_RPM, 110),
    )

    fun saveWarningThresholds(thresholds: WarningThresholds) {
        sp.edit()
            .putBoolean(KEY_ALERT_PCO_ENABLED, thresholds.pcoAlertEnabled)
            .putInt(KEY_PCO_LEFT_MAX_MM, thresholds.pcoLeftMaxMm)
            .putInt(KEY_PCO_RIGHT_MAX_MM, thresholds.pcoRightMaxMm)
            .putBoolean(KEY_ALERT_PHASE_ENABLED, thresholds.phaseAlertEnabled)
            .putInt(KEY_PP_LEFT_TOL_PCT, thresholds.ppLeftTolerancePct)
            .putInt(KEY_PP_RIGHT_TOL_PCT, thresholds.ppRightTolerancePct)
            .putInt(KEY_PPP_LEFT_TOL_PCT, thresholds.pppLeftTolerancePct)
            .putInt(KEY_PPP_RIGHT_TOL_PCT, thresholds.pppRightTolerancePct)
            .putBoolean(KEY_ALERT_BALANCE_ENABLED, thresholds.balanceAlertEnabled)
            .putInt(KEY_BALANCE_MAX_IMB_PCT, thresholds.balanceMaxImbalancePct)
            .putBoolean(KEY_ALERT_CADENCE_ENABLED, thresholds.cadenceAlertEnabled)
            .putInt(KEY_CADENCE_MIN_RPM, thresholds.cadenceMinRpm)
            .putInt(KEY_CADENCE_MAX_RPM, thresholds.cadenceMaxRpm)
            .apply()
    }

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

        private const val KEY_SHOW_CRANKS = "show_cranks"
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

        private const val KEY_PAGE_FP = "show_page_fp"
        private const val KEY_PAGE_PPP = "show_page_ppp"
        private const val KEY_PAGE_BAL_CAD = "show_page_bal_cad"
        private const val KEY_PAGE_PCO = "show_page_pco"
        private const val KEY_PAGE_POS = "show_page_pos"

        private const val KEY_SHOW_NOW_PP = "show_now_pp"
        private const val KEY_SHOW_AVG_PP = "show_avg_pp"
        private const val KEY_SHOW_NOW_PP_RANGE = "show_now_pp_range"
        private const val KEY_SHOW_AVG_PP_RANGE = "show_avg_pp_range"
        private const val KEY_SHOW_NOW_PPP = "show_now_ppp"
        private const val KEY_SHOW_AVG_PPP = "show_avg_ppp"
        private const val KEY_SHOW_NOW_PPP_RANGE = "show_now_ppp_range"
        private const val KEY_SHOW_AVG_PPP_RANGE = "show_avg_ppp_range"

        private const val KEY_PAGE_ROTATION_MODE = "page_rotation_mode"
        private const val KEY_PAGE_AUTO_LOOP_SEC = "page_auto_loop_sec"
        private const val KEY_MANUAL_PAGE_INDEX = "manual_page_index"

        private const val KEY_ALERT_PCO_ENABLED = "alert_pco_enabled"
        private const val KEY_PCO_LEFT_MAX_MM = "pco_left_max_mm"
        private const val KEY_PCO_RIGHT_MAX_MM = "pco_right_max_mm"
        private const val KEY_ALERT_PHASE_ENABLED = "alert_phase_enabled"
        private const val KEY_PP_LEFT_TOL_PCT = "pp_left_tol_pct"
        private const val KEY_PP_RIGHT_TOL_PCT = "pp_right_tol_pct"
        private const val KEY_PPP_LEFT_TOL_PCT = "ppp_left_tol_pct"
        private const val KEY_PPP_RIGHT_TOL_PCT = "ppp_right_tol_pct"
        private const val KEY_ALERT_BALANCE_ENABLED = "alert_balance_enabled"
        private const val KEY_BALANCE_MAX_IMB_PCT = "balance_max_imb_pct"
        private const val KEY_ALERT_CADENCE_ENABLED = "alert_cadence_enabled"
        private const val KEY_CADENCE_MIN_RPM = "cadence_min_rpm"
        private const val KEY_CADENCE_MAX_RPM = "cadence_max_rpm"

        fun getManualPageIndex(context: Context): Int = Prefs(context).getManualPageIndex()

        fun advanceManualPage(context: Context, totalPages: Int): Int =
            Prefs(context).advanceManualPage(totalPages)

        fun resetManualPage(context: Context) {
            Prefs(context).resetManualPage()
        }
    }
}