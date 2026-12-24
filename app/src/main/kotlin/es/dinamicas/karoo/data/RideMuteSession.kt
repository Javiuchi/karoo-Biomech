package es.dinamicas.karoo.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

object RideMuteSession {
    private val mutedFields = ConcurrentHashMap<DynamicFieldId, Boolean>()
    private val sessionMutedAll = AtomicBoolean(false)

    fun isSessionMuted(): Boolean = sessionMutedAll.get()

    fun setSessionMuted(muted: Boolean) {
        sessionMutedAll.set(muted)
    }

    fun toggleSessionMute(): Boolean {
        val next = !sessionMutedAll.get()
        sessionMutedAll.set(next)
        return next
    }

    fun isMuted(field: DynamicFieldId): Boolean =
        sessionMutedAll.get() || (mutedFields[field] == true)

    fun toggle(field: DynamicFieldId): Boolean {
        val next = !(mutedFields[field] == true)
        mutedFields[field] = next
        return next
    }

    fun clear() {
        sessionMutedAll.set(false)
        mutedFields.clear()
    }

    fun resetForNewRide() {
        clear()
    }
}