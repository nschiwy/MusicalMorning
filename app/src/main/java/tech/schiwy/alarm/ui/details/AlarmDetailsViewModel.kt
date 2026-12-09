package tech.schiwy.alarm.ui.details

import androidx.lifecycle.ViewModel
import tech.schiwy.alarm.data.AlarmValue
import tech.schiwy.alarm.ui.state.EditedAlarm
import tech.schiwy.alarm.ui.state.UiStore
import kotlinx.coroutines.flow.StateFlow

class AlarmDetailsViewModel(private val uiStore: UiStore) : ViewModel() {
  fun editor(): StateFlow<EditedAlarm?> {
    return uiStore.editing()
  }

  fun hideDetails() {
    uiStore.hideDetails()
  }

  fun modify(reason: String, function: (AlarmValue) -> AlarmValue) {
    uiStore.editing().value?.let { prev -> uiStore.edit(function(prev.value), prev.isNew) }
  }

  var newAlarmPopupSeen: Boolean
    get() = uiStore.newAlarmPopupSeen
    set(value) {
      uiStore.newAlarmPopupSeen = value
    }
}
