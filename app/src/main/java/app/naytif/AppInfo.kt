package app.naytif

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.widget.Toast
import java.util.concurrent.ConcurrentHashMap

/**
 * Looks up the human-readable name and icon of the app that posted a notification,
 * and opens a notification's original screen when it's tapped in the inbox.
 */
object AppInfo {
    private const val TAG = "NaytifAppInfo"

    private val labels = ConcurrentHashMap<String, String>()
    private val icons = ConcurrentHashMap<String, Drawable>()

    /**
     * Tap targets for notifications captured while naytif has been running. A
     * PendingIntent can't be saved to disk, so after a restart this is empty and a tap
     * falls back to simply opening the app.
     */
    val contentIntents = ConcurrentHashMap<String, PendingIntent>()

    /** "Messages" instead of "com.google.android.apps.messaging". */
    fun label(context: Context, packageName: String, fallback: String = ""): String {
        labels[packageName]?.let { return it }
        val pm = context.packageManager
        val label = try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            // Uninstalled, or not visible to us on Android 11+.
            null
        }
        val result = label?.takeIf { it.isNotBlank() }
            ?: fallback.ifBlank { packageName.substringAfterLast('.') }
        if (label != null) labels[packageName] = result
        return result
    }

    fun icon(context: Context, packageName: String): Drawable? {
        icons[packageName]?.let { return it }
        return try {
            context.packageManager.getApplicationIcon(packageName).also { icons[packageName] = it }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    /**
     * Opens what the notification points to (e.g. the conversation in Messages). If that
     * isn't available any more, opens the app itself.
     */
    fun open(context: Context, n: CapturedNotification) {
        contentIntents[n.key]?.let { intent ->
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    // From Android 14, our own permission to start activities only passes to
                    // another app's PendingIntent if we say so explicitly.
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    intent.send(context, 0, null, null, null, null, options)
                } else {
                    intent.send()
                }
                return
            } catch (e: PendingIntent.CanceledException) {
                contentIntents.remove(n.key)
                Log.d(TAG, "Tap target for ${n.key} is gone; opening the app instead")
            }
        }

        val launch = context.packageManager.getLaunchIntentForPackage(n.packageName)
        if (launch != null) {
            context.startActivity(launch)
        } else {
            Toast.makeText(context, "Can't open ${label(context, n.packageName, n.appName)}", Toast.LENGTH_SHORT).show()
        }
    }
}
