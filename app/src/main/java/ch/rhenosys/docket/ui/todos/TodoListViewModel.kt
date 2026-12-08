package ch.rhenosys.docket.ui.todos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.rhenosys.docket.Graph
import ch.rhenosys.docket.data.DeletedTodos
import ch.rhenosys.docket.data.Settings
import ch.rhenosys.docket.data.Todo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One visible line of the flattened todo tree. */
data class TodoRow(
    val todo: Todo,
    val depth: Int,
    /** Visible children exist (with the current completed filter). */
    val hasChildren: Boolean,
    val childCount: Int,
    val doneChildCount: Int,
    val attachmentCount: Int,
)

/** Entry of the "move to" picker. */
data class TodoChoice(val todo: Todo, val depth: Int)

/** Flattens the tree depth-first, honoring collapsed items and the completed filter. */
fun flattenTodos(
    todos: List<Todo>,
    attachments: Map<String, Int>,
    showCompleted: Boolean,
): List<TodoRow> {
    val ids = todos.mapTo(HashSet()) { it.id }
    val byParent = todos.groupBy { t -> t.parentId?.takeIf { it in ids } }
        .mapValues { (_, list) -> list.sortedBy { it.position } }
    val out = ArrayList<TodoRow>(todos.size)
    fun visit(parent: String?, depth: Int) {
        byParent[parent]?.forEach { t ->
            if (!showCompleted && t.done) return@forEach
            val children = byParent[t.id].orEmpty()
            val visibleChildren = if (showCompleted) children else children.filter { !it.done }
            out += TodoRow(
                todo = t,
                depth = depth,
                hasChildren = visibleChildren.isNotEmpty(),
                childCount = children.size,
                doneChildCount = children.count { it.done },
                attachmentCount = attachments[t.id] ?: 0,
            )
            if (t.expanded) visit(t.id, depth + 1)
        }
    }
    visit(null, 0)
    return out
}

class TodoListViewModel(private val graph: Graph) : ViewModel() {
    private val repo = graph.repo

    val settings: StateFlow<Settings> = graph.settings.settings

    /** null until the first database emission, so no empty state flickers at startup. */
    val rows: StateFlow<List<TodoRow>?> = combine(
        graph.db.todoDao().observeAll(),
        graph.db.sketchDao().observeAll(),
        graph.settings.settings,
    ) { todos, sketches, s ->
        val attachments = sketches.mapNotNull { it.todoId }.groupingBy { it }.eachCount()
        flattenTodos(todos, attachments, s.showCompleted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** All todos as an indented list, for the "move to" dialog. */
    val allChoices: StateFlow<List<TodoChoice>> = graph.db.todoDao().observeAll().map { todos ->
        flattenTodos(todos.map { it.copy(expanded = true) }, emptyMap(), true).map { TodoChoice(it.todo, it.depth) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleShowCompleted() = graph.settings.update { it.copy(showCompleted = !it.showCompleted) }

    suspend fun addRoot(title: String): Todo = repo.addTodo(title, parentId = null)

    suspend fun addSibling(after: Todo): Todo = repo.addTodo("", after.parentId, afterId = after.id)

    suspend fun addChild(parent: Todo): Todo = repo.addTodo("", parent.id)

    /** Ends inline editing. A new item that is left empty (and has no children) is removed again. */
    suspend fun finishEdit(id: String, text: String, hasChildren: Boolean) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            val t = graph.db.todoDao().get(id) ?: return
            if (t.title.isBlank() && !hasChildren && t.details.isBlank()) repo.deleteTodo(id)
            return
        }
        repo.renameTodo(id, trimmed)
    }

    fun setDone(id: String, done: Boolean) = viewModelScope.launch { repo.setDone(id, done) }
    fun setExpanded(id: String, expanded: Boolean) = viewModelScope.launch { repo.setExpanded(id, expanded) }
    fun setAllExpanded(expanded: Boolean) = viewModelScope.launch { repo.setAllExpanded(expanded) }

    suspend fun indent(id: String) = repo.indent(id)
    suspend fun outdent(id: String) = repo.outdent(id)
    suspend fun moveUp(id: String) = repo.moveUp(id)
    suspend fun moveDown(id: String) = repo.moveDown(id)
    fun move(id: String, parentId: String?, afterId: String?) = viewModelScope.launch { repo.moveTodo(id, parentId, afterId) }

    /** Moves [id] to the end of [parentId]'s children. */
    fun moveInto(id: String, parentId: String?) = viewModelScope.launch {
        val last = graph.db.todoDao().children(parentId).lastOrNull { it.id != id }
        repo.moveTodo(id, parentId, last?.id)
    }

    suspend fun delete(id: String): DeletedTodos = repo.deleteTodo(id)
    suspend fun deleteCompleted(): DeletedTodos = repo.deleteCompleted()
    fun restore(deleted: DeletedTodos) = viewModelScope.launch { repo.restore(deleted) }
    fun purge(deleted: DeletedTodos) = repo.purgeFiles(deleted.sketches)
}
