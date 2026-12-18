package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences

enum class AlertToneProfile(val label: String) {
    OFF("Sin sonido"),
    TONE_A("Tono A"),
    TONE_B("Tono B"),
    TONE_C("Tono C"),
    TONE_D("Tono D"),
}

enum class PageRotationMode {
    MANUAL_TAP,
    AUTO_LOOP,
}

enum class PowerSecondaryMode {
    NONE,
    ONE_FTP_PCT,
    ONE_ZONE,
    TWO_BOTH,
}

enum class ArcSecondaryMode {
    NONE,
    ONE_AVG,
    ONE_LENGTH,
    TWO_BOTH,
}

enum class AngleDisplayMode {
    BOTH,
    PP_ONLY,
    PPP_ONLY,
    NONE,
}

enum class DynamicCycleStyle {
    MINIMAL_ARC,
    FILLED_SECTOR,
    CONCENTRIC_HALO,
}

enum class DynamicFieldId(
    val title: String,
    val shortButtonLabel: String,
    val boxHeader: String,
) {
    BALANCE("Balance", "I+D", "Cinemática I+D · Balance"),
    PCO("PCO", "I+D", "Cinemática I+D · PCO"),
    SMOOTHNESS("Suavidad de pedaleo", "I+D", "Cinemática I+D · Suavidad"),
    TORQUE_EFFICIENCY("Eficiencia del par", "I+D", "Cinemática I+D · Eficiencia"),
    POWER_PHASE("Fase de potencia", "I+D", "Cinemática I+D · Fase (FP)"),
    PEAK_POWER_PHASE("Pico de potencia", "I+D", "Cinemática I+D · Pico (PPP)"),
}

enum class BottomStripMetricGroup(val title: String) {
    POWER("Potencia"),
    CADENCE("Cadencia"),
    POSITION("Posición y cinemática"),
    HEART_RATE("Frecuencia cardíaca"),
    ROUTE("Ruta y sesión"),
}

enum class BottomStripMetric(
    val tag: String,
    val unit: String,
    val label: String,
    val group: BottomStripMetricGroup,
    val subtitle: String = "",
) {
    // Bloque Potencia
    POWER("POT", "W", "Potencia instantánea", BottomStripMetricGroup.POWER, "Potencia W"),
    POWER_3S("P3S", "W", "Potencia instantánea 3s", BottomStripMetricGroup.POWER, "Media 3 s"),
    AVG_POWER("PMED", "W", "Potencia media", BottomStripMetricGroup.POWER, "Media sesión"),
    MAX_POWER("PMAX", "W", "Potencia máxima", BottomStripMetricGroup.POWER, "Pico sesión"),
    NORM_POWER("NP", "W", "Potencia normalizada", BottomStripMetricGroup.POWER, "NP 30 s"),
    FTP_PCT("%FTP", "%", "% potencia FTP", BottomStripMetricGroup.POWER, "Respecto FTP"),

    // Bloque Cadencia
    CADENCE("CAD", "rpm", "Cadencia instantánea", BottomStripMetricGroup.CADENCE, "Cadencia rpm"),
    AVG_CADENCE("CMED", "rpm", "Cadencia media", BottomStripMetricGroup.CADENCE, "Media sesión"),
    MAX_CADENCE("CMAX", "rpm", "Cadencia máxima", BottomStripMetricGroup.CADENCE, "Máxima sesión"),
    MIN_CADENCE("CMIN", "rpm", "Cadencia mínima", BottomStripMetricGroup.CADENCE, "Mínima sesión"),

    // Bloque Posición y cinemática
    POSITION_PCT("PIE/SEN", "%", "% de pie/sentado", BottomStripMetricGroup.POSITION, "Reparto %"),
    POSITION_TIME("T.PIE/SEN", "", "Tiempo de pie/sentado", BottomStripMetricGroup.POSITION, "Duración"),
    STAND_COUNT("VECES PIE", "", "Veces de pie", BottomStripMetricGroup.POSITION, "Contador"),

    // Bloque Frecuencia cardíaca
    HEART_RATE("FC", "bpm", "Frecuencia cardíaca", BottomStripMetricGroup.HEART_RATE, "Pulsaciones"),
    MAX_HR("FCMAX", "bpm", "Pulso máximo", BottomStripMetricGroup.HEART_RATE, "Pico FC"),

    // Bloque Ruta y sesión
    SPEED("VEL", "km/h", "Velocidad", BottomStripMetricGroup.ROUTE, "Instantánea"),
    AVG_SPEED("VMED", "km/h", "Velocidad media", BottomStripMetricGroup.ROUTE, "Media ruta"),
    DISTANCE("DIST", "km", "Distancia", BottomStripMetricGroup.ROUTE, "Acumulada"),
    GRADE("PEND", "%", "Pendiente", BottomStripMetricGroup.ROUTE, "Inclinación"),
    ELEVATION("ALT", "m", "Desnivel", BottomStripMetricGroup.ROUTE, "Ganancia"),
    TEMPERATURE("TEMP", "°C", "Temperatura", BottomStripMetricGroup.ROUTE, "Ambiente"),
    TIME("TIEMPO", "", "Tiempo de actividad", BottomStripMetricGroup.ROUTE, "Cronómetro"),
    ;

    val title: String get() = label

    companion object {
        const val MAX_STRIP_METRICS = 4

        fun grouped(): Map<BottomStripMetricGroup, List<BottomStripMetric>> =
            entries.groupBy { it.group }

        val DEFAULT_TOP_STRIP = listOf(
            POWER,
            POWER_3S,
            AVG_POWER,
            NORM_POWER,
        )

        val DEFAULT_BOTTOM_STRIP = listOf(
            FTP_PCT,
            POSITION_PCT,
            POSITION_TIME,
            STAND_COUNT,
        )
    }
}

data class WarningThresholds(
    val arcsEnabled: Boolean = true,
    val ppLeftTolerancePct: Int = 15,
    val ppRightTolerancePct: Int = 15,
    val pppLeftTolerancePct: Int = 15,
    val pppRightTolerancePct: Int = 15,
    val pcoEnabled: Boolean = true,
    val pcoLeftMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val pcoRightMaxMm: Int = DEFAULT_PCO_MAX_MM,
    val balanceEnabled: Boolean = true,
    val balanceMaxImbalancePct: Int = 10,
    val cadenceEnabled: Boolean = false,
    val cadenceMinRpm: Int = 60,
    val cadenceMaxRpm: Int = 110,
    val powerAlertEnabled: Boolean = false,
    val powerMaxWatts: Int = 450,
    val hrAlertEnabled: Boolean = false,
    val hrMaxBpm: Int = 175,
    val beepPcoEnabled: Boolean = false,
    val beepPcoTone: AlertToneProfile = AlertToneProfile.OFF,
    val beepArcPpEnabled: Boolean = false,
    val beepArcPppEnabled: Boolean = false,
    val beepArcTone: AlertToneProfile = AlertToneProfile.OFF,
    val beepBalanceEnabled: Boolean = false,
    val beepBalanceTone: AlertToneProfile = AlertToneProfile.OFF,
    val beepCadenceEnabled: Boolean = false,
    val beepCadenceTone: AlertToneProfile = AlertToneProfile.OFF,
) {
    companion object {
        const val DEFAULT_PCO_MAX_MM = 12
        const val STANDARD_PP_MIN_DEG = 340.0
        const val STANDARD_PP_MAX_DEG = 205.0
        const val STANDARD_PPP_MIN_DEG = 60.0
        const val STANDARD_PPP_MAX_DEG = 135.0
    }
}

data class PhaseDisplayConfig(
    val sectionTitle: String = "Cinemática I+D",
    val accessButtonLabel: String = "I+D",
    val ftpWatts: Int = 280,
    val dynamicFieldOrder: List<DynamicFieldId> = DynamicFieldId.entries.toList(),
    val enabledDynamicFields: Set<DynamicFieldId> = DynamicFieldId.entries.toSet(),
    val pageRotationMode: PageRotationMode = PageRotationMode.MANUAL_TAP,
    val pageAutoLoopSeconds: Int = 5,
    val manualPageIndex: Int = 0,
    val angleDisplayMode: AngleDisplayMode = AngleDisplayMode.BOTH,
    val dynamicCycleStyle: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    val powerSecondaryMode: PowerSecondaryMode = PowerSecondaryMode.TWO_BOTH,
    val fpSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.ONE_AVG,
    val pppSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.ONE_AVG,
    val showSecPower: Boolean = true,
    val showSecCadence: Boolean = true,
    val showSecBalance: Boolean = true,
    val showSecSmoothness: Boolean = true,
    val showSecTorqueEfficiency: Boolean = true,
    val showSecPosition: Boolean = true,
    val showSecPp: Boolean = true,
    val showSecPpp: Boolean = true,
    val showNowPpRange: Boolean = true,
    val showNowPppRange: Boolean = true,
    val topStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_TOP_STRIP,
    val bottomStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_BOTTOM_STRIP,
    val hrAlertEnabled: Boolean = false,
    val hrMaxBpm: Int = 175,
    val powerAlertEnabled: Boolean = false,
    val powerMaxWatts: Int = 450,
)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("dinamicas_prefs", Context.MODE_PRIVATE)

    var deviceNumber: Int
        get() = sp.getInt("device_number", 0)
        set(v) = sp.edit().putInt("device_number", v).apply()

    var currentRideId: Long
        get() = sp.getLong("current_ride_id", 0L)
        set(v) = sp.edit().putLong("current_ride_id", v).apply()

    var ftpWatts: Int
        get() = sp.getInt("ftp_watts", 280)
        set(v) = sp.edit().putInt("ftp_watts", v.coerceIn(50, 800)).apply()

    var manualPageIndex: Int
        get() = sp.getInt("manual_page_index", 0)
        set(v) = sp.edit().putInt("manual_page_index", v.coerceAtLeast(0)).apply()

    fun advanceManualPage(
        pageCount: Int = enabledDynamicFields.size.coerceAtLeast(1),
        delta: Int = 1,
    ): Int {
        val total = pageCount.coerceAtLeast(1)
        val next = ((manualPageIndex + delta) % total + total) % total
        manualPageIndex = next
        return next
    }

    var pageAutoLoopSeconds: Int
        get() = sp.getInt("page_auto_loop_seconds", 5)
        set(v) = sp.edit().putInt("page_auto_loop_seconds", v.coerceIn(2, 60)).apply()

    var autoLoopSeconds: Int
        get() = pageAutoLoopSeconds
        set(v) {
            pageAutoLoopSeconds = v
        }

    var pageAutoLoop: Boolean
        get() = pageRotationMode == PageRotationMode.AUTO_LOOP
        set(v) {
            pageRotationMode = if (v) PageRotationMode.AUTO_LOOP else PageRotationMode.MANUAL_TAP
        }

    var pageTapRotation: Boolean
        get() = sp.getBoolean("page_tap_rotation", pageRotationMode == PageRotationMode.MANUAL_TAP)
        set(v) {
            sp.edit().putBoolean("page_tap_rotation", v).apply()
            if (v) pageRotationMode = PageRotationMode.MANUAL_TAP
        }

    var pageRotationMode: PageRotationMode
        get() = enumFromName(sp.getString("page_rotation_mode", null), PageRotationMode.MANUAL_TAP)
        set(v) = sp.edit().putString("page_rotation_mode", v.name).apply()

    var angleDisplayMode: AngleDisplayMode
        get() = enumFromName(sp.getString("angle_display_mode", null), AngleDisplayMode.BOTH)
        set(v) = sp.edit().putString("angle_display_mode", v.name).apply()

    var dynamicCycleStyle: DynamicCycleStyle
        get() = enumFromName(sp.getString("dynamic_cycle_style", null), DynamicCycleStyle.MINIMAL_ARC)
        set(v) = sp.edit().putString("dynamic_cycle_style", v.name).apply()

    var powerSecondaryMode: PowerSecondaryMode
        get() = enumFromName(sp.getString("power_secondary_mode", null), PowerSecondaryMode.TWO_BOTH)
        set(v) = sp.edit().putString("power_secondary_mode", v.name).apply()

    var fpSecondaryMode: ArcSecondaryMode
        get() = enumFromName(sp.getString("fp_secondary_mode", null), ArcSecondaryMode.ONE_AVG)
        set(v) = sp.edit().putString("fp_secondary_mode", v.name).apply()

    var pppSecondaryMode: ArcSecondaryMode
        get() = enumFromName(sp.getString("ppp_secondary_mode", null), ArcSecondaryMode.ONE_AVG)
        set(v) = sp.edit().putString("ppp_secondary_mode", v.name).apply()

    var showAvgPp: Boolean
        get() = fpSecondaryMode == ArcSecondaryMode.ONE_AVG || fpSecondaryMode == ArcSecondaryMode.TWO_BOTH
        set(v) {
            fpSecondaryMode = if (v) ArcSecondaryMode.ONE_AVG else ArcSecondaryMode.NONE
        }

    var showAvgPpp: Boolean
        get() = pppSecondaryMode == ArcSecondaryMode.ONE_AVG || pppSecondaryMode == ArcSecondaryMode.TWO_BOTH
        set(v) {
            pppSecondaryMode = if (v) ArcSecondaryMode.ONE_AVG else ArcSecondaryMode.NONE
        }

    var showNowPpRange: Boolean
        get() = sp.getBoolean("show_now_pp_range", true)
        set(v) = sp.edit().putBoolean("show_now_pp_range", v).apply()

    var showNowPppRange: Boolean
        get() = sp.getBoolean("show_now_ppp_range", true)
        set(v) = sp.edit().putBoolean("show_now_ppp_range", v).apply()

    var showSecPower: Boolean
        get() = sp.getBoolean("show_sec_power", true)
        set(v) = sp.edit().putBoolean("show_sec_power", v).apply()

    var showSecCadence: Boolean
        get() = sp.getBoolean("show_sec_cadence", true)
        set(v) = sp.edit().putBoolean("show_sec_cadence", v).apply()

    var showSecBalance: Boolean
        get() = sp.getBoolean("show_sec_balance", true)
        set(v) = sp.edit().putBoolean("show_sec_balance", v).apply()

    var showSecSmoothness: Boolean
        get() = sp.getBoolean("show_sec_smoothness", true)
        set(v) = sp.edit().putBoolean("show_sec_smoothness", v).apply()

    var showSecTorqueEfficiency: Boolean
        get() = sp.getBoolean("show_sec_torque_efficiency", true)
        set(v) = sp.edit().putBoolean("show_sec_torque_efficiency", v).apply()

    var showSecPosition: Boolean
        get() = sp.getBoolean("show_sec_position", true)
        set(v) = sp.edit().putBoolean("show_sec_position", v).apply()

    var showSecPp: Boolean
        get() = sp.getBoolean("show_sec_pp", true)
        set(v) = sp.edit().putBoolean("show_sec_pp", v).apply()

    var showSecFp: Boolean
        get() = showSecPp
        set(v) {
            showSecPp = v
        }

    var showSecPpp: Boolean
        get() = sp.getBoolean("show_sec_ppp", true)
        set(v) = sp.edit().putBoolean("show_sec_ppp", v).apply()

    var warnArcsEnabled: Boolean
        get() = sp.getBoolean("warn_arcs_enabled", true)
        set(v) = sp.edit().putBoolean("warn_arcs_enabled", v).apply()

    var warnPpLeftTolerancePct: Int
        get() = sp.getInt("warn_pp_left_tol", 15)
        set(v) = sp.edit().putInt("warn_pp_left_tol", v.coerceIn(0, 100)).apply()

    var warnPpRightTolerancePct: Int
        get() = sp.getInt("warn_pp_right_tol", 15)
        set(v) = sp.edit().putInt("warn_pp_right_tol", v.coerceIn(0, 100)).apply()

    var warnPppLeftTolerancePct: Int
        get() = sp.getInt("warn_ppp_left_tol", 15)
        set(v) = sp.edit().putInt("warn_ppp_left_tol", v.coerceIn(0, 100)).apply()

    var warnPppRightTolerancePct: Int
        get() = sp.getInt("warn_ppp_right_tol", 15)
        set(v) = sp.edit().putInt("warn_ppp_right_tol", v.coerceIn(0, 100)).apply()

    var warnPcoEnabled: Boolean
        get() = sp.getBoolean("warn_pco_enabled", true)
        set(v) = sp.edit().putBoolean("warn_pco_enabled", v).apply()

    var warnPcoLeftMaxMm: Int
        get() = sp.getInt("warn_pco_left_max", WarningThresholds.DEFAULT_PCO_MAX_MM)
        set(v) = sp.edit().putInt("warn_pco_left_max", v.coerceIn(0, 20)).apply()

    var warnPcoRightMaxMm: Int
        get() = sp.getInt("warn_pco_right_max", WarningThresholds.DEFAULT_PCO_MAX_MM)
        set(v) = sp.edit().putInt("warn_pco_right_max", v.coerceIn(0, 20)).apply()

    var warnBalanceEnabled: Boolean
        get() = sp.getBoolean("warn_balance_enabled", true)
        set(v) = sp.edit().putBoolean("warn_balance_enabled", v).apply()

    var warnBalanceMaxImbalancePct: Int
        get() = sp.getInt("warn_balance_max_imb", 10)
        set(v) = sp.edit().putInt("warn_balance_max_imb", v.coerceIn(0, 25)).apply()

    var warnCadenceEnabled: Boolean
        get() = sp.getBoolean("warn_cadence_enabled", false)
        set(v) = sp.edit().putBoolean("warn_cadence_enabled", v).apply()

    var warnCadenceMinRpm: Int
        get() = sp.getInt("warn_cadence_min_rpm", 60)
        set(v) = sp.edit().putInt("warn_cadence_min_rpm", v.coerceIn(0, 130)).apply()

    var warnCadenceMaxRpm: Int
        get() = sp.getInt("warn_cadence_max_rpm", 110)
        set(v) = sp.edit().putInt("warn_cadence_max_rpm", v.coerceIn(50, 180)).apply()

    var powerAlertEnabled: Boolean
        get() = sp.getBoolean("power_alert_enabled", false)
        set(v) = sp.edit().putBoolean("power_alert_enabled", v).apply()

    var powerMaxWatts: Int
        get() = sp.getInt("power_max_watts", 450)
        set(v) = sp.edit().putInt("power_max_watts", v.coerceIn(50, 1500)).apply()

    var hrAlertEnabled: Boolean
        get() = sp.getBoolean("hr_alert_enabled", false)
        set(v) = sp.edit().putBoolean("hr_alert_enabled", v).apply()

    var hrMaxBpm: Int
        get() = sp.getInt("hr_max_bpm", 175)
        set(v) = sp.edit().putInt("hr_max_bpm", v.coerceIn(80, 230)).apply()

    var beepPcoEnabled: Boolean
        get() = sp.getBoolean("beep_pco_enabled", false)
        set(v) = sp.edit().putBoolean("beep_pco_enabled", v).apply()

    var beepPcoTone: AlertToneProfile
        get() = enumFromName(sp.getString("beep_pco_tone", null), AlertToneProfile.OFF)
        set(v) = sp.edit().putString("beep_pco_tone", v.name).apply()

    var beepArcPpEnabled: Boolean
        get() = sp.getBoolean("beep_arc_pp_enabled", false)
        set(v) = sp.edit().putBoolean("beep_arc_pp_enabled", v).apply()

    var beepArcPppEnabled: Boolean
        get() = sp.getBoolean("beep_arc_ppp_enabled", false)
        set(v) = sp.edit().putBoolean("beep_arc_ppp_enabled", v).apply()

    var beepArcTone: AlertToneProfile
        get() = enumFromName(sp.getString("beep_arc_tone", null), AlertToneProfile.OFF)
        set(v) = sp.edit().putString("beep_arc_tone", v.name).apply()

    var beepBalanceEnabled: Boolean
        get() = sp.getBoolean("beep_balance_enabled", false)
        set(v) = sp.edit().putBoolean("beep_balance_enabled", v).apply()

    var beepBalanceTone: AlertToneProfile
        get() = enumFromName(sp.getString("beep_balance_tone", null), AlertToneProfile.OFF)
        set(v) = sp.edit().putString("beep_balance_tone", v.name).apply()

    var beepCadenceEnabled: Boolean
        get() = sp.getBoolean("beep_cadence_enabled", false)
        set(v) = sp.edit().putBoolean("beep_cadence_enabled", v).apply()

    var beepCadenceTone: AlertToneProfile
        get() = enumFromName(sp.getString("beep_cadence_tone", null), AlertToneProfile.OFF)
        set(v) = sp.edit().putString("beep_cadence_tone", v.name).apply()

    var topStripMetrics: List<BottomStripMetric>
        get() = metricListFromCsv(sp.getString("top_strip_metrics", null), BottomStripMetric.DEFAULT_TOP_STRIP)
        set(v) = sp.edit().putString("top_strip_metrics", metricListToCsv(v)).apply()

    var bottomStripMetrics: List<BottomStripMetric>
        get() = metricListFromCsv(sp.getString("bottom_strip_metrics", null), BottomStripMetric.DEFAULT_BOTTOM_STRIP)
        set(v) = sp.edit().putString("bottom_strip_metrics", metricListToCsv(v)).apply()

    fun setStripSlotMetric(isTopRow: Boolean, slotIndex: Int, metric: BottomStripMetric) {
        val current = (if (isTopRow) topStripMetrics else bottomStripMetrics).toMutableList()
        while (current.size < BottomStripMetric.MAX_STRIP_METRICS) {
            val fallback = if (isTopRow) BottomStripMetric.DEFAULT_TOP_STRIP else BottomStripMetric.DEFAULT_BOTTOM_STRIP
            current.add(fallback[current.size % fallback.size])
        }
        val idx = slotIndex.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        current[idx] = metric
        val normalized = current.distinct().take(BottomStripMetric.MAX_STRIP_METRICS)
        if (isTopRow) topStripMetrics = normalized else bottomStripMetrics = normalized
    }

    var dynamicFieldOrder: List<DynamicFieldId>
        get() {
            val raw = sp.getString("dynamic_field_order", null) ?: return DynamicFieldId.entries.toList()
            val parsed = raw.split(",").mapNotNull { token ->
                DynamicFieldId.entries.firstOrNull { it.name == token.trim() }
            }
            val missing = DynamicFieldId.entries.filter { it !in parsed }
            return (parsed + missing).ifEmpty { DynamicFieldId.entries.toList() }
        }
        set(v) = sp.edit().putString("dynamic_field_order", v.joinToString(",") { it.name }).apply()

    var enabledDynamicFields: Set<DynamicFieldId>
        get() {
            val raw = sp.getString("enabled_dynamic_fields", null) ?: return DynamicFieldId.entries.toSet()
            val parsed = raw.split(",").mapNotNull { token ->
                DynamicFieldId.entries.firstOrNull { it.name == token.trim() }
            }.toSet()
            return parsed.ifEmpty { DynamicFieldId.entries.toSet() }
        }
        set(v) = sp.edit().putString("enabled_dynamic_fields", v.joinToString(",") { it.name }).apply()

    fun setFieldEnabled(field: DynamicFieldId, enabled: Boolean) {
        val updated = enabledDynamicFields.toMutableSet()
        if (enabled) updated.add(field) else updated.remove(field)
        enabledDynamicFields = updated.ifEmpty { setOf(field) }
    }

    fun moveField(field: DynamicFieldId, delta: Int) {
        val order = dynamicFieldOrder.toMutableList()
        val idx = order.indexOf(field)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, order.lastIndex)
        if (target == idx) return
        order.removeAt(idx)
        order.add(target, field)
        dynamicFieldOrder = order
    }

    fun warningThresholds(): WarningThresholds = WarningThresholds(
        arcsEnabled = warnArcsEnabled,
        ppLeftTolerancePct = warnPpLeftTolerancePct,
        ppRightTolerancePct = warnPpRightTolerancePct,
        pppLeftTolerancePct = warnPppLeftTolerancePct,
        pppRightTolerancePct = warnPppRightTolerancePct,
        pcoEnabled = warnPcoEnabled,
        pcoLeftMaxMm = warnPcoLeftMaxMm,
        pcoRightMaxMm = warnPcoRightMaxMm,
        balanceEnabled = warnBalanceEnabled,
        balanceMaxImbalancePct = warnBalanceMaxImbalancePct,
        cadenceEnabled = warnCadenceEnabled,
        cadenceMinRpm = warnCadenceMinRpm,
        cadenceMaxRpm = warnCadenceMaxRpm,
        powerAlertEnabled = powerAlertEnabled,
        powerMaxWatts = powerMaxWatts,
        hrAlertEnabled = hrAlertEnabled,
        hrMaxBpm = hrMaxBpm,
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

    fun phaseDisplayConfig(): PhaseDisplayConfig = PhaseDisplayConfig(
        ftpWatts = ftpWatts,
        dynamicFieldOrder = dynamicFieldOrder,
        enabledDynamicFields = enabledDynamicFields,
        pageRotationMode = pageRotationMode,
        pageAutoLoopSeconds = pageAutoLoopSeconds,
        manualPageIndex = manualPageIndex,
        angleDisplayMode = angleDisplayMode,
        dynamicCycleStyle = dynamicCycleStyle,
        powerSecondaryMode = powerSecondaryMode,
        fpSecondaryMode = fpSecondaryMode,
        pppSecondaryMode = pppSecondaryMode,
        showSecPower = showSecPower,
        showSecCadence = showSecCadence,
        showSecBalance = showSecBalance,
        showSecSmoothness = showSecSmoothness,
        showSecTorqueEfficiency = showSecTorqueEfficiency,
        showSecPosition = showSecPosition,
        showSecPp = showSecPp,
        showSecPpp = showSecPpp,
        showNowPpRange = showNowPpRange,
        showNowPppRange = showNowPppRange,
        topStripMetrics = topStripMetrics,
        bottomStripMetrics = bottomStripMetrics,
        hrAlertEnabled = hrAlertEnabled,
        hrMaxBpm = hrMaxBpm,
        powerAlertEnabled = powerAlertEnabled,
        powerMaxWatts = powerMaxWatts,
    )

    private fun metricListToCsv(list: List<BottomStripMetric>): String =
        list.distinct().take(BottomStripMetric.MAX_STRIP_METRICS).joinToString(",") { it.name }

    private fun metricListFromCsv(raw: String?, fallback: List<BottomStripMetric>): List<BottomStripMetric> {
        if (raw.isNullOrBlank()) return fallback
        val parsed = raw.split(",")
            .mapNotNull { token -> BottomStripMetric.entries.firstOrNull { it.name == token.trim() } }
            .distinct()
            .take(BottomStripMetric.MAX_STRIP_METRICS)
        return parsed.ifEmpty { fallback }
    }

    private inline fun <reified T : Enum<T>> enumFromName(name: String?, fallback: T): T {
        if (name.isNullOrBlank()) return fallback
        return enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }
}