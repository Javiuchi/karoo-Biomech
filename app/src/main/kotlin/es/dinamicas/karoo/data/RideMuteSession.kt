package es.dinamicas.karoo.data

import java.util.concurrent.ConcurrentHashMap

// Control de silencio por campo y por sesión activa para alertas en ruta.
object RideMuteSession {
    private val mutedFields = ConcurrentHashMap<DynamicFieldId, Boolean>()

    @Volatile
    private var sessionMuted: Boolean = false

    fun isSessionMuted(): Boolean = sessionMuted

    fun setSessionMuted(muted: Boolean) {
        sessionMuted = muted
    }

    fun toggleSessionMute(): Boolean {
        val next = !sessionMuted
        sessionMuted = next
        return next
    }

    fun isMuted(field: DynamicFieldId): Boolean =
        sessionMuted || (mutedFields[field] == true)

    fun toggle(field: DynamicFieldId): Boolean {
        val next = !(mutedFields[field] == true)
        mutedFields[field] = next
        return next
    }

    fun clear() {
        sessionMuted = false
        mutedFields.clear()
    }

    fun resetForNewRide() {
        clear()
    }
}