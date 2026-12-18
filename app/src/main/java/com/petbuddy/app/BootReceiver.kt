package com.petbuddy.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && Blocker.blocked(ctx).isNotEmpty()) {
            ctx.startForegroundService(Intent(ctx, BlockService::class.java))
        }
    }
}