package app.mascota.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Notifications, only if they were asked for: a few a day at most, and never while the pet sleeps. */
object Reminders {
    private const val CHANNEL = "avisos"
    private const val GAP = 4 * Pet.HOUR

    fun check(context: Context) {
        val home = Home.get(context)
        if (!home.reminders) return
        val now = System.currentTimeMillis()
        val pet = home.pet(now) ?: return
        if (pet.asleep || pet.wish == null || Pet.dayTime(now) == DayTime.NIGHT || now - home.lastReminder in 0 until GAP) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Tu mascota te necesita", NotificationManager.IMPORTANCE_DEFAULT))
        if (!manager.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(1, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_aviso).setColor(Art.shell(pet.species))
            .setContentTitle(pet.status).setContentText("Tocá para darle una mano").setContentIntent(open).setAutoCancel(true).build())
        home.lastReminder = now
    }

    fun clear(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(1)
}
