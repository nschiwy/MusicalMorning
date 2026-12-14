package tech.schiwy.alarm.wear

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build

object WatchOnBodyTracker {
  @Volatile
  private var lastOnBodyState: Boolean? = null

  private const val TYPE_OFFBODY_DETECT = 34 // Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT

  fun isOnBody(context: Context): Boolean {
    val current = lastOnBodyState
    if (current != null) {
      return current
    }

    registerSensorListener(context)
    return lastOnBodyState ?: true
  }

  fun registerSensorListener(context: Context) {
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
    val sensor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      sensorManager.getDefaultSensor(TYPE_OFFBODY_DETECT)
    } else {
      null
    } ?: return

    sensorManager.registerListener(object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent?) {
        event?.values?.getOrNull(0)?.let { value ->
          // 1.0f = On-body (worn by user), 0.0f = Off-body (taken off)
          lastOnBodyState = (value == 1.0f)
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }, sensor, SensorManager.SENSOR_DELAY_NORMAL)
  }
}
