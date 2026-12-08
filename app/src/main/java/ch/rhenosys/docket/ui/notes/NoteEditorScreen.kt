package ch.rhenosys.docket.ui.notes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.rhenosys.docket.R
import ch.rhenosys.docket.Graph
import ch.rhenosys.docket.data.Note
import ch.rhenosys.docket.data.NoteGroup
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.media.ImportedImage
import ch.rhenosys.docket.ui.common.AddMediaButtons
import ch.rhenosys.docket.ui.common.ConfirmDeleteImage
import ch.rhenosys.docket.ui.common.SketchPreview
import ch.rhenosys.docket.ui.common.Sharing
import ch.rhenosys.docket.ui.common.formatDateTime
import ch.rhenosys.docket.ui.common.rememberImageActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NoteEditorViewModel(private val graph: Graph, val noteId: String) : ViewModel() {
    private val repo = graph.repo

    val note: StateFlow<Note?> = graph.db.noteDao().observeNote(noteId).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val loaded = graph.db.noteDao().observeNote(noteId).map { true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val sketches: StateFlow<List<Sketch>> = graph.db.sketchDao().observeForNote(noteId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val groups: StateFlow<List<NoteGroup>> = graph.db.noteDao().observeGroups()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun patch(change: (Note) -> Note) = graph.write { repo.patchNote(noteId, change) }

    suspend fun addPhoto(image: ImportedImage) = repo.addPhotoSketch(noteId, null, image)
    suspend fun addBlank() = repo.addBlankSketch(noteId, null)
    fun deleteSketch(id: String) = viewModelScope.launch { repo.deleteSketch(id) }

    var deleted = false

    suspend fun delete() {
        deleted = true
        repo.deleteNote(noteId)?.let { repo.purgeFiles(it.sketches) }
    }

    override fun onCleared() {
        // Do not keep notes that were created and left empty.
        if (!deleted) graph.write { repo.deleteNoteIfEmpty(noteId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NoteEditorScreen(
    noteId: String,
    onBack: () -> Unit,
    onOpenSketch: (String) -> Unit,
) {
    val context = LocalContext.current
    val vm: NoteEditorViewModel = viewModel { NoteEditorViewModel(context.graph, noteId) }
    val note by vm.note.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val sketches by vm.sketches.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var title by rememberSaveable { mutableStateOf<String?>(null) }
    var body by rememberSaveable { mutableStateOf<String?>(null) }
    var shareMenu by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    var pickGroup by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteSketch by remember { mutableStateOf<Sketch?>(null) }

    val titleFocus = remember { FocusRequester() }
    var autoFocused by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(note) {
        val n = note ?: return@LaunchedEffect
        if (title == null) title = n.title
        if (body == null) body = n.body
    }
    // A freshly created, empty note starts with the cursor in the title.
    LaunchedEffect(title) {
        val n = note ?: return@LaunchedEffect
        if (!autoFocused && title != null && n.title.isEmpty() && n.body.isEmpty() &&
            System.currentTimeMillis() - n.createdAt < 5_000
        ) {
            autoFocused = true
            runCatching { titleFocus.requestFocus() }
        }
    }
    LaunchedEffect(loaded, note) {
        if (loaded && note == null && title != null) onBack()
    }

    val imageActions = rememberImageActions { image ->
        val s = vm.addPhoto(image)
        onOpenSketch(s.id)
    }

    /** The note as currently shown, including unsaved text. */
    fun current(): Note? = note?.copy(title = title ?: note!!.title, body = body ?: note!!.body)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    Box {
                        IconButton(onClick = { shareMenu = true }) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                        DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_text_images)) },
                                onClick = {
                                    shareMenu = false
                                    current()?.let { n -> scope.launch { Sharing.shareNote(context, n, sketches) } }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_pdf)) },
                                onClick = {
                                    shareMenu = false
                                    current()?.let { n -> scope.launch { Sharing.shareNoteAsPdf(context, n, sketches) } }
                                },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { overflow = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.change_group)) }, onClick = { overflow = false; pickGroup = true })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete_note_menu)) }, onClick = { overflow = false; confirmDelete = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.imePadding()) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    AddMediaButtons(
                        onCamera = imageActions.takePhoto,
                        onGallery = imageActions.pickImage,
                        onDraw = { scope.launch { onOpenSketch(vm.addBlank().id) } },
                    )
                }
            }
        },
    ) { padding ->
        val n = note
        if (n == null || title == null) return@Scaffold
        val fieldColors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        )
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
            ) {
                val groupName = groups.firstOrNull { it.id == n.groupId }?.name ?: stringResource(R.string.group_general)
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = { pickGroup = true },
                        label = { Text(groupName) },
                        leadingIcon = { Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp)) },
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatDateTime(n.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextField(
                    value = title.orEmpty(),
                    onValueChange = { v ->
                        val clean = v.replace("\n", " ")
                        title = clean
                        vm.patch { it.copy(title = clean) }
                    },
                    placeholder = { Text(stringResource(R.string.title_hint), style = MaterialTheme.typography.headlineSmall) },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
                )
                TextField(
                    value = body.orEmpty(),
                    onValueChange = { v ->
                        body = v
                        vm.patch { it.copy(body = v) }
                    },
                    placeholder = { Text(stringResource(R.string.note_body_hint)) },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = fieldColors,
                    minLines = if (sketches.isEmpty()) 8 else 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                sketches.forEach { s ->
                    SketchPreview(
                        s,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .fillMaxWidth()
                            .aspectRatio(s.width.toFloat() / s.height.coerceAtLeast(1))
                            .clip(MaterialTheme.shapes.small)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                            .combinedClickable(onClick = { onOpenSketch(s.id) }, onLongClick = { deleteSketch = s }),
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (pickGroup) {
        GroupPickerDialog(
            groups = groups,
            current = note?.groupId,
            onDismiss = { pickGroup = false },
            onPick = { gid -> pickGroup = false; vm.patch { it.copy(groupId = gid) } },
        )
    }
    deleteSketch?.let { s ->
        ConfirmDeleteImage(onConfirm = { deleteSketch = null; vm.deleteSketch(s.id) }, onDismiss = { deleteSketch = null })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_note_title)) },
            text = { Text(stringResource(R.string.delete_note_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { vm.delete(); onBack() }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
