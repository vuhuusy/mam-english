package app.mamenglish.screenshots

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.navigation.MamBottomBar
import app.mamenglish.ui.navigation.topLevels
import app.mamenglish.ui.theme.MamTheme
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The tab bar must keep every label on one line, in both languages, up to large font sizes. */
@RunWith(Parameterized::class)
class BottomBarScreenshotTest(private val case: Case) {

    data class Case(val name: String, val device: DeviceConfig) {
        override fun toString() = name
    }

    companion object {
        private val base = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT, screenHeight = 300)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases() = listOf(
            Case("tabs_en_100", base),
            Case("tabs_en_130", base.copy(fontScale = 1.3f)),
            Case("tabs_en_200", base.copy(fontScale = 2.0f)),
            Case("tabs_vi_130", base.copy(locale = "vi", fontScale = 1.3f)),
            Case("tabs_en_320dp_130", DeviceConfig.NEXUS_4.copy(nightMode = NightMode.NIGHT, screenWidth = 640, screenHeight = 600, fontScale = 1.3f)),
        )
    }

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = case.device, theme = "android:Theme.Material.NoActionBar")

    @Test
    fun tabs() {
        paparazzi.snapshot {
            MamTheme(themeMode = ThemeMode.DARK) {
                MamBottomBar(isSelected = { it == topLevels.first() }, onSelect = {})
            }
        }
    }
}
