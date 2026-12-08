package ch.rhenosys.docket.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ch.rhenosys.docket.DocketApp
import ch.rhenosys.docket.MainActivity
import ch.rhenosys.docket.R
import ch.rhenosys.docket.data.Todo
import ch.rhenosys.docket.ui.common.Res
import ch.rhenosys.docket.ui.common.formatDue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

const val CHANNEL_REMINDERS = "reminders"
const val EXTRA_TODO_ID = "todoId"
private const val ACTION_FIRE = "ch.rhenosys.docket.REMINDER"
private const val ACTION_DONE = "ch.rhenosys.docket.REMINDER_DONE"
private const val ACTION_SNOOZE = "ch.rhenosys.docket.REMINDER_SNOOZE"

/** Schedules todo reminders with the AlarmManager. */
class ReminderScheduler(private val context: Context) {

    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun createChannel() {
        val channel = NotificationChannel(CHANNEL_REMINDERS, Res.str(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
            description = Res.str(R.string.channel_reminders_desc)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    private fun pending(todoId: String, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_TODO_ID, todoId)
        return PendingIntent.getBroadcast(context, todoId.hashCode(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Schedules or cancels the reminder of [todo] according to its current state. */
    fun sync(todo: Todo) {
        val at = todo.reminderAt()
        if (todo.done || at == null || at <= System.currentTimeMillis()) {
            cancel(todo.id)
            return
        }
        setAlarm(todo.id, at)
    }

    fun snooze(todoId: String, minutes: Int) = setAlarm(todoId, System.currentTimeMillis() + minutes * 60_000L)

    private fun setAlarm(todoId: String, at: Long) {
        val pi = pending(todoId) ?: return
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(todoId: String) {
        pending(todoId, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
    }

    fun cancelNotification(todoId: String) {
        NotificationManagerCompat.from(context).cancel(todoId.hashCode())
    }

    fun show(todo: Todo) {
        if (!canPostNotifications()) return
        val open = PendingIntent.getActivity(
            context, todo.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_TODO_ID, todo.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(action: String, code: Int) = PendingIntent.getBroadcast(
            context, todo.id.hashCode() + code,
            Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_TODO_ID, todo.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val due = formatDue(todo)
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(todo.title.ifBlank { Res.str(R.string.todo_fallback) })
            .setContentText(due?.let { Res.str(R.string.notif_due, it) } ?: Res.str(R.string.notif_reminder))
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                listOfNotNull(due?.let { Res.str(R.string.notif_due, it) }, todo.details.takeIf { it.isNotBlank() }).joinToString("\n")
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, Res.str(R.string.notif_done), action(ACTION_DONE, 1))
            .addAction(0, Res.str(R.string.notif_snooze), action(ACTION_SNOOZE, 2))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(todo.id.hashCode(), n)
        } catch (_: SecurityException) {
            // Permission was revoked in the meantime.
        }
    }

    suspend fun rescheduleAll() {
        val graph = (context.applicationContext as DocketApp).graph
        graph.db.todoDao().withReminders().forEach { sync(it) }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_TODO_ID) ?: return
        val graph = (context.applicationContext as DocketApp).graph
        val result = goAsync()
        receiverScope.launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> graph.db.todoDao().get(id)?.takeIf { !it.done }?.let { graph.reminders.show(it) }
                    ACTION_DONE -> {
                        graph.repo.setDone(id, true)
                        graph.reminders.cancelNotification(id)
                    }
                    ACTION_SNOOZE -> {
                        graph.reminders.snooze(id, 60)
                        graph.reminders.cancelNotification(id)
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = (context.applicationContext as DocketApp).graph
        val result = goAsync()
        receiverScope.launch {
            try {
                graph.reminders.rescheduleAll()
            } finally {
                result.finish()
            }
        }
    }
}
