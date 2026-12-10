package io.github.simbridge

import android.app.Activity
import android.app.ActivityManager

/** Optionally keeps SimBridge's card out of Recents (issue #12); the app keeps running as usual. */
object Recents {
    fun apply(a: Activity) {
        val hide = LinkApp.core(a).prefs.hideFromRecents
        runCatching { a.getSystemService(ActivityManager::class.java).appTasks.forEach { it.setExcludeFromRecents(hide) } }
    }
}
