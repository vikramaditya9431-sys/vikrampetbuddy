package com.petbuddy.app

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class AppListActivity : Activity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sv = ScrollView(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(36), dp(16), dp(36))
        sv.addView(root)
        setContentView(sv)

        val title = TextView(this)
        title.text = "Block apps"
        title.textSize = 26f
        title.setPadding(0, 0, 0, dp(12))
        root.addView(title)

        for ((pkg, name) in Blocker.installedApps(this)) {
            val sw = Switch(this)
            sw.text = name
            sw.textSize = 16f
            sw.setPadding(0, dp(10), 0, dp(10))
            sw.isChecked = Blocker.isBlocked(this, pkg)
            sw.setOnCheckedChangeListener { _, on ->
                Blocker.setBlocked(this, pkg, on)
            }
            root.addView(sw)
        }
    }
}