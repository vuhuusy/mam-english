package app.mamenglish.ui.path

import app.mamenglish.ui.components.uiLang
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.StatTile
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PathScreen(
    onOpenLesson: (String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: PathViewModel = viewModel(factory = PathViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lockedMsg = stringResource(R.string.path_locked_message)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    val music = LocalSettings.current.musicEnabled
                    IconButton(onClick = { vm.setMusic(!music) }) {
                        Icon(
                            if (music) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                            contentDescription = stringResource(if (music) R.string.music_turn_off else R.string.music_turn_on),
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Icons.Rounded.LocalFireDepartment, state.streak.toString(), stringResource(R.string.stat_streak), Modifier.weight(1f))
                    StatTile(Icons.Rounded.Style, state.dueCount.toString(), stringResource(R.string.stat_due), Modifier.weight(1f))
                    StatTile(Icons.Rounded.Spa, state.learnedCount.toString(), stringResource(R.string.stat_learned), Modifier.weight(1f))
                }
            }
            item { PrimaryAction(state, onOpenLesson, onOpenReview) }
            items(state.units, key = { it.unit.id }) { unitUi ->
                UnitCard(unitUi) { lessonUi ->
                    if (lessonUi.status == LessonStatus.Locked) {
                        scope.launch { snackbar.showSnackbar(lockedMsg) }
                    } else {
                        onOpenLesson(lessonUi.lesson.id)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** One clear "what to do next" button: reviews take priority over new material (retention first). */
@Composable
private fun PrimaryAction(state: PathUiState, onOpenLesson: (String) -> Unit, onOpenReview: () -> Unit) {
    val lang = uiLang() // course titles are UI labels
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp).fillMaxWidth()) {
            val current = state.units.flatMap { it.lessons }.firstOrNull { it.lesson.id == state.currentLessonId }
            when {
                state.dueCount > 0 -> {
                    Text(pluralStringResource(R.plurals.path_review_title, state.dueCount, state.dueCount), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.path_review_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onOpenReview) { Text(stringResource(R.string.action_review_now)) }
                }
                current != null -> {
                    Text(stringResource(R.string.path_next_lesson), style = MaterialTheme.typography.labelLarge)
                    Text(current.lesson.title.pick(lang), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onOpenLesson(current.lesson.id) }) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_start))
                    }
                }
                else -> Text(stringResource(R.string.path_all_done), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun UnitCard(unitUi: UnitUi, onLessonClick: (LessonUi) -> Unit) {
    val lang = uiLang() // course titles are UI labels
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(unitUi.unit.emoji, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(unitUi.unit.title.pick(lang), style = MaterialTheme.typography.titleMedium)
                    Text(
                        unitUi.unit.description.pick(lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("${unitUi.doneCount}/${unitUi.lessons.size}", style = MaterialTheme.typography.labelLarge)
            }
            LinearProgressIndicator(
                progress = { unitUi.doneCount.toFloat() / unitUi.lessons.size.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            unitUi.lessons.forEachIndexed { i, l ->
                ListItem(
                    headlineContent = { Text(l.lesson.title.pick(lang)) },
                    supportingContent = {
                        Text(
                            if (l.bestScore != null) pluralStringResource(R.plurals.path_lesson_score, l.lesson.wordIds.size, l.lesson.wordIds.size, l.bestScore)
                            else pluralStringResource(R.plurals.path_lesson_words, l.lesson.wordIds.size, l.lesson.wordIds.size),
                        )
                    },
                    leadingContent = { LessonNode(i + 1, l.status) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { onLessonClick(l) },
                )
            }
        }
    }
}

@Composable
private fun LessonNode(index: Int, status: LessonStatus) {
    val (bg, fg) = when (status) {
        LessonStatus.Done -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        LessonStatus.Current -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
        LessonStatus.Locked -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        when (status) {
            LessonStatus.Done -> Icon(Icons.Rounded.Check, null, tint = fg)
            LessonStatus.Locked -> Icon(Icons.Rounded.Lock, null, tint = fg, modifier = Modifier.size(18.dp))
            LessonStatus.Current -> Text(index.toString(), color = fg, style = MaterialTheme.typography.titleMedium)
        }
    }
}
