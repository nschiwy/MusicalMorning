package tech.schiwy.alarm.ui.state

import tech.schiwy.alarm.data.AlarmValue

/** Created by Yuriy on 09.08.2017. */
data class EditedAlarm(
    val isNew: Boolean = false,
    val value: AlarmValue,
)
