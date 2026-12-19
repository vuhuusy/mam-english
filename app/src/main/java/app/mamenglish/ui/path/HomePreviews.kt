package app.mamenglish.ui.path

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.theme.MamTheme
import java.time.LocalDate
import java.time.ZoneOffset

/** Fixed sample data for previews and screenshot tests (ASCII only: UI text comes from resources). */
internal object HomeSamples {
    private fun t(en: String) = Bilingual(vi = en, en = en)

    private fun unit(id: String, emoji: String, title: String, desc: String, lessons: List<String>) = CourseUnit(
        id = id,
        title = t(title),
        description = t(desc),
        emoji = emoji,
        lessons = lessons.mapIndexed { i, name -> Lesson("$id-$i", t(name), List(6 + i % 3) { "w$it" }) },
    )

    private val course = listOf(
        unit("u1", "\uD83D\uDC4B", "Hello and goodbye", "Greet people", listOf("Hi there", "Names", "Good morning", "See you")),
        unit("u2", "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", "Family", "Talk about your family", listOf("Parents", "Brothers and sisters", "My house", "Pets", "Ages")),
        unit("u3", "\uD83C\uDF5C", "Food and drink", "Order at a cafe", listOf("Breakfast", "At the market", "Ordering", "Tastes")),
        unit("u4", "\uD83D\uDE8C", "Getting around", "Ask for directions", listOf("Transport", "Left and right", "Tickets")),
    )

    private val today = LocalDate.of(2026, 12, 19)

    private fun week(studied: Set<Int>) = HomeModel.week(
        studied.map { today.minusDays(it.toLong()).atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(3600) },
        today,
        ZoneOffset.UTC,
    )

    private fun progress(doneLessons: Int): Map<String, Int> =
        course.flatMap { it.lessons }.take(doneLessons).mapIndexed { i, l -> l.id to (70 + i * 7 % 30) }.toMap()

    /** Mid-course learner with reviews due, weak sounds and tricky words. */
    val reviewDay = PathUiState(
        loading = false,
        units = HomeModel.buildPath(course, progress(6)),
        dueCount = 12,
        learnedCount = 84,
        streak = 5,
        week = week(setOf(0, 1, 2, 3, 4, 6)),
        greeting = Greeting.Evening,
        soundsToPractise = listOf("θ", "ð"),
        weakWordIds = List(9) { "w$it" },
    )

    /** Nothing due: the next lesson is the primary action. */
    val lessonDay = reviewDay.copy(dueCount = 0, weakWordIds = emptyList(), soundsToPractise = listOf("æ"), greeting = Greeting.Morning,
        week = week(setOf(1, 2)), streak = 2)

    /** First launch: no history at all. */
    val firstRun = PathUiState(
        loading = false,
        units = HomeModel.buildPath(course, emptyMap()),
        week = week(emptySet()),
        greeting = Greeting.Afternoon,
    )

    val allDone = reviewDay.copy(dueCount = 0, units = HomeModel.buildPath(course, progress(99)), soundsToPractise = emptyList())

    val loading = PathUiState(loading = true, greeting = Greeting.Morning)
    val error = PathUiState(loading = false, error = true, greeting = Greeting.Morning, week = week(setOf(1)))

}

@Composable
private fun HomePreviewFrame(state: PathUiState, dark: Boolean = false) {
    MamTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeContent(state, musicOn = true, actions = HomeActions())
        }
    }
}

@Preview(name = "Review day", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewReviewDay() = HomePreviewFrame(HomeSamples.reviewDay)

@Preview(name = "Review day, dark", showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewReviewDayDark() = HomePreviewFrame(HomeSamples.reviewDay, dark = true)

@Preview(name = "Review day, Vietnamese", showBackground = true, heightDp = 1100, locale = "vi")
@Composable
private fun PreviewReviewDayVi() = HomePreviewFrame(HomeSamples.reviewDay)

@Preview(name = "Lesson day", showBackground = true, heightDp = 900)
@Composable
private fun PreviewLessonDay() = HomePreviewFrame(HomeSamples.lessonDay)

@Preview(name = "First run", showBackground = true, heightDp = 900)
@Composable
private fun PreviewFirstRun() = HomePreviewFrame(HomeSamples.firstRun)

@Preview(name = "All done", showBackground = true, heightDp = 900)
@Composable
private fun PreviewAllDone() = HomePreviewFrame(HomeSamples.allDone)

@Preview(name = "Loading", showBackground = true)
@Composable
private fun PreviewLoading() = HomePreviewFrame(HomeSamples.loading)

@Preview(name = "Error", showBackground = true)
@Composable
private fun PreviewError() = HomePreviewFrame(HomeSamples.error)

@Preview(name = "Large font", showBackground = true, heightDp = 1200, fontScale = 1.6f)
@Composable
private fun PreviewLargeFont() = HomePreviewFrame(HomeSamples.reviewDay)

@Preview(name = "Small phone", showBackground = true, widthDp = 320, heightDp = 900)
@Composable
private fun PreviewSmallPhone() = HomePreviewFrame(HomeSamples.reviewDay)

@Preview(name = "Tablet", showBackground = true, device = Devices.PIXEL_TABLET)
@Composable
private fun PreviewTablet() = HomePreviewFrame(HomeSamples.reviewDay)
