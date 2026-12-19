package app.handwritingflashcards.core

import java.time.LocalDate
import kotlin.math.roundToInt

enum class Rating { AGAIN, HARD, GOOD, EASY }

data class SrsState(
    val reps: Int = 0,
    val intervalDays: Int = 0,
    val ease: Double = 2.5,
    val lapses: Int = 0,
)

fun epochDay(): Long = LocalDate.now().toEpochDay()

/**
 * SM-2 style scheduler with four grades and whole-day granularity.
 * "Again" returns the card tomorrow; there is no intra-day relearning queue (see README, design decisions).
 */
object Scheduler {
    const val MIN_EASE = 1.3
    const val MAX_EASE = 3.0
    const val MAX_INTERVAL_DAYS = 3650

    fun next(s: SrsState, r: Rating): SrsState {
        if (r == Rating.AGAIN) {
            // Failing a brand-new card is not a lapse and must not cut its ease.
            val isNew = s.reps == 0 && s.intervalDays == 0
            return SrsState(
                reps = 0,
                intervalDays = 1,
                ease = if (isNew) s.ease.coerceIn(MIN_EASE, MAX_EASE) else (s.ease - 0.2).coerceAtLeast(MIN_EASE),
                lapses = if (isNew) s.lapses else s.lapses + 1,
            )
        }
        val interval = when (s.reps) {
            0 -> if (r == Rating.EASY) 3 else 1
            1 -> when (r) {
                Rating.HARD -> 3
                Rating.EASY -> 8
                else -> 6
            }
            else -> {
                val factor = when (r) {
                    Rating.HARD -> 1.2
                    Rating.EASY -> s.ease * 1.3
                    else -> s.ease
                }
                maxOf(s.intervalDays + 1, (s.intervalDays * factor).roundToInt())
            }
        }
        val delta = when (r) {
            Rating.HARD -> -0.15
            Rating.EASY -> 0.15
            else -> 0.0
        }
        return SrsState(
            s.reps + 1,
            interval.coerceIn(1, MAX_INTERVAL_DAYS),
            (s.ease + delta).coerceIn(MIN_EASE, MAX_EASE),
            s.lapses,
        )
    }

    fun formatInterval(days: Int): String = when {
        days < 30 -> "${days}d"
        days < 365 -> "${maxOf(1, (days / 30.44).roundToInt())}mo"
        else -> "${(days / 36.525).roundToInt() / 10.0}y"
    }
}
