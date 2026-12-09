package tech.schiwy.alarm.platform

interface Wakelocks {
  fun acquireServiceLock()

  fun releaseServiceLock()
}
