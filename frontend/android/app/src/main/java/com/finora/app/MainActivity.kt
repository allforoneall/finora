package com.finora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.finora.app.data.session.SessionStore
import com.finora.app.ui.navigation.FinoraNavHost
import com.finora.app.ui.theme.FinoraTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var session: SessionStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(clear, clear),
            navigationBarStyle = SystemBarStyle.auto(clear, clear),
        )
        super.onCreate(savedInstanceState)
        setContent {
            FinoraTheme {
                FinoraNavHost(session)
            }
        }
    }
}
