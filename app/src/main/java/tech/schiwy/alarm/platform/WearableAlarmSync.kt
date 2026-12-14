package tech.schiwy.alarm.platform

import android.content.Context
import com.google.android.gms.wearable.Wearable
import tech.schiwy.alarm.bootstrap.globalLogger
import tech.schiwy.alarm.logger.Logger

class WearableAlarmSync(private val context: Context) {
  private val log: Logger by globalLogger("WearableAlarmSync")

  fun sendAlarmTriggerToWatch(alarmId: Int, label: String, timeMillis: Long) {
    runCatching {
      val messageClient = Wearable.getMessageClient(context)
      Wearable.getNodeClient(context).connectedNodes
          .addOnSuccessListener { nodes ->
            if (nodes.isEmpty()) {
              log.debug { "No connected Wear OS devices found to sync alarm $alarmId" }
            } else {
              log.debug { "Syncing alarm $alarmId trigger to ${nodes.size} Wear OS device(s)" }
              nodes.forEach { node ->
                val payload = "$alarmId|$label|$timeMillis".toByteArray()
                messageClient.sendMessage(node.id, "/alarm_trigger", payload)
                    .addOnSuccessListener {
                      log.debug { "Sent /alarm_trigger message to node ${node.displayName}" }
                    }
                    .addOnFailureListener { e ->
                      log.warning { "Failed to send /alarm_trigger to ${node.displayName}: $e" }
                    }
              }
            }
          }
          .addOnFailureListener { e ->
            log.warning { "Failed to retrieve connected Wear OS nodes: $e" }
          }
    }
  }

  fun sendAlarmDismissToWatch(alarmId: Int) {
    runCatching {
      val messageClient = Wearable.getMessageClient(context)
      Wearable.getNodeClient(context).connectedNodes
          .addOnSuccessListener { nodes ->
            if (nodes.isEmpty()) {
              log.debug { "No connected Wear OS devices found for dismiss of alarm $alarmId" }
            } else {
              log.debug { "Syncing alarm $alarmId dismiss to ${nodes.size} Wear OS device(s)" }
              nodes.forEach { node ->
                messageClient.sendMessage(node.id, "/alarm_dismiss", alarmId.toString().toByteArray())
                    .addOnSuccessListener {
                      log.debug { "Sent /alarm_dismiss message to node ${node.displayName}" }
                    }
                    .addOnFailureListener { e ->
                      log.warning { "Failed to send /alarm_dismiss to ${node.displayName}: $e" }
                    }
              }
            }
          }
          .addOnFailureListener { e ->
            log.warning { "Failed to retrieve connected Wear OS nodes: $e" }
          }
    }
  }
}
