package app.mamenglish.ui.path

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.ui.theme.Space
import kotlinx.coroutines.launch

/** Everything Home can ask the app to do; keeps [HomeContent] stateless and previewable. */
data class HomeActions(
    val onOpenLesson: (String) -> Unit = {},
    val onLockedLesson: () -> Unit = {},
    val onOpenReview: () -> Unit = {},
    val onOpenSounds: (focus: String) -> Unit = {},
    val onOpenWeakWords: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissLevelChange: () -> Unit = {},
    val onDownloadVoice: () -> Unit = {},
    val onDismissVoice: () -> Unit = {},
)

@Composable
fun PathScreen(
    onOpenLesson: (String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSounds: (focus: String) -> Unit,
    onOpenWeakWords: () -> Unit,
    vm: PathViewModel = viewModel(factory = PathViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lockedMsg = stringResource(R.string.path_locked_message)

    val settings = app.mamenglish.ui.components.LocalSettings.current
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as app.mamenglish.MamApp).container
    val voiceState by container.voicePacks.state(settings.accent).collectAsStateWithLifecycle()
    val voicePrompt = !settings.voicePromptDismissed &&
        (voiceState is app.mamenglish.data.voice.VoicePacks.State.NotInstalled || voiceState is app.mamenglish.data.voice.VoicePacks.State.Failed)

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        HomeContent(
            state = state,
            voicePrompt = voicePrompt,
            actions = HomeActions(
                onOpenLesson = onOpenLesson,
                onLockedLesson = { scope.launch { snackbar.showSnackbar(lockedMsg) } },
                onOpenReview = onOpenReview,
                onOpenSounds = onOpenSounds,
                onOpenWeakWords = onOpenWeakWords,
                onOpenSettings = onOpenSettings,
                onRetry = vm::retry,
                onDismissLevelChange = vm::dismissLevelChange,
                onDownloadVoice = { container.voicePacks.download(settings.accent) },
                onDismissVoice = { scope.launch { container.settings.dismissVoicePrompt() } },
            ),
            modifier = Modifier.padding(padding),
        )
    }
}

/**
 * Home, top to bottom: who/where you are (greeting, streak, week), the one thing to do today,
 * up to two contextual shortcuts, then the path. Content is capped at a readable width on tablets.
 */
private const val BASICS = "__basics"

@Composable
fun HomeContent(state: PathUiState, actions: HomeActions, modifier: Modifier = Modifier, voicePrompt: Boolean = false) {
    // Which units are open. Null until the user touches one, so the default follows progress.
    var expandedSaved by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var seenActive by rememberSaveable { mutableStateOf<String?>(null) }
    val activeId = state.units.firstOrNull { it.stage == UnitStage.Active }?.unit?.id
    val expanded: Set<String> = expandedSaved?.toSet() ?: HomeModel.initiallyExpanded(state.units)

    // Finishing a unit moves the bud to the next one: open it so the next lesson is in view.
    LaunchedEffect(activeId) {
        if (activeId != null && activeId != seenActive) {
            if (seenActive != null) expandedSaved = ArrayList(expanded + activeId)
            seenActive = activeId
        }
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = Space.maxContent).fillMaxSize(),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item(key = "header") {
                HomeHeader(state.greeting, state.streak, state.week, actions.onOpenSettings,
                    showStreak = !state.loading && !state.error, todayCount = state.todayCount, dailyTarget = state.dailyTarget)
            }
            when {
                state.loading -> item(key = "skeleton") { HomeSkeleton(Modifier.padding(top = Space.xl)) }
                state.error -> item(key = "error") { HomeError(actions.onRetry) }
                else -> {
                    val plan = state.plan
                    state.levelChange?.let { change ->
                        item(key = "level-change") {
                            LevelChangeBanner(change, actions.onDismissLevelChange, Modifier.padding(top = Space.lg))
                        }
                    }
                    item(key = "today") {
                        TodayCard(
                            plan = plan,
                            onReview = actions.onOpenReview,
                            onOpenLesson = actions.onOpenLesson,
                            onPractiseWeak = actions.onOpenWeakWords,
                            modifier = Modifier.padding(top = Space.xl),
                        )
                    }
                    // The all-done card already offers tricky words; don't repeat it as a tile.
                    val weakForTile = if (plan is TodayPlan.AllDone) 0 else state.weakWordIds.size
                    if (state.soundsToPractise.isNotEmpty() || weakForTile > 0 || state.listeningFocus) {
                        item(key = "tiles") {
                            QuickTiles(
                                sounds = state.soundsToPractise,
                                weakCount = weakForTile,
                                onOpenSounds = { actions.onOpenSounds(state.soundsToPractise.joinToString(",")) },
                                onOpenWeakWords = actions.onOpenWeakWords,
                                modifier = Modifier.padding(top = Space.md),
                                listeningFocus = state.listeningFocus,
                            )
                        }
                    }
                    if (voicePrompt) {
                        item(key = "voice") {
                            VoicePromptCard(actions.onDownloadVoice, actions.onDismissVoice, Modifier.padding(top = Space.md))
                        }
                    }
                    item(key = "path-title") {
                        Box(Modifier.padding(top = Space.xl, bottom = Space.xs)) { PathTitle(state.learnedCount) }
                    }
                    var number = 0
                    // Units the placement test marked as known fold into one row, so a B1 learner's
                    // own stage is right under the title instead of below six "4/4" rows.
                    val known = state.units.takeWhile { u -> u.lessons.isNotEmpty() && u.lessons.all { it.testedOut } }
                    val grouped = known.size >= 2
                    val basicsOpen = BASICS in expanded
                    if (grouped) {
                        item(key = "basics") {
                            KnownBasicsRow(
                                units = known.size,
                                expanded = basicsOpen,
                                onToggle = { expandedSaved = ArrayList(if (basicsOpen) expanded - BASICS else expanded + BASICS) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    state.units.forEachIndexed { ui, unit ->
                        if (grouped && ui < known.size && !basicsOpen) {
                            number += unit.lessons.size
                            return@forEachIndexed
                        }
                        val open = unit.unit.id in expanded
                        item(key = "unit-${unit.unit.id}") {
                            UnitHeader(
                                unit = unit,
                                expanded = open,
                                onToggle = {
                                    expandedSaved = ArrayList(if (open) expanded - unit.unit.id else expanded + unit.unit.id)
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (open) {
                            unit.lessons.forEachIndexed { i, lesson ->
                                val n = number + i + 1
                                item(key = "lesson-${lesson.lesson.id}") {
                                    LessonStemRow(
                                        index = n,
                                        lesson = lesson,
                                        isFirst = i == 0,
                                        isLast = i == unit.lessons.lastIndex,
                                        onClick = {
                                            if (lesson.status == LessonStatus.Locked) actions.onLockedLesson()
                                            else actions.onOpenLesson(lesson.lesson.id)
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                            item(key = "gap-${unit.unit.id}") { Spacer(Modifier.fillMaxWidth().height(Space.sm)) }
                        }
                        number += unit.lessons.size
                    }
                }
            }
        }
    }
}
