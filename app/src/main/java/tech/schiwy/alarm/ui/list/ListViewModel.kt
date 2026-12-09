package tech.schiwy.alarm.ui.list

import androidx.lifecycle.ViewModel
import tech.schiwy.alarm.data.AlarmValue
import tech.schiwy.alarm.ui.state.UiStore

class ListViewModel(
    private val uiStore: UiStore,
) : ViewModel() {
  @Deprecated("Use state flow instead") var openDrawerOnCreate: Boolean = false

  fun edit(alarmValue: AlarmValue) {
    uiStore.edit(alarmValue)
  }

  fun createNewAlarm() {
    uiStore.createNewAlarm()
  }
}
