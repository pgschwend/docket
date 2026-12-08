package ch.rhenosys.docket.ui.notes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.rhenosys.docket.R
import ch.rhenosys.docket.Graph
import ch.rhenosys.docket.data.DeletedNote
import ch.rhenosys.docket.data.Note
import ch.rhenosys.docket.data.NoteGroup
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.ui.common.SketchPreview
import ch.rhenosys.docket.ui.common.Sharing
import ch.rhenosys.docket.ui.common.formatShort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotesState(
    val groups: List<NoteGroup> = emptyList(),
    val notesByGroup: Map<String?, List<Note>> = emptyMap(),
    val firstSketch: Map<String, Sketch> = emptyMap(),
    val sketchesByNote: Map<String, List<Sketch>> = emptyMap(),
    val searchResults: List<Note>? = null,
    val loaded: Boolean = false,
    val totalNotes: Int = 0,
)

class NotesViewModel(private val graph: Graph) : ViewModel() {
    private val repo = graph.repo
    val query = MutableStateFlow("")

    val state: StateFlow<NotesState> = combine(
        graph.db.noteDao().observeGroups(),
        graph.db.noteDao().observeNotes(),
        graph.db.sketchDao().observeAll(),
        query,
    ) { groups, notes, sketches, q ->
        val groupIds = groups.mapTo(HashSet()) { it.id }
        val byNote = sketches.filter { it.noteId != null }.groupBy { it.noteId!! }
        NotesState(
            groups = groups,
            notesByGroup = notes.groupBy { n -> n.groupId?.takeIf { it in groupIds } },
            firstSketch = byNote.mapValues { it.value.first() },
            sketchesByNote = byNote,
            searchResults = q.trim().takeIf { it.isNotEmpty() }?.let { needle ->
                notes.filter { it.title.contains(needle, true) || it.body.contains(needle, true) }
            },
            loaded = true,
            totalNotes = notes.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesState())

    suspend fun addNote(groupId: String?): Note = repo.addNote(groupId)
    fun addGroup(name: String) = viewModelScope.launch { repo.addGroup(name) }
    fun renameGroup(g: NoteGroup, name: String) = viewModelScope.launch { repo.renameGroup(g, name) }
    fun toggleGroup(g: NoteGroup) = viewModelScope.launch { repo.setGroupExpanded(g.id, !g.expanded) }
    fun moveGroup(g: NoteGroup, delta: Int) = viewModelScope.launch { repo.moveGroup(g.id, delta) }
    fun deleteGroup(g: NoteGroup) = viewModelScope.launch { repo.deleteGroup(g.id) }
    fun moveNote(n: Note, groupId: String?) = viewModelScope.launch { repo.moveNote(n.id, groupId) }
    suspend fun deleteNote(n: Note): DeletedNote? = repo.deleteNote(n.id)
    fun restore(d: DeletedNote) = viewModelScope.launch { repo.restoreNote(d) }
    fun purge(d: DeletedNote) = repo.purgeFiles(d.sketches)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    onOpenNote: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val vm: NotesViewModel = viewModel { NotesViewModel(context.graph) }
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var searching by rememberSaveable { mutableStateOf(false) }
    var ungroupedExpanded by rememberSaveable { mutableStateOf(true) }
    var groupDialog by remember { mutableStateOf<GroupDialog?>(null) }
    var confirmDeleteGroup by remember { mutableStateOf<NoteGroup?>(null) }
    var moveNote by remember { mutableStateOf<Note?>(null) }
    var overflow by remember { mutableStateOf(false) }

    fun newNote(groupId: String?) {
        scope.launch { onOpenNote(vm.addNote(groupId).id) }
    }

    fun deleteNote(n: Note) {
        scope.launch {
            val d = vm.deleteNote(n) ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(
                context.getString(R.string.deleted_item, n.title.ifBlank { context.getString(R.string.note_fallback) }),
                context.getString(R.string.action_undo),
                duration = SnackbarDuration.Long,
            )
            if (r == SnackbarResult.ActionPerformed) vm.restore(d) else vm.purge(d)
        }
    }

    val noteActions = NoteActions(
        open = { onOpenNote(it.id) },
        share = { n -> scope.launch { Sharing.shareNote(context, n, state.sketchesByNote[n.id].orEmpty()) } },
        move = { moveNote = it },
        delete = { deleteNote(it) },
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            if (searching) {
                val focus = remember { FocusRequester() }
                TopAppBar(
                    title = {
                        TextField(
                            value = query,
                            onValueChange = { vm.query.value = it },
                            placeholder = { Text(stringResource(R.string.search_notes)) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                        androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
                    },
                    actions = {
                        IconButton(onClick = { searching = false; vm.query.value = "" }) {
                            Icon(Icons.Default.Close, stringResource(R.string.close_search))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_notes)) },
                    actions = {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, stringResource(R.string.search)) }
                        IconButton(onClick = { groupDialog = GroupDialog(null) }) {
                            Icon(Icons.Outlined.CreateNewFolder, stringResource(R.string.new_group))
                        }
                        Box {
                            IconButton(onClick = { overflow = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                            DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_settings)) }, onClick = { overflow = false; onOpenSettings() })
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { newNote(null) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.note_fab)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state.loaded && state.totalNotes == 0 && state.groups.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.empty_notes), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.empty_notes_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            ) {
                val results = state.searchResults
                if (results != null) {
                    if (results.isEmpty()) {
                        item { Text(stringResource(R.string.no_results), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    items(results, key = { it.id }) { n ->
                        NoteCard(n, state.firstSketch[n.id], state.groups, noteActions)
                    }
                    return@LazyColumn
                }

                val ungrouped = state.notesByGroup[null].orEmpty()
                if (state.groups.isNotEmpty()) {
                    if (ungrouped.isNotEmpty()) {
                        item(key = "header-ungrouped") {
                            GroupHeader(
                                name = stringResource(R.string.group_general),
                                icon = Icons.Outlined.Inbox,
                                count = ungrouped.size,
                                expanded = ungroupedExpanded,
                                onToggle = { ungroupedExpanded = !ungroupedExpanded },
                                onAdd = { newNote(null) },
                                menu = null,
                            )
                        }
                        if (ungroupedExpanded) {
                            items(ungrouped, key = { it.id }) { n ->
                                NoteCard(n, state.firstSketch[n.id], state.groups, noteActions, Modifier.animateItem())
                            }
                        }
                    }
                } else {
                    items(ungrouped, key = { it.id }) { n ->
                        NoteCard(n, state.firstSketch[n.id], state.groups, noteActions, Modifier.animateItem())
                    }
                }

                state.groups.forEachIndexed { index, g ->
                    val notes = state.notesByGroup[g.id].orEmpty()
                    item(key = "group-${g.id}") {
                        GroupHeader(
                            name = g.name.ifBlank { stringResource(R.string.group_fallback) },
                            icon = Icons.Outlined.Folder,
                            count = notes.size,
                            expanded = g.expanded,
                            onToggle = { vm.toggleGroup(g) },
                            onAdd = { newNote(g.id) },
                            menu = { close ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { close(); groupDialog = GroupDialog(g) })
                                if (index > 0) DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = { close(); vm.moveGroup(g, -1) })
                                if (index < state.groups.size - 1) DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = { close(); vm.moveGroup(g, 1) })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete_group_menu)) }, onClick = { close(); confirmDeleteGroup = g })
                            },
                        )
                    }
                    if (g.expanded) {
                        if (notes.isEmpty()) {
                            item(key = "empty-${g.id}") {
                                Text(
                                    stringResource(R.string.group_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 48.dp, bottom = 8.dp),
                                )
                            }
                        }
                        items(notes, key = { it.id }) { n ->
                            NoteCard(n, state.firstSketch[n.id], state.groups, noteActions, Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }

    groupDialog?.let { d ->
        NameDialog(
            title = stringResource(if (d.group == null) R.string.new_group else R.string.rename_group),
            initial = d.group?.name.orEmpty(),
            onDismiss = { groupDialog = null },
            onConfirm = { name ->
                groupDialog = null
                if (d.group == null) vm.addGroup(name) else vm.renameGroup(d.group, name)
            },
        )
    }

    confirmDeleteGroup?.let { g ->
        AlertDialog(
            onDismissRequest = { confirmDeleteGroup = null },
            title = { Text(stringResource(R.string.delete_group_title, g.name)) },
            text = { Text(stringResource(R.string.delete_group_text)) },
            confirmButton = { TextButton(onClick = { confirmDeleteGroup = null; vm.deleteGroup(g) }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDeleteGroup = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    moveNote?.let { n ->
        GroupPickerDialog(
            groups = state.groups,
            current = n.groupId,
            onDismiss = { moveNote = null },
            onPick = { gid -> moveNote = null; vm.moveNote(n, gid) },
        )
    }
}

private data class GroupDialog(val group: NoteGroup?)

class NoteActions(
    val open: (Note) -> Unit,
    val share: (Note) -> Unit,
    val move: (Note) -> Unit,
    val delete: (Note) -> Unit,
)

@Composable
private fun GroupHeader(
    name: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    menu: (@Composable (close: () -> Unit) -> Unit)?,
) {
    val rotation by animateFloatAsState(if (expanded) 0f else -90f, label = "group-chevron")
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, top = 6.dp),
    ) {
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.rotate(rotation), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onAdd) { Icon(Icons.Default.Add, stringResource(R.string.new_note_in, name)) }
        if (menu != null) {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.edit_group)) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menu { menuOpen = false }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    sketch: Sketch?,
    groups: List<NoteGroup>,
    actions: NoteActions,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier.padding(start = if (groups.isEmpty() || note.groupId == null && groups.isEmpty()) 0.dp else 12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = { actions.open(note) }, onLongClick = { menu = true }),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        note.title.ifBlank { note.body.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: stringResource(R.string.untitled_note) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val snippet = if (note.title.isBlank()) note.body.lineSequence().filter { it.isNotBlank() }.drop(1).joinToString(" ")
                    else note.body.lines().joinToString(" ").trim()
                    if (snippet.isNotBlank()) {
                        Text(
                            snippet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        formatShort(note.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (sketch != null) {
                    Spacer(Modifier.width(12.dp))
                    SketchPreview(sketch, Modifier.size(64.dp).clip(MaterialTheme.shapes.small))
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.open)) }, onClick = { menu = false; actions.open(note) })
            DropdownMenuItem(text = { Text(stringResource(R.string.share_menu)) }, onClick = { menu = false; actions.share(note) })
            DropdownMenuItem(text = { Text(stringResource(R.string.move_to_group)) }, onClick = { menu = false; actions.move(note) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; actions.delete(note) })
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.replace("\n", "") },
                singleLine = true,
                label = { Text(stringResource(R.string.name)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onConfirm(text) }),
                modifier = Modifier.focusRequester(focus),
            )
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun GroupPickerDialog(
    groups: List<NoteGroup>,
    current: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_group)) },
        text = {
            LazyColumn {
                item {
                    GroupChoice(stringResource(R.string.general_no_group), current == null) { onPick(null) }
                }
                items(groups, key = { it.id }) { g ->
                    GroupChoice(g.name.ifBlank { stringResource(R.string.group_fallback) }, current == g.id) { onPick(g.id) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun GroupChoice(name: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        name,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
