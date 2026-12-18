package com.petbuddy.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class LockActivity : Activity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra("pkg") ?: ""
        val name = Tracker.label(this, pkg)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundColor(Color.parseColor("#1d2a26"))
        box.setPadding(dp(24), dp(24), dp(24), dp(24))

        val face = TextView(this)
        face.text = "\uD83D\uDC36"
        face.textSize = 64f
        face.gravity = Gravity.CENTER
        box.addView(face)

        val msg = TextView(this)
        msg.text = name + " is blocked"
        msg.textSize = 24f
        msg.setTextColor(Color.WHITE)
        msg.gravity = Gravity.CENTER
        msg.setPadding(0, dp(16), 0, dp(24))
        box.addView(msg)

        val b = Button(this)
        b.text = "Go home"
        b.isAllCaps = false
        b.setOnClickListener { goHome() }
        box.addView(b)

        setContentView(box)
    }

    private fun goHome() {
        val h = Intent(Intent.ACTION_MAIN)
        h.addCategory(Intent.CATEGORY_HOME)
        h.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(h)
        finish()
    }

    override fun onBackPressed() {
        goHome()
    }
}