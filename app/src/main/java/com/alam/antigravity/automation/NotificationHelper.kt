package com.alam.antigravity.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.alam.antigravity.ui.MainActivity

/**
 * Lightweight zero-dependency notification helper for background automations
 * and agent run completion alerts.
 */
object NotificationHelper {
    private const val CHANNEL_ID = "antigravity_agent_updates"
    private const val CHANNEL_NAME = "Agent & Automations"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when background automations or long agent tasks finish."
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postCompletion(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        playSound: Boolean
    ) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }
        builder
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(title.take(64))
            .setContentText(body.take(160))
            .setStyle(android.app.Notification.BigTextStyle().bigText(body.take(400)))
            .setAutoCancel(true)
            .setContentIntent(pi)

        if (!playSound && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setSound(null)
        }
        runCatching { nm.notify(notificationId, builder.build()) }
    }
}
