package tw.personal.cwaweather.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import tw.personal.cwaweather.MainActivity
import tw.personal.cwaweather.R
import tw.personal.cwaweather.data.Notice
import tw.personal.cwaweather.data.NoticeChannel

class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return manager.areNotificationsEnabled()
    }

    fun post(notices: List<Notice>) {
        if (notices.isEmpty()) return
        createChannels()
        // Tapping opens the app, which shows the same place it last showed.
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        notices.forEach { notice ->
            val notification = NotificationCompat.Builder(context, channelId(notice.channel))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(notice.title)
                .setContentText(notice.text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                manager.notify(notice.key.hashCode(), notification)
            }
        }
    }

    private fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(ALERTS_CHANNEL, "天氣特報", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "所在縣市有新的天氣特報，或特報延長、更新時" },
        )
        system.createNotificationChannel(
            NotificationChannel(EARTHQUAKES_CHANNEL, "地震報告", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "所在縣市的震度達到設定的門檻時" },
        )
    }

    private fun channelId(channel: NoticeChannel) = when (channel) {
        NoticeChannel.Alerts -> ALERTS_CHANNEL
        NoticeChannel.Earthquakes -> EARTHQUAKES_CHANNEL
    }

    private companion object {
        const val ALERTS_CHANNEL = "weather_alerts"
        const val EARTHQUAKES_CHANNEL = "earthquakes"
    }
}
