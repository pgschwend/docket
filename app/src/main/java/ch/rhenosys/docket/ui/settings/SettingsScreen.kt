package ch.rhenosys.docket.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.rhenosys.docket.R
import ch.rhenosys.docket.BuildConfigInfo
import ch.rhenosys.docket.data.LightTint
import ch.rhenosys.docket.data.ThemeMode
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.ui.common.ReminderOptions
import ch.rhenosys.docket.ui.common.reminderLabel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Re-read permission states whenever the screen becomes visible again.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val canNotify = remember(refresh) { graph.reminders.canPostNotifications() }
    val canExact = remember(refresh) { graph.reminders.canScheduleExact() }

    var reminderMenu by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val msg = runCatching { graph.backup.export(uri) }
                .fold({ context.getString(R.string.backup_done, it.todos, it.notes, it.sketches) }, { context.getString(R.string.error_msg, it.message) })
            busy = false
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Section(stringResource(R.string.appearance))
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ThemeMode.SYSTEM to stringResource(R.string.theme_system), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.DARK to stringResource(R.string.theme_dark)).forEach { (m, label) ->
                        FilterChip(
                            selected = settings.themeMode == m,
                            onClick = { graph.settings.update { it.copy(themeMode = m) } },
                            label = { Text(label) },
                        )
                    }
                }
                Text(stringResource(R.string.light_tint), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(LightTint.GREEN to stringResource(R.string.tint_green), LightTint.BLUE to stringResource(R.string.tint_blue)).forEach { (t, label) ->
                        FilterChip(
                            selected = settings.lightTint == t,
                            onClick = { graph.settings.update { it.copy(lightTint = t) } },
                            label = { Text(label) },
                        )
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Section(stringResource(R.string.drawing_section))
                SwitchRow(
                    title = stringResource(R.string.stylus_only),
                    subtitle = stringResource(R.string.stylus_only_desc),
                    checked = settings.stylusOnly,
                    onChange = { v -> graph.settings.update { it.copy(stylusOnly = v) } },
                )

                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Section(stringResource(R.string.reminders_section))
                Box {
                    SettingRow(
                        title = stringResource(R.string.default_reminder),
                        subtitle = stringResource(R.string.default_reminder_desc, reminderLabel(settings.defaultReminderMinutes)),
                        onClick = { reminderMenu = true },
                    )
                    DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                        ReminderOptions.forEach { o ->
                            DropdownMenuItem(text = { Text(stringResource(o.label)) }, onClick = {
                                reminderMenu = false
                                graph.settings.update { it.copy(defaultReminderMinutes = o.minutes) }
                            })
                        }
                    }
                }
                SettingRow(
                    title = stringResource(R.string.notifications),
                    subtitle = if (canNotify) stringResource(R.string.allowed) else stringResource(R.string.notifications_denied),
                    onClick = {
                        if (!canNotify && Build.VERSION.SDK_INT >= 33) {
                            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    },
                )
                if (!canExact && Build.VERSION.SDK_INT >= 31) {
                    SettingRow(
                        title = stringResource(R.string.exact_reminders),
                        subtitle = stringResource(R.string.exact_denied),
                        onClick = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                            )
                        },
                    )
                }

                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Section(stringResource(R.string.data_section))
                Text(
                    stringResource(R.string.data_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                        exportLauncher.launch("docket-backup-$stamp.zip")
                    }) { Text(stringResource(R.string.create_backup)) }
                    OutlinedButton(enabled = !busy, onClick = {
                        importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }) { Text(stringResource(R.string.restore)) }
                }

                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text(
                    "Docket ${BuildConfigInfo.versionName(context)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp),
                )
            }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.restore_title)) },
            text = { Text(stringResource(R.string.restore_text)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        busy = true
                        val msg = runCatching { graph.backup.import(uri) }
                            .fold({ context.getString(R.string.restore_done, it.todos, it.notes) }, { context.getString(R.string.error_msg, it.message) })
                        busy = false
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }) { Text(stringResource(R.string.replace)) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
