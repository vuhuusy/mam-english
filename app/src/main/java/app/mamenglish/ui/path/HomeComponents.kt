package app.mamenglish.ui.path

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mamenglish.R
import app.mamenglish.ui.components.uiLang
import app.mamenglish.ui.theme.MamTheme
import app.mamenglish.ui.theme.Space

/** A leaf: two opposite corners fully rounded, two nearly sharp. Used for completed lessons. */
val LeafShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 12, bottomEndPercent = 50, bottomStartPercent = 12)

private val NodeColumn = 56.dp
private val StemWidth = 3.dp

// ---------------------------------------------------------------------------------------------
// Header: greeting, streak and the last seven days
// ---------------------------------------------------------------------------------------------

@Composable
fun HomeHeader(
    greeting: Greeting,
    streak: Int,
    week: List<DayActivity>,
    onOpenSettings: () -> Unit,
    showStreak: Boolean = true,
    todayCount: Int = 0,
    dailyTarget: Int = 0,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when (greeting) {
                        Greeting.Morning -> R.string.home_greeting_morning
                        Greeting.Afternoon -> R.string.home_greeting_afternoon
                        Greeting.Evening -> R.string.home_greeting_evening
                    },
                ),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title))
            }
        }
        // Until progress has loaded "no streak yet" would be a guess, so the line waits.
        if (showStreak) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (streak > 0) MamTheme.growth.bud else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Space.xs))
            Text(
                if (streak > 0) pluralStringResource(R.plurals.home_streak, streak, streak) else stringResource(R.string.home_streak_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (dailyTarget > 0) {
                Spacer(Modifier.width(Space.md))
                DailyGoal(todayCount, dailyTarget)
            }
        }
        if (showStreak && week.isNotEmpty()) {
            Spacer(Modifier.height(Space.md))
            StreakWeek(week)
        }
    }
}

/** "12/40 today" with a small ring; the ring fills as practice adds up, and turns leaf-green when met. */
@Composable
private fun DailyGoal(done: Int, target: Int) {
    val growth = MamTheme.growth
    val met = done >= target
    val label = stringResource(R.string.home_daily_goal, done, target)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        androidx.compose.material3.CircularProgressIndicator(
            progress = { (done.toFloat() / target).coerceIn(0f, 1f) },
            modifier = Modifier.size(16.dp),
            color = if (met) growth.leaf else growth.bud,
            trackColor = growth.stem,
            strokeWidth = 2.5.dp,
        )
        Spacer(Modifier.width(Space.xs))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Offers the natural voice pack once; downloading starts in the background (progress in Settings). */
@Composable
fun VoicePromptCard(onDownload: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MamTheme.growth.budContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MamTheme.growth.onBudContainer)
                }
                Spacer(Modifier.width(Space.md))
                Text(stringResource(R.string.home_voice_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                stringResource(R.string.home_voice_body, app.mamenglish.data.voice.VoicePacks.APPROX_MB),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_later)) }
                TextButton(onClick = onDownload) { Text(stringResource(R.string.voice_pack_download)) }
            }
        }
    }
}

/** Explains an automatic level change once; dismissing it clears it from the profile. */
@Composable
fun LevelChangeBanner(change: app.mamenglish.data.account.LevelChange, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val up = change.to.ordinal > change.from.ordinal
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (up) MamTheme.growth.budContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (up) MamTheme.growth.onBudContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.padding(start = Space.lg, top = Space.sm, bottom = Space.sm, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (up) R.string.home_level_up else R.string.home_level_down, change.to.cefr),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        }
    }
}

/** Seven small days, oldest first. Read as one sentence by TalkBack, not seven dots. */
@Composable
fun StreakWeek(week: List<DayActivity>, modifier: Modifier = Modifier) {
    val labels = stringArrayResource(R.array.weekday_narrow)
    val studied = week.count { it.studied }
    val description = pluralStringResource(R.plurals.home_week_cd, studied, studied)
    val growth = MamTheme.growth
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        week.forEach { day ->
            Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    labels[day.weekdayIndex],
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.xs))
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    when {
                        day.studied -> Box(Modifier.size(20.dp).clip(LeafShape).background(growth.leaf))
                        day.isToday -> Box(Modifier.size(20.dp).border(2.dp, growth.bud, CircleShape))
                        else -> Box(Modifier.size(8.dp).clip(CircleShape).background(growth.stem))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Today: exactly one primary action
// ---------------------------------------------------------------------------------------------

@Composable
fun TodayCard(
    plan: TodayPlan,
    onReview: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onPractiseWeak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lang = uiLang() // course titles are UI labels
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(Modifier.padding(horizontal = Space.xl, vertical = Space.xl)) {
            Text(
                stringResource(R.string.home_today),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(Space.xs))
            when (plan) {
                is TodayPlan.Review -> {
                    Text(pluralStringResource(R.plurals.path_review_title, plan.due, plan.due), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(Space.xs))
                    Text(stringResource(R.string.path_review_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(Space.lg))
                    PrimaryButton(stringResource(R.string.action_review_now), onReview)
                    plan.nextLesson?.let { next ->
                        TextButton(
                            onClick = { onOpenLesson(next.lesson.id) },
                            modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
                        ) {
                            Text(
                                stringResource(R.string.home_or_next_lesson, next.lesson.title.pick(lang)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                is TodayPlan.Redo -> {
                    Text(stringResource(R.string.home_redo_title, plan.lesson.lesson.title.pick(lang)), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(Space.xs))
                    Text(stringResource(R.string.home_redo_body, plan.lesson.bestScore ?: 0), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(Space.lg))
                    PrimaryButton(stringResource(R.string.home_redo_action), { onOpenLesson(plan.lesson.lesson.id) }, Icons.Rounded.Replay)
                }
                is TodayPlan.Learn -> {
                    Text(plan.lesson.lesson.title.pick(lang), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(Space.xs))
                    Text(lessonSupporting(plan.lesson), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(Space.lg))
                    PrimaryButton(stringResource(R.string.action_start), { onOpenLesson(plan.lesson.lesson.id) }, Icons.Rounded.PlayArrow)
                }
                is TodayPlan.AllDone -> {
                    Text(stringResource(R.string.home_all_done_title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(Space.xs))
                    Text(stringResource(R.string.path_all_done), style = MaterialTheme.typography.bodyMedium)
                    if (plan.weakCount > 0) {
                        Spacer(Modifier.height(Space.lg))
                        PrimaryButton(stringResource(R.string.home_practise_weak), onPractiseWeak)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit, icon: ImageVector? = null) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Space.sm))
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

// ---------------------------------------------------------------------------------------------
// Quick tiles: shown only when there is something to do
// ---------------------------------------------------------------------------------------------

@Composable
fun QuickTile(icon: ImageVector, title: String, body: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MamTheme.growth.budContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MamTheme.growth.onBudContainer, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun QuickTiles(
    sounds: List<String>,
    weakCount: Int,
    onOpenSounds: () -> Unit,
    onOpenWeakWords: () -> Unit,
    modifier: Modifier = Modifier,
    listeningFocus: Boolean = false,
) {
    if (sounds.isEmpty() && weakCount == 0 && !listeningFocus) return
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        if (sounds.isNotEmpty() || listeningFocus) add { m ->
            QuickTile(
                Icons.Rounded.GraphicEq,
                stringResource(if (sounds.isEmpty()) R.string.home_tile_listening_title else R.string.home_tile_sounds_title),
                if (sounds.isEmpty()) stringResource(R.string.home_tile_listening_body)
                else stringResource(R.string.home_tile_sounds_body, sounds.joinToString(" ") { "/$it/" }),
                onOpenSounds,
                m,
            )
        }
        if (weakCount > 0) add { m ->
            QuickTile(
                Icons.Rounded.Psychology,
                stringResource(R.string.home_tile_weak_title),
                pluralStringResource(R.plurals.path_lesson_words, weakCount, weakCount),
                onOpenWeakWords,
                m,
            )
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Side by side only while each tile keeps room for its title at the current font scale;
        // on narrow phones or large text they stack instead of truncating.
        val fontScale = LocalDensity.current.fontScale
        val perTile = (maxWidth - Space.md) / 2
        if (tiles.size == 1 || perTile >= 150.dp * fontScale) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                tiles.forEach { it(Modifier.weight(1f)) }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                tiles.forEach { it(Modifier.fillMaxWidth()) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The path: units with lessons growing along a stem
// ---------------------------------------------------------------------------------------------

@Composable
fun PathTitle(learned: Int) {
    Row(Modifier.fillMaxWidth().padding(top = Space.sm), verticalAlignment = Alignment.Bottom) {
        Text(
            stringResource(R.string.home_path_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (learned > 0) {
            Text(
                pluralStringResource(R.plurals.home_learned, learned, learned),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun UnitHeader(unit: UnitUi, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val lang = uiLang()
    val stage = unit.stage
    val growth = MamTheme.growth
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val stateText = stringResource(if (expanded) R.string.home_unit_collapse else R.string.home_unit_expand)
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = stateText, onClick = onToggle)
            .semantics { stateDescription = stateText }
            .heightIn(min = 64.dp)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(NodeColumn), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        when (stage) {
                            UnitStage.Active -> MaterialTheme.colorScheme.primaryContainer
                            UnitStage.Done -> MaterialTheme.colorScheme.surfaceContainerHigh
                            UnitStage.Upcoming -> MaterialTheme.colorScheme.surfaceContainer
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(unit.unit.emoji, style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f)) {
            Text(
                unit.unit.title.pick(lang),
                style = MaterialTheme.typography.titleMedium,
                color = if (stage == UnitStage.Upcoming) growth.dormant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stage == UnitStage.Done) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = growth.leaf, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Space.xs))
                }
                Text(
                    when (stage) {
                        UnitStage.Upcoming -> pluralStringResource(R.plurals.home_unit_lessons, unit.lessons.size, unit.lessons.size)
                        else -> "${unit.doneCount}/${unit.lessons.size}"
                    } + if (stage == UnitStage.Active) " · " + unit.unit.description.pick(lang) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.sm).rotate(chevron),
        )
    }
}

/** The beginner course folded into one row when the placement test showed it is already known. */
@Composable
fun KnownBasicsRow(units: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val stateText = stringResource(if (expanded) R.string.home_unit_collapse else R.string.home_unit_expand)
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = stateText, onClick = onToggle)
            .semantics { stateDescription = stateText }
            .heightIn(min = 64.dp)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(NodeColumn), contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Box(Modifier.size(20.dp).clip(LeafShape).background(MamTheme.growth.leaf))
            }
        }
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_basics_title), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.home_basics_body, units, units),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.sm).rotate(chevron),
        )
    }
}

/**
 * One lesson on the stem. The stem is drawn behind the row so consecutive rows join into one
 * continuous line; the grown (leaf-coloured) part runs up to the current bud.
 */
@Composable
fun LessonStemRow(
    index: Int,
    lesson: LessonUi,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lang = uiLang()
    val growth = MamTheme.growth
    val status = lesson.status
    val aboveGrown = status != LessonStatus.Locked
    val belowGrown = status == LessonStatus.Done
    val statusText = stringResource(
        when (status) {
            LessonStatus.Done -> R.string.home_status_done
            LessonStatus.Current -> R.string.home_status_current
            LessonStatus.Locked -> R.string.home_status_locked
        },
    )
    val supporting = lessonSupporting(lesson)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .drawBehind {
                val cx = NodeColumn.toPx() / 2
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - cx else cx
                val mid = size.height / 2
                val w = StemWidth.toPx()
                if (!isFirst) {
                    drawLine(if (aboveGrown) growth.leaf else growth.stem, Offset(x, 0f), Offset(x, mid), w, StrokeCap.Butt)
                }
                if (!isLast) {
                    drawLine(if (belowGrown) growth.leaf else growth.stem, Offset(x, mid), Offset(x, size.height), w, StrokeCap.Butt)
                }
            }
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_open_lesson), onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = statusText },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(NodeColumn), contentAlignment = Alignment.Center) {
            LessonNode(index, status)
        }
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f).padding(vertical = Space.sm)) {
            Text(
                lesson.lesson.title.pick(lang),
                style = if (status == LessonStatus.Current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                color = if (status == LessonStatus.Locked) growth.dormant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(Space.sm))
    }
}

/** One line under a lesson title: words and best score, block progress, or "known from the test". */
@Composable
fun lessonSupporting(lesson: LessonUi): String {
    val words = lesson.lesson.wordIds.size
    return when {
        lesson.target != null -> pluralStringResource(R.plurals.home_block_progress, lesson.target, (lesson.known ?: 0).coerceAtMost(lesson.target), lesson.target)
        lesson.testedOut -> stringResource(R.string.home_tested_out)
        lesson.bestScore != null -> pluralStringResource(R.plurals.path_lesson_score, words, words, lesson.bestScore)
        else -> pluralStringResource(R.plurals.path_lesson_words, words, words)
    }
}

/** Done = leaf with a check, Current = bud with an amber ring, Locked = a quiet seed on the stem. */
@Composable
fun LessonNode(index: Int, status: LessonStatus, modifier: Modifier = Modifier) {
    val growth = MamTheme.growth
    when (status) {
        LessonStatus.Done -> Box(
            modifier.size(32.dp).clip(LeafShape).background(growth.leaf),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = growth.onLeaf, modifier = Modifier.size(18.dp))
        }
        LessonStatus.Current -> Box(
            modifier
                .size(Space.touch)
                .background(MaterialTheme.colorScheme.background, CircleShape) // masks the stem behind the ring
                .border(3.dp, growth.bud, CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(growth.budContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(index.toString(), style = MaterialTheme.typography.titleMedium, color = growth.onBudContainer)
        }
        LessonStatus.Locked -> Box(
            modifier
                .size(18.dp)
                .background(MaterialTheme.colorScheme.background, CircleShape)
                .border(2.dp, growth.dormant, CircleShape), // ≥3:1 so "not yet open" reads without colour vision
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Loading and error
// ---------------------------------------------------------------------------------------------

/** Static placeholder blocks in the shape of the real layout (no shimmer: nothing moves unasked). */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier.fillMaxWidth().clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Box(Modifier.width(200.dp).height(28.dp).clip(MaterialTheme.shapes.small).background(block))
        Box(Modifier.width(140.dp).height(16.dp).clip(MaterialTheme.shapes.small).background(block))
        Box(Modifier.fillMaxWidth().height(40.dp).clip(MaterialTheme.shapes.small).background(block))
        Box(Modifier.fillMaxWidth().height(184.dp).clip(MaterialTheme.shapes.extraLarge).background(block))
        repeat(4) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(NodeColumn), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(block))
                }
                Spacer(Modifier.width(Space.sm))
                Box(Modifier.fillMaxWidth(0.6f).height(18.dp).clip(MaterialTheme.shapes.small).background(block))
            }
        }
    }
}

@Composable
fun HomeError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = Space.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.home_error), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Space.lg))
        FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.action_again)) }
    }
}
