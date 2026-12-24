package com.example.buzzai

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Üretim bildirimleri. Profildeki aç/kapa ayarına ve sistem iznine uyar. */
class GenerationNotifier(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun showProcessing() = show(
        builder("İşleniyor...")
            .setProgress(0, 0, true)
            // Uygulama üretim sırasında kapatılırsa bildirim takılı kalmasın
            .setTimeoutAfter(6 * 60 * 1000L)
    )

    fun showDone() = show(builder("Görselin hazır!").setAutoCancel(true))

    fun cancel() = manager.cancel(NOTIFICATION_ID)

    private fun builder(text: String): NotificationCompat.Builder {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val tap = launch?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("BuzzAI")
            .setContentText(text)
            .setContentIntent(tap)
    }

    private fun show(builder: NotificationCompat.Builder) {
        val prefs = context.getSharedPreferences(ImageStore.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, true)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Görsel üretimi")
                .build()
        )
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    companion object {
        const val KEY_ENABLED = "NOTIFICATIONS_ENABLED"
        private const val CHANNEL_ID = "buzzai_channel"
        private const val NOTIFICATION_ID = 1
    }
}
