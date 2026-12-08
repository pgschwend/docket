package ch.rhenosys.docket.data

import androidx.room.withTransaction
import ch.rhenosys.docket.drawing.SketchRenderer
import ch.rhenosys.docket.drawing.Stroke
import ch.rhenosys.docket.drawing.StrokeCodec
import ch.rhenosys.docket.media.ImportedImage
import ch.rhenosys.docket.media.MediaStore
import ch.rhenosys.docket.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything removed by a delete, kept around so the delete can be undone. */
data class DeletedTodos(val todos: List<Todo>, val sketches: List<Sketch>)

data class DeletedNote(val note: Note, val sketches: List<Sketch>)

class Repository(
    private val db: AppDatabase,
    private val media: MediaStore,
    private val reminders: ReminderScheduler,
) {
    private val todos = db.todoDao()
    private val notes = db.noteDao()
    private val sketches = db.sketchDao()

    // ---------------------------------------------------------------- Todos

    private fun renumber(list: List<Todo>): List<Todo> =
        list.mapIndexed { i, t -> if (t.position == i) t else t.copy(position = i) }

    /** Inserts a new todo under [parentId], directly after [afterId] or at the end. */
    suspend fun addTodo(title: String, parentId: String?, afterId: String? = null, atStart: Boolean = false): Todo =
        db.withTransaction {
            val siblings = todos.children(parentId).toMutableList()
            val index = when {
                atStart -> 0
                afterId != null -> siblings.indexOfFirst { it.id == afterId }.let { if (it < 0) siblings.size else it + 1 }
                else -> siblings.size
            }
            val todo = Todo(parentId = parentId, title = title.trim())
            siblings.add(index, todo)
            todos.upsertAll(renumber(siblings))
            if (parentId != null) todos.setExpanded(parentId, true)
            todo
        }

    suspend fun updateTodo(todo: Todo) {
        val t = todo.copy(updatedAt = now())
        todos.upsert(t)
        reminders.sync(t)
    }

    /** Applies [change] to the current database state of the todo and saves it. */
    suspend fun patchTodo(id: String, change: (Todo) -> Todo) {
        val t = todos.get(id) ?: return
        val updated = change(t).copy(updatedAt = now())
        if (updated == t.copy(updatedAt = updated.updatedAt)) return
        todos.upsert(updated)
        reminders.sync(updated)
    }

    suspend fun renameTodo(id: String, title: String) {
        val t = todos.get(id) ?: return
        if (t.title == title) return
        todos.upsert(t.copy(title = title, updatedAt = now()))
    }

    suspend fun setDone(id: String, done: Boolean) {
        val t = todos.get(id) ?: return
        val updated = t.copy(done = done, completedAt = if (done) now() else null, updatedAt = now())
        todos.upsert(updated)
        reminders.sync(updated)
        if (done) reminders.cancelNotification(id)
    }

    suspend fun setExpanded(id: String, expanded: Boolean) = todos.setExpanded(id, expanded)

    suspend fun setAllExpanded(expanded: Boolean) = todos.setAllExpanded(expanded)

    private fun descendants(all: List<Todo>, id: String): Set<String> {
        val byParent = all.groupBy { it.parentId }
        val out = linkedSetOf<String>()
        val stack = ArrayDeque(listOf(id))
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            byParent[cur]?.forEach { if (out.add(it.id)) stack.add(it.id) }
        }
        return out
    }

    /**
     * Moves [id] to [newParentId]; it is placed after the sibling [afterSiblingId], or first
     * when that is null.
     */
    suspend fun moveTodo(id: String, newParentId: String?, afterSiblingId: String?) = db.withTransaction {
        val t = todos.get(id) ?: return@withTransaction
        if (newParentId == id) return@withTransaction
        if (newParentId != null && newParentId in descendants(todos.getAll(), id)) return@withTransaction

        val oldSiblings = todos.children(t.parentId).filter { it.id != id }
        todos.upsertAll(renumber(oldSiblings))

        val newSiblings = todos.children(newParentId).filter { it.id != id }.toMutableList()
        val index = afterSiblingId?.let { a -> newSiblings.indexOfFirst { it.id == a } + 1 } ?: 0
        newSiblings.add(index.coerceIn(0, newSiblings.size), t.copy(parentId = newParentId, updatedAt = now()))
        todos.upsertAll(renumber(newSiblings))
        if (newParentId != null) todos.setExpanded(newParentId, true)
    }

    /** Makes the todo a child of its previous sibling. */
    suspend fun indent(id: String) {
        val t = todos.get(id) ?: return
        val siblings = todos.children(t.parentId)
        val i = siblings.indexOfFirst { it.id == id }
        if (i <= 0) return
        val newParent = siblings[i - 1]
        val lastChild = todos.children(newParent.id).lastOrNull()
        moveTodo(id, newParent.id, lastChild?.id)
    }

    /** Moves the todo one level up, right after its current parent. */
    suspend fun outdent(id: String) {
        val t = todos.get(id) ?: return
        val parent = t.parentId?.let { todos.get(it) } ?: return
        moveTodo(id, parent.parentId, parent.id)
    }

    suspend fun moveUp(id: String) = shift(id, -1)
    suspend fun moveDown(id: String) = shift(id, +1)

    private suspend fun shift(id: String, delta: Int) = db.withTransaction {
        val t = todos.get(id) ?: return@withTransaction
        val siblings = todos.children(t.parentId).toMutableList()
        val i = siblings.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in siblings.indices) return@withTransaction
        siblings.add(j, siblings.removeAt(i))
        todos.upsertAll(renumber(siblings))
    }

    suspend fun deleteTodo(id: String): DeletedTodos = db.withTransaction {
        val all = todos.getAll()
        val ids = listOf(id) + descendants(all, id)
        val removed = all.filter { it.id in ids }
        val removedSketches = sketches.forTodos(ids)
        todos.deleteIds(ids)
        sketches.deleteIds(removedSketches.map { it.id })
        removed.forEach { reminders.cancel(it.id); reminders.cancelNotification(it.id) }
        DeletedTodos(removed, removedSketches)
    }

    suspend fun deleteCompleted(): DeletedTodos = db.withTransaction {
        val all = todos.getAll()
        val roots = all.filter { it.done }.map { it.id }
        val ids = (roots + roots.flatMap { descendants(all, it) }).toSet().toList()
        val removed = all.filter { it.id in ids }
        val removedSketches = sketches.forTodos(ids)
        todos.deleteIds(ids)
        sketches.deleteIds(removedSketches.map { it.id })
        DeletedTodos(removed, removedSketches)
    }

    suspend fun restore(deleted: DeletedTodos) {
        db.withTransaction {
            todos.upsertAll(deleted.todos)
            sketches.upsertAll(deleted.sketches)
        }
        deleted.todos.forEach { reminders.sync(it) }
    }

    /** Removes the files of a delete that was not undone. */
    fun purgeFiles(sketchList: List<Sketch>) {
        sketchList.forEach { media.delete(it.backgroundFile); media.delete(it.previewFile) }
    }

    // ---------------------------------------------------------------- Notes

    suspend fun addGroup(name: String): NoteGroup {
        val pos = (notes.getGroups().maxOfOrNull { it.position } ?: -1) + 1
        val g = NoteGroup(name = name.trim(), position = pos)
        notes.upsertGroup(g)
        return g
    }

    suspend fun renameGroup(group: NoteGroup, name: String) =
        notes.upsertGroup(group.copy(name = name.trim(), updatedAt = now()))

    suspend fun setGroupExpanded(id: String, expanded: Boolean) = notes.setGroupExpanded(id, expanded)

    suspend fun moveGroup(id: String, delta: Int) = db.withTransaction {
        val groups = notes.getGroups().toMutableList()
        val i = groups.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in groups.indices) return@withTransaction
        groups.add(j, groups.removeAt(i))
        notes.upsertGroups(groups.mapIndexed { k, g -> g.copy(position = k) })
    }

    /** Deletes a group; its notes are kept and become ungrouped. */
    suspend fun deleteGroup(id: String) = db.withTransaction {
        notes.ungroupNotes(id)
        notes.deleteGroup(id)
    }

    suspend fun addNote(groupId: String?): Note {
        val n = Note(groupId = groupId)
        notes.upsertNote(n)
        return n
    }

    suspend fun saveNote(note: Note) = notes.upsertNote(note.copy(updatedAt = now()))

    suspend fun patchNote(id: String, change: (Note) -> Note) {
        val n = notes.getNote(id) ?: return
        val updated = change(n)
        if (updated == n) return
        notes.upsertNote(updated.copy(updatedAt = now()))
    }

    /** Removes a note that has neither text nor images (e.g. created and left right away). */
    suspend fun deleteNoteIfEmpty(id: String) {
        val n = notes.getNote(id) ?: return
        if (n.title.isBlank() && n.body.isBlank() && sketches.forNote(id).isEmpty()) notes.deleteNote(id)
    }

    suspend fun moveNote(id: String, groupId: String?) {
        val n = notes.getNote(id) ?: return
        notes.upsertNote(n.copy(groupId = groupId, updatedAt = now()))
    }

    suspend fun deleteNote(id: String): DeletedNote? = db.withTransaction {
        val n = notes.getNote(id) ?: return@withTransaction null
        val s = sketches.forNote(id)
        notes.deleteNote(id)
        sketches.deleteIds(s.map { it.id })
        DeletedNote(n, s)
    }

    suspend fun restoreNote(deleted: DeletedNote) = db.withTransaction {
        notes.upsertNote(deleted.note)
        sketches.upsertAll(deleted.sketches)
    }

    // ---------------------------------------------------------------- Sketches

    private suspend fun nextSketchPosition(noteId: String?, todoId: String?): Int {
        val list = when {
            noteId != null -> sketches.forNote(noteId)
            todoId != null -> sketches.forTodos(listOf(todoId))
            else -> emptyList()
        }
        return (list.maxOfOrNull { it.position } ?: -1) + 1
    }

    suspend fun addBlankSketch(noteId: String?, todoId: String?): Sketch {
        val s = Sketch(noteId = noteId, todoId = todoId, position = nextSketchPosition(noteId, todoId))
        val withPreview = renderPreview(s, emptyList(), null)
        sketches.upsert(withPreview)
        noteId?.let { notes.touch(it, now()) }
        return withPreview
    }

    suspend fun addPhotoSketch(noteId: String?, todoId: String?, image: ImportedImage): Sketch {
        val s = Sketch(
            noteId = noteId, todoId = todoId,
            backgroundFile = image.fileName,
            width = image.width, height = image.height,
            position = nextSketchPosition(noteId, todoId),
        )
        val bg = media.decode(image.fileName)
        val withPreview = renderPreview(s, emptyList(), bg)
        bg?.recycle()
        sketches.upsert(withPreview)
        noteId?.let { notes.touch(it, now()) }
        return withPreview
    }

    suspend fun getSketch(id: String): Sketch? = sketches.get(id)

    /** Saves strokes and canvas height, re-rendering the preview image. */
    suspend fun saveSketch(original: Sketch, strokes: List<Stroke>, height: Int, background: android.graphics.Bitmap?) {
        // Work on the stored row so earlier saves (with their preview files) are taken into account.
        val sketch = sketches.get(original.id) ?: return
        val updated = sketch.copy(strokes = StrokeCodec.encode(strokes), height = height, updatedAt = now())
        val withPreview = renderPreview(updated, strokes, background)
        sketches.upsert(withPreview)
        if (sketch.previewFile != withPreview.previewFile) media.delete(sketch.previewFile)
        sketch.noteId?.let { notes.touch(it, now()) }
    }

    private suspend fun renderPreview(s: Sketch, strokes: List<Stroke>, background: android.graphics.Bitmap?): Sketch =
        withContext(Dispatchers.Default) {
            val bmp = SketchRenderer.render(s.width, s.height, background, strokes, maxWidth = 1000)
            val name = withContext(Dispatchers.IO) { media.savePng(bmp, s.id) }
            bmp.recycle()
            s.copy(previewFile = name)
        }

    /** Deletes media files that no sketch references any more (e.g. after an app kill during undo). */
    suspend fun cleanupOrphanedMedia() = withContext(Dispatchers.IO) {
        val referenced = sketches.getAll().flatMap { listOfNotNull(it.backgroundFile, it.previewFile) }.toSet()
        val cutoff = now() - 10 * 60_000L
        media.dir.listFiles()?.forEach { f ->
            if (f.name !in referenced && f.lastModified() < cutoff) f.delete()
        }
    }

    suspend fun deleteSketch(id: String) {
        val s = sketches.get(id) ?: return
        sketches.deleteIds(listOf(id))
        media.delete(s.backgroundFile)
        media.delete(s.previewFile)
    }
}
