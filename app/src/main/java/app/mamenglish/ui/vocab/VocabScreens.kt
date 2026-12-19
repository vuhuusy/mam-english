package app.mamenglish.ui.vocab

import app.mamenglish.ui.components.uiLang
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.vocab.CEFR_LEVELS
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.Pill
import app.mamenglish.ui.components.SpeakButtons
import app.mamenglish.ui.theme.Feedback

private data class CollectionEntry(val label: Int, val kind: String? = null, val group: VocabGroup? = null, val key: String? = null)

private val collections = listOf(
    CollectionEntry(R.string.coll_saved, kind = "Saved"),
    CollectionEntry(R.string.coll_weak, kind = "Weak"),
    CollectionEntry(R.string.coll_everyday, group = VocabGroup.DOMAIN, key = "everyday"),
    CollectionEntry(R.string.coll_academic, group = VocabGroup.DOMAIN, key = "academic"),
    CollectionEntry(R.string.coll_business, group = VocabGroup.DOMAIN, key = "business"),
    CollectionEntry(R.string.coll_technology, group = VocabGroup.DOMAIN, key = "technology"),
    CollectionEntry(R.string.coll_travel, group = VocabGroup.DOMAIN, key = "travel"),
    CollectionEntry(R.string.coll_work, group = VocabGroup.TOPIC, key = "work"),
    CollectionEntry(R.string.coll_phrasal, group = VocabGroup.TYPE, key = "phrasal"),
    CollectionEntry(R.string.coll_collocations, kind = "Collocations"),
    CollectionEntry(R.string.coll_confusables, kind = "Confusables"),
)

private val groupTabs = listOf(
    VocabGroup.TOPIC to R.string.vocab_by_topic,
    VocabGroup.DOMAIN to R.string.vocab_by_domain,
    VocabGroup.TYPE to R.string.vocab_by_type,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabScreen(
    onOpenCategory: (level: String, group: VocabGroup, key: String) -> Unit,
    onOpenCollection: (kind: String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStats: () -> Unit,
    vm: VocabHomeViewModel = viewModel(factory = VocabHomeViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vocab_title)) },
                actions = {
                    IconButton(onClick = onOpenSearch) { Icon(Icons.Rounded.Search, stringResource(R.string.vocab_search_title)) }
                    IconButton(onClick = onOpenStats) { Icon(Icons.Rounded.BarChart, stringResource(R.string.stats_title)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Learning collections: curated sets and cross-level domains, each a sequenced list (level, then frequency).
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(collections, key = { it.label }) { c ->
                    AssistChip(
                        onClick = {
                            if (c.kind != null) onOpenCollection(c.kind) else onOpenCategory("", c.group!!, c.key!!)
                        },
                        label = { Text(stringResource(c.label)) },
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(CEFR_LEVELS) { level ->
                    FilterChip(
                        selected = state.level == level,
                        onClick = { vm.select(level = level) },
                        label = { Text(level) },
                    )
                }
            }
            Text(
                stringResource(levelDescription(state.level)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (state.levelTotal > 0) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { state.levelLearned.toFloat() / state.levelTotal },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.vocab_level_progress, state.levelLearned, state.levelTotal),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            PrimaryTabRow(selectedTabIndex = groupTabs.indexOfFirst { it.first == state.group }) {
                groupTabs.forEach { (group, label) ->
                    Tab(selected = state.group == group, onClick = { vm.select(group = group) }, text = { Text(stringResource(label)) })
                }
            }
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.categories, key = { it.category.id }) { cp ->
                    Card(
                        onClick = { onOpenCategory(state.level, state.group, cp.category.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(cp.category.emoji, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(cp.category.name.pick(uiLang()), style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { cp.learned.toFloat() / cp.total.coerceAtLeast(1) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("${cp.learned}/${cp.total}", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.vocab_sources, state.total),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun levelDescription(level: String) = when (level) {
    "A1" -> R.string.level_a1
    "A2" -> R.string.level_a2
    "B1" -> R.string.level_b1
    "B2" -> R.string.level_b2
    "C1" -> R.string.level_c1
    else -> R.string.level_c2
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabListScreen(
    onBack: () -> Unit,
    onStudy: (sessionId: String) -> Unit,
    onOpenItem: (id: String) -> Unit,
    onPractice: (ids: String) -> Unit,
    vm: VocabListViewModel = viewModel(factory = VocabListViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang
    val remaining = state.items.count { it.id !in state.learned }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            listOfNotNull(state.category?.emoji, state.category?.name?.pick(uiLang())).joinToString(" "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.vocab_list_subtitle, state.level, state.items.size - remaining, state.items.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
        floatingActionButton = {
            if (remaining > 0) {
                ExtendedFloatingActionButton(
                    onClick = {
                        onStudy(app.mamenglish.ui.lesson.LessonViewModel.vocabSessionId(state.level, state.group, state.category?.id.orEmpty()))
                    },
                    icon = { Icon(Icons.Rounded.PlayArrow, null) },
                    text = { Text(stringResource(R.string.vocab_study_next, minOf(remaining, state.newPerSession))) },
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "session-size") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.vocab_per_session), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(app.mamenglish.ui.lesson.LessonViewModel.NEW_PER_SESSION_CHOICES) { n ->
                            FilterChip(selected = state.newPerSession == n, onClick = { vm.setNewPerSession(n) }, label = { Text("$n") })
                        }
                    }
                }
            }
            val learnedHere = state.items.filter { it.id in state.learned }
            if (learnedHere.isNotEmpty()) {
                item(key = "practice") {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onPractice(learnedHere.shuffled().take(10).joinToString(",") { it.id }) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(minOf(10, learnedHere.size).let { n -> pluralStringResource(R.plurals.list_practice_learned, n, n) }) }
                }
            }
            items(state.items, key = { it.id }) { item ->
                VocabRow(item, learned = item.id in state.learned) { onOpenItem(item.id) }
            }
        }
    }
}

@Composable
private fun VocabRow(item: VocabItem, learned: Boolean, onClick: () -> Unit) {
    val lang = LocalSettings.current.explainLang
    val meaning = if (lang == app.mamenglish.data.content.ExplainLang.VI) item.meaningVi else item.meaningEn.ifBlank { item.meaningVi }
    ListItem(
        headlineContent = { Text(item.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                if (item.ipa.isNotBlank()) Text(item.ipa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(meaning, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = if (learned) {
            { Icon(Icons.Rounded.CheckCircle, stringResource(R.string.vocab_learned), tint = Feedback.correct) }
        } else {
            null
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Pill(item.pos.ifBlank { item.type })
                SpeakButtons(item.text, showSlow = false)
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
