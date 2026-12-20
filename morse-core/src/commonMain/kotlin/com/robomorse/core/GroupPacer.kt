package com.robomorse.core

/**
 * Spaces the characters of a group to match how fast the learner actually answers.
 *
 * When characters come faster than the learner can type them, they fall behind and have
 * to hold letters in memory while new ones arrive; one slip then tends to take the rest
 * of the group with it. So the silence between characters is set to about the time the
 * learner needs per character (the 75th percentile of recent response times), never less
 * than normal spacing. As answers get quicker, the gap shrinks back towards normal.
 * Characters themselves stay at full speed, so their sound doesn't change.
 */
class GroupPacer(startGapMs: Double = DEFAULT_GAP_MS) {
    private val recent = ArrayDeque<Double>()

    /** Silence to leave between characters of a group, in milliseconds. */
    var gapMs: Double = startGapMs.coerceIn(MIN_GAP_MS, MAX_GAP_MS)
        private set

    /** A correct, timed answer [rtMs] after its character ended. */
    fun recordTime(rtMs: Double) {
        // A very slow answer means a distraction, not reading speed: leave it out.
        if (rtMs < 0 || rtMs > MAX_COUNTED_RT_MS) return
        recent.addLast(rtMs)
        while (recent.size > WINDOW) recent.removeFirst()
        if (recent.size < MIN_SAMPLES) return
        val sorted = recent.sorted()
        val target = sorted[(sorted.size * 3) / 4]
        gapMs = (gapMs + SMOOTHING * (target - gapMs)).coerceIn(MIN_GAP_MS, MAX_GAP_MS)
    }

    /** A character of a longer group was missed: a little more room next time. */
    fun recordMiss() {
        gapMs = (gapMs + MISS_STEP_MS).coerceIn(MIN_GAP_MS, MAX_GAP_MS)
    }

    companion object {
        const val DEFAULT_GAP_MS = 1000.0
        const val MIN_GAP_MS = 0.0
        const val MAX_GAP_MS = 2000.0
        const val MAX_COUNTED_RT_MS = 3000.0
        const val WINDOW = 24
        const val MIN_SAMPLES = 6
        const val SMOOTHING = 0.25
        const val MISS_STEP_MS = 100.0
    }
}
