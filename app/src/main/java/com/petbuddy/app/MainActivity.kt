package com.petbuddy.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var root: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sv = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(36))
        }
        sv.addView(root)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun tv(s: String, size: Float = 15f, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(Color.parseColor("#1d2a26"))
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        t.setPadding(0, dp(6), 0, dp(6))
        return t
    }

    private fun btn(s: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = s
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }

    private fun render() {
        root.removeAllViews()
        root.addView(tv("\uD83D\uDC36 PetBuddy", 26f, true))
        root.addView(tv("Your pet watches which apps you use, not your screen. Everything stays on this phone.", 13f))

        val usage = Tracker.hasUsageAccess(this)
        val overlay = Settings.canDrawOverlays(this)
        val notif = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        if (!usage) {
            root.addView(btn("1. Allow Usage Access") {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            })
            root.addView(tv("In the list that opens, tap PetBuddy and switch it on.", 13f))
        }
        if (!overlay) {
            root.addView(btn("2. Allow display over other apps") {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            })
        }
        if (!notif) {
            root.addView(btn("3. Allow notifications") {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            })
        }
        if (!usage) return

        val petOn = Tracker.prefs(this).getBoolean("pet_on", false)
        if (overlay) {
            root.addView(btn(if (petOn) "Stop pet" else "Start pet") {
                val i = Intent(this, PetService::class.java)
                if (petOn) stopService(i) else startForegroundService(i)
                Tracker.prefs(this).edit().putBoolean("pet_on", !petOn).apply()
                render()
            })
        }

        root.addView(btn("Block apps") {
            startActivity(Intent(this, AppListActivity::class.java))
        })

        val per = Tracker.minutesPerApp(this, Tracker.startOfToday(), System.currentTimeMillis())
        val t = Tracker.totals(this, per)

        root.addView(tv("Today", 18f, true))
        root.addView(
            tv(
                "\u2705 Productive: " + Tracker.fmt(t[Kind.PRODUCTIVE] ?: 0L) + "\n" +
                        "\uD83D\uDCF1 Distracting: " + Tracker.fmt(t[Kind.DISTRACTING] ?: 0L) + "\n" +
                        "\uD83D\uDE10 Neutral: " + Tracker.fmt(t[Kind.NEUTRAL] ?: 0L),
                16f
            )
        )
        root.addView(tv(Tracker.reportText(this, per), 15f))

        val goal = Tracker.goal(this)
        root.addView(tv("Daily distracting limit: " + Tracker.fmt(goal), 15f, true))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(btn("- 15 min") {
            Tracker.setGoal(this, goal - 15L)
            render()
        })
        row.addView(btn("+ 15 min") {
            Tracker.setGoal(this, goal + 15L)
            render()
        })
        root.addView(row)

        root.addView(tv("Apps today (tap an app to change its type)", 18f, true))
        val sorted = per.entries.sortedByDescending { it.value }.take(10)
        for (entry in sorted) {
            val pkg = entry.key
            val k = Tracker.kindOf(this, pkg)
            root.addView(btn(Tracker.label(this, pkg) + " \u00B7 " + Tracker.fmt(entry.value) + " \u00B7 " + k.nice) {
                Tracker.setKind(this, pkg, k.next())
                render()
            })
        }
        if (sorted.isEmpty()) root.addView(tv("No app usage recorded yet today.", 14f))
    }
}