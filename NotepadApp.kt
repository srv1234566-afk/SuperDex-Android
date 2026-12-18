package com.superdex.apps

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superdex.ui.LocalDex
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_BYTES = 1_000_000L

private fun readSafe(f: File): String? =
    if (!f.exists()) "" else if (f.length() > MAX_BYTES) null else runCatching { f.readText() }.getOrNull()

private fun listNotes(dir: File): List<File> =
    dir.listFiles { x -> x.isFile && x.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() } ?: emptyList()

private fun titleOf(f: File): String {
    val line = runCatching {
        f.bufferedReader().use { r -> r.readLine()?.trim().orEmpty() }
    }.getOrDefault("")
    return line.ifEmpty { "(catatan kosong)" }.take(60)
}

@Composable
fun NotepadApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val dir = remember { File(ctx.filesDir, "notes").apply { mkdirs() } }
    var files by remember { mutableStateOf(listNotes(dir)) }
    var current by remember { mutableStateOf<File?>(null) }
    var text by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf("") }
    var showList by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("") }

    fun open(f: File) {
        val content = readSafe(f)
        if (content == null) {
            Toast.makeText(ctx, "Berkas terlalu besar untuk Notepad (maks 1 MB)", Toast.LENGTH_SHORT).show()
            return
        }
        current = f; text = content; saved = content; status = ""
        showList = false
    }

    fun newNote(initial: String = "") {
        val f = File(dir, "note_${System.currentTimeMillis()}.txt")
        runCatching { f.writeText(initial) }
        files = listNotes(dir)
        current = f; text = initial; saved = initial; showList = false
    }

    fun delete(f: File) {
        f.delete()
        files = listNotes(dir)
        if (current == f) {
            current = null; text = ""; saved = ""
            val next = files.firstOrNull()
            if (next != null) open(next) else newNote()
        }
    }

    LaunchedEffect(Unit) {
        if (files.isEmpty()) newNote("Selamat datang di Notepad SuperDex!\nCatatan tersimpan otomatis.")
        else if (current == null && env.pendingNoteFile == null) open(files.first())
    }
    LaunchedEffect(env.pendingNoteFile) {
        env.pendingNoteFile?.let { open(it); env.pendingNoteFile = null }
    }
    // Simpan otomatis setelah berhenti mengetik
    LaunchedEffect(text, current) {
        val f = current ?: return@LaunchedEffect
        if (text == saved) return@LaunchedEffect
        status = "Menyimpan…"
        delay(500)
        val ok = runCatching { f.writeText(text) }.isSuccess
        if (ok) { saved = text; status = "Tersimpan"; files = listNotes(dir) } else status = "Gagal menyimpan"
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 520.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                NoteList(files, current, Modifier.width(210.dp).fillMaxHeight(), ::open, { newNote() }, ::delete)
                VerticalDivider()
                Editor(current, text, status, { text = it }, null, Modifier.weight(1f).fillMaxHeight())
            }
        } else if (showList) {
            NoteList(files, current, Modifier.fillMaxSize(), ::open, { newNote() }, ::delete)
        } else {
            Editor(current, text, status, { text = it }, { showList = true }, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun NoteList(
    files: List<File>, current: File?, modifier: Modifier,
    onOpen: (File) -> Unit, onNew: () -> Unit, onDelete: (File) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Catatan", fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
            FilledTonalIconButton(onClick = onNew) { Icon(Icons.Default.Add, "Catatan baru") }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(files, key = { it.absolutePath }) { f ->
                val sel = f == current
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (sel) cs.primary.copy(alpha = 0.15f) else Color.Transparent)
                        .clickable { onOpen(f) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(titleOf(f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface, fontSize = 14.sp)
                        Text(
                            SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(f.lastModified())),
                            fontSize = 11.sp, color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDelete(f) }) { Icon(Icons.Default.Delete, "Hapus", tint = cs.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun Editor(
    file: File?, text: String, status: String, onChange: (String) -> Unit,
    onBack: (() -> Unit)?, modifier: Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Kembali ke daftar") }
            Text(
                file?.name ?: "", fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Text(status, fontSize = 12.sp, color = cs.primary)
        }
        TextField(
            value = text, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().weight(1f),
            placeholder = { Text("Mulai menulis…") },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
            )
        )
        val words = remember(text) { text.trim().split(Regex("\\s+")).count { it.isNotEmpty() } }
        Text(
            "$words kata • ${text.length} karakter", fontSize = 11.sp, color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}
