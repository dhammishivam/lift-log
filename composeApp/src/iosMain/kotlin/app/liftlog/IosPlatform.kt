@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.liftlog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.liftlog.data.LiveInfo
import app.liftlog.data.Platform
import app.liftlog.data.bundleBytes
import app.liftlog.data.toByteArray
import app.liftlog.data.toNSData
import app.liftlog.db.LiftDb
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.Foundation.writeToURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationState
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImageWriteToSavedPhotosAlbum
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTTypeCommaSeparatedText
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypeText
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS platform services: files through the system file picker and "Save to Files", photos through the photo picker,
 * sounds that mix with music, haptics, the rest-over notification, the lock-screen workout card (drawn in Swift,
 * see [LiveBridge]) and the share sheet.
 */
class IosPlatform : Platform {
    override val name = "iOS"
    override val appVersion: String = (NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String) ?: "1.0.0"
    override val coachEnabled = true
    override fun openUrl(url: String) {
        NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }
    override fun sqlDriver(): SqlDriver = NativeSqliteDriver(LiftDb.Schema, "liftlog.db")

    /* ---------- presenting system screens ---------- */

    /** The screen on top, to present pickers and share sheets from. */
    private fun top(): UIViewController? {
        var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (vc?.presentedViewController != null) vc = vc.presentedViewController
        return vc
    }
    private fun present(vc: UIViewController) {
        val t = top() ?: return
        vc.popoverPresentationController?.sourceView = t.view // iPad: share sheets open as popovers
        t.presentViewController(vc, animated = true, completion = null)
    }
    // UIKit keeps delegates weakly, so the live one is held here.
    private var docDelegate: NSObject? = null
    private var photoDelegate: NSObject? = null

    private class DocDelegate(val done: (List<NSURL>) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
            done(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = done(emptyList())
    }

    private class PhotoDelegate(val done: (List<PHPickerResult>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
            picker.dismissViewControllerAnimated(true, completion = null)
            done(didFinishPicking.filterIsInstance<PHPickerResult>())
        }
    }

    /* ---------- files ---------- */

    override suspend fun pickTextFiles(): List<Pair<String, String>> {
        val d = CompletableDeferred<List<NSURL>>()
        val types = listOfNotNull(UTTypeCommaSeparatedText, UTTypeJSON, UTTypeText, UTTypeData)
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
        picker.allowsMultipleSelection = true
        val del = DocDelegate { d.complete(it) }; docDelegate = del; picker.delegate = del
        present(picker)
        return d.await().mapNotNull { u ->
            val bytes = NSData.dataWithContentsOfURL(u)?.toByteArray() ?: return@mapNotNull null
            (u.lastPathComponent ?: "file") to bytes.decodeToString()
        }
    }

    override suspend fun saveText(fileName: String, mime: String, text: String): Boolean {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + fileName)
        if (!text.encodeToByteArray().toNSData().writeToURL(url, atomically = true)) return false
        val d = CompletableDeferred<Boolean>()
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        val del = DocDelegate { d.complete(it.isNotEmpty()) }; docDelegate = del; picker.delegate = del
        present(picker)
        return d.await()
    }

    /* ---------- photos ---------- */

    private val photoDir: String by lazy {
        val docs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String
        "$docs/photos".also { NSFileManager.defaultManager.createDirectoryAtPath(it, withIntermediateDirectories = true, attributes = null, error = null) }
    }

    /** Opens the photo picker and returns the picked photos, upright and at most [max] px on the long side. */
    private suspend fun pickPhotos(limit: Int, max: Double): List<UIImage> {
        val cfg = PHPickerConfiguration()
        cfg.filter = PHPickerFilter.imagesFilter
        cfg.selectionLimit = limit.toLong()
        val picked = CompletableDeferred<List<PHPickerResult>>()
        val picker = PHPickerViewController(cfg)
        val del = PhotoDelegate { picked.complete(it) }; photoDelegate = del; picker.delegate = del
        present(picker)
        return picked.await().mapNotNull { r ->
            val one = CompletableDeferred<NSData?>()
            r.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ -> one.complete(data) }
            one.await()?.let { UIImage.imageWithData(it) }?.let { scaled(it, max) }
        }
    }

    /** Redraws [img] upright (this applies its orientation) at most [max] px on the long side. */
    private fun scaled(img: UIImage, max: Double): UIImage {
        val (w, h) = img.size.useContents { width to height }
        val k = minOf(1.0, max / maxOf(w, h, 1.0))
        val fmt = UIGraphicsImageRendererFormat.defaultFormat(); fmt.scale = 1.0
        return UIGraphicsImageRenderer(size = CGSizeMake(w * k, h * k), format = fmt).imageWithActions { _ ->
            img.drawInRect(CGRectMake(0.0, 0.0, w * k, h * k))
        }
    }

    override suspend fun pickAndStorePhotos(): List<String> = pickPhotos(10, 1440.0).mapNotNull { img ->
        val jpg = UIImageJPEGRepresentation(img, 0.82) ?: return@mapNotNull null
        val id = NSUUID().UUIDString + ".jpg"
        if (jpg.writeToFile("$photoDir/$id", atomically = true)) id else null
    }

    override fun loadPhoto(id: String): ImageBitmap? = runCatching {
        NSData.dataWithContentsOfFile("$photoDir/$id")?.toByteArray()?.let { decode(it) }
    }.getOrNull()

    override fun deletePhoto(id: String) { NSFileManager.defaultManager.removeItemAtPath("$photoDir/$id", error = null) }

    override suspend fun pickImage(): ImageBitmap? {
        val img = pickPhotos(1, 1440.0).firstOrNull() ?: return null
        return UIImageJPEGRepresentation(img, 0.9)?.toByteArray()?.let { decode(it) }
    }

    private fun decode(bytes: ByteArray): ImageBitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()

    /* ---------- sharing ---------- */

    private fun ImageBitmap.toUiImage(): UIImage? {
        val png = Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: return null
        return UIImage.imageWithData(png.toNSData())
    }

    override suspend fun shareImage(img: ImageBitmap, text: String): Boolean {
        val ui = img.toUiImage() ?: return false
        present(UIActivityViewController(activityItems = listOf(ui, text), applicationActivities = null))
        return true
    }

    override suspend fun saveImage(img: ImageBitmap, name: String): Boolean {
        val ui = img.toUiImage() ?: return false
        UIImageWriteToSavedPhotosAlbum(ui, null, null, null)
        return true
    }

    override fun shareText(text: String, title: String): Boolean {
        present(UIActivityViewController(activityItems = listOf(text), applicationActivities = null))
        return true
    }

    private val mascots = HashMap<String, ImageBitmap?>()
    override fun mascot(kind: String): ImageBitmap? = mascots.getOrPut(kind) {
        if (kind !in setOf("titan", "classic", "pump", "champ")) null else bundleBytes("mascot_$kind", "webp")?.let { runCatching { decode(it) }.getOrNull() }
    }

    /* ---------- haptics and sounds (sources: docs/licenses/SOUNDS.md) ---------- */

    private val foreground get() = UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive

    override fun alert() {
        AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeWarning)
    }

    override fun celebrate() {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }

    private var soundsOn = true
    // Ambient: mixes with music and podcasts, and stays quiet when the ring/silent switch is on silent.
    private val players: Map<String, AVAudioPlayer?> by lazy {
        runCatching {
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = null)
        }
        mapOf("set" to "set_done", "count" to "countdown", "rest" to "rest_over", "record" to "record", "finish" to "finish").mapValues { (_, file) ->
            NSBundle.mainBundle.URLForResource(file, withExtension = "m4a")?.let { AVAudioPlayer(contentsOfURL = it, error = null) }?.also { it.prepareToPlay() }
        }
    }
    override fun setSounds(on: Boolean) { soundsOn = on; if (on) players }
    override fun sound(kind: String) {
        if (!soundsOn || !foreground) return
        if (kind == "rest" && lateForRest()) return
        val p = players[kind] ?: return
        p.volume = if (kind == "count") 0.7f else 1f
        p.currentTime = 0.0
        p.play()
    }

    /* ---------- rest over while Lift Log is in the background ---------- */

    private var askedNotifications = false
    /** When the last rest was due to end; kept after it's cleared, so a late "rest over" can be told apart. */
    private var lastRestEnd = 0L
    private fun nowMillis() = (NSDate().timeIntervalSince1970 * 1000).toLong()
    /** Opening the app well after the rest ended: the notification already rang, so the app stays quiet. */
    private fun lateForRest() = lastRestEnd > 0 && nowMillis() - lastRestEnd > 3000
    override fun setRestEnd(atMillis: Long?) {
        if (atMillis != null) lastRestEnd = atMillis
        val c = UNUserNotificationCenter.currentNotificationCenter()
        c.removePendingNotificationRequestsWithIdentifiers(listOf("rest"))
        if (atMillis == null) return
        askNotifications()
        val secs = (atMillis - NSDate().timeIntervalSince1970 * 1000) / 1000.0
        if (secs < 1.0) return
        val content = UNMutableNotificationContent()
        content.setTitle("Rest over. Go!")
        content.setBody("Time for your next set.")
        content.setSound(UNNotificationSound.soundNamed("rest_over_alert.caf"))
        c.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("rest", content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(secs, repeats = false)), null)
    }

    /** In the app the buzz says it; in the background the scheduled notification already has. */
    override fun restOver() { if (foreground && !lateForRest()) dispatch_async(dispatch_get_main_queue()) { alert() } }

    /* ---------- notification permission ---------- */

    /** True when notifications for Lift Log are turned off in Settings, so rest over is silent outside the app. */
    final override var notificationsBlocked by mutableStateOf(false)
        private set
    private fun askNotifications() {
        if (askedNotifications) return
        askedNotifications = true
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> checkNotifications() }
    }
    private fun checkNotifications() {
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { st ->
            val off = st?.authorizationStatus == UNAuthorizationStatusDenied
            dispatch_async(dispatch_get_main_queue()) { notificationsBlocked = off }
        }
    }
    override fun openNotificationSettings() {
        NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }

    init {
        checkNotifications()
        // Coming back from Settings (or anywhere else): look again.
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ -> checkNotifications() }
    }

    /* ---------- the lock-screen workout card ---------- */

    override fun liveWorkout(info: LiveInfo?) {
        // Ask while the app is on screen, at the start of the workout, not in the middle of the first rest.
        if (info != null) askNotifications()
        val h = LiveBridge.host ?: return
        if (info == null) { h.hide(); return }
        h.show(
            title = info.title.ifBlank { "Workout" },
            startSec = info.start / 1000.0,
            restEndSec = (info.restEnd ?: 0L) / 1000.0,
            restTotalSec = (info.restTotal ?: 0L) / 1000.0,
            exName = info.exName.orEmpty(),
            setLine = info.setLine.orEmpty(),
            done = info.done,
            total = info.total,
        )
    }

    override fun setActionHandler(handler: (String) -> Unit) {
        LiveBridge.onAction = { a -> dispatch_async(dispatch_get_main_queue()) { handler(a) } }
    }
}
