package tech.schiwy.alarm.services

import android.content.Context
import android.content.Intent
import tech.schiwy.alarm.domain.Store
import tech.schiwy.alarm.logger.Logger
import tech.schiwy.alarm.platform.WakeLockManager
import tech.schiwy.alarm.platform.oreo
import tech.schiwy.alarm.platform.preOreo
import tech.schiwy.alarm.platform.WearableAlarmSync
import tech.schiwy.alarm.receivers.Intents
import tech.schiwy.alarm.util.mapNotNull
import tech.schiwy.alarm.util.subscribeForever

class AlertServicePusher(store: Store, context: Context, wm: WakeLockManager, logger: Logger) {
  private val wearableSync = WearableAlarmSync(context)

  init {
    store.events
        .mapNotNull { event ->
          when (event) {
            is Event.AlarmEvent -> {
              wearableSync.sendAlarmTriggerToWatch(event.id, "", System.currentTimeMillis())
              Intent(Intents.ALARM_ALERT_ACTION).apply { putExtra(Intents.EXTRA_ID, event.id) }
            }
            is Event.PrealarmEvent -> {
              wearableSync.sendAlarmTriggerToWatch(event.id, "", System.currentTimeMillis())
              Intent(Intents.ALARM_PREALARM_ACTION).apply { putExtra(Intents.EXTRA_ID, event.id) }
            }
            is Event.DismissEvent -> {
              wearableSync.sendAlarmDismissToWatch(event.id)
              Intent(Intents.ALARM_DISMISS_ACTION).apply { putExtra(Intents.EXTRA_ID, event.id) }
            }
            is Event.MuteEvent -> Intent(Intents.ACTION_MUTE)
            is Event.DemuteEvent -> Intent(Intents.ACTION_DEMUTE)
            is Event.SnoozedEvent -> {
              wearableSync.sendAlarmDismissToWatch(event.id)
              null
            }
            is Event.Autosilenced -> {
              wearableSync.sendAlarmDismissToWatch(event.id)
              null
            }
            is Event.CancelSnoozedEvent -> null
            is Event.ShowSkip -> null
            is Event.HideSkip -> null
            is Event.NullEvent -> throw RuntimeException("NullEvent")
          }?.apply { setClass(context, AlertServiceWrapper::class.java) }
        }
        .subscribeForever { intent ->
          wm.acquireTransitionWakeLock(intent)
          oreo { context.startForegroundService(intent) }
          preOreo { context.startService(intent) }
          logger.debug { "pushed intent ${intent.action} to AlertServiceWrapper" }
        }
  }
}
