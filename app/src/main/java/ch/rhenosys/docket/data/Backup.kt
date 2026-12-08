package ch.rhenosys.docket.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import ch.rhenosys.docket.R
import ch.rhenosys.docket.media.MediaStore
import ch.rhenosys.docket.ui.common.Res
import ch.rhenosys.docket.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports all data (database rows as JSON plus media files) into a ZIP file and restores it.
 * The JSON format is also a good starting point for a later server sync.
 */
class Backup(
    private val context: Context,
    private val db: AppDatabase,
    private val media: MediaStore,
    private val reminders: ReminderScheduler,
) {
    data class Stats(val todos: Int, val notes: Int, val sketches: Int)

    suspend fun export(target: Uri): Stats = withContext(Dispatchers.IO) {
        val todos = db.todoDao().getAll()
        val groups = db.noteDao().getGroups()
        val notes = db.noteDao().getNotes()
        val sketches = db.sketchDao().getAll()
        val json = JSONObject()
            .put("format", "docket-backup")
            .put("version", 1)
            .put("exportedAt", now())
            .put("todos", JSONArray(todos.map { it.toJson() }))
            .put("noteGroups", JSONArray(groups.map { it.toJson() }))
            .put("notes", JSONArray(notes.map { it.toJson() }))
            .put("sketches", JSONArray(sketches.map { it.toJson() }))

        val referenced = sketches.flatMap { listOfNotNull(it.backgroundFile, it.previewFile) }.toSet()
        context.contentResolver.openOutputStream(target)?.use { os ->
            ZipOutputStream(os.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(json.toString(1).toByteArray())
                zip.closeEntry()
                referenced.forEach { name ->
                    val f = media.file(name)
                    if (f.exists()) {
                        zip.putNextEntry(ZipEntry("media/$name"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        } ?: error(Res.str(R.string.err_write))
        Stats(todos.size, notes.size, sketches.size)
    }

    /** Replaces all current data with the contents of the backup at [source]. */
    suspend fun import(source: Uri): Stats = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        var data: JSONObject? = null
        context.contentResolver.openInputStream(source)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    when {
                        name == "data.json" -> data = JSONObject(zip.readBytes().decodeToString())
                        name.startsWith("media/") && !entry.isDirectory -> {
                            val fileName = File(name).name
                            // Only accept plain file names to avoid path traversal.
                            if (fileName.isNotBlank() && !fileName.contains("..")) {
                                File(staging, fileName).outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                }
            }
        } ?: error(Res.str(R.string.err_read))
        val json = data ?: error(Res.str(R.string.err_invalid_backup))
        if (json.optString("format") != "docket-backup") error(Res.str(R.string.err_invalid_backup))

        val todos = json.getJSONArray("todos").objects().map { it.toTodo() }
        val groups = json.getJSONArray("noteGroups").objects().map { it.toGroup() }
        val notes = json.getJSONArray("notes").objects().map { it.toNote() }
        val sketches = json.getJSONArray("sketches").objects().map { it.toSketch() }

        db.todoDao().getAll().forEach { reminders.cancel(it.id) }
        db.withTransaction {
            db.todoDao().deleteAll()
            db.sketchDao().deleteAll()
            db.noteDao().deleteAllNotes()
            db.noteDao().deleteAllGroups()
            db.todoDao().upsertAll(todos)
            db.noteDao().upsertGroups(groups)
            db.noteDao().upsertNotes(notes)
            db.sketchDao().upsertAll(sketches)
        }
        media.dir.listFiles()?.forEach { it.delete() }
        staging.listFiles()?.forEach { it.copyTo(media.file(it.name), overwrite = true) }
        staging.deleteRecursively()
        todos.forEach { reminders.sync(it) }
        Stats(todos.size, notes.size, sketches.size)
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key) || !has(key)) null else getString(key)
private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key) || !has(key)) null else getLong(key)
private fun JSONObject.optIntOrNull(key: String): Int? = if (isNull(key) || !has(key)) null else getInt(key)

private fun Todo.toJson() = JSONObject()
    .put("id", id).put("parentId", parentId ?: JSONObject.NULL).put("title", title).put("details", details)
    .put("done", done).put("position", position).put("expanded", expanded)
    .put("dueAt", dueAt ?: JSONObject.NULL).put("dueHasTime", dueHasTime)
    .put("reminderMinutes", reminderMinutes ?: JSONObject.NULL)
    .put("createdAt", createdAt).put("updatedAt", updatedAt).put("completedAt", completedAt ?: JSONObject.NULL)

private fun JSONObject.toTodo() = Todo(
    id = getString("id"), parentId = optStringOrNull("parentId"), title = optString("title"),
    details = optString("details"), done = optBoolean("done"), position = optInt("position"),
    expanded = optBoolean("expanded", true), dueAt = optLongOrNull("dueAt"), dueHasTime = optBoolean("dueHasTime"),
    reminderMinutes = optIntOrNull("reminderMinutes"), createdAt = optLong("createdAt"),
    updatedAt = optLong("updatedAt"), completedAt = optLongOrNull("completedAt"),
)

private fun NoteGroup.toJson() = JSONObject()
    .put("id", id).put("name", name).put("position", position).put("expanded", expanded)
    .put("createdAt", createdAt).put("updatedAt", updatedAt)

private fun JSONObject.toGroup() = NoteGroup(
    id = getString("id"), name = optString("name"), position = optInt("position"),
    expanded = optBoolean("expanded", true), createdAt = optLong("createdAt"), updatedAt = optLong("updatedAt"),
)

private fun Note.toJson() = JSONObject()
    .put("id", id).put("groupId", groupId ?: JSONObject.NULL).put("title", title).put("body", body)
    .put("createdAt", createdAt).put("updatedAt", updatedAt)

private fun JSONObject.toNote() = Note(
    id = getString("id"), groupId = optStringOrNull("groupId"), title = optString("title"),
    body = optString("body"), createdAt = optLong("createdAt"), updatedAt = optLong("updatedAt"),
)

private fun Sketch.toJson() = JSONObject()
    .put("id", id).put("noteId", noteId ?: JSONObject.NULL).put("todoId", todoId ?: JSONObject.NULL)
    .put("backgroundFile", backgroundFile ?: JSONObject.NULL).put("strokes", strokes)
    .put("width", width).put("height", height).put("previewFile", previewFile ?: JSONObject.NULL)
    .put("position", position).put("createdAt", createdAt).put("updatedAt", updatedAt)

private fun JSONObject.toSketch() = Sketch(
    id = getString("id"), noteId = optStringOrNull("noteId"), todoId = optStringOrNull("todoId"),
    backgroundFile = optStringOrNull("backgroundFile"), strokes = optString("strokes"),
    width = optInt("width", Sketch.DEFAULT_WIDTH), height = optInt("height", Sketch.DEFAULT_HEIGHT),
    previewFile = optStringOrNull("previewFile"), position = optInt("position"),
    createdAt = optLong("createdAt"), updatedAt = optLong("updatedAt"),
)
