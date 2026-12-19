package app.mamenglish.screenshots

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.dictionary.DictionaryActions
import app.mamenglish.ui.dictionary.DictionaryContent
import app.mamenglish.ui.dictionary.DictionarySamples
import app.mamenglish.ui.dictionary.DictionaryUiState
import app.mamenglish.ui.theme.MamTheme
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class DictionaryScreenshotTest(private val case: Case) {

    data class Case(val name: String, val state: DictionaryUiState, val device: DeviceConfig, val dark: Boolean = false) {
        override fun toString() = name
    }

    companion object {
        private val vi = DeviceConfig.PIXEL_5.copy(locale = "vi")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases() = listOf(
            Case("dict_results_vi", DictionarySamples.results, vi),
            Case("dict_results_vi_dark", DictionarySamples.results, vi.copy(nightMode = NightMode.NIGHT), dark = true),
            Case("dict_results_font_150", DictionarySamples.results, vi.copy(fontScale = 1.5f)),
            Case("dict_vietnamese_input", DictionarySamples.vietnamese, vi),
            Case("dict_recent", DictionarySamples.recent, vi),
            Case("dict_no_pack", DictionarySamples.noPack, vi),
        )
    }

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = case.device, theme = "android:Theme.Material.Light.NoActionBar")

    @Test
    fun dictionary() {
        paparazzi.snapshot {
            MamTheme(themeMode = if (case.dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                DictionaryContent(case.state, ExplainLang.VI, DictionaryActions())
            }
        }
    }
}
