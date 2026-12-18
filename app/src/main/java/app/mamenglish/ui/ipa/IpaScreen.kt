package app.mamenglish.ui.ipa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.Phoneme
import app.mamenglish.data.content.PhonemeCategory
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.Pill
import app.mamenglish.ui.components.SpeakButtons
import app.mamenglish.ui.components.rememberSpeak

private val categories = listOf(
    PhonemeCategory.ShortVowel to R.string.ipa_short_vowels,
    PhonemeCategory.LongVowel to R.string.ipa_long_vowels,
    PhonemeCategory.Diphthong to R.string.ipa_diphthongs,
    PhonemeCategory.Consonant to R.string.ipa_consonants,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpaScreen(onOpenMinimalPairs: () -> Unit, vm: IpaViewModel = viewModel(factory = IpaViewModel.Factory)) {
    val chart by vm.chart.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val speak = rememberSpeak()

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.ipa_title)) }) }) { padding ->
        val c = chart
        if (c == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
                categories.forEachIndexed { i, (_, label) ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label)) })
                }
            }
            val phonemes = c.phonemes.filter { it.category == categories[tab].first }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.ipa_minimal_pairs)) },
                        supportingContent = { Text(stringResource(R.string.ipa_minimal_pairs_body)) },
                        leadingContent = { Icon(Icons.Rounded.Hearing, null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.padding(bottom = 4.dp),
                        tonalElevation = 2.dp,
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    androidx.compose.material3.FilledTonalButton(onClick = onOpenMinimalPairs, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_start_drill))
                    }
                }
                items(phonemes, key = { it.symbol }) { p ->
                    PhonemeTile(p) {
                        selected = p.symbol
                        speak(p.examples.first(), true)
                    }
                }
            }
        }
        val current = c.phonemes.firstOrNull { it.symbol == selected }
        if (current != null) {
            ModalBottomSheet(onDismissRequest = { selected = null }) { PhonemeDetail(current) }
        }
    }
}

@Composable
private fun PhonemeTile(p: Phoneme, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.aspectRatio(1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("/${p.symbol}/", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(p.examples.first(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PhonemeDetail(p: Phoneme) {
    val lang = LocalSettings.current.explainLang
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("/${p.symbol}/", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.padding(8.dp))
            p.voiced?.let { Pill(stringResource(if (it) R.string.ipa_voiced else R.string.ipa_voiceless)) }
        }
        Spacer(Modifier.height(12.dp))
        Text(p.tip.pick(lang), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.ipa_examples), style = MaterialTheme.typography.titleSmall)
        p.examples.forEach { w ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(w, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                SpeakButtons(w)
            }
        }
    }
}
