package ch.rhenosys.docket.ui.todos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.rhenosys.docket.R
import ch.rhenosys.docket.data.DeletedTodos
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.ui.common.detectLongPressDrag
import ch.rhenosys.docket.ui.common.formatDue
import ch.rhenosys.docket.ui.theme.OverdueDark
import ch.rhenosys.docket.ui.theme.OverdueLight
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val IndentStep = 22.dp

/** State of an ongoing drag & drop move. */
@Stable
private class DragState {
    var draggingId by mutableStateOf<String?>(null)
    var draggedDepth = 0
    var draggedTitle = ""
    /** Pointer position in list viewport coordinates. */
    var pointerY by mutableFloatStateOf(0f)
    var dx by mutableFloatStateOf(0f)
    var grabOffset = 0f
    var startY = 0f
    var moved by mutableStateOf(false)
    /** Insert slot in the list of rows without the dragged one; -1 = none. */
    var slot by mutableIntStateOf(-1)
    var targetDepth by mutableIntStateOf(0)

    fun reset() {
        draggingId = null; slot = -1; dx = 0f; moved = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoListScreen(
    onOpenTodo: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val vm: TodoListViewModel = viewModel { TodoListViewModel(context.graph) }
    val rowsOrNull by vm.rows.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val allChoices by vm.allChoices.collectAsStateWithLifecycle()
    val rows = rowsOrNull.orEmpty()

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val indentPx = with(density) { IndentStep.toPx() }

    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editValue by remember { mutableStateOf(TextFieldValue()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var moveDialogFor by remember { mutableStateOf<String?>(null) }
    var confirmDeleteCompleted by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    val drag = remember { DragState() }

    // While dragging, the descendants of the dragged item travel with it and are hidden.
    val displayRows = remember(rows, drag.draggingId) {
        val id = drag.draggingId ?: return@remember rows
        val i = rows.indexOfFirst { it.todo.id == id }
        if (i < 0) return@remember rows
        val d = rows[i].depth
        var end = i + 1
        while (end < rows.size && rows[end].depth > d) end++
        rows.subList(0, i + 1) + rows.subList(end, rows.size)
    }
    val currentRows by rememberUpdatedState(displayRows)

    fun showUndo(message: String, deleted: DeletedTodos) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, context.getString(R.string.action_undo), duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) vm.restore(deleted) else vm.purge(deleted)
        }
    }

    suspend fun commitEdit() {
        val id = editingId ?: return
        val hasChildren = rows.firstOrNull { it.todo.id == id }?.let { it.childCount > 0 } ?: false
        vm.finishEdit(id, editValue.text, hasChildren)
    }

    fun startEdit(row: TodoRow) {
        scope.launch {
            if (editingId != null && editingId != row.todo.id) commitEdit()
            editValue = TextFieldValue(row.todo.title, TextRange(row.todo.title.length))
            editingId = row.todo.id
        }
    }

    fun stopEdit() {
        scope.launch {
            commitEdit()
            editingId = null
            focusManager.clearFocus()
        }
    }

    /** Enter in the inline editor: save and continue with a new sibling below. */
    fun onEnter() {
        val id = editingId ?: return
        val row = rows.firstOrNull { it.todo.id == id } ?: return
        if (editValue.text.isBlank()) {
            stopEdit(); return
        }
        scope.launch {
            commitEdit()
            val created = vm.addSibling(row.todo)
            editValue = TextFieldValue("")
            editingId = created.id
        }
    }

    fun withCommitted(block: suspend (String) -> Unit) {
        val id = editingId ?: return
        scope.launch {
            commitEdit()
            block(id)
        }
    }

    fun deleteWithUndo(id: String) {
        val title = rows.firstOrNull { it.todo.id == id }?.todo?.title.orEmpty()
        scope.launch {
            if (editingId == id) {
                editingId = null
                focusManager.clearFocus()
            }
            val deleted = vm.delete(id)
            val sub = deleted.todos.size - 1
            val name = title.ifBlank { context.getString(R.string.todo_fallback) }
            val message = when {
                sub == 1 -> context.getString(R.string.deleted_item_one, name)
                sub > 1 -> context.getString(R.string.deleted_item_many, name, sub)
                else -> context.getString(R.string.deleted_item, name)
            }
            showUndo(message, deleted)
        }
    }

    /** Recomputes the drop slot and depth from the pointer position. */
    fun updateDropTarget() {
        val id = drag.draggingId ?: return
        val list = currentRows
        val di = list.indexOfFirst { it.todo.id == id }
        if (di < 0) return
        val others = list.filterIndexed { i, _ -> i != di }
        val infos = listState.layoutInfo.visibleItemsInfo.filter { it.index < list.size }
        val first = infos.firstOrNull()?.index ?: 0
        var slot = first - if (di in 0 until first) 1 else 0
        infos.forEach { if (it.index != di && it.offset + it.size / 2f < drag.pointerY) slot++ }
        slot = slot.coerceIn(0, others.size)
        val prev = others.getOrNull(slot - 1)
        val next = others.getOrNull(slot)
        val maxDepth = prev?.let { it.depth + 1 } ?: 0
        val minDepth = minOf(next?.depth ?: 0, maxDepth)
        val wanted = drag.draggedDepth + (drag.dx / indentPx).roundToInt()
        drag.slot = slot
        drag.targetDepth = wanted.coerceIn(minDepth, maxDepth)
    }

    fun finishDrag() {
        val id = drag.draggingId ?: return
        if (!drag.moved) {
            menuFor = id
        } else if (drag.slot >= 0) {
            val list = currentRows
            val others = list.filter { it.todo.id != id }
            val depth = drag.targetDepth
            var parent: String? = null
            if (depth > 0) {
                for (k in drag.slot - 1 downTo 0) {
                    if (others[k].depth == depth - 1) { parent = others[k].todo.id; break }
                }
            }
            var after: String? = null
            for (k in drag.slot - 1 downTo 0) {
                val r = others[k]
                if (r.depth == depth) { after = r.todo.id; break }
                if (r.depth < depth) break
            }
            vm.move(id, parent, after)
        }
        drag.reset()
    }

    // Auto-scroll while dragging near the top or bottom edge.
    LaunchedEffect(drag.draggingId) {
        if (drag.draggingId == null) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        while (drag.draggingId != null) {
            withFrameNanos { }
            val h = listState.layoutInfo.viewportSize.height.toFloat()
            val y = drag.pointerY
            val speed = when {
                y < edge -> -(edge - y) / edge * 22f
                y > h - edge -> (y - (h - edge)) / edge * 22f
                else -> 0f
            }
            if (speed != 0f) {
                listState.scrollBy(speed)
                updateDropTarget()
            }
        }
    }

    BackHandler(enabled = editingId != null) { stopEdit() }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_todos)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    IconButton(onClick = { vm.toggleShowCompleted() }) {
                        Icon(
                            if (settings.showCompleted) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = stringResource(if (settings.showCompleted) R.string.hide_completed else R.string.show_completed),
                        )
                    }
                    Box {
                        IconButton(onClick = { overflow = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.expand_all)) }, onClick = { overflow = false; vm.setAllExpanded(true) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.collapse_all)) }, onClick = { overflow = false; vm.setAllExpanded(false) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete_completed_menu)) }, onClick = { overflow = false; confirmDeleteCompleted = true })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_settings)) }, onClick = { overflow = false; onOpenSettings() })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Box(Modifier.imePadding()) {
                val editingRow = rows.firstOrNull { it.todo.id == editingId }
                if (editingId != null) {
                    EditToolbar(
                        canOutdent = (editingRow?.depth ?: 0) > 0,
                        onOutdent = { withCommitted { vm.outdent(it) } },
                        onIndent = { withCommitted { vm.indent(it) } },
                        onUp = { withCommitted { vm.moveUp(it) } },
                        onDown = { withCommitted { vm.moveDown(it) } },
                        onAddChild = {
                            val parent = editingRow?.todo
                            if (parent != null) {
                                scope.launch {
                                    commitEdit()
                                    val c = vm.addChild(parent)
                                    editValue = TextFieldValue("")
                                    editingId = c.id
                                }
                            }
                        },
                        onDetails = {
                            val id = editingId
                            stopEdit()
                            if (id != null) onOpenTodo(id)
                        },
                        onDelete = { editingId?.let { deleteWithUndo(it) } },
                        onDone = { stopEdit() },
                    )
                } else {
                    QuickAddBar(onAdd = { text -> scope.launch { vm.addRoot(text) } })
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                if (rowsOrNull != null && rows.isEmpty()) {
                    EmptyTodos(settings.showCompleted)
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectLongPressDrag(
                                onStart = { offset ->
                                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                        offset.y.toInt() in it.offset..(it.offset + it.size)
                                    }
                                    val row = info?.let { currentRows.getOrNull(it.index) }
                                    if (info == null || row == null) return@detectLongPressDrag false
                                    if (editingId != null) stopEdit()
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.draggedDepth = row.depth
                                    drag.draggedTitle = row.todo.title
                                    drag.pointerY = offset.y
                                    drag.startY = offset.y
                                    drag.grabOffset = offset.y - info.offset
                                    drag.dx = 0f
                                    drag.moved = false
                                    drag.draggingId = row.todo.id
                                    updateDropTarget()
                                    true
                                },
                                onDrag = { amount ->
                                    drag.pointerY += amount.y
                                    drag.dx += amount.x
                                    if (!drag.moved && (abs(drag.dx) > 24f || abs(drag.pointerY - drag.startY) > 24f)) {
                                        drag.moved = true
                                    }
                                    updateDropTarget()
                                },
                                onEnd = { finishDrag() },
                                onCancel = { drag.reset() },
                            )
                        },
                ) {
                    val draggingIndex = displayRows.indexOfFirst { it.todo.id == drag.draggingId }
                    itemsIndexed(displayRows, key = { _, r -> r.todo.id }) { index, row ->
                        // Drop indicator: drawn at the top of the row that will follow the dropped item,
                        // or at the bottom of the last row.
                        var indicatorTop: Int? = null
                        var indicatorBottom: Int? = null
                        if (drag.draggingId != null && drag.moved && drag.slot >= 0 && draggingIndex >= 0) {
                            val othersIndex = if (index < draggingIndex) index else index - 1
                            val othersSize = displayRows.size - 1
                            if (row.todo.id != drag.draggingId) {
                                if (othersIndex == drag.slot) indicatorTop = drag.targetDepth
                                if (drag.slot == othersSize && othersIndex == othersSize - 1) indicatorBottom = drag.targetDepth
                            }
                        }
                        Box(Modifier.animateItem()) {
                            TodoRowItem(
                                row = row,
                                editing = editingId == row.todo.id,
                                editValue = editValue,
                                onEditValue = { editValue = it },
                                onStartEdit = { startEdit(row) },
                                onEnter = { onEnter() },
                                onFocusLost = {
                                    if (editingId == row.todo.id) stopEdit()
                                },
                                onToggleDone = { vm.setDone(row.todo.id, !row.todo.done) },
                                onToggleExpand = { vm.setExpanded(row.todo.id, !row.todo.expanded) },
                                onOpen = {
                                    if (editingId != null) stopEdit()
                                    onOpenTodo(row.todo.id)
                                },
                                faded = drag.draggingId == row.todo.id && drag.moved,
                                indicatorTop = indicatorTop,
                                indicatorBottom = indicatorBottom,
                            )
                            RowMenu(
                                expanded = menuFor == row.todo.id,
                                row = row,
                                onDismiss = { menuFor = null },
                                onEdit = { menuFor = null; startEdit(row) },
                                onDetails = { menuFor = null; onOpenTodo(row.todo.id) },
                                onAddChild = {
                                    menuFor = null
                                    scope.launch {
                                        val c = vm.addChild(row.todo)
                                        editValue = TextFieldValue("")
                                        editingId = c.id
                                    }
                                },
                                onIndent = { menuFor = null; scope.launch { vm.indent(row.todo.id) } },
                                onOutdent = { menuFor = null; scope.launch { vm.outdent(row.todo.id) } },
                                onUp = { menuFor = null; scope.launch { vm.moveUp(row.todo.id) } },
                                onDown = { menuFor = null; scope.launch { vm.moveDown(row.todo.id) } },
                                onMoveTo = { menuFor = null; moveDialogFor = row.todo.id },
                                onDelete = { menuFor = null; deleteWithUndo(row.todo.id) },
                            )
                        }
                    }
                }

                // Floating copy of the dragged item that follows the finger.
                if (drag.draggingId != null && drag.moved) {
                    val y = drag.pointerY - drag.grabOffset
                    Surface(
                        shadowElevation = 8.dp,
                        tonalElevation = 3.dp,
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .offset { IntOffset((drag.targetDepth * indentPx).roundToInt(), y.roundToInt()) }
                            .alpha(0.88f)
                            .padding(start = 8.dp, end = 8.dp)
                            .fillMaxWidth(0.92f),
                    ) {
                        Text(
                            drag.draggedTitle.ifBlank { stringResource(R.string.untitled) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    moveDialogFor?.let { id ->
        MoveToDialog(
            movingId = id,
            choices = allChoices,
            onDismiss = { moveDialogFor = null },
            onPick = { parent ->
                moveDialogFor = null
                vm.moveInto(id, parent)
            },
        )
    }

    if (confirmDeleteCompleted) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCompleted = false },
            title = { Text(stringResource(R.string.delete_completed_title)) },
            text = { Text(stringResource(R.string.delete_completed_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCompleted = false
                    scope.launch {
                        val d = vm.deleteCompleted()
                        if (d.todos.isNotEmpty()) showUndo(context.getString(R.string.deleted_count, d.todos.size), d)
                    }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteCompleted = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun EmptyTodos(showCompleted: Boolean) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (showCompleted) R.string.empty_todos else R.string.all_done),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.heightIn(min = 8.dp))
        Text(
            stringResource(R.string.empty_todos_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun TodoRowItem(
    row: TodoRow,
    editing: Boolean,
    editValue: TextFieldValue,
    onEditValue: (TextFieldValue) -> Unit,
    onStartEdit: () -> Unit,
    onEnter: () -> Unit,
    onFocusLost: () -> Unit,
    onToggleDone: () -> Unit,
    onToggleExpand: () -> Unit,
    onOpen: () -> Unit,
    faded: Boolean,
    indicatorTop: Int?,
    indicatorBottom: Int?,
) {
    val todo = row.todo
    val colors = MaterialTheme.colorScheme
    val guideColor = colors.outlineVariant
    val indicatorColor = colors.primary
    val dark = colors.background.luminance() < 0.5f
    val chevronRotation by animateFloatAsState(if (todo.expanded) 0f else -90f, label = "chevron")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (faded) 0.3f else 1f)
            .background(if (editing) colors.surfaceContainerLow else colors.surface)
            .drawBehind {
                val step = IndentStep.toPx()
                val startPad = 8.dp.toPx()
                // Subtle guides for each nesting level.
                for (level in 0 until row.depth) {
                    val x = startPad + level * step + 16.dp.toPx()
                    drawLine(guideColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                }
                indicatorTop?.let { d ->
                    val x = startPad + d * step
                    drawLine(indicatorColor, Offset(x, 1.dp.toPx()), Offset(size.width - 8.dp.toPx(), 1.dp.toPx()), strokeWidth = 3.dp.toPx())
                }
                indicatorBottom?.let { d ->
                    val x = startPad + d * step
                    val y = size.height - 1.dp.toPx()
                    drawLine(indicatorColor, Offset(x, y), Offset(size.width - 8.dp.toPx(), y), strokeWidth = 3.dp.toPx())
                }
            }
            .padding(start = 8.dp + IndentStep * row.depth, end = 2.dp),
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            if (row.hasChildren || (row.childCount > 0 && !todo.expanded)) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(if (todo.expanded) R.string.collapse else R.string.expand),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onToggleExpand)
                        .padding(4.dp)
                        .rotate(chevronRotation),
                )
            }
        }
        Checkbox(checked = todo.done, onCheckedChange = { onToggleDone() })
        Column(
            Modifier
                .weight(1f)
                .clickable(onClick = onStartEdit)
                .padding(vertical = 8.dp),
        ) {
            if (editing) {
                val focus = remember { FocusRequester() }
                var hadFocus by remember { mutableStateOf(false) }
                BasicTextField(
                    value = editValue,
                    onValueChange = { v ->
                        // A pasted or typed newline acts like Enter.
                        if (v.text.contains('\n')) onEnter() else onEditValue(v)
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { onEnter() }),
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .onFocusChanged {
                            if (it.isFocused) hadFocus = true
                            else if (hadFocus) { hadFocus = false; onFocusLost() }
                        },
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Text(
                    todo.title.ifBlank { stringResource(R.string.untitled) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (todo.done || todo.title.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MetaLine(row, overdueColor = if (dark) OverdueDark else OverdueLight)
        }
        IconButton(onClick = onOpen, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.details),
                tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

@Composable
private fun MetaLine(row: TodoRow, overdueColor: androidx.compose.ui.graphics.Color) {
    val todo = row.todo
    val due = formatDue(todo)
    val showChildren = row.childCount > 0 && !todo.expanded
    if (due == null && todo.details.isBlank() && row.attachmentCount == 0 && !showChildren) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelMedium
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 3.dp),
    ) {
        if (due != null) {
            val c = if (todo.isOverdue()) overdueColor else muted
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Event, null, tint = c, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text(due, style = style, color = c)
                if (todo.reminderMinutes != null && !todo.done) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.Notifications, stringResource(R.string.cd_reminder), tint = c, modifier = Modifier.size(13.dp))
                }
            }
        }
        if (todo.details.isNotBlank()) {
            Icon(Icons.AutoMirrored.Filled.Notes, stringResource(R.string.cd_note), tint = muted, modifier = Modifier.size(14.dp))
        }
        if (row.attachmentCount > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Image, stringResource(R.string.cd_images), tint = muted, modifier = Modifier.size(14.dp))
                if (row.attachmentCount > 1) Text(" ${row.attachmentCount}", style = style, color = muted)
            }
        }
        if (showChildren) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SubdirectoryArrowRight, null, tint = muted, modifier = Modifier.size(14.dp))
                Text(" ${row.doneChildCount}/${row.childCount}", style = style, color = muted)
            }
        }
    }
}

@Composable
private fun RowMenu(
    expanded: Boolean,
    row: TodoRow,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDetails: () -> Unit,
    onAddChild: () -> Unit,
    onIndent: () -> Unit,
    onOutdent: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onMoveTo: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = androidx.compose.ui.unit.DpOffset(56.dp + IndentStep * row.depth, 0.dp),
    ) {
        DropdownMenuItem(text = { Text(stringResource(R.string.menu_edit)) }, onClick = onEdit,
            leadingIcon = { Icon(Icons.Outlined.Edit, null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.menu_details)) }, onClick = onDetails,
            leadingIcon = { Icon(Icons.Outlined.Info, null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.add_subitem)) }, onClick = onAddChild,
            leadingIcon = { Icon(Icons.Default.SubdirectoryArrowRight, null) })
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.indent)) }, onClick = onIndent,
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, null) })
        if (row.depth > 0) {
            DropdownMenuItem(text = { Text(stringResource(R.string.outdent)) }, onClick = onOutdent,
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatIndentDecrease, null) })
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = onUp,
            leadingIcon = { Icon(Icons.Default.ArrowUpward, null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = onDown,
            leadingIcon = { Icon(Icons.Default.ArrowDownward, null) })
        DropdownMenuItem(text = { Text(stringResource(R.string.move_to_menu)) }, onClick = onMoveTo,
            leadingIcon = { Icon(Icons.Default.OpenWith, null) })
        HorizontalDivider()
        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = onDelete,
            leadingIcon = { Icon(Icons.Default.Delete, null) })
    }
}

@Composable
private fun QuickAddBar(onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun submit() {
        if (text.isNotBlank()) {
            onAdd(text.trim())
            text = ""
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.replace("\n", "") },
                placeholder = { Text(stringResource(R.string.new_todo_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { submit() }, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.add))
            }
        }
    }
}

@Composable
private fun EditToolbar(
    canOutdent: Boolean,
    onOutdent: () -> Unit,
    onIndent: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onAddChild: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(onClick = onOutdent, enabled = canOutdent) {
                Icon(Icons.AutoMirrored.Filled.FormatIndentDecrease, stringResource(R.string.outdent))
            }
            IconButton(onClick = onIndent) { Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, stringResource(R.string.indent)) }
            IconButton(onClick = onUp) { Icon(Icons.Default.ArrowUpward, stringResource(R.string.move_up)) }
            IconButton(onClick = onDown) { Icon(Icons.Default.ArrowDownward, stringResource(R.string.move_down)) }
            IconButton(onClick = onAddChild) { Icon(Icons.Default.Add, stringResource(R.string.subitem)) }
            IconButton(onClick = onDetails) { Icon(Icons.Outlined.Info, stringResource(R.string.details)) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete)) }
            IconButton(onClick = onDone) { Icon(Icons.Default.Check, stringResource(R.string.action_done), tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
fun MoveToDialog(
    movingId: String,
    choices: List<TodoChoice>,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    // The item itself and its descendants are not valid targets.
    val blocked = remember(choices, movingId) {
        val out = mutableSetOf(movingId)
        val i = choices.indexOfFirst { it.todo.id == movingId }
        if (i >= 0) {
            var k = i + 1
            while (k < choices.size && choices[k].depth > choices[i].depth) { out += choices[k].todo.id; k++ }
        }
        out
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Text(
                        stringResource(R.string.top_level),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) }.padding(vertical = 12.dp),
                    )
                }
                itemsIndexed(choices.filter { it.todo.id !in blocked }, key = { _, c -> c.todo.id }) { _, c ->
                    Text(
                        c.todo.title.ifBlank { stringResource(R.string.untitled) },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (c.todo.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(c.todo.id) }
                            .padding(start = 16.dp * (c.depth + 1), top = 12.dp, bottom = 12.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
