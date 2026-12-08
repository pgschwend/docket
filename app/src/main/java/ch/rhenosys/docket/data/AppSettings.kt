package ch.rhenosys.docket.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Tint of the light theme. */
enum class LightTint { GREEN, BLUE }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lightTint: LightTint = LightTint.GREEN,
    val showCompleted: Boolean = true,
    val stylusOnly: Boolean = false,
    /** Reminder applied when a due date is set; null = none. */
    val defaultReminderMinutes: Int? = 15,
)

/** Small preference store exposing the settings as a flow. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state.asStateFlow()

    private fun load() = Settings(
        themeMode = runCatching { ThemeMode.valueOf(prefs.getString("themeMode", null)!!) }.getOrDefault(ThemeMode.SYSTEM),
        lightTint = runCatching { LightTint.valueOf(prefs.getString("lightTint", null)!!) }.getOrDefault(LightTint.GREEN),
        showCompleted = prefs.getBoolean("showCompleted", true),
        stylusOnly = prefs.getBoolean("stylusOnly", false),
        defaultReminderMinutes = prefs.getInt("defaultReminderMinutes", 15).takeIf { it >= 0 },
    )

    fun update(block: (Settings) -> Settings) {
        val next = block(state.value)
        prefs.edit()
            .putString("themeMode", next.themeMode.name)
            .putString("lightTint", next.lightTint.name)
            .putBoolean("showCompleted", next.showCompleted)
            .putBoolean("stylusOnly", next.stylusOnly)
            .putInt("defaultReminderMinutes", next.defaultReminderMinutes ?: -1)
            .apply()
        state.value = next
    }
}
