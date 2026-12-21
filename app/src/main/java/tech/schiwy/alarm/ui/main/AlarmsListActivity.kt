/*
 * Copyright (C) 2007 The Android Open Source Project
 * Copyright (C) 2012 Yuriy Kulikov yuriy.kulikov.87@gmail.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package tech.schiwy.alarm.ui.main

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.ChangeTransform
import android.transition.Fade
import android.transition.Slide
import android.transition.TransitionSet
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import tech.schiwy.alarm.BuildConfig
import tech.schiwy.alarm.R
import tech.schiwy.alarm.bootstrap.AlarmApplication
import tech.schiwy.alarm.bootstrap.globalLogger
import tech.schiwy.alarm.data.AlarmValue
import tech.schiwy.alarm.domain.Store
import tech.schiwy.alarm.logger.Logger
import tech.schiwy.alarm.notifications.NotificationSettings
import tech.schiwy.alarm.platform.checkPermissions
import tech.schiwy.alarm.ui.details.AlarmDetailsFragment
import tech.schiwy.alarm.ui.list.AlarmsListFragment
import tech.schiwy.alarm.ui.settings.SettingsFragment
import tech.schiwy.alarm.ui.state.BackPresses
import tech.schiwy.alarm.ui.state.EditedAlarm
import tech.schiwy.alarm.ui.themes.DynamicThemeHandler
import tech.schiwy.alarm.ui.toast.formatToast
import com.google.android.material.snackbar.Snackbar
import io.reactivex.disposables.Disposables
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.awaitFirst
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.serializer
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** This activity displays a list of alarms and optionally a details fragment. */
class AlarmsListActivity : AppCompatActivity() {
  private val mActionBarHandler: ActionBarHandler by lazy {
    ActionBarHandler(this, viewModel, backPresses)
  }
  private val logger: Logger by globalLogger("AlarmsListActivity")
  private val store: Store by inject()

  private var snackbarDisposable = Disposables.disposed()

  private val viewModel: MainViewModel by viewModel()
  private val backPresses: BackPresses by inject()
  private val dynamicThemeHandler: DynamicThemeHandler by inject()

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    logger.debug { "new $intent, ${intent.extras}" }
    if (intent.getStringExtra("reason") == SettingsFragment.themeChangeReason) {
      finish()
      startActivity(
          Intent(this, AlarmsListActivity::class.java).apply {
            putExtra("openDrawerOnCreate", true)
          })
    }
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putInt("version", BuildConfig.VERSION_CODE)
    viewModel.editing().value?.writeInto(outState)
  }

  @SuppressLint("SourceLockedOrientationActivity")
  override fun onCreate(savedInstanceState: Bundle?) {
    AlarmApplication.startOnce(application)
    setTheme(dynamicThemeHandler.defaultTheme())
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    viewModel.openDrawerOnCreate = intent?.getBooleanExtra("openDrawerOnCreate", false) ?: false
    val prevVersion = savedInstanceState?.getInt("version", BuildConfig.VERSION_CODE)
    if (prevVersion == BuildConfig.VERSION_CODE) {
      val restored = editedAlarmFromSavedInstanceState(savedInstanceState)
      logger.trace { "Restored $this with $restored" }
      restored?.let { viewModel.edit(it) }
    } else {
      viewModel.hideDetails()
    }

    if (!resources.getBoolean(R.bool.isTablet)) {
      requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    setContentView(R.layout.list_activity)

    val context = this
    lifecycleScope.launch {
      checkPermissions(context, store.alarms().awaitFirst().map { it.alarmtone })
    }

    backPresses.onBackPressed(lifecycle) { finish() }
    onBackPressedDispatcher.addCallback(
        this,
        object : OnBackPressedCallback(true) {
          override fun handleOnBackPressed() {
            backPresses.backPressed("AlarmsListActivity.onBackPressed")
          }
        })
    configureTransactions()
  }

  override fun onStart() {
    super.onStart()
    configureSnackbar()
  }

  private fun configureSnackbar() {
    snackbarDisposable =
        store
            .sets()
            .withLatestFrom(store.uiVisible) { set, uiVisible -> set to uiVisible }
            .subscribe { (set: Store.AlarmSet, uiVisible: Boolean) ->
              if (uiVisible) {
                showSnackbar(set)
              }
            }
  }

  /**
   * using the main container instead of a root view here fixes
   * https://github.com/yuriykulikov/AlarmClock/issues/372
   */
  private fun showSnackbar(set: Store.AlarmSet) {
    val toastText = formatToast(applicationContext, set.millis)
    Snackbar.make(findViewById(R.id.main_fragment_container), toastText, Snackbar.LENGTH_LONG)
        .apply {
          val text = view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
          text.gravity = Gravity.CENTER_HORIZONTAL
          text.textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        .show()
  }

  override fun onResume() {
    super.onResume()
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
    NotificationSettings.checkNotificationPermissionsAndSettings(this)
    store.uiVisible.onNext(true)
  }

  override fun onPause() {
    super.onPause()
    store.uiVisible.onNext(false)
    viewModel.awaitStored()
  }

  override fun onStop() {
    super.onStop()
    snackbarDisposable.dispose()
  }

  override fun onDestroy() {
    logger.debug { "$this" }
    super.onDestroy()
    this.mActionBarHandler.onDestroy()
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    return supportActionBar?.let { mActionBarHandler.onCreateOptionsMenu(menu, menuInflater, it) }
        ?: false
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    return mActionBarHandler.onOptionsItemSelected(item)
  }

  private fun configureTransactions() {
    viewModel
        .editing()
        .onEach { edited ->
          when {
            isDestroyed -> return@onEach
            edited != null -> showDetails()
            else -> showList()
          }
        }
        .launchIn(lifecycleScope)
  }

  private fun showList() {
    val currentFragment = supportFragmentManager.findFragmentById(R.id.main_fragment_container)
    if (currentFragment is AlarmsListFragment) {
      logger.trace { "skipping fragment transition, because already showing $currentFragment" }
      return
    } else {
      val details: AlarmDetailsFragment? = currentFragment as? AlarmDetailsFragment
      logger.trace { "transition from: $details to AlarmsListFragment" }
      supportFragmentManager.commit(allowStateLoss = true) {
        replace(
            R.id.main_fragment_container,
            AlarmsListFragment().apply {
              arguments = Bundle()
              enterTransition = TransitionSet().addTransition(Fade())
              sharedElementEnterTransition = moveTransition()
              allowEnterTransitionOverlap = true
            })
        details?.exitTransition = Fade()
        val editedId = details?.editedAlarmId
        if (editedId != null && editedId != -1) {
          details.rowHolder.run {
            addSharedElement(digitalClock, "clock$editedId")
            addSharedElement(container, "onOff$editedId")
            addSharedElement(detailsButton, "detailsButton$editedId")
          }
        }
      }
    }
  }

  private fun showDetails() {
    val currentFragment = supportFragmentManager.findFragmentById(R.id.main_fragment_container)
    if (currentFragment is AlarmDetailsFragment) {
      logger.trace { "skipping fragment transition, because already showing $currentFragment" }
    } else {
      val listFragment = currentFragment as? AlarmsListFragment
      logger.trace { "transition from: $currentFragment to AlarmDetailsFragment" }

      supportFragmentManager.commit(allowStateLoss = true) {
        replace(
            R.id.main_fragment_container,
            AlarmDetailsFragment().apply {
              arguments = Bundle()
              enterTransition = TransitionSet().addTransition(Slide()).addTransition(Fade())
              sharedElementEnterTransition = moveTransition()
              allowEnterTransitionOverlap = true
            })
        listFragment?.exitTransition = Fade()
        listFragment?.transitionRowHolder?.run {
          addSharedElement(digitalClock, "clock")
          addSharedElement(container, "onOff")
          addSharedElement(detailsButton, "detailsButton")
        }
      }
    }
  }

  private fun moveTransition(): TransitionSet {
    return TransitionSet().apply {
      ordering = TransitionSet.ORDERING_TOGETHER
      addTransition(ChangeBounds())
      addTransition(ChangeTransform())
    }
  }

  /** restores an [EditedAlarm] from SavedInstanceState. Counterpart of [EditedAlarm.writeInto]. */
  @OptIn(ExperimentalSerializationApi::class)
  private fun editedAlarmFromSavedInstanceState(savedInstanceState: Bundle?): EditedAlarm? {
    return if (savedInstanceState?.getBoolean("isEdited") == true) {
      val restored =
          ProtoBuf.decodeFromByteArray<AlarmValue>(
              serializer<AlarmValue>(), savedInstanceState.getByteArray("edited") ?: ByteArray(0))
      EditedAlarm(savedInstanceState.getBoolean("isNew"), restored)
    } else {
      null
    }
  }

  /**
   * Saves EditedAlarm into SavedInstanceState. Counterpart of [editedAlarmFromSavedInstanceState]
   */
  @OptIn(ExperimentalSerializationApi::class)
  private fun EditedAlarm.writeInto(outState: Bundle?) {
    val toWrite: EditedAlarm = this
    outState?.run {
      putBoolean("isNew", isNew)
      putBoolean("isEdited", true)
      putByteArray("edited", ProtoBuf.encodeToByteArray(serializer<AlarmValue>(), value))
      logger.trace { "Saved state $toWrite" }
    }
  }
}
