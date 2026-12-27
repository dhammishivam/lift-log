package app.liftlog

import app.liftlog.logic.*
import app.liftlog.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bench in a 10-set home routine and a 4-set gym routine: "previous" follows the routine, records stay shared. */
class RoutineHistoryTest {
    private val home = Routine(id = "r_home", name = "Home Workout", exercises = listOf(item(BENCH, set(null, null))))
    private val chest = Routine(id = "r_chest", name = "Chest", exercises = listOf(item(BENCH, set(null, null))))
    private val homeSets = Array(10) { set(40.0, 12.0) }
    private val gymSets = Array(4) { set(80.0, 6.0) }
    private val idx = Index(data(
        workout("w1", at(2026, 12, 20), item(BENCH, *homeSets), title = "Home Workout").copy(routineId = "r_home"),
        workout("w2", at(2026, 12, 22), item(BENCH, *gymSets), title = "Chest").copy(routineId = "r_chest"),
        // Imported from Hevy: no routine id, but the title matches Home Workout.
        workout("w3", at(2026, 12, 24), item(BENCH, *Array(10) { set(42.5, 12.0) }), title = "home workout", src = "hevy"),
        routines = listOf(home, chest),
    ))
    private val now = at(2026, 12, 27)

    @Test fun previousFollowsTheRoutine() {
        assertEquals(10, idx.prevSets(BENCH, now, null, "r_home")!!.size)
        assertEquals(42.5, idx.prevSets(BENCH, now, null, "r_home")!![0].kg) // the Hevy one, matched by title
        assertEquals(4, idx.prevSets(BENCH, now, null, "r_chest")!!.size)
        // No routine: the latest anywhere.
        assertEquals(42.5, idx.prevSets(BENCH, now, null)!![0].kg)
    }

    @Test fun theChoiceOverridesTheDefault() {
        assertEquals(4, idx.prevSets(BENCH, now, null, "r_home", "r_chest")!!.size)
        assertEquals(42.5, idx.prevSets(BENCH, now, null, "r_chest", "all")!![0].kg)
        assertNull(idx.prevSets(BENCH, now, null, "r_new", "new"))
        // A new routine without its own history falls back to the latest anywhere.
        assertEquals(42.5, idx.prevSets(BENCH, now, null, "r_new")!![0].kg)
    }

    @Test fun suggestionsUseTheRoutinesHistory() {
        val a = Active(id = "a", start = now, routineId = "r_chest", exercises = listOf(item(BENCH, *Array(4) { WSet() })))
        // Built on the gym's 80 kg sets, not the home 42.5 kg ones.
        assertTrue((idx.sugFor(a, 0, 0)?.kg ?: 0.0) >= 80.0)
    }
}
