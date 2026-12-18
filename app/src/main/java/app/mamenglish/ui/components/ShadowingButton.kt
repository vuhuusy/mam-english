package app.mamenglish.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.settings.Accent
import app.mamenglish.domain.practice.Shadowing
import app.mamenglish.ui.theme.Feedback
import kotlin.math.roundToInt

/**
 * Shadowing: listen to the model, then say it aloud; the system speech recogniser transcribes
 * and we score word-level overlap. Uses the RecognizerIntent UI, so no RECORD_AUDIO permission
 * and no audio ever reaches our code. It checks intelligibility, not phoneme-level accuracy.
 */
@Composable
fun ShadowingButton(target: String, modifier: Modifier = Modifier) {
    val accent = LocalSettings.current.accent
    var heard by rememberSaveable(target) { mutableStateOf<String?>(null) }
    var unavailable by rememberSaveable { mutableStateOf(false) }
    val sound = LocalSound.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        sound?.release()
        if (result.resultCode == Activity.RESULT_OK) {
            heard = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.maxByOrNull { Shadowing.score(target, it) }
                .orEmpty()
        }
    }
    val prompt = stringResource(R.string.shadow_prompt, target)

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(onClick = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (accent == Accent.UK) "en-GB" else "en-US")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            }
            try {
                sound?.hold() // keep the microphone free of our own music
                launcher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                sound?.release()
                unavailable = true
            }
        }) {
            Icon(Icons.Rounded.Mic, contentDescription = null)
            Text(stringResource(R.string.shadow_action), Modifier.padding(start = 6.dp))
        }
        when {
            unavailable -> Text(
                stringResource(R.string.shadow_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            heard != null -> {
                val score = (Shadowing.score(target, heard!!) * 100).roundToInt()
                Text(
                    stringResource(R.string.shadow_result, heard!!.ifBlank { "…" }, score),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (score >= 80) Feedback.correct else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
