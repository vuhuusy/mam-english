package app.mamenglish.domain.placement

import app.mamenglish.data.account.Level
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What a stage of the suggested roadmap is about; the UI turns each into a titled card. */
enum class PhaseKind {
    /** Beginner course: greetings, numbers, family… (true beginners). */
    BASICS,
    /** One skill is clearly behind the others: practise it daily first. */
    FOCUS_SKILL,
    /** Grammar points answered wrongly at or below the learner's level. */
    GRAMMAR_GAPS,
    /** Vocabulary of the learner's own level, on the topics of their goal. */
    BUILD_LEVEL,
    /** Working towards the next CEFR level. */
    NEXT_LEVEL,
}

data class RoadmapPhase(
    val kind: PhaseKind,
    /** Rough length at the learner's daily minutes. */
    val weeks: Int,
    val level: Level? = null,
    val skill: Skill? = null,
)

data class Assessment(
    val level: Level,
    val skillLevels: Map<Skill, Level>,
    /** Best skill, when it is clearly ahead of the weakest. */
    val strongest: Skill?,
    /** Skill a full level or more behind the overall level: the focus of the first weeks. */
    val focus: Skill?,
    val vocabSize: Int,
    val grammarGaps: List<String>,
    val nextLevel: Level?,
    /** Months to the next level at the chosen daily minutes, and at 20 minutes a day for comparison. */
    val monthsToNext: Int?,
    val monthsToNextAt20: Int?,
    val roadmap: List<RoadmapPhase>,
)

/**
 * Turns a placement result into a first assessment and a suggested roadmap. Time estimates use
 * Cambridge's published guided-learning-hour ranges per CEFR step, so they are honest about how
 * long a level takes; the UI labels them as estimates.
 */
object Assessor {

    /** Approximate guided learning hours to move up from each level. */
    private val HOURS_TO_NEXT = mapOf(
        Level.A0 to 90, Level.A1 to 100, Level.A2 to 180, Level.B1 to 200, Level.B2 to 200, Level.C1 to 250,
    )

    fun assess(
        level: Level,
        skillLevels: Map<Skill, Level>,
        vocabSize: Int,
        grammarGaps: List<String>,
        dailyMinutes: Int,
        newWordsPerDay: Int,
    ): Assessment {
        val skills = skillLevels.ifEmpty { Skill.entries.associateWith { level } }
        val weakest = skills.minByOrNull { it.value.ordinal }
        val best = skills.maxByOrNull { it.value.ordinal }
        val focus = weakest?.takeIf { level != Level.A0 && it.value.ordinal < level.ordinal }?.key
        val strongest = best?.takeIf { weakest != null && it.value.ordinal > weakest.value.ordinal }?.key
        // A true beginner's first goal is A1 itself (the basics and A1 words), so their "next level"
        // is A2, counting the hours for both steps.
        val next = Level.entries.getOrNull(level.ordinal + if (level == Level.A0) 2 else 1)
        val hours = if (level == Level.A0) (HOURS_TO_NEXT.getValue(Level.A0) + HOURS_TO_NEXT.getValue(Level.A1)) else HOURS_TO_NEXT[level]
        val months = hours?.let { monthsFor(it, dailyMinutes) }
        val months20 = hours?.let { monthsFor(it, 20) }

        val roadmap = buildList {
            if (level == Level.A0) {
                add(RoadmapPhase(PhaseKind.BASICS, weeks = weeksForWords(108, newWordsPerDay).coerceAtLeast(2), level = Level.A1))
            }
            if (focus != null) add(RoadmapPhase(PhaseKind.FOCUS_SKILL, weeks = 3, skill = focus))
            if (grammarGaps.isNotEmpty()) add(RoadmapPhase(PhaseKind.GRAMMAR_GAPS, weeks = (grammarGaps.size).coerceIn(1, 4)))
            // Vocabulary stage at the vocabulary level: the eight goal blocks of about 20 words each.
            val vocabLevel = skills[Skill.VOCAB] ?: level
            val buildLevel = if (vocabLevel == Level.A0) Level.A1 else vocabLevel
            add(RoadmapPhase(PhaseKind.BUILD_LEVEL, weeks = weeksForWords(160, newWordsPerDay), level = buildLevel))
            if (next != null && months != null) add(RoadmapPhase(PhaseKind.NEXT_LEVEL, weeks = months * 4, level = next))
        }

        return Assessment(level, skills, strongest, focus, vocabSize, grammarGaps, next, months, months20, roadmap)
    }

    /** Months of daily practice for [hours] of study, at least one. */
    fun monthsFor(hours: Int, dailyMinutes: Int): Int =
        ceil(hours * 60.0 / dailyMinutes.coerceAtLeast(1) / 30.0).roundToInt().coerceAtLeast(1)

    private fun weeksForWords(words: Int, perDay: Int): Int = ceil(words.toDouble() / perDay.coerceAtLeast(1) / 7).roundToInt().coerceAtLeast(1)
}
