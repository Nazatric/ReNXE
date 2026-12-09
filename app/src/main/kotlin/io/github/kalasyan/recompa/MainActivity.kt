package io.github.kalasyan.recompa

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kalasyan.recompa.data.AppLanguage
import io.github.kalasyan.recompa.ui.nxe.NxeDashboardScreen
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadBus
import io.github.kalasyan.recompa.ui.nxe.NxeTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The NXE dashboard is always dark, so the system bars keep light icons whatever
        // the system theme is.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Prefer the panel's top refresh rate: the dashboard is drawn for 120 FPS.
        // Older or unusual devices simply ignore the hint (never a crash).
        try {
            window.attributes = window.attributes.apply { preferredRefreshRate = 120f }
        } catch (e: Throwable) {
            // Best effort only.
        }

        val prefs = (application as RecompaApplication).prefs
        setContent {
            // Frontend mode hides the system bars; a swipe from the edge shows them for a moment.
            val frontend by prefs.frontendMode.collectAsStateWithLifecycle()
            LaunchedEffect(frontend) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (frontend) {
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            NxeTheme {
                NxeDashboardScreen()
            }
        }
    }

    /** Gamepad buttons and (once a pad was used) the DPAD drive the dashboard. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            GamepadBus.onKeyEvent(event.keyCode, event.repeatCount > 0)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
