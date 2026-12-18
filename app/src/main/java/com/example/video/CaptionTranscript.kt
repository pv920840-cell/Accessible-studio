package com.example.video

/**
 * Transcript rules, kept free of Android types so the same rules run in the app and in tests.
 *
 * A caption cut always removes the caption's whole time range. A word cut is offered only for a
 * word whose own times the recognizer measured. Nothing here estimates a boundary.
 */
object CaptionTranscript {

    fun toSrt(cues: List<SubtitleCue>): String =
        cues.sortedBy { it.startMs }.mapIndexed { index, cue ->
            "${index + 1}\n${stamp(cue.startMs)} --> ${stamp(cue.endMs)}\n${cue.text.trim()}\n"
        }.joinToString("\n")

    fun stamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        return "%02d:%02d:%02d,%03d".format(
            clamped / 3_600_000,
            (clamped / 60_000) % 60,
            (clamped / 1000) % 60,
            clamped % 1000
        )
    }

    /** The range a caption cut removes: the whole spoken span of that caption. */
    fun captionRange(cue: SubtitleCue): Pair<Long, Long> = cue.startMs to cue.endMs

    /** A word cut needs that word's measured times; otherwise there is nothing honest to cut. */
    fun wordRange(cue: SubtitleCue, wordIndex: Int): Pair<Long, Long>? {
        val word = cue.wordTimings.getOrNull(wordIndex) ?: return null
        return if (word.endMs > word.startMs) word.startMs to word.endMs else null
    }

    fun withoutWord(cue: SubtitleCue, wordIndex: Int): SubtitleCue {
        if (wordIndex !in cue.wordTimings.indices) return cue
        val remaining = cue.wordTimings.filterIndexed { index, _ -> index != wordIndex }
        return cue.copy(
            text = remaining.joinToString(" ") { it.text }.ifBlank { cue.text },
            wordTimings = remaining
        )
    }

    /** What the panel says before he chooses, so the kind of cut is never a surprise. */
    fun summary(cues: List<SubtitleCue>): String {
        if (cues.isEmpty()) return "There are no captions to edit yet."
        val withWords = cues.count { it.wordTimings.isNotEmpty() }
        val words = cues.sumOf { it.wordTimings.size }
        return if (withWords == 0) {
            "${cues.size} captions. No caption has measured word times, so a cut removes one caption's whole time range."
        } else {
            "${cues.size} captions. $withWords of them have measured word times, $words words in all. " +
                "Those can be cut word by word; every other caption cuts its whole time range."
        }
    }
}
