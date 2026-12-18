package com.petbuddy.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Process
import java.util.Calendar

enum class Kind(val nice: String) {
    PRODUCTIVE("Productive"),
    DISTRACTING("Distracting"),
    NEUTRAL("Neutral");

    fun next(): Kind = values()[(ordinal + 1) % 3]
}

object Tracker {

    private val distracting = setOf(
        "com.instagram.android", "com.google.android.youtube", "com.facebook.katana",
        "com.snapchat.android", "com.twitter.android", "com.reddit.frontpage",
        "com.netflix.mediaclient", "com.zhiliaoapp.musically", "in.mohalla.sharechat"
    )

    private val productive = setOf(
        "com.google.android.apps.docs", "com.google.android.keep", "com.amazon.kindle",
        "com.google.android.apps.classroom", "com.google.android.calculator",
        "notion.id", "com.duolingo", "com.google.android.apps.books",
        "com.microsoft.office.word", "com.microsoft.office.onenote"
    )

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("petbuddy", Context.MODE_PRIVATE)

    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun startOfToday(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Minutes of foreground time per app between [from] and [to]. */
    fun minutesPerApp(ctx: Context, from: Long, to: Long): Map<String, Long> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(from, to)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>()
        val totals = HashMap<String, Long>()

        fun close(pkg: String, at: Long) {
            val s = open.remove(pkg) ?: return
            if (at > s) totals[pkg] = (totals[pkg] ?: 0L) + (at - s)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!open.containsKey(e.packageName)) open[e.packageName] = e.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> close(e.packageName, e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    for (p in open.keys.toList()) close(p, e.timeStamp)
                }
            }
        }
        for (p in open.keys.toList()) close(p, to)

        val out = HashMap<String, Long>()
        for ((p, ms) in totals) {
            val m = ms / 60_000
            if (m > 0 && p != ctx.packageName) out[p] = m
        }
        return out
    }

    fun kindOf(ctx: Context, pkg: String): Kind {
        if (pkg == ctx.packageName) return Kind.NEUTRAL
        val saved = prefs(ctx).getString("cat_$pkg", null)
        if (saved != null) {
            try {
                return Kind.valueOf(saved)
            } catch (e: Exception) {
                // fall through to defaults
            }
        }
        if (pkg in distracting) return Kind.DISTRACTING
        if (pkg in productive) return Kind.PRODUCTIVE
        return try {
            when (ctx.packageManager.getApplicationInfo(pkg, 0).category) {
                ApplicationInfo.CATEGORY_GAME,
                ApplicationInfo.CATEGORY_SOCIAL,
                ApplicationInfo.CATEGORY_VIDEO -> Kind.DISTRACTING
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> Kind.PRODUCTIVE
                else -> Kind.NEUTRAL
            }
        } catch (e: Exception) {
            Kind.NEUTRAL
        }
    }

    fun setKind(ctx: Context, pkg: String, kind: Kind) {
        prefs(ctx).edit().putString("cat_$pkg", kind.name).apply()
    }

    fun label(ctx: Context, pkg: String): String {
        return try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    fun totals(ctx: Context, per: Map<String, Long>): Map<Kind, Long> {
        val r = HashMap<Kind, Long>()
        for ((p, m) in per) {
            val k = kindOf(ctx, p)
            r[k] = (r[k] ?: 0L) + m
        }
        return r
    }

    fun goal(ctx: Context): Long = prefs(ctx).getLong("goal", 120L)

    fun setGoal(ctx: Context, minutes: Long) {
        prefs(ctx).edit().putLong("goal", minutes.coerceAtLeast(15L)).apply()
    }

    fun fmt(m: Long): String = "${m / 60}h ${m % 60}m"

    fun reportText(ctx: Context, per: Map<String, Long>): String {
        val t = totals(ctx, per)
        val d = t[Kind.DISTRACTING] ?: 0L
        val p = t[Kind.PRODUCTIVE] ?: 0L
        val g = goal(ctx)
        val sb = StringBuilder()

        if (d == 0L && p == 0L) {
            sb.append("Nothing tracked yet. I'll keep watching.")
        } else if (d > g) {
            sb.append("You went ${fmt(d - g)} over your limit today. Tomorrow, try keeping the phone away for the first hour.")
        } else if (p >= d && p > 0L) {
            sb.append("Great day! You spent more time on productive apps than distracting ones.")
        } else {
            sb.append("You stayed within your limit. Keep it up!")
        }

        val top = per.filter { kindOf(ctx, it.key) == Kind.DISTRACTING }
            .maxByOrNull { it.value }
        if (top != null) {
            sb.append("\nBiggest time sink: ${label(ctx, top.key)} (${fmt(top.value)}).")
        }
        return sb.toString()
    }
}
