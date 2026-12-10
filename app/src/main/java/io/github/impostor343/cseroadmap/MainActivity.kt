package io.github.impostor343.cseroadmap

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.impostor343.cseroadmap.ui.BytewiseRootApp
import io.github.impostor343.cseroadmap.ui.BytewiseViewModel
import io.github.impostor343.cseroadmap.widget.WidgetRenderer

class MainActivity : ComponentActivity() {

    private val viewModel: BytewiseViewModel by viewModels()
    private var pendingDeepLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        pendingDeepLink = extractRoute(intent)

        setContent {
            BytewiseRootApp(
                viewModel = viewModel,
                pendingDeepLink = pendingDeepLink,
                onDeepLinkConsumed = { pendingDeepLink = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val route = extractRoute(intent)
        if (!route.isNullOrBlank()) {
            pendingDeepLink = route
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun extractRoute(intent: Intent?): String? {
        if (intent == null) return null
        val extra = intent.getStringExtra(WidgetRenderer.EXTRA_ROUTE)
        if (!extra.isNullOrBlank()) return extra
        val data = intent.dataString
        if (!data.isNullOrBlank() && data.contains("#")) {
            return "#" + data.substringAfter("#")
        }
        return null
    }
}
