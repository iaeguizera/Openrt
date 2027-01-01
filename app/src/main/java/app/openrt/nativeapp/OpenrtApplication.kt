package app.openrt.nativeapp

import android.app.Application
import android.os.Build

class OpenrtApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(filesDir)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            AppLog.e("Crash", "Travamento na thread ${thread.name}", error)
            AppLog.flush()
            previous?.uncaughtException(thread, error)
        }
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
        NotificationHelper.ensureChannels(this)
        AppLog.i("App", "Prismind $version iniciado · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}")
    }
}
