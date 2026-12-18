package io.github.aryeh95.radarcount

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.View
import androidx.core.view.doOnPreDraw
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import io.github.aryeh95.radarcount.data.SettingsRepository
import io.github.aryeh95.radarcount.ui.screens.MainScreen
import io.github.aryeh95.radarcount.ui.theme.RadarCountTheme

/**
 * The app's screen (see [MainScreen]). While it is in view it holds the
 * radar, as a field on a ride page does, so the Status tab is live
 * outside a ride too.
 */
class MainActivity : ComponentActivity() {
    private companion object {
        var hasOpened = false
    }

    // The Karoo may not have bound the extension yet, especially after an update.
    // Share the same service and profile subscription as ride fields while visible.
    private var extension by mutableStateOf<RadarCountExtension?>(null)
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            // The SDK owns the binder. Both components run in this process.
            val service = RadarCountExtension.running ?: return
            if (extension === service) return
            releaseExtension()
            service.acquireRadar()
            extension = service
        }

        override fun onServiceDisconnected(name: ComponentName) = releaseExtension()
    }

    private fun releaseExtension() {
        extension?.releaseRadar()
        extension = null
    }

    override fun onStart() {
        super.onStart()
        bindService(Intent(this, RadarCountExtension::class.java), connection, BIND_AUTO_CREATE)
    }

    override fun onStop() {
        unbindService(connection)
        releaseExtension()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_RadarCount)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (hasOpened || RadarCountExtension.running != null) {
            showMainScreen()
            return
        }
        // Some Karoo launch paths show only the system splash background.
        // Draw a lightweight first frame before Compose initializes, without a timer.
        val splash = View(this).apply { setBackgroundResource(R.drawable.launch_background) }
        setContentView(splash)
        splash.doOnPreDraw {
            splash.post {
                if (!isFinishing && !isDestroyed) showMainScreen()
            }
        }
    }

    private fun showMainScreen() {
        hasOpened = true
        setContent {
            RadarCountTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val repository = SettingsRepository.of(this)
                    MainScreen(
                        repository = repository,
                        extension = extension,
                        onClose = { finish() }
                    )
                }
            }
        }
    }
}
