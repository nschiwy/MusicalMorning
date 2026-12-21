package tech.schiwy.alarm

import tech.schiwy.alarm.data.Alarmtone
import tech.schiwy.alarm.domain.Alarm
import tech.schiwy.alarm.domain.IAlarmsManager
import tech.schiwy.alarm.logger.Logger
import tech.schiwy.alarm.notifications.NotificationsPlugin
import tech.schiwy.alarm.platform.Wakelocks
import tech.schiwy.alarm.services.AlertPlugin
import tech.schiwy.alarm.services.AlertService
import tech.schiwy.alarm.services.EnclosingService
import tech.schiwy.alarm.services.Event
import tech.schiwy.alarm.services.KlaxonPlugin
import tech.schiwy.alarm.services.Player
import tech.schiwy.alarm.services.PluginAlarmData
import tech.schiwy.alarm.services.TargetVolume
import io.mockk.Ordering
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.reactivex.Observable
import io.reactivex.disposables.Disposable
import io.reactivex.disposables.Disposables
import io.reactivex.observers.TestObserver
import io.reactivex.plugins.RxJavaPlugins
import io.reactivex.schedulers.Schedulers
import kotlin.properties.Delegates
import org.assertj.core.api.KotlinAssertions.assertThat
import org.junit.Test
import org.slf4j.helpers.NOPLogger

class AlertServiceTest {
  private val alarm1 =
      mockk<Alarm> {
        every { id } returns 1
        every { labelOrDefault } returns "1"
        every { alarmtone } returns Alarmtone.Default
        every { dismiss() } answers {}
      }
  private val alarmsManager: IAlarmsManager = mockk {
    every { getAlarm(1) } returns alarm1
    val alarm2 =
        mockk<Alarm> {
          every { id } returns 2
          every { labelOrDefault } returns "2"
          every { alarmtone } returns Alarmtone.Default
        }
    val alarm3 =
        mockk<Alarm> {
          every { id } returns 3
          every { labelOrDefault } returns "3"
          every { alarmtone } returns Alarmtone.Sound("custom")
        }
    every { getAlarm(2) } returns alarm2
    every { getAlarm(3) } returns alarm3
  }

  private var plugin =
      object : AlertPlugin {
        var targetVolumeTest: TestObserver<TargetVolume> by Delegates.notNull()
        val disposables: MutableMap<Int, Disposable> = mutableMapOf()

        override fun go(
            alarm: PluginAlarmData,
            prealarm: Boolean,
            targetVolume: Observable<TargetVolume>
        ): Disposable {
          targetVolumeTest = targetVolume.test()
          return Disposables.empty().also { disposables[alarm.id] = it }
        }
      }

  private val wakelocks: Wakelocks = mockk(relaxed = true)
  private val enclosingService: EnclosingService = mockk(relaxed = true)
  private val notificationsPlugin: NotificationsPlugin = mockk(relaxed = true)

  private val alertService: AlertService =
      AlertService(
          log = Logger(NOPLogger.NOP_LOGGER),
          inCall = Observable.just(false),
          wakelocks = wakelocks,
          alarms = alarmsManager,
          enclosing = enclosingService,
          notifications = notificationsPlugin,
          plugins = listOf(plugin),
          prefs = mockk(relaxed = true),
      )

  init {
    RxJavaPlugins.setErrorHandler { it.printStackTrace() }
  }

  @Test
  fun `smoke test`() {
    alertService.onStartCommand(Event.AlarmEvent(1))

    plugin.targetVolumeTest.assertValues(TargetVolume.FADED_IN)
  }

  @Test
  fun `alert mute demute changes target volume`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.MuteEvent())
      onStartCommand(Event.DemuteEvent())
    }

    plugin.targetVolumeTest.assertValues(
        TargetVolume.FADED_IN, TargetVolume.MUTED, TargetVolume.FADED_IN_FAST)
  }

  @Test
  fun `last alarm plays the sound and previous does not`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))
    }

    assertThat(plugin.disposables.getValue(1).isDisposed).isTrue()
    assertThat(plugin.disposables.getValue(2).isDisposed).isFalse()
  }

  @Test
  fun `notifications show both playing alarms`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))
    }

    // order
    verify(ordering = Ordering.ORDERED) {
      notificationsPlugin.show(match { it.id == 1 }, 0, true, true)
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.show(match { it.id == 2 }, 1, false, true)
    }
  }

  @Test
  fun `alarm screen wake lock is held until the last alarm ends`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))
      onStartCommand(Event.DismissEvent(1))

      verify(exactly = 1) { wakelocks.acquireAlarmScreenWakeLock() }
      verify(exactly = 0) { wakelocks.releaseAlarmScreenWakeLock() }

      onStartCommand(Event.DismissEvent(2))

      verify(exactly = 1) { wakelocks.releaseAlarmScreenWakeLock() }
    }
  }

  @Test
  fun `notifications are removed as alarms are dismissed`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))
      onStartCommand(Event.DismissEvent(1))
    }

    // order
    verify(ordering = Ordering.ORDERED) {
      notificationsPlugin.show(match { it.id == 1 }, 0, true, true)
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.show(match { it.id == 2 }, 1, false, true)

      notificationsPlugin.show(match { it.id == 2 }, 0, false, false)
      notificationsPlugin.cancel(1)
    }
  }

  @Test
  fun `notifications are removed and everything is stopped as all alarms are dismissed`() {
    alertService.run {
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))
      onStartCommand(Event.DismissEvent(1))
      onStartCommand(Event.DismissEvent(2))
    }

    // order
    verify(ordering = Ordering.ORDERED) {
      notificationsPlugin.show(match { it.id == 1 }, 0, true, true)
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.show(match { it.id == 2 }, 1, false, true)

      notificationsPlugin.show(match { it.id == 2 }, 0, false, false)
      notificationsPlugin.cancel(1)

      plugin.disposables.values.forEach { assertThat(it.isDisposed).isTrue() }

      enclosingService.stopSelf()
    }
  }

  @Test
  fun `notifications are reused and counted`() {
    alertService.run {
      // two alarms
      onStartCommand(Event.AlarmEvent(1))
      onStartCommand(Event.AlarmEvent(2))

      // second dismissed
      onStartCommand(Event.DismissEvent(2))

      // two more
      onStartCommand(Event.AlarmEvent(2))
      onStartCommand(Event.AlarmEvent(3))

      // last dismissed
      onStartCommand(Event.DismissEvent(3))
    }

    // order
    verify(ordering = Ordering.ORDERED) {
      // two alarms
      notificationsPlugin.show(match { it.id == 1 }, 0, true, true)
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.show(match { it.id == 2 }, 1, false, true)

      // second dismissed
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.cancel(1)

      // two more
      notificationsPlugin.show(match { it.id == 1 }, 0, false, false)
      notificationsPlugin.show(match { it.id == 2 }, 1, false, true)
      notificationsPlugin.show(match { it.id == 3 }, 2, false, true)

      // last dismissed
      notificationsPlugin.cancel(2)
    }
  }

  @Test
  fun `default alarm is used when configured`() {
    val logger = Logger.create()
    val player = mockk<Player>(relaxed = true)
    val service =
        AlertService(
            log = logger,
            inCall = Observable.just(false),
            wakelocks = wakelocks,
            alarms = alarmsManager,
            enclosing = enclosingService,
            notifications = notificationsPlugin,
            plugins =
                listOf(
                    KlaxonPlugin(
                        logger,
                        playerFactory = { player },
                        Observable.just(0),
                        Observable.just(0),
                        Observable.just(false),
                        Schedulers.computation(),
                    )),
            prefs = mockk(relaxed = true),
        )
    service.onStartCommand(Event.AlarmEvent(1))

    verify { player.setDataSource("DEFAULT_ALARM_ALERT_URI_IN_TEST") }
  }

  @Test
  fun `custom alarm is used when configured`() {
    val logger = Logger.create()
    val player = mockk<Player>(relaxed = true)
    val service =
        AlertService(
            log = logger,
            inCall = Observable.just(false),
            wakelocks = wakelocks,
            alarms = alarmsManager,
            enclosing = enclosingService,
            notifications = notificationsPlugin,
            plugins =
                listOf(
                    KlaxonPlugin(
                        logger,
                        playerFactory = { player },
                        Observable.just(0),
                        Observable.just(0),
                        Observable.just(false),
                        Schedulers.computation(),
                    )),
            prefs = mockk(relaxed = true),
        )
    service.onStartCommand(Event.AlarmEvent(3))

    verify { player.setDataSource("custom") }
  }
}
