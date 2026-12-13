package app.liftlog

import app.liftlog.model.LIBRARY
import app.liftlog.ui.motionFor
import app.liftlog.ui.motionFrame
import app.liftlog.ui.motionId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MotionTest {
    /** The Kotlin figure must draw what the web engine draws: same ops, same colours, same coordinates. */
    @Test fun kotlinFramesMatchTheWebEngine() {
        var n = 0
        MOTION_GOLDEN.lines().filter { it.isNotBlank() }.forEach { row ->
            val c = row.split("|"); val name = c[0]; val muscle = c[1]; val equip = c[2]; val u = c[3]
            val kinds = c[4]; val cols = c[5]; val s1 = c[6]; val s2 = c[7]
            val ops = motionFrame(motionFor(name, muscle, equip), u.toFloat())
            var a = 0.0; var b = 0.0; var i = 0
            ops.forEach { o -> o.v.forEach { v -> i++; a += v; b += v * (i % 7 + 1) } }
            val label = "$name ($equip) at $u"
            assertEquals(kinds, ops.joinToString("") { it.kind.toString() }, "op kinds for $label")
            assertEquals(cols, ops.joinToString("") { it.col.toString() }, "colours for $label")
            // Float (Kotlin) against double (JS) drifts a little per number; a real port bug is off by tens.
            assertTrue(abs(a - s1.toDouble()) < 0.6 + i * 0.002, "coordinates for $label: $a vs $s1")
            assertTrue(abs(b - s2.toDouble()) < 3.0 + i * 0.01, "weighted coordinates for $label: $b vs $s2")
            n++
        }
        assertTrue(n > 500, "golden rows: $n")
    }

    @Test fun everyLibraryExerciseHasAFigureThatStaysInTheBox() {
        LIBRARY.forEach { x ->
            val p = motionFor(x)
            listOf(0f, 0.2f, 0.45f, 0.7f, 0.95f).forEach { u ->
                motionFrame(p, u).forEach { o ->
                    o.v.forEach { v -> assertTrue(v.isFinite() && v > -60 && v < 320, "${x.name} at $u: $v") }
                }
            }
        }
    }

    @Test fun namesPickTheRightMove() {
        assertEquals("bench", motionId("Bench Press (Barbell)", "Chest"))
        assertEquals("squat", motionId("Hack Squat (Machine)", "Quads"))
        assertEquals("pull_up", motionId("Chin Up", "Back"))
        assertEquals("leg_ext", motionId("Leg Extension (Machine)", "Quads"))
        assertEquals("rear_fly", motionId("Rear Delt Reverse Fly (Dumbbell)", "Shoulders"))
        assertEquals("chop", motionId("Standing Wood Chop (Cable)", "Abs"))
        assertEquals("walk", motionId("Walking", "Cardio"))
        // A custom exercise with an unknown name falls back to its muscle.
        assertEquals("curl", motionId("My Weird Thing", "Biceps"))
        assertEquals("idle", motionId("Something", "Other"))
    }
}
