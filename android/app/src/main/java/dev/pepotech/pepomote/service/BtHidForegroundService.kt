package dev.pepotech.pepomote.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.pepotech.pepomote.MainActivity
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.control.BtHid
import dev.pepotech.pepomote.control.BtHidProfile
import dev.pepotech.pepomote.control.LocaleHelper

/**
 * Mantiene vivo el proceso mientras el móvil actúa como teclado, ratón o mando
 * Bluetooth HID. En capas agresivas con el segundo plano (HyperOS/MIUI, One UI,
 * ZUI), sin servicio en primer plano el sistema congela el binder HID y corta
 * la conexión Bluetooth a los pocos segundos.
 */
class BtHidForegroundService : Service() {
    companion object {
        private const val ACTION_STOP = "dev.pepotech.pepomote.STOP_BT_HID"
        private const val EXTRA_PROFILE = "profile"
        private const val CHANNEL = "bt_hid"
        private const val NOTIFICATION_ID = 4

        fun start(context: Context, profile: BtHidProfile) {
            val intent = Intent(context, BtHidForegroundService::class.java)
                .putExtra(EXTRA_PROFILE, profile.name)
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, BtHidForegroundService::class.java)) }
        }
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LocaleHelper.wrap(newBase))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            BtHid.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val profile = intent?.getStringExtra(EXTRA_PROFILE)
            ?.let { name -> BtHidProfile.entries.firstOrNull { it.name == name } }
            ?: BtHidProfile.KBM
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.channel_bt_hid), NotificationManager.IMPORTANCE_LOW)
            )
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(profile),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(profile: BtHidProfile): Notification {
        val open = PendingIntent.getActivity(
            this,
            40,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this,
            41,
            Intent(this, BtHidForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = getString(
            if (profile == BtHidProfile.GAMEPAD) R.string.bt_hid_notif_pad_title
            else R.string.bt_hid_notif_kbm_title
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_rm_glyph)
            .setContentTitle(title)
            .setContentText(getString(R.string.bt_hid_notif_body))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.notif_disconnect), stop)
            .build()
    }
}
