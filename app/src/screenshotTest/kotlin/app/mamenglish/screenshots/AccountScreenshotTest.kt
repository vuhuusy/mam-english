package app.mamenglish.screenshots

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.domain.placement.PlacementItem
import app.mamenglish.domain.placement.PlacementResult
import app.mamenglish.domain.placement.Skill
import app.mamenglish.ui.account.RestoreScreen
import app.mamenglish.ui.account.SignInScreen
import app.mamenglish.ui.onboarding.OnboardingActions
import app.mamenglish.ui.onboarding.OnboardingContent
import app.mamenglish.ui.onboarding.OnboardingState
import app.mamenglish.ui.onboarding.OnboardingStep
import app.mamenglish.ui.theme.MamTheme
import com.android.resources.NightMode
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class AccountScreenshotTest(private val case: Case) {

    data class Case(val name: String, val device: DeviceConfig, val dark: Boolean = false, val content: @Composable () -> Unit) {
        override fun toString() = name
    }

    companion object {
        private val vi = DeviceConfig.PIXEL_5.copy(locale = "vi")
        private val grammar = PlacementItem("g", Skill.GRAMMAR, Level.B1, "I'm not used to ___ up so early.", null, listOf("getting", "get", "got", "have got"), 0)
        private val vocab = PlacementItem("v", Skill.VOCAB, Level.A2, "hospitable", null, listOf("mến khách", "lật đổ", "biên soạn", "người làm vườn"), 0)
        private val listening = PlacementItem("l", Skill.LISTENING, Level.A1, "", "kitchen", listOf("kitchen", "chicken", "kitten", "listen"), 0)
        private val result = PlacementResult(
            Level.B1,
            mapOf(Skill.VOCAB to Level.B1, Skill.GRAMMAR to Level.B2, Skill.LISTENING to Level.A2, Skill.READING to Level.B1),
            emptyMap(), answered = 32, correct = 21, vocabSize = 3400, grammarGaps = listOf("past_perfect", "second_conditional"),
        )
        private val reading = PlacementItem("r", Skill.READING, Level.B1, "What do you get if you return an item after 40 days?", null,
            listOf("Store credit", "A full refund", "Nothing at all", "Half of the money"), 0,
            text = "Customers who return items within 30 days get a full refund, as long as they bring the receipt. After 30 days, only store credit is offered.")
        private val sentence = PlacementItem("s", Skill.LISTENING, Level.B1, "", "I'd rather stay in tonight.",
            listOf("I'd rather stay in tonight.", "I'd rather go out tonight.", "I'd better stay in tonight.", "I'd rather stay in today."), 0)

        private fun onb(state: OnboardingState) = @Composable { OnboardingContent(state, OnboardingActions()) }

        /** The assessment scrolled to [scrollPx] (clamped to the end), to see the parts below the fold. */
        @Composable
        private fun report(scrollPx: Int) {
            val a = app.mamenglish.domain.placement.Assessor.assess(result.level, result.skillLevels, result.vocabSize, result.grammarGaps, 10, 8)
            androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                app.mamenglish.ui.onboarding.AssessmentReport(
                    a, LearningGoal.WORK, 10, 8, app.mamenglish.ui.onboarding.TestScore(21, 32),
                    androidx.compose.ui.Modifier
                        .verticalScroll(androidx.compose.foundation.rememberScrollState(scrollPx))
                        .padding(20.dp),
                )
            }
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases() = listOf(
            Case("signin_vi", vi) { SignInScreen(configured = true, allowGuest = false, onSignIn = {}, onGuest = {}) },
            Case("signin_vi_dark", vi.copy(nightMode = NightMode.NIGHT), dark = true) { SignInScreen(configured = true, allowGuest = false, onSignIn = {}, onGuest = {}) },
            Case("signin_not_configured_vi", vi) { SignInScreen(configured = false, allowGuest = true, onSignIn = {}, onGuest = {}) },
            Case("restore_failed_vi", vi) { RestoreScreen(failed = true, onRetry = {}, onContinueOffline = {}) },
            Case("onb_goal_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Goal, goal = LearningGoal.WORK))),
            Case("onb_minutes_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Minutes, minutes = 10))),
            Case("onb_test_intro_vi", vi, content = onb(OnboardingState(step = OnboardingStep.TestIntro))),
            Case("onb_q_grammar_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Test, item = grammar, answered = 7, picked = 0))),
            Case("onb_q_vocab_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Test, item = vocab, answered = 3))),
            Case("onb_q_listening_en", DeviceConfig.PIXEL_5, content = onb(OnboardingState(step = OnboardingStep.Test, item = listening, answered = 2))),
            Case("onb_q_reading_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Test, item = reading, answered = 11))),
            Case("onb_q_sentence_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Test, item = sentence, answered = 14))),
            Case("onb_result_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Result, result = result, goal = LearningGoal.WORK, minutes = 10))),
            Case("report_vi_part2", vi) { report(1500) },
            Case("report_vi_part3", vi) { report(100_000) },
            Case("onb_result_beginner_vi", vi, content = onb(OnboardingState(step = OnboardingStep.Result, beginner = true, minutes = 5,
                result = PlacementResult(Level.A0, emptyMap(), emptyMap(), 0)))),
            Case("onb_result_vi_dark", vi.copy(nightMode = NightMode.NIGHT), dark = true, content = onb(OnboardingState(step = OnboardingStep.Result, result = result, goal = LearningGoal.WORK))),
            Case("onb_goal_font_150", vi.copy(fontScale = 1.5f), content = onb(OnboardingState(step = OnboardingStep.Goal))),
        )
    }

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = case.device, theme = "android:Theme.Material.Light.NoActionBar")

    @Test
    fun screen() {
        paparazzi.snapshot {
            MamTheme(themeMode = if (case.dark) ThemeMode.DARK else ThemeMode.LIGHT) { case.content() }
        }
    }
}
