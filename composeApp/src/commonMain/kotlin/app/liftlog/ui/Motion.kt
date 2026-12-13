package app.liftlog.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import app.liftlog.model.Exercise
import app.liftlog.model.MOTION_JSON
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * The animated exercise figure. A port of shared/motion.js (the web twin): keep the two in step.
 * Patterns and name rules come from shared/motion.json via MOTION_JSON (tools/motion_sync.py).
 * motionFrame() works in a 240x220 box and returns draw ops; colour roles: b body, d far limb, e equipment, g background.
 */

private const val L_T = 62f; private const val L_UA = 34f; private const val L_FA = 32f
private const val L_TH = 46f; private const val L_SH = 44f; private const val L_FT = 11f

typealias Pt = FloatArray
private fun pt(x: Float, y: Float) = floatArrayOf(x, y)
private fun polar(a: Pt, d: Float, l: Float): Pt { val r = d * PI.toFloat() / 180f; return pt(a[0] + cos(r) * l, a[1] + sin(r) * l) }
private fun angOf(a: Pt, b: Pt) = (atan2(b[1] - a[1], b[0] - a[0]) * 180f / PI.toFloat())
private fun lerpF(a: Float, b: Float, w: Float) = a + (b - a) * w
private fun lerpP(a: Pt, b: Pt, w: Float) = pt(lerpF(a[0], b[0], w), lerpF(a[1], b[1], w))
private fun ease(x: Float) = if (x < .5f) 2 * x * x else 1 - (-2 * x + 2).pow(2) / 2

private fun ik(a: Pt, b: Pt, l1: Float, l2: Float, pref: String): Pt {
    val dx = b[0] - a[0]; val dy = b[1] - a[1]; val d = hypot(dx, dy)
    if (d < 0.001f) return pt(a[0] + l1, a[1])
    val dc = max(abs(l1 - l2) + 0.01f, min(d, l1 + l2 - 0.01f))
    val an = atan2(dy, dx); val c = acos(((l1 * l1 + dc * dc - l2 * l2) / (2 * l1 * dc)).coerceIn(-1f, 1f))
    val p1 = pt(a[0] + cos(an + c) * l1, a[1] + sin(an + c) * l1); val p2 = pt(a[0] + cos(an - c) * l1, a[1] + sin(an - c) * l1)
    fun k(p: Pt) = when (pref) { "u" -> -p[1]; "f" -> p[0]; "b" -> -p[0]; else -> p[1] }
    return if (k(p1) >= k(p2)) p1 else p2
}

private fun normA(a: Float): Float { var x = ((a + 180) % 360 + 360) % 360 - 180; if (x == -180f) x = 180f; return x }

/**
 * Two-bone IK that respects anatomy. [knee]: the shin folds back behind the thigh; otherwise (elbow) the forearm
 * folds forward of the upper arm. [fc] is 1 when the body's front is the torso's t + 90 side, -1 lying face down.
 */
private fun ikA(a: Pt, b: Pt, l1: Float, l2: Float, knee: Boolean, fc: Int): Pt {
    val dx = b[0] - a[0]; val dy = b[1] - a[1]; val d = hypot(dx, dy)
    if (d < 0.001f) return pt(a[0] + l1, a[1])
    val dc = max(abs(l1 - l2) + 0.01f, min(d, l1 + l2 - 0.01f))
    val an = atan2(dy, dx); val c = acos(((l1 * l1 + dc * dc - l2 * l2) / (2 * l1 * dc)).coerceIn(-1f, 1f))
    val c1 = pt(a[0] + cos(an + c) * l1, a[1] + sin(an + c) * l1); val c2 = pt(a[0] + cos(an - c) * l1, a[1] + sin(an - c) * l1)
    fun bend(p: Pt) = normA(angOf(p, b) - angOf(a, p)) * fc * (if (knee) 1 else -1)
    return if (bend(c1) >= bend(c2)) c1 else c2
}

// Muscle silhouettes: half-widths at evenly spaced knots along each segment, front (anterior) side then back side.
private fun f(vararg v: Float) = v
private val MUS = mapOf(
    "th" to (f(8.4f, 10.2f, 10.6f, 9.6f, 8f, 6.4f, 5.6f) to f(8.8f, 9f, 8.4f, 7.4f, 6.4f, 5.6f, 5.2f)),
    "sh" to (f(5.4f, 5f, 4.6f, 4.2f, 3.7f, 3.2f, 2.9f) to f(5.6f, 8.2f, 9f, 7.6f, 5.4f, 3.8f, 3.1f)),
    "ua" to (f(8.8f, 7.4f, 6.6f, 7.8f, 7.4f, 6f, 4.8f) to f(8.8f, 8.4f, 8f, 7.4f, 6.4f, 5.4f, 4.8f)),
    "fa" to (f(5f, 6f, 6.2f, 5.4f, 4.4f, 3.6f, 3.1f) to f(5f, 6.2f, 6.4f, 5.4f, 4.4f, 3.6f, 3.1f)),
    "to" to (f(9f, 8.6f, 8.2f, 8.6f, 9.4f, 11f, 13.2f, 12.4f, 9.6f) to f(12.6f, 13.2f, 10.6f, 8.6f, 9.2f, 10.6f, 11.8f, 12f, 10.6f)),
    "tf" to (f(13.4f, 12.2f, 11.2f, 11.8f, 13.2f, 15.6f, 17.8f, 18.4f, 16.4f) to f(13.4f, 12.2f, 11.2f, 11.8f, 13.2f, 15.6f, 17.8f, 18.4f, 16.4f)),
    "nk" to (f(5.4f, 5f, 4.8f) to f(8f, 6.2f, 5f)),
    "ft" to (f(3.4f, 3.2f, 2.8f, 2.2f, 1.6f) to f(2.8f, 2.6f, 2.4f, 2.2f, 1.6f)),
)
// Muscle definition lines as (s, f) points: s along the segment, f across it (1 front edge, -1 back edge).
private val DEF: Map<String, List<FloatArray>> = mapOf(
    "to" to listOf(f(0.64f, 1f, 0.69f, 0.55f, 0.73f, 0.1f), f(0.42f, 0.9f, 0.5f, 0.6f), f(0.5f, 0.92f, 0.57f, 0.62f), f(0.16f, -1f, 0.08f, -0.4f)),
    "tf" to listOf(f(0.7f, -0.95f, 0.65f, -0.45f, 0.69f, 0f), f(0.7f, 0.95f, 0.65f, 0.45f, 0.69f, 0f), f(0.62f, 0f, 0.18f, 0f), f(0.5f, -0.4f, 0.5f, 0.4f), f(0.38f, -0.38f, 0.38f, 0.38f)),
    "ua" to listOf(f(0.3f, 1f, 0.36f, 0.1f, 0.3f, -0.85f)),
    "th" to listOf(f(0.22f, 0.35f, 0.55f, 0.25f, 0.85f, 0.55f)),
    "sh" to listOf(f(0.12f, -0.45f, 0.3f, -0.7f, 0.55f, -0.3f)),
)

private fun prof(p: FloatArray, s: Float): Float {
    val x = s * (p.size - 1); val i = min(p.size - 2, floor(x).toInt()); val fr = x - i; val w = (1 - cos(fr * PI.toFloat())) / 2
    return p[i] + (p[i + 1] - p[i]) * w
}

private fun musPts(a: Pt, b: Pt, nf: Float, pf: FloatArray, pb: FloatArray): FloatArray {
    val th = angOf(a, b); val dir = if (normA(th - nf) > 0) 1 else -1; val n = 10
    val out = FloatArray(56); var k = 0
    fun put(q: Pt) { out[k++] = q[0]; out[k++] = q[1] }
    for (i in 0..n) put(polar(lerpP(a, b, i / n.toFloat()), nf, prof(pf, i / n.toFloat())))
    for (j in 1..3) put(polar(b, nf + dir * 45f * j, pf.last() + (pb.last() - pf.last()) * j / 4f))
    for (i in n downTo 0) put(polar(lerpP(a, b, i / n.toFloat()), nf + 180, prof(pb, i / n.toFloat())))
    for (j in 1..3) put(polar(a, nf + 180 + dir * 45f * j, pb[0] + (pf[0] - pb[0]) * j / 4f))
    return out
}

/** A point on a muscle segment: s along it, f across it (positive towards the front edge). */
private fun onSeg(a: Pt, b: Pt, nf: Float, pf: FloatArray, pb: FloatArray, s: Float, fr: Float): Pt {
    val c = lerpP(a, b, s)
    return if (fr >= 0) polar(c, nf, prof(pf, s) * fr) else polar(c, nf + 180, prof(pb, s) * -fr)
}

class MoKf(
    val hip: Pt, val t: Float?, val n: Float?, val sy: Float?, val ts: Float?,
    val f: List<Pt>?, val l: List<Pt>?, val h: List<Pt>?, val a: List<Pt>?, val fd: Pt?, val ho: String?, val sc: Pt?,
)

class MoPattern(
    val id: String, val front: Boolean, val k: List<MoKf>, val loop: Boolean, val dur: Int,
    val hold: String?, val ha: Map<String, String>, val kn: List<String>, val el: List<String>,
    val cab: Pt?, val prop: String?, val sc: List<JsonArray>, val sf: List<JsonArray>, val vb: FloatArray?, val nofl: Boolean,
    val fc: Int = 1,
)

/**
 * One draw op. kind: 'l' line (x1,y1,x2,y2,width), 'c' circle (x,y,r), 'r' rect (x,y,w,h), 'p' filled polygon
 * (x1,y1,x2,y2,...), 'o' a polygon outline in the background colour; col is a colour role (b body, d far limb,
 * s muscle lines, e equipment, g background).
 */
class MoOp(val kind: Char, val v: FloatArray, val col: Char)

private val EQ = mapOf("Barbell" to "bar", "EZ Bar" to "bar", "Smith Machine" to "smith", "Dumbbell" to "db", "Kettlebell" to "kb",
    "Cable" to "cable", "Band" to "band", "Medicine Ball" to "ball", "Machine" to "handle")

private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()
private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
private fun arr2(e: kotlinx.serialization.json.JsonElement?): Pt? = (e as? JsonArray)?.let { pt(it[0].jsonPrimitive.float, it[1].jsonPrimitive.float) }
private fun pairs(e: kotlinx.serialization.json.JsonElement?): List<Pt>? = (e as? JsonArray)?.map { arr2(it)!! }

private class MoData(val patterns: Map<String, JsonObject>, val rules: List<Triple<Regex, String, JsonObject?>>, val muscle: Map<String, String>, val auto: Map<String, String>)

private val DATA: MoData by lazy {
    val root = Json.parseToJsonElement(MOTION_JSON).jsonObject
    MoData(
        root["patterns"]!!.jsonObject.mapValues { it.value.jsonObject },
        root["rules"]!!.jsonArray.map { r -> val a = r.jsonArray; Triple(Regex(a[0].jsonPrimitive.content), a[1].jsonPrimitive.content, a.getOrNull(2) as? JsonObject) },
        root["muscle"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content },
        root["auto"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content },
    )
}
private val CACHE = HashMap<String, MoPattern>()

/** Pattern name for an exercise: the first name rule that matches, else the muscle's default. */
fun motionId(name: String, muscle: String): String {
    val n = name.lowercase()
    return DATA.rules.firstOrNull { it.first.containsMatchIn(n) }?.second ?: DATA.muscle[muscle] ?: "idle"
}

fun motionFor(x: Exercise): MoPattern = motionFor(x.name, x.muscle, x.equip)

fun motionFor(name: String, muscle: String, equip: String): MoPattern {
    val key = "$name|$muscle|$equip"
    CACHE[key]?.let { return it }
    val n = name.lowercase()
    val rule = DATA.rules.firstOrNull { it.first.containsMatchIn(n) }
    val id = rule?.second ?: DATA.muscle[muscle] ?: "idle"
    val o = DATA.patterns[id] ?: DATA.patterns.getValue("idle")
    var hold = rule?.third?.str("hold") ?: o.str("hold")
    val prop = rule?.third?.str("prop") ?: o.str("prop")
    val ha = (o["ha"] as? JsonObject)?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap()
    if (hold == "auto") { val pr = prop ?: EQ[equip] ?: "none"; hold = ha[pr] ?: DATA.auto[pr] ?: "side" }
    fun strs(k: String) = (o[k] as? JsonArray)?.map { it.jsonPrimitive.content }
    val p = MoPattern(
        id, o.str("v") == "f",
        o["k"]!!.jsonArray.map { e ->
            val j = e.jsonObject
            MoKf(arr2(j["hip"])!!, j.num("t"), j.num("n"), j.num("sy"), j.num("ts"), pairs(j["f"]), pairs(j["l"]), pairs(j["h"]), pairs(j["a"]),
                arr2(j["fd"]), j.str("ho"), arr2(j["as"]))
        },
        o.num("loop")?.let { it > 0 } ?: false, o.num("dur")?.toInt() ?: 2600, hold, ha,
        strs("kn") ?: listOf("f", "f"), strs("el") ?: listOf("d", "d"), arr2(o["cab"]), prop ?: EQ[equip],
        (o["sc"] as? JsonArray)?.map { it.jsonArray } ?: emptyList(), (o["sf"] as? JsonArray)?.map { it.jsonArray } ?: emptyList(),
        (o["vb"] as? JsonArray)?.map { it.jsonPrimitive.float }?.toFloatArray(), (o.num("nofl") ?: 0f) > 0,
        o.num("fc")?.toInt() ?: 1,
    )
    CACHE[key] = p
    return p
}

private fun seg(p: MoPattern, u: Float): Triple<Int, Int, Float> {
    val n = p.k.size
    if (n == 1) return Triple(0, 0, 0f)
    if (p.loop) { val x = u * n; val i = floor(x).toInt() % n; return Triple(i, (i + 1) % n, x - floor(x)) }
    val hold = 0.1f; val segs = n - 1; val run = (1 - 2 * hold) / 2
    if (u < hold) return Triple(0, 1, 0f)
    if (u < hold + run) { val x = (u - hold) / run * segs; val i = min(segs - 1, floor(x).toInt()); return Triple(i, i + 1, ease(x - i)) }
    if (u < 2 * hold + run) return Triple(segs - 1, segs, 1f)
    val x = (u - 2 * hold - run) / run * segs; val i = min(segs - 1, floor(x).toInt())
    return Triple(segs - i, segs - i - 1, ease(x - i))
}

private class MoBody(val hip: Pt, val t: Float, val sh0: Pt, val sh: Pt, val head: Pt, val shs: List<Pt>, val hips: List<Pt>)
private class Arm(val h: Pt? = null, val a: Pt? = null, val bar: Pt? = null, val ep: String? = null)

private fun holdOf(mode: String, front: Boolean, s: Int, b: MoBody): Arm {
    val t = b.t; val sh = b.sh0; val sgn = if (s == 1) -1 else 1
    if (front) {
        val sp = b.shs[s]
        return when (mode) {
            "over" -> Arm(a = pt(-76f, -84f))
            "back", "chest" -> Arm(h = pt(sp[0] + sgn * 12, sp[1] + if (mode == "chest") 12 else -2))
            "hips" -> Arm(h = pt(b.hips[s][0] + sgn * 8, b.hips[s][1] - 4))
            "front" -> Arm(a = pt(70f, 70f))
            else -> Arm(a = pt(94f, 91f))
        }
    }
    return when (mode) {
        "back" -> { val bar = polar(polar(sh, t - 90, 8f), t, -3f); Arm(h = polar(polar(sh, t - 90, 13f), t, 2f), bar = bar, ep = "d") }
        "chest" -> { val bar = polar(polar(sh, t + 90, 14f), t, -7f); Arm(h = bar, bar = bar) }
        "front" -> Arm(a = pt(t + 90, t + 90))
        "over" -> Arm(a = pt(-93f, -92f))
        "head" -> Arm(h = polar(b.head, t - 90, 3f))
        "hips" -> Arm(h = polar(polar(b.hip, t, 14f), t + 90, 6f))
        "lap" -> { val bar = polar(b.hip, t + 90, 13f); Arm(h = bar, bar = bar) }
        "cross" -> Arm(h = polar(polar(sh, t + 90, 9f), t, -15f))
        else -> Arm(a = pt(92f, 90f))
    }
}

fun motionFrame(p: MoPattern, u: Float): List<MoOp> {
    val front = p.front
    val (ia, ib, w) = seg(p, u); val ka = p.k[ia]; val kb = p.k[ib]
    fun num(a: Float?, b: Float?, d: Float) = lerpF(a ?: d, b ?: d, w)
    val hip = lerpP(ka.hip, kb.hip, w); val t = num(ka.t, kb.t, -90f)
    val sh0 = polar(hip, t, L_T); val sh = pt(sh0[0], sh0[1] - num(ka.sy, kb.sy, 0f))
    val head = polar(sh0, t + num(ka.n, kb.n, 0f), if (front) 17f else 15f)
    val ts = num(ka.ts, kb.ts, 1f)
    val asc = listOf(0, 1).map { s -> lerpF(ka.sc?.get(s) ?: 1f, kb.sc?.get(s) ?: 1f, w) }
    val shs = if (front) listOf(polar(sh, t + 90, 15f), polar(sh, t - 90, 15f)) else listOf(sh, sh)
    val hips = if (front) listOf(polar(hip, t + 90, 8f), polar(hip, t - 90, 8f)) else listOf(hip, hip)
    val b = MoBody(hip, t, sh0, sh, head, shs, hips)
    fun mir(q: Pt, s: Int) = if (front && s == 1) pt(2 * hip[0] - q[0], q[1]) else q
    fun mirA(a: Float, s: Int) = if (front && s == 1) 180 - a else a
    fun prefS(q: String, s: Int) = if (front && s == 1) (when (q) { "f" -> "b"; "b" -> "f"; else -> q }) else q
    class Leg(val hp: Pt, val knee: Pt, val ankle: Pt, val toe: Pt?)
    class ArmJ(val sp: Pt, val elb: Pt, val hand: Pt)
    val legs = ArrayList<Leg>(2); val arms = ArrayList<ArmJ>(2); var bar: Pt? = null
    for (s in 0..1) {
        val hp = hips[s]; val th = L_TH * ts
        val knee: Pt; val ankle: Pt
        if (ka.l != null && kb.l != null) {
            val a0 = mirA(lerpF(ka.l[s][0], kb.l[s][0], w), s); val a1 = mirA(lerpF(ka.l[s][1], kb.l[s][1], w), s)
            knee = polar(hp, a0, th); ankle = polar(knee, a1, L_SH)
        } else {
            fun tg(k: MoKf): Pt = k.f?.let { mir(it[s], s) } ?: run { val kk = polar(hp, mirA(k.l!![s][0], s), th); polar(kk, mirA(k.l[s][1], s), L_SH) }
            val target = lerpP(tg(ka), tg(kb), w)
            knee = if (front) ik(hp, target, th, L_SH, prefS(p.kn[s], s)) else ikA(hp, target, th, L_SH, true, p.fc)
            ankle = polar(knee, angOf(knee, target), L_SH)
        }
        val fd = if (ka.fd != null && kb.fd != null) lerpF(ka.fd[s], kb.fd[s], w) else angOf(knee, ankle) - 90 * p.fc
        legs.add(Leg(hp, knee, ankle, if (front) null else polar(ankle, fd, L_FT)))
        val sp = shs[s]; val ua = L_UA * asc[s]; val fa = L_FA * asc[s]
        fun armOf(k: MoKf): Arm {
            k.a?.let { return Arm(a = if (front && s == 1) pt(mirA(it[s][0], 1), mirA(it[s][1], 1)) else it[s]) }
            k.h?.let { return Arm(h = mir(it[s], s)) }
            val r = holdOf(k.ho ?: p.hold ?: "side", front, s, b)
            val ra = r.a?.let { if (front && s == 1) pt(mirA(it[0], 1), mirA(it[1], 1)) else it }
            return Arm(r.h, ra, if (s == 0) r.bar else null, r.ep)
        }
        val ra = armOf(ka); val rb = armOf(kb)
        if (s == 0) bar = if (ra.bar != null && rb.bar != null) lerpP(ra.bar, rb.bar, w) else null
        val elb: Pt; val hand: Pt
        if (ra.a != null && rb.a != null) {
            elb = polar(sp, lerpF(ra.a[0], rb.a[0], w), ua); hand = polar(elb, lerpF(ra.a[1], rb.a[1], w), fa)
        } else {
            fun tg(r: Arm) = r.h ?: polar(polar(sp, r.a!![0], ua), r.a[1], fa)
            val target = lerpP(tg(ra), tg(rb), w)
            // Hands on a bar behind the neck: the arms are out to the sides, so from the side the elbow simply points down.
            val ep = ra.ep ?: rb.ep
            elb = if (front) ik(sp, target, ua, fa, prefS(p.el[s], s)) else if (ep != null) ik(sp, target, ua, fa, ep) else ikA(sp, target, ua, fa, false, p.fc)
            hand = polar(elb, angOf(elb, target), fa)
        }
        arms.add(ArmJ(sp, elb, hand))
    }
    val ops = ArrayList<MoOp>(48)
    fun line(a: Pt, c: Pt, wd: Float, col: Char) = ops.add(MoOp('l', floatArrayOf(a[0], a[1], c[0], c[1], wd), col))
    fun circ(x: Float, y: Float, r: Float, col: Char) = ops.add(MoOp('c', floatArrayOf(x, y, r), col))
    fun rect(x: Float, y: Float, ww: Float, hh: Float, col: Char) = ops.add(MoOp('r', floatArrayOf(x, y, ww, hh), col))
    fun joint(j: String): Pt = when (j) {
        "hip" -> hip; "sh" -> sh; "head" -> head; "k0" -> legs[0].knee; "k1" -> legs[1].knee; "f0" -> legs[0].ankle; "f1" -> legs[1].ankle
        "e0" -> arms[0].elb; "e1" -> arms[1].elb; "h0" -> arms[0].hand; else -> arms[1].hand
    }
    fun scene(list: List<JsonArray>) = list.forEach { it ->
        val k = it[0].jsonPrimitive.content
        fun f(i: Int) = it[i].jsonPrimitive.float
        when (k) {
            "r" -> rect(f(1), f(2), f(3), f(4), 'e')
            "l" -> line(pt(f(1), f(2)), pt(f(3), f(4)), f(5), 'e')
            "c" -> circ(f(1), f(2), f(3), 'e')
            "at" -> { val q = joint(it[1].jsonPrimitive.content); rect(q[0] + f(2) - f(4) / 2, q[1] + f(3) - f(5) / 2, f(4), f(5), 'e') }
            "atc" -> { val q = joint(it[1].jsonPrimitive.content); circ(q[0] + f(2), q[1] + f(3), f(4), 'e') }
            "atl" -> { val q = joint(it[1].jsonPrimitive.content); line(polar(q, f(2), -f(3) / 2), polar(q, f(2), f(3) / 2), f(4), 'e') }
        }
    }
    if (!p.nofl) rect(8f, 207f, 224f, 3f, 'e')
    val prop = p.prop ?: "none"
    val cab = p.cab ?: pt(214f, 196f)
    if (prop == "smith") { val x = (bar ?: arms[0].hand)[0]; line(pt(x, 6f), pt(x, 207f), 2f, 'e') }
    if (prop == "cable") {
        val pts = if (front) listOf(cab, pt(2 * hip[0] - cab[0], cab[1])) else listOf(cab)
        pts.forEach { c -> if (c[1] < 110) line(pt(c[0], 2f), c, 3f, 'e') else line(c, pt(c[0], 207f), 3f, 'e'); circ(c[0], c[1], 5f, 'e') }
    }
    scene(p.sc)
    fun limb(a: Pt, c: Pt, wd: Float, col: Char, o: Boolean) { if (o) line(a, c, wd + 4, 'g'); line(a, c, wd, col) }
    // Muscle segments. Front view limbs are symmetric, so their two sides are averaged.
    class Seg(val a: Pt, val b: Pt, val k: String, val nf: Float, val pf: FloatArray, val pb: FloatArray)
    fun segOf(a: Pt, c: Pt, k: String, nf0: Float? = null): Seg {
        var (pf, pb) = MUS.getValue(k)
        if (front && k != "tf") { val m = FloatArray(pf.size) { i -> (pf[i] + pb[i]) / 2 }; pf = m; pb = m }
        val nf = nf0 ?: if (k == "to" || k == "tf" || k == "nk") angOf(a, c) + 90 * p.fc else angOf(a, c) - 90 * p.fc
        return Seg(a, c, k, nf, pf, pb)
    }
    fun poly(sg: Seg, kind: Char, col: Char) = ops.add(MoOp(kind, musPts(sg.a, sg.b, sg.nf, sg.pf, sg.pb), col))
    fun defs(sg: Seg) = DEF[sg.k]?.forEach { ln ->
        val pts = (0 until ln.size / 2).map { i -> onSeg(sg.a, sg.b, sg.nf, sg.pf, sg.pb, ln[2 * i], ln[2 * i + 1]) }
        for (i in 0 until pts.size - 1) line(pts[i], pts[i + 1], 1.3f, 's')
    }
    // A limb as one shape: outlines first (near side), then fills, then muscle lines, so joints show no seams.
    fun body(segs: List<Seg>, col: Char, o: Boolean, d: Boolean) {
        if (o) segs.forEach { poly(it, 'o', 'g') }
        segs.forEach { poly(it, 'p', col) }
        if (d) segs.forEach { defs(it) }
    }
    fun drawLeg(g: Leg, col: Char, o: Boolean) {
        val segs = mutableListOf(segOf(g.hp, g.knee, "th"), segOf(g.knee, g.ankle, "sh"))
        if (g.toe != null) { val fd = angOf(g.ankle, g.toe); segs.add(segOf(polar(g.ankle, fd, -3f), polar(g.ankle, fd, 12f), "ft", fd - 90 * p.fc)) }
        body(segs, col, o, col == 'b')
        if (g.toe == null) circ(g.ankle[0], g.ankle[1] + 2, 5f, col)
    }
    fun drawArm(g: ArmJ, col: Char, o: Boolean) {
        body(listOf(segOf(g.sp, g.elb, "ua"), segOf(g.elb, g.hand, "fa")), col, o, col == 'b')
        circ(g.hand[0], g.hand[1], 4.3f, col)
    }
    fun handProp(h: Pt, s: Int) {
        when (prop) {
            "db" -> { rect(h[0] - 10, h[1] - 3, 20f, 6f, 'e'); rect(h[0] - 12, h[1] - 6, 5f, 12f, 'e'); rect(h[0] + 7, h[1] - 6, 5f, 12f, 'e') }
            "kb" -> { line(h, pt(h[0], h[1] + 6), 3f, 'e'); circ(h[0], h[1] + 12, 8f, 'e') }
            "cable", "handle" -> if (!(front && prop == "handle" && s == 1)) rect(h[0] - 5, h[1] - 5, 10f, 10f, 'e')
        }
    }
    fun cableLine(h: Pt, s: Int) {
        if (prop == "cable") { val c = if (front && s == 1) pt(2 * hip[0] - cab[0], cab[1]) else cab; line(h, c, 2f, 'e') }
        if (prop == "band") line(h, p.cab ?: legs[s].ankle, 2f, 'e')
    }
    fun torso() {
        val hd = t + num(ka.n, kb.n, 0f)
        poly(segOf(sh0, polar(sh0, hd, 11f), "nk"), 'p', 'b')
        val ts = segOf(hip, sh, if (front) "tf" else "to")
        poly(ts, 'p', 'b'); defs(ts)
        // Head: an egg a little longer than wide, along the neck.
        val hv = FloatArray(32)
        for (i in 0 until 16) {
            val a = i * 22.5f; val r = 10.2f * 9.4f / hypot(9.4f * cos(a * PI.toFloat() / 180), 10.2f * sin(a * PI.toFloat() / 180))
            val q = polar(head, hd + a, r); hv[2 * i] = q[0]; hv[2 * i + 1] = q[1]
        }
        ops.add(MoOp('p', hv, 'b'))
    }
    if (front) {
        torso()
        for (s in 0..1) drawLeg(legs[s], 'b', true)
        for (s in 0..1) { cableLine(arms[s].hand, s); drawArm(arms[s], 'b', true); handProp(arms[s].hand, s) }
        if (prop == "bar" || prop == "smith") {
            val a = arms[1].hand; val c = arms[0].hand; val y = (a[1] + c[1]) / 2; val lo = min(a[0], c[0]); val hi = max(a[0], c[0])
            line(pt(lo - 34, y), pt(hi + 34, y), 4f, 'e'); rect(lo - 34, y - 13, 6f, 26f, 'e'); rect(hi + 28, y - 13, 6f, 26f, 'e')
        }
        if (prop == "ball") circ((arms[0].hand[0] + arms[1].hand[0]) / 2, arms[0].hand[1] - 4, 11f, 'e')
    } else {
        cableLine(arms[1].hand, 1)
        drawLeg(legs[1], 'd', false); drawArm(arms[1], 'd', false)
        if (prop == "db" || prop == "kb") handProp(arms[1].hand, 1)
        torso()
        drawLeg(legs[0], 'b', true)
        cableLine(arms[0].hand, 0)
        drawArm(arms[0], 'b', true)
        val bp = bar ?: arms[0].hand
        when (prop) {
            "bar", "smith" -> { circ(bp[0], bp[1], 13f, 'e'); circ(bp[0], bp[1], 3f, 'g') }
            "ball" -> circ(bp[0] + 4, bp[1] - 2, 11f, 'e')
            "plate" -> { circ(bp[0], bp[1], 11f, 'e'); circ(bp[0], bp[1], 3f, 'g') }
            "wheel" -> { circ(bp[0], bp[1] + 3, 9f, 'e'); circ(bp[0], bp[1] + 3, 3f, 'g') }
            else -> handProp(arms[0].hand, 0)
        }
    }
    scene(p.sf)
    p.vb?.let { vb ->
        val sc = min(240f / vb[2], 220f / vb[3])
        ops.forEach { o ->
            val v = o.v
            when (o.kind) {
                'l' -> { v[0] = (v[0] - vb[0]) * sc; v[1] = (v[1] - vb[1]) * sc; v[2] = (v[2] - vb[0]) * sc; v[3] = (v[3] - vb[1]) * sc; v[4] *= sc }
                'c' -> { v[0] = (v[0] - vb[0]) * sc; v[1] = (v[1] - vb[1]) * sc; v[2] *= sc }
                'p', 'o' -> { var i = 0; while (i < v.size) { v[i] = (v[i] - vb[0]) * sc; v[i + 1] = (v[i + 1] - vb[1]) * sc; i += 2 } }
                else -> { v[0] = (v[0] - vb[0]) * sc; v[1] = (v[1] - vb[1]) * sc; v[2] *= sc; v[3] *= sc }
            }
        }
    }
    return ops
}

/** The area a pattern moves through (floor, cable towers and thin lines left out), for cropping thumbnails. */
fun motionBox(p: MoPattern): FloatArray {
    var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f
    fun add(x: Float, y: Float, r: Float) { x0 = min(x0, x - r); y0 = min(y0, y - r); x1 = max(x1, x + r); y1 = max(y1, y + r) }
    for (i in 0 until 16) motionFrame(p, i / 16f).forEach { o ->
        val v = o.v
        when (o.kind) {
            'l' -> if (!(o.col == 'e' && v[4] <= 4)) { add(v[0], v[1], v[4] / 2); add(v[2], v[3], v[4] / 2) }
            'c' -> add(v[0], v[1], v[2])
            'p', 'o' -> { var i = 0; while (i < v.size) { add(v[i], v[i + 1], 0f); i += 2 } }
            else -> if (!(o.col == 'e' && v[2] > 150)) { add(v[0], v[1], 0f); add(v[0] + v[2], v[1] + v[3], 0f) }
        }
    }
    return floatArrayOf(x0, y0, x1, y1)
}

/** Colours for the figure: body, far-side limbs, equipment, and the background it sits on (for outlines and hubs). */
class MoColors(val body: Color, val far: Color, val eq: Color, val bg: Color, val shade: Color)

@Composable
fun moColors(bg: Color): MoColors {
    val p = LocalPal.current
    return remember(p, bg) { MoColors(p.ac, lerp(bg, p.ac, 0.45f), lerp(bg, p.mu, 0.85f), bg, lerp(p.ac, bg, 0.38f)) }
}

fun DrawScope.drawMotion(ops: List<MoOp>, c: MoColors, scale: Float? = null) {
    // Fit the 240x220 box, centred, unless the caller gives a scale (and has already moved the origin).
    val k = scale ?: min(size.width / 240f, size.height / 220f)
    val ox = if (scale != null) 0f else (size.width - 240f * k) / 2; val oy = if (scale != null) 0f else (size.height - 220f * k) / 2
    fun col(r: Char) = when (r) { 'b' -> c.body; 'd' -> c.far; 'e' -> c.eq; 's' -> c.shade; else -> c.bg }
    ops.forEach { o ->
        val v = o.v
        when (o.kind) {
            'l' -> drawLine(col(o.col), Offset(ox + v[0] * k, oy + v[1] * k), Offset(ox + v[2] * k, oy + v[3] * k), v[4] * k, StrokeCap.Round)
            'c' -> drawCircle(col(o.col), v[2] * k, Offset(ox + v[0] * k, oy + v[1] * k))
            'p', 'o' -> {
                val path = Path()
                path.moveTo(ox + v[0] * k, oy + v[1] * k)
                var i = 2; while (i < v.size) { path.lineTo(ox + v[i] * k, oy + v[i + 1] * k); i += 2 }
                path.close()
                if (o.kind == 'o') drawPath(path, c.bg, style = Stroke(width = 3.4f * k, join = StrokeJoin.Round)) else drawPath(path, col(o.col))
            }
            else -> drawRect(col(o.col), Offset(ox + v[0] * k, oy + v[1] * k), Size(v[2] * k, v[3] * k))
        }
    }
}

/**
 * The exercise's motion on a loop. [still] draws one frame without animating. [crop] zooms onto the area the figure
 * moves through: tight for small thumbnails, gentler for the [big] view on the exercise page.
 */
@Composable
fun MotionFigure(x: Exercise, bg: Color, modifier: Modifier = Modifier, still: Boolean = false, crop: Boolean = false, big: Boolean = false) {
    val pat = remember(x.name, x.muscle, x.equip) { motionFor(x) }
    val box = remember(pat, crop, big) { if (crop || big) motionBox(pat) else null }
    val c = moColors(bg)
    val u = if (still) 0.55f else {
        val inf = rememberInfiniteTransition(label = "motion")
        val v by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(pat.dur, easing = LinearEasing), RepeatMode.Restart), label = "u")
        v
    }
    Canvas(modifier) {
        val ops = motionFrame(pat, u)
        if (box != null) {
            // Zoom on the area the figure moves through: in a thumbnail the 240x220 box's margins waste most of the space.
            val mn = if (big) 150f else 60f
            val bw = max(box[2] - box[0], mn); val bh = max(box[3] - box[1], mn)
            val k = min(size.width / bw, size.height / bh) * if (big) 0.84f else 0.86f
            translate(size.width / 2 - (box[0] + box[2]) / 2 * k, size.height / 2 - (box[1] + box[3]) / 2 * k) { drawMotion(ops, c, k) }
        } else drawMotion(ops, c)
    }
}
