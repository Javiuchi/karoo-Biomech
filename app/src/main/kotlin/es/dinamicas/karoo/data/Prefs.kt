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

enum class PageRotationMode {
    TAP,
    AUTO_LOOP,
}

enum class DynamicFieldId(val title: String) {
    POWER("Potencia"),
    BALANCE("Balance"),
    CADENCE("Cadencia"),
    PCO("PCO"),
    POSITION("Posición"),
    SMOOTHNESS("Suavidad de pedaleo"),
    TORQUE_EFFICIENCY("Eficiencia del par"),
    POWER_PHASE("Fase de potencia"),
    PEAK_POWER_PHASE("Pico de potencia"),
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

enum class DynamicCycleStyle(
    val id: Int,
    val title: String,
    val subtitle: String,
) {
    MINIMAL_ARC(1, "1. Arco Puro", "Minimalista"),
    FILLED_SECTOR(2, "2. Sector Relleno", "Banda continua"),
    CONCENTRIC_HALO(3, "3. Halo Concéntrico", "Anillo central");

    companion object {
        fun fromId(id: Int): DynamicCycleStyle =
            entries.firstOrNull { it.id == id } ?: MINIMAL_ARC
    }
}

enum class BottomStripMetric(
    val label: String,
    val tag: String,
    val unit: String,
) {
    SPEED("Velocidad instantánea", "VEL", "km/h"),
    AVG_SPEED("Velocidad media", "MED", "km/h"),
    DISTANCE("Distancia recorrida", "DIST", "km"),
    GRADE("Pendiente actual", "PEND", "%"),
    ELEVATION("Ascenso acumulado", "ALT", "m"),
    TEMPERATURE("Temperatura", "TEMP", "°C"),
    HEART_RATE("Frecuencia cardíaca", "FC", "ppm"),
    CADENCE("Cadencia", "CAD", "rpm"),
    POWER("Potencia", "POT", "W"),
    TIME("Tiempo actividad", "TIEMPO", "");

    companion object {
        val DEFAULT_TOP_STRIP: List<BottomStripMetric> = listOf(
            POWER,
            CADENCE,
            HEART_RATE,
        )
        val DEFAULT_BOTTOM_STRIP: List<BottomStripMetric> = listOf(
            SPEED,
            AVG_SPEED,
            DISTANCE,
        )
        val DEFAULT_STRIP: List<BottomStripMetric> = DEFAULT_BOTTOM_STRIP
        const val MAX_STRIP_METRICS = 3
    }
}

data class PhaseDisplayConfig(
    val autoLoopSeconds: Int = 4,
    val dynamicCycleStyle: DynamicCycleStyle = DynamicCycleStyle.MINIMAL_ARC,
    val dynamicFieldOrder: List<DynamicFieldId> = DynamicFieldId.entries,
    val enabledDynamicFields: List<DynamicFieldId> = DynamicFieldId.entries,
    val powerSecondaryMode: PowerSecondaryMode = PowerSecondaryMode.TWO_BOTH,
    val showSecBalance: Boolean = true,
    val showSecCadence: Boolean = true,
    val showSecPosition: Boolean = true,
    val showSecSmoothness: Boolean = true,
    val showSecTorqueEfficiency: Boolean = true,
    val fpSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.TWO_BOTH,
    val pppSecondaryMode: ArcSecondaryMode = ArcSecondaryMode.TWO_BOTH,
    val showDynamicSecondaryField: Boolean = true,
    val showSecPower: Boolean = true,
    val showSecPco: Boolean = true,
    val showSecFp: Boolean = true,
    val showSecPpp: Boolean = true,
    val showPageFp: Boolean = true,
    val showPagePpp: Boolean = true,
    val showPageBalanceCadence: Boolean = true,
    val showPagePco: Boolean = true,
    val showPagePosition: Boolean = true,
    val showPagePositionTime: Boolean = true,
    val showPagePowerInstant: Boolean = true,
    val showPagePowerAvg: Boolean = true,
    val showPagePowerNorm: Boolean = true,
    val showNowPpRange: Boolean = true,
    val showAvgPp: Boolean = true,
    val showNowPppRange: Boolean = true,
    val showAvgPpp: Boolean = true,
    val pageTapRotation: Boolean = true,
    val pageRotationMode: PageRotationMode = PageRotationMode.TAP,
    val pageAutoLoop: Boolean = false,
    val pageAutoLoopSeconds: Int = 5,
    val manualPageIndex: Int = 0,
    val topStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_TOP_STRIP,
    val bottomStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_BOTTOM_STRIP,
    val hrAlertEnabled: Boolean = true,
    val hrMaxBpm: Int = 175,
    val powerAlertEnabled: Boolean = true,
    val powerMaxWatts: Int = 300,
)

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
    val powerEnabled: Boolean = true,
    val powerMaxWatts: Int = 300,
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

    private fun parseFieldList(key: String, defaultList: List<DynamicFieldId>): List<DynamicFieldId> {
        val raw = sp.getString(key, null)
        if (raw.isNullOrBlank()) return defaultList
        val parsed = raw.split(",")
            .mapNotNull { item ->
                runCatching { DynamicFieldId.valueOf(item.trim()) }.getOrNull()
            }
            .distinct()
        return if (parsed.isEmpty()) defaultList else parsed
    }

    private fun writeFieldList(key: String, list: List<DynamicFieldId>) {
        sp.edit()
            .putString(key, list.distinct().joinToString(",") { it.name })
            .apply()
    }

    var dynamicFieldOrder: List<DynamicFieldId>
        get() {
            val saved = parseFieldList(KEY_DYNAMIC_FIELD_ORDER, DynamicFieldId.entries)
            val missing = DynamicFieldId.entries.filter { !saved.contains(it) }
            return saved + missing
        }
        set(value) {
            val merged = value.distinct() + DynamicFieldId.entries.filter { !value.contains(it) }
            writeFieldList(KEY_DYNAMIC_FIELD_ORDER, merged)
        }

    var enabledDynamicFields: List<DynamicFieldId>
        get() = parseFieldList(KEY_ENABLED_DYNAMIC_FIELDS, DynamicFieldId.entries)
        set(value) = writeFieldList(KEY_ENABLED_DYNAMIC_FIELDS, value)

    fun isFieldEnabled(field: DynamicFieldId): Boolean = enabledDynamicFields.contains(field)

    fun setFieldEnabled(field: DynamicFieldId, enabled: Boolean) {
        val current = enabledDynamicFields.toMutableList()
        if (enabled) {
            if (!current.contains(field)) current.add(field)
        } else {
            current.remove(field)
        }
        enabledDynamicFields = current
    }

    fun moveField(field: DynamicFieldId, delta: Int) {
        val order = dynamicFieldOrder.toMutableList()
        val idx = order.indexOf(field)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, order.lastIndex)
        if (target == idx) return
        val item = order.removeAt(idx)
        order.add(target, item)
        dynamicFieldOrder = order
    }

    var powerSecondaryMode: PowerSecondaryMode
        get() {
            val raw = sp.getString(KEY_POWER_SECONDARY_MODE, PowerSecondaryMode.TWO_BOTH.name)
            return runCatching { PowerSecondaryMode.valueOf(raw ?: "") }.getOrDefault(PowerSecondaryMode.TWO_BOTH)
        }
        set(value) = sp.edit().putString(KEY_POWER_SECONDARY_MODE, value.name).apply()

    var showSecSmoothness: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_SMOOTHNESS, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_SMOOTHNESS, value).apply()

    var showSecTorqueEfficiency: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_TORQUE_EFFICIENCY, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_TORQUE_EFFICIENCY, value).apply()

    var fpSecondaryMode: ArcSecondaryMode
        get() {
            val raw = sp.getString(KEY_FP_SECONDARY_MODE, ArcSecondaryMode.TWO_BOTH.name)
            return runCatching { ArcSecondaryMode.valueOf(raw ?: "") }.getOrDefault(ArcSecondaryMode.TWO_BOTH)
        }
        set(value) = sp.edit().putString(KEY_FP_SECONDARY_MODE, value.name).apply()

    var pppSecondaryMode: ArcSecondaryMode
        get() {
            val raw = sp.getString(KEY_PPP_SECONDARY_MODE, ArcSecondaryMode.TWO_BOTH.name)
            return runCatching { ArcSecondaryMode.valueOf(raw ?: "") }.getOrDefault(ArcSecondaryMode.TWO_BOTH)
        }
        set(value) = sp.edit().putString(KEY_PPP_SECONDARY_MODE, value.name).apply()

    var dynamicCycleStyle: DynamicCycleStyle
        get() = DynamicCycleStyle.fromId(sp.getInt(KEY_DYNAMIC_CYCLE_STYLE, DynamicCycleStyle.MINIMAL_ARC.id))
        set(value) = sp.edit().putInt(KEY_DYNAMIC_CYCLE_STYLE, value.id).apply()

    var showDynamicSecondaryField: Boolean
        get() = sp.getBoolean(KEY_SHOW_DYNAMIC_SECONDARY_FIELD, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_DYNAMIC_SECONDARY_FIELD, value).apply()

    var showSecPower: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_POWER, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_POWER, value).apply()

    var showSecBalance: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_BALANCE, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_BALANCE, value).apply()

    var showSecCadence: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_CADENCE, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_CADENCE, value).apply()

    var showSecPco: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_PCO, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_PCO, value).apply()

    var showSecPosition: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_POSITION, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_POSITION, value).apply()

    var showSecFp: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_FP, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_FP, value).apply()

    var showSecPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_SEC_PPP, showDynamicSecondaryField)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SEC_PPP, value).apply()

    var hrAlertEnabled: Boolean
        get() = sp.getBoolean(KEY_HR_ALERT_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_HR_ALERT_ENABLED, value).apply()

    var hrMaxBpm: Int
        get() = sp.getInt(KEY_HR_MAX_BPM, 175).coerceIn(80, 230)
        set(value) = sp.edit().putInt(KEY_HR_MAX_BPM, value.coerceIn(80, 230)).apply()

    var powerAlertEnabled: Boolean
        get() = sp.getBoolean(KEY_POWER_ALERT_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_POWER_ALERT_ENABLED, value).apply()

    var powerMaxWatts: Int
        get() = sp.getInt(KEY_POWER_MAX_WATTS, 300).coerceIn(50, 1500)
        set(value) = sp.edit().putInt(KEY_POWER_MAX_WATTS, value.coerceIn(50, 1500)).apply()

    private fun parseMetricList(key: String, defaultList: List<BottomStripMetric>): List<BottomStripMetric> {
        val raw = sp.getString(key, null)
        if (raw.isNullOrBlank()) return defaultList
        val parsed = raw.split(",")
            .mapNotNull { item ->
                runCatching { BottomStripMetric.valueOf(item.trim()) }.getOrNull()
            }
            .distinct()
            .take(BottomStripMetric.MAX_STRIP_METRICS)
        return parsed.ifEmpty { defaultList }
    }

    private fun writeMetricList(key: String, list: List<BottomStripMetric>, defaultList: List<BottomStripMetric>) {
        val cleaned = list
            .distinct()
            .take(BottomStripMetric.MAX_STRIP_METRICS)
            .ifEmpty { defaultList }
        sp.edit()
            .putString(key, cleaned.joinToString(",") { it.name })
            .apply()
    }

    var topStripMetrics: List<BottomStripMetric>
        get() = parseMetricList(KEY_TOP_STRIP_METRICS, BottomStripMetric.DEFAULT_TOP_STRIP)
        set(value) = writeMetricList(KEY_TOP_STRIP_METRICS, value, BottomStripMetric.DEFAULT_TOP_STRIP)

    var bottomStripMetrics: List<BottomStripMetric>
        get() = parseMetricList(KEY_BOTTOM_STRIP_METRICS, BottomStripMetric.DEFAULT_BOTTOM_STRIP)
        set(value) = writeMetricList(KEY_BOTTOM_STRIP_METRICS, value, BottomStripMetric.DEFAULT_BOTTOM_STRIP)

    fun setStripSlotMetric(
        isTopRow: Boolean,
        slotIndex: Int,
        metric: BottomStripMetric,
    ): Pair<List<BottomStripMetric>, List<BottomStripMetric>> {
        val safeSlot = slotIndex.coerceIn(0, BottomStripMetric.MAX_STRIP_METRICS - 1)
        val top = topStripMetrics.toMutableList()
        val bot = bottomStripMetrics.toMutableList()

        val target = if (isTopRow) top else bot
        val other = if (isTopRow) bot else top

        while (target.size <= safeSlot) {
            val filler = BottomStripMetric.entries.firstOrNull { !top.contains(it) && !bot.contains(it) }
                ?: BottomStripMetric.SPEED
            target.add(filler)
        }

        val previousInSlot = target[safeSlot]
        if (previousInSlot == metric) {
            return topStripMetrics to bottomStripMetrics
        }

        val existingIndexInTarget = target.indexOf(metric)
        if (existingIndexInTarget >= 0) {
            target[existingIndexInTarget] = previousInSlot
            target[safeSlot] = metric
        } else {
            val existingIndexInOther = other.indexOf(metric)
            if (existingIndexInOther >= 0) {
                if (other.size > 1) {
                    other.removeAt(existingIndexInOther)
                } else {
                    val replacement = BottomStripMetric.entries.firstOrNull {
                        !top.contains(it) && !bot.contains(it) && it != metric && it != previousInSlot
                    } ?: return topStripMetrics to bottomStripMetrics
                    other[existingIndexInOther] = replacement
                }
            }
            target[safeSlot] = metric
        }

        topStripMetrics = top
        bottomStripMetrics = bot
        return topStripMetrics to bottomStripMetrics
    }

    var currentRideId: Long
        get() = sp.getLong(KEY_CURRENT_RIDE_ID, 0L)
        set(value) = sp.edit().putLong(KEY_CURRENT_RIDE_ID, value).apply()

    var deviceNumber: Int
        get() = sp.getInt(KEY_DEVICE_NUMBER, 0)
        set(value) = sp.edit().putInt(KEY_DEVICE_NUMBER, value.coerceAtLeast(0)).apply()

    var pageTapRotation: Boolean
        get() = sp.getBoolean(KEY_PAGE_TAP_ROTATION, !pageAutoLoop)
        set(value) = sp.edit().putBoolean(KEY_PAGE_TAP_ROTATION, value).apply()

    var pageAutoLoop: Boolean
        get() = sp.getBoolean(KEY_PAGE_AUTO_LOOP, false)
        set(value) {
            sp.edit()
                .putBoolean(KEY_PAGE_AUTO_LOOP, value)
                .putBoolean(KEY_PAGE_TAP_ROTATION, !value)
                .putString(
                    KEY_PAGE_ROTATION_MODE,
                    if (value) PageRotationMode.AUTO_LOOP.name else PageRotationMode.TAP.name,
                )
                .apply()
        }

    var autoLoopSeconds: Int
        get() = sp.getInt(KEY_AUTO_LOOP_SEC, 4).coerceIn(2, 60)
        set(value) = sp.edit().putInt(KEY_AUTO_LOOP_SEC, value.coerceIn(2, 60)).apply()

    var showNowPpRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PP_RANGE, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PP_RANGE, value).apply()

    var showAvgPp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PP, value).apply()

    var showNowPppRange: Boolean
        get() = sp.getBoolean(KEY_SHOW_NOW_PPP_RANGE, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_NOW_PPP_RANGE, value).apply()

    var showAvgPpp: Boolean
        get() = sp.getBoolean(KEY_SHOW_AVG_PPP, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_AVG_PPP, value).apply()

    var showPcoPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_PCO, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_PCO, value).apply()

    var showBalanceCadencePage: Boolean
        get() = sp.getBoolean(KEY_PAGE_BAL_CAD, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_BAL_CAD, value).apply()

    var showPositionPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POS, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POS, value).apply()

    var showPositionTimePage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POS_TIME, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POS_TIME, value).apply()

    var showPowerInstantPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POWER_INST, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POWER_INST, value).apply()

    var showPowerAvgPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POWER_AVG, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POWER_AVG, value).apply()

    var showPowerNormPage: Boolean
        get() = sp.getBoolean(KEY_PAGE_POWER_NORM, true)
        set(value) = sp.edit().putBoolean(KEY_PAGE_POWER_NORM, value).apply()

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
        val storedAutoLoop = pageAutoLoop
        val fpEnabled = showNowPpRange || showAvgPp
        val pppEnabled = showNowPppRange || showAvgPpp

        return PhaseDisplayConfig(
            autoLoopSeconds = autoLoopSeconds,
            dynamicCycleStyle = dynamicCycleStyle,
            dynamicFieldOrder = dynamicFieldOrder,
            enabledDynamicFields = enabledDynamicFields,
            powerSecondaryMode = powerSecondaryMode,
            showSecBalance = showSecBalance,
            showSecCadence = showSecCadence,
            showSecPosition = showSecPosition,
            showSecSmoothness = showSecSmoothness,
            showSecTorqueEfficiency = showSecTorqueEfficiency,
            fpSecondaryMode = fpSecondaryMode,
            pppSecondaryMode = pppSecondaryMode,
            showDynamicSecondaryField = showDynamicSecondaryField,
            showSecPower = showSecPower,
            showSecPco = showSecPco,
            showSecFp = showSecFp,
            showSecPpp = showSecPpp,
            showPageFp = fpEnabled,
            showPagePpp = pppEnabled,
            showPageBalanceCadence = showBalanceCadencePage,
            showPagePco = showPcoPage,
            showPagePosition = showPositionPage,
            showPagePositionTime = showPositionTimePage,
            showPagePowerInstant = showPowerInstantPage,
            showPagePowerAvg = showPowerAvgPage,
            showPagePowerNorm = showPowerNormPage,
            showNowPpRange = showNowPpRange,
            showAvgPp = showAvgPp,
            showNowPppRange = showNowPppRange,
            showAvgPpp = showAvgPpp,
            pageTapRotation = pageTapRotation && !storedAutoLoop,
            pageRotationMode = if (storedAutoLoop) PageRotationMode.AUTO_LOOP else PageRotationMode.TAP,
            pageAutoLoop = storedAutoLoop,
            pageAutoLoopSeconds = autoLoopSeconds,
            manualPageIndex = getManualPageIndex(),
            topStripMetrics = topStripMetrics,
            bottomStripMetrics = bottomStripMetrics,
            hrAlertEnabled = hrAlertEnabled,
            hrMaxBpm = hrMaxBpm,
            powerAlertEnabled = powerAlertEnabled,
            powerMaxWatts = powerMaxWatts,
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
        powerEnabled = powerAlertEnabled,
        powerMaxWatts = powerMaxWatts,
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

        private const val KEY_DYNAMIC_FIELD_ORDER = "dynamic_field_order"
        private const val KEY_ENABLED_DYNAMIC_FIELDS = "enabled_dynamic_fields"
        private const val KEY_POWER_SECONDARY_MODE = "power_secondary_mode"
        private const val KEY_SHOW_SEC_SMOOTHNESS = "show_sec_smoothness"
        private const val KEY_SHOW_SEC_TORQUE_EFFICIENCY = "show_sec_torque_efficiency"
        private const val KEY_FP_SECONDARY_MODE = "fp_secondary_mode"
        private const val KEY_PPP_SECONDARY_MODE = "ppp_secondary_mode"

        private const val KEY_DYNAMIC_CYCLE_STYLE = "dynamic_cycle_style"
        private const val KEY_SHOW_DYNAMIC_SECONDARY_FIELD = "show_dynamic_secondary_field"
        private const val KEY_SHOW_SEC_POWER = "show_sec_power"
        private const val KEY_SHOW_SEC_BALANCE = "show_sec_balance"
        private const val KEY_SHOW_SEC_CADENCE = "show_sec_cadence"
        private const val KEY_SHOW_SEC_PCO = "show_sec_pco"
        private const val KEY_SHOW_SEC_POSITION = "show_sec_position"
        private const val KEY_SHOW_SEC_FP = "show_sec_fp"
        private const val KEY_SHOW_SEC_PPP = "show_sec_ppp"
        private const val KEY_TOP_STRIP_METRICS = "top_strip_metrics"
        private const val KEY_BOTTOM_STRIP_METRICS = "bottom_strip_metrics"
        private const val KEY_HR_ALERT_ENABLED = "hr_alert_enabled"
        private const val KEY_HR_MAX_BPM = "hr_max_bpm"
        private const val KEY_POWER_ALERT_ENABLED = "power_alert_enabled"
        private const val KEY_POWER_MAX_WATTS = "power_max_watts"
        private const val KEY_CURRENT_RIDE_ID = "current_ride_id"
        private const val KEY_DEVICE_NUMBER = "device_number"

        private const val KEY_AUTO_LOOP_SEC = "auto_loop_sec"
        private const val KEY_PAGE_BAL_CAD = "show_page_bal_cad"
        private const val KEY_PAGE_PCO = "show_page_pco"
        private const val KEY_PAGE_POS = "show_page_pos"
        private const val KEY_PAGE_POS_TIME = "show_page_pos_time"
        private const val KEY_PAGE_POWER_INST = "show_page_power_inst"
        private const val KEY_PAGE_POWER_AVG = "show_page_power_avg"
        private const val KEY_PAGE_POWER_NORM = "show_page_power_norm"

        private const val KEY_SHOW_AVG_PP = "show_avg_pp"
        private const val KEY_SHOW_NOW_PP_RANGE = "show_now_pp_range"
        private const val KEY_SHOW_AVG_PPP = "show_avg_ppp"
        private const val KEY_SHOW_NOW_PPP_RANGE = "show_now_ppp_range"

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

        fun getManualPageIndex(context: Context): Int = Prefs(context).getManualPageIndex()

        fun advanceManualPage(context: Context, totalPages: Int): Int =
            Prefs(context).advanceManualPage(totalPages)

        fun resetManualPage(context: Context) {
            Prefs(context).resetManualPage()
        }
    }
}