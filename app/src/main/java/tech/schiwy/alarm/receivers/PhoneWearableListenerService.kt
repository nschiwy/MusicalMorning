package tech.schiwy.alarm.receivers

import android.content.Intent
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class PhoneWearableListenerService : WearableListenerService() {

  override fun onMessageReceived(messageEvent: MessageEvent) {
    val alarmId = String(messageEvent.data).toIntOrNull() ?: -1

    when (messageEvent.path) {
      "/alarm_snooze_request" -> {
        if (alarmId != -1) {
          val intent = Intent(PresentationToModelIntents.ACTION_REQUEST_SNOOZE).apply {
            putExtra(Intents.EXTRA_ID, alarmId)
            setClass(this@PhoneWearableListenerService, AlarmsReceiver::class.java)
          }
          sendBroadcast(intent)
        }
      }
      "/alarm_dismiss_request" -> {
        if (alarmId != -1) {
          val intent = Intent(PresentationToModelIntents.ACTION_REQUEST_DISMISS).apply {
            putExtra(Intents.EXTRA_ID, alarmId)
            setClass(this@PhoneWearableListenerService, AlarmsReceiver::class.java)
          }
          sendBroadcast(intent)
        }
      }
    }
  }
}
