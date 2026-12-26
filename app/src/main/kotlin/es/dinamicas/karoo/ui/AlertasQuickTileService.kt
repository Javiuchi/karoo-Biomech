package es.dinamicas.karoo.ui

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import es.dinamicas.karoo.data.DynamicFieldId
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.data.RideMuteSession
import timber.log.Timber

@RequiresApi(Build.VERSION_CODES.N)
class AlertasQuickTileService : TileService() {

    private fun isSpanish(): Boolean =
        Prefs.wrapContext(applicationContext).resources.configuration.locales[0]?.language == "es"

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val currentlyMuted = isAnyDynamicMuted()
        val nextMuted = !currentlyMuted
        DynamicFieldId.entries.forEach { field ->
            if (RideMuteSession.isMuted(field) != nextMuted) {
                RideMuteSession.toggle(field)
            }
        }
        Timber.i("QS_TILE alertas muted=%b", nextMuted)
        syncTileState()
    }

    private fun isAnyDynamicMuted(): Boolean =
        DynamicFieldId.entries.any { RideMuteSession.isMuted(it) }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val es = isSpanish()
        val muted = isAnyDynamicMuted()
        tile.label = if (es) "Alertas APK" else "APK Alerts"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (muted) {
                if (es) "Silenciadas (sesión)" else "Muted (session)"
            } else {
                if (es) "Activas" else "Active"
            }
        }
        tile.state = if (muted) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
}