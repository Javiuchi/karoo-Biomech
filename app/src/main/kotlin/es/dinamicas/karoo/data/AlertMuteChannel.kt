package es.dinamicas.karoo.data

enum class AlertNucleus(val labelEs: String, val labelEn: String) {
    ESFUERZO("Esfuerzo", "Effort"),
    SIMETRIA("Simetría", "Symmetry"),
    FASES("Fases", "Phases");

    fun label(spanish: Boolean): String = if (spanish) labelEs else labelEn
}

enum class AlertChannelSoundState {
    NO_RULE,
    SOUND_OFF,
    SOUND_ON,
}

enum class AlertMuteChannel(
    val typeId: String,
    val labelEs: String,
    val labelEn: String,
    val nucleus: AlertNucleus,
) {
    POWER("mute_power", "POTENCIA", "POWER", AlertNucleus.ESFUERZO),
    HR("mute_hr", "FC", "HR", AlertNucleus.ESFUERZO),
    CADENCE("mute_cadence", "CADENCIA", "CADENCE", AlertNucleus.SIMETRIA),
    BALANCE("mute_balance", "BALANCE", "BALANCE", AlertNucleus.SIMETRIA),
    PCO("mute_pco", "PCO", "PCO", AlertNucleus.SIMETRIA),
    FP_ARC("mute_fp_arc", "ARCO FP", "PP ARC", AlertNucleus.FASES),
    PPP_ARC("mute_ppp_arc", "ARCO PPP", "PPP ARC", AlertNucleus.FASES),
    PHASE_IMBALANCE("mute_phase_imbalance", "DESFASE", "IMBALANCE", AlertNucleus.FASES);

    fun label(spanish: Boolean): String = if (spanish) labelEs else labelEn

    fun isRuleConfigured(t: WarningThresholds): Boolean = when (this) {
        POWER ->
            t.powerAlertEnabled && t.powerMaxWatts > 0 && t.beepPowerEnabled && t.beepPowerTone != AlertToneProfile.OFF
        HR ->
            t.hrAlertEnabled && t.hrMaxBpm > 0 && t.beepHrEnabled && t.beepHrTone != AlertToneProfile.OFF
        CADENCE ->
            t.cadenceEnabled && (t.cadenceMinRpm > 0 || t.cadenceMaxRpm > 0) && t.beepCadenceEnabled && t.beepCadenceTone != AlertToneProfile.OFF
        BALANCE ->
            t.balanceEnabled && t.balanceMaxImbalancePct > 0 && t.beepBalanceEnabled && t.beepBalanceTone != AlertToneProfile.OFF
        PCO ->
            t.pcoEnabled && (t.pcoLeftMaxMm > 0 || t.pcoRightMaxMm > 0) && t.beepPcoEnabled && t.beepPcoTone != AlertToneProfile.OFF
        FP_ARC ->
            t.arcsEnabled && t.beepArcPpEnabled && t.beepArcTone != AlertToneProfile.OFF
        PPP_ARC ->
            t.arcsEnabled && t.beepArcPppEnabled && t.beepArcTone != AlertToneProfile.OFF
        PHASE_IMBALANCE ->
            t.beepPhaseImbalanceEnabled && t.beepPhaseImbalanceTone != AlertToneProfile.OFF
    }

    fun soundState(t: WarningThresholds, sessionMuted: Boolean): AlertChannelSoundState {
        if (!isRuleConfigured(t)) return AlertChannelSoundState.NO_RULE
        if (sessionMuted || AlertMuteState.isMuted(this)) return AlertChannelSoundState.SOUND_OFF
        return AlertChannelSoundState.SOUND_ON
    }

    fun shortHeaderTag(t: WarningThresholds, sessionMuted: Boolean, spanish: Boolean = true): String =
        when (soundState(t, sessionMuted)) {
            AlertChannelSoundState.NO_RULE -> if (spanish) "SIN REGLA" else "NO RULE"
            AlertChannelSoundState.SOUND_OFF -> if (spanish) "SONIDO OFF" else "AUDIO OFF"
            AlertChannelSoundState.SOUND_ON -> if (spanish) "SONIDO ON" else "AUDIO ON"
        }

    companion object {
        fun fromTypeId(typeId: String): AlertMuteChannel? = entries.firstOrNull { it.typeId == typeId }
    }
}

object AlertMuteState {
    private val muted = mutableSetOf<AlertMuteChannel>()

    @Synchronized
    fun isMuted(channel: AlertMuteChannel): Boolean = muted.contains(channel)

    @Synchronized
    fun toggle(channel: AlertMuteChannel): Boolean {
        return if (muted.contains(channel)) {
            muted.remove(channel)
            false
        } else {
            muted.add(channel)
            true
        }
    }

    @Synchronized
    fun clear() {
        muted.clear()
    }
}