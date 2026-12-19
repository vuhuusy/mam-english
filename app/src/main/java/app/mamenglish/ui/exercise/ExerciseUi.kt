package app.mamenglish.ui.exercise

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import app.mamenglish.platform.SoundManager
import app.mamenglish.ui.components.LocalSound
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.content.Word
import app.mamenglish.domain.practice.Exercise
import app.mamenglish.domain.practice.ExerciseType
import app.mamenglish.domain.practice.Grader
import app.mamenglish.ui.components.ExampleBlock
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.rememberSpeak
import app.mamenglish.ui.theme.Feedback
import app.mamenglish.ui.theme.IpaStyle
import app.mamenglish.ui.theme.WordStyle

/** Everything the UI needs to render one exercise. Produced by the lesson/review ViewModels. */
data class ExerciseState(
    val exercise: Exercise,
    val target: Word,
    val options: List<Word>,
    val startedAtMs: Long,
    val answer: AnswerState? = null,
)

data class AnswerState(
    val correct: Boolean,
    val nearMiss: Boolean,
    val chosenId: String? = null,
    val typed: String? = null,
)

/** Pure answer evaluation shared by lesson and review flows. */
object AnswerChecker {
    fun choose(state: ExerciseState, optionId: String) =
        AnswerState(correct = optionId == state.target.id, nearMiss = false, chosenId = optionId)

    fun type(state: ExerciseState, text: String): AnswerState = when (Grader.checkTyping(state.target.text, text)) {
        Grader.TypingResult.Exact -> AnswerState(correct = true, nearMiss = false, typed = text)
        Grader.TypingResult.NearMiss -> AnswerState(correct = true, nearMiss = true, typed = text)
        Grader.TypingResult.Wrong -> AnswerState(correct = false, nearMiss = false, typed = text)
    }
}

@Composable
fun ExerciseView(
    state: ExerciseState,
    onChoose: (String) -> Unit,
    onType: (String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lang = LocalSettings.current.explainLang
    val speak = rememberSpeak()
    val type = state.exercise.type

    // Audio-first prompts play automatically; hearing the word is part of the task.
    LaunchedEffect(state.exercise) {
        if (type == ExerciseType.ListeningChoice || type == ExerciseType.MeaningChoice) speak(state.target.text, false)
    }
    // After answering, always reinforce the correct form by sound (dual coding: form + sound + meaning).
    val sound = LocalSound.current
    val effects = LocalSettings.current.soundEffects
    LaunchedEffect(state.answer != null) {
        val answer = state.answer ?: return@LaunchedEffect
        sound?.play(if (answer.correct) SoundManager.Effect.Correct else SoundManager.Effect.Wrong)
        if (type != ExerciseType.MeaningChoice) {
            if (effects) delay(450) // let the chime finish before the word is spoken
            speak(state.target.text, false)
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(
                when (type) {
                    ExerciseType.MeaningChoice -> R.string.ex_prompt_meaning
                    ExerciseType.ListeningChoice -> R.string.ex_prompt_listening
                    ExerciseType.WordChoice -> R.string.ex_prompt_word
                    ExerciseType.Typing -> R.string.ex_prompt_typing
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // Prompt
        when (type) {
            ExerciseType.MeaningChoice -> {
                Text(state.target.text, style = WordStyle, color = MaterialTheme.colorScheme.primary)
                Text(state.target.ipa, style = IpaStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ReplayButton { speak(state.target.text, false) }
            }
            ExerciseType.ListeningChoice -> {
                FilledIconButton(
                    onClick = { speak(state.target.text, false) },
                    modifier = Modifier.size(96.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = stringResource(R.string.cd_listen), modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(8.dp))
                ReplayButton(slow = true) { speak(state.target.text, true) }
            }
            ExerciseType.WordChoice, ExerciseType.Typing -> {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Text(
                        state.target.meaning.pick(lang),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                Text(
                    "(${state.target.partOfSpeech})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))

        // Response
        if (type == ExerciseType.Typing) {
            TypingInput(state, onType)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.options.forEach { option ->
                    OptionCard(
                        text = if (type == ExerciseType.MeaningChoice) option.meaning.pick(lang) else option.text,
                        isCorrectOption = option.id == state.target.id,
                        isChosen = state.answer?.chosenId == option.id,
                        answered = state.answer != null,
                        onClick = { onChoose(option.id) },
                    )
                }
            }
        }

        AnimatedVisibility(visible = state.answer != null) {
            state.answer?.let { AnswerFeedback(state.target, it, onContinue) }
        }
    }
}

@Composable
private fun ReplayButton(slow: Boolean = false, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) {
        Text(stringResource(if (slow) R.string.ex_listen_slow else R.string.ex_listen_again))
    }
}

@Composable
private fun OptionCard(text: String, isCorrectOption: Boolean, isChosen: Boolean, answered: Boolean, onClick: () -> Unit) {
    val target = when {
        answered && isCorrectOption -> Feedback.correct
        answered && isChosen -> Feedback.wrong
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val border by animateColorAsState(target, label = "optionBorder")
    OutlinedCard(
        onClick = onClick,
        enabled = !answered,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(if (answered && (isCorrectOption || isChosen)) 2.dp else 1.dp, border),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (answered && isCorrectOption) Icon(Icons.Rounded.CheckCircle, null, tint = Feedback.correct)
            if (answered && isChosen && !isCorrectOption) Icon(Icons.Rounded.Cancel, null, tint = Feedback.wrong)
        }
    }
}

@Composable
private fun TypingInput(state: ExerciseState, onType: (String) -> Unit) {
    var text by rememberSaveable(state.exercise) { mutableStateOf("") }
    val answered = state.answer != null
    val submit = { if (text.isNotBlank() && !answered) onType(text) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        enabled = !answered,
        singleLine = true,
        label = { Text(pluralStringResource(R.plurals.ex_type_hint, state.target.text.length, state.target.text.length)) },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        modifier = Modifier.fillMaxWidth(),
    )
    if (!answered) {
        Spacer(Modifier.height(12.dp))
        Button(onClick = submit, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_check))
        }
    }
}

@Composable
private fun AnswerFeedback(target: Word, answer: AnswerState, onContinue: () -> Unit) {
    val lang = LocalSettings.current.explainLang
    val color = if (answer.correct) Feedback.correct else Feedback.wrong
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(
            stringResource(
                when {
                    answer.nearMiss -> R.string.ex_near_miss
                    answer.correct -> R.string.ex_correct
                    else -> R.string.ex_wrong
                },
            ),
            style = MaterialTheme.typography.titleLarge,
            color = color,
        )
        Text(
            "${target.text}  ${target.ipa}  —  ${target.meaning.pick(lang)}",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        ExampleBlock(target.example.en, target.example.vi)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_continue))
        }
    }
}
