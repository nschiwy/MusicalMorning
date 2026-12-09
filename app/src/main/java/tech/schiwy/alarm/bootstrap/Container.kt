package tech.schiwy.alarm.bootstrap

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.os.Vibrator
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import tech.schiwy.alarm.data.AlarmsRepository
import tech.schiwy.alarm.data.DataStoreAlarmsRepository
import tech.schiwy.alarm.data.DatastoreMigration
import tech.schiwy.alarm.data.Prefs
import tech.schiwy.alarm.data.contentprovider.DatabaseQuery
import tech.schiwy.alarm.data.contentprovider.SQLiteDatabaseQuery
import tech.schiwy.alarm.data.stores.SharedRxDataStoreFactory
import tech.schiwy.alarm.domain.AlarmCore
import tech.schiwy.alarm.domain.AlarmSetter
import tech.schiwy.alarm.domain.AlarmStateNotifier
import tech.schiwy.alarm.domain.Alarms
import tech.schiwy.alarm.domain.AlarmsScheduler
import tech.schiwy.alarm.domain.Calendars
import tech.schiwy.alarm.domain.IAlarmsManager
import tech.schiwy.alarm.domain.IAlarmsScheduler
import tech.schiwy.alarm.domain.Store
import tech.schiwy.alarm.logger.BugReporter
import tech.schiwy.alarm.logger.Logger
import tech.schiwy.alarm.logger.LoggerFactory
import tech.schiwy.alarm.logger.loggerModule
import tech.schiwy.alarm.notifications.BackgroundNotifications
import tech.schiwy.alarm.platform.WakeLockManager
import tech.schiwy.alarm.platform.Wakelocks
import tech.schiwy.alarm.plexamp.PlexampController
import tech.schiwy.alarm.receivers.ScheduledReceiver
import tech.schiwy.alarm.services.AlertServicePusher
import tech.schiwy.alarm.services.KlaxonPlugin
import tech.schiwy.alarm.services.PlayerWrapper
import tech.schiwy.alarm.ui.details.AlarmDetailsViewModel
import tech.schiwy.alarm.ui.list.ListViewModel
import tech.schiwy.alarm.ui.main.MainViewModel
import tech.schiwy.alarm.ui.state.BackPresses
import tech.schiwy.alarm.ui.state.UiStore
import tech.schiwy.alarm.ui.themes.DynamicThemeHandler
import tech.schiwy.alarm.ui.toast.ToastPresenter
import tech.schiwy.alarm.util.Optional
import io.reactivex.Observable
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.PublishSubject
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.core.Koin
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.binds
import org.koin.dsl.module

fun Scope.logger(tag: String): Logger {
  return get<LoggerFactory>().createLogger(tag)
}

fun Koin.logger(tag: String): Logger {
  return get<LoggerFactory>().createLogger(tag)
}

fun startKoin(context: Context): Koin {
  // The following line triggers the initialization of ACRA

  val module = module {
    single<DynamicThemeHandler> { DynamicThemeHandler(get()) }
    single<BugReporter> { BugReporter(logger("BugReporter"), context) }
    factory<Context> { context }
    factory(named("dateFormatOverride")) { "none" }
    factory<Single<Boolean>>(named("dateFormat")) {
      Single.fromCallable {
        get<String>(named("dateFormatOverride")).let { if (it == "none") null else it.toBoolean() }
            ?: DateFormat.is24HourFormat(context)
      }
    }

    single<Prefs> {
      val factory = SharedRxDataStoreFactory.create(get(), logger("preferences"))
      Prefs.create(get(named("dateFormat")), factory)
    }

    single<Store> {
      Store(
          alarmsSubject = BehaviorSubject.createDefault(ArrayList()),
          next = BehaviorSubject.createDefault<Optional<Store.Next>>(Optional.absent()),
          sets = PublishSubject.create(),
          events = PublishSubject.create())
    }

    viewModelOf(::MainViewModel)
    viewModelOf(::AlarmDetailsViewModel)
    viewModelOf(::ListViewModel)
    single { UiStore() }
    single { BackPresses() }

    factory { get<Context>().getSystemService(Context.ALARM_SERVICE) as AlarmManager }
    single<AlarmSetter> { AlarmSetter.AlarmSetterImpl(logger("AlarmSetter"), get(), get()) }
    factory { Calendars { Calendar.getInstance() } }
    single<AlarmsScheduler> {
      AlarmsScheduler(get(), logger("AlarmsScheduler"), get(), get(), get())
    }
    factory<IAlarmsScheduler> { get<AlarmsScheduler>() }
    single<AlarmCore.IStateNotifier> { AlarmStateNotifier(get()) }
    single<AlarmsRepository> {
      DataStoreAlarmsRepository.createBlocking(
          datastoreDir = get(named("datastore")),
          logger = logger("DataStoreAlarmsRepository"),
          ioScope = CoroutineScope(Dispatchers.IO),
      )
    }
    single(named("datastore")) { File(get<Context>().applicationContext.filesDir, "datastore") }
    factory { get<Context>().contentResolver }
    single<DatabaseQuery> { SQLiteDatabaseQuery(get()) }
    single { Alarms(get(), get(), get(), get(), get(), get(), logger("Alarms"), get()) } binds
        arrayOf(IAlarmsManager::class, DatastoreMigration::class)
    single { ScheduledReceiver(get(), get(), get(), get()) }
    single { ToastPresenter(get(), get()) }
    single { AlertServicePusher(get(), get(), get(), logger("AlertServicePusher")) }
    single { BackgroundNotifications(get(), get(), get(), get(), get()) }
    factory<Wakelocks> { get<WakeLockManager>() }
    factory<Scheduler> { AndroidSchedulers.mainThread() }
    single { WakeLockManager(logger("WakeLockManager"), get()) }
    factory { get<Context>().getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
    factory { get<Context>().getSystemService(Context.POWER_SERVICE) as PowerManager }
    factory { get<Context>().getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager }
    factory { get<Context>().getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    factory { get<Context>().getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    factory { get<Context>().resources }
    single { PlexampController(get(), logger("PlexampController")) }
    single { tech.schiwy.alarm.plexamp.PlexApiClient(logger("PlexApiClient")) }

    factory(named("volumePreferenceDemo")) {
      KlaxonPlugin(
          log = logger("VolumePreference"),
          playerFactory = { PlayerWrapper(get(), get(), logger("VolumePreference")) },
          prealarmVolume = get<Prefs>().preAlarmVolume.observe(),
          fadeInTimeInMillis = Observable.just(100),
          inCall = Observable.just(false),
          scheduler = get(),
      )
    }
  }

  return startKoin {
        allowOverride(true)
        modules(module)
        modules(loggerModule())
      }
      .koin
}

fun overrideIs24hoursFormatOverride(is24hours: Boolean) {
  loadKoinModules(module { factory(named("dateFormatOverride")) { is24hours.toString() } })
}
