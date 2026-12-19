package app.mamenglish.ui.components

import app.mamenglish.platform.SLOW_FACTOR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.content.Word
import app.mamenglish.data.settings.UserSettings
import app.mamenglish.platform.SoundManager
import app.mamenglish.platform.Speaker
import app.mamenglish.ui.theme.IpaStyle
import app.mamenglish.ui.theme.WordStyle

val LocalSettings = staticCompositionLocalOf { UserSettings() }
val LocalSpeaker = staticCompositionLocalOf<Speaker?> { null }
val LocalSound = staticCompositionLocalOf<SoundManager?> { null }

/**
 * The interface language as a [ExplainLang], for bilingual labels stored in content (course unit and
 * lesson titles, category names). Explanations of learning content use the separate
 * explanation-language setting instead.
 */
@Composable
fun uiLang(): ExplainLang =
    if (LocalConfiguration.current.locales.let { !it.isEmpty && it[0].language == "vi" }) ExplainLang.VI else ExplainLang.EN

/** Returns a speak function bound to the user's accent and rate preferences. */
@Composable
fun rememberSpeak(): (text: String, slow: Boolean) -> Unit {
    val speaker = LocalSpeaker.current
    val s = LocalSettings.current
    return { text, slow -> speaker?.speak(text, s.accent, if (slow) s.speechRate * SLOW_FACTOR else s.speechRate) }
}

@Composable
fun SpeakButtons(text: String, modifier: Modifier = Modifier, showSlow: Boolean = true) {
    val speak = rememberSpeak()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(onClick = { speak(text, false) }) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = stringResource(R.string.cd_listen))
        }
        if (showSlow) {
            FilledTonalIconButton(onClick = { speak(text, true) }) {
                Icon(Icons.Rounded.SlowMotionVideo, contentDescription = stringResource(R.string.cd_listen_slow))
            }
        }
    }
}

/** Full word presentation: headword, IPA, part of speech, meaning in the chosen language, example. */
@Composable
fun WordCard(word: Word, modifier: Modifier = Modifier, showOtherLanguage: Boolean = true) {
    val lang = LocalSettings.current.explainLang
    val other = if (lang == ExplainLang.VI) ExplainLang.EN else ExplainLang.VI
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Sentences and proverbs are long: scale the headline down so they stay readable.
            Text(
                word.text,
                style = if (word.text.length > 18) MaterialTheme.typography.headlineSmall else WordStyle,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            if (word.ipa.isNotBlank()) {
                Text(word.ipa, style = IpaStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            if (word.partOfSpeech.isNotBlank()) Pill(word.partOfSpeech)
            Spacer(Modifier.height(12.dp))
            SpeakButtons(word.text)
            Spacer(Modifier.height(16.dp))
            Text(word.meaning.pick(lang), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (showOtherLanguage && word.meaning.pick(other) != word.meaning.pick(lang)) {
                Text(
                    word.meaning.pick(other),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (word.example.en.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                ExampleBlock(en = word.example.en, vi = word.example.vi)
            }
        }
    }
}

@Composable
fun ExampleBlock(en: String, vi: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(en, style = MaterialTheme.typography.bodyLarge)
                if (vi.isNotBlank()) {
                    Text(vi, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SpeakButtons(en, showSlow = true)
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
fun StatTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
