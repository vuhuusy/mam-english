package app.mamenglish.ui.ipa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.ui.components.uiLang
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Entry point kept from the original Sounds tab: every contrast, plus a mixed drill. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimalPairsScreen(
    onBack: () -> Unit,
    onOpenContrast: (String) -> Unit,
    onDrill: () -> Unit,
    vm: IpaViewModel = viewModel(factory = IpaViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ipa_minimal_pairs)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        val chart = state.chart
        if (chart == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val level = chart.phonemes.associate { it.symbol to (it.lesson?.level ?: 2) }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(stringResource(R.string.ipa_minimal_pairs_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.padding(4.dp))
                FilledTonalButton(onClick = onDrill, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Hearing, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pairs_mixed_drill))
                }
            }
            items(chart.contrasts.sortedBy { maxOf(level[it.a] ?: 2, level[it.b] ?: 2) }, key = { it.id }) { c ->
                Card(onClick = { onOpenContrast(c.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    ListItem(
                        headlineContent = { Text("/${c.a}/  –  /${c.b}/", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) },
                        supportingContent = { Text(c.pairs.take(3).joinToString(" · ") { "${it.a} – ${it.b}" }) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(state.status(c.a))
                                Spacer(Modifier.width(2.dp))
                                StatusDot(state.status(c.b))
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContrastScreen(
    onBack: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    onDrill: (contrastId: String) -> Unit,
    vm: ContrastViewModel = viewModel(factory = ContrastViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = vm.contrast(state)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(c?.let { "/${it.a}/ – /${it.b}/" } ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        val set = state.diagrams
        if (c == null || set == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(c.a, c.b).forEach { sym ->
                        val d = set.phonemes[sym]
                        Card(
                            onClick = { onOpenPhoneme(sym) },
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("/$sym/", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                                state.chart?.phoneme(sym)?.lesson?.name?.takeIf { uiLang() == ExplainLang.VI }?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                                if (d != null) {
                                    DiagramCanvas(set.base + d.side, set.viewBox, stringResource(R.string.diagram_side_desc, sym), highlight = d.focus.toSet())
                                    DiagramCanvas(d.front, set.frontViewBox, stringResource(R.string.diagram_front_desc, sym))
                                }
                            }
                        }
                    }
                }
            }
            item {
                Section(stringResource(R.string.pairs_difference)) {
                    Text(c.difference, style = MaterialTheme.typography.bodyMedium)
                    Text("✓ ${c.tip}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { Text(stringResource(R.string.pairs_examples), style = MaterialTheme.typography.titleMedium) }
            items(c.pairs, key = { it.a + it.b }) { pair -> PairRow(pair.a, pair.ipaA, pair.b, pair.ipaB) }
            item {
                FilledTonalButton(onClick = { onDrill(c.id) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Hearing, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pairs_drill_this))
                }
            }
        }
    }
}

@Composable
private fun PairRow(a: String, ipaA: String, b: String, ipaB: String) {
    val speak = rememberSpeakUs()
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WordButton(a, ipaA, Modifier.weight(1f)) { speak(a, false) }
        IconButton(onClick = {
            // Audio comparison: A, pause, B.
            scope.launch { speak(a, false); delay(1300); speak(b, false) }
        }) { Icon(Icons.Rounded.SwapHoriz, stringResource(R.string.pairs_compare)) }
        WordButton(b, ipaB, Modifier.weight(1f)) { speak(b, false) }
    }
}

@Composable
private fun WordButton(word: String, ipa: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.padding(end = 4.dp))
                Text(word, style = MaterialTheme.typography.titleMedium)
            }
            Text(ipa, style = MaterialTheme.typography.labelMedium)
        }
    }
}
