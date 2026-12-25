@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.liftlog.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.posix.memcpy

@Composable
actual fun KeepScreenOn(enabled: Boolean) {
    DisposableEffect(enabled) {
        UIApplication.sharedApplication.idleTimerDisabled = enabled
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

/** iOS uses the swipe-back gesture of the screens themselves; nothing to hook here. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {}

/** Light or dark status bar (and system sheets) to match the app's theme. */
@Composable
actual fun SystemBars(dark: Boolean) {
    SideEffect {
        UIApplication.sharedApplication.keyWindow?.overrideUserInterfaceStyle =
            if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
    }
}

/** Space Grotesk, bundled with the app (iosApp/iosApp/Resources), as on Android. */
@Composable
actual fun appFont(): FontFamily = remember {
    runCatching {
        fun f(file: String, w: FontWeight) = Font("SpaceGrotesk-$file", bundleBytes("space_grotesk_$file", "ttf")!!, w)
        FontFamily(f("regular", FontWeight.Normal), f("medium", FontWeight.Medium), f("semibold", FontWeight.SemiBold), f("bold", FontWeight.Bold))
    }.getOrDefault(FontFamily.Default)
}

/** A file from the app bundle, or null. */
fun bundleBytes(name: String, ext: String): ByteArray? =
    NSBundle.mainBundle.pathForResource(name, ofType = ext)?.let { NSData.dataWithContentsOfFile(it) }?.toByteArray()

fun NSData.toByteArray(): ByteArray {
    val n = length.toInt(); val out = ByteArray(n)
    if (n > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
