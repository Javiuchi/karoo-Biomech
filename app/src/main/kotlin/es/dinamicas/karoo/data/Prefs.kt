package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import java.util.Locale

enum class PowerSecondaryMode { NONE, ONE_FTP_PCT, ONE_ZONE, TWO_BOTH }

enum class ArcSecondaryMode { NONE, ONE_AVG, ONE_LENGTH, TWO_BOTH }

enum class AngleDisplayMode { BOTH, PP_ONLY, PPP_ONLY, NONE }

enum class PageRotationMode { MANUAL_TAP, AUTO_LOOP }

enum class DynamicCycleStyle { MINIMAL_ARC, FILLED_SECTOR, CONCENTRIC_HALO }

enum class RideProfile(
    val key: String,
    val badgeEs: String,
    val badgeEn: String,
) {
    INDOOR("indoor", "ROD", "ROLL"),
    ROAD("road", "CAR", "ROAD"),
    GRAVEL("gravel", "GRV", "GRVL"),
    MTB("mtb", "MTB", "MTB");

    fun label(es: Boolean): String = when (this) {
        INDOOR -> if (es) "Rodillo" else "Indoor"
        ROAD -> if (es) "Carretera" else "Road"
        GRAVEL -> "Gravel"
        MTB -> "MTB"
    }

    fun badge(es: Boolean): String = if (es) badgeEs else badgeEn

    fun next(): RideProfile = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): RideProfile =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ROAD
    }
}

enum class AlertToneProfile(val label: String) {
    OFF("Sin tono"),
    TONE_A("Tono A · Doble agudo"),
    TONE_B("Tono B · Ascendente"),
    TONE_C("Tono C · Grave largo"),
    TONE_D("Tono D · Triple pulso"),
    TONE_E("Tono E · Campana corta"),
    TONE_F("Tono F · Aviso escalonado"),
    TONE_G("Tono G · Doble alarma"),
    TONE_H("Tono H · Descendente"),
    TONE_I("Tono I · Largo-corto"),
    TONE_J("Tono J · Ráfaga rápida"),
}

enum class DynamicFieldId(val title: String, val boxHeader: String) {
    BALANCE("Balance / Equilibrio", "BALANCE (IZQ / DER)"),
    PCO("PCO (Centro de offset)", "PCO (IZQ / DER)"),
    SMOOTHNESS("Suavidad de pedaleo", "SUAVIDAD (IZQ / DER)"),
    TORQUE_EFFICIENCY("Eficiencia del par", "EFICIENCIA PAR (IZQ / DER)"),
    POWER_PHASE("Fase de potencia (FP)", "FASE POTENCIA (IZQ / DER)"),
    PEAK_POWER_PHASE("Pico de potencia (PPP)", "PICO POTENCIA (IZQ / DER)");

    companion object {
        val DEFAULT_ORDER: List<DynamicFieldId> = entries.toList()
        val DEFAULT_ENABLED: Set<DynamicFieldId> = entries.toSet()
    }
}

enum class BottomStripMetricGroup(val title: String) {
    POWER("Potencia"),
    CADENCE("Cadencia"),
    POSITION("Posición y cinemática"),
    HEART_RATE("Frecuencia cardíaca"),
    SPEED("Velocidad"),
    DISTANCE("Distancia"),
    ELEVATION("Pendiente y altitud"),
    OTHER("Otros"),
}

enum class BottomStripMetric(
    val tag: String,
    val label: String,
    val unit: String,
    val group: BottomStripMetricGroup,
) {
    POWER("POT", "Potencia instantánea", "W", BottomStripMetricGroup.POWER),
    POWER_3S("P3S", "Potencia 3 s", "W", BottomStripMetricGroup.POWER),
    AVG_POWER("PMED", "Potencia media", "W", BottomStripMetricGroup.POWER),
    MAX_POWER("PMAX", "Potencia máxima", "W", BottomStripMetricGroup.POWER),
    NORM_POWER("NP", "Potencia normalizada", "W", BottomStripMetricGroup.POWER),
    FTP_PCT("FTP", "% FTP", "%", BottomStripMetricGroup.POWER),

    CADENCE("CAD", "Cadencia instantánea", "rpm", BottomStripMetricGroup.CADENCE),
    AVG_CADENCE("CMED", "Cadencia media", "rpm", BottomStripMetricGroup.CADENCE),
    MAX_CADENCE("CMAX", "Cadencia máxima", "rpm", BottomStripMetricGroup.CADENCE),
    MIN_CADENCE("CMIN", "Cadencia mínima", "rpm", BottomStripMetricGroup.CADENCE),

    POSITION_PCT("PIE/SEN", "% de pie/sentado", "%", BottomStripMetricGroup.POSITION),
    STAND_COUNT("DE PIE", "Veces de pie", "", BottomStripMetricGroup.POSITION),

    HEART_RATE("FC", "Frecuencia cardíaca", "bpm", BottomStripMetricGroup.HEART_RATE),
    AVG_HR("FCMED", "FC media", "bpm", BottomStripMetricGroup.HEART_RATE),
    MAX_HR("FCMAX", "FC máxima", "bpm", BottomStripMetricGroup.HEART_RATE),

    SPEED("VEL", "Velocidad", "km/h", BottomStripMetricGroup.SPEED),
    AVG_SPEED("VMED", "Velocidad media", "km/h", BottomStripMetricGroup.SPEED),

    DISTANCE("DIST", "Distancia", "km", BottomStripMetricGroup.DISTANCE),

    GRADE("PEND", "Pendiente", "%", BottomStripMetricGroup.ELEVATION),
    ELEVATION("ALT", "Desnivel", "m", BottomStripMetricGroup.ELEVATION),

    TEMPERATURE("TEMP", "Temperatura", "°C", BottomStripMetricGroup.OTHER),
    TIME("TIEMPO", "Tiempo de actividad", "", BottomStripMetricGroup.OTHER);

    companion object {
        const val MAX_STRIP_METRICS = 4

        fun selectableEntries(): List<BottomStripMetric> = entries

        fun grouped(): Map<BottomStripMetricGroup, List<BottomStripMetric>> =
            BottomStripMetricGroup.entries.associateWith { grp ->
                selectableEntries().filter { it.group == grp }
            }.filterValues { it.isNotEmpty() }

        fun fromTag(raw: String?): BottomStripMetric? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim().uppercase()
            return entries.firstOrNull { it.name == norm || it.tag.uppercase() == norm }
        }
    }
}

data class WarningThresholds(
    val pcoEnabled: Boolean = false,
    val pcoLeftMaxMm: Int = 0,
    val pcoRightMaxMm: Int = 0,
    val beepPcoEnabled: Boolean = false,
    val beepPcoTone: AlertToneProfile = AlertToneProfile.TONE_C,
    val arcsEnabled: Boolean = false,
    val ppLeftTolerancePct: Int = 0,
    val ppRightTolerancePct: Int = 0,
    val pppLeftTolerancePct: Int = 0,
    val pppRightTolerancePct: Int = 0,
    val ppStartMaxOffsetDeg: Int = 0,
    val ppEndMaxOffsetDeg: Int = 0,
    val pppStartMaxOffsetDeg: Int = 0,
    val pppEndMaxOffsetDeg: Int = 0,
    val beepArcPpEnabled: Boolean = false,
    val beepArcPppEnabled: Boolean = false,
    val beepArcTone: AlertToneProfile = AlertToneProfile.TONE_B,
    val phaseImbalanceEnabled: Boolean = false,
    val ppStartMaxDiffDeg: Int = 0,
    val ppEndMaxDiffDeg: Int = 0,
    val ppArcMaxDiffDeg: Int = 0,
    val pppStartMaxDiffDeg: Int = 0,
    val pppEndMaxDiffDeg: Int = 0,
    val pppArcMaxDiffDeg: Int = 0,
    val beepPhaseImbalanceEnabled: Boolean = false,
    val beepPhaseImbalanceTone: AlertToneProfile = AlertToneProfile.TONE_G,
    val balanceEnabled: Boolean = false,
    val balanceMaxImbalancePct: Int = 0,
    val beepBalanceEnabled: Boolean = false,
    val beepBalanceTone: AlertToneProfile = AlertToneProfile.TONE_A,
    val cadenceEnabled: Boolean = false,
    val cadenceMinRpm: Int = 0,
    val cadenceMaxRpm: Int = 0,
    val beepCadenceEnabled: Boolean = false,
    val beepCadenceTone: AlertToneProfile = AlertToneProfile.TONE_D,
    val powerAlertEnabled: Boolean = false,
    val powerMaxWatts: Int = 350,
    val beepPowerEnabled: Boolean = false,
    val beepPowerTone: AlertToneProfile = AlertToneProfile.TONE_E,
    val hrAlertEnabled: Boolean = false,
    val hrMaxBpm: Int = 175,
    val beepHrEnabled: Boolean = false,
    val beepHrTone: AlertToneProfile = AlertToneProfile.TONE_F,
) {
    companion object {
        const val STANDARD_PP_MIN_DEG = 289.0
        const val STANDARD_PP_MAX_DEG = 235.0
        const val STANDARD_PPP_MIN_DEG = 51.0
        const val STANDARD_PPP_MAX_DEG = 155.0
    }
}

data class PhaseDisplayConfig(
    val showSecPower: Boolean = true,
    val showSecBalance: Boolean = true,
    val showSecCadence: Boolean = true,
    val showSecPosition: Boolean = false,
    val showSecSmoothness: Boolean = true,
    val showSecTorqueEfficiency: Boolean = true,
    val showSecFp: Boolean = true,
    val showSecPpp: Boolean = true,
    val powerSecondaryMode: PowerSecondaryMode = PowerSecondaryMode.TWO_BOTH,
    val fpSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.ONE_AVG,
    val pppSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.ONE_AVG,
    val angleDisplayMode: AngleDisplayMode = AngleDisplayMode.BOTH,
    val pageRotationMode: PageRotationMode = PageRotationMode.MANUAL_TAP,
    val pageAutoLoopSeconds: Int = 6,
    val manualPageIndex: Int = 0,
    val ftpWatts: Int = 280,
    val dynamicCycleStyle: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    val dynamicFieldOrder: List<DynamicFieldId> = DynamicFieldId.DEFAULT_ORDER,
    val enabledDynamicFields: Set<DynamicFieldId> = DynamicFieldId.DEFAULT_ENABLED,
    val activeRideProfile: RideProfile = RideProfile.ROAD,
    val topStripMetrics: List<BottomStripMetric> = emptyList(),
    val bottomStripMetrics: List<BottomStripMetric> = emptyList(),
    val powerAlertEnabled: Boolean = false,
    val powerMaxWatts: Int = 350,
    val hrAlertEnabled: Boolean = false,
    val hrMaxBpm: Int = 175,
)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("karoo_biomech_prefs", Context.MODE_PRIVATE)

    init {
        migrateLegacyStripsIfNeeded()
    }

    private fun toneFromKey(key: String, default: AlertToneProfile): AlertToneProfile =
        runCatching {
            AlertToneProfile.valueOf(sp.getString(key, default.name)!!)
        }.getOrDefault(default)

    var appLanguage: String
        get() = when (sp.getString("app_language", LANG_SYSTEM)?.lowercase(Locale.US)) {
            LANG_EN -> LANG_EN
            LANG_ES -> LANG_ES
            else -> LANG_SYSTEM
        }
        set(v) {
            val normalized = when (v.lowercase(Locale.US)) {
                LANG_EN -> LANG_EN
                LANG_ES -> LANG_ES
                else -> LANG_SYSTEM
            }
            sp.edit().putString("app_language", normalized).apply()
        }

    var deviceNumber: Int
        get() = sp.getInt("ant_device_number", 0).coerceIn(0, 65535)
        set(v) = sp.edit().putInt("ant_device_number", v.coerceIn(0, 65535)).apply()

    var currentRideId: Long
        get() = sp.getLong("current_ride_id", 0L)
        set(v) = sp.edit().putLong("current_ride_id", v).apply()

    var activeRideProfile: RideProfile
        get() = RideProfile.fromKey(sp.getString("active_ride_profile", RideProfile.ROAD.key))
        set(v) {
            sp.edit().putString("active_ride_profile", v.key).apply()
            syncActiveProfileToLegacyStrips(v)
        }

    var showNowPpRange: Boolean
        get() = sp.getBoolean("show_now_pp_range", true)
        set(v) = sp.edit().putBoolean("show_now_pp_range", v).apply()

    var showAvgPp: Boolean
        get() = sp.getBoolean("show_avg_pp", true)
        set(v) = sp.edit().putBoolean("show_avg_pp", v).apply()

    var showNowPppRange: Boolean
        get() = sp.getBoolean("show_now_ppp_range", true)
        set(v) = sp.edit().putBoolean("show_now_ppp_range", v).apply()

    var showAvgPpp: Boolean
        get() = sp.getBoolean("show_avg_ppp", true)
        set(v) = sp.edit().putBoolean("show_avg_ppp", v).apply()

    var powerSecondaryMode: PowerSecondaryMode
        get() = runCatching {
            PowerSecondaryMode.valueOf(sp.getString("sec_power_mode", PowerSecondaryMode.TWO_BOTH.name)!!)
        }.getOrDefault(PowerSecondaryMode.TWO_BOTH)
        set(v) = sp.edit().putString("sec_power_mode", v.name).apply()

    var fpSecondaryMode: ArcSecondaryMode
        get() = runCatching {
            ArcSecondaryMode.valueOf(sp.getString("sec_fp_mode", ArcSecondaryMode.ONE_AVG.name)!!)
        }.getOrDefault(ArcSecondaryMode.ONE_AVG)
        set(v) = sp.edit().putString("sec_fp_mode", v.name).apply()

    var pppSecondaryMode: ArcSecondaryMode
        get() = runCatching {
            ArcSecondaryMode.valueOf(sp.getString("sec_ppp_mode", ArcSecondaryMode.ONE_AVG.name)!!)
        }.getOrDefault(ArcSecondaryMode.ONE_AVG)
        set(v) = sp.edit().putString("sec_ppp_mode", v.name).apply()

    var angleDisplayMode: AngleDisplayMode
        get() = runCatching {
            AngleDisplayMode.valueOf(sp.getString("angle_display_mode", AngleDisplayMode.BOTH.name)!!)
        }.getOrDefault(AngleDisplayMode.BOTH)
        set(v) = sp.edit().putString("angle_display_mode", v.name).apply()

    var dynamicCycleStyle: DynamicCycleStyle
        get() = runCatching {
            DynamicCycleStyle.valueOf(sp.getString("dynamic_cycle_style", DynamicCycleStyle.MINIMAL_ARC.name)!!)
        }.getOrDefault(DynamicCycleStyle.MINIMAL_ARC)
        set(v) = sp.edit().putString("dynamic_cycle_style", v.name).apply()

    var showSecPower: Boolean
        get() = sp.getBoolean("sec_power", true)
        set(v) = sp.edit().putBoolean("sec_power", v).apply()

    var showSecBalance: Boolean
        get() = sp.getBoolean("sec_balance", true)
        set(v) = sp.edit().putBoolean("sec_balance", v).apply()

    var showSecCadence: Boolean
        get() = sp.getBoolean("sec_cadence", true)
        set(v) = sp.edit().putBoolean("sec_cadence", v).apply()

    var showSecPosition: Boolean
        get() = sp.getBoolean("sec_position", false)
        set(v) = sp.edit().putBoolean("sec_position", v).apply()

    var showSecSmoothness: Boolean
        get() = sp.getBoolean("sec_smoothness", true)
        set(v) = sp.edit().putBoolean("sec_smoothness", v).apply()

    var showSecTorqueEfficiency: Boolean
        get() = sp.getBoolean("sec_torque_eff", true)
        set(v) = sp.edit().putBoolean("sec_torque_eff", v).apply()

    var showSecFp: Boolean
        get() = sp.getBoolean("sec_fp", true)
        set(v) = sp.edit().putBoolean("sec_fp", v).apply()

    var showSecPpp: Boolean
        get() = sp.getBoolean("sec_ppp", true)
        set(v) = sp.edit().putBoolean("sec_ppp", v).apply()

    var pageTapRotation: Boolean
        get() = sp.getBoolean("page_tap_rotation", true)
        set(v) = sp.edit().putBoolean("page_tap_rotation", v).apply()

    var pageAutoLoop: Boolean
        get() = sp.getBoolean("page_auto_loop", false)
        set(v) = sp.edit().putBoolean("page_auto_loop", v).apply()

    var autoLoopSeconds: Int
        get() = sp.getInt("page_auto_loop_s", 6).coerceIn(2, 60)
        set(v) = sp.edit().putInt("page_auto_loop_s", v.coerceIn(2, 60)).apply()

    var manualPageIndex: Int
        get() = sp.getInt("manual_page_idx", 0).coerceAtLeast(0)
        set(v) = sp.edit().putInt("manual_page_idx", v.coerceAtLeast(0)).apply()

    fun advanceManualPage(totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(1)
        manualPageIndex = (manualPageIndex + 1) % safeTotal
    }

    fun advanceManualPage() {
        advanceManualPage(enabledDynamicFields.size.coerceAtLeast(1))
    }

    fun retreatManualPage(totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(1)
        manualPageIndex = (manualPageIndex - 1 + safeTotal) % safeTotal
    }

    fun retreatManualPage() {
        retreatManualPage(enabledDynamicFields.size.coerceAtLeast(1))
    }

    var ftpWatts: Int
        get() = sp.getInt("ftp_watts", 280).coerceIn(80, 600)
        set(v) = sp.edit().putInt("ftp_watts", v.coerceIn(80, 600)).apply()

    var warnPcoEnabled: Boolean
        get() = sp.getBoolean("warn_pco_enabled", false)
        set(v) = sp.edit().putBoolean("warn_pco_enabled", v).apply()

    var warnPcoLeftMaxMm: Int
        get() = sp.getInt("warn_pco_left_mm", 0).coerceIn(0, 20)
        set(v) = sp.edit().putInt("warn_pco_left_mm", v.coerceIn(0, 20)).apply()

    var warnPcoRightMaxMm: Int
        get() = sp.getInt("warn_pco_right_mm", 0).coerceIn(0, 20)
        set(v) = sp.edit().putInt("warn_pco_right_mm", v.coerceIn(0, 20)).apply()

    var beepPcoEnabled: Boolean
        get() = sp.getBoolean("beep_pco_enabled", false)
        set(v) = sp.edit().putBoolean("beep_pco_enabled", v).apply()

    var beepPcoTone: AlertToneProfile
        get() = toneFromKey("beep_pco_tone", AlertToneProfile.TONE_C)
        set(v) = sp.edit().putString("beep_pco_tone", v.name).apply()

    var warnArcsEnabled: Boolean
        get() = sp.getBoolean("warn_arcs_enabled", false)
        set(v) = sp.edit().putBoolean("warn_arcs_enabled", v).apply()

    var warnPpLeftTolerancePct: Int
        get() = sp.getInt("warn_pp_left_pct", 0).coerceIn(0, 100)
        set(v) = sp.edit().putInt("warn_pp_left_pct", v.coerceIn(0, 100)).apply()

    var warnPpRightTolerancePct: Int
        get() = sp.getInt("warn_pp_right_pct", 0).coerceIn(0, 100)
        set(v) = sp.edit().putInt("warn_pp_right_pct", v.coerceIn(0, 100)).apply()

    var warnPppLeftTolerancePct: Int
        get() = sp.getInt("warn_ppp_left_pct", 0).coerceIn(0, 100)
        set(v) = sp.edit().putInt("warn_ppp_left_pct", v.coerceIn(0, 100)).apply()

    var warnPppRightTolerancePct: Int
        get() = sp.getInt("warn_ppp_right_pct", 0).coerceIn(0, 100)
        set(v) = sp.edit().putInt("warn_ppp_right_pct", v.coerceIn(0, 100)).apply()

    var warnPpStartMaxOffsetDeg: Int
        get() = sp.getInt("warn_pp_start_offset_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_pp_start_offset_deg", v.coerceIn(0, 90)).apply()

    var warnPpEndMaxOffsetDeg: Int
        get() = sp.getInt("warn_pp_end_offset_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_pp_end_offset_deg", v.coerceIn(0, 90)).apply()

    var warnPppStartMaxOffsetDeg: Int
        get() = sp.getInt("warn_ppp_start_offset_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_ppp_start_offset_deg", v.coerceIn(0, 90)).apply()

    var warnPppEndMaxOffsetDeg: Int
        get() = sp.getInt("warn_ppp_end_offset_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_ppp_end_offset_deg", v.coerceIn(0, 90)).apply()

    var beepArcPpEnabled: Boolean
        get() = sp.getBoolean("beep_arc_pp_enabled", false)
        set(v) = sp.edit().putBoolean("beep_arc_pp_enabled", v).apply()

    var beepArcPppEnabled: Boolean
        get() = sp.getBoolean("beep_arc_ppp_enabled", false)
        set(v) = sp.edit().putBoolean("beep_arc_ppp_enabled", v).apply()

    var beepArcTone: AlertToneProfile
        get() = toneFromKey("beep_arc_tone", AlertToneProfile.TONE_B)
        set(v) = sp.edit().putString("beep_arc_tone", v.name).apply()

    var warnPhaseImbalanceEnabled: Boolean
        get() = sp.getBoolean("warn_phase_imb_enabled", false)
        set(v) = sp.edit().putBoolean("warn_phase_imb_enabled", v).apply()

    var warnPpStartMaxDiffDeg: Int
        get() = sp.getInt("warn_pp_start_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_pp_start_diff_deg", v.coerceIn(0, 90)).apply()

    var warnPpEndMaxDiffDeg: Int
        get() = sp.getInt("warn_pp_end_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_pp_end_diff_deg", v.coerceIn(0, 90)).apply()

    var warnPpArcMaxDiffDeg: Int
        get() = sp.getInt("warn_pp_arc_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_pp_arc_diff_deg", v.coerceIn(0, 90)).apply()

    var warnPppStartMaxDiffDeg: Int
        get() = sp.getInt("warn_ppp_start_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_ppp_start_diff_deg", v.coerceIn(0, 90)).apply()

    var warnPppEndMaxDiffDeg: Int
        get() = sp.getInt("warn_ppp_end_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_ppp_end_diff_deg", v.coerceIn(0, 90)).apply()

    var warnPppArcMaxDiffDeg: Int
        get() = sp.getInt("warn_ppp_arc_diff_deg", 0).coerceIn(0, 90)
        set(v) = sp.edit().putInt("warn_ppp_arc_diff_deg", v.coerceIn(0, 90)).apply()

    var beepPhaseImbalanceEnabled: Boolean
        get() = sp.getBoolean("beep_phase_imb_enabled", false)
        set(v) = sp.edit().putBoolean("beep_phase_imb_enabled", v).apply()

    var beepPhaseImbalanceTone: AlertToneProfile
        get() = toneFromKey("beep_phase_imb_tone", AlertToneProfile.TONE_G)
        set(v) = sp.edit().putString("beep_phase_imb_tone", v.name).apply()

    var warnBalanceEnabled: Boolean
        get() = sp.getBoolean("warn_balance_enabled", false)
        set(v) = sp.edit().putBoolean("warn_balance_enabled", v).apply()

    var warnBalanceMaxImbalancePct: Int
        get() = sp.getInt("warn_balance_max_pct", 0).coerceIn(0, 25)
        set(v) = sp.edit().putInt("warn_balance_max_pct", v.coerceIn(0, 25)).apply()

    var beepBalanceEnabled: Boolean
        get() = sp.getBoolean("beep_balance_enabled", false)
        set(v) = sp.edit().putBoolean("beep_balance_enabled", v).apply()

    var beepBalanceTone: AlertToneProfile
        get() = toneFromKey("beep_balance_tone", AlertToneProfile.TONE_A)
        set(v) = sp.edit().putString("beep_balance_tone", v.name).apply()

    var warnCadenceEnabled: Boolean
        get() = sp.getBoolean("warn_cadence_enabled", false)
        set(v) = sp.edit().putBoolean("warn_cadence_enabled", v).apply()

    var warnCadenceMinRpm: Int
        get() = sp.getInt("warn_cadence_min_rpm", 0).coerceIn(0, 130)
        set(v) = sp.edit().putInt("warn_cadence_min_rpm", v.coerceIn(0, 130)).apply()

    var warnCadenceMaxRpm: Int
        get() = sp.getInt("warn_cadence_max_rpm", 0).coerceIn(0, 180)
        set(v) = sp.edit().putInt("warn_cadence_max_rpm", v.coerceIn(0, 180)).apply()

    var beepCadenceEnabled: Boolean
        get() = sp.getBoolean("beep_cadence_enabled", false)
        set(v) = sp.edit().putBoolean("beep_cadence_enabled", v).apply()

    var beepCadenceTone: AlertToneProfile
        get() = toneFromKey("beep_cadence_tone", AlertToneProfile.TONE_D)
        set(v) = sp.edit().putString("beep_cadence_tone", v.name).apply()

    var powerAlertEnabled: Boolean
        get() = sp.getBoolean("warn_power_enabled", false)
        set(v) = sp.edit().putBoolean("warn_power_enabled", v).apply()

    var powerMaxWatts: Int
        get() = sp.getInt("warn_power_max_w", 350).coerceIn(50, 1500)
        set(v) = sp.edit().putInt("warn_power_max_w", v.coerceIn(50, 1500)).apply()

    var beepPowerEnabled: Boolean
        get() = sp.getBoolean("beep_power_enabled", false)
        set(v) = sp.edit().putBoolean("beep_power_enabled", v).apply()

    var beepPowerTone: AlertToneProfile
        get() = toneFromKey("beep_power_tone", AlertToneProfile.TONE_E)
        set(v) = sp.edit().putString("beep_power_tone", v.name).apply()

    var hrAlertEnabled: Boolean
        get() = sp.getBoolean("warn_hr_enabled", false)
        set(v) = sp.edit().putBoolean("warn_hr_enabled", v).apply()

    var hrMaxBpm: Int
        get() = sp.getInt("warn_hr_max_bpm", 175).coerceIn(80, 230)
        set(v) = sp.edit().putInt("warn_hr_max_bpm", v.coerceIn(80, 230)).apply()

    var beepHrEnabled: Boolean
        get() = sp.getBoolean("beep_hr_enabled", false)
        set(v) = sp.edit().putBoolean("beep_hr_enabled", v).apply()

    var beepHrTone: AlertToneProfile
        get() = toneFromKey("beep_hr_tone", AlertToneProfile.TONE_F)
        set(v) = sp.edit().putString("beep_hr_tone", v.name).apply()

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
        ppStartMaxOffsetDeg = warnPpStartMaxOffsetDeg,
        ppEndMaxOffsetDeg = warnPpEndMaxOffsetDeg,
        pppStartMaxOffsetDeg = warnPppStartMaxOffsetDeg,
        pppEndMaxOffsetDeg = warnPppEndMaxOffsetDeg,
        beepArcPpEnabled = beepArcPpEnabled,
        beepArcPppEnabled = beepArcPppEnabled,
        beepArcTone = beepArcTone,
        phaseImbalanceEnabled = warnPhaseImbalanceEnabled,
        ppStartMaxDiffDeg = warnPpStartMaxDiffDeg,
        ppEndMaxDiffDeg = warnPpEndMaxDiffDeg,
        ppArcMaxDiffDeg = warnPpArcMaxDiffDeg,
        pppStartMaxDiffDeg = warnPppStartMaxDiffDeg,
        pppEndMaxDiffDeg = warnPppEndMaxDiffDeg,
        pppArcMaxDiffDeg = warnPppArcMaxDiffDeg,
        beepPhaseImbalanceEnabled = beepPhaseImbalanceEnabled,
        beepPhaseImbalanceTone = beepPhaseImbalanceTone,
        balanceEnabled = warnBalanceEnabled,
        balanceMaxImbalancePct = warnBalanceMaxImbalancePct,
        beepBalanceEnabled = beepBalanceEnabled,
        beepBalanceTone = beepBalanceTone,
        cadenceEnabled = warnCadenceEnabled,
        cadenceMinRpm = warnCadenceMinRpm,
        cadenceMaxRpm = warnCadenceMaxRpm,
        beepCadenceEnabled = beepCadenceEnabled,
        beepCadenceTone = beepCadenceTone,
        powerAlertEnabled = powerAlertEnabled,
        powerMaxWatts = powerMaxWatts,
        beepPowerEnabled = beepPowerEnabled,
        beepPowerTone = beepPowerTone,
        hrAlertEnabled = hrAlertEnabled,
        hrMaxBpm = hrMaxBpm,
        beepHrEnabled = beepHrEnabled,
        beepHrTone = beepHrTone,
    )

    var dynamicFieldOrder: List<DynamicFieldId>
        get() = fieldOrderFromCsv(sp.getString("dynamic_field_order", null))
        set(v) {
            val normalized = normalizeFieldOrder(v)
            sp.edit().putString("dynamic_field_order", normalized.joinToString(",") { it.name }).apply()
        }

    var enabledDynamicFields: Set<DynamicFieldId>
        get() = enabledFieldsFromCsv(sp.getString("dynamic_field_enabled", null))
        set(v) {
            val normalized = v.ifEmpty { DynamicFieldId.DEFAULT_ENABLED }
            sp.edit().putString("dynamic_field_enabled", normalized.joinToString(",") { it.name }).apply()
        }

    var topStripMetrics: List<BottomStripMetric>
        get() = stripMetricsForProfile(activeRideProfile, isTopRow = true)
        set(v) = saveProfileStripMetrics(activeRideProfile, isTopRow = true, list = v)

    var bottomStripMetrics: List<BottomStripMetric>
        get() = stripMetricsForProfile(activeRideProfile, isTopRow = false)
        set(v) = saveProfileStripMetrics(activeRideProfile, isTopRow = false, list = v)

    fun stripMetricsForProfile(profile: RideProfile, isTopRow: Boolean): List<BottomStripMetric> {
        val key = profileStripKey(profile, isTopRow)
        if (!sp.contains(key)) {
            val fallback = if (isTopRow) defaultTopStrip(profile) else defaultBottomStrip(profile)
            return fallback.distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        }
        return stripMetricsFromKey(key)
    }

    fun saveProfileStripMetrics(profile: RideProfile, isTopRow: Boolean, list: List<BottomStripMetric>) {
        val key = profileStripKey(profile, isTopRow)
        saveStripMetrics(key, list)
        if (profile == activeRideProfile) {
            sp.edit().putString(if (isTopRow) "top_strip_metrics" else "bottom_strip_metrics", sp.getString(key, "")).apply()
        }
    }

    private fun profileStripKey(profile: RideProfile, isTopRow: Boolean): String =
        if (isTopRow) "top_strip_${profile.key}" else "bottom_strip_${profile.key}"

    private fun syncActiveProfileToLegacyStrips(profile: RideProfile) {
        val top = stripMetricsForProfile(profile, isTopRow = true)
        val bottom = stripMetricsForProfile(profile, isTopRow = false)
        sp.edit()
            .putString("top_strip_metrics", top.joinToString(",") { it.name })
            .putString("bottom_strip_metrics", bottom.joinToString(",") { it.name })
            .apply()
    }

    private fun migrateLegacyStripsIfNeeded() {
        val roadTopKey = profileStripKey(RideProfile.ROAD, isTopRow = true)
        val roadBottomKey = profileStripKey(RideProfile.ROAD, isTopRow = false)
        val editor = sp.edit()
        var changed = false

        if (!sp.contains(roadTopKey) && sp.contains("top_strip_metrics")) {
            editor.putString(roadTopKey, sp.getString("top_strip_metrics", "") ?: "")
            changed = true
        }
        if (!sp.contains(roadBottomKey) && sp.contains("bottom_strip_metrics")) {
            editor.putString(roadBottomKey, sp.getString("bottom_strip_metrics", "") ?: "")
            changed = true
        }
        if (changed) editor.apply()
    }

    private fun stripMetricsFromKey(key: String): List<BottomStripMetric> {
        if (!sp.contains(key)) return emptyList()
        val raw = sp.getString(key, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { BottomStripMetric.fromTag(it) }
            .distinct()
            .take(BottomStripMetric.MAX_STRIP_METRICS)
    }

    private fun saveStripMetrics(key: String, list: List<BottomStripMetric>) {
        val cleaned = list.distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        sp.edit().putString(key, cleaned.joinToString(",") { it.name }).apply()
    }

    fun setStripSlotMetric(isTopRow: Boolean, slotIndex: Int, metric: BottomStripMetric) {
        setProfileStripSlotMetric(activeRideProfile, isTopRow, slotIndex, metric)
    }

    fun setProfileStripSlotMetric(
        profile: RideProfile,
        isTopRow: Boolean,
        slotIndex: Int,
        metric: BottomStripMetric,
    ) {
        val key = profileStripKey(profile, isTopRow)
        val current = stripMetricsForProfile(profile, isTopRow).toMutableList()
        while (current.size <= slotIndex && current.size < BottomStripMetric.MAX_STRIP_METRICS) {
            current.add(metric)
        }
        val safeIdx = slotIndex.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val existingIdx = current.indexOf(metric)
        if (existingIdx >= 0 && existingIdx != safeIdx) {
            current.removeAt(existingIdx)
        }
        if (safeIdx < current.size) {
            current[safeIdx] = metric
        } else {
            current.add(metric)
        }
        saveProfileStripMetrics(profile, isTopRow, current)
    }

    fun setFieldEnabled(fieldId: DynamicFieldId, enabled: Boolean) {
        val cur = enabledDynamicFields.toMutableSet()
        if (enabled) cur.add(fieldId) else cur.remove(fieldId)
        enabledDynamicFields = cur
    }

    fun moveField(fieldId: DynamicFieldId, delta: Int) {
        val cur = dynamicFieldOrder.toMutableList()
        val idx = cur.indexOf(fieldId)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, cur.lastIndex)
        if (target == idx) return
        val item = cur.removeAt(idx)
        cur.add(target, item)
        dynamicFieldOrder = cur
    }

    fun phaseDisplayConfig(): PhaseDisplayConfig = PhaseDisplayConfig(
        showSecPower = showSecPower,
        showSecBalance = showSecBalance,
        showSecCadence = showSecCadence,
        showSecPosition = showSecPosition,
        showSecSmoothness = showSecSmoothness,
        showSecTorqueEfficiency = showSecTorqueEfficiency,
        showSecFp = showSecFp,
        showSecPpp = showSecPpp,
        powerSecondaryMode = powerSecondaryMode,
        fpSecondaryMode = fpSecondaryMode,
        pppSecondaryMode = pppSecondaryMode,
        angleDisplayMode = angleDisplayMode,
        pageRotationMode = if (pageAutoLoop) PageRotationMode.AUTO_LOOP else PageRotationMode.MANUAL_TAP,
        pageAutoLoopSeconds = autoLoopSeconds,
        manualPageIndex = manualPageIndex,
        ftpWatts = ftpWatts,
        dynamicCycleStyle = dynamicCycleStyle,
        dynamicFieldOrder = dynamicFieldOrder,
        enabledDynamicFields = enabledDynamicFields,
        activeRideProfile = activeRideProfile,
        topStripMetrics = topStripMetrics,
        bottomStripMetrics = bottomStripMetrics,
        powerAlertEnabled = powerAlertEnabled,
        powerMaxWatts = powerMaxWatts,
        hrAlertEnabled = hrAlertEnabled,
        hrMaxBpm = hrMaxBpm,
    )

    companion object {
        const val LANG_SYSTEM = "system"
        const val LANG_EN = "en"
        const val LANG_ES = "es"

        private fun defaultTopStrip(profile: RideProfile): List<BottomStripMetric> = when (profile) {
            RideProfile.INDOOR -> listOf(
                BottomStripMetric.POWER,
                BottomStripMetric.POWER_3S,
                BottomStripMetric.FTP_PCT,
                BottomStripMetric.CADENCE,
            )
            RideProfile.ROAD -> listOf(
                BottomStripMetric.POWER,
                BottomStripMetric.POWER_3S,
                BottomStripMetric.SPEED,
                BottomStripMetric.DISTANCE,
            )
            RideProfile.GRAVEL -> listOf(
                BottomStripMetric.POWER_3S,
                BottomStripMetric.SPEED,
                BottomStripMetric.ELEVATION,
                BottomStripMetric.HEART_RATE,
            )
            RideProfile.MTB -> listOf(
                BottomStripMetric.POWER_3S,
                BottomStripMetric.HEART_RATE,
                BottomStripMetric.ELEVATION,
                BottomStripMetric.STAND_COUNT,
            )
        }

        private fun defaultBottomStrip(profile: RideProfile): List<BottomStripMetric> = when (profile) {
            RideProfile.INDOOR -> listOf(
                BottomStripMetric.AVG_CADENCE,
                BottomStripMetric.POSITION_PCT,
                BottomStripMetric.HEART_RATE,
                BottomStripMetric.TIME,
            )
            RideProfile.ROAD -> listOf(
                BottomStripMetric.AVG_CADENCE,
                BottomStripMetric.ELEVATION,
                BottomStripMetric.GRADE,
                BottomStripMetric.HEART_RATE,
            )
            RideProfile.GRAVEL -> listOf(
                BottomStripMetric.AVG_CADENCE,
                BottomStripMetric.GRADE,
                BottomStripMetric.POSITION_PCT,
                BottomStripMetric.TIME,
            )
            RideProfile.MTB -> listOf(
                BottomStripMetric.AVG_CADENCE,
                BottomStripMetric.POSITION_PCT,
                BottomStripMetric.CADENCE,
                BottomStripMetric.TIME,
            )
        }

        fun wrapContext(context: Context): Context {
            val lang = Prefs(context).appLanguage
            if (lang == LANG_SYSTEM) return context
            val locale = Locale.forLanguageTag(lang)
            Locale.setDefault(locale)
            val cfg = Configuration(context.resources.configuration)
            cfg.setLocale(locale)
            cfg.setLayoutDirection(locale)
            return context.createConfigurationContext(cfg)
        }

        private fun normalizeFieldOrder(items: List<DynamicFieldId>): List<DynamicFieldId> {
            val out = mutableListOf<DynamicFieldId>()
            items.forEach { if (!out.contains(it)) out.add(it) }
            DynamicFieldId.DEFAULT_ORDER.forEach { if (!out.contains(it)) out.add(it) }
            return out
        }

        private fun fieldOrderFromCsv(raw: String?): List<DynamicFieldId> {
            if (raw.isNullOrBlank()) return DynamicFieldId.DEFAULT_ORDER
            val parsed = raw.split(",").mapNotNull { token ->
                runCatching { DynamicFieldId.valueOf(token.trim()) }.getOrNull()
            }
            return normalizeFieldOrder(parsed)
        }

        private fun enabledFieldsFromCsv(raw: String?): Set<DynamicFieldId> {
            if (raw.isNullOrBlank()) return DynamicFieldId.DEFAULT_ENABLED
            val parsed = raw.split(",").mapNotNull { token ->
                runCatching { DynamicFieldId.valueOf(token.trim()) }.getOrNull()
            }.toSet()
            return parsed.ifEmpty { DynamicFieldId.DEFAULT_ENABLED }
        }
    }
}