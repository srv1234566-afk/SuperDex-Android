package com.superdex.apps

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import com.superdex.data.AppId
import com.superdex.ui.LocalDex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private data class TermLine(val text: String, val kind: Int) // 0 output, 1 perintah, 2 error

private const val TERM_BG = 0xFF0C1118
private val GREEN = Color(0xFF9CE6A8)
private val RED = Color(0xFFFF8A8A)
private val FG = Color(0xFFE3ECF7)

@Composable
fun TerminalApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val scope = rememberCoroutineScope()
    val lines = remember {
        mutableStateListOf(
            TermLine("SuperDex Terminal — shell Android asli (sh) di dalam sandbox aplikasi.", 0),
            TermLine("Ketik 'help' untuk daftar perintah.", 0)
        )
    }
    var cwd by remember { mutableStateOf(ctx.filesDir.canonicalFile) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    var histPos by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(busy) { if (!busy) runCatching { focus.requestFocus() } }
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex) }

    fun out(t: String, kind: Int = 0) { t.trimEnd('\n').split("\n").forEach { lines.add(TermLine(it, kind)) } }

    fun prompt() = "${cwd.name.ifEmpty { "/" }} $"

    suspend fun runShell(cmd: String) {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val p = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(cwd).redirectErrorStream(true).start()
                val sb = StringBuffer()
                val reader = thread(isDaemon = true) {
                    runCatching {
                        p.inputStream.bufferedReader().use { r ->
                            val buf = CharArray(4096)
                            while (true) {
                                val n = r.read(buf)
                                if (n < 0) break
                                if (sb.length < 200_000) sb.append(buf, 0, n)
                            }
                        }
                    }
                }
                val done = p.waitFor(15, TimeUnit.SECONDS)
                if (!done) p.destroyForcibly()
                reader.join(1500)
                (sb.toString()) to (if (done) p.exitValue() else -1)
            }.getOrElse { "Gagal menjalankan: ${it.message}" to 127 }
        }
        if (res.first.isNotBlank()) out(res.first, if (res.second == 0) 0 else 2)
        if (res.second == -1) out("[dihentikan: melewati batas waktu 15 detik]", 2)
    }

    fun resolve(path: String): File {
        val p = when {
            path == "~" || path.isEmpty() -> ctx.filesDir.absolutePath
            path.startsWith("~/") -> ctx.filesDir.absolutePath + path.substring(1)
            else -> path
        }
        return (if (p.startsWith("/")) File(p) else File(cwd, p)).canonicalFile
    }

    fun execute(raw: String) {
        val cmd = raw.trim()
        lines.add(TermLine("${prompt()} $cmd", 1))
        if (cmd.isEmpty()) return
        history.add(cmd); histPos = -1
        val parts = cmd.split(Regex("\\s+"), limit = 2)
        val arg = parts.getOrElse(1) { "" }.trim()
        when (parts[0]) {
            "clear" -> lines.clear()
            "help" -> out(
                "Perintah bawaan:\n" +
                    "  help            tampilkan bantuan\n" +
                    "  clear           bersihkan layar\n" +
                    "  cd <dir>        pindah folder (~ = folder internal aplikasi)\n" +
                    "  pwd             folder saat ini\n" +
                    "  sysinfo         informasi perangkat\n" +
                    "  open <app>      buka aplikasi SuperDex (files, browser, notepad, calculator, gallery, settings, calendar)\n" +
                    "  notify <teks>   kirim ke pusat notifikasi SuperDex\n" +
                    "  exit            tutup Terminal\n" +
                    "Perintah lain (ls, cat, cp, mv, rm, mkdir, echo, ping, df, ps, dst.) dijalankan oleh shell Android asli " +
                    "dengan hak akses aplikasi ini (bukan root)."
            )
            "pwd" -> out(cwd.absolutePath)
            "cd" -> {
                val d = resolve(arg)
                if (d.isDirectory && d.canExecute()) cwd = d else out("cd: $arg: tidak bisa membuka folder", 2)
            }
            "sysinfo" -> out(
                "Perangkat : ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "Android   : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                    "ABI       : ${Build.SUPPORTED_ABIS.joinToString()}\n" +
                    "CPU core  : ${Runtime.getRuntime().availableProcessors()}\n" +
                    "Heap app  : ${Runtime.getRuntime().maxMemory() / (1024 * 1024)} MB maks"
            )
            "open" -> {
                val app = AppId.entries.firstOrNull {
                    it.name.equals(arg, true) || it.title.equals(arg, true) || (arg.equals("notes", true) && it == AppId.NOTES)
                }
                if (app == null) out("open: aplikasi '$arg' tidak dikenal", 2) else { env.wm.open(app); out("Membuka ${app.title}") }
            }
            "notify" -> {
                if (arg.isEmpty()) out("pemakaian: notify <teks>", 2)
                else { env.notifications.post("Dari Terminal", arg, AppId.TERMINAL); out("Notifikasi terkirim") }
            }
            "exit" -> env.wm.windows.firstOrNull { it.app == AppId.TERMINAL }?.let { env.wm.close(it.id) }
            else -> {
                busy = true
                scope.launch { try { runShell(cmd) } finally { busy = false } }
            }
        }
    }

    SelectionContainer {
        Column(Modifier.fillMaxSize().background(Color(TERM_BG)).padding(10.dp)) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                itemsIndexed(lines) { _, l ->
                    Text(
                        l.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp,
                        color = when (l.kind) { 1 -> GREEN; 2 -> RED; else -> FG }
                    )
                }
            }
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (busy) "… " else "${prompt()} ", color = GREEN, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                BasicTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionUp -> {
                                if (history.isNotEmpty()) {
                                    histPos = if (histPos == -1) history.lastIndex else (histPos - 1).coerceAtLeast(0)
                                    input = history[histPos]
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (histPos != -1) {
                                    histPos++
                                    if (histPos > history.lastIndex) { histPos = -1; input = "" } else input = history[histPos]
                                }
                                true
                            }
                            else -> false
                        }
                    },
                    singleLine = true, enabled = !busy,
                    textStyle = TextStyle(color = FG, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    cursorBrush = SolidColor(GREEN),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSend = { val c = input; input = ""; execute(c) })
                )
            }
        }
    }
}
