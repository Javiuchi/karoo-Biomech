package es.dinamicas.karoo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CycleSlotsConfig(
    val topSlots: List<String>,
    val bottomSlots: List<String>,
) {
    fun withTopSlot(index: Int, metricKey: String): CycleSlotsConfig {
        val top = topSlots.toMutableList()
        val bottom = bottomSlots.toMutableList()
        if (index !in 0..3) return this
        val previous = top[index]
        if (bottom.contains(metricKey)) {
            val conflictIdx = bottom.indexOf(metricKey)
            bottom[conflictIdx] = previous
        }
        top[index] = metricKey
        return CycleSlotsConfig(top, bottom)
    }

    fun withBottomSlot(index: Int, metricKey: String): CycleSlotsConfig {
        val top = topSlots.toMutableList()
        val bottom = bottomSlots.toMutableList()
        if (index !in 0..3) return this
        val previous = bottom[index]
        if (top.contains(metricKey)) {
            val conflictIdx = top.indexOf(metricKey)
            top[conflictIdx] = previous
        }
        bottom[index] = metricKey
        return CycleSlotsConfig(top, bottom)
    }
}

data class ProfileRotaryState(
    val activeProfile: RideProfile,
    val candidateProfile: RideProfile,
    val isDebouncing: Boolean,
    val positionLabel: String,
)

class RideProfileRepository(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("karoo_biomech_profiles", Context.MODE_PRIVATE)

    private val legacyPrefs: SharedPreferences =
        context.getSharedPreferences("karoo_biomech_prefs", Context.MODE_PRIVATE)

    private val _activeProfile = MutableStateFlow(loadInitialActiveProfile())
    val activeProfile: StateFlow<RideProfile> = _activeProfile.asStateFlow()

    private val _configs = MutableStateFlow(loadAllConfigs())
    val configs: StateFlow> = _configs.asStateFlow()

    private val _rotaryState = MutableStateFlow(
        buildRotaryState(_activeProfile.value, _activeProfile.value, false),
    )
    val rotaryState: StateFlow<ProfileRotaryState> = _rotaryState.asStateFlow()

    private var debounceJob: Job? = null

    private fun loadInitialActiveProfile(): RideProfile {
        val saved = prefs.getString(KEY_ACTIVE_PROFILE, null)
            ?: legacyPrefs.getString(KEY_ACTIVE_PROFILE, null)
        return if (saved != null) {
            RideProfile.fromKey(saved)
        } else {
            prefs.edit().putString(KEY_ACTIVE_PROFILE, RideProfile.ROAD.key).apply()
            RideProfile.ROAD
        }
    }

    private fun loadAllConfigs(): Map<RideProfile, CycleSlotsConfig> {
        val legacyTop = legacyPrefs.getString(KEY_LEGACY_TOP, null)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
        val legacyBottom = legacyPrefs.getString(KEY_LEGACY_BOTTOM, null)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }

        val map = LinkedHashMap<RideProfile, CycleSlotsConfig>()
        for (profile in RideProfile.values()) {
            val defaultTop = if (profile == RideProfile.ROAD && legacyTop != null && legacyTop.size == 4) {
                legacyTop
            } else {
                defaultTopFor(profile)
            }
            val defaultBottom = if (profile == RideProfile.ROAD && legacyBottom != null && legacyBottom.size == 4) {
                legacyBottom
            } else {
                defaultBottomFor(profile)
            }

            val top = prefs.getString("cycle_top_${profile.key}", null)
                ?.split(",")
                ?.map { it.trim() }
                ?.takeIf { it.size == 4 }
                ?: defaultTop

            val bottom = prefs.getString("cycle_bottom_${profile.key}", null)
                ?.split(",")
                ?.map { it.trim() }
                ?.takeIf { it.size == 4 }
                ?: defaultBottom

            map[profile] = CycleSlotsConfig(topSlots = top, bottomSlots = bottom)
        }
        return map
    }

    fun getConfig(profile: RideProfile): CycleSlotsConfig {
        val currentMap: Map<RideProfile, CycleSlotsConfig> = _configs.value
        return currentMap[profile] ?: CycleSlotsConfig(defaultTopFor(profile), defaultBottomFor(profile))
    }

    fun saveSlots(profile: RideProfile, config: CycleSlotsConfig) {
        prefs.edit()
            .putString("cycle_top_${profile.key}", config.topSlots.joinToString(","))
            .putString("cycle_bottom_${profile.key}", config.bottomSlots.joinToString(","))
            .apply()
        val nextMap = LinkedHashMap<RideProfile, CycleSlotsConfig>(_configs.value)
        nextMap[profile] = config
        _configs.value = nextMap
    }

    fun setActiveProfileImmediate(profile: RideProfile) {
        debounceJob?.cancel()
        prefs.edit().putString(KEY_ACTIVE_PROFILE, profile.key).apply()
        legacyPrefs.edit().putString(KEY_ACTIVE_PROFILE, profile.key).apply()
        _activeProfile.value = profile
        _rotaryState.value = buildRotaryState(profile, profile, false)
    }

    /**
     * Avanza el campo rotatorio y aplica el perfil visible tras 500 ms sin pulsaciones.
     * No reinicia ANT+ ni toca grabaciones activas.
     */
    fun spinRotaryProfile(debounceMs: Long = 500L) {
        val currentCandidate = _rotaryState.value.candidateProfile
        val next = currentCandidate.next()
        _rotaryState.value = buildRotaryState(_activeProfile.value, next, true)

        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMs)
            val chosen = _rotaryState.value.candidateProfile
            prefs.edit().putString(KEY_ACTIVE_PROFILE, chosen.key).apply()
            legacyPrefs.edit().putString(KEY_ACTIVE_PROFILE, chosen.key).apply()
            _activeProfile.value = chosen
            _rotaryState.value = buildRotaryState(chosen, chosen, false)
        }
    }

    private fun buildRotaryState(
        active: RideProfile,
        candidate: RideProfile,
        debouncing: Boolean,
    ): ProfileRotaryState {
        val all = RideProfile.values()
        val index = candidate.ordinal + 1
        return ProfileRotaryState(
            activeProfile = active,
            candidateProfile = candidate,
            isDebouncing = debouncing,
            positionLabel = "$index/${all.size}",
        )
    }

    private fun defaultTopFor(profile: RideProfile): List<String> = when (profile) {
        RideProfile.INDOOR -> listOf("POWER", "POWER_3S", "FTP_PCT", "CADENCE")
        RideProfile.ROAD -> listOf("POWER", "POWER_3S", "SPEED", "DISTANCE")
        RideProfile.GRAVEL -> listOf("POWER_3S", "SPEED", "ELEVATION", "HEART_RATE")
        RideProfile.MTB -> listOf("POWER_3S", "HEART_RATE", "ELEVATION", "STAND_COUNT")
    }

    private fun defaultBottomFor(profile: RideProfile): List<String> = when (profile) {
        RideProfile.INDOOR -> listOf("AVG_CADENCE", "POSITION_PCT", "HEART_RATE", "TIME")
        RideProfile.ROAD -> listOf("AVG_CADENCE", "ELEVATION", "GRADE", "HEART_RATE")
        RideProfile.GRAVEL -> listOf("AVG_CADENCE", "GRADE", "POSITION_PCT", "TIME")
        RideProfile.MTB -> listOf("AVG_CADENCE", "POSITION_PCT", "CADENCE", "TIME")
    }

    companion object {
        private const val KEY_ACTIVE_PROFILE = "active_ride_profile"
        private const val KEY_LEGACY_TOP = "top_strip_metrics"
        private const val KEY_LEGACY_BOTTOM = "bottom_strip_metrics"
    }
}