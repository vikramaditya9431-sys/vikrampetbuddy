package com.petbuddy.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class BlockService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var current = ""
    private var since = 0L
    private var overlay: View? = null
    private var shownFor = ""
    private var lastNote = ""

    private val loop = object : Runnable {
        override fun run() {
            try {
                watch()
            } catch (e: Exception) {
            }
            handler.postDelayed(this, 700)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("block", "PetBuddy blocking", NotificationManager.IMPORTANCE_LOW)
        )
        val n = note("Starting...")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(3, n, -1)
        } else {
            startForeground(3, n)
        }
        since = System.currentTimeMillis() - 2 * 60 * 60 * 1000
        handler.post(loop)
    }

    private fun note(text: String): Notification {
        return Notification.Builder(this, "block")
            .setContentTitle("PetBuddy is guarding")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    private fun updateNote(text: String) {
        if (text == lastNote) return
        lastNote = text
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(3, note(text))
    }

    private fun watch() {
        if (!Tracker.hasUsageAccess(this)) {
            updateNote("Usage access is OFF")
            return
        }
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(since, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                current = e.packageName
            }
        }
        since = now - 10000

        val pkg = current
        if (pkg.isNotEmpty() && Blocker.isBlocked(this, pkg)) {
            show(pkg)
            updateNote("Blocked: $pkg")
        } else {
            hide()
            updateNote("Watching. Now open: " + (if (pkg.isEmpty()) "unknown" else pkg))
        }
    }

    private fun show(pkg: String) {
        if (overlay != null && shownFor == pkg) return
        hide()
        if (!Settings.canDrawOverlays(this)) {
            updateNote("Allow Display over other apps")
            return
        }
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundColor(Color.parseColor("#F9EFE7"))
        box.setPadding(64, 64, 64, 64)

        val title = TextView(this)
        title.text = "$label is blocked"
        title.textSize = 26f
        title.setTextColor(Color.parseColor("#222222"))
        title.gravity = Gravity.CENTER

        val sub = TextView(this)
        sub.text = "Stay focused. Your pet is proud of you."
        sub.textSize = 16f
        sub.setTextColor(Color.parseColor("#555555"))
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, 24, 0, 48)

        val btn = Button(this)
        btn.text = "Go home"
        btn.isAllCaps = false
        btn.setOnClickListener { goHome() }

        box.addView(title)
        box.addView(sub)
        box.addView(btn)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.addView(box, lp)
            overlay = box
            shownFor = pkg
        } catch (e: Exception) {
            updateNote("Overlay failed: " + e.javaClass.simpleName)
        }
    }

    private fun hide() {
        val v = overlay ?: return
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(v)
        } catch (e: Exception) {
        }
        overlay = null
        shownFor = ""
    }

    private fun goHome() {
        val i = Intent(Intent.ACTION_MAIN)
        i.addCategory(Intent.CATEGORY_HOME)
        i.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(i)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        hide()
        super.onDestroy()
    }
}
