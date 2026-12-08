package ch.rhenosys.docket.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos ORDER BY position")
    fun observeAll(): Flow<List<Todo>>

    @Query("SELECT * FROM todos ORDER BY position")
    suspend fun getAll(): List<Todo>

    @Query("SELECT * FROM todos WHERE id = :id")
    suspend fun get(id: String): Todo?

    @Query("SELECT * FROM todos WHERE id = :id")
    fun observe(id: String): Flow<Todo?>

    @Query("SELECT * FROM todos WHERE parentId IS :parentId ORDER BY position")
    suspend fun children(parentId: String?): List<Todo>

    @Upsert
    suspend fun upsert(todo: Todo)

    @Upsert
    suspend fun upsertAll(todos: List<Todo>)

    @Query("DELETE FROM todos WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<String>)

    @Query("UPDATE todos SET expanded = :expanded WHERE id = :id")
    suspend fun setExpanded(id: String, expanded: Boolean)

    @Query("UPDATE todos SET expanded = :expanded")
    suspend fun setAllExpanded(expanded: Boolean)

    @Query("SELECT * FROM todos WHERE done = 0 AND dueAt IS NOT NULL AND reminderMinutes IS NOT NULL")
    suspend fun withReminders(): List<Todo>

    @Query("DELETE FROM todos")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM note_groups ORDER BY position")
    fun observeGroups(): Flow<List<NoteGroup>>

    @Query("SELECT * FROM note_groups ORDER BY position")
    suspend fun getGroups(): List<NoteGroup>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeNotes(): Flow<List<Note>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    suspend fun getNotes(): List<Note>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getNote(id: String): Note?

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeNote(id: String): Flow<Note?>

    @Upsert
    suspend fun upsertGroup(group: NoteGroup)

    @Upsert
    suspend fun upsertGroups(groups: List<NoteGroup>)

    @Upsert
    suspend fun upsertNote(note: Note)

    @Upsert
    suspend fun upsertNotes(notes: List<Note>)

    @Query("DELETE FROM note_groups WHERE id = :id")
    suspend fun deleteGroup(id: String)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("UPDATE notes SET groupId = NULL WHERE groupId = :groupId")
    suspend fun ungroupNotes(groupId: String)

    @Query("UPDATE notes SET updatedAt = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    @Query("UPDATE note_groups SET expanded = :expanded WHERE id = :id")
    suspend fun setGroupExpanded(id: String, expanded: Boolean)

    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes()

    @Query("DELETE FROM note_groups")
    suspend fun deleteAllGroups()
}

@Dao
interface SketchDao {
    @Query("SELECT * FROM sketches ORDER BY position, createdAt")
    fun observeAll(): Flow<List<Sketch>>

    @Query("SELECT * FROM sketches ORDER BY position, createdAt")
    suspend fun getAll(): List<Sketch>

    @Query("SELECT * FROM sketches WHERE noteId = :noteId ORDER BY position, createdAt")
    fun observeForNote(noteId: String): Flow<List<Sketch>>

    @Query("SELECT * FROM sketches WHERE noteId = :noteId ORDER BY position, createdAt")
    suspend fun forNote(noteId: String): List<Sketch>

    @Query("SELECT * FROM sketches WHERE todoId = :todoId ORDER BY position, createdAt")
    fun observeForTodo(todoId: String): Flow<List<Sketch>>

    @Query("SELECT * FROM sketches WHERE todoId IN (:todoIds)")
    suspend fun forTodos(todoIds: List<String>): List<Sketch>

    @Query("SELECT * FROM sketches WHERE id = :id")
    suspend fun get(id: String): Sketch?

    @Upsert
    suspend fun upsert(sketch: Sketch)

    @Upsert
    suspend fun upsertAll(sketches: List<Sketch>)

    @Query("DELETE FROM sketches WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<String>)

    @Query("DELETE FROM sketches")
    suspend fun deleteAll()
}
