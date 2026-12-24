package es.dinamicas.karoo.extension

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import es.dinamicas.karoo.data.RideMuteSession
import es.dinamicas.karoo.v2.R
import timber.log.Timber

const val ACTION_TOGGLE_SESSION_MUTE = "es.dinamicas.karoo.action.TOGGLE_SESSION_MUTE"

object RideAlertNotificationHelper {
    private const val CHANNEL_ID = "dinamicas_ride_alerts"
    private const val NOTIFICATION_ID = 4102

    fun showOrUpdate(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alertas en ruta",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        val muted = RideMuteSession.isSessionMuted()
        val intent = Intent(context, ToggleSessionMuteReceiver::class.java).apply {
            action = ACTION_TOGGLE_SESSION_MUTE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            4102,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val actionTitle = if (muted) "Reactivar pitidos" else "Silenciar sesión"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dinamicas)
            .setContentTitle("Karoo Biomech")
            .setContentText(if (muted) "Pitidos silenciados en esta salida" else "Alertas sonoras activas")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, actionTitle, pendingIntent)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }
}

class ToggleSessionMuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE_SESSION_MUTE) return
        val muted = RideMuteSession.toggleSessionMute()
        Timber.i("SESSION_MUTE toggled muted=%b", muted)
        RideAlertNotificationHelper.showOrUpdate(context)
    }
}