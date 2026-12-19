package app.mamenglish.ui.ipa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.uiLang
import app.mamenglish.data.content.DiagramSet
import app.mamenglish.data.content.IpaChart
import app.mamenglish.data.content.Phoneme
import app.mamenglish.data.content.PhonemeLesson
import app.mamenglish.domain.phonics.PhonemeStatus
import app.mamenglish.ui.components.Pill
import app.mamenglish.ui.components.ShadowingButton
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhonemeScreen(
    onBack: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    onOpenContrast: (String) -> Unit,
    onPractice: (focus: String) -> Unit,
    vm: PhonemeViewModel = viewModel(factory = PhonemeViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val chart = state.chart
    val p = vm.phoneme(state)
    Scaffold(
        topBar = {
            TopAppBar(
                // Lesson names are Vietnamese content; the English UI titles the page with the symbol.
                title = { Text(p?.lesson?.name?.takeIf { uiLang() == ExplainLang.VI } ?: "/${vm.symbol}/", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        if (chart == null || p == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val lesson = p.lesson
        val uiLangEn = uiLang() == ExplainLang.EN
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") { Header(p, lesson, state.status(p.symbol), state) }
            if (lesson == null) {
                item { Text(p.tip.pick(LocalSettings.current.explainLang)) }
                return@LazyColumn
            }
            item(key = "diagram") { state.diagrams?.let { DiagramSection(p, lesson, it) } }
            chart.voicingPartner(p.symbol)?.let { partner ->
                item(key = "voicing") { VoicingCompare(p, chart, state.diagrams, partner, onOpenPhoneme) }
            }
            if (uiLangEn) item(key = "vinote") { ViContentNote() }
            item(key = "guide") { GuideSection(lesson) }
            item(key = "examples") { ExamplesSection(p, lesson, chart) }
            item(key = "mistakes") { MistakesSection(lesson, onOpenPhoneme) }
            item(key = "practice") { PracticeSection(p, chart, onOpenContrast, onPractice) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(p: Phoneme, lesson: PhonemeLesson?, status: PhonemeStatus, state: SoundsState) {
    val speak = rememberSpeakUs()
    val repeat = rememberRepeat()
    val word = lesson?.examples?.firstOrNull()?.word ?: p.examples.first()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("/${p.symbol}/", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(status)
                    Spacer(Modifier.width(6.dp))
                    Text(statusLabel(status), style = MaterialTheme.typography.labelLarge)
                }
                lesson?.let {
                    Text(
                        stringResource(R.string.phoneme_difficulty, "●".repeat(it.level) + "○".repeat(3 - it.level)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.record(p.symbol)?.takeIf { it.attempts > 0 }?.let { r ->
                    Text(
                        pluralStringResource(R.plurals.phoneme_accuracy, r.attempts, (r.accuracy * 100).roundToInt(), r.attempts),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        lesson?.let { l ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                classification(l.cls).forEach { Pill(it) }
            }
        }
        // Audio: TTS cannot voice an isolated phoneme reliably, so the sound is heard inside a word.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { speak(word, false) }) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null)
                Spacer(Modifier.width(6.dp))
                Text(word)
            }
            IconButton(onClick = { speak(word, true) }) { Icon(Icons.Rounded.SlowMotionVideo, stringResource(R.string.action_listen_slow)) }
            IconButton(onClick = { repeat(word, 3) }) { Icon(Icons.Rounded.Repeat, stringResource(R.string.phoneme_repeat)) }
        }
        Text(
            stringResource(R.string.phoneme_audio_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val PART_ORDER = listOf("lips", "teeth", "alveolar", "hardPalate", "velum", "tongueTip", "tongueBody", "tongueBack", "nasal", "larynx")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DiagramSection(p: Phoneme, lesson: PhonemeLesson, set: DiagramSet) {
    val d = set.phonemes[p.symbol] ?: return
    var side by rememberSaveable { mutableStateOf(true) }
    var labels by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable(p.symbol) { mutableStateOf<String?>(null) }
    val highlight = selected?.let { setOf(it) } ?: d.focus.toSet()
    Section(stringResource(R.string.phoneme_diagram)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(side, { side = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.diagram_side)) }
            SegmentedButton(!side, { side = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.diagram_front)) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            if (side) {
                DiagramCanvas(
                    shapes = set.base + d.side,
                    viewBox = set.viewBox,
                    description = stringResource(R.string.diagram_side_desc, p.symbol),
                    highlight = highlight,
                    labels = if (labels) set.labels else selected?.let { k -> set.labels.filterKeys { it == k } }.orEmpty(),
                    modifier = Modifier.padding(8.dp),
                )
            } else {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DiagramCanvas(d.front, set.frontViewBox, stringResource(R.string.diagram_front_desc, p.symbol), Modifier.weight(1f), highlight)
                    d.frontEnd?.let {
                        Text("→", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 4.dp))
                        DiagramCanvas(it, set.frontViewBox, stringResource(R.string.diagram_front_desc, p.symbol), Modifier.weight(1f), highlight)
                    }
                }
            }
        }
        if (side) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.diagram_labels), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Switch(checked = labels, onCheckedChange = { labels = it })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PART_ORDER.filter { it in set.labels }.forEach { key ->
                    FilterChip(
                        selected = selected == key || (selected == null && key in d.focus),
                        onClick = { selected = if (selected == key) null else key },
                        label = { Text(partLabel(key, set.labels.getValue(key).vi)) },
                    )
                }
            }
            selected?.let { key -> partExplanation(key, lesson)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            Legend(d.nasal, d.voiced)
        }
    }
}

/** What the guide says about the selected articulator. */
private fun partExplanation(key: String, l: PhonemeLesson): String? = when (key) {
    "lips" -> l.art.lips
    "teeth", "alveolar", "hardPalate", "velum", "tongueTip", "tongueBody", "tongueBack" -> l.art.tongue
    "larynx" -> l.art.voice
    "nasal" -> l.art.air
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(nasal: Boolean, voiced: Boolean?) {
    val items = buildList {
        add(MaterialTheme.colorScheme.primary to stringResource(R.string.legend_air))
        if (nasal) add(MaterialTheme.colorScheme.tertiary to stringResource(R.string.legend_nasal))
        add(MaterialTheme.colorScheme.error to stringResource(R.string.legend_contact))
        if (voiced != null) add(MaterialTheme.colorScheme.error to stringResource(if (voiced) R.string.legend_voiced else R.string.legend_voiceless))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { (c, t) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(14.dp).padding(vertical = 6.dp)) { HorizontalDivider(thickness = 3.dp, color = c) }
                Spacer(Modifier.width(4.dp))
                Text(t, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun VoicingCompare(p: Phoneme, chart: IpaChart, set: DiagramSet?, partner: String, onOpenPhoneme: (String) -> Unit) {
    val other = chart.phoneme(partner) ?: return
    val speak = rememberSpeakUs()
    val voiceless = if (p.voiced == false) p else other
    val voiced = if (p.voiced == false) other else p
    Section(stringResource(R.string.phoneme_voicing_title, voiceless.symbol, voiced.symbol)) {
        Text(stringResource(R.string.phoneme_voicing_body), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(voiceless, voiced).forEach { x ->
                Card(
                    modifier = Modifier.weight(1f).clickable { if (x.symbol != p.symbol) onOpenPhoneme(x.symbol) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("/${x.symbol}/", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(if (x.voiced == true) R.string.ipa_voiced else R.string.ipa_voiceless), style = MaterialTheme.typography.labelMedium)
                        set?.phonemes?.get(x.symbol)?.let { d ->
                            DiagramCanvas(set.base + d.side, set.viewBox, stringResource(R.string.diagram_side_desc, x.symbol), highlight = setOf("larynx"))
                        }
                        val w = x.lesson?.examples?.firstOrNull()?.word ?: x.examples.first()
                        OutlinedButton(onClick = { speak(w, false) }) { Text(w) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSection(l: PhonemeLesson) {
    Section(stringResource(R.string.phoneme_guide)) {
        GuideRow(stringResource(R.string.guide_lips), l.art.lips)
        GuideRow(stringResource(R.string.guide_tongue), l.art.tongue)
        GuideRow(stringResource(R.string.guide_jaw), l.art.jaw)
        GuideRow(stringResource(R.string.guide_voice), l.art.voice)
        GuideRow(stringResource(R.string.guide_air), l.art.air)
        Text(stringResource(R.string.guide_steps), style = MaterialTheme.typography.titleSmall)
        l.art.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) }
        l.note?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun GuideRow(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ExamplesSection(p: Phoneme, l: PhonemeLesson, chart: IpaChart) {
    val speak = rememberSpeakUs()
    val accent = MaterialTheme.colorScheme.primary
    Section(stringResource(R.string.phoneme_examples)) {
        l.examples.forEach { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(highlightedWord(e, accent), style = MaterialTheme.typography.titleMedium)
                    Text(highlightedIpa(e.ipa, p.symbol, chart.symbols, accent), style = MaterialTheme.typography.bodyMedium)
                    Text(e.vi, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { speak(e.word, false) }) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen)) }
                IconButton(onClick = { speak(e.word, true) }) { Icon(Icons.Rounded.SlowMotionVideo, stringResource(R.string.action_listen_slow)) }
            }
        }
        Text(stringResource(R.string.phoneme_spelling), style = MaterialTheme.typography.titleSmall)
        Text(l.spelling, style = MaterialTheme.typography.bodyMedium)
        l.examples.firstOrNull()?.let { ShadowingButton(it.word) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MistakesSection(l: PhonemeLesson, onOpenPhoneme: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.phoneme_mistakes), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                l.mistakes.errors.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                if (l.mistakes.confused.isNotEmpty()) {
                    Text(stringResource(R.string.phoneme_confused), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        l.mistakes.confused.forEach { c -> AssistChip(onClick = { onOpenPhoneme(c) }, label = { Text("/$c/") }) }
                    }
                }
                GuideRow(stringResource(R.string.phoneme_why), l.mistakes.why)
                GuideRow(stringResource(R.string.phoneme_fix), l.mistakes.fix)
                l.mistakes.tips.forEach { Text("✓ $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun PracticeSection(p: Phoneme, chart: IpaChart, onOpenContrast: (String) -> Unit, onPractice: (String) -> Unit) {
    Section(stringResource(R.string.phoneme_practice)) {
        FilledTonalButton(onClick = { onPractice(p.symbol) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Hearing, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.phoneme_practice_drill))
        }
        chart.contrastsOf(p.symbol).forEach { c ->
            OutlinedButton(onClick = { onOpenContrast(c.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("/${c.a}/ – /${c.b}/   ${c.pairs.first().a} – ${c.pairs.first().b}")
            }
        }
    }
}

/** Shown in the English UI above Vietnamese-only explanatory content. */
@Composable
fun ViContentNote() {
    Text(
        stringResource(R.string.content_vi_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}
