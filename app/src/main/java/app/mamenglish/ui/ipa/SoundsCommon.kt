package app.mamenglish.ui.ipa

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.content.LessonExample
import app.mamenglish.data.content.PhonemeCategory
import app.mamenglish.data.content.PhonemeClass
import app.mamenglish.data.settings.Accent
import app.mamenglish.domain.phonics.IpaText
import app.mamenglish.domain.phonics.PhonemeStatus
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.LocalSpeaker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Sounds module always speaks with the US voice: every transcription follows General American,
 * and hearing a British vowel next to a US symbol would teach the wrong mapping.
 */
@Composable
fun rememberSpeakUs(): (text: String, slow: Boolean) -> Unit {
    val speaker = LocalSpeaker.current
    val s = LocalSettings.current
    return { text, slow -> speaker?.speak(text, Accent.US, if (slow) s.speechRate * 0.6f else s.speechRate) }
}

/** Plays [text] [times] times with a pause, for listen-and-repeat. */
@Composable
fun rememberRepeat(): (text: String, times: Int) -> Unit {
    val speak = rememberSpeakUs()
    val scope = rememberCoroutineScope()
    return { text, times ->
        scope.launch {
            repeat(times) {
                speak(text, false)
                delay(1600L + text.length * 60L)
            }
        }
    }
}

@Composable
fun statusColor(status: PhonemeStatus): Color = when (status) {
    PhonemeStatus.NotStarted -> MaterialTheme.colorScheme.outlineVariant
    PhonemeStatus.Learning -> Color(0xFFE0A526)
    PhonemeStatus.Mastered -> Color(0xFF2E9E62)
    PhonemeStatus.NeedsRevision -> MaterialTheme.colorScheme.error
}

@Composable
fun statusLabel(status: PhonemeStatus): String = stringResource(
    when (status) {
        PhonemeStatus.NotStarted -> R.string.status_not_started
        PhonemeStatus.Learning -> R.string.status_learning
        PhonemeStatus.Mastered -> R.string.status_mastered
        PhonemeStatus.NeedsRevision -> R.string.status_revision
    },
)

@Composable
fun StatusDot(status: PhonemeStatus, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(statusColor(status), CircleShape))
}

fun categoryLabel(c: PhonemeCategory) = when (c) {
    PhonemeCategory.ShortVowel -> R.string.ipa_short_vowels
    PhonemeCategory.LongVowel -> R.string.ipa_long_vowels
    PhonemeCategory.Diphthong -> R.string.ipa_diphthongs
    PhonemeCategory.Consonant -> R.string.ipa_consonants
}

private val PLACE_VI = mapOf(
    "bilabial" to "hai môi", "labiodental" to "môi – răng", "dental" to "răng (lưỡi giữa hai răng)",
    "alveolar" to "lợi (chân răng trên)", "postalveolar" to "sau lợi", "palatal" to "vòm cứng",
    "velar" to "vòm mềm", "labial-velar" to "môi – vòm mềm", "glottal" to "thanh hầu",
)
private val MANNER_VI = mapOf(
    "plosive" to "âm tắc (bật)", "fricative" to "âm xát", "affricate" to "âm tắc – xát", "nasal" to "âm mũi",
    "lateral" to "âm bên", "approximant" to "âm tiếp cận (lướt)",
)
private val HEIGHT_VI = mapOf(
    "close" to "lưỡi cao (khép)", "near-close" to "lưỡi gần cao", "close-mid" to "lưỡi nửa cao",
    "mid" to "lưỡi giữa", "open-mid" to "lưỡi nửa thấp", "near-open" to "lưỡi gần thấp", "open" to "lưỡi thấp (mở)",
)
private val BACK_VI = mapOf(
    "front" to "trước", "near-front" to "gần trước", "central" to "giữa", "near-back" to "gần sau", "back" to "sau",
)

/** Vietnamese classification line, e.g. "Phụ âm · răng · âm xát · vô thanh". */
fun classificationVi(c: PhonemeClass): List<String> = when (c.type) {
    "consonant" -> listOfNotNull(
        "Phụ âm",
        PLACE_VI[c.place]?.let { "vị trí: $it" },
        MANNER_VI[c.manner],
        c.voiced?.let { if (it) "hữu thanh" else "vô thanh" },
    )
    "diphthong" -> listOf("Nguyên âm đôi", "trượt từ /${c.start}/ sang /${c.end}/")
    else -> listOfNotNull(
        "Nguyên âm" + if (c.tense) " dài (căng)" else " ngắn",
        HEIGHT_VI[c.height],
        BACK_VI[c.backness]?.let { "phần $it của lưỡi" },
        if (c.rounded == true) "tròn môi" else "không tròn môi",
        if (c.rhotic) "có màu r (cong lưỡi)" else null,
    )
}

/** The example word with the letters spelling the target sound highlighted. */
fun highlightedWord(e: LessonExample, color: Color): AnnotatedString = buildAnnotatedString {
    append(e.word.substring(0, e.from))
    withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
        append(e.word.substring(e.from, e.to))
    }
    append(e.word.substring(e.to))
}

/** A transcription with every occurrence of [target] highlighted. */
fun highlightedIpa(ipa: String, target: String, symbols: Collection<String>, color: Color): AnnotatedString = buildAnnotatedString {
    val spans = IpaText.spans(ipa, symbols).filter { it.second == target }.map { it.first }
    var i = 0
    for (r in spans) {
        append(ipa.substring(i, r.first))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(ipa.substring(r.first, r.last + 1)) }
        i = r.last + 1
    }
    append(ipa.substring(i))
}
