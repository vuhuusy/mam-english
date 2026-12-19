package app.mamenglish.ui.ipa

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import app.mamenglish.ui.components.SubmitAnswerButton
import app.mamenglish.ui.components.AnswerOption
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.IpaChart
import app.mamenglish.data.phonics.PhonemeAnswer
import app.mamenglish.data.phonics.PhonicsRepository
import app.mamenglish.domain.phonics.DrillGenerator
import app.mamenglish.domain.phonics.DrillQuestion
import app.mamenglish.domain.phonics.DrillType
import app.mamenglish.platform.SoundManager
import app.mamenglish.ui.components.LocalSound
import app.mamenglish.ui.navigation.DrillRoute
import app.mamenglish.ui.theme.Feedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.roundToInt

data class DrillState(
    val loading: Boolean = true,
    val chart: IpaChart? = null,
    val questions: List<DrillQuestion> = emptyList(),
    val index: Int = 0,
    val chosen: String? = null,
    /** First-pass score; retry answers are shown separately. */
    val correct: Int = 0,
    val mainTotal: Int = 0,
    val retrying: Boolean = false,
    val retryCorrect: Int = 0,
    val finished: Boolean = false,
    val answers: List<PhonemeAnswer> = emptyList(),
) {
    val question get() = questions.getOrNull(index)
}

/**
 * Listening drill: a session of mixed exercise types (see [DrillGenerator]), immediate feedback
 * with an explanation, then one retry round for the questions answered wrongly. Results are
 * saved per phoneme for mastery and spaced repetition.
 */
class DrillViewModel(
    saved: SavedStateHandle,
    private val content: ContentRepository,
    private val phonics: PhonicsRepository,
) : ViewModel() {
    private val route = saved.toRoute<DrillRoute>()
    private val _state = MutableStateFlow(DrillState())
    val state: StateFlow<DrillState> = _state.asStateFlow()
    private var generator: DrillGenerator? = null
    private var startedAt: Instant = Instant.now()
    private val wrong = ArrayList<DrillQuestion>()

    init {
        start()
    }

    fun start() {
        viewModelScope.launch {
            val chart = content.ipaChart()
            val gen = generator ?: phonics.generator().also { generator = it }
            val focus = route.focus.split(',').filter { it.isNotBlank() }.toSet()
            val questions = gen.session(SESSION, focus = focus, only = route.contrast.ifBlank { null })
            wrong.clear()
            startedAt = phonics.now()
            _state.value = DrillState(loading = false, chart = chart, questions = questions, mainTotal = questions.size)
        }
    }

    fun choose(id: String) {
        val s = _state.value
        val q = s.question ?: return
        if (s.chosen != null) return
        val ok = id == q.answerId
        if (!ok && !s.retrying) wrong += q
        val answer = PhonemeAnswer(q.target, q.type.name, ok, phonics.now())
        _state.update {
            it.copy(
                chosen = id,
                correct = it.correct + if (ok && !it.retrying) 1 else 0,
                retryCorrect = it.retryCorrect + if (ok && it.retrying) 1 else 0,
                answers = it.answers + answer,
            )
        }
    }

    fun next() {
        val s = _state.value
        val nextIndex = s.index + 1
        when {
            nextIndex < s.questions.size -> _state.update { it.copy(index = nextIndex, chosen = null) }
            !s.retrying && wrong.isNotEmpty() -> {
                val gen = generator ?: return
                _state.update { it.copy(questions = wrong.map(gen::retry).shuffled(), index = 0, chosen = null, retrying = true) }
            }
            else -> finish()
        }
    }

    private fun finish() {
        val s = _state.value
        _state.update { it.copy(finished = true) }
        viewModelScope.launch {
            val mode = when {
                route.contrast.isNotBlank() -> "contrast:${route.contrast}"
                route.focus.isNotBlank() -> "focus"
                else -> "mixed"
            }
            phonics.saveSession(mode, startedAt, s.answers)
        }
    }

    companion object {
        const val SESSION = 12

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { DrillViewModel(createSavedStateHandle(), it.content, it.phonics) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningDrillScreen(
    onClose: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    vm: DrillViewModel = viewModel(factory = DrillViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.retrying) stringResource(R.string.drill_retry_title)
                        else stringResource(R.string.drill_title),
                    )
                },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val q = state.question
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.finished -> Summary(state, onOpenPhoneme, onRestart = vm::start, onClose = onClose)
                q != null -> Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { (state.index + if (state.chosen != null) 1 else 0).toFloat() / state.questions.size.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    QuestionView(state, q, vm::choose, vm::next)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionView(state: DrillState, q: DrillQuestion, onChoose: (String) -> Unit, onNext: () -> Unit) {
    val speak = rememberSpeakUs()
    val sound = LocalSound.current
    LaunchedEffect(q, state.index) { q.audio?.let { speak(it, false) } }
    LaunchedEffect(state.chosen) {
        state.chosen?.let { sound?.play(if (it == q.answerId) SoundManager.Effect.Correct else SoundManager.Effect.Wrong) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.drill_count, state.index + 1, state.questions.size), style = MaterialTheme.typography.labelLarge)
        Text(prompt(q), style = MaterialTheme.typography.titleLarge)
        q.shown?.let { shown ->
            Text(
                if (q.type == DrillType.TargetSound) "/$shown/" else shown,
                fontSize = 34.sp,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        q.audio?.let { word ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledIconButton(onClick = { speak(word, false) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen), Modifier.size(32.dp))
                }
                Spacer(Modifier.width(16.dp))
                FilledIconButton(onClick = { speak(word, true) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.SlowMotionVideo, stringResource(R.string.action_listen_slow), Modifier.size(32.dp))
                }
            }
        }
        var selected by rememberSaveable(state.index, state.retrying) { mutableStateOf<String?>(null) }
        val answered = state.chosen != null
        q.options.forEach { o ->
            AnswerOption(
                selected = selected == o.id,
                answered = answered,
                isCorrect = o.id == q.answerId,
                isChosen = o.id == state.chosen,
                onSelect = { selected = o.id },
            ) {
                if (o.audio != null) {
                    IconButton(onClick = { speak(o.audio, false) }) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen)) }
                    Spacer(Modifier.width(8.dp))
                }
                // Audio options stay unlabeled until answered (the word would give the answer away).
                val label = if (q.type == DrillType.IpaToAudio && !answered) stringResource(R.string.drill_audio_option, o.label) else o.id.takeIf { q.type == DrillType.IpaToAudio } ?: o.label
                Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
        }
        if (!answered) SubmitAnswerButton(enabled = selected != null, onClick = { selected?.let(onChoose) })
        if (state.chosen != null) {
            AnswerExplanation(state, q)
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_continue)) }
        }
    }
}

@Composable
private fun prompt(q: DrillQuestion): String = stringResource(
    when (q.type) {
        DrillType.WordRecognition -> R.string.drill_q_word
        DrillType.MinimalPair -> R.string.drill_q_pair
        DrillType.SoundRecognition -> R.string.drill_q_sound
        DrillType.TargetSound -> R.string.drill_q_target
        DrillType.WordToIpa -> R.string.drill_q_word_ipa
        DrillType.IpaToAudio -> R.string.drill_q_ipa_audio
    },
)

@Composable
private fun AnswerExplanation(state: DrillState, q: DrillQuestion) {
    val ok = state.chosen == q.answerId
    val chart = state.chart
    val contrast = chart?.contrasts?.firstOrNull { it.id == q.contrastId }
    Card(colors = CardDefaults.cardColors(containerColor = (if (ok) Feedback.correct else Feedback.wrong).copy(alpha = 0.12f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(if (ok) R.string.drill_correct else R.string.drill_wrong),
                style = MaterialTheme.typography.titleMedium,
                color = if (ok) Feedback.correct else Feedback.wrong,
            )
            q.answerWord?.let { w ->
                Text(stringResource(R.string.drill_explain_answer, w.word, w.ipa, q.target), style = MaterialTheme.typography.bodyMedium)
            }
            q.contrastWord?.let { w ->
                val other = if (contrast != null) (if (contrast.a == q.target) contrast.b else contrast.a) else "?"
                Text(stringResource(R.string.drill_explain_other, w.word, w.ipa, other), style = MaterialTheme.typography.bodyMedium)
            }
            if (q.type == DrillType.TargetSound) {
                chart?.phoneme(q.target)?.lesson?.spelling?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            } else {
                contrast?.let { Text(it.difference, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(state: DrillState, onOpenPhoneme: (String) -> Unit, onRestart: () -> Unit, onClose: () -> Unit) {
    val sound = LocalSound.current
    LaunchedEffect(Unit) { sound?.play(SoundManager.Effect.Complete) }
    val bySound = state.answers.groupBy { it.symbol }.mapValues { (_, l) -> l.count { it.correct } to l.size }
    val weak = bySound.filter { (_, v) -> v.first.toDouble() / v.second < 0.7 }.keys
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.TaskAlt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        val pct = if (state.mainTotal == 0) 0 else (state.correct * 100f / state.mainTotal).roundToInt()
        Text(stringResource(R.string.drill_score, state.correct, state.mainTotal, pct), style = MaterialTheme.typography.headlineSmall)
        if (state.retrying) {
            Text(stringResource(R.string.drill_retry_score, state.retryCorrect, state.questions.size), style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.drill_by_sound), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            bySound.forEach { (sym, v) ->
                AssistChip(onClick = { onOpenPhoneme(sym) }, label = { Text("/$sym/  ${v.first}/${v.second}") })
            }
        }
        if (weak.isNotEmpty()) {
            Text(stringResource(R.string.drill_weak, weak.joinToString(" ") { "/$it/" }), style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.drill_again)) }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
    }
}
