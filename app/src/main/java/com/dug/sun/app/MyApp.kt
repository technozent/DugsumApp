package com.dug.sun.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.dug.sun.SessionManager
import com.dug.sun.api.RetrofitClient

class DugsumApp : Application() {
    override fun attachBaseContext(base: Context) {
        val config = Configuration(base.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            config.fontWeightAdjustment = 0
        }
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate() {
        super.onCreate()
        RetrofitClient.init(SessionManager(this))
    }
}