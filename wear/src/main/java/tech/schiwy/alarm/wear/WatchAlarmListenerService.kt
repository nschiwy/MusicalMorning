package tech.schiwy.alarm.wear

import android.content.Intent
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WatchAlarmListenerService : WearableListenerService() {

  override fun onCreate() {
    super.onCreate()
    WatchOnBodyTracker.registerSensorListener(this)
  }

  override fun onMessageReceived(messageEvent: MessageEvent) {
    when (messageEvent.path) {
      "/alarm_trigger" -> {
        if (!WatchOnBodyTracker.isOnBody(this)) {
          return
        }

        val payload = String(messageEvent.data)
        // Format: "id|label|time"
        val parts = payload.split("|")
        val alarmId = parts.getOrNull(0)?.toIntOrNull() ?: -1
        val label = parts.getOrNull(1) ?: ""

        val intent = Intent(this, WatchAlertActivity::class.java).apply {
          putExtra("EXTRA_ALARM_ID", alarmId)
          putExtra("EXTRA_ALARM_LABEL", label)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
      }
      "/alarm_dismiss", "/alarm_snooze" -> {
        val broadcastIntent = Intent("tech.schiwy.alarm.wear.ACTION_FINISH_WATCH_ALERT").apply {
          setPackage(packageName)
        }
        sendBroadcast(broadcastIntent)
      }
    }
  }
}
