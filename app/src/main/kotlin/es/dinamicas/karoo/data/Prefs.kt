package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings

/** Modos principales del interior de los círculos en Ciclo Dinámico (mutuamente excluyentes). */
enum class CrankCenterMode {
    LEFT_RIGHT, // Muestra "I" y "D" si está activado
    POWER,      // 1) Inst. en ambos | 2) Inst. (izq) + Media (der) | 3) Inst. (izq) + NP (der)
    BALANCE,    // Equilibrio / balance entre pierna izquierda y derecha (% o W)
    PCO,        // PCO instantáneo (mm) por pierna con aviso en rojo independiente
    CADENCE,    // Cadencia instantánea (izq) + Cadencia media (der) en rpm
}

/** Submodos de Potencia. */
enum class PowerDialMode {
    INSTANT_BOTH,       // Potencia instantánea en ambos círculos
    INSTANT_AVG,        // Potencia instantánea (izq) + Potencia media (der)
    INSTANT_NORMALIZED, // Potencia instantánea (izq) + Normalizada (der)
}

/** Submodos de Equilibrio / Balance. */
enum class BalanceDisplayMode {
    PERCENT, // Porcentaje (%) por pierna
    WATTS,   // Potencia (W) desarrollada por cada pierna
}

/** Modo de visualización de velocidad en la cabecera. */
enum class HeaderSpeedMode(val label: String) {
    SPEED_ONLY("Velocidad"),
    AVG_SPEED_ONLY("Velocidad media"),
    AUTO_LOOP("Auto-loop (Vel / Media)"),
}

/** Perfiles diferenciados de pitido para distinguir cada tipo de alerta. */
enum class AlertToneProfile(val label: String) {
    OFF("Sin pitido"),
    TONE_A("Tono 1 · Doble corto"),
    TONE_B("Tono 2 · Ascendente"),
    TONE_C("Tono 3 · Pulso grave"),
    TONE_D("Tono 4 · Alerta aguda"),
}

/** Configuración granular del campo Ciclo Dinámico (6L) o Fase / Dinámica (4L). */
data class PhaseDisplayConfig(
    val showCranks: Boolean = true,
    val showLeftRightLabels: Boolean = true,
    val crankCenterMode: CrankCenterMode = CrankCenterMode.LEFT_RIGHT,
    val powerDialMode: PowerDialMode = PowerDialMode.INSTANT_BOTH,
    val balanceDisplayMode: BalanceDisplayMode = BalanceDisplayMode.PERCENT,
    val powerAutoLoop: Boolean = false,
    val balanceAutoLoop: Boolean = false,
    val pageTapRotation: Boolean = true,
    val pageAutoLoop: Boolean = false,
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
    val showPcoPage: Boolean = true,
    val showBalanceCadencePage: Boolean = true,
    val showPositionPage: Boolean = true,
) {
    val activeMetricBlocksCount: Int
        get() = listOf(showNowPp, showNowPpp, showAvgPp, showAvgPpp).count { it }

    companion object {
        const val DEFAULT_FTP_WATTS = 278
        const val DEFAULT_AUTO_LOOP_SECONDS = 5
        const val DEFAULT_HEADER_SPEED_CYCLE_SECONDS = 60
        const val DEFAULT_HEADER_SPEED_AVG_SECONDS = 8
        const val MAX_RECOMMENDED_4L_BLOCKS = 2
    }
}

/** Umbrales de aviso y configuración de pitidos diferenciados. */
data class WarningThresholds(
    val pcoEnabled: Boolean = true,
    val pcoLeftMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val pcoRightMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val arcsEnabled: Boolean = true,
    val ppLeftTolerancePct: Int = DEFAULT_PP_TOLERANCE_PCT,
    val ppRightTolerancePct: Int = DEFAULT_PP_TOLERANCE_PCT,
    val pppLeftTolerancePct: Int = DEFAULT_PPP_TOLERANCE_PCT,
    val pppRightTolerancePct: Int = DEFAULT_PPP_TOLERANCE_PCT,
    val balanceEnabled: Boolean = true,
    val balanceMaxImbalancePct: Int = DEFAULT_BALANCE_MAX_IMBALANCE_PCT,
    val cadenceEnabled: Boolean = true,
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
        const val STANDARD_PP_MIN_DEG = 170.0
        const val STANDARD_PP_MAX_DEG = 210.0
        const val DEFAULT_PP_TOLERANCE_PCT = 15

        const val STANDARD_PPP_MIN_DEG = 45.0
        const val STANDARD_PPP_MAX_DEG = 85.0
        const val DEFAULT_PPP_TOLERANCE_PCT = 25

        const val DEFAULT_BALANCE_MAX_IMBALANCE_PCT = 4
        const val DEFAULT_CADENCE_MIN_RPM = 75
        const val DEFAULT_CADENCE_MAX_RPM = 105
    }
}

/** Ajustes de KAROO BIOMECH. */
class Prefs(context: Context) {
    private val appContext: Context = context.applicationContext
    private val sp: SharedPreferences =
        appContext.getSharedPreferences("dinamicas_v2", Context.MODE_PRIVATE)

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

    var pageTapRotation: Boolean
        get() = sp.getBoolean(KEY_PAGE_TAP_ROTATION, !pageAutoLoop)
        set(v) = sp.edit().putBoolean(KEY_PAGE_TAP_ROTATION, v).apply()

    var pageAutoLoop: Boolean
        get() = sp.getBoolean(KEY_PAGE_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_PAGE_AUTO_LOOP, v).apply()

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

    /** Obtiene el FTP configurado en el dispositivo para el usuario; si el sistema no expone ninguno, usa el valor guardado. */
    val deviceUserFtpWatts: Int
        get() {
            val keys = listOf(
                "user_ftp",
                "ftp",
                "functional_threshold_power",
                "cycling_ftp",
                "hammerhead_ftp",
                "karoo_ftp",
            )
            for (k in keys) {
                val sysInt = runCatching { Settings.System.getInt(appContext.contentResolver, k, -1) }.getOrDefault(-1)
                if (sysInt in 50..700) {
                    sp.edit().putInt(KEY_FTP_WATTS, sysInt).apply()
                    return sysInt
                }
                val secInt = runCatching { Settings.Secure.getInt(appContext.contentResolver, k, -1) }.getOrDefault(-1)
                if (secInt in 50..700) {
                    sp.edit().putInt(KEY_FTP_WATTS, secInt).apply()
                    return secInt
                }
                val globInt = runCatching { Settings.Global.getInt(appContext.contentResolver, k, -1) }.getOrDefault(-1)
                if (globInt in 50..700) {
                    sp.edit().putInt(KEY_FTP_WATTS, globInt).apply()
                    return globInt
                }
            }
            return sp.getInt(KEY_FTP_WATTS, PhaseDisplayConfig.DEFAULT_FTP_WATTS).coerceIn(50, 700)
        }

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

    var showPcoPage: Boolean
        get() = sp.getBoolean(KEY_SHOW_PCO_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_PCO_PAGE, v).apply()

    var showBalanceCadencePage: Boolean
        get() = sp.getBoolean(KEY_SHOW_BAL_CAD_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_BAL_CAD_PAGE, v).apply()

    var showPositionPage: Boolean
        get() = sp.getBoolean(KEY_SHOW_POS_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_SHOW_POS_PAGE, v).apply()

    var showCranks4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_CRANKS, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_CRANKS, v).apply()

    var showLeftRightLabels4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_LR_LABELS, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_LR_LABELS, v).apply()

    var crankCenterMode4L: CrankCenterMode
        get() {
            val raw = sp.getString(KEY_4L_CRANK_CENTER_MODE, CrankCenterMode.LEFT_RIGHT.name)
            return runCatching { CrankCenterMode.valueOf(raw ?: CrankCenterMode.LEFT_RIGHT.name) }
                .getOrDefault(CrankCenterMode.LEFT_RIGHT)
        }
        set(v) = sp.edit().putString(KEY_4L_CRANK_CENTER_MODE, v.name).apply()

    var powerDialMode4L: PowerDialMode
        get() {
            val raw = sp.getString(KEY_4L_POWER_DIAL_MODE, PowerDialMode.INSTANT_BOTH.name)
            return runCatching { PowerDialMode.valueOf(raw ?: PowerDialMode.INSTANT_BOTH.name) }
                .getOrDefault(PowerDialMode.INSTANT_BOTH)
        }
        set(v) = sp.edit().putString(KEY_4L_POWER_DIAL_MODE, v.name).apply()

    var balanceDisplayMode4L: BalanceDisplayMode
        get() {
            val raw = sp.getString(KEY_4L_BALANCE_DISPLAY_MODE, BalanceDisplayMode.PERCENT.name)
            return runCatching { BalanceDisplayMode.valueOf(raw ?: BalanceDisplayMode.PERCENT.name) }
                .getOrDefault(BalanceDisplayMode.PERCENT)
        }
        set(v) = sp.edit().putString(KEY_4L_BALANCE_DISPLAY_MODE, v.name).apply()

    var powerAutoLoop4L: Boolean
        get() = sp.getBoolean(KEY_4L_POWER_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_4L_POWER_AUTO_LOOP, v).apply()

    var balanceAutoLoop4L: Boolean
        get() = sp.getBoolean(KEY_4L_BALANCE_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_4L_BALANCE_AUTO_LOOP, v).apply()

    var pageTapRotation4L: Boolean
        get() = sp.getBoolean(KEY_4L_PAGE_TAP_ROTATION, !pageAutoLoop4L)
        set(v) = sp.edit().putBoolean(KEY_4L_PAGE_TAP_ROTATION, v).apply()

    var pageAutoLoop4L: Boolean
        get() = sp.getBoolean(KEY_4L_PAGE_AUTO_LOOP, false)
        set(v) = sp.edit().putBoolean(KEY_4L_PAGE_AUTO_LOOP, v).apply()

    var autoLoopSeconds4L: Int
        get() = sp.getInt(KEY_4L_AUTO_LOOP_SECONDS, PhaseDisplayConfig.DEFAULT_AUTO_LOOP_SECONDS).coerceIn(2, 60)
        set(v) = sp.edit().putInt(KEY_4L_AUTO_LOOP_SECONDS, v.coerceIn(2, 60)).apply()

    var showNowPp4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_NOW_PP, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_NOW_PP, v).apply()

    var showNowPpRange4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_NOW_PP_RANGE, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_NOW_PP_RANGE, v).apply()

    var showNowPpp4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_NOW_PPP, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_NOW_PPP, v).apply()

    var showNowPppRange4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_NOW_PPP_RANGE, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_NOW_PPP_RANGE, v).apply()

    var showAvgPp4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_AVG_PP, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_AVG_PP, v).apply()

    var showAvgPpRange4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_AVG_PP_RANGE, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_AVG_PP_RANGE, v).apply()

    var showAvgPpp4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_AVG_PPP, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_AVG_PPP, v).apply()

    var showAvgPppRange4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_AVG_PPP_RANGE, false)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_AVG_PPP_RANGE, v).apply()

    var showPcoPage4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_PCO_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_PCO_PAGE, v).apply()

    var showBalanceCadencePage4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_BAL_CAD_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_BAL_CAD_PAGE, v).apply()

    var showPositionPage4L: Boolean
        get() = sp.getBoolean(KEY_4L_SHOW_POS_PAGE, true)
        set(v) = sp.edit().putBoolean(KEY_4L_SHOW_POS_PAGE, v).apply()

    var warnPcoEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_PCO_ON, true)
        set(v) = sp.edit().putBoolean(KEY_WARN_PCO_ON, v).apply()

    var warnPcoLeftMaxMm: Int
        get() = sp.getInt(KEY_WARN_PCO_L_MM, sp.getInt(KEY_WARN_PCO_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PCO_L_MM, v.coerceAtLeast(0)).apply()

    var warnPcoRightMaxMm: Int
        get() = sp.getInt(KEY_WARN_PCO_R_MM, sp.getInt(KEY_WARN_PCO_MM, WarningThresholds.DEFAULT_PCO_MAX_MM)).coerceAtLeast(0)
        set(v) = sp.edit().putInt(KEY_WARN_PCO_R_MM, v.coerceAtLeast(0)).apply()

    var warnArcsEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_ARCS_ON, true)
        set(v) = sp.edit().putBoolean(KEY_WARN_ARCS_ON, v).apply()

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

    var warnBalanceEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_BAL_ON, true)
        set(v) = sp.edit().putBoolean(KEY_WARN_BAL_ON, v).apply()

    var warnBalanceMaxImbalancePct: Int
        get() = sp.getInt(KEY_WARN_BALANCE_PCT, WarningThresholds.DEFAULT_BALANCE_MAX_IMBALANCE_PCT).coerceIn(0, 30)
        set(v) = sp.edit().putInt(KEY_WARN_BALANCE_PCT, v.coerceIn(0, 30)).apply()

    var warnCadenceEnabled: Boolean
        get() = sp.getBoolean(KEY_WARN_CAD_ON, true)
        set(v) = sp.edit().putBoolean(KEY_WARN_CAD_ON, v).apply()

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
        pageTapRotation = pageTapRotation,
        pageAutoLoop = pageAutoLoop,
        autoLoopSeconds = autoLoopSeconds,
        headerSpeedMode = headerSpeedMode,
        headerSpeedCycleSeconds = headerSpeedCycleSeconds,
        headerSpeedAvgSeconds = headerSpeedAvgSeconds,
        ftpWatts = deviceUserFtpWatts,
        showNowPp = showNowPp,
        showNowPpRange = showNowPpRange,
        showNowPpp = showNowPpp,
        showNowPppRange = showNowPppRange,
        showAvgPp = showAvgPp,
        showAvgPpRange = showAvgPpRange,
        showAvgPpp = showAvgPpp,
        showAvgPppRange = showAvgPppRange,
        showPcoPage = showPcoPage,
        showBalanceCadencePage = showBalanceCadencePage,
        showPositionPage = showPositionPage,
    )

    fun phase4LDisplayConfig(): PhaseDisplayConfig = PhaseDisplayConfig(
        showCranks = showCranks4L,
        showLeftRightLabels = showLeftRightLabels4L,
        crankCenterMode = crankCenterMode4L,
        powerDialMode = powerDialMode4L,
        balanceDisplayMode = balanceDisplayMode4L,
        powerAutoLoop = powerAutoLoop4L,
        balanceAutoLoop = balanceAutoLoop4L,
        pageTapRotation = pageTapRotation4L,
        pageAutoLoop = pageAutoLoop4L,
        autoLoopSeconds = autoLoopSeconds4L,
        headerSpeedMode = headerSpeedMode,
        headerSpeedCycleSeconds = headerSpeedCycleSeconds,
        headerSpeedAvgSeconds = headerSpeedAvgSeconds,
        ftpWatts = deviceUserFtpWatts,
        showNowPp = showNowPp4L,
        showNowPpRange = showNowPpRange4L,
        showNowPpp = showNowPpp4L,
        showNowPppRange = showNowPppRange4L,
        showAvgPp = showAvgPp4L,
        showAvgPpRange = showAvgPpRange4L,
        showAvgPpp = showAvgPpp4L,
        showAvgPppRange = showAvgPppRange4L,
        showPcoPage = showPcoPage4L,
        showBalanceCadencePage = showBalanceCadencePage4L,
        showPositionPage = showPositionPage4L,
    )

    fun warningThresholds(): WarningThresholds = WarningThresholds(
        pcoEnabled = warnPcoEnabled,
        pcoLeftMaxMm = warnPcoLeftMaxMm,
        pcoRightMaxMm = warnPcoRightMaxMm,
        arcsEnabled = warnArcsEnabled,
        ppLeftTolerancePct = warnPpLeftTolerancePct,
        ppRightTolerancePct = warnPpRightTolerancePct,
        pppLeftTolerancePct = warnPppLeftTolerancePct,
        pppRightTolerancePct = warnPppRightTolerancePct,
        balanceEnabled = warnBalanceEnabled,
        balanceMaxImbalancePct = warnBalanceMaxImbalancePct,
        cadenceEnabled = warnCadenceEnabled,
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
        private const val KEY_PAGE_TAP_ROTATION = "phase_page_tap_rotation"
        private const val KEY_PAGE_AUTO_LOOP = "phase_page_auto_loop"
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
        private const val KEY_SHOW_PCO_PAGE = "phase_show_pco_page"
        private const val KEY_SHOW_BAL_CAD_PAGE = "phase_show_bal_cad_page"
        private const val KEY_SHOW_POS_PAGE = "phase_show_pos_page"

        private const val KEY_4L_SHOW_CRANKS = "p4l_show_cranks"
        private const val KEY_4L_SHOW_LR_LABELS = "p4l_show_lr_labels"
        private const val KEY_4L_CRANK_CENTER_MODE = "p4l_crank_center_mode"
        private const val KEY_4L_POWER_DIAL_MODE = "p4l_power_dial_mode"
        private const val KEY_4L_BALANCE_DISPLAY_MODE = "p4l_balance_display_mode"
        private const val KEY_4L_POWER_AUTO_LOOP = "p4l_power_auto_loop"
        private const val KEY_4L_BALANCE_AUTO_LOOP = "p4l_balance_auto_loop"
        private const val KEY_4L_PAGE_TAP_ROTATION = "p4l_page_tap_rotation"
        private const val KEY_4L_PAGE_AUTO_LOOP = "p4l_page_auto_loop"
        private const val KEY_4L_AUTO_LOOP_SECONDS = "p4l_auto_loop_seconds"
        private const val KEY_4L_SHOW_NOW_PP = "p4l_show_now_pp"
        private const val KEY_4L_SHOW_NOW_PP_RANGE = "p4l_show_now_pp_range"
        private const val KEY_4L_SHOW_NOW_PPP = "p4l_show_now_ppp"
        private const val KEY_4L_SHOW_NOW_PPP_RANGE = "p4l_show_now_ppp_range"
        private const val KEY_4L_SHOW_AVG_PP = "p4l_show_avg_pp"
        private const val KEY_4L_SHOW_AVG_PP_RANGE = "p4l_show_avg_pp_range"
        private const val KEY_4L_SHOW_AVG_PPP = "p4l_show_avg_ppp"
        private const val KEY_4L_SHOW_AVG_PPP_RANGE = "p4l_show_avg_ppp_range"
        private const val KEY_4L_SHOW_PCO_PAGE = "p4l_show_pco_page"
        private const val KEY_4L_SHOW_BAL_CAD_PAGE = "p4l_show_bal_cad_page"
        private const val KEY_4L_SHOW_POS_PAGE = "p4l_show_pos_page"

        private const val KEY_WARN_PCO_ON = "warn_pco_enabled"
        private const val KEY_WARN_PCO_MM = "warn_pco_max_mm"
        private const val KEY_WARN_ARCS_ON = "warn_arcs_enabled"
        private const val KEY_WARN_PP_PCT = "warn_pp_tolerance_pct"
        private const val KEY_WARN_PPP_PCT = "warn_ppp_tolerance_pct"

        private const val KEY_WARN_PCO_L_MM = "warn_pco_l_max_mm"
        private const val KEY_WARN_PCO_R_MM = "warn_pco_r_max_mm"
        private const val KEY_WARN_PP_L_PCT = "warn_pp_l_tolerance_pct"
        private const val KEY_WARN_PP_R_PCT = "warn_pp_r_tolerance_pct"
        private const val KEY_WARN_PPP_L_PCT = "warn_ppp_l_tolerance_pct"
        private const val KEY_WARN_PPP_R_PCT = "warn_ppp_r_tolerance_pct"

        private const val KEY_WARN_BAL_ON = "warn_balance_enabled"
        private const val KEY_WARN_BALANCE_PCT = "warn_balance_max_imbalance_pct"
        private const val KEY_WARN_CAD_ON = "warn_cadence_enabled"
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