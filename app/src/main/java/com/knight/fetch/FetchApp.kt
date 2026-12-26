package com.knight.fetch

import android.app.Application
import android.content.Context
import com.knight.fetch.browser.BrowserStore
import com.knight.fetch.data.FetchDb
import com.knight.fetch.data.Settings
import com.knight.fetch.download.DownloadManager

class AppContainer(context: Context) {
    val db: FetchDb = FetchDb.build(context)
    val settings = Settings(context)
    val downloads = DownloadManager(context.applicationContext, db, settings)
    val browser = BrowserStore(context.applicationContext, db, settings)
}

class FetchApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.downloads.recoverAfterProcessDeath()
    }
}

val Context.app: FetchApp get() = applicationContext as FetchApp
