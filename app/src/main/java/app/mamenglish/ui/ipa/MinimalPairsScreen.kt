package app.mamenglish.ui.ipa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.ui.components.rememberSpeak
import app.mamenglish.ui.theme.Feedback
import app.mamenglish.ui.theme.IpaStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimalPairsScreen(onBack: () -> Unit, vm: MinimalPairsViewModel = viewModel(factory = MinimalPairsViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val speak = rememberSpeak()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ipa_minimal_pairs)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.finished) {
                Spacer(Modifier.height(48.dp))
                Text(stringResource(R.string.pairs_done, state.score, state.total), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = vm::restart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_again)) }
                TextButton(onClick = onBack) { Text(stringResource(R.string.action_done)) }
                return@Column
            }
            val round = state.round ?: return@Column
            LaunchedEffect(state.index, round.pair) { speak(round.spoken, false) }

            LinearProgressIndicator(progress = { (state.index + 1f) / state.total }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(round.pair.contrast, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(32.dp))
            FilledIconButton(onClick = { speak(round.spoken, false) }, modifier = Modifier.size(96.dp)) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.cd_listen), Modifier.size(48.dp))
            }
            TextButton(onClick = { speak(round.spoken, true) }) { Text(stringResource(R.string.ex_listen_slow)) }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.pairs_prompt), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PairOption(round.pair.a, round.pair.ipaA, isA = true, round = round, onClick = { vm.choose(true) }, modifier = Modifier.weight(1f))
                PairOption(round.pair.b, round.pair.ipaB, isA = false, round = round, onClick = { vm.choose(false) }, modifier = Modifier.weight(1f))
            }
            if (round.chosenA != null) {
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(if (round.correct) R.string.ex_correct else R.string.ex_wrong),
                    color = if (round.correct) Feedback.correct else Feedback.wrong,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.pairs_tap_to_compare), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Button(onClick = vm::next, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_continue)) }
            }
        }
    }
}

@Composable
private fun PairOption(word: String, ipa: String, isA: Boolean, round: PairRound, onClick: () -> Unit, modifier: Modifier) {
    val speak = rememberSpeak()
    val answered = round.chosenA != null
    val color = when {
        answered && round.spokenIsA == isA -> Feedback.correct
        answered && round.chosenA == isA -> Feedback.wrong
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    OutlinedCard(
        // After answering, tapping a card plays that word so the learner can compare both sounds.
        onClick = { if (answered) speak(word, true) else onClick() },
        modifier = modifier,
        border = BorderStroke(if (answered) 2.dp else 1.dp, color),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(word, style = MaterialTheme.typography.headlineSmall)
            Text(ipa, style = IpaStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
