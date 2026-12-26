package app.liftlog

/**
 * The lock-screen workout card (a Live Activity) is drawn by Swift: iosApp/iosApp/LiveActivity.swift implements
 * this and registers itself in [LiveBridge] when the app starts.
 */
interface LiveHost {
    /**
     * Shows or updates the card. Times are seconds since 1970; [restEndSec] is 0 when no rest is running.
     * [exName] and [setLine] describe the next set and are empty when every set is ticked.
     */
    fun show(title: String, startSec: Double, restEndSec: Double, restTotalSec: Double, exName: String, setLine: String, done: Int, total: Int)
    fun hide()
}

object LiveBridge {
    /** Set from Swift on iOS 16.2 and later. */
    var host: LiveHost? = null
    internal var onAction: ((String) -> Unit)? = null
    /** A button on the lock-screen card: "minus", "plus", "skip" or "done". Called from Swift. */
    fun action(name: String) { onAction?.invoke(name) }
}
