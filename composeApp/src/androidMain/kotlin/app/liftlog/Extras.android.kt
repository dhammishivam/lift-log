package app.liftlog

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.FileProvider
import app.liftlog.data.LiveInfo
import app.liftlog.logic.WidgetInfo
import app.liftlog.logic.count
import app.liftlog.logic.widgetNumbers
import java.io.File

/**
 * Taps on the notification and the widget reach the app through here. They run on the main thread.
 * A tap that arrives before the app has loaded its data waits until [attach].
 */
object LiveBridge {
    const val EXTRA = "liftlog_action"
    private var handler: ((String) -> Unit)? = null
    private val pending = mutableListOf<String>()

    /** Returns false when the app isn't running, so there is nothing to act on. */
    fun send(action: String): Boolean {
        val h = handler ?: run { pending += action; return false }
        h(action); return true
    }
    fun attach(h: (String) -> Unit) { handler = h; val p = pending.toList(); pending.clear(); p.forEach(h) }
    fun detach() { handler = null }
}

/* ---------- "workout in progress" notification ---------- */

/**
 * The ongoing workout notification. While a workout runs it belongs to [WorkoutService], a foreground
 * service, so battery savers can't kill Lift Log mid-workout and the buttons keep working from the lock screen.
 */
object LiveNotifier {
    private const val CHANNEL = "live"
    const val ID = 8

    /** The notification [WorkoutService] puts in the foreground. */
    var current: Notification? = null; private set
    private var info: LiveInfo? = null
    private var appCtx: Context? = null
    private var serviceOn = false
    private var lastLine: String? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /** Redraws once a second while resting, so the countdown bar moves. */
    private val tick = Runnable { appCtx?.let { post(it) } }

    private fun flags() = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun show(ctx: Context, i: LiveInfo?) {
        appCtx = ctx.applicationContext; info = i
        handler.removeCallbacks(tick)
        if (i == null) { stop(ctx); return }
        post(ctx)
    }

    /** "Set 2 of 4 · 60 kg × 8" with its exercise, for the rest-over alert. */
    fun nextLine(ctx: Context): String? = lastLine ?: prefs(ctx).getString("next", null)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("live", Context.MODE_PRIVATE)

    private fun post(ctx: Context) {
        val i = info ?: return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val line = i.exName?.let { "$it · ${i.setLine}" }
        if (line != lastLine) { lastLine = line; prefs(ctx).edit().putString("next", line).apply() }
        val n = build(ctx, nm, i); current = n
        if (!serviceOn) serviceOn = runCatching { ctx.startForegroundService(Intent(ctx, WorkoutService::class.java)); true }.getOrDefault(false)
        runCatching { nm.notify(ID, n) }
        if (i.restEnd != null && i.restEnd > System.currentTimeMillis()) handler.postDelayed(tick, 1000)
    }

    private fun stop(ctx: Context) {
        current = null; lastLine = null; prefs(ctx).edit().remove("next").apply()
        if (serviceOn) { runCatching { ctx.stopService(Intent(ctx, WorkoutService::class.java)) }; serviceOn = false }
        ctx.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }

    /**
     * The app's screen was closed (swiped away) while a workout runs: the buttons have nothing to act on
     * any more, so leave a plain "tap to continue" notification. The workout itself is saved.
     */
    fun orphan(ctx: Context) {
        val i = info ?: run { ctx.getSystemService(NotificationManager::class.java)?.cancel(ID); return }
        handler.removeCallbacks(tick); stop(ctx); info = null
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(i.title)
            .setContentText("Workout in progress. Tap to continue.")
            .setContentIntent(openApp(ctx))
            .setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(true).setWhen(i.start).setUsesChronometer(true)
            .build()
        runCatching { nm.notify(ID, n) }
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(ctx, 20, Intent(ctx, MainActivity::class.java).putExtra(LiveBridge.EXTRA, "open")
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags())

    fun action(ctx: Context, label: String, action: String, rc: Int): Notification.Action = Notification.Action.Builder(
        Icon.createWithResource(ctx, R.drawable.ic_stat_timer), label,
        PendingIntent.getBroadcast(ctx, rc, Intent(ctx, LiveActionReceiver::class.java).putExtra(LiveBridge.EXTRA, action), flags()),
    ).build()

    private fun build(ctx: Context, nm: NotificationManager, i: LiveInfo): Notification {
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Workout in progress", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Workout time, rest timer and the next set while you train"; setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        }
        val now = System.currentTimeMillis()
        val resting = i.restEnd != null && i.restEnd > now
        val sets = if (i.total > 0) "${i.done} of ${count(i.total, "set")}" else null
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            // Volt lime: the whole card while resting (a running workout's notification may fill its background), the accent otherwise.
            .setColor(VOLT).setColorized(resting)
            .setOngoing(true).setOnlyAlertOnce(true).setAutoCancel(false)
            .setContentIntent(openApp(ctx))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setShowWhen(true).setUsesChronometer(true)
            .setSubText(listOfNotNull(i.title, sets).joinToString(" · "))
        when {
            resting -> {
                // Countdown in the header, a bar that drains, and what comes next.
                val total = (i.restTotal ?: (i.restEnd!! - now)).coerceAtLeast(1L)
                val left = i.restEnd!! - now
                val text = i.exName?.let { "Up next: $it · ${i.setLine}" } ?: "Rest, then finish when you're ready."
                b.setContentTitle("Rest ${fmtLeft(left)}").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                    .setWhen(i.restEnd).setChronometerCountDown(true)
                    .setProgress(1000, (1000 * (total - left) / total).toInt().coerceIn(0, 1000), false)
                b.addAction(action(ctx, "−15s", "minus", 21)); b.addAction(action(ctx, "+15s", "plus", 22)); b.addAction(action(ctx, "Skip rest", "skip", 23))
            }
            i.exName != null -> {
                b.setContentTitle(i.exName).setContentText(i.setLine).setWhen(i.start)
                if (i.total > 0) b.setProgress(i.total, i.done, false)
                b.addAction(action(ctx, "Complete set", "done", 24))
            }
            else -> {
                val text = if (i.total > 0) "All ${i.total} sets done. Finish when you're ready." else "Add an exercise to get going."
                b.setContentTitle(i.title).setContentText(text).setWhen(i.start)
                if (i.total > 0) b.setProgress(i.total, i.done, false)
            }
        }
        // Android 16: show as a Live Update (status bar chip with the timer).
        if (Build.VERSION.SDK_INT >= 36) b.addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
        return b.build()
    }

    private fun fmtLeft(ms: Long): String { val s = ((ms + 999) / 1000).toInt(); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
}

/** Volt lime, the app's accent. */
const val VOLT = 0xFFC8F031.toInt()

/** Keeps Lift Log running while a workout is in progress, showing [LiveNotifier]'s notification. */
class WorkoutService : android.app.Service() {
    override fun onBind(intent: Intent?): android.os.IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = LiveNotifier.current ?: run { stopSelf(); return START_NOT_STICKY }
        val type = if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { androidx.core.app.ServiceCompat.startForeground(this, LiveNotifier.ID, n, type) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }
}

/** "Rest over" as a heads-up on the lock screen, with the next set and a button to complete it. */
object RestOver {
    /** A channel's sound can't change once created, so the Volt rest sound got a new channel; the old one goes. */
    const val CHANNEL = "rest_v2"
    const val ID = 7
    fun post(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            runCatching { nm.deleteNotificationChannel("rest") }
            val sound = android.net.Uri.parse("android.resource://${ctx.packageName}/${R.raw.rest_over}")
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Rest timer", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Tells you when your rest is over, with the next set"; enableVibration(true); vibrationPattern = longArrayOf(0, 250, 120, 250)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(sound, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            })
        }
        val line = LiveNotifier.nextLine(ctx)
        val open = PendingIntent.getActivity(ctx, 25, Intent(ctx, MainActivity::class.java).putExtra(LiveBridge.EXTRA, "open")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("Rest over. Go!")
            .setColor(VOLT)
            .setContentText(line?.let { "Next: $it" } ?: "Time for your next set")
            .setAutoCancel(true).setTimeoutAfter(5 * 60_000L)
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_ALARM)
        if (line != null) b.addAction(LiveNotifier.action(ctx, "Complete set", "done", 26))
        runCatching { nm.notify(ID, b.build()) }
    }
    fun clear(ctx: Context) { ctx.getSystemService(NotificationManager::class.java)?.cancel(ID) }
}

/** Buttons on the notifications. If the app has been closed there is no workout state in memory to change. */
class LiveActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.getStringExtra(LiveBridge.EXTRA) ?: return
        RestOver.clear(context)
        if (!LiveBridge.send(a)) LiveNotifier.orphan(context)
    }
}

/* ---------- home screen widget ---------- */

class LiftWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = render(context, manager, appWidgetIds)

    companion object {
        private fun prefs(ctx: Context) = ctx.getSharedPreferences("widget", Context.MODE_PRIVATE)

        /** Stores what the widget needs (so it can redraw on its own, e.g. when a new week starts) and redraws it. */
        fun save(ctx: Context, i: WidgetInfo) {
            prefs(ctx).edit()
                .putString("weeks", i.weeks.joinToString(","))
                .putString("recent", i.recent.joinToString(";") { "${it.first}:${it.second}" })
                .putInt("goal", i.goal ?: 0)
                .putLong("active", i.activeStart ?: 0L)
                .putString("rid", i.nextRoutineId).putString("rname", i.nextRoutineName)
                .apply()
            val m = AppWidgetManager.getInstance(ctx)
            val ids = m.getAppWidgetIds(ComponentName(ctx, LiftWidget::class.java))
            if (ids.isNotEmpty()) render(ctx, m, ids)
        }

        private fun open(ctx: Context, rc: Int, action: String) = PendingIntent.getActivity(ctx, rc,
            Intent(ctx, MainActivity::class.java).putExtra(LiveBridge.EXTRA, action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun render(ctx: Context, m: AppWidgetManager, ids: IntArray) {
            val p = prefs(ctx); val now = System.currentTimeMillis()
            val weeks = p.getString("weeks", "")!!.split(',').mapNotNull { it.toLongOrNull() }
            val recent = p.getString("recent", "")!!.split(';').mapNotNull { s -> s.split(':').takeIf { it.size == 2 }?.let { (a, b) -> a.toLongOrNull()?.let { x -> b.toLongOrNull()?.let { y -> x to y } } } }
            val n = widgetNumbers(weeks, recent, now)
            val goal = p.getInt("goal", 0); val active = p.getLong("active", 0L)
            val rid = p.getString("rid", null); val rname = p.getString("rname", null)
            val v = RemoteViews(ctx.packageName, R.layout.widget_lift)
            v.setTextViewText(R.id.w_big, if (goal > 0) "${n.workouts} of $goal" else count(n.workouts, "workout"))
            val mins = if (n.minutes >= 60) "${n.minutes / 60}h ${n.minutes % 60}m" else "${n.minutes}m"
            v.setTextViewText(R.id.w_sub, (if (goal > 0) "workouts this week" else "this week") + (if (n.minutes > 0) " · $mins" else ""))
            v.setTextViewText(R.id.w_streak, if (n.streak > 0) "🔥 ${n.streak}-week streak" else "Start a streak this week")
            if (active > 0) {
                v.setTextViewText(R.id.w_btn_text, "Resume workout")
                v.setViewVisibility(R.id.w_chrono, View.VISIBLE)
                v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime() - (now - active), null, true)
                v.setOnClickPendingIntent(R.id.w_btn, open(ctx, 31, "open"))
            } else {
                v.setViewVisibility(R.id.w_chrono, View.GONE)
                v.setChronometer(R.id.w_chrono, SystemClock.elapsedRealtime(), null, false)
                if (rid != null && rname != null) {
                    v.setTextViewText(R.id.w_btn_text, "Start $rname")
                    v.setOnClickPendingIntent(R.id.w_btn, open(ctx, 31, "start:$rid"))
                } else {
                    v.setTextViewText(R.id.w_btn_text, "Start workout")
                    v.setOnClickPendingIntent(R.id.w_btn, open(ctx, 31, "empty"))
                }
            }
            v.setOnClickPendingIntent(R.id.w_root, open(ctx, 30, "home"))
            ids.forEach { m.updateAppWidget(it, v) }
        }
    }
}

/* ---------- share image ---------- */

/** Hands a rendered share card to other apps, or saves it to the photos. PNG, so a transparent sticker stays transparent. */
object ShareImage {
    suspend fun share(act: Activity, bmp: Bitmap, text: String): Boolean = runCatching {
        val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val dir = File(act.cacheDir, "share").apply { mkdirs() }
            // A new name each time: some apps cache by URI and would show the previous card.
            dir.listFiles()?.forEach { it.delete() }
            File(dir, "lift-log-workout-${System.currentTimeMillis()}.png").also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val uri = FileProvider.getUriForFile(act, "${act.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", uri)
        act.startActivity(Intent.createChooser(send, "Share workout").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    }.getOrDefault(false)

    /** Into Pictures/Lift Log, where the gallery and Instagram find it. Needs Android 10+ (no storage permission). */
    suspend fun save(ctx: Context, bmp: Bitmap, name: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < 29) return@withContext false
        runCatching {
            val cr = ctx.contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "Lift Log" } + " ${System.currentTimeMillis() / 1000}.png")
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Lift Log")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            cr.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return@runCatching false
            values.clear(); values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0); cr.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }
}
