package app.mamenglish.ui.onboarding

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.domain.placement.PlacementItem
import app.mamenglish.domain.placement.Skill
import app.mamenglish.ui.components.rememberSpeak
import app.mamenglish.ui.theme.MamTheme
import app.mamenglish.ui.theme.Space
import app.mamenglish.ui.theme.WordStyle

data class OnboardingActions(
    val onGoal: (LearningGoal) -> Unit = {},
    val onMinutes: (Int) -> Unit = {},
    val onBack: () -> Unit = {},
    val onStartTest: () -> Unit = {},
    val onBeginner: () -> Unit = {},
    val onAnswer: (Int) -> Unit = {},
    val onSpeak: (String) -> Unit = {},
    val onFinish: () -> Unit = {},
)

@Composable
fun OnboardingScreen(vm: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val speak = rememberSpeak()
    BackHandler(enabled = state.step == OnboardingStep.Minutes || state.step == OnboardingStep.TestIntro) { vm.back() }
    OnboardingContent(
        state,
        OnboardingActions(
            onGoal = vm::chooseGoal,
            onMinutes = vm::chooseMinutes,
            onBack = vm::back,
            onStartTest = vm::startTest,
            onBeginner = vm::startAsBeginner,
            onAnswer = vm::answer,
            onSpeak = { speak(it, false) },
            onFinish = vm::finish,
        ),
    )
}

@Composable
fun OnboardingContent(state: OnboardingState, actions: OnboardingActions) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = Space.maxContent).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = Space.lg),
            ) {
                when (state.step) {
                    OnboardingStep.Goal -> GoalStep(state.goal, actions.onGoal)
                    OnboardingStep.Minutes -> MinutesStep(state.minutes, actions.onMinutes, actions.onBack)
                    OnboardingStep.TestIntro -> TestIntro(state.loadingTest, actions)
                    OnboardingStep.Test -> state.item?.let { TestItem(it, state.answered, state.total, state.picked, actions) }
                    OnboardingStep.Result -> ResultStep(state, actions.onFinish)
                }
            }
        }
    }
}

@Composable
private fun StepHeader(step: Int, title: String, body: String?, onBack: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = Space.touch)) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
        }
        Text(
            stringResource(R.string.onb_step, step, 3),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = if (onBack == null) 0.dp else Space.xs),
        )
    }
    Spacer(Modifier.height(Space.sm))
    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    if (body != null) {
        Spacer(Modifier.height(Space.sm))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(Space.xl))
}

/** A tappable option card; the selected one gets the leaf outline. */
@Composable
private fun ChoiceCard(
    title: String,
    body: String?,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MamTheme.growth.leaf) else null,
    ) {
        Row(Modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MamTheme.growth.budContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MamTheme.growth.onBudContainer)
                }
                Spacer(Modifier.width(Space.md))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (body != null) {
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GoalStep(selected: LearningGoal?, onGoal: (LearningGoal) -> Unit) {
    StepHeader(1, stringResource(R.string.onb_goal_title), stringResource(R.string.onb_goal_body))
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        GoalOption.entries.forEach { g ->
            ChoiceCard(stringResource(g.title), stringResource(g.body), selected == g.goal, { onGoal(g.goal) }, g.icon)
        }
    }
}

private enum class GoalOption(val goal: LearningGoal, val title: Int, val body: Int, val icon: ImageVector) {
    Talk(LearningGoal.COMMUNICATION, R.string.goal_communication, R.string.goal_communication_body, Icons.Rounded.Forum),
    Travel(LearningGoal.TRAVEL, R.string.goal_travel, R.string.goal_travel_body, Icons.Rounded.Flight),
    Work(LearningGoal.WORK, R.string.goal_work, R.string.goal_work_body, Icons.Rounded.Business),
    Ielts(LearningGoal.IELTS, R.string.goal_ielts, R.string.goal_ielts_body, Icons.Rounded.School),
}

@Composable
private fun MinutesStep(selected: Int, onMinutes: (Int) -> Unit, onBack: () -> Unit) {
    StepHeader(2, stringResource(R.string.onb_minutes_title), stringResource(R.string.onb_minutes_body), onBack)
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        listOf(5 to R.string.minutes_5, 10 to R.string.minutes_10, 15 to R.string.minutes_15, 20 to R.string.minutes_20).forEach { (m, label) ->
            ChoiceCard(stringResource(R.string.onb_minutes_option, m), stringResource(label), selected == m, { onMinutes(m) })
        }
    }
}

@Composable
private fun TestIntro(loading: Boolean, actions: OnboardingActions) {
    StepHeader(3, stringResource(R.string.onb_test_title), stringResource(R.string.onb_test_body), actions.onBack)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf(R.string.onb_test_point_1, R.string.onb_test_point_2, R.string.onb_test_point_3).forEach {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(MamTheme.growth.leaf))
                Spacer(Modifier.width(Space.md))
                Text(stringResource(it), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Spacer(Modifier.height(Space.xxl))
    Button(onClick = actions.onStartTest, enabled = !loading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.onb_test_start))
    }
    Spacer(Modifier.height(Space.sm))
    TextButton(onClick = actions.onBeginner, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onb_test_beginner))
    }
}

@Composable
private fun TestItem(item: PlacementItem, answered: Int, total: Int, picked: Int?, actions: OnboardingActions) {
    Text(
        stringResource(R.string.onb_test_progress, answered + 1, total),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Space.sm))
    LinearProgressIndicator(
        progress = { answered.toFloat() / total },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        color = MamTheme.growth.leaf,
        trackColor = MamTheme.growth.stem,
        drawStopIndicator = {},
    )
    Spacer(Modifier.height(Space.xl))
    Text(
        stringResource(
            when (item.skill) {
                Skill.VOCAB -> R.string.onb_q_vocab
                Skill.GRAMMAR -> R.string.onb_q_grammar
                Skill.LISTENING -> R.string.onb_q_listening
            },
        ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Space.md))
    when (item.skill) {
        Skill.LISTENING -> {
            val text = item.speak.orEmpty()
            LaunchedEffect(item.id) { actions.onSpeak(text) }
            FilledTonalIconButton(onClick = { actions.onSpeak(text) }, modifier = Modifier.size(72.dp)) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.cd_listen), Modifier.size(32.dp))
            }
        }
        Skill.VOCAB -> Text(item.prompt, style = WordStyle, color = MaterialTheme.colorScheme.primary)
        Skill.GRAMMAR -> Text(item.prompt, style = MaterialTheme.typography.headlineSmall)
    }
    Spacer(Modifier.height(Space.xl))
    // Select, then confirm: no right/wrong is shown during the test, so a mis-tap must be fixable.
    var selected by rememberSaveable(item.id) { mutableStateOf<Int?>(null) }
    val locked = picked != null
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item.options.forEachIndexed { i, opt ->
            ChoiceCard(opt, null, (selected ?: picked) == i, { if (!locked) selected = i })
        }
    }
    Spacer(Modifier.height(Space.lg))
    Button(
        onClick = { selected?.let(actions.onAnswer) },
        enabled = selected != null && !locked,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text(stringResource(R.string.action_confirm)) }
    TextButton(onClick = { actions.onAnswer(-1) }, enabled = !locked, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onb_test_dont_know))
    }
}

@Composable
private fun ResultStep(state: OnboardingState, onFinish: () -> Unit) {
    val result = state.result ?: return
    Spacer(Modifier.height(Space.xl))
    Text(
        stringResource(if (state.beginner) R.string.onb_result_beginner_title else R.string.onb_result_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Space.sm))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(levelBadge(result.level), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(Space.lg))
        Text(stringResource(levelName(result.level)), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
    }
    Spacer(Modifier.height(Space.lg))
    Text(stringResource(levelBody(result.level)), style = MaterialTheme.typography.bodyLarge)
    if (result.skillLevels.isNotEmpty()) {
        Spacer(Modifier.height(Space.xl))
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf(Skill.VOCAB to R.string.skill_vocab, Skill.GRAMMAR to R.string.skill_grammar, Skill.LISTENING to R.string.skill_listening).forEach { (skill, label) ->
                val lv = result.skillLevels[skill] ?: return@forEach
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(levelBadge(lv), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    Spacer(Modifier.height(Space.xxl))
    Button(onClick = onFinish, enabled = !state.saving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.onb_result_start))
    }
    Spacer(Modifier.height(Space.sm))
    Text(
        stringResource(R.string.onb_result_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

fun levelBadge(level: Level): String = if (level == Level.A0) "A0" else level.cefr

fun levelName(level: Level): Int = when (level) {
    Level.A0 -> R.string.plevel_a0
    Level.A1 -> R.string.plevel_a1
    Level.A2 -> R.string.plevel_a2
    Level.B1 -> R.string.plevel_b1
    Level.B2 -> R.string.plevel_b2
    Level.C1 -> R.string.plevel_c1
}

private fun levelBody(level: Level): Int = when (level) {
    Level.A0 -> R.string.plevel_a0_body
    Level.A1 -> R.string.plevel_a1_body
    Level.A2 -> R.string.plevel_a2_body
    else -> R.string.plevel_b1plus_body
}
