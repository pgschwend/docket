package ch.rhenosys.docket.ui.todos

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.rhenosys.docket.R
import ch.rhenosys.docket.Graph
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.data.Todo
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.media.ImportedImage
import ch.rhenosys.docket.ui.common.AddMediaButtons
import ch.rhenosys.docket.ui.common.AttachmentStrip
import ch.rhenosys.docket.ui.common.ReminderOptions
import ch.rhenosys.docket.ui.common.formatDateTime
import ch.rhenosys.docket.ui.common.formatDay
import ch.rhenosys.docket.ui.common.formatTime
import ch.rhenosys.docket.ui.common.reminderLabel
import ch.rhenosys.docket.ui.common.rememberImageActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

class TodoDetailViewModel(private val graph: Graph, val todoId: String) : ViewModel() {
    private val repo = graph.repo
    private val dao = graph.db.todoDao()

    val todo: StateFlow<Todo?> = dao.observe(todoId).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** true once the first database result arrived (to tell "loading" from "deleted"). */
    val loaded = dao.observe(todoId).map { true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val children: StateFlow<List<Todo>> = dao.observeAll()
        .map { all -> all.filter { it.parentId == todoId }.sortedBy { it.position } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Titles of all ancestors, root first. */
    val path: StateFlow<List<Todo>> = dao.observeAll().map { all ->
        val byId = all.associateBy { it.id }
        val out = mutableListOf<Todo>()
        var cur = byId[todoId]?.parentId
        while (cur != null && out.size < 50) {
            val t = byId[cur] ?: break
            out.add(0, t); cur = t.parentId
        }
        out
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sketches: StateFlow<List<Sketch>> = graph.db.sketchDao().observeForTodo(todoId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings = graph.settings.settings

    fun patch(change: (Todo) -> Todo) = graph.write { repo.patchTodo(todoId, change) }

    fun setDone(id: String, done: Boolean) = graph.write { repo.setDone(id, done) }

    fun addChild(title: String) = graph.write { repo.addTodo(title, todoId) }

    suspend fun addPhoto(image: ImportedImage): Sketch = repo.addPhotoSketch(null, todoId, image)
    suspend fun addBlank(): Sketch = repo.addBlankSketch(null, todoId)
    fun deleteSketch(id: String) = viewModelScope.launch { repo.deleteSketch(id) }

    suspend fun delete() {
        val d = repo.deleteTodo(todoId)
        repo.purgeFiles(d.sketches)
    }
}

/** Converts the date picker's UTC-midnight value to local midnight. */
private fun utcDateToLocalMidnight(utc: Long): Long {
    val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
    return Calendar.getInstance().apply {
        clear()
        set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

private fun localToUtcDate(local: Long): Long {
    val l = Calendar.getInstance().apply { timeInMillis = local }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }.timeInMillis
}

private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoDetailScreen(
    todoId: String,
    onBack: () -> Unit,
    onOpenTodo: (String) -> Unit,
    onOpenSketch: (String) -> Unit,
) {
    val context = LocalContext.current
    val vm: TodoDetailViewModel = viewModel { TodoDetailViewModel(context.graph, todoId) }
    val todo by vm.todo.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val children by vm.children.collectAsStateWithLifecycle()
    val path by vm.path.collectAsStateWithLifecycle()
    val sketches by vm.sketches.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var title by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var reminderMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Initialize the local text state once; afterwards the text fields own it.
    LaunchedEffect(todo) {
        val t = todo ?: return@LaunchedEffect
        if (title == null) title = t.title
        if (details == null) details = t.details
    }
    LaunchedEffect(loaded, todo) {
        if (loaded && todo == null && title != null) onBack()
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !context.graph.reminders.canPostNotifications()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val imageActions = rememberImageActions { image ->
        val s = vm.addPhoto(image)
        onOpenSketch(s.id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.todo_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete)) }
                },
            )
        },
    ) { padding ->
        val t = todo
        if (t == null || title == null) return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
            ) {
                if (path.isNotEmpty()) {
                    Text(
                        path.joinToString("  ›  ") { it.title.ifBlank { "…" } },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpenTodo(path.last().id) }.padding(vertical = 6.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = t.done, onCheckedChange = { vm.setDone(t.id, it) })
                    TextField(
                        value = title.orEmpty(),
                        onValueChange = { v ->
                            val clean = v.replace("\n", " ")
                            title = clean
                            vm.patch { it.copy(title = clean.trim()) }
                        },
                        placeholder = { Text(stringResource(R.string.title_hint)) },
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            textDecoration = if (t.done) TextDecoration.LineThrough else null,
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = transparentFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.section_due))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val due = t.dueAt
                    if (due == null) {
                        AssistChip(
                            onClick = { showDate = true },
                            label = { Text(stringResource(R.string.add_date)) },
                            leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(18.dp)) },
                        )
                    } else {
                        InputChip(
                            selected = true,
                            onClick = { showDate = true },
                            label = { Text(formatDay(due)) },
                            leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(18.dp)) },
                        )
                        InputChip(
                            selected = t.dueHasTime,
                            onClick = { showTime = true },
                            label = { Text(if (t.dueHasTime) formatTime(due) else stringResource(R.string.time)) },
                            leadingIcon = { Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp)) },
                            trailingIcon = if (t.dueHasTime) {
                                {
                                    Icon(Icons.Default.Close, stringResource(R.string.remove_time), Modifier.size(18.dp).clickable {
                                        vm.patch { it.copy(dueAt = startOfDay(due), dueHasTime = false) }
                                    })
                                }
                            } else null,
                        )
                        IconButton(onClick = {
                            vm.patch { it.copy(dueAt = null, dueHasTime = false, reminderMinutes = null) }
                        }) { Icon(Icons.Default.Close, stringResource(R.string.remove_date)) }
                    }
                }

                if (t.dueAt != null) {
                    Spacer(Modifier.height(12.dp))
                    SectionLabel(stringResource(R.string.section_reminder))
                    Box {
                        AssistChip(
                            onClick = { reminderMenu = true },
                            label = { Text(reminderLabel(t.reminderMinutes)) },
                            leadingIcon = { Icon(Icons.Outlined.Notifications, null, Modifier.size(18.dp)) },
                        )
                        DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                            ReminderOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.label)) },
                                    onClick = {
                                        reminderMenu = false
                                        if (option.minutes != null) ensureNotificationPermission()
                                        vm.patch { it.copy(reminderMinutes = option.minutes) }
                                    },
                                )
                            }
                        }
                    }
                    t.reminderAt()?.let { at ->
                        val past = at <= System.currentTimeMillis()
                        Text(
                            if (past) stringResource(R.string.reminder_in_past, formatDateTime(at))
                            else stringResource(R.string.reminder_at, formatDateTime(at)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, start = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionLabel(stringResource(R.string.section_note))
                OutlinedTextField(
                    value = details.orEmpty(),
                    onValueChange = { v ->
                        details = v
                        vm.patch { it.copy(details = v) }
                    },
                    placeholder = { Text(stringResource(R.string.note_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(16.dp))
                SectionLabel(stringResource(R.string.section_images))
                if (sketches.isNotEmpty()) {
                    AttachmentStrip(
                        sketches = sketches,
                        onOpen = { onOpenSketch(it.id) },
                        onDelete = { vm.deleteSketch(it.id) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                AddMediaButtons(
                    onCamera = imageActions.takePhoto,
                    onGallery = imageActions.pickImage,
                    onDraw = { scope.launch { onOpenSketch(vm.addBlank().id) } },
                )

                Spacer(Modifier.height(16.dp))
                SectionLabel(stringResource(R.string.section_subitems))
                children.forEach { c ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onOpenTodo(c.id) },
                    ) {
                        Checkbox(checked = c.done, onCheckedChange = { vm.setDone(c.id, it) })
                        Text(
                            c.title.ifBlank { stringResource(R.string.untitled) },
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (c.done) TextDecoration.LineThrough else null,
                            color = if (c.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AddChildField(onAdd = { vm.addChild(it) })

                Spacer(Modifier.height(24.dp))
                HorizontalDivider()
                Text(
                    t.completedAt?.let { stringResource(R.string.created_completed_at, formatDateTime(t.createdAt), formatDateTime(it)) }
                        ?: stringResource(R.string.created_at, formatDateTime(t.createdAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }

        if (showDate) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = localToUtcDate(t.dueAt ?: System.currentTimeMillis()),
            )
            DatePickerDialog(
                onDismissRequest = { showDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        showDate = false
                        val picked = state.selectedDateMillis ?: return@TextButton
                        val day = utcDateToLocalMidnight(picked)
                        val firstDate = t.dueAt == null
                        if (firstDate && settings.defaultReminderMinutes != null) ensureNotificationPermission()
                        vm.patch { cur ->
                            val newDue = if (cur.dueHasTime && cur.dueAt != null) {
                                // Keep the time of day.
                                day + (cur.dueAt - startOfDay(cur.dueAt))
                            } else day
                            val reminder = if (cur.dueAt == null) {
                                settings.defaultReminderMinutes?.let { if (cur.dueHasTime) it else 0 }
                            } else cur.reminderMinutes
                            cur.copy(dueAt = newDue, reminderMinutes = reminder)
                        }
                    }) { Text(stringResource(R.string.action_ok)) }
                },
                dismissButton = { TextButton(onClick = { showDate = false }) { Text(stringResource(R.string.action_cancel)) } },
            ) {
                DatePicker(state = state)
            }
        }

        if (showTime) {
            val base = t.dueAt ?: System.currentTimeMillis()
            val cal = Calendar.getInstance().apply { timeInMillis = base }
            val state = rememberTimePickerState(
                initialHour = if (t.dueHasTime) cal.get(Calendar.HOUR_OF_DAY) else 9,
                initialMinute = if (t.dueHasTime) cal.get(Calendar.MINUTE) else 0,
                is24Hour = android.text.format.DateFormat.is24HourFormat(context),
            )
            AlertDialog(
                onDismissRequest = { showTime = false },
                title = { Text(stringResource(R.string.time)) },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(onClick = {
                        showTime = false
                        vm.patch { cur ->
                            val day = startOfDay(cur.dueAt ?: System.currentTimeMillis())
                            val reminder = if (!cur.dueHasTime && cur.reminderMinutes == 0) {
                                settings.defaultReminderMinutes ?: 0
                            } else cur.reminderMinutes
                            cur.copy(
                                dueAt = day + state.hour * 3_600_000L + state.minute * 60_000L,
                                dueHasTime = true,
                                reminderMinutes = reminder,
                            )
                        }
                    }) { Text(stringResource(R.string.action_ok)) }
                },
                dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.action_cancel)) } },
            )
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.delete_todo_title)) },
                text = {
                    Text(stringResource(if (children.isNotEmpty()) R.string.delete_todo_with_children else R.string.delete_todo_text))
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        scope.launch {
                            vm.delete()
                            onBack()
                        }
                    }) { Text(stringResource(R.string.action_delete)) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun transparentFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

@Composable
private fun AddChildField(onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun submit() {
        if (text.isNotBlank()) { onAdd(text.trim()); text = "" }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(12.dp))
        Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        TextField(
            value = text,
            onValueChange = { text = it.replace("\n", "") },
            placeholder = { Text(stringResource(R.string.add_subitem)) },
            singleLine = true,
            colors = transparentFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f),
        )
    }
}
