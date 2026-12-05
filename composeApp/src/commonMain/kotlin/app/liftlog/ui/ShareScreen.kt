package app.liftlog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liftlog.logic.*
import app.liftlog.model.Workout
import kotlinx.coroutines.launch

/* ---------- workout share: pick a card, a background and a size, then share or save ---------- */

/** Card designs. "records" is offered only when the workout set records. */
val SHARE_TEMPLATES = listOf("summary" to "Summary", "exercises" to "Exercises", "muscles" to "Muscles", "records" to "Records")
/** Backgrounds: "clear" is a transparent sticker for an Instagram story. */
val SHARE_STYLES = listOf("dark" to "Dark", "light" to "Light", "blue" to "Blue", "photo" to "Photo", "clear" to "Sticker")

/** The card is laid out 360 dp wide and rendered at 3 px per dp: 1080 px, what Instagram expects. */
private const val CARD_W = 360
private const val PX = 3f

/** Colours for one background. */
private class ShareInk(val ink: Color, val mu: Color, val ac: Color, val tile: Color, val pal: Pal)

private fun inkFor(style: String): ShareInk = when (style) {
    "light" -> ShareInk(LightPal.ink, LightPal.mu, LightPal.ac, LightPal.s1, LightPal)
    "dark" -> ShareInk(DarkPal.ink, DarkPal.mu, DarkPal.ac, DarkPal.s1, DarkPal)
    "blue" -> ShareInk(Color.White, Color.White.copy(alpha = 0.72f), Color(0xFFB9D3FF), Color.White.copy(alpha = 0.12f),
        DarkPal.copy(bg = Color(0xFF173A95), s2 = Color(0xFF3A5FB8), ink = Color.White, ac = Color(0xFFB9D3FF)))
    else -> ShareInk(Color.White, Color.White.copy(alpha = 0.78f), Color(0xFF8DB8FF), Color.Black.copy(alpha = 0.42f),
        DarkPal.copy(bg = Color(0xFF101215), ac = Color(0xFF6EA4FF)))
}

@Composable
fun ShareWorkoutScreen(st: AppState, s: Screen.ShareWorkout) {
    val w = st.data.workouts[s.wid] ?: run { st.close(s); return }
    val idx = st.idx; val lb = st.lb; val p = LocalPal.current
    val card = remember(w, lb) { shareCard(idx, w, lb, true) }
    val muscles = remember(w) { regionSetsOf(w.exercises, { idx.exOf(it) }) }
    val templates = SHARE_TEMPLATES.filter { it.first != "records" || card.records.isNotEmpty() }
    if (templates.none { it.first == s.tpl }) s.tpl = "summary"
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun send(save: Boolean) {
        if (busy) return; busy = true
        scope.launch {
            val img = runCatching { layer.toImageBitmap() }.getOrNull()
            st.sendShare(w, img, save); busy = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Share workout", left = { IconBtn(Ic.left, "Back", { st.close(s) }) })
        Body {
            // Preview: the real 1080 px card, scaled to fit.
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                val ratio = if (s.story) 16f / 9f else 5f / 4f
                val k = constraints.maxWidth / (CARD_W * PX)
                val hDp = with(LocalDensity.current) { (CARD_W * PX * ratio * k).toDp() }
                Box(Modifier.fillMaxWidth().height(hDp).clip(RoundedCornerShape(16.dp)).border(1.dp, p.ln, RoundedCornerShape(16.dp)).then(if (s.style == "clear") Modifier.checker() else Modifier).clipToBounds()) {
                    Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }) {
                        CompositionLocalProvider(LocalDensity provides Density(PX, 1f)) {
                            Box(Modifier.size(CARD_W.dp, (CARD_W * ratio).dp).drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }) { ShareArt(card, muscles, s.tpl, s.style, s.story, s.photo) }
                        }
                    }
                }
            }
            Mu("Card", Modifier.padding(top = 16.dp, bottom = 6.dp), size = 14.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                templates.forEach { (k, l) -> Chip(l, s.tpl == k) { s.tpl = k } }
            }
            Mu("Background", Modifier.padding(top = 14.dp, bottom = 6.dp), size = 14.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SHARE_STYLES.forEach { (k, l) ->
                    Chip(l, s.style == k) {
                        if (k == "photo") scope.launch {
                            val img = runCatching { st.platform.pickImage() }.getOrNull()
                            if (img != null) { s.photo = img; s.style = "photo" } else if (s.photo != null) s.style = "photo"
                        } else s.style = k
                    }
                }
            }
            if (s.style == "clear") Mu("Transparent, so it sits on top of your own photo in an Instagram story.", Modifier.padding(top = 6.dp), size = 13.sp)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Mu("Size", Modifier.weight(1f), size = 14.sp)
                Seg(listOf(false to "Post", true to "Story"), s.story, { s.story = it })
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Save image", { send(true) }, Modifier.weight(1f), icon = Ic.import)
                Btn("Share", { send(false) }, Modifier.weight(1f), kind = BtnKind.Primary, icon = Ic.share)
            }
        }
    }
}

/** A dark checkerboard, the usual sign for "this part is see-through" (dark, so the sticker's white text shows). */
private fun Modifier.checker() = this.drawWithContent {
    val c = 12.dp.toPx(); var y = 0f; var row = 0
    drawRect(Color(0xFF2A2D32))
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else c
        while (x < size.width) { drawRect(Color(0xFF3A3E45), Offset(x, y), Size(c, c)); x += 2 * c }
        y += c; row++
    }
    drawContent()
}

/** The card itself, laid out at 360 dp. */
@Composable
private fun ShareArt(c: ShareCard, muscles: Map<String, Double>, tpl: String, style: String, story: Boolean, photo: ImageBitmap?) {
    val k = inkFor(style)
    CompositionLocalProvider(LocalPal provides k.pal) {
        Box(Modifier.fillMaxSize()) {
            when (style) {
                "dark" -> Box(Modifier.fillMaxSize().background(Color(0xFF0D0E10)))
                "light" -> Box(Modifier.fillMaxSize().background(Color.White))
                "blue" -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2458E6), Color(0xFF0B1A47)))))
                "photo" -> {
                    if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().background(Color(0xFF22252A)))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.78f)))))
                }
                else -> {}
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = if (story) 40.dp else 24.dp)) {
                Txt("LIFT LOG", size = 11.sp, weight = FontWeight.Bold, color = k.ac, lineHeight = 14.sp)
                Txt(c.title, Modifier.padding(top = 6.dp), size = 26.sp, weight = FontWeight.Bold, color = k.ink, maxLines = 2, lineHeight = 30.sp)
                Txt(c.date, size = 12.sp, color = k.mu)
                // The body of the card sits in the middle of the space between the header and the footer.
                Spacer(Modifier.height(14.dp)); Spacer(Modifier.weight(1f))
                when (tpl) {
                    "exercises" -> ExercisesArt(c, k, if (story) 12 else 6)
                    "muscles" -> MusclesArt(muscles, k, story)
                    "records" -> RecordsArt(c, k, if (story) 6 else 3)
                    else -> SummaryArt(c, k, story)
                }
                Spacer(Modifier.weight(1f)); Spacer(Modifier.height(14.dp))
                Txt("Logged with Lift Log", Modifier.fillMaxWidth(), size = 10.sp, color = k.mu, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, k: ShareInk, modifier: Modifier, gold: Boolean = false, small: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(k.tile).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Txt(label, size = 10.sp, color = k.mu, lineHeight = 13.sp)
        Txt(value, size = if (small) 16.sp else 20.sp, weight = FontWeight.Bold, color = if (gold) Color(0xFFF2B620) else k.ink, maxLines = 1, lineHeight = 24.sp)
    }
}

@Composable
private fun SummaryArt(c: ShareCard, k: ShareInk, story: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Duration", c.duration, k, Modifier.weight(1f)); StatTile("Volume", c.volume, k, Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Sets", c.sets, k, Modifier.weight(1f)); StatTile("Records", c.records.size.toString(), k, Modifier.weight(1f), gold = c.records.isNotEmpty())
    }
    if (c.compare.isNotEmpty()) Txt(c.compare, Modifier.padding(top = 10.dp), size = 12.sp, color = k.mu)
    Spacer(Modifier.height(12.dp))
    val recs = c.records.map { it.exercise }.toSet()
    c.lines.take(if (story) 5 else 3).forEach { l -> ExLine(l, l.name in recs, k) }
    val more = c.lines.size - (if (story) 5 else 3)
    if (more > 0) Txt("+ ${count(more, "more exercise")}", Modifier.padding(top = 2.dp), size = 11.sp, color = k.mu)
}

@Composable
private fun ExLine(l: ShareLine, pr: Boolean, k: ShareInk) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt((if (pr) "🏆 " else "") + l.name, Modifier.weight(1f), size = 13.sp, weight = FontWeight.SemiBold, color = k.ink, maxLines = 1)
        Txt(l.detail.substringAfter("best ", l.detail), Modifier.padding(start = 8.dp), size = 12.sp, color = k.mu, maxLines = 1)
    }
}

@Composable
private fun ExercisesArt(c: ShareCard, k: ShareInk, max: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Duration", c.duration, k, Modifier.weight(1f), small = true); StatTile("Volume", c.volume, k, Modifier.weight(1f), small = true); StatTile("Sets", c.sets, k, Modifier.weight(1f), small = true)
    }
    Spacer(Modifier.height(10.dp))
    val recs = c.records.map { it.exercise }.toSet()
    c.lines.take(max).forEach { l ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt((if (l.name in recs) "🏆 " else "") + l.name, size = 13.sp, weight = FontWeight.SemiBold, color = k.ink, maxLines = 1, lineHeight = 16.sp)
                Txt(l.detail, size = 11.sp, color = k.mu, maxLines = 1, lineHeight = 14.sp)
            }
        }
    }
    if (c.lines.size > max) Txt("+ ${count(c.lines.size - max, "more exercise")}", Modifier.padding(top = 2.dp), size = 11.sp, color = k.mu)
}

@Composable
private fun MusclesArt(muscles: Map<String, Double>, k: ShareInk, story: Boolean) {
    val shades = volumeShades()
    // Sized so the figure, the muscle list and the footer all fit on a 4:5 post.
    BodyMap(muscles.mapValues { sessionLevel(it.value) }, shades, maxWidth = if (story) 300.dp else 150.dp)
    val top = muscles.entries.sortedByDescending { it.value }.take(if (story) 6 else 4)
    val mx = maxOf(1.0, top.firstOrNull()?.value ?: 1.0)
    Spacer(Modifier.height(6.dp))
    top.forEach { (m, n) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(m, Modifier.width(92.dp), size = 12.sp, color = k.ink, maxLines = 1)
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(k.tile)) {
                Box(Modifier.fillMaxWidth((n / mx).toFloat()).fillMaxHeight().background(shades[sessionLevel(n)]))
            }
            Txt(setsLabel(n), Modifier.width(30.dp), size = 12.sp, weight = FontWeight.SemiBold, color = k.ink, align = TextAlign.End)
        }
    }
}

@Composable
private fun RecordsArt(c: ShareCard, k: ShareInk, max: Int) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33F2B620)).border(1.dp, Color(0x66F2B620), RoundedCornerShape(16.dp)).padding(16.dp)) {
        Txt("🏆", size = 34.sp, lineHeight = 40.sp)
        Txt(if (c.records.size == 1) "New personal record" else "${c.records.size} new personal records", Modifier.padding(top = 4.dp), size = 18.sp, weight = FontWeight.Bold, color = Color(0xFFF2B620))
        c.records.take(max).forEach { r ->
            Txt(r.exercise, Modifier.padding(top = 10.dp), size = 13.sp, weight = FontWeight.SemiBold, color = k.ink, maxLines = 1, lineHeight = 16.sp)
            Txt(r.what, size = 12.sp, color = k.mu, maxLines = 1, lineHeight = 15.sp)
        }
        if (c.records.size > max) Txt("+ ${c.records.size - max} more", Modifier.padding(top = 8.dp), size = 11.sp, color = k.mu)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Duration", c.duration, k, Modifier.weight(1f), small = true); StatTile("Volume", c.volume, k, Modifier.weight(1f), small = true); StatTile("Sets", c.sets, k, Modifier.weight(1f), small = true)
    }
}
