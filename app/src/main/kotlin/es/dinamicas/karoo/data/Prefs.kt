package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences

enum class PowerSecondaryMode { NONE, ONE_FTP_PCT, ONE_ZONE, TWO_BOTH }

enum class ArcSecondaryMode { NONE, ONE_AVG, ONE_LENGTH, TWO_BOTH }

enum class AngleDisplayMode { BOTH, PP_ONLY, PPP_ONLY, NONE }

enum class PageRotationMode { MANUAL_TAP, AUTO_LOOP }

enum class DynamicCycleStyle { MINIMAL_ARC, FILLED_SECTOR, CONCENTRIC_HALO }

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
    val topStripMetrics: List<BottomStripMetric> = emptyList(),
    val bottomStripMetrics: List<BottomStripMetric> = emptyList(),
)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("karoo_biomech_prefs", Context.MODE_PRIVATE)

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

    var ftpWatts: Int
        get() = sp.getInt("ftp_watts", 280).coerceIn(80, 600)
        set(v) = sp.edit().putInt("ftp_watts", v.coerceIn(80, 600)).apply()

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
        get() = stripMetricsFromKey("top_strip_metrics")
        set(v) = saveStripMetrics("top_strip_metrics", v)

    var bottomStripMetrics: List<BottomStripMetric>
        get() = stripMetricsFromKey("bottom_strip_metrics")
        set(v) = saveStripMetrics("bottom_strip_metrics", v)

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
        val key = if (isTopRow) "top_strip_metrics" else "bottom_strip_metrics"
        val current = stripMetricsFromKey(key).toMutableList()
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
        saveStripMetrics(key, current)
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
        topStripMetrics = topStripMetrics,
        bottomStripMetrics = bottomStripMetrics,
    )

    companion object {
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