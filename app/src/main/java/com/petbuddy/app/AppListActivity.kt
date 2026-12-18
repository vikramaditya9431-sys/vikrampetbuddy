package com.petbuddy.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppListActivity : Activity() {

    private var strictDays = 0
    private lateinit var root: LinearLayout

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sv = ScrollView(this)
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(36), dp(16), dp(36))
        sv.addView(root)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun text(s: String, size: Float): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setPadding(0, dp(6), 0, dp(6))
        return t
    }

    private fun button(s: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = s
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }

    private fun render() {
        root.removeAllViews()
        root.addView(text("Block apps", 26f))

        if (!Settings.canDrawOverlays(this)) {
            root.addView(text("First allow \"display over other apps\" on the PetBuddy home screen, or blocking will not work.", 14f))
        }

        root.addView(text("Strict days: " + (if (strictDays == 0) "off" else strictDays.toString()), 18f))
        root.addView(text("With strict days above 0, an app you switch on cannot be unblocked until those days end.", 13f))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(button("- day") {
            if (strictDays > 0) strictDays--
            render()
        })
        row.addView(button("+ day") {
            strictDays++
            render()
        })
        root.addView(row)

        val df = SimpleDateFormat("d MMM", Locale.getDefault())
        for ((pkg, name) in Blocker.installedApps(this)) {
            val sw = Switch(this)
            val strict = Blocker.isStrict(this, pkg)
            sw.text = if (strict) name + " (locked until " + df.format(Date(Blocker.strictUntil(this, pkg))) + ")" else name
            sw.textSize = 16f
            sw.setPadding(0, dp(10), 0, dp(10))
            sw.isChecked = Blocker.isBlocked(this, pkg)
            sw.isEnabled = !strict
            sw.setOnCheckedChangeListener { _, on ->
                Blocker.setBlocked(this, pkg, on, strictDays)
                ensureService()
                root.post { render() }
            }
            root.addView(sw)
        }
        ensureService()
    }

    private fun ensureService() {
        if (Blocker.blocked(this).isNotEmpty() && Settings.canDrawOverlays(this) && Tracker.hasUsageAccess(this)) {
            startForegroundService(Intent(this, BlockService::class.java))
        }
    }
}