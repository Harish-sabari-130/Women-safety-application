package com.hari.safina

import android.app.Application
import com.hari.safina.data.AppPreferences

class SafinaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPreferences.init(this)
    }
}