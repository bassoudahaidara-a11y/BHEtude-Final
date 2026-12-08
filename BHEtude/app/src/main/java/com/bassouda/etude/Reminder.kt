package com.bassouda.etude

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Rappel quotidien de révision : une notification avec tes cartes à revoir et ta série de jours. */
object Reminder {
    private const val CHANNEL = "bh_rappels"

    private fun prefs(c: Context) = c.getSharedPreferences("bh", Context.MODE_PRIVATE)
    fun enabled(c: Context): Boolean = prefs(c).getBoolean("rem_on", false)
    fun hour(c: Context): Int = prefs(c).getInt("rem_h", 18)
    fun minute(c: Context): Int = prefs(c).getInt("rem_m", 0)

    private fun pending(c: Context): PendingIntent =
        PendingIntent.getBroadcast(c, 77, Intent(c, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun cancel(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c))
    }

    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(c))
        if (!enabled(c)) return
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, hour(c))
        cal.set(Calendar.MINUTE, minute(c))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis() + 30000L) cal.add(Calendar.DAY_OF_YEAR, 1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pending(c))
    }

    fun show(c: Context) {
        Store.init(c)
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Rappels de révision", NotificationManager.IMPORTANCE_DEFAULT))
        val due = Store.dueCount()
        val streak = Store.streakNow()
        val text = if (due > 0) "🗂 " + due + " carte(s) t'attendent" + (if (streak > 0) " · 🔥 série de " + streak + " jour(s)" else "")
        else if (streak > 0) "🔥 Garde ta série de " + streak + " jour(s) : 10 minutes suffisent !"
        else "10 minutes aujourd'hui valent mieux qu'une heure une fois par semaine."
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("📚 C'est l'heure de réviser !")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
        val launch = c.packageManager.getLaunchIntentForPackage(c.packageName)
        if (launch != null) b.setContentIntent(PendingIntent.getActivity(c, 78, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        nm.notify(7, b.build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try { Reminder.show(c) } catch (e: Exception) { }
        Reminder.schedule(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Reminder.schedule(c) }
}
