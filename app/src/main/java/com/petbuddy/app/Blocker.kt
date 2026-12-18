package com.petbuddy.app

import android.content.Context
import android.content.Intent

object Blocker {

    private const val KEY = "blocked_apps"

    fun blocked(ctx: Context): Set<String> =
        Tracker.prefs(ctx).getStringSet(KEY, emptySet()) ?: emptySet()

    fun isBlocked(ctx: Context, pkg: String): Boolean =
        pkg != ctx.packageName && pkg in blocked(ctx)

    fun setBlocked(ctx: Context, pkg: String, on: Boolean) {
        val set = HashSet(blocked(ctx))
        if (on) set.add(pkg) else set.remove(pkg)
        Tracker.prefs(ctx).edit().putStringSet(KEY, set).apply()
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
