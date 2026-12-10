package io.github.kalasyan.recompa

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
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
import io.github.kalasyan.recompa.ui.nxe.NxeTheme
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadBus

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
        // Fullscreen immersive-sticky: the status bar and navigation bar are hidden for
        // good; a swipe from the edge shows them for a moment, exactly like a console
        // dashboard. Display cutouts (punch-hole cameras) are reported to the layout.
        val decorView = window.decorView
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Layout into the punch-hole: SHORT_EDGES everywhere the platform knows
        // cutout layouts (API 28+), ALWAYS on API 30+ so the window extends under
        // the camera hole on every edge. Without this the window is letterboxed
        // around the cutout and the "black notch bar" appears over the dashboard;
        // backgrounds then paint full-bleed and only foreground overlays pad.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowInsetsControllerCompat(window, decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        // Prefer the panel's top refresh rate: the dashboard is drawn for 120 FPS.
        // Older or unusual devices simply ignore the hint (never a crash).
        try {
            window.attributes = window.attributes.apply { preferredRefreshRate = 120f }
        } catch (e: Throwable) {
            // Best effort only.
        }

        val prefs = (application as RecompaApplication).prefs
        setContent {
            // Bars stay hidden even if something re-shows them (e.g. returning from an
            // installer screen): re-assert immersive mode whenever the window resumes.
            LaunchedEffect(Unit) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            val oled by prefs.oledHorizon.collectAsStateWithLifecycle()
            NxeTheme(oled = oled) {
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
