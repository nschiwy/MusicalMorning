package tech.schiwy.alarm.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.google.android.gms.wearable.Wearable

class WatchAlertActivity : ComponentActivity() {

  private var alarmId: Int = -1
  private var alarmLabel: String = ""
  private var ringtone: Ringtone? = null

  private val finishReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      stopSoundAndVibration()
      finish()
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    alarmId = intent.getIntExtra("EXTRA_ALARM_ID", -1)
    alarmLabel = intent.getStringExtra("EXTRA_ALARM_LABEL") ?: ""

    val filter = IntentFilter("tech.schiwy.alarm.wear.ACTION_FINISH_WATCH_ALERT")
    ContextCompat.registerReceiver(this, finishReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

    playSoundAndVibration()

    setContent {
      MaterialTheme {
        WatchAlarmAlertContent(
            alarmLabel = alarmLabel,
            onSnooze = {
              stopSoundAndVibration()
              sendActionToPhone("/alarm_snooze_request", alarmId)
              finish()
            },
            onDismiss = {
              stopSoundAndVibration()
              sendActionToPhone("/alarm_dismiss_request", alarmId)
              finish()
            }
        )
      }
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    try {
      unregisterReceiver(finishReceiver)
    } catch (_: Exception) {}
    stopSoundAndVibration()
  }

  private fun playSoundAndVibration() {
    try {
      val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
          ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
      if (alarmUri != null) {
        ringtone = RingtoneManager.getRingtone(applicationContext, alarmUri)?.apply {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            isLooping = true
          }
          play()
        }
      }
    } catch (_: Exception) {
      // Fallback to vibration
    }

    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    vibrator?.vibrate(longArrayOf(0, 500, 500), 0)
  }

  private fun stopSoundAndVibration() {
    try {
      ringtone?.stop()
    } catch (_: Exception) {}
    val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    vibrator?.cancel()
  }

  private fun sendActionToPhone(path: String, id: Int) {
    val messageClient = Wearable.getMessageClient(this)
    Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
      nodes.forEach { node ->
        messageClient.sendMessage(node.id, path, id.toString().toByteArray())
      }
    }
  }
}

@Composable
fun WatchAlarmAlertContent(
    alarmLabel: String,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
  Scaffold(
      timeText = { TimeText() }
  ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
      Text(
          text = if (alarmLabel.isNotEmpty()) alarmLabel else stringResource(R.string.alarm_ringing),
          style = MaterialTheme.typography.title2,
          textAlign = TextAlign.Center
      )

      Spacer(modifier = Modifier.height(12.dp))

      Button(
          onClick = onSnooze,
          modifier = Modifier.fillMaxWidth()
      ) {
        Text(text = stringResource(R.string.snooze))
      }

      Spacer(modifier = Modifier.height(8.dp))

      Button(
          onClick = onDismiss,
          colors = ButtonDefaults.secondaryButtonColors(),
          modifier = Modifier.fillMaxWidth()
      ) {
        Text(text = stringResource(R.string.dismiss))
      }
    }
  }
}
