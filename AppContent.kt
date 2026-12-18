package com.superdex.apps

import androidx.compose.runtime.Composable
import com.superdex.data.AppId

/** Titik masuk: memetakan [AppId] ke composable aplikasinya. */
@Composable
fun AppContent(app: AppId) {
    when (app) {
        AppId.FILES -> FilesApp()
        AppId.BROWSER -> BrowserApp()
        AppId.NOTES -> NotepadApp()
        AppId.CALCULATOR -> CalculatorApp()
        AppId.GALLERY -> GalleryApp()
        AppId.SETTINGS -> SettingsApp()
        AppId.TERMINAL -> TerminalApp()
        AppId.CALENDAR -> CalendarApp()
    }
}
