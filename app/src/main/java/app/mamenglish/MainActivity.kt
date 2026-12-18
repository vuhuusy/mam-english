package app.mamenglish

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mamenglish.data.settings.UserSettings
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.LocalSpeaker
import app.mamenglish.ui.navigation.MamNavHost
import app.mamenglish.ui.theme.MamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MamApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
            MamTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                CompositionLocalProvider(
                    LocalSettings provides settings,
                    LocalSpeaker provides container.speaker,
                ) {
                    MamNavHost()
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as MamApp).container.speaker.stop()
    }
}
