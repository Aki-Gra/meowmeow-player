package com.example.pocketfolderplayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Optional status bar cue, independent of Media3's playback controls. */
internal object PlaybackStatusIcon {
    private const val CHANNEL = "playback_status_icon"
    private const val ID = 7032
    private const val KEY_ENABLED = "show_icon"

    private fun prefs(context: Context) =
        context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)

    fun enabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun hasPermission(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun notificationsAllowed(context: Context) =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun update(context: Context, isPlaying: Boolean) {
        if (!isPlaying || !enabled(context) || !notificationsAllowed(context)) {
            clear(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Playback icon", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Status bar icon while MeowMeow Music Player is playing"
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            context, ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_playback_status)
            .setContentTitle("MeowMeow Music Player")
            .setContentText("Music is playing")
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
        try {
            manager.notify(ID, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked after the check.
        }
    }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }
}
