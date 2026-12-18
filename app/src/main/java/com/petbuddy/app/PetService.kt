package com.petbuddy.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class PetService : Service() {

    private var wm: WindowManager? = null
    private var box: LinearLayout? = null
    private var bubble: TextView? = null
    private var face: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastNudge = 0L

    private val hideBubble = Runnable { bubble?.visibility = View.GONE }

    private val loop = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("pet", "Pet", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel("report", "Daily report", NotificationManager.IMPORTANCE_DEFAULT)
        )

        val n = Notification.Builder(this, "pet")
            .setContentTitle("PetBuddy is looking after you")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = windowManager

        val bubbleView = TextView(this)
        bubbleView.textSize = 13f
        bubbleView.setTextColor(Color.BLACK)
        bubbleView.setPadding(dp(10), dp(8), dp(10), dp(8))
        bubbleView.maxWidth = dp(220)
        bubbleView.visibility = View.GONE
        val bg = GradientDrawable()
        bg.setColor(Color.WHITE)
        bg.cornerRadius = dp(12).toFloat()
        bg.setStroke(dp(1), Color.LTGRAY)
        bubbleView.background = bg
        bubble = bubbleView

        val faceView = TextView(this)
        faceView.text = "\uD83D\uDC36"
        faceView.textSize = 44f
        face = faceView

        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.addView(bubbleView)
        container.addView(faceView)
        box = container

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = dp(16)
        params.y = dp(220)

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager.updateViewLayout(container, params)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) say(summary(), 7000L)
                }
            }
            true
        }

        windowManager.addView(container, params)
        handler.post(loop)
    }

    private fun say(text: String, ms: Long) {
        val b = bubble ?: return
        b.text = text
        b.visibility = View.VISIBLE
        handler.removeCallbacks(hideBubble)
        handler.postDelayed(hideBubble, ms)
    }

    private fun summary(): String {
        if (!Tracker.hasUsageAccess(this)) return "I need Usage Access to help you."
        val per = Tracker.minutesPerApp(this, Tracker.startOfToday(), System.currentTimeMillis())
        val t = Tracker.totals(this, per)
        return "Today: productive " + Tracker.fmt(t[Kind.PRODUCTIVE] ?: 0L) +
            ", distracting " + Tracker.fmt(t[Kind.DISTRACTING] ?: 0L) + "."
    }

    private fun tick() {
        if (!Tracker.hasUsageAccess(this)) return
        val now = System.currentTimeMillis()

        // Mood from the last 60 minutes
        val recent = Tracker.totals(this, Tracker.minutesPerApp(this, now - 3_600_000L, now))
        val d = recent[Kind.DISTRACTING] ?: 0L
        val all = d + (recent[Kind.PRODUCTIVE] ?: 0L) + (recent[Kind.NEUTRAL] ?: 0L)
        val share = if (all < 5L) 0.0 else d.toDouble() / all.toDouble()
        face?.text = when {
            share < 0.25 -> "\uD83D\uDC36"
            share < 0.6 -> "\uD83E\uDD7A"
            else -> "\uD83D\uDE2D"
        }

        // Today's totals
        val per = Tracker.minutesPerApp(this, Tracker.startOfToday(), now)
        val today = Tracker.totals(this, per)
        val dToday = today[Kind.DISTRACTING] ?: 0L

        // Gentle nudge at most every 30 minutes
        if (dToday > Tracker.goal(this) && now - lastNudge > 30 * 60_000L) {
            lastNudge = now
            say("You're over your limit today. Time to put the phone down?", 8000L)
        }

        // Evening report, once per day after 9 PM
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val dayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prefs = Tracker.prefs(this)
        if (hour >= 21 && prefs.getString("last_report", "") != dayKey) {
            prefs.edit().putString("last_report", dayKey).apply()
            sendReport(per, today)
        }
    }

    private fun sendReport(per: Map<String, Long>, today: Map<Kind, Long>) {
        val short = "Productive " + Tracker.fmt(today[Kind.PRODUCTIVE] ?: 0L) +
            " \u00B7 Distracting " + Tracker.fmt(today[Kind.DISTRACTING] ?: 0L)
        val full = short + "\n" + Tracker.reportText(this, per)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "report")
            .setContentTitle("Your day with PetBuddy")
            .setContentText(short)
            .setStyle(Notification.BigTextStyle().bigText(full))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(2, n)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            val b = box
            if (b != null) wm?.removeView(b)
        } catch (e: Exception) {
            // view was never added
        }
        super.onDestroy()
    }
}
