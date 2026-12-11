package com.coneale.tasks

import android.app.Application
import com.coneale.tasks.di.VerveDoDI
import com.coneale.tasks.ui.pages.crash.CrashHandler
import com.coneale.tasks.utils.DebugTree
import com.coneale.tasks.utils.ReleaseTree
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class VerveDoApp : Application() {
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            Timber.plant(DebugTree())
        } else {
            Timber.plant(ReleaseTree())
        }

        startKoin {
            androidContext(this@VerveDoApp)
            modules(VerveDoDI.allModules)
        }

        val crashHandler = CrashHandler(applicationContext)
        Thread.setDefaultUncaughtExceptionHandler(crashHandler)
    }
}