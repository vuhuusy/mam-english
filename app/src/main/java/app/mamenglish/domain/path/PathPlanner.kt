package app.mamenglish.domain.path

import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import app.mamenglish.data.vocab.VocabCategory
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.data.vocab.VocabIndexRow

/** A lesson on the personalised path: a course lesson, or a block of graded vocabulary. */
data class PlannedLesson(
    val lesson: Lesson,
    /** Course lesson the placement test showed the learner already knows. */
    val testedOut: Boolean = false,
    /** For vocabulary blocks: words of this block already in the learner's deck, and the goal. */
    val known: Int? = null,
    val target: Int? = null,
)

data class PlannedUnit(val unit: CourseUnit, val lessons: List<PlannedLesson>, val level: Level? = null)

/**
 * Builds the learner's path: the beginner course (parts already known are marked tested-out), then
 * one stage per CEFR level from the learner's level up to C1, each made of vocabulary blocks on the
 * topics that matter most for their goal. Pure: all inputs are passed in, so it is unit-tested.
 */
object PathPlanner {

    /** Words of a block to learn before it counts as done (about three sessions). */
    const val BLOCK_TARGET = 20
    private const val BLOCKS_PER_LEVEL = 8
    private const val MIN_BLOCK = 10

    fun plan(
        course: List<CourseUnit>,
        level: Level?,
        goal: LearningGoal?,
        index: List<VocabIndexRow>,
        categories: List<VocabCategory>,
        known: Set<String>,
        /** Vocabulary level from the test, if it differs from the overall level. */
        vocabLevel: Level? = null,
    ): List<PlannedUnit> {
        val lvl = level ?: Level.A0
        // Vocabulary stages start at the vocabulary level: a strong grammarian with a small
        // vocabulary should not skip the words they don't know yet.
        val vocabStart = minOf(lvl.ordinal, (vocabLevel ?: lvl).ordinal)
        val testedOutUnits = when (lvl) {
            Level.A0 -> 0
            Level.A1 -> minOf(2, course.size)
            else -> course.size
        }
        val courseUnits = course.mapIndexed { i, u ->
            PlannedUnit(u, u.lessons.map { PlannedLesson(it, testedOut = i < testedOutUnits) }, Level.A1)
        }
        val names = categories.associateBy { it.group to it.id }
        val stages = Level.entries.filter { it.ordinal >= maxOf(vocabStart, Level.A1.ordinal) }.mapNotNull { stage ->
            val blocks = blocksFor(stage, goal, index)
            if (blocks.isEmpty()) return@mapNotNull null
            val lessons = blocks.map { (group, key, ids) ->
                val cat = names[group to key]
                val title = cat?.name ?: Bilingual(key, key)
                PlannedLesson(
                    lesson = Lesson(blockId(stage, group, key), title, emptyList()),
                    known = ids.count { it in known },
                    target = minOf(BLOCK_TARGET, ids.size),
                )
            }
            PlannedUnit(
                CourseUnit(
                    id = "level-${stage.name}",
                    title = Bilingual("Từ vựng ${stage.cefr}", "${stage.cefr} vocabulary"),
                    description = goalLine(goal),
                    emoji = STAGE_EMOJI[stage] ?: "\uD83C\uDF31",
                    lessons = lessons.map { it.lesson },
                ),
                lessons,
                stage,
            )
        }
        return courseUnits + stages
    }

    fun blockId(level: Level, group: VocabGroup, key: String) = "vocab:${level.cefr}:${group.key}:$key"

    /** Goal-ordered blocks with enough words at this level; a goal-specific domain block leads. */
    private fun blocksFor(level: Level, goal: LearningGoal?, index: List<VocabIndexRow>): List<Triple<VocabGroup, String, List<String>>> {
        val atLevel = index.filter { it.level == level.cefr }
        val byTopic = atLevel.groupBy { it.topic }.mapValues { e -> e.value.map { it.id } }
        val byDomain = atLevel.groupBy { it.domain }.mapValues { e -> e.value.map { it.id } }
        val lead = when (goal) {
            LearningGoal.IELTS -> "academic"
            LearningGoal.WORK -> "business"
            LearningGoal.TRAVEL -> "travel"
            else -> null
        }?.let { d -> byDomain[d]?.takeIf { it.size >= MIN_BLOCK }?.let { Triple(VocabGroup.DOMAIN, d, it) } }
        val topics = (TOPIC_ORDER[goal ?: LearningGoal.COMMUNICATION] ?: emptyList())
            .mapNotNull { t -> byTopic[t]?.takeIf { it.size >= MIN_BLOCK }?.let { Triple(VocabGroup.TOPIC, t, it) } }
        return (listOfNotNull(lead) + topics).take(BLOCKS_PER_LEVEL)
    }

    private fun goalLine(goal: LearningGoal?) = when (goal) {
        LearningGoal.IELTS -> Bilingual("Chủ đề học thuật cho IELTS", "Academic topics for IELTS")
        LearningGoal.WORK -> Bilingual("Chủ đề cho công việc", "Topics for work")
        LearningGoal.TRAVEL -> Bilingual("Chủ đề cho du lịch", "Topics for travel")
        else -> Bilingual("Chủ đề giao tiếp hằng ngày", "Everyday conversation topics")
    }

    private val STAGE_EMOJI = mapOf(
        Level.A1 to "\uD83C\uDF31", Level.A2 to "\uD83C\uDF3F", Level.B1 to "\uD83C\uDF33",
        Level.B2 to "\uD83C\uDF32", Level.C1 to "\uD83C\uDFD4\uFE0F",
    )

    private val TOPIC_ORDER = mapOf(
        LearningGoal.COMMUNICATION to listOf("people", "family", "feelings", "food", "home", "shopping", "leisure", "time",
            "communication", "travel", "actions", "describing", "body", "clothes", "nature", "work", "school", "media", "society", "thinking"),
        LearningGoal.TRAVEL to listOf("travel", "food", "shopping", "time", "numbers", "communication", "people", "leisure",
            "nature", "body", "describing", "actions", "home", "clothes", "feelings", "media", "society", "work", "school", "thinking"),
        LearningGoal.WORK to listOf("work", "communication", "numbers", "time", "thinking", "society", "shopping", "people",
            "media", "describing", "actions", "science", "school", "feelings", "travel", "home", "food", "leisure", "body", "nature"),
        LearningGoal.IELTS to listOf("thinking", "society", "school", "science", "media", "nature", "work", "describing",
            "communication", "body", "feelings", "travel", "actions", "people", "time", "numbers", "home", "food", "leisure", "shopping"),
    )
}
