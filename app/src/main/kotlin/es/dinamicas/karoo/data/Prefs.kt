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
    private val appContext: Context = context.applicationContext
    private val sp: SharedPreferences =
        appContext.getSharedPreferences("karoo_biomech_prefs", Context.MODE_PRIVATE)
    private val cycleSp: SharedPreferences =
        appContext.getSharedPreferences("karoo_biomech_cycle_profiles", Context.MODE_PRIVATE)

    init {
        migrateLegacyStripsIfNeeded()
        migrateLegacyAlertsIfNeeded()
    }

    private fun toneFromKey(key: String, default: AlertToneProfile): AlertToneProfile =
        runCatching {
            AlertToneProfile.valueOf(sp.getString(key, default.name)!!)
        }.getOrDefault(default)

    private fun profileAlertKey(profile: RideProfile, suffix: String): String =
        "profile_${profile.key}_$suffix"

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
            applyRideProfile(v)
        }

    fun applyRideProfile(profile: RideProfile, context: Context = appContext) {
        val targetCycleSp = context.applicationContext
            .getSharedPreferences("karoo_biomech_cycle_profiles", Context.MODE_PRIVATE)
        val alerts = warningThresholdsForProfile(profile)
        val editor = sp.edit()
            .putString("active_ride_profile", profile.key)

        val savedStyle = targetCycleSp.getString("style_${profile.key}", null)
        if (!savedStyle.isNullOrBlank()) {
            runCatching { DynamicCycleStyle.valueOf(savedStyle) }.getOrNull()?.let {
                editor.putString("dynamic_cycle_style", it.name)
            }
        }
        val savedAngles = targetCycleSp.getString("angles_${profile.key}", null)
        if (!savedAngles.isNullOrBlank()) {
            runCatching { AngleDisplayMode.valueOf(savedAngles) }.getOrNull()?.let {
                editor.putString("angle_display_mode", it.name)
            }
        }
        editor.apply()

        targetCycleSp.edit().putString("active_profile", profile.key).apply()
        syncActiveProfileToLegacyStrips(profile)
        writeLegacyAlerts(alerts)
    }

    fun hasConfiguredAlerts(profile: RideProfile): Boolean {
        val t = warningThresholdsForProfile(profile)
        val hasPower = t.powerAlertEnabled && t.powerMaxWatts > 0
        val hasHr = t.hrAlertEnabled && t.hrMaxBpm > 0
        val hasPco = t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0)
        val hasBalance = t.balanceEnabled && t.balanceMaxImbalancePct > 0
        val hasCadence = t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0)
        val hasPhaseTh = t.ppLeftTolerancePct > 0 || t.ppRightTolerancePct > 0 ||
            t.pppLeftTolerancePct > 0 || t.pppRightTolerancePct > 0 ||
            t.ppStartMaxOffsetDeg > 0 || t.ppEndMaxOffsetDeg > 0 ||
            t.pppStartMaxOffsetDeg > 0 || t.pppEndMaxOffsetDeg > 0 ||
            t.ppStartMaxDiffDeg > 0 || t.ppEndMaxDiffDeg > 0 || t.ppArcMaxDiffDeg > 0 ||
            t.pppStartMaxDiffDeg > 0 || t.pppEndMaxDiffDeg > 0 || t.pppArcMaxDiffDeg > 0
        val hasPhase = (t.arcsEnabled || t.phaseImbalanceEnabled) && hasPhaseTh
        val hasSoundOnly =
            (t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF) ||
                (t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF) ||
                (t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF) ||
                (t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF) ||
                (t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF) ||
                ((t.beepArcPpEnabled || t.beepArcPppEnabled) && t.beepArcTone != AlertToneProfile.OFF) ||
                (t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF)
        return hasPower || hasHr || hasPco || hasBalance || hasCadence || hasPhase || hasSoundOnly
    }

    fun hasConfiguredStrips(context: Context, profile: RideProfile): Boolean {
        val targetCycleSp = context.applicationContext
            .getSharedPreferences("karoo_biomech_cycle_profiles", Context.MODE_PRIVATE)
        val topRaw = targetCycleSp.getString("top_${profile.key}", null)
        val bottomRaw = targetCycleSp.getString("bottom_${profile.key}", null)
        val hasCycleTop = topRaw?.split(",")?.any { token ->
            val clean = token.trim()
            clean.isNotEmpty() && clean != "NONE" && BottomStripMetric.fromTag(clean) != null
        } == true
        val hasCycleBottom = bottomRaw?.split(",")?.any { token ->
            val clean = token.trim()
            clean.isNotEmpty() && clean != "NONE" && BottomStripMetric.fromTag(clean) != null
        } == true
        if (hasCycleTop || hasCycleBottom) return true

        val topPrefs = stripMetricsFromKey(profileStripKey(profile, isTopRow = true))
        val bottomPrefs = stripMetricsFromKey(profileStripKey(profile, isTopRow = false))
        return topPrefs.isNotEmpty() || bottomPrefs.isNotEmpty()
    }

    fun isProfileConfigured(context: Context, profile: RideProfile): Boolean =
        hasConfiguredStrips(context, profile) || hasConfiguredAlerts(profile)

    fun configuredRideProfiles(context: Context): List<RideProfile> {
        val configured = RideProfile.entries.filter { isProfileConfigured(context, it) }
        return configured.ifEmpty { listOf(activeRideProfile) }
    }

    fun nextConfiguredRideProfile(context: Context, current: RideProfile = activeRideProfile): RideProfile {
        val list = configuredRideProfiles(context)
        if (list.size <= 1) return list.first()
        val idx = list.indexOf(current)
        return if (idx < 0) list.first() else list[(idx + 1) % list.size]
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

    private fun updateProfileAlerts(profile: RideProfile, mutate: (WarningThresholds) -> WarningThresholds) {
        val updated = mutate(warningThresholdsForProfile(profile))
        saveWarningThresholds(profile, updated)
        if (profile == activeRideProfile) {
            writeLegacyAlerts(updated)
        }
    }

    private fun writeLegacyAlerts(t: WarningThresholds) {
        sp.edit()
            .putBoolean("warn_pco_enabled", t.pcoEnabled)
            .putInt("warn_pco_left_mm", t.pcoLeftMaxMm.coerceIn(0, 20))
            .putInt("warn_pco_right_mm", t.pcoRightMaxMm.coerceIn(0, 20))
            .putBoolean("beep_pco_enabled", t.beepPcoEnabled)
            .putString("beep_pco_tone", t.beepPcoTone.name)
            .putBoolean("warn_arcs_enabled", t.arcsEnabled)
            .putInt("warn_pp_left_pct", t.ppLeftTolerancePct.coerceIn(0, 100))
            .putInt("warn_pp_right_pct", t.ppRightTolerancePct.coerceIn(0, 100))
            .putInt("warn_ppp_left_pct", t.pppLeftTolerancePct.coerceIn(0, 100))
            .putInt("warn_ppp_right_pct", t.pppRightTolerancePct.coerceIn(0, 100))
            .putInt("warn_pp_start_offset_deg", t.ppStartMaxOffsetDeg.coerceIn(0, 90))
            .putInt("warn_pp_end_offset_deg", t.ppEndMaxOffsetDeg.coerceIn(0, 90))
            .putInt("warn_ppp_start_offset_deg", t.pppStartMaxOffsetDeg.coerceIn(0, 90))
            .putInt("warn_ppp_end_offset_deg", t.pppEndMaxOffsetDeg.coerceIn(0, 90))
            .putBoolean("beep_arc_pp_enabled", t.beepArcPpEnabled)
            .putBoolean("beep_arc_ppp_enabled", t.beepArcPppEnabled)
            .putString("beep_arc_tone", t.beepArcTone.name)
            .putBoolean("warn_phase_imb_enabled", t.phaseImbalanceEnabled)
            .putInt("warn_pp_start_diff_deg", t.ppStartMaxDiffDeg.coerceIn(0, 90))
            .putInt("warn_pp_end_diff_deg", t.ppEndMaxDiffDeg.coerceIn(0, 90))
            .putInt("warn_pp_arc_diff_deg", t.ppArcMaxDiffDeg.coerceIn(0, 90))
            .putInt("warn_ppp_start_diff_deg", t.pppStartMaxDiffDeg.coerceIn(0, 90))
            .putInt("warn_ppp_end_diff_deg", t.pppEndMaxDiffDeg.coerceIn(0, 90))
            .putInt("warn_ppp_arc_diff_deg", t.pppArcMaxDiffDeg.coerceIn(0, 90))
            .putBoolean("beep_phase_imb_enabled", t.beepPhaseImbalanceEnabled)
            .putString("beep_phase_imb_tone", t.beepPhaseImbalanceTone.name)
            .putBoolean("warn_balance_enabled", t.balanceEnabled)
            .putInt("warn_balance_max_pct", t.balanceMaxImbalancePct.coerceIn(0, 25))
            .putBoolean("beep_balance_enabled", t.beepBalanceEnabled)
            .putString("beep_balance_tone", t.beepBalanceTone.name)
            .putBoolean("warn_cadence_enabled", t.cadenceEnabled)
            .putInt("warn_cadence_min_rpm", t.cadenceMinRpm.coerceIn(0, 130))
            .putInt("warn_cadence_max_rpm", t.cadenceMaxRpm.coerceIn(0, 180))
            .putBoolean("beep_cadence_enabled", t.beepCadenceEnabled)
            .putString("beep_cadence_tone", t.beepCadenceTone.name)
            .putBoolean("warn_power_enabled", t.powerAlertEnabled)
            .putInt("warn_power_max_w", t.powerMaxWatts.coerceIn(50, 1500))
            .putBoolean("beep_power_enabled", t.beepPowerEnabled)
            .putString("beep_power_tone", t.beepPowerTone.name)
            .putBoolean("warn_hr_enabled", t.hrAlertEnabled)
            .putInt("warn_hr_max_bpm", t.hrMaxBpm.coerceIn(80, 230))
            .putBoolean("beep_hr_enabled", t.beepHrEnabled)
            .putString("beep_hr_tone", t.beepHrTone.name)
            .apply()
    }

    fun saveWarningThresholds(profile: RideProfile, t: WarningThresholds) {
        sp.edit()
            .putBoolean(profileAlertKey(profile, "warn_pco_enabled"), t.pcoEnabled)
            .putInt(profileAlertKey(profile, "warn_pco_left_mm"), t.pcoLeftMaxMm.coerceIn(0, 20))
            .putInt(profileAlertKey(profile, "warn_pco_right_mm"), t.pcoRightMaxMm.coerceIn(0, 20))
            .putBoolean(profileAlertKey(profile, "beep_pco_enabled"), t.beepPcoEnabled)
            .putString(profileAlertKey(profile, "beep_pco_tone"), t.beepPcoTone.name)
            .putBoolean(profileAlertKey(profile, "warn_arcs_enabled"), t.arcsEnabled)
            .putInt(profileAlertKey(profile, "warn_pp_left_pct"), t.ppLeftTolerancePct.coerceIn(0, 100))
            .putInt(profileAlertKey(profile, "warn_pp_right_pct"), t.ppRightTolerancePct.coerceIn(0, 100))
            .putInt(profileAlertKey(profile, "warn_ppp_left_pct"), t.pppLeftTolerancePct.coerceIn(0, 100))
            .putInt(profileAlertKey(profile, "warn_ppp_right_pct"), t.pppRightTolerancePct.coerceIn(0, 100))
            .putInt(profileAlertKey(profile, "warn_pp_start_offset_deg"), t.ppStartMaxOffsetDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_pp_end_offset_deg"), t.ppEndMaxOffsetDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_ppp_start_offset_deg"), t.pppStartMaxOffsetDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_ppp_end_offset_deg"), t.pppEndMaxOffsetDeg.coerceIn(0, 90))
            .putBoolean(profileAlertKey(profile, "beep_arc_pp_enabled"), t.beepArcPpEnabled)
            .putBoolean(profileAlertKey(profile, "beep_arc_ppp_enabled"), t.beepArcPppEnabled)
            .putString(profileAlertKey(profile, "beep_arc_tone"), t.beepArcTone.name)
            .putBoolean(profileAlertKey(profile, "warn_phase_imb_enabled"), t.phaseImbalanceEnabled)
            .putInt(profileAlertKey(profile, "warn_pp_start_diff_deg"), t.ppStartMaxDiffDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_pp_end_diff_deg"), t.ppEndMaxDiffDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_pp_arc_diff_deg"), t.ppArcMaxDiffDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_ppp_start_diff_deg"), t.pppStartMaxDiffDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_ppp_end_diff_deg"), t.pppEndMaxDiffDeg.coerceIn(0, 90))
            .putInt(profileAlertKey(profile, "warn_ppp_arc_diff_deg"), t.pppArcMaxDiffDeg.coerceIn(0, 90))
            .putBoolean(profileAlertKey(profile, "beep_phase_imb_enabled"), t.beepPhaseImbalanceEnabled)
            .putString(profileAlertKey(profile, "beep_phase_imb_tone"), t.beepPhaseImbalanceTone.name)
            .putBoolean(profileAlertKey(profile, "warn_balance_enabled"), t.balanceEnabled)
            .putInt(profileAlertKey(profile, "warn_balance_max_pct"), t.balanceMaxImbalancePct.coerceIn(0, 25))
            .putBoolean(profileAlertKey(profile, "beep_balance_enabled"), t.beepBalanceEnabled)
            .putString(profileAlertKey(profile, "beep_balance_tone"), t.beepBalanceTone.name)
            .putBoolean(profileAlertKey(profile, "warn_cadence_enabled"), t.cadenceEnabled)
            .putInt(profileAlertKey(profile, "warn_cadence_min_rpm"), t.cadenceMinRpm.coerceIn(0, 130))
            .putInt(profileAlertKey(profile, "warn_cadence_max_rpm"), t.cadenceMaxRpm.coerceIn(0, 180))
            .putBoolean(profileAlertKey(profile, "beep_cadence_enabled"), t.beepCadenceEnabled)
            .putString(profileAlertKey(profile, "beep_cadence_tone"), t.beepCadenceTone.name)
            .putBoolean(profileAlertKey(profile, "warn_power_enabled"), t.powerAlertEnabled)
            .putInt(profileAlertKey(profile, "warn_power_max_w"), t.powerMaxWatts.coerceIn(50, 1500))
            .putBoolean(profileAlertKey(profile, "beep_power_enabled"), t.beepPowerEnabled)
            .putString(profileAlertKey(profile, "beep_power_tone"), t.beepPowerTone.name)
            .putBoolean(profileAlertKey(profile, "warn_hr_enabled"), t.hrAlertEnabled)
            .putInt(profileAlertKey(profile, "warn_hr_max_bpm"), t.hrMaxBpm.coerceIn(80, 230))
            .putBoolean(profileAlertKey(profile, "beep_hr_enabled"), t.beepHrEnabled)
            .putString(profileAlertKey(profile, "beep_hr_tone"), t.beepHrTone.name)
            .apply()
    }

    fun warningThresholdsForProfile(profile: RideProfile): WarningThresholds {
        val def = WarningThresholds()
        return WarningThresholds(
            pcoEnabled = sp.getBoolean(profileAlertKey(profile, "warn_pco_enabled"), def.pcoEnabled),
            pcoLeftMaxMm = sp.getInt(profileAlertKey(profile, "warn_pco_left_mm"), def.pcoLeftMaxMm).coerceIn(0, 20),
            pcoRightMaxMm = sp.getInt(profileAlertKey(profile, "warn_pco_right_mm"), def.pcoRightMaxMm).coerceIn(0, 20),
            beepPcoEnabled = sp.getBoolean(profileAlertKey(profile, "beep_pco_enabled"), def.beepPcoEnabled),
            beepPcoTone = toneFromKey(profileAlertKey(profile, "beep_pco_tone"), def.beepPcoTone),
            arcsEnabled = sp.getBoolean(profileAlertKey(profile, "warn_arcs_enabled"), def.arcsEnabled),
            ppLeftTolerancePct = sp.getInt(profileAlertKey(profile, "warn_pp_left_pct"), def.ppLeftTolerancePct).coerceIn(0, 100),
            ppRightTolerancePct = sp.getInt(profileAlertKey(profile, "warn_pp_right_pct"), def.ppRightTolerancePct).coerceIn(0, 100),
            pppLeftTolerancePct = sp.getInt(profileAlertKey(profile, "warn_ppp_left_pct"), def.pppLeftTolerancePct).coerceIn(0, 100),
            pppRightTolerancePct = sp.getInt(profileAlertKey(profile, "warn_ppp_right_pct"), def.pppRightTolerancePct).coerceIn(0, 100),
            ppStartMaxOffsetDeg = sp.getInt(profileAlertKey(profile, "warn_pp_start_offset_deg"), def.ppStartMaxOffsetDeg).coerceIn(0, 90),
            ppEndMaxOffsetDeg = sp.getInt(profileAlertKey(profile, "warn_pp_end_offset_deg"), def.ppEndMaxOffsetDeg).coerceIn(0, 90),
            pppStartMaxOffsetDeg = sp.getInt(profileAlertKey(profile, "warn_ppp_start_offset_deg"), def.pppStartMaxOffsetDeg).coerceIn(0, 90),
            pppEndMaxOffsetDeg = sp.getInt(profileAlertKey(profile, "warn_ppp_end_offset_deg"), def.pppEndMaxOffsetDeg).coerceIn(0, 90),
            beepArcPpEnabled = sp.getBoolean(profileAlertKey(profile, "beep_arc_pp_enabled"), def.beepArcPpEnabled),
            beepArcPppEnabled = sp.getBoolean(profileAlertKey(profile, "beep_arc_ppp_enabled"), def.beepArcPppEnabled),
            beepArcTone = toneFromKey(profileAlertKey(profile, "beep_arc_tone"), def.beepArcTone),
            phaseImbalanceEnabled = sp.getBoolean(profileAlertKey(profile, "warn_phase_imb_enabled"), def.phaseImbalanceEnabled),
            ppStartMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_pp_start_diff_deg"), def.ppStartMaxDiffDeg).coerceIn(0, 90),
            ppEndMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_pp_end_diff_deg"), def.ppEndMaxDiffDeg).coerceIn(0, 90),
            ppArcMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_pp_arc_diff_deg"), def.ppArcMaxDiffDeg).coerceIn(0, 90),
            pppStartMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_ppp_start_diff_deg"), def.pppStartMaxDiffDeg).coerceIn(0, 90),
            pppEndMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_ppp_end_diff_deg"), def.pppEndMaxDiffDeg).coerceIn(0, 90),
            pppArcMaxDiffDeg = sp.getInt(profileAlertKey(profile, "warn_ppp_arc_diff_deg"), def.pppArcMaxDiffDeg).coerceIn(0, 90),
            beepPhaseImbalanceEnabled = sp.getBoolean(profileAlertKey(profile, "beep_phase_imb_enabled"), def.beepPhaseImbalanceEnabled),
            beepPhaseImbalanceTone = toneFromKey(profileAlertKey(profile, "beep_phase_imb_tone"), def.beepPhaseImbalanceTone),
            balanceEnabled = sp.getBoolean(profileAlertKey(profile, "warn_balance_enabled"), def.balanceEnabled),
            balanceMaxImbalancePct = sp.getInt(profileAlertKey(profile, "warn_balance_max_pct"), def.balanceMaxImbalancePct).coerceIn(0, 25),
            beepBalanceEnabled = sp.getBoolean(profileAlertKey(profile, "beep_balance_enabled"), def.beepBalanceEnabled),
            beepBalanceTone = toneFromKey(profileAlertKey(profile, "beep_balance_tone"), def.beepBalanceTone),
            cadenceEnabled = sp.getBoolean(profileAlertKey(profile, "warn_cadence_enabled"), def.cadenceEnabled),
            cadenceMinRpm = sp.getInt(profileAlertKey(profile, "warn_cadence_min_rpm"), def.cadenceMinRpm).coerceIn(0, 130),
            cadenceMaxRpm = sp.getInt(profileAlertKey(profile, "warn_cadence_max_rpm"), def.cadenceMaxRpm).coerceIn(0, 180),
            beepCadenceEnabled = sp.getBoolean(profileAlertKey(profile, "beep_cadence_enabled"), def.beepCadenceEnabled),
            beepCadenceTone = toneFromKey(profileAlertKey(profile, "beep_cadence_tone"), def.beepCadenceTone),
            powerAlertEnabled = sp.getBoolean(profileAlertKey(profile, "warn_power_enabled"), def.powerAlertEnabled),
            powerMaxWatts = sp.getInt(profileAlertKey(profile, "warn_power_max_w"), def.powerMaxWatts).coerceIn(50, 1500),
            beepPowerEnabled = sp.getBoolean(profileAlertKey(profile, "beep_power_enabled"), def.beepPowerEnabled),
            beepPowerTone = toneFromKey(profileAlertKey(profile, "beep_power_tone"), def.beepPowerTone),
            hrAlertEnabled = sp.getBoolean(profileAlertKey(profile, "warn_hr_enabled"), def.hrAlertEnabled),
            hrMaxBpm = sp.getInt(profileAlertKey(profile, "warn_hr_max_bpm"), def.hrMaxBpm).coerceIn(80, 230),
            beepHrEnabled = sp.getBoolean(profileAlertKey(profile, "beep_hr_enabled"), def.beepHrEnabled),
            beepHrTone = toneFromKey(profileAlertKey(profile, "beep_hr_tone"), def.beepHrTone),
        )
    }

    private fun migrateLegacyAlertsIfNeeded() {
        val marker = profileAlertKey(RideProfile.ROAD, "warn_power_max_w")
        if (sp.contains(marker)) return
        val legacy = WarningThresholds(
            pcoEnabled = sp.getBoolean("warn_pco_enabled", false),
            pcoLeftMaxMm = sp.getInt("warn_pco_left_mm", 0).coerceIn(0, 20),
            pcoRightMaxMm = sp.getInt("warn_pco_right_mm", 0).coerceIn(0, 20),
            beepPcoEnabled = sp.getBoolean("beep_pco_enabled", false),
            beepPcoTone = toneFromKey("beep_pco_tone", AlertToneProfile.TONE_C),
            arcsEnabled = sp.getBoolean("warn_arcs_enabled", false),
            ppLeftTolerancePct = sp.getInt("warn_pp_left_pct", 0).coerceIn(0, 100),
            ppRightTolerancePct = sp.getInt("warn_pp_right_pct", 0).coerceIn(0, 100),
            pppLeftTolerancePct = sp.getInt("warn_ppp_left_pct", 0).coerceIn(0, 100),
            pppRightTolerancePct = sp.getInt("warn_ppp_right_pct", 0).coerceIn(0, 100),
            ppStartMaxOffsetDeg = sp.getInt("warn_pp_start_offset_deg", 0).coerceIn(0, 90),
            ppEndMaxOffsetDeg = sp.getInt("warn_pp_end_offset_deg", 0).coerceIn(0, 90),
            pppStartMaxOffsetDeg = sp.getInt("warn_ppp_start_offset_deg", 0).coerceIn(0, 90),
            pppEndMaxOffsetDeg = sp.getInt("warn_ppp_end_offset_deg", 0).coerceIn(0, 90),
            beepArcPpEnabled = sp.getBoolean("beep_arc_pp_enabled", false),
            beepArcPppEnabled = sp.getBoolean("beep_arc_ppp_enabled", false),
            beepArcTone = toneFromKey("beep_arc_tone", AlertToneProfile.TONE_B),
            phaseImbalanceEnabled = sp.getBoolean("warn_phase_imb_enabled", false),
            ppStartMaxDiffDeg = sp.getInt("warn_pp_start_diff_deg", 0).coerceIn(0, 90),
            ppEndMaxDiffDeg = sp.getInt("warn_pp_end_diff_deg", 0).coerceIn(0, 90),
            ppArcMaxDiffDeg = sp.getInt("warn_pp_arc_diff_deg", 0).coerceIn(0, 90),
            pppStartMaxDiffDeg = sp.getInt("warn_ppp_start_diff_deg", 0).coerceIn(0, 90),
            pppEndMaxDiffDeg = sp.getInt("warn_ppp_end_diff_deg", 0).coerceIn(0, 90),
            pppArcMaxDiffDeg = sp.getInt("warn_ppp_arc_diff_deg", 0).coerceIn(0, 90),
            beepPhaseImbalanceEnabled = sp.getBoolean("beep_phase_imb_enabled", false),
            beepPhaseImbalanceTone = toneFromKey("beep_phase_imb_tone", AlertToneProfile.TONE_G),
            balanceEnabled = sp.getBoolean("warn_balance_enabled", false),
            balanceMaxImbalancePct = sp.getInt("warn_balance_max_pct", 0).coerceIn(0, 25),
            beepBalanceEnabled = sp.getBoolean("beep_balance_enabled", false),
            beepBalanceTone = toneFromKey("beep_balance_tone", AlertToneProfile.TONE_A),
            cadenceEnabled = sp.getBoolean("warn_cadence_enabled", false),
            cadenceMinRpm = sp.getInt("warn_cadence_min_rpm", 0).coerceIn(0, 130),
            cadenceMaxRpm = sp.getInt("warn_cadence_max_rpm", 0).coerceIn(0, 180),
            beepCadenceEnabled = sp.getBoolean("beep_cadence_enabled", false),
            beepCadenceTone = toneFromKey("beep_cadence_tone", AlertToneProfile.TONE_D),
            powerAlertEnabled = sp.getBoolean("warn_power_enabled", false),
            powerMaxWatts = sp.getInt("warn_power_max_w", 350).coerceIn(50, 1500),
            beepPowerEnabled = sp.getBoolean("beep_power_enabled", false),
            beepPowerTone = toneFromKey("beep_power_tone", AlertToneProfile.TONE_E),
            hrAlertEnabled = sp.getBoolean("warn_hr_enabled", false),
            hrMaxBpm = sp.getInt("warn_hr_max_bpm", 175).coerceIn(80, 230),
            beepHrEnabled = sp.getBoolean("beep_hr_enabled", false),
            beepHrTone = toneFromKey("beep_hr_tone", AlertToneProfile.TONE_F),
        )
        saveWarningThresholds(RideProfile.ROAD, legacy)
    }

    var warnPcoEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).pcoEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pcoEnabled = v) }

    var warnPcoLeftMaxMm: Int
        get() = warningThresholdsForProfile(activeRideProfile).pcoLeftMaxMm
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pcoLeftMaxMm = v.coerceIn(0, 20)) }

    var warnPcoRightMaxMm: Int
        get() = warningThresholdsForProfile(activeRideProfile).pcoRightMaxMm
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pcoRightMaxMm = v.coerceIn(0, 20)) }

    var beepPcoEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepPcoEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPcoEnabled = v) }

    var beepPcoTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepPcoTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPcoTone = v) }

    var warnArcsEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).arcsEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(arcsEnabled = v) }

    var warnPpLeftTolerancePct: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppLeftTolerancePct
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppLeftTolerancePct = v.coerceIn(0, 100)) }

    var warnPpRightTolerancePct: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppRightTolerancePct
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppRightTolerancePct = v.coerceIn(0, 100)) }

    var warnPppLeftTolerancePct: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppLeftTolerancePct
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppLeftTolerancePct = v.coerceIn(0, 100)) }

    var warnPppRightTolerancePct: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppRightTolerancePct
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppRightTolerancePct = v.coerceIn(0, 100)) }

    var warnPpStartMaxOffsetDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppStartMaxOffsetDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppStartMaxOffsetDeg = v.coerceIn(0, 90)) }

    var warnPpEndMaxOffsetDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppEndMaxOffsetDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppEndMaxOffsetDeg = v.coerceIn(0, 90)) }

    var warnPppStartMaxOffsetDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppStartMaxOffsetDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppStartMaxOffsetDeg = v.coerceIn(0, 90)) }

    var warnPppEndMaxOffsetDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppEndMaxOffsetDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppEndMaxOffsetDeg = v.coerceIn(0, 90)) }

    var beepArcPpEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepArcPpEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepArcPpEnabled = v) }

    var beepArcPppEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepArcPppEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepArcPppEnabled = v) }

    var beepArcTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepArcTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepArcTone = v) }

    var warnPhaseImbalanceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).phaseImbalanceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(phaseImbalanceEnabled = v) }

    var warnPpStartMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppStartMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppStartMaxDiffDeg = v.coerceIn(0, 90)) }

    var warnPpEndMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppEndMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppEndMaxDiffDeg = v.coerceIn(0, 90)) }

    var warnPpArcMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).ppArcMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(ppArcMaxDiffDeg = v.coerceIn(0, 90)) }

    var warnPppStartMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppStartMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppStartMaxDiffDeg = v.coerceIn(0, 90)) }

    var warnPppEndMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppEndMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppEndMaxDiffDeg = v.coerceIn(0, 90)) }

    var warnPppArcMaxDiffDeg: Int
        get() = warningThresholdsForProfile(activeRideProfile).pppArcMaxDiffDeg
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(pppArcMaxDiffDeg = v.coerceIn(0, 90)) }

    var beepPhaseImbalanceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepPhaseImbalanceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPhaseImbalanceEnabled = v) }

    var beepPhaseImbalanceTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepPhaseImbalanceTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPhaseImbalanceTone = v) }

    var warnBalanceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).balanceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(balanceEnabled = v) }

    var warnBalanceMaxImbalancePct: Int
        get() = warningThresholdsForProfile(activeRideProfile).balanceMaxImbalancePct
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(balanceMaxImbalancePct = v.coerceIn(0, 25)) }

    var beepBalanceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepBalanceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepBalanceEnabled = v) }

    var beepBalanceTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepBalanceTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepBalanceTone = v) }

    var warnCadenceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).cadenceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(cadenceEnabled = v) }

    var warnCadenceMinRpm: Int
        get() = warningThresholdsForProfile(activeRideProfile).cadenceMinRpm
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(cadenceMinRpm = v.coerceIn(0, 130)) }

    var warnCadenceMaxRpm: Int
        get() = warningThresholdsForProfile(activeRideProfile).cadenceMaxRpm
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(cadenceMaxRpm = v.coerceIn(0, 180)) }

    var beepCadenceEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepCadenceEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepCadenceEnabled = v) }

    var beepCadenceTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepCadenceTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepCadenceTone = v) }

    var powerAlertEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).powerAlertEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(powerAlertEnabled = v) }

    var powerMaxWatts: Int
        get() = warningThresholdsForProfile(activeRideProfile).powerMaxWatts
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(powerMaxWatts = v.coerceIn(50, 1500)) }

    var beepPowerEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepPowerEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPowerEnabled = v) }

    var beepPowerTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepPowerTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepPowerTone = v) }

    var hrAlertEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).hrAlertEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(hrAlertEnabled = v) }

    var hrMaxBpm: Int
        get() = warningThresholdsForProfile(activeRideProfile).hrMaxBpm
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(hrMaxBpm = v.coerceIn(80, 230)) }

    var beepHrEnabled: Boolean
        get() = warningThresholdsForProfile(activeRideProfile).beepHrEnabled
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepHrEnabled = v) }

    var beepHrTone: AlertToneProfile
        get() = warningThresholdsForProfile(activeRideProfile).beepHrTone
        set(v) = updateProfileAlerts(activeRideProfile) { it.copy(beepHrTone = v) }

    fun warningThresholds(): WarningThresholds = warningThresholdsForProfile(activeRideProfile)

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
            return emptyList()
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
        val top = if (sp.contains(profileStripKey(profile, true))) {
            stripMetricsFromKey(profileStripKey(profile, true))
        } else {
            emptyList()
        }
        val bottom = if (sp.contains(profileStripKey(profile, false))) {
            stripMetricsFromKey(profileStripKey(profile, false))
        } else {
            emptyList()
        }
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