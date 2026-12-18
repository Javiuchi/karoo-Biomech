package es.dinamicas.karoo.extension

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import es.dinamicas.karoo.data.Prefs
import es.dinamicas.karoo.render.DynamicsPainter

const val EXTRA_ROTATE_DIR = "es.dinamicas.karoo.extra.ROTATE_DIR"

class CycleRotaryPageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_CYCLE_ROTARY_PAGE) return
        val prefs = Prefs(context)
        val total = DynamicsPainter.pageCount(prefs.phaseDisplayConfig())
        val dir = intent.getIntExtra(EXTRA_ROTATE_DIR, 1)
        if (dir < 0) {
            prefs.retreatManualPage(total)
        } else {
            prefs.advanceManualPage(total)
        }
    }
}