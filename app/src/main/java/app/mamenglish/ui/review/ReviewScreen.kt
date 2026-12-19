package app.mamenglish.ui.review

import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Style
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import app.mamenglish.platform.SoundManager
import app.mamenglish.ui.components.LocalSound
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import androidx.compose.ui.platform.LocalContext
import app.mamenglish.ui.components.formatDue
import app.mamenglish.ui.exercise.ExerciseView
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(vm: ReviewViewModel = viewModel(factory = ReviewViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refreshIfIdle()
        onPauseOrDispose { }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.review_title)) }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state.phase) {
                ReviewPhase.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ReviewPhase.Ready -> ReadyToStart(state, onChoose = vm::chooseSize, onStart = vm::start)
                ReviewPhase.Empty -> EmptyOrDone(
                    title = stringResource(R.string.review_empty_title),
                    body = stringResource(R.string.review_empty_body),
                    nextDue = state.nextDue,
                )
                ReviewPhase.Done -> {
                    val sound = LocalSound.current
                    LaunchedEffect(Unit) { sound?.play(SoundManager.Effect.Complete) }
                    EmptyOrDone(
                        title = stringResource(R.string.review_done_title),
                        body = stringResource(R.string.review_done_body, state.correct, state.done),
                        nextDue = state.nextDue,
                    )
                }
                ReviewPhase.Active -> Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Text(
                        "${state.done}/${state.total}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    state.exercise?.let { ex ->
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                            ExerciseView(ex, onChoose = vm::choose, onType = vm::type, onContinue = vm::continueAfterAnswer)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyToStart(state: ReviewUiState, onChoose: (Int) -> Unit, onStart: () -> Unit) {
    val effective = if (state.sessionSize <= 0) state.dueCount else minOf(state.sessionSize, state.dueCount)
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Style, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text(pluralStringResource(R.plurals.review_due_count, state.dueCount, state.dueCount), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.review_session_size), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            ReviewViewModel.SESSION_SIZES.forEach { n ->
                FilterChip(
                    selected = state.sessionSize == n,
                    onClick = { onChoose(n) },
                    label = { Text(if (n == 0) stringResource(R.string.review_size_all) else n.toString()) },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text(pluralStringResource(R.plurals.review_start, effective, effective))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.review_size_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyOrDone(title: String, body: String, nextDue: Instant?) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.TaskAlt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (nextDue != null) {
            Spacer(Modifier.height(16.dp))
            val relative = formatDue(LocalContext.current.resources, nextDue.toEpochMilli(), System.currentTimeMillis())
            Text(
                stringResource(R.string.review_next_due, relative),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
