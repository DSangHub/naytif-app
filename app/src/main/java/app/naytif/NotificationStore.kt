package app.naytif

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val importance: Importance = Importance.NORMAL,
    val isFavorite: Boolean = false,
    val autoDeleteAt: Long? = null,
    /** App's display name when captured; used if the app is later uninstalled. */
    val appName: String = ""
)

enum class Importance {
    LOW, NORMAL, HIGH, CRITICAL
}

/**
 * The inbox: every captured notification plus the user's importance, star and timer
 * choices. It's saved to the app's private storage, so the inbox survives the app
 * closing, Android killing the process, and the phone restarting.
 *
 * A notification stays here after it's swiped away in the status bar. It leaves the
 * inbox only when the user deletes it or its auto-delete timer runs out.
 */
object NotificationStore {
    private const val TAG = "NaytifStore"
    private const val FILE_NAME = "notifications.json"
    private const val MAX_ITEMS = 500

    private val items = mutableListOf<CapturedNotification>()
    private var file: AtomicFile? = null

    /** Called after every change. The visible screen sets this to refresh itself. */
    @Volatile
    var onChange: (() -> Unit)? = null

    /** Loads the saved inbox the first time it's called; later calls do nothing. */
    fun init(context: Context) {
        synchronized(this) {
            if (file == null) {
                val f = AtomicFile(File(context.applicationContext.filesDir, FILE_NAME))
                file = f
                items.clear()
                items.addAll(read(f))
            }
        }
    }

    fun all(): List<CapturedNotification> = synchronized(this) { items.toList() }

    /**
     * Adds a new notification at the top, or refreshes the title/text of one already in
     * the inbox while keeping the user's importance, star and timer.
     */
    fun upsert(incoming: CapturedNotification) {
        synchronized(this) {
            val index = items.indexOfFirst { it.key == incoming.key }
            if (index >= 0) {
                val previous = items[index]
                items[index] = incoming.copy(
                    importance = previous.importance,
                    isFavorite = previous.isFavorite,
                    autoDeleteAt = previous.autoDeleteAt
                )
            } else {
                items.add(0, incoming)
                trim()
            }
            save()
        }
        notifyChanged()
    }

    fun update(key: String, transform: (CapturedNotification) -> CapturedNotification) {
        val changed = synchronized(this) {
            val index = items.indexOfFirst { it.key == key }
            if (index >= 0) {
                items[index] = transform(items[index])
                save()
            }
            index >= 0
        }
        if (changed) notifyChanged()
    }

    fun remove(key: String) {
        val removed = synchronized(this) {
            val r = items.removeAll { it.key == key }
            if (r) save()
            r
        }
        if (removed) notifyChanged()
    }

    /** Removes unstarred notifications whose timer has run out and returns their keys. */
    fun removeExpired(now: Long): Set<String> {
        val expired = synchronized(this) {
            val keys = items.filter { n ->
                val deleteAt = n.autoDeleteAt
                deleteAt != null && deleteAt <= now && !n.isFavorite
            }.map { it.key }.toSet()
            if (keys.isNotEmpty()) {
                items.removeAll { it.key in keys }
                save()
            }
            keys
        }
        if (expired.isNotEmpty()) notifyChanged()
        return expired
    }

    private fun notifyChanged() {
        onChange?.invoke()
    }

    /** Caps the inbox size by dropping the oldest unstarred notifications. */
    private fun trim() {
        while (items.size > MAX_ITEMS) {
            val oldest = items.indexOfLast { !it.isFavorite }
            if (oldest < 0) break
            items.removeAt(oldest)
        }
    }

    private fun save() {
        val f = file ?: return
        val array = JSONArray()
        items.forEach { array.put(toJson(it)) }
        val stream = try {
            f.startWrite()
        } catch (e: IOException) {
            Log.e(TAG, "Could not open the inbox file for writing", e)
            return
        }
        try {
            stream.write(array.toString().toByteArray(Charsets.UTF_8))
            f.finishWrite(stream)
        } catch (e: IOException) {
            Log.e(TAG, "Could not save the inbox", e)
            f.failWrite(stream)
        }
    }

    private fun read(f: AtomicFile): List<CapturedNotification> {
        val bytes = try {
            f.readFully()
        } catch (e: FileNotFoundException) {
            return emptyList() // first run
        } catch (e: IOException) {
            Log.e(TAG, "Could not read the saved inbox; starting empty", e)
            return emptyList()
        }
        return try {
            val array = JSONArray(String(bytes, Charsets.UTF_8))
            (0 until array.length()).mapNotNull { i -> fromJson(array.optJSONObject(i)) }
        } catch (e: JSONException) {
            Log.e(TAG, "Saved inbox is damaged; starting empty", e)
            emptyList()
        }
    }

    private fun toJson(n: CapturedNotification): JSONObject = JSONObject().apply {
        put("key", n.key)
        put("packageName", n.packageName)
        put("appName", n.appName)
        put("title", n.title)
        put("text", n.text)
        put("postTime", n.postTime)
        put("importance", n.importance.name)
        put("isFavorite", n.isFavorite)
        n.autoDeleteAt?.let { put("autoDeleteAt", it) }
    }

    private fun fromJson(o: JSONObject?): CapturedNotification? {
        if (o == null) return null
        val key = o.optString("key")
        if (key.isEmpty()) return null
        return CapturedNotification(
            key = key,
            packageName = o.optString("packageName"),
            appName = o.optString("appName"),
            title = o.optString("title"),
            text = o.optString("text"),
            postTime = o.optLong("postTime"),
            importance = runCatching { Importance.valueOf(o.optString("importance")) }
                .getOrDefault(Importance.NORMAL),
            isFavorite = o.optBoolean("isFavorite"),
            autoDeleteAt = if (o.has("autoDeleteAt")) o.optLong("autoDeleteAt") else null
        )
    }
}
