package com.superdex.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.superdex.data.DexState
import com.superdex.data.NotificationCenter
import com.superdex.wm.WindowManager
import java.io.File

/** Objek lingkungan yang dibagi ke seluruh UI lewat [LocalDex]. */
class DexEnv(
    val activity: ComponentActivity,
    val state: DexState,
    val wm: WindowManager,
    val notifications: NotificationCenter
) {
    /** Berkas teks yang diminta dibuka di Notepad (dari File Manager). */
    var pendingNoteFile by mutableStateOf<File?>(null)

    /** Bertambah setiap Activity kembali ke foreground, agar status sistem dibaca ulang. */
    var resumeTick by mutableIntStateOf(0)

    fun openInNotepad(file: File) {
        pendingNoteFile = file
        wm.open(com.superdex.data.AppId.NOTES)
    }
}

val LocalDex = staticCompositionLocalOf<DexEnv> { error("DexEnv belum disediakan") }
