package ch.rhenosys.docket.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ch.rhenosys.docket.ui.drawing.DrawingScreen
import ch.rhenosys.docket.ui.notes.NoteEditorScreen
import ch.rhenosys.docket.ui.notes.NotesScreen
import ch.rhenosys.docket.ui.settings.SettingsScreen
import ch.rhenosys.docket.ui.todos.TodoDetailScreen
import ch.rhenosys.docket.ui.todos.TodoListScreen
import ch.rhenosys.docket.R
import kotlinx.coroutines.flow.MutableStateFlow

private data class TopDestination(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val topDestinations = listOf(
    TopDestination("todos", R.string.nav_todos, Icons.Outlined.Checklist),
    TopDestination("notes", R.string.nav_notes, Icons.AutoMirrored.Outlined.StickyNote2),
)

/** Pops [entry] only if it is still the current destination, so a double tap cannot pop twice. */
private fun NavHostController.popFrom(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

private fun NavHostController.switchTo(route: String) {
    navigate(route) {
        popUpTo("todos") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun DocketNavHost(openTodo: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val isTopLevel = route == null || topDestinations.any { it.route == route }
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    LaunchedEffect(Unit) {
        openTodo.collect { id ->
            if (id != null) {
                nav.navigate("todo/$id")
                openTodo.value = null
            }
        }
    }

    Row(Modifier.fillMaxSize()) {
        if (wide && isTopLevel) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                topDestinations.forEach { d ->
                    NavigationRailItem(
                        selected = route == d.route,
                        onClick = { nav.switchTo(d.route) },
                        icon = { Icon(d.icon, contentDescription = null) },
                        label = { Text(stringResource(d.label)) },
                    )
                }
            }
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (!wide && isTopLevel) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        topDestinations.forEach { d ->
                            NavigationBarItem(
                                selected = route == d.route,
                                onClick = { nav.switchTo(d.route) },
                                icon = { Icon(d.icon, contentDescription = null) },
                                label = { Text(stringResource(d.label)) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = "todos",
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            ) {
                composable("todos") {
                    TodoListScreen(
                        onOpenTodo = { nav.navigate("todo/$it") },
                        onOpenSettings = { nav.navigate("settings") },
                    )
                }
                composable("notes") {
                    NotesScreen(
                        onOpenNote = { nav.navigate("note/$it") },
                        onOpenSettings = { nav.navigate("settings") },
                    )
                }
                composable("settings") { entry ->
                    SettingsScreen(onBack = { nav.popFrom(entry) })
                }
                composable("todo/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                    TodoDetailScreen(
                        todoId = it.arguments?.getString("id").orEmpty(),
                        onBack = { nav.popFrom(it) },
                        onOpenTodo = { id -> nav.navigate("todo/$id") },
                        onOpenSketch = { id -> nav.navigate("sketch/$id") },
                    )
                }
                composable("note/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                    NoteEditorScreen(
                        noteId = it.arguments?.getString("id").orEmpty(),
                        onBack = { nav.popFrom(it) },
                        onOpenSketch = { id -> nav.navigate("sketch/$id") },
                    )
                }
                composable("sketch/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                    DrawingScreen(
                        sketchId = it.arguments?.getString("id").orEmpty(),
                        onBack = { nav.popFrom(it) },
                    )
                }
            }
        }
    }
}
