package ch.rhenosys.docket.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Calendar
import java.util.UUID

/** Random UUIDs keep ids unique across devices, which makes a later server sync simple. */
fun newId(): String = UUID.randomUUID().toString()

fun now(): Long = System.currentTimeMillis()

/**
 * A todo item. Items form a tree via [parentId]; [position] orders siblings.
 */
@Entity(tableName = "todos", indices = [Index("parentId")])
data class Todo(
    @PrimaryKey val id: String = newId(),
    val parentId: String? = null,
    val title: String = "",
    val details: String = "",
    val done: Boolean = false,
    val position: Int = 0,
    val expanded: Boolean = true,
    /** Due moment in epoch millis. Without [dueHasTime] it is local midnight of the due day. */
    val dueAt: Long? = null,
    val dueHasTime: Boolean = false,
    /** Minutes before the due moment at which a reminder fires; null = no reminder. */
    val reminderMinutes: Int? = null,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
    val completedAt: Long? = null,
) {
    /** The moment reminders are measured from. All-day items count from 09:00. */
    fun dueReference(): Long? = dueAt?.let {
        if (dueHasTime) it else it + ALL_DAY_REFERENCE_HOUR * 60L * 60L * 1000L
    }

    fun reminderAt(): Long? {
        val ref = dueReference() ?: return null
        val minutes = reminderMinutes ?: return null
        return ref - minutes * 60_000L
    }

    fun isOverdue(at: Long = now()): Boolean {
        if (done || dueAt == null) return false
        return if (dueHasTime) dueAt < at else endOfDay(dueAt) < at
    }

    companion object {
        const val ALL_DAY_REFERENCE_HOUR = 9
    }
}

fun endOfDay(dayStart: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = dayStart; add(Calendar.DAY_OF_MONTH, 1) }
    return c.timeInMillis - 1
}

@Entity(tableName = "note_groups")
data class NoteGroup(
    @PrimaryKey val id: String = newId(),
    val name: String = "",
    val position: Int = 0,
    val expanded: Boolean = true,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
)

@Entity(tableName = "notes", indices = [Index("groupId")])
data class Note(
    @PrimaryKey val id: String = newId(),
    val groupId: String? = null,
    val title: String = "",
    val body: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
)

/**
 * A drawing surface, optionally on top of a photo. Attached either to a note or to a todo.
 * A plain photo attachment is simply a sketch without strokes.
 */
@Entity(tableName = "sketches", indices = [Index("noteId"), Index("todoId")])
data class Sketch(
    @PrimaryKey val id: String = newId(),
    val noteId: String? = null,
    val todoId: String? = null,
    /** File name (inside the media directory) of the background photo, if any. */
    val backgroundFile: String? = null,
    /** Strokes encoded as JSON, see [ch.rhenosys.docket.drawing.StrokeCodec]. */
    val strokes: String = "",
    /** Canvas size in canvas units (= pixels of the rendered image). */
    val width: Int = DEFAULT_WIDTH,
    val height: Int = DEFAULT_HEIGHT,
    /** Rendered PNG preview (inside the media directory). */
    val previewFile: String? = null,
    val position: Int = 0,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
) {
    companion object {
        const val DEFAULT_WIDTH = 1200
        const val DEFAULT_HEIGHT = 1600
    }
}
