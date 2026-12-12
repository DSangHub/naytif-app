package app.naytif

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import app.naytif.databinding.ActivityMainBinding
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val adapter = NotificationAdapter(
        onTag = { notif, importance ->
            NotificationStore.update(notif.key) { it.copy(importance = importance) }
        },
        onFavorite = { notif ->
            NotificationStore.update(notif.key) { it.copy(isFavorite = !it.isFavorite) }
        },
        onDelete = { notif ->
            NaytifNotificationListener.dismiss(notif.key)
        },
        onTimer = { notif, minutes ->
            val deleteAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutes.toLong())
            NotificationStore.update(notif.key) { it.copy(autoDeleteAt = deleteAt) }
        },
        onOpen = { notif ->
            AppInfo.open(this, notif)
        }
    )

    private val onStoreChanged: () -> Unit = { runOnUiThread { refresh() } }

    // Refreshes the screen every 30 seconds while it's visible, so the
    // "Deletes in Xm" countdowns stay current.
    private val uiHandler = Handler(Looper.getMainLooper())
    private val countdownTick = object : Runnable {
        override fun run() {
            refresh()
            uiHandler.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        NotificationStore.init(this)

        binding.recycler.layoutManager = LinearLayoutManager(this)
        binding.recycler.adapter = adapter

        binding.btnEnable.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.btnApps.setOnClickListener {
            startActivity(Intent(this, AppsOfInterestActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        NotificationStore.onChange = onStoreChanged
        // Refreshes straight away too, e.g. after coming back from the notification access settings.
        uiHandler.removeCallbacks(countdownTick)
        uiHandler.post(countdownTick)
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(countdownTick)
        if (NotificationStore.onChange === onStoreChanged) NotificationStore.onChange = null
    }

    private fun refresh() {
        val enabled = isNotificationServiceEnabled()
        binding.btnEnable.visibility = if (enabled) View.GONE else View.VISIBLE
        binding.status.text = if (enabled) "Listening…" else "Notification access required"
        adapter.submit(NotificationStore.all())
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return enabled?.contains(packageName) == true
    }
}
