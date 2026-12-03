package com.khozhijon.chimefall.platform

import android.app.Application
import com.khozhijon.chimefall.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
