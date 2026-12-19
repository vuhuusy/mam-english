package app.mamenglish.ui.vocab

import app.mamenglish.ui.components.SubmitAnswerButton
import app.mamenglish.ui.components.AnswerOption
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.mamenglish.R
import app.mamenglish.container
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.VocabExtrasRepository
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.domain.practice.Grader
import app.mamenglish.domain.srs.Rating
import app.mamenglish.domain.vocab.Blank
import app.mamenglish.domain.vocab.PracticePlanner
import app.mamenglish.domain.vocab.PracticeWord
import app.mamenglish.domain.vocab.SentenceIssue
import app.mamenglish.domain.vocab.VocabActivity
import app.mamenglish.domain.vocab.VocabTask
import app.mamenglish.platform.SoundManager
import app.mamenglish.ui.components.LocalSound
import app.mamenglish.ui.components.rememberSpeak
import app.mamenglish.ui.navigation.VocabPracticeRoute
import app.mamenglish.ui.theme.Feedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Outcome of one task; [rating] is null for ungraded tasks (sentence writing). */
data class TaskResult(val correct: Boolean, val rating: Rating?)

data class PracticeState(
    val loading: Boolean = true,
    val tasks: List<VocabTask> = emptyList(),
    val index: Int = 0,
    /** Answer chosen/typed for the current task, or the recall self-rating. */
    val result: TaskResult? = null,
    val chosen: String? = null,
    val revealed: Set<String> = emptySet(),
    val results: Map<Int, TaskResult> = emptyMap(),
    val finished: Boolean = false,
) {
    val task get() = tasks.getOrNull(index)
}

/**
 * Multi-activity vocabulary practice. Every word's activities in one session are folded into a single
 * FSRS review (weakest result wins), while each activity is logged with its dimension, so
 * per-dimension accuracy can be shown without multiplying review cards.
 */
class VocabPracticeViewModel(
    saved: SavedStateHandle,
    private val vocab: VocabRepository,
    private val extras: VocabExtrasRepository,
    private val study: StudyRepository,
) : ViewModel() {
    private val ids = saved.toRoute<VocabPracticeRoute>().ids.split(',').filter { it.isNotBlank() }
    private val _state = MutableStateFlow(PracticeState())
    val state: StateFlow<PracticeState> = _state.asStateFlow()
    private var startedAt = System.currentTimeMillis()

    init {
        start()
    }

    fun start() {
        viewModelScope.launch {
            val items = vocab.items(ids.take(MAX_WORDS))
            val words = items.map { item ->
                val (sameTopic, wider) = vocab.neighbourIds(item.id)
                val neighbours = vocab.items((sameTopic + wider).distinct().take(12)).map { it.text to it.meaningVi }
                PracticeWord(
                    id = item.id,
                    text = item.text,
                    meaningVi = item.meaningVi,
                    exampleEn = item.exampleEn,
                    exampleVi = item.exampleVi,
                    neighbours = neighbours,
                    confusable = extras.confusables(item.text).flatMap { c -> c.exercises.map { Blank(it.sentence, it.answer, it.options, it.vi, it.why) } }
                        .filter { b -> b.options.any { it.equals(item.text, true) } || b.answer.lowercase().startsWith(item.text.lowercase().take(3)) },
                    wordForm = extras.family(item.text)?.exercises.orEmpty().map { Blank(it.sentence, it.answer, it.options, it.vi) },
                    sentences = extras.collocations(item.text).map { it.en to it.exVi },
                )
            }
            val perWord = if (words.size == 1) 5 else 3
            startedAt = System.currentTimeMillis()
            _state.value = PracticeState(loading = false, tasks = PracticePlanner().plan(words, perWord))
        }
    }

    fun reveal(part: String) = _state.update { it.copy(revealed = it.revealed + part) }

    /** Active recall: the learner grades themselves; this is the FSRS rating for that attempt. */
    fun selfRate(rating: Rating) = finishTask(TaskResult(rating != Rating.Again, rating), null)

    fun choose(option: String) {
        val t = _state.value.task ?: return
        if (_state.value.result != null) return
        val ok = option == t.answer
        finishTask(TaskResult(ok, if (ok) Rating.Good else Rating.Again), option)
    }

    fun type(text: String) {
        val t = _state.value.task ?: return
        if (_state.value.result != null) return
        val r = better(Grader.checkTyping(t.answer, text), Grader.checkTyping(t.word, text))
        val rating = when (r) {
            Grader.TypingResult.Exact -> Rating.Good
            Grader.TypingResult.NearMiss -> Rating.Hard
            Grader.TypingResult.Wrong -> Rating.Again
        }
        finishTask(TaskResult(rating != Rating.Again, rating), text)
    }

    fun submitSentence(text: String) = finishTask(TaskResult(PracticePlanner.checkSentence(text, _state.value.task?.word.orEmpty()).isEmpty(), null), text)

    private fun finishTask(r: TaskResult, chosen: String?) = _state.update {
        it.copy(result = r, chosen = chosen, results = it.results + (it.index to r))
    }

    fun next() {
        val s = _state.value
        if (s.index + 1 < s.tasks.size) {
            _state.update { it.copy(index = it.index + 1, result = null, chosen = null, revealed = emptySet()) }
        } else {
            _state.update { it.copy(finished = true) }
            save(s)
        }
    }

    private fun save(s: PracticeState) {
        val elapsed = System.currentTimeMillis() - startedAt
        viewModelScope.launch {
            s.tasks.indices.groupBy { s.tasks[it].wordId }.forEach { (wordId, idx) ->
                val graded = idx.mapNotNull { i -> s.results[i]?.rating?.let { s.tasks[i].activity.name to it } }
                if (graded.isEmpty()) return@forEach
                study.recordPractice(wordId, PracticePlanner.sessionRating(graded.map { it.second }), graded, elapsed / s.tasks.size * idx.size)
            }
        }
    }

    private fun better(a: Grader.TypingResult, b: Grader.TypingResult) = if (a.ordinal <= b.ordinal) a else b

    companion object {
        const val MAX_WORDS = 10
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabPracticeViewModel(createSavedStateHandle(), it.vocab, it.vocabExtras, it.study) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabPracticeScreen(onClose: () -> Unit, vm: VocabPracticeViewModel = viewModel(factory = VocabPracticeViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.practice_title)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val task = state.task
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.finished -> PracticeSummary(state, onClose)
                task == null -> Text(stringResource(R.string.vocab_item_missing), Modifier.align(Alignment.Center))
                else -> Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { (state.index + if (state.result != null) 1 else 0).toFloat() / state.tasks.size },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(activityLabel(task.activity), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        TaskBody(state, task, vm)
                        if (state.result != null && task.activity != VocabActivity.Recall) {
                            TaskFeedback(state, task)
                        }
                        if (state.result != null) {
                            Button(onClick = vm::next, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_continue)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun activityLabel(a: VocabActivity) = stringResource(
    when (a) {
        VocabActivity.Recall -> R.string.act_recall
        VocabActivity.Meaning -> R.string.act_meaning
        VocabActivity.Listening -> R.string.act_listening
        VocabActivity.Context -> R.string.act_context
        VocabActivity.FillBlank -> R.string.act_fill
        VocabActivity.WordForm -> R.string.act_form
        VocabActivity.Sentence -> R.string.act_sentence
    },
)

@Composable
private fun TaskBody(state: PracticeState, t: VocabTask, vm: VocabPracticeViewModel) {
    val speak = rememberSpeak()
    val sound = LocalSound.current
    LaunchedEffect(state.result) {
        val r = state.result ?: return@LaunchedEffect
        if (t.activity != VocabActivity.Recall && r.rating != null) sound?.play(if (r.correct) SoundManager.Effect.Correct else SoundManager.Effect.Wrong)
    }
    when (t.activity) {
        VocabActivity.Recall -> {
            Text(t.word, style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.recall_prompt), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.reveal("audio"); speak(t.word, false) }) { Text(stringResource(R.string.recall_reveal_audio)) }
                OutlinedButton(onClick = { vm.reveal("example") }, enabled = t.sentence != null) { Text(stringResource(R.string.recall_reveal_example)) }
            }
            if ("example" in state.revealed && t.sentence != null) {
                Text(highlightTarget(t.sentence, t.word, MaterialTheme.colorScheme.primary), style = MaterialTheme.typography.bodyLarge)
            }
            if ("meaning" !in state.revealed) {
                FilledTonalButton(onClick = { vm.reveal("meaning") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.recall_reveal_meaning)) }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(t.answer, style = MaterialTheme.typography.titleLarge)
                        t.translation?.let { Text(it, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                if (state.result == null) {
                    Text(stringResource(R.string.recall_rate), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(Rating.Again to R.string.rate_again, Rating.Hard to R.string.rate_hard, Rating.Good to R.string.rate_good, Rating.Easy to R.string.rate_easy)
                            .forEach { (r, label) -> OutlinedButton(onClick = { vm.selfRate(r) }, modifier = Modifier.weight(1f)) { Text(stringResource(label), maxLines = 1) } }
                    }
                }
            }
        }
        VocabActivity.Meaning -> {
            Text(t.word, style = MaterialTheme.typography.displaySmall)
            Options(state, t, vm)
        }
        VocabActivity.Listening -> {
            LaunchedEffect(t) { speak(t.word, false) }
            Text(stringResource(R.string.act_listening_prompt), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledIconButton(onClick = { speak(t.word, false) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen), Modifier.size(32.dp))
                }
            }
            Options(state, t, vm)
        }
        VocabActivity.Context, VocabActivity.WordForm -> {
            Text(t.sentence.orEmpty(), style = MaterialTheme.typography.headlineSmall)
            Options(state, t, vm)
        }
        VocabActivity.FillBlank -> {
            Text(t.sentence.orEmpty(), style = MaterialTheme.typography.headlineSmall)
            t.translation?.takeIf { it.isNotBlank() }?.let { Text(it, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium) }
            Text(pluralStringResource(R.plurals.fill_hint, t.answer.length, t.answer.first().toString(), t.answer.length), style = MaterialTheme.typography.labelLarge)
            var text by rememberSaveable(state.index) { mutableStateOf("") }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                enabled = state.result == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { vm.type(text) }),
            )
            if (state.result == null) Button(onClick = { vm.type(text) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_check)) }
        }
        VocabActivity.Sentence -> {
            Text(stringResource(R.string.sentence_prompt, t.word), style = MaterialTheme.typography.titleMedium)
            t.translation?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            var text by rememberSaveable(state.index) { mutableStateOf("") }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                enabled = state.result == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
            )
            if (state.result == null) Button(onClick = { vm.submitSentence(text) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_check)) }
        }
    }
}

@Composable
private fun Options(state: PracticeState, t: VocabTask, vm: VocabPracticeViewModel) {
    var selected by rememberSaveable(state.index) { mutableStateOf<String?>(null) }
    val answered = state.result != null
    t.options.forEach { o ->
        AnswerOption(
            selected = selected == o,
            answered = answered,
            isCorrect = o == t.answer,
            isChosen = o == state.chosen,
            onSelect = { selected = o },
        ) {
            Text(o, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
    }
    if (!answered) SubmitAnswerButton(enabled = selected != null, onClick = { selected?.let(vm::choose) })
}

@Composable
private fun TaskFeedback(state: PracticeState, t: VocabTask) {
    val r = state.result ?: return
    val accent = if (r.correct) Feedback.correct else Feedback.wrong
    Card(colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (t.activity == VocabActivity.Sentence) {
                val issues = PracticePlanner.checkSentence(state.chosen.orEmpty(), t.word)
                Text(stringResource(if (issues.isEmpty()) R.string.sentence_ok else R.string.sentence_check), style = MaterialTheme.typography.titleMedium, color = accent)
                issues.forEach { i ->
                    Text(
                        "• " + stringResource(
                            when (i) {
                                SentenceIssue.MissingWord -> R.string.sentence_missing_word
                                SentenceIssue.TooShort -> R.string.sentence_too_short
                                SentenceIssue.Capital -> R.string.sentence_capital
                                SentenceIssue.Punctuation -> R.string.sentence_punct
                            },
                            t.word,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(stringResource(R.string.sentence_no_ai), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text(stringResource(if (r.correct) R.string.drill_correct else R.string.drill_wrong), style = MaterialTheme.typography.titleMedium, color = accent)
            if (t.sentence != null) Text(t.sentence.replace("___", t.answer), style = MaterialTheme.typography.bodyLarge)
            else Text("${t.word} = ${t.answer.takeIf { it != t.word } ?: ""}".trimEnd(' ', '='), style = MaterialTheme.typography.bodyLarge)
            t.translation?.takeIf { it.isNotBlank() && t.activity != VocabActivity.Recall }?.let { Text(it, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium) }
            t.explanation?.takeIf { it.isNotBlank() }?.let { Text("💡 $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun PracticeSummary(state: PracticeState, onClose: () -> Unit) {
    val sound = LocalSound.current
    LaunchedEffect(Unit) { sound?.play(SoundManager.Effect.Complete) }
    val graded = state.results.values.filter { it.rating != null }
    val correct = graded.count { it.correct }
    val weak = state.tasks.indices.filter { state.results[it]?.correct == false }.map { state.tasks[it].word }.distinct()
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Rounded.TaskAlt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Text(stringResource(R.string.practice_score, correct, graded.size), style = MaterialTheme.typography.headlineSmall)
        if (weak.isNotEmpty()) Text(stringResource(R.string.practice_weak, weak.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.practice_saved), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(1.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
    }
}
