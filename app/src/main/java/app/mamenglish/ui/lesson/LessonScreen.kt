package app.mamenglish.ui.lesson

import app.mamenglish.ui.components.uiLang
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.SentencePattern
import app.mamenglish.ui.components.ExampleBlock
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.ShadowingButton
import app.mamenglish.ui.components.WordCard
import app.mamenglish.ui.exercise.ExerciseView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonScreen(onClose: () -> Unit, vm: LessonViewModel = viewModel(factory = LessonViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) }
                },
                title = {
                    Column {
                        Text(state.lesson?.title?.pick(uiLang()).orEmpty(), style = MaterialTheme.typography.titleMedium)
                        state.vocabLevel?.let { lv ->
                            Text(
                                if (lv.isEmpty()) stringResource(R.string.lesson_vocab_all) else stringResource(R.string.lesson_vocab_level, lv),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state.unitTitle?.let {
                            Text(it.pick(uiLang()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val progress = when (state.phase) {
                LessonPhase.Learn -> (state.learnIndex + 1f) / state.words.size.coerceAtLeast(1) * 0.4f
                LessonPhase.Practice -> 0.4f + 0.6f * state.practiceDone / state.practiceTotal.coerceAtLeast(1)
                LessonPhase.Saving, LessonPhase.Summary -> 1f
                else -> 0f
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state.phase) {
                    LessonPhase.Loading, LessonPhase.Saving ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    LessonPhase.Error ->
                        Text(stringResource(R.string.error_generic), Modifier.align(Alignment.Center))
                    LessonPhase.Intro -> state.lesson?.pattern?.let { PatternIntro(it, vm::startLearning) }
                    LessonPhase.Learn -> LearnStep(state, onNext = vm::nextCard, onPrev = vm::previousCard)
                    LessonPhase.Practice -> state.exercise?.let { ex ->
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                            ExerciseView(ex, onChoose = vm::choose, onType = vm::type, onContinue = vm::continueAfterAnswer)
                        }
                    }
                    LessonPhase.Summary -> Summary(state, onClose)
                    LessonPhase.NothingNew -> Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.vocab_all_learned), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onClose) { Text(stringResource(R.string.action_done)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternIntro(pattern: SentencePattern, onStart: () -> Unit) {
    val lang = LocalSettings.current.explainLang
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.lesson_pattern_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Text(
                pattern.structure,
                Modifier.padding(20.dp).fillMaxWidth(),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        }
        Text(pattern.explanation.pick(lang), style = MaterialTheme.typography.bodyLarge)
        pattern.examples.forEach { ExampleBlock(it.en, it.vi) }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lesson_start_words)) }
    }
}

@Composable
private fun LearnStep(state: LessonUiState, onNext: () -> Unit, onPrev: () -> Unit) {
    val word = state.words.getOrNull(state.learnIndex) ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(
            stringResource(R.string.lesson_word_counter, state.learnIndex + 1, state.words.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        AnimatedContent(
            targetState = word,
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
            label = "wordCard",
        ) { w ->
            Column {
                WordCard(w)
                Spacer(Modifier.height(16.dp))
                ShadowingButton(w.example.en.ifBlank { w.text })
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onPrev, enabled = state.learnIndex > 0, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_back))
            }
            Button(onClick = onNext, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (state.learnIndex == state.words.lastIndex) R.string.lesson_start_practice else R.string.action_next,
                    ),
                )
            }
        }
    }
}

@Composable
private fun Summary(state: LessonUiState, onClose: () -> Unit) {
    val sound = LocalSound.current
    LaunchedEffect(Unit) { sound?.play(SoundManager.Effect.Complete) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.height(72.dp).fillMaxWidth(),
        )
        Text(stringResource(R.string.lesson_done_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.lesson_done_score, state.scorePercent), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            pluralStringResource(R.plurals.lesson_done_body, state.words.size, state.words.size),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
    }
}
