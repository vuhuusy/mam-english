package app.mamenglish.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.domain.placement.Assessment
import app.mamenglish.domain.placement.PhaseKind
import app.mamenglish.domain.placement.RoadmapPhase
import app.mamenglish.domain.placement.Skill
import app.mamenglish.ui.theme.MamTheme
import app.mamenglish.ui.theme.Space
import java.text.NumberFormat

/** Placement numbers shown with the assessment (null for a learner who skipped the test). */
data class TestScore(val correct: Int, val answered: Int)

/**
 * First assessment after the level test: overall level and what it means, each skill on a
 * CEFR scale, estimated vocabulary, grammar gaps, and a roadmap with time estimates.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssessmentReport(
    a: Assessment,
    goal: LearningGoal?,
    dailyMinutes: Int,
    newPerSession: Int,
    score: TestScore?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xl)) {
        // Overall level and what the learner can do with it.
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(levelBadge(a.level), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(Space.lg))
                Text(stringResource(levelName(a.level)), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
            }
            Spacer(Modifier.height(Space.md))
            Text(stringResource(canDo(a.level)), style = MaterialTheme.typography.bodyLarge)
        }

        if (score != null) {
            Section(stringResource(R.string.assess_skills)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    listOf(Skill.VOCAB, Skill.GRAMMAR, Skill.LISTENING, Skill.READING).forEach { skill ->
                        val lv = a.skillLevels[skill] ?: return@forEach
                        SkillRow(skill, lv, strong = skill == a.strongest, focus = skill == a.focus)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                StatTile(
                    stringResource(R.string.assess_vocab_size),
                    stringResource(R.string.assess_vocab_size_value, NumberFormat.getIntegerInstance().format(a.vocabSize)),
                    Modifier.weight(1f),
                )
                StatTile(
                    stringResource(R.string.assess_score),
                    stringResource(R.string.assess_score_value, score.correct, score.answered),
                    Modifier.weight(1f),
                )
            }
        }

        if (a.grammarGaps.isNotEmpty()) {
            Section(stringResource(R.string.assess_gaps_title)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    a.grammarGaps.forEach { topic ->
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(grammarTopic(topic), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = Space.md, vertical = Space.sm))
                        }
                    }
                }
            }
        }

        Section(stringResource(R.string.assess_roadmap_title)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                a.roadmap.forEachIndexed { i, phase ->
                    PhaseCard(i + 1, phase, a, goal, dailyMinutes, newPerSession)
                }
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                stringResource(R.string.assess_estimate_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(Space.md))
        content()
    }
}

/** Skill name, a six-step A0–C1 scale filled up to the level, and the level itself. */
@Composable
private fun SkillRow(skill: Skill, level: Level, strong: Boolean, focus: Boolean) {
    val growth = MamTheme.growth
    val name = stringResource(skillName(skill))
    val tag = when {
        strong -> stringResource(R.string.assess_strength)
        focus -> stringResource(R.string.assess_focus)
        else -> null
    }
    val description = listOfNotNull(name, levelBadge(level), tag).joinToString(", ")
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (tag != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (strong) MaterialTheme.colorScheme.primaryContainer else growth.budContainer,
                    contentColor = if (strong) MaterialTheme.colorScheme.onPrimaryContainer else growth.onBudContainer,
                ) {
                    Text(tag, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = Space.sm, vertical = 2.dp))
                }
                Spacer(Modifier.width(Space.sm))
            }
            Text(levelBadge(level), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(Space.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Level.entries.forEach { step ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when {
                                step.ordinal > level.ordinal -> growth.stem
                                focus -> growth.bud
                                else -> growth.leaf
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.heightIn(min = 72.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Space.md)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One stage of the roadmap; numbered because the stages are done in order. */
@Composable
private fun PhaseCard(n: Int, phase: RoadmapPhase, a: Assessment, goal: LearningGoal?, minutes: Int, perSession: Int) {
    val title: String
    val body: String
    when (phase.kind) {
        PhaseKind.BASICS -> {
            title = stringResource(R.string.phase_basics_title)
            body = stringResource(R.string.phase_basics_body)
        }
        PhaseKind.FOCUS_SKILL -> {
            val skill = phase.skill ?: Skill.LISTENING
            title = stringResource(R.string.phase_focus_title, stringResource(skillName(skill)))
            body = stringResource(
                when (skill) {
                    Skill.LISTENING -> R.string.phase_focus_listening
                    Skill.VOCAB -> R.string.phase_focus_vocab
                    Skill.GRAMMAR -> R.string.phase_focus_grammar
                    Skill.READING -> R.string.phase_focus_reading
                },
            )
        }
        PhaseKind.GRAMMAR_GAPS -> {
            title = stringResource(R.string.phase_grammar_title)
            body = pluralStringResource(R.plurals.phase_grammar_body, a.grammarGaps.size, a.grammarGaps.size)
        }
        PhaseKind.BUILD_LEVEL -> {
            val lv = levelBadge(phase.level ?: a.level)
            title = stringResource(R.string.phase_build_title, lv)
            body = stringResource(R.string.phase_build_body, lv, stringResource(goalName(goal)), perSession)
        }
        PhaseKind.NEXT_LEVEL -> {
            val next = phase.level ?: a.level
            title = stringResource(R.string.phase_next_title, levelBadge(next))
            body = stringResource(R.string.phase_next_body, stringResource(canDo(next)), a.monthsToNext ?: 0, minutes, a.monthsToNextAt20 ?: 0)
        }
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(Space.lg)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(MamTheme.growth.leaf), contentAlignment = Alignment.Center) {
                Text(n.toString(), style = MaterialTheme.typography.labelLarge, color = MamTheme.growth.onLeaf)
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        if (phase.kind == PhaseKind.NEXT_LEVEL) pluralStringResource(R.plurals.assess_months, a.monthsToNext ?: 0, a.monthsToNext ?: 0)
                        else pluralStringResource(R.plurals.assess_weeks, phase.weeks, phase.weeks),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Space.xs))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

fun skillName(skill: Skill): Int = when (skill) {
    Skill.VOCAB -> R.string.skill_vocab
    Skill.GRAMMAR -> R.string.skill_grammar
    Skill.LISTENING -> R.string.skill_listening
    Skill.READING -> R.string.skill_reading
}

fun goalName(goal: LearningGoal?): Int = when (goal) {
    LearningGoal.TRAVEL -> R.string.goal_travel
    LearningGoal.WORK -> R.string.goal_work
    LearningGoal.IELTS -> R.string.goal_ielts
    else -> R.string.goal_communication
}

fun canDo(level: Level): Int = when (level) {
    Level.A0 -> R.string.cando_a0
    Level.A1 -> R.string.cando_a1
    Level.A2 -> R.string.cando_a2
    Level.B1 -> R.string.cando_b1
    Level.B2 -> R.string.cando_b2
    Level.C1 -> R.string.cando_c1
}

@Composable
fun grammarTopic(key: String): String = stringResource(
    when (key) {
        "be" -> R.string.gt_be
        "present_simple" -> R.string.gt_present_simple
        "there_is" -> R.string.gt_there_is
        "questions" -> R.string.gt_questions
        "possessives" -> R.string.gt_possessives
        "present_continuous" -> R.string.gt_present_continuous
        "articles" -> R.string.gt_articles
        "prepositions" -> R.string.gt_prepositions
        "modals" -> R.string.gt_modals
        "past_simple" -> R.string.gt_past_simple
        "comparatives" -> R.string.gt_comparatives
        "present_perfect" -> R.string.gt_present_perfect
        "past_continuous" -> R.string.gt_past_continuous
        "future" -> R.string.gt_future
        "quantifiers" -> R.string.gt_quantifiers
        "first_conditional" -> R.string.gt_first_conditional
        "second_conditional" -> R.string.gt_second_conditional
        "third_conditional" -> R.string.gt_third_conditional
        "mixed_conditionals" -> R.string.gt_mixed_conditionals
        "passive" -> R.string.gt_passive
        "reported_speech" -> R.string.gt_reported_speech
        "gerund_infinitive" -> R.string.gt_gerund_infinitive
        "relative_clauses" -> R.string.gt_relative_clauses
        "past_perfect" -> R.string.gt_past_perfect
        "wishes" -> R.string.gt_wishes
        "inversion" -> R.string.gt_inversion
        "participle_clauses" -> R.string.gt_participle_clauses
        "cleft_sentences" -> R.string.gt_cleft_sentences
        "linking" -> R.string.gt_linking
        "subjunctive" -> R.string.gt_subjunctive
        else -> R.string.gt_other
    },
)
