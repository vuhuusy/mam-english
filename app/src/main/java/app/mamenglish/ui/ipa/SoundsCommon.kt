package app.mamenglish.ui.ipa

import app.mamenglish.platform.SLOW_FACTOR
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
    return { text, slow -> speaker?.speak(text, Accent.US, if (slow) s.speechRate * SLOW_FACTOR else s.speechRate) }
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

private val PLACE = mapOf(
    "bilabial" to R.string.place_bilabial, "labiodental" to R.string.place_labiodental, "dental" to R.string.place_dental,
    "alveolar" to R.string.place_alveolar, "postalveolar" to R.string.place_postalveolar, "palatal" to R.string.place_palatal,
    "velar" to R.string.place_velar, "labial-velar" to R.string.place_labial_velar, "glottal" to R.string.place_glottal,
)
private val MANNER = mapOf(
    "plosive" to R.string.manner_plosive, "fricative" to R.string.manner_fricative, "affricate" to R.string.manner_affricate,
    "nasal" to R.string.manner_nasal, "lateral" to R.string.manner_lateral, "approximant" to R.string.manner_approximant,
)
private val HEIGHT = mapOf(
    "close" to R.string.height_close, "near-close" to R.string.height_near_close, "close-mid" to R.string.height_close_mid,
    "mid" to R.string.height_mid, "open-mid" to R.string.height_open_mid, "near-open" to R.string.height_near_open, "open" to R.string.height_open,
)
private val BACK = mapOf(
    "front" to R.string.back_front, "near-front" to R.string.back_near_front, "central" to R.string.back_central,
    "near-back" to R.string.back_near_back, "back" to R.string.back_back,
)

/** Classification chips in the interface language, e.g. "Consonant · place: teeth · fricative · voiceless". */
@Composable
fun classification(c: PhonemeClass): List<String> = when (c.type) {
    "consonant" -> listOfNotNull(
        stringResource(R.string.cls_consonant),
        PLACE[c.place]?.let { stringResource(R.string.cls_place, stringResource(it)) },
        MANNER[c.manner]?.let { stringResource(it) },
        c.voiced?.let { stringResource(if (it) R.string.ipa_voiced else R.string.ipa_voiceless) },
    )
    "diphthong" -> listOf(stringResource(R.string.cls_diphthong), stringResource(R.string.cls_glide, c.start.orEmpty(), c.end.orEmpty()))
    else -> listOfNotNull(
        stringResource(if (c.tense) R.string.cls_vowel_long else R.string.cls_vowel_short),
        HEIGHT[c.height]?.let { stringResource(it) },
        BACK[c.backness]?.let { stringResource(it) },
        stringResource(if (c.rounded == true) R.string.cls_rounded else R.string.cls_unrounded),
        if (c.rhotic) stringResource(R.string.cls_rhotic) else null,
    )
}

/** Articulator names for diagram labels and chips (diagram data carries positions, not text). */
@Composable
fun partLabel(key: String, fallback: String): String = PART_LABELS[key]?.let { stringResource(it) } ?: fallback

private val PART_LABELS = mapOf(
    "lips" to R.string.part_lips, "teeth" to R.string.part_teeth, "alveolar" to R.string.part_alveolar,
    "hardPalate" to R.string.part_hard_palate, "velum" to R.string.part_velum, "tongueTip" to R.string.part_tongue_tip,
    "tongueBody" to R.string.part_tongue_body, "tongueBack" to R.string.part_tongue_back, "nasal" to R.string.part_nasal,
    "larynx" to R.string.part_larynx,
)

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
