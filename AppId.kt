package com.superdex.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Daftar aplikasi bawaan SuperDex. Urutan = urutan di launcher dan taskbar. */
enum class AppId(val title: String, val icon: ImageVector, val tint: Color) {
    FILES("Files", Icons.Default.Folder, Color(0xFFFFC857)),
    BROWSER("Browser", Icons.Default.Language, Color(0xFF76C7FF)),
    NOTES("Notepad", Icons.Default.EditNote, Color(0xFFB8A5FF)),
    CALCULATOR("Calculator", Icons.Default.Calculate, Color(0xFF79D6B0)),
    GALLERY("Gallery", Icons.Default.PhotoLibrary, Color(0xFFFF91B5)),
    SETTINGS("Settings", Icons.Default.Settings, Color(0xFFB9C7D9)),
    TERMINAL("Terminal", Icons.Default.Terminal, Color(0xFF9CE6A8)),
    CALENDAR("Calendar", Icons.Default.CalendarMonth, Color(0xFFFF9D76));

    companion object {
        fun fromName(n: String): AppId? = entries.firstOrNull { it.name == n }
    }
}
