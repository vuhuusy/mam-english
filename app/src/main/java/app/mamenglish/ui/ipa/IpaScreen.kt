package app.mamenglish.ui.ipa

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.ui.components.uiLang
import app.mamenglish.data.content.Phoneme
import app.mamenglish.data.content.PhonemeCategory
import app.mamenglish.data.settings.Accent
import app.mamenglish.domain.phonics.PhonemeStatus
import app.mamenglish.ui.components.LocalSettings
import kotlin.math.roundToInt

private val categories = listOf(
    PhonemeCategory.ShortVowel,
    PhonemeCategory.LongVowel,
    PhonemeCategory.Diphthong,
    PhonemeCategory.Consonant,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IpaScreen(
    onOpenMinimalPairs: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    onOpenDrill: (focus: String) -> Unit,
    onOpenVowelChart: () -> Unit,
    onOpenExplorer: () -> Unit,
    vm: IpaViewModel = viewModel(factory = IpaViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val speak = rememberSpeakUs()
    val ukAccent = LocalSettings.current.accent == Accent.UK

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ipa_title)) },
                actions = {
                    IconButton(onClick = onOpenExplorer) { Icon(Icons.AutoMirrored.Rounded.ManageSearch, stringResource(R.string.explorer_title)) }
                    IconButton(onClick = onOpenVowelChart) { Icon(Icons.Rounded.Insights, stringResource(R.string.vowel_chart_title)) }
                },
            )
        },
    ) { padding ->
        val chart = state.chart
        if (chart == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
                categories.forEachIndexed { i, c ->
                    val inCat = chart.phonemes.filter { it.category == c }
                    val mastered = inCat.count { state.status(it.symbol) == PhonemeStatus.Mastered }
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text("${stringResource(categoryLabel(c))} · $mastered/${inCat.size}") },
                    )
                }
            }
            val category = categories[tab]
            val phonemes = chart.phonemes.filter { it.category == category }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "progress") {
                    ProgressCard(state, onOpenPhoneme, onOpenDrill)
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "actions") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onOpenMinimalPairs, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.CompareArrows, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ipa_minimal_pairs), maxLines = 1)
                        }
                        FilledTonalButton(onClick = { onOpenDrill("") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Hearing, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_start_drill), maxLines = 1)
                        }
                    }
                }
                if (ukAccent) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "accent") {
                        Text(
                            stringResource(R.string.ipa_accent_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(phonemes, key = { it.symbol }) { p ->
                    PhonemeTile(
                        p = p,
                        status = state.status(p.symbol),
                        onOpen = { onOpenPhoneme(p.symbol) },
                        onPlay = { speak(p.examples.first(), false) },
                    )
                }
                if (category != PhonemeCategory.Consonant) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "vowelchart") {
                        AssistChip(
                            onClick = onOpenVowelChart,
                            label = { Text(stringResource(R.string.vowel_chart_open)) },
                            leadingIcon = { Icon(Icons.Rounded.Insights, null) },
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "legend") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PhonemeStatus.entries.forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(s)
                                Spacer(Modifier.width(4.dp))
                                Text(statusLabel(s), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressCard(state: SoundsState, onOpenPhoneme: (String) -> Unit, onOpenDrill: (String) -> Unit) {
    val o = state.overview ?: return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ipa_progress_mastered, o.mastered, o.total), style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(
                            stringResource(R.string.ipa_progress_studied, o.studied),
                            o.listeningAccuracy?.let { stringResource(R.string.ipa_progress_listening, (it * 100).roundToInt()) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LinearProgressIndicator(
                progress = { if (o.total == 0) 0f else o.mastered.toFloat() / o.total },
                modifier = Modifier.fillMaxWidth(),
            )
            when {
                o.revision.isNotEmpty() -> {
                    val list = o.revision.take(6)
                    Text(pluralStringResource(R.plurals.ipa_daily_revision, o.revision.size, o.revision.size), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        list.forEach { s -> AssistChip(onClick = { onOpenPhoneme(s) }, label = { Text("/$s/") }) }
                    }
                    FilledTonalButton(onClick = { onOpenDrill(list.joinToString(",")) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.ipa_daily_start))
                    }
                }
                o.next != null -> {
                    val next = state.chart?.phoneme(o.next)
                    Text(stringResource(R.string.ipa_next_lesson), style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(onClick = { onOpenPhoneme(o.next) }, modifier = Modifier.fillMaxWidth()) {
                        Text("/${o.next}/  ${next?.lesson?.name?.takeIf { uiLang() == ExplainLang.VI }.orEmpty()}")
                    }
                }
                else -> Text(stringResource(R.string.ipa_all_mastered), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PhonemeTile(p: Phoneme, status: PhonemeStatus, onOpen: () -> Unit, onPlay: () -> Unit) {
    val desc = "/${p.symbol}/, ${p.examples.first()}, ${statusLabel(status)}"
    Card(
        onClick = onOpen,
        modifier = Modifier.heightIn(min = 112.dp).semantics { contentDescription = desc },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(Modifier.fillMaxWidth().padding(8.dp)) {
            StatusDot(status, modifier = Modifier.align(Alignment.TopStart).padding(2.dp))
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "/${p.symbol}/",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
                Text(p.examples.first(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onPlay, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
