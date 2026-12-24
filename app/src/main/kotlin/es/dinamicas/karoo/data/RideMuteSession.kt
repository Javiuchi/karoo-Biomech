package es.dinamicas.karoo.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

// Control de silencio por campo y por sesión activa para alertas en ruta.
object RideMuteSession {
    private val mutedSet = ConcurrentHashMap.newKeySet<DynamicFieldId>()
    private val globalMuted = AtomicBoolean(false)

    fun isSessionMuted(): Boolean = globalMuted.get()

    fun setSessionMuted(muted: Boolean) {
        globalMuted.set(muted)
    }

    fun toggleSessionMute(): Boolean {
        val next = !globalMuted.get()
        globalMuted.set(next)
        return next
    }

    fun isMuted(field: DynamicFieldId): Boolean =
        globalMuted.get() || mutedSet.contains(field)

    fun toggle(field: DynamicFieldId): Boolean {
        return if (mutedSet.contains(field)) {
            mutedSet.remove(field)
            false
        } else {
            mutedSet.add(field)
            true
        }
    }

    fun clear() {
        globalMuted.set(false)
        mutedSet.clear()
    }

    fun resetForNewRide() {
        clear()
    }
}