package ch.rhenosys.docket.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import ch.rhenosys.docket.R
import ch.rhenosys.docket.data.Todo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Access to string resources outside of composables (notifications, sharing, formatting).
 * Initialized in [ch.rhenosys.docket.DocketApp.onCreate].
 */
object Res {
    lateinit var context: Context

    fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
}

private fun pattern(skeleton: String): SimpleDateFormat {
    val locale = Locale.getDefault()
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

private fun sameDay(a: Calendar, b: Calendar) =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

/** "Today", "Tomorrow", "Yesterday" or a short localized date with weekday. */
fun formatDay(millis: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -1) }
    return when {
        sameDay(c, today) -> Res.str(R.string.today)
        sameDay(c, tomorrow) -> Res.str(R.string.tomorrow)
        sameDay(c, yesterday) -> Res.str(R.string.yesterday)
        c.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> pattern("EEEdMMM").format(c.time)
        else -> pattern("EEEdMMMyyyy").format(c.time)
    }
}

/** Time of day in the user's 12/24 hour preference. */
fun formatTime(millis: Long): String =
    (if (DateFormat.is24HourFormat(Res.context)) pattern("Hmm") else pattern("hmma")).format(millis)

fun formatDue(todo: Todo): String? {
    val due = todo.dueAt ?: return null
    return if (todo.dueHasTime) "${formatDay(due)} ${formatTime(due)}" else formatDay(due)
}

fun formatDateTime(millis: Long): String = "${formatDay(millis)} ${formatTime(millis)}"

/** Short timestamp for lists: the time for today, otherwise the date. */
fun formatShort(millis: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    return when {
        sameDay(c, today) -> formatTime(millis)
        c.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> pattern("dMMM").format(c.time)
        else -> pattern("dMMyyyy").format(c.time)
    }
}

data class ReminderOption(val minutes: Int?, @StringRes val label: Int)

val ReminderOptions = listOf(
    ReminderOption(null, R.string.reminder_none),
    ReminderOption(0, R.string.reminder_at_time),
    ReminderOption(5, R.string.reminder_5m),
    ReminderOption(15, R.string.reminder_15m),
    ReminderOption(30, R.string.reminder_30m),
    ReminderOption(60, R.string.reminder_1h),
    ReminderOption(120, R.string.reminder_2h),
    ReminderOption(24 * 60, R.string.reminder_1d),
    ReminderOption(2 * 24 * 60, R.string.reminder_2d),
    ReminderOption(7 * 24 * 60, R.string.reminder_1w),
)

fun reminderLabel(minutes: Int?): String =
    ReminderOptions.firstOrNull { it.minutes == minutes }?.let { Res.str(it.label) }
        ?: Res.str(R.string.reminder_minutes, minutes ?: 0)
