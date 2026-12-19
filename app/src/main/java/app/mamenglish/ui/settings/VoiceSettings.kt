package app.mamenglish.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.mamenglish.MamApp
import app.mamenglish.R
import app.mamenglish.data.settings.Accent
import app.mamenglish.data.voice.VoicePacks
import app.mamenglish.ui.theme.Space

/**
 * Natural voice packs (one per accent) and the system voice used for anything a pack doesn't
 * cover. The pack for the selected accent is listed first.
 */
@Composable
fun VoiceSettings(selected: Accent, onPreview: (Accent) -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as MamApp).container
    val packs = container.voicePacks
    val systemVoices by container.speaker.systemVoices.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(
            stringResource(R.string.voice_pack_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(selected, Accent.entries.first { it != selected }).forEach { accent ->
            PackRow(accent, packs, isSelected = accent == selected, onPreview = { onPreview(accent) })
        }
        val system = systemVoices[selected]
        Text(
            when {
                system == null -> stringResource(R.string.voice_system_missing)
                system.highQuality -> stringResource(R.string.voice_system_good)
                else -> stringResource(R.string.voice_system_basic)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (system == null || !system.highQuality) {
            TextButton(onClick = {
                try {
                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: ActivityNotFoundException) {
                    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }) { Text(stringResource(R.string.voice_system_open)) }
        }
    }
}

@Composable
private fun PackRow(accent: Accent, packs: VoicePacks, isSelected: Boolean, onPreview: () -> Unit) {
    val state by packs.state(accent).collectAsState()
    val name = stringResource(if (accent == Accent.US) R.string.voice_pack_us else R.string.voice_pack_uk)
    Surface(shape = MaterialTheme.shapes.large, color = if (isSelected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when (val s = state) {
                            is VoicePacks.State.Ready -> stringResource(R.string.voice_pack_ready, s.bytes / 1_000_000)
                            is VoicePacks.State.Downloading -> stringResource(R.string.voice_pack_downloading)
                            is VoicePacks.State.Failed -> stringResource(if (s.network) R.string.voice_pack_failed_network else R.string.voice_pack_failed)
                            VoicePacks.State.NotInstalled -> stringResource(R.string.voice_pack_size, VoicePacks.APPROX_MB)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(Space.sm))
                when (state) {
                    is VoicePacks.State.Ready -> {
                        TextButton(onClick = onPreview) { Text(stringResource(R.string.voice_preview)) }
                        TextButton(onClick = { packs.delete(accent) }) { Text(stringResource(R.string.action_delete)) }
                    }
                    is VoicePacks.State.Downloading -> TextButton(onClick = { packs.cancel(accent) }) { Text(stringResource(R.string.action_cancel)) }
                    else -> if (isSelected) {
                        Button(onClick = { packs.download(accent) }) { Text(stringResource(R.string.voice_pack_download)) }
                    } else {
                        OutlinedButton(onClick = { packs.download(accent) }) { Text(stringResource(R.string.voice_pack_download)) }
                    }
                }
            }
            (state as? VoicePacks.State.Downloading)?.let { d ->
                Spacer(Modifier.height(Space.sm))
                if (d.progress != null) LinearProgressIndicator(progress = { d.progress }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
