package app.mamenglish

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mamenglish.data.account.Session
import app.mamenglish.data.settings.UserSettings
import app.mamenglish.ui.account.RestoreScreen
import app.mamenglish.ui.account.SignInScreen
import app.mamenglish.ui.onboarding.OnboardingScreen
import app.mamenglish.ui.intro.IntroScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.LocalSound
import app.mamenglish.ui.components.LocalSpeaker
import app.mamenglish.ui.navigation.MamNavHost
import app.mamenglish.platform.AppLocale
import app.mamenglish.ui.theme.MamTheme
import app.mamenglish.widget.DeepLink
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** Destination requested by a widget tap; consumed once by the nav host. */
    private val deepLink = MutableStateFlow<Pair<String, String?>?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as MamApp).container
        // Hold the splash until we know whether to show sign-in, a restore, or the app.
        installSplashScreen().setKeepOnScreenCondition { container.session.session.value is Session.Starting }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLocale.sync(this)
        if (savedInstanceState == null) handle(intent)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
            MamTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                CompositionLocalProvider(
                    LocalSettings provides settings,
                    LocalSpeaker provides container.speaker,
                    LocalSound provides container.sound,
                ) {
                    // Plays once per launch (kept across rotation), over whatever the app shows first.
                    var introDone by rememberSaveable { mutableStateOf(false) }
                    Box(Modifier.fillMaxSize()) {
                    val session by container.session.session.collectAsStateWithLifecycle()
                    val profile by container.profile.profile.collectAsStateWithLifecycle(initialValue = null)
                    when (val s = session) {
                        Session.Starting -> Unit
                        is Session.NeedsSignIn -> SignInScreen(
                            configured = s.configured,
                            allowGuest = BuildConfig.DEBUG,
                            onSignIn = container.session::signIn,
                            onGuest = container.session::continueAsGuest,
                        )
                        Session.Restoring -> RestoreScreen(failed = false, onRetry = {}, onContinueOffline = {})
                        is Session.RestoreFailed -> RestoreScreen(
                            failed = true,
                            onRetry = container.session::retryRestore,
                            onContinueOffline = container.session::continueOffline,
                        )
                        is Session.Ready -> when {
                            profile == null -> Unit
                            profile?.onboarded != true -> OnboardingScreen()
                            else -> {
                                val link by deepLink.collectAsStateWithLifecycle()
                                MamNavHost(deepLink = link, onDeepLinkHandled = { deepLink.value = null })
                            }
                        }
                    }
                    if (!introDone) IntroScreen(onFinished = { introDone = true })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val dest = intent?.getStringExtra(DeepLink.EXTRA_DEST) ?: return
        deepLink.value = dest to intent.getStringExtra(DeepLink.EXTRA_ITEM)
    }

    override fun onStop() {
        super.onStop()
        (application as MamApp).container.speaker.stop()
    }
}
