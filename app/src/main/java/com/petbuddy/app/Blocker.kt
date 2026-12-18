package com.petbuddy.app

import android.content.Context
import android.content.Intent

object Blocker {

    private const val KEY = "blocked_apps"

    fun blocked(ctx: Context): Set<String> =
        Tracker.prefs(ctx).getStringSet(KEY, emptySet()) ?: emptySet()

    fun isBlocked(ctx: Context, pkg: String): Boolean =
        pkg != ctx.packageName && pkg in blocked(ctx)

    fun strictUntil(ctx: Context, pkg: String): Long =
        Tracker.prefs(ctx).getLong("strict_$pkg", 0L)

    fun isStrict(ctx: Context, pkg: String): Boolean =
        strictUntil(ctx, pkg) > System.currentTimeMillis()

    // Returns false when the change is refused because strict block is active.
    fun setBlocked(ctx: Context, pkg: String, on: Boolean, strictDays: Int = 0): Boolean {
        if (!on && isStrict(ctx, pkg)) return false
        val set = HashSet(blocked(ctx))
        val ed = Tracker.prefs(ctx).edit()
        if (on) {
            set.add(pkg)
            if (strictDays > 0) {
                val until = System.currentTimeMillis() + strictDays * 86_400_000L
                if (until > strictUntil(ctx, pkg)) ed.putLong("strict_$pkg", until)
            }
        } else {
            set.remove(pkg)
            ed.remove("strict_$pkg")
        }
        ed.putStringSet(KEY, set).apply()
        return true
    }

    fun installedApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { Pair(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.first != ctx.packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
}