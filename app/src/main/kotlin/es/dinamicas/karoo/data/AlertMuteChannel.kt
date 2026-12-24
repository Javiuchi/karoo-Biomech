package es.dinamicas.karoo.data

enum class AlertNucleus(val label: String) {
    ESFUERZO("Esfuerzo"),
    SIMETRIA("Simetría"),
    FASES("Fases"),
}

enum class AlertMuteChannel(
    val typeId: String,
    val label: String,
    val nucleus: AlertNucleus,
) {
    POWER("mute_power", "Potencia", AlertNucleus.ESFUERZO),
    HR("mute_hr", "FC", AlertNucleus.ESFUERZO),
    CADENCE("mute_cadence", "Cadencia", AlertNucleus.SIMETRIA),
    BALANCE("mute_balance", "Balance", AlertNucleus.SIMETRIA),
    PCO("mute_pco", "PCO", AlertNucleus.SIMETRIA),
    FP_ARC("mute_fp_arc", "Arco FP", AlertNucleus.FASES),
    PPP_ARC("mute_ppp_arc", "Arco PPP", AlertNucleus.FASES),
    PHASE_IMBALANCE("mute_phase_imbalance", "Desfase", AlertNucleus.FASES);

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