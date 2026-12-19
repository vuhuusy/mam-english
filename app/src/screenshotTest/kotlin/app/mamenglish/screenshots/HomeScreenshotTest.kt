package app.mamenglish.screenshots

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.path.HomeActions
import app.mamenglish.ui.path.HomeContent
import app.mamenglish.ui.path.HomeSamples
import app.mamenglish.ui.path.PathUiState
import app.mamenglish.ui.theme.MamTheme
import com.android.resources.NightMode
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Home rendered on the JVM with layoutlib across states, themes, languages, font scales and
 * screen sizes. Record with `./gradlew :app:recordPaparazziDebug -Pscreenshots`.
 */
@RunWith(Parameterized::class)
class HomeScreenshotTest(private val case: Case) {

    data class Case(
        val name: String,
        val state: PathUiState,
        val device: DeviceConfig = DeviceConfig.PIXEL_5,
        val dark: Boolean = false,
        val voicePrompt: Boolean = false,
    ) {
        override fun toString() = name
    }

    companion object {
        private val viPhone = DeviceConfig.PIXEL_5.copy(locale = "vi")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases() = listOf(
            Case("review_vi_light", HomeSamples.reviewDay, viPhone),
            Case("review_vi_dark", HomeSamples.reviewDay, viPhone.copy(nightMode = NightMode.NIGHT), dark = true),
            Case("review_en_light", HomeSamples.reviewDay),
            Case("personalised_vi", HomeSamples.personalised, viPhone),
            Case("personalised_en_dark", HomeSamples.personalised, DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), dark = true),
            Case("lesson_vi", HomeSamples.lessonDay, viPhone),
            Case("voice_prompt_vi", HomeSamples.lessonDay, viPhone, voicePrompt = true),
            Case("first_run_vi", HomeSamples.firstRun, viPhone),
            Case("all_done_vi", HomeSamples.allDone, viPhone),
            Case("loading_vi", HomeSamples.loading, viPhone),
            Case("error_vi", HomeSamples.error, viPhone),
            Case("font_150_vi", HomeSamples.reviewDay, viPhone.copy(fontScale = 1.5f)),
            Case("small_320_vi", HomeSamples.reviewDay, DeviceConfig.NEXUS_4.copy(locale = "vi", screenWidth = 640, xdpi = 320, ydpi = 320)),
            Case(
                "tablet_landscape_vi",
                HomeSamples.reviewDay,
                DeviceConfig.PIXEL_C.copy(locale = "vi", orientation = ScreenOrientation.LANDSCAPE,
                    screenWidth = DeviceConfig.PIXEL_C.screenHeight, screenHeight = DeviceConfig.PIXEL_C.screenWidth),
            ),
        )
    }

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = case.device, theme = "android:Theme.Material.Light.NoActionBar")

    @Test
    fun home() {
        paparazzi.snapshot {
            MamTheme(themeMode = if (case.dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    HomeContent(case.state, actions = HomeActions(), voicePrompt = case.voicePrompt)
                }
            }
        }
    }
}
