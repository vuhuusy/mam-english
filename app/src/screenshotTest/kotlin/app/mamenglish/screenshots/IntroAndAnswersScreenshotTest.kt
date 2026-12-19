package app.mamenglish.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.components.AnswerOption
import app.mamenglish.ui.components.SubmitAnswerButton
import app.mamenglish.ui.intro.IntroFrame
import app.mamenglish.ui.theme.MamTheme
import org.junit.Rule
import org.junit.Test

class IntroAndAnswersScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "vi"), theme = "android:Theme.Material.Light.NoActionBar")

    private fun frame(name: String, stem: Float, right: Float, left: Float, settle: Float, title: Float) =
        paparazzi.snapshot(name) { MamTheme(themeMode = ThemeMode.LIGHT) { IntroFrame(stem, right, left, settle, title, 0f) } }

    @Test
    fun introFrames() {
        frame("intro_0_seed", 0f, 0f, 0f, 0f, 0f)
        frame("intro_1_stem", 0.7f, 0f, 0f, 0f, 0f)
        frame("intro_2_leaves", 1f, 1f, 0.6f, 0f, 0f)
        frame("intro_3_logo", 1f, 1f, 1f, 1f, 1f)
    }

    @Test
    fun answerOptions() {
        listOf("before" to (null to false), "selected" to (1 to false), "graded_wrong" to (1 to true)).forEach { (name, st) ->
            val (sel, answered) = st
            paparazzi.snapshot("answers_$name") {
                MamTheme(themeMode = ThemeMode.LIGHT) {
                    Surface {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("kitchen", "chicken", "kitten").forEachIndexed { i, w ->
                                AnswerOption(selected = sel == i, answered = answered, isCorrect = i == 0, isChosen = answered && sel == i, onSelect = {}) {
                                    Text(w, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                }
                            }
                            if (!answered) SubmitAnswerButton(enabled = sel != null, onClick = {})
                        }
                    }
                }
            }
        }
    }
}
