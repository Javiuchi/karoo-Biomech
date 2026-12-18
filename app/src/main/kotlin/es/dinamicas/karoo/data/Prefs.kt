package es.dinamicas.karoo.data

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
) {
    // Bloque Potencia
    POWER("POT", "W", "Potencia instantánea", BottomStripMetricGroup.POWER),
    POWER_3S("P3S", "W", "Potencia instantánea 3s", BottomStripMetricGroup.POWER),
    AVG_POWER("PMED", "W", "Potencia media", BottomStripMetricGroup.POWER),
    MAX_POWER("PMAX", "W", "Potencia máxima", BottomStripMetricGroup.POWER),
    NORM_POWER("NP", "W", "Potencia normalizada", BottomStripMetricGroup.POWER),
    FTP_PCT("%FTP", "%", "% potencia FTP", BottomStripMetricGroup.POWER),

    // Bloque Cadencia
    CADENCE("CAD", "rpm", "Cadencia instantánea", BottomStripMetricGroup.CADENCE),
    AVG_CADENCE("CMED", "rpm", "Cadencia media", BottomStripMetricGroup.CADENCE),
    MAX_CADENCE("CMAX", "rpm", "Cadencia máxima", BottomStripMetricGroup.CADENCE),
    MIN_CADENCE("CMIN", "rpm", "Cadencia mínima", BottomStripMetricGroup.CADENCE),

    // Bloque Posición y cinemática
    POSITION_PCT("PIE/SEN", "%", "% de pie/sentado", BottomStripMetricGroup.POSITION),
    POSITION_TIME("T.PIE/SEN", "", "Tiempo de pie/sentado", BottomStripMetricGroup.POSITION),
    STAND_COUNT("VECES PIE", "", "Veces de pie", BottomStripMetricGroup.POSITION),

    // Bloque Frecuencia cardíaca
    HEART_RATE("FC", "bpm", "Frecuencia cardíaca", BottomStripMetricGroup.HEART_RATE),
    MAX_HR("FCMAX", "bpm", "Pulso máximo", BottomStripMetricGroup.HEART_RATE),

    // Bloque Ruta y sesión
    SPEED("VEL", "km/h", "Velocidad", BottomStripMetricGroup.ROUTE),
    AVG_SPEED("VMED", "km/h", "Velocidad media", BottomStripMetricGroup.ROUTE),
    DISTANCE("DIST", "km", "Distancia", BottomStripMetricGroup.ROUTE),
    GRADE("PEND", "%", "Pendiente", BottomStripMetricGroup.ROUTE),
    ELEVATION("ALT", "m", "Desnivel", BottomStripMetricGroup.ROUTE),
    TEMPERATURE("TEMP", "°C", "Temperatura", BottomStripMetricGroup.ROUTE),
    TIME("TIEMPO", "", "Tiempo de actividad", BottomStripMetricGroup.ROUTE),
    ;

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
    val showSecBalance: Boolean = true,
    val showSecSmoothness: Boolean = true,
    val showSecTorqueEfficiency: Boolean = true,
    val topStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_TOP_STRIP,
    val bottomStripMetrics: List<BottomStripMetric> = BottomStripMetric.DEFAULT_BOTTOM_STRIP,
    val hrAlertEnabled: Boolean = false,
    val hrMaxBpm: Int = 175,
    val powerAlertEnabled: Boolean = false,
    val powerMaxWatts: Int = 450,
)