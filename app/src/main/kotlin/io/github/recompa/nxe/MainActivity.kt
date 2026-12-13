package io.github.recompa.nxe

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.kalasyan.recompa.data.AppLanguage
import kotlinx.coroutines.delay

/**
 * The single landscape activity: edge-to-edge with zero notch bar, immersive-sticky system
 * bars, and a clean fade-in straight into the dashboard shell (Milestone 3 replaces the
 * bootstrap with the live NXE dashboard — no fake splash screen ever).
 */
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // True fullscreen: backgrounds bleed into the cutout, never a black notch bar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
        }
        // The console UI is always dark: keep light system-bar icons whatever the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Immersive-sticky: bars stay hidden, a swipe from the edge shows them for a moment.
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        setContent {
            // Subtle boot fade-in while the first installed-apps scan runs — never a
            // premature "No installed games yet" flash.
            val alpha by animateFloatAsState(
                targetValue = 1f,
                animationSpec = tween(400),
                label = "bootFade",
            )
            LaunchedEffect(Unit) { delay(450) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor(0xFF0A0D14))
                    .graphicsLayer(alpha = alpha),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = ComposeColor(0xFF8CC63F))
            }
        }
    }
}
