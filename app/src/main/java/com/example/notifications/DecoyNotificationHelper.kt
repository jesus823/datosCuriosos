package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.AlarmManager
import android.content.BroadcastReceiver
import com.example.data.CuriousFactsCatalog
import com.google.firebase.auth.FirebaseAuth
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CuriousFact

object DecoyNotificationHelper {
    // Canal nuevo: Android no deja cambiar sonido ni vibración de un canal ya creado
    private const val PREFS = "alert_prefs"
    private val VIBRATION = longArrayOf(0, 400, 200, 400)
    private val OLD_CHANNELS = listOf("datodia_daily_curiosities", "datodia_alertas")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isSoundEnabled(context: Context) = prefs(context).getBoolean("sound", true)
    fun isVibrationEnabled(context: Context) = prefs(context).getBoolean("vibration", true)

    fun setSoundEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("sound", enabled).apply()
        ensureChannel(context)
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("vibration", enabled).apply()
        ensureChannel(context)
    }

    // Android no deja cambiar un canal ya creado: hay uno por cada combinación
    private fun channelId(sound: Boolean, vibration: Boolean) =
        "datodia_s${if (sound) 1 else 0}_v${if (vibration) 1 else 0}"

    private fun channelId(context: Context) =
        channelId(isSoundEnabled(context), isVibrationEnabled(context))

    const val EXTRA_FACT_ID = "extra_cover_fact_id"
    private const val NOTIFICATION_BASE_ID = 4100
    private const val REMINDER_MILLIS = 5 * 60 * 1000L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = isSoundEnabled(context)
            val vibration = isVibrationEnabled(context)
            val id = channelId(sound, vibration)
            val channel = NotificationChannel(
                id,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
                setShowBadge(true)
                enableVibration(vibration)
                if (vibration) vibrationPattern = VIBRATION
                if (sound) {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .build()
                    )
                } else {
                    setSound(null, null)
                }
            }
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val others = listOf(true, false).flatMap { s -> listOf(true, false).map { v -> channelId(s, v) } }
            (OLD_CHANNELS + others).filter { it != id }.forEach { manager.deleteNotificationChannel(it) }
            manager.createNotificationChannel(channel)
        }
    }

    private fun reminderIntent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, UnreadReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // Programa el siguiente aviso si no hay uno en espera
    fun scheduleReminder(context: Context) {
        val now = System.currentTimeMillis()
        if (prefs(context).getLong("next_reminder", 0L) > now) return
        val at = now + REMINDER_MILLIS
        prefs(context).edit().putLong("next_reminder", at).apply()
        context.getSystemService(AlarmManager::class.java)
            ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, reminderIntent(context))
    }

    // Mensaje leído: se cancela el recordatorio y se quita el aviso (y el punto)
    fun cancelReminder(context: Context) {
        prefs(context).edit().remove("next_reminder").apply()
        context.getSystemService(AlarmManager::class.java)?.cancel(reminderIntent(context))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_BASE_ID)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showCuriousFactNotification(context: Context, fact: CuriousFact) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_FACT_ID, fact.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            fact.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // La app y el cartero pueden avisar casi a la vez: que suene una sola vez
        val now = System.currentTimeMillis()
        val justAlerted = now - prefs(context).getLong("last_alert", 0L) < 15_000L
        prefs(context).edit().putLong("last_alert", now).apply()

        val notification = NotificationCompat.Builder(context, channelId(context))
            .setOnlyAlertOnce(justAlerted)
            .setSmallIcon(R.drawable.ic_stat_curiosity)
            .setContentTitle("Recibiste un dato curioso · ${fact.category}")
            .setContentText(fact.title)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${fact.title}\n${fact.summary}")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(if (isSoundEnabled(context)) NotificationCompat.DEFAULT_SOUND else 0)
            .setVibrate(if (isVibrationEnabled(context)) VIBRATION else longArrayOf(0))
            .setNumber(1)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val id = NOTIFICATION_BASE_ID
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and post
        }
    }
}

class UnreadReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val pending = context.getSharedPreferences("pending_reads_$uid", Context.MODE_PRIVATE)
        if (pending.all.isEmpty()) return
        DecoyNotificationHelper.showCuriousFactNotification(context, CuriousFactsCatalog.randomFact())
        DecoyNotificationHelper.scheduleReminder(context)
    }
}
