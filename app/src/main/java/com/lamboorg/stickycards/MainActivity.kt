package com.lamboorg.stickycards

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.lamboorg.stickycards.ui.AppRoot
import com.lamboorg.stickycards.ui.AppState
import com.lamboorg.stickycards.ui.StickyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as StickyApp
        val shared = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        setContent {
            val scope = rememberCoroutineScope()
            val state = remember {
                AppState(app, scope).also { st ->
                    st.start()
                    if (!shared.isNullOrBlank()) st.share(shared)
                }
            }
            val sysDark = isSystemInDarkTheme()
            val dark = when (app.settings.darkMode) {
                1 -> true
                2 -> sysDark
                else -> false
            }
            val view = LocalView.current
            // the bars are transparent (edge to edge): dark icons on light screens, light icons on dark ones
            val darkTop = state.darkTop
            val darkBottom = state.darkBottom
            SideEffect {
                val ctl = WindowCompat.getInsetsController(window, view)
                ctl.isAppearanceLightStatusBars = !dark && !darkTop
                ctl.isAppearanceLightNavigationBars = !dark && !darkBottom
            }
            StickyTheme(dark) { AppRoot(state) }
        }
    }

    override fun onPause() {
        super.onPause()
        (application as StickyApp).flush?.invoke()
    }
}
