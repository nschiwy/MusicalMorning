package tech.schiwy.alarm.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import tech.schiwy.alarm.BuildConfig
import tech.schiwy.alarm.R
import tech.schiwy.alarm.platform.oreo

const val CHANNEL_ID_HIGH_PRIO = "${BuildConfig.APPLICATION_ID}.NotificationsPlugin.v2"
const val CHANNEL_ID = "${BuildConfig.APPLICATION_ID}.BackgroundNotifications"

fun Context.notificationBuilder(
    channelId: String,
    notificationBuilder: NotificationCompat.Builder.() -> Unit
): Notification {
  val builder =
      when {
        Build.VERSION.SDK_INT >= 26 -> NotificationCompat.Builder(this, channelId)
        else -> NotificationCompat.Builder(this, channelId)
      }

  notificationBuilder(builder)

  return builder.build()
}

fun Context.createNotificationChannels() {
  oreo {
    getSystemService(NotificationManager::class.java)?.run {
      // Clean up legacy and duplicate channels from System Settings
      deleteNotificationChannel("${BuildConfig.APPLICATION_ID}.NotificationsPlugin")
      deleteNotificationChannel("${BuildConfig.APPLICATION_ID}.AlertServiceWrapper")

      val alarmAudioAttributes = android.media.AudioAttributes.Builder()
          .setUsage(android.media.AudioAttributes.USAGE_ALARM)
          .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()

      createNotificationChannel(
          NotificationChannel(
                  CHANNEL_ID,
                  getString(R.string.notification_channel_default_prio),
                  NotificationManager.IMPORTANCE_LOW)
              .apply { setSound(null, alarmAudioAttributes) })

      createNotificationChannel(
          NotificationChannel(
                  CHANNEL_ID_HIGH_PRIO,
                  getString(R.string.notification_channel_high_prio),
                  NotificationManager.IMPORTANCE_HIGH)
              .apply {
                setSound(null, alarmAudioAttributes)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
              })
    }
  }
}
