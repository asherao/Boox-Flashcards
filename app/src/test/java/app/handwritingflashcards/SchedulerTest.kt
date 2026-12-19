package app.handwritingflashcards

import app.handwritingflashcards.core.Rating
import app.handwritingflashcards.core.Scheduler
import app.handwritingflashcards.core.SrsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulerTest {
    @Test fun againResetsAndCountsLapse() {
        val n = Scheduler.next(SrsState(reps = 5, intervalDays = 30, ease = 2.5, lapses = 1), Rating.AGAIN)
        assertEquals(0, n.reps); assertEquals(1, n.intervalDays); assertEquals(2, n.lapses)
        assertEquals(2.3, n.ease, 1e-9)
    }

    @Test fun firstReviewIntervals() {
        assertEquals(1, Scheduler.next(SrsState(), Rating.GOOD).intervalDays)
        assertEquals(3, Scheduler.next(SrsState(), Rating.EASY).intervalDays)
    }

    @Test fun easeIsClamped() {
        var s = SrsState(reps = 3, intervalDays = 10, ease = 1.35)
        repeat(5) { s = Scheduler.next(s, Rating.HARD) }
        assertEquals(Scheduler.MIN_EASE, s.ease, 1e-9)
        s = SrsState(reps = 3, intervalDays = 10, ease = 2.95)
        repeat(5) { s = Scheduler.next(s, Rating.EASY) }
        assertEquals(Scheduler.MAX_EASE, s.ease, 1e-9)
    }

    @Test fun intervalsAlwaysGrowForPassingGrades() {
        for (r in listOf(Rating.HARD, Rating.GOOD, Rating.EASY)) {
            val s = SrsState(reps = 4, intervalDays = 7, ease = 2.0)
            assertTrue(Scheduler.next(s, r).intervalDays > s.intervalDays)
        }
    }

    @Test fun formatsIntervals() {
        assertEquals("1d", Scheduler.formatInterval(1))
        assertEquals("2mo", Scheduler.formatInterval(60))
    }

    @Test fun againOnNewCardIsNotALapse() {
        val n = Scheduler.next(SrsState(), Rating.AGAIN)
        assertEquals(0, n.lapses)
        assertEquals(2.5, n.ease, 1e-9)
        assertEquals(1, n.intervalDays)
    }

    @Test fun intervalIsCapped() {
        var s = SrsState(reps = 20, intervalDays = 3000, ease = 3.0)
        repeat(10) { s = Scheduler.next(s, Rating.EASY) }
        assertTrue(s.intervalDays <= Scheduler.MAX_INTERVAL_DAYS)
    }
}
