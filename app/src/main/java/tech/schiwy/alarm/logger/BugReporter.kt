package tech.schiwy.alarm.logger

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import tech.schiwy.alarm.BuildConfig
import tech.schiwy.alarm.R
import org.acra.ACRA
import org.acra.ReportField
import org.acra.config.mailSender
import org.acra.data.StringFormat
import org.acra.file.Directory
import org.acra.ktx.initAcra
import java.io.File

class BugReporter(
    private val logger: Logger,
    private val context: Context,
) {
  fun sendUserReport() {
    if (BuildConfig.ACRA_EMAIL.isNotEmpty()) {
      ACRA.errorReporter.putCustomData("LOGS", rollingLogs())
      ACRA.errorReporter.handleSilentException(Exception())
    }
    shareUserReportViaIntent()
  }

  private fun shareUserReportViaIntent() {
    runCatching {
      val logContent = "APP_VERSION_NAME=${BuildConfig.VERSION_NAME}\n" +
          "APP_VERSION_CODE=${BuildConfig.VERSION_CODE}\n" +
          "PHONE_MODEL=${Build.MODEL}\n" +
          "ANDROID_VERSION=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n" +
          "LOGS:\n" + rollingLogs()

      val logFile = File(context.cacheDir, "application-logs.txt").apply {
        writeText(logContent)
      }

      val contentUri = FileProvider.getUriForFile(
          context,
          "${BuildConfig.APPLICATION_ID}.fileprovider",
          logFile
      )

      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${context.getString(R.string.simple_alarm_clock)} ${BuildConfig.VERSION_NAME} Bug Report")
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.dialog_bugreport_hint))
        putExtra(Intent.EXTRA_STREAM, contentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }

      val chooser = Intent.createChooser(intent, "Send bug report via...").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
    }.onFailure { e ->
      logger.error(e) { "Failed to share user bug report via intent: $e" }
    }
  }

  private fun rollingLogs() =
      context.filesDir
          .walk()
          .filter { it.name.startsWith("rolling") }
          .sortedBy { it.name }
          .flatMap { listOf(it.name) + it.readLines() }
          .joinToString("\n")

  fun attachToMainThread(application: Application) {
    application.initAcra {
      buildConfigClass = BuildConfig::class.java
      reportFormat = StringFormat.KEY_VALUE_LIST
      reportContent =
          listOf(
              ReportField.IS_SILENT,
              ReportField.APP_VERSION_CODE,
              ReportField.PHONE_MODEL,
              ReportField.ANDROID_VERSION,
              ReportField.CUSTOM_DATA,
              ReportField.STACK_TRACE,
              ReportField.SHARED_PREFERENCES,
          )
      applicationLogFileDir = Directory.ROOT
      mailSender {
        mailTo = BuildConfig.ACRA_EMAIL
        reportAsFile = true
        reportFileName = "application-logs.txt"
        enabled = true
        subject =
            "${context.getString(R.string.simple_alarm_clock)} ${BuildConfig.FLAVOR} ${BuildConfig.VERSION_NAME} Bug Report"
        body = context.getString(R.string.dialog_bugreport_hint)
      }
    }

    val prev = Thread.currentThread().uncaughtExceptionHandler
    Thread.currentThread().setUncaughtExceptionHandler { thread, throwable ->
      logger.error(throwable) { "Uncaught exception $throwable" }
      ACRA.errorReporter.putCustomData("LOGS", rollingLogs())
      ACRA.errorReporter.handleException(throwable)
      prev?.uncaughtException(thread, throwable)
    }
  }
}
