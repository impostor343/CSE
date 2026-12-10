package io.github.impostor343.cseroadmap

import android.app.Application
import io.github.impostor343.cseroadmap.data.BytewiseRepository
import io.github.impostor343.cseroadmap.widget.WidgetRenderer

class BytewiseApp : Application() {

    val repository: BytewiseRepository by lazy {
        BytewiseRepository(this).apply {
            onWidgetsNeedRefresh = { ctx -> WidgetRenderer.refreshAllWidgets(ctx) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Touch repository early so Luma inbound listener is always registered
        repository
    }
}
