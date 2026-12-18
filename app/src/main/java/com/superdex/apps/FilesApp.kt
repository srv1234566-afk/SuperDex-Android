package com.superdex.apps

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.superdex.data.SystemControls
import com.superdex.ui.LocalDex
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TEXT_EXT = setOf("txt", "md", "json", "log", "csv", "xml", "kt", "java", "py", "sh", "gradle", "kts", "properties", "html", "css", "js", "yml", "yaml", "ini", "conf")
private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")

private fun iconFor(f: File): Pair<ImageVector, Color> = when {
    f.isDirectory -> Icons.Default.Folder to Color(0xFFFFC857)
    f.extension.lowercase() in IMAGE_EXT -> Icons.Default.Image to Color(0xFFFF91B5)
    f.extension.lowercase() in TEXT_EXT -> Icons.Default.Description to Color(0xFFB8A5FF)
    f.extension.lowercase() in setOf("mp3", "wav", "ogg", "m4a", "flac") -> Icons.Default.AudioFile to Color(0xFF79D6B0)
    f.extension.lowercase() in setOf("mp4", "mkv", "webm", "3gp") -> Icons.Default.VideoFile to Color(0xFF76C7FF)
    else -> Icons.Default.InsertDriveFile to Color(0xFFB9C7D9)
}

private fun uniqueTarget(dir: File, name: String): File {
    var t = File(dir, name)
    var i = 1
    val base = name.substringBeforeLast('.', name)
    val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
    while (t.exists()) { t = File(dir, "$base (salinan${if (i > 1) " $i" else ""})$ext"); i++ }
    return t
}

private enum class Dlg { NONE, NEW_FOLDER, NEW_FILE, RENAME, DELETE }

@Composable
fun FilesApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val appRoot = remember { ctx.getExternalFilesDir(null) ?: ctx.filesDir }
    val internalRoot = remember { ctx.filesDir }
    val sharedRoot = remember { Environment.getExternalStorageDirectory() }

    var cwd by remember { mutableStateOf(appRoot) }
    var refresh by remember { mutableIntStateOf(0) }
    var showHidden by remember { mutableStateOf(false) }
    var clip by remember { mutableStateOf<File?>(null) }
    var clipCut by remember { mutableStateOf(false) }
    var dlg by remember { mutableStateOf(Dlg.NONE) }
    var target by remember { mutableStateOf<File?>(null) }
    var nameInput by remember { mutableStateOf("") }

    val hasShared = remember(env.resumeTick, refresh) { SystemControls.hasSharedStorageAccess(ctx) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    fun requestShared() {
        if (Build.VERSION.SDK_INT >= 30) SystemControls.openAllFilesAccess(ctx)
        else permLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
    }

    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    val entries = remember(cwd, refresh, showHidden, hasShared) {
        cwd.listFiles()
            ?.filter { showHidden || !it.name.startsWith(".") }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    fun openFile(f: File) {
        val ext = f.extension.lowercase()
        if (ext in TEXT_EXT && f.length() <= 1_000_000L) { env.openInNotepad(f); return }
        try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            ctx.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Buka dengan"
                )
            )
        } catch (e: ActivityNotFoundException) {
            toast("Tidak ada aplikasi untuk membuka berkas ini")
        } catch (e: IllegalArgumentException) {
            toast("Berkas ini tidak dapat dibagikan ke aplikasi lain")
        }
    }

    fun paste() {
        val src = clip ?: return
        if (!src.exists()) { toast("Berkas sumber sudah tidak ada"); clip = null; return }
        if (src.isDirectory && cwd.absolutePath.startsWith(src.absolutePath)) {
            toast("Tidak bisa menempel folder ke dalam dirinya sendiri"); return
        }
        val dest = if (clipCut && src.parentFile == cwd) src else uniqueTarget(cwd, src.name)
        val ok = runCatching {
            if (clipCut) {
                if (dest != src && !src.renameTo(dest)) { src.copyRecursively(dest, false); src.deleteRecursively() }
                true
            } else src.copyRecursively(dest, false)
        }.getOrDefault(false)
        toast(if (ok) "Selesai" else "Gagal menempel")
        if (clipCut) clip = null
        refresh++
    }

    Column(Modifier.fillMaxSize()) {
        // Lokasi + aksi
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(cwd.absolutePath.startsWith(appRoot.absolutePath), { cwd = appRoot },
                { Text("Penyimpanan aplikasi") }, leadingIcon = { Icon(Icons.Default.PhoneAndroid, null, Modifier.size(16.dp)) })
            Spacer(Modifier.width(6.dp))
            FilterChip(cwd.absolutePath.startsWith(sharedRoot.absolutePath) && !cwd.absolutePath.startsWith(appRoot.absolutePath),
                { if (hasShared) cwd = sharedRoot else requestShared() },
                { Text("Penyimpanan bersama") }, leadingIcon = { Icon(Icons.Default.SdStorage, null, Modifier.size(16.dp)) })
            Spacer(Modifier.width(6.dp))
            FilterChip(cwd.absolutePath.startsWith(internalRoot.absolutePath), { cwd = internalRoot },
                { Text("Internal") }, leadingIcon = { Icon(Icons.Default.Lock, null, Modifier.size(16.dp)) })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { cwd.parentFile?.let { if (it.canRead()) cwd = it } }, enabled = cwd.parentFile?.canRead() == true) {
                Icon(Icons.Default.ArrowUpward, "Naik satu folder")
            }
            Text(
                cwd.absolutePath, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { nameInput = ""; dlg = Dlg.NEW_FOLDER }) { Icon(Icons.Default.CreateNewFolder, "Folder baru") }
            IconButton(onClick = { nameInput = ""; dlg = Dlg.NEW_FILE }) { Icon(Icons.Default.NoteAdd, "Berkas baru") }
            IconButton(onClick = ::paste, enabled = clip != null) { Icon(Icons.Default.ContentPaste, "Tempel") }
            IconButton(onClick = { showHidden = !showHidden }) {
                Icon(if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Tampilkan berkas tersembunyi")
            }
            IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, "Muat ulang") }
        }
        HorizontalDivider()

        when {
            entries == null -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.FolderOff, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Folder ini tidak bisa dibaca.", color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Penyimpanan bersama membutuhkan izin akses berkas.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = ::requestShared) { Text("Beri izin") }
                    OutlinedButton(onClick = { cwd = appRoot }) { Text("Ke penyimpanan aplikasi") }
                }
            }
            entries.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.FolderOpen, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Folder kosong", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Gunakan tombol di atas untuk membuat folder atau berkas.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(entries, key = { it.absolutePath }) { f ->
                    FileRow(
                        f,
                        onClick = { if (f.isDirectory) { if (f.canRead()) cwd = f else toast("Tidak bisa membuka folder") } else openFile(f) },
                        onCopy = { clip = f; clipCut = false; toast("Disalin: ${f.name}") },
                        onCut = { clip = f; clipCut = true; toast("Dipotong: ${f.name}") },
                        onRename = { target = f; nameInput = f.name; dlg = Dlg.RENAME },
                        onDelete = { target = f; dlg = Dlg.DELETE },
                        onOpenWith = { openFile(f) }
                    )
                }
            }
        }
    }

    // ---- Dialog ----
    fun validName(n: String) = n.isNotBlank() && !n.contains('/') && n != "." && n != ".."

    when (dlg) {
        Dlg.NEW_FOLDER, Dlg.NEW_FILE, Dlg.RENAME -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            title = { Text(when (dlg) { Dlg.NEW_FOLDER -> "Folder baru"; Dlg.NEW_FILE -> "Berkas baru"; else -> "Ganti nama" }) },
            text = {
                OutlinedTextField(nameInput, { nameInput = it }, singleLine = true, label = { Text("Nama") })
            },
            confirmButton = {
                TextButton(enabled = validName(nameInput), onClick = {
                    val name = nameInput.trim()
                    val ok = runCatching {
                        when (dlg) {
                            Dlg.NEW_FOLDER -> File(cwd, name).let { !it.exists() && it.mkdirs() }
                            Dlg.NEW_FILE -> File(cwd, name).let { !it.exists() && it.createNewFile() }
                            else -> target?.let { t -> File(t.parentFile, name).let { !it.exists() && t.renameTo(it) } } ?: false
                        }
                    }.getOrDefault(false)
                    toast(if (ok) "Berhasil" else "Gagal (nama sudah ada atau tidak ada izin)")
                    dlg = Dlg.NONE; refresh++
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { dlg = Dlg.NONE }) { Text("Batal") } }
        )
        Dlg.DELETE -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            title = { Text("Hapus?") },
            text = { Text("\"${target?.name}\" akan dihapus permanen${if (target?.isDirectory == true) " beserta isinya" else ""}.") },
            confirmButton = {
                TextButton(onClick = {
                    val ok = target?.let { runCatching { it.deleteRecursively() }.getOrDefault(false) } ?: false
                    if (clip == target) clip = null
                    toast(if (ok) "Dihapus" else "Gagal menghapus")
                    dlg = Dlg.NONE; refresh++
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dlg = Dlg.NONE }) { Text("Batal") } }
        )
        Dlg.NONE -> {}
    }
}

@Composable
private fun FileRow(
    f: File, onClick: () -> Unit, onCopy: () -> Unit, onCut: () -> Unit,
    onRename: () -> Unit, onDelete: () -> Unit, onOpenWith: () -> Unit
) {
    val ctx = LocalDex.current.activity
    val cs = MaterialTheme.colorScheme
    val (icon, tint) = iconFor(f)
    var menu by remember { mutableStateOf(false) }
    val sub = remember(f.absolutePath, f.lastModified()) {
        val date = SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date(f.lastModified()))
        if (f.isDirectory) "${f.list()?.size ?: 0} item • $date" else "${Formatter.formatShortFileSize(ctx, f.length())} • $date"
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface, fontSize = 14.sp)
            Text(sub, fontSize = 11.sp, color = cs.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
            DropdownMenu(menu, { menu = false }) {
                if (!f.isDirectory) DropdownMenuItem({ Text("Buka") }, { menu = false; onOpenWith() })
                DropdownMenuItem({ Text("Salin") }, { menu = false; onCopy() })
                DropdownMenuItem({ Text("Potong") }, { menu = false; onCut() })
                DropdownMenuItem({ Text("Ganti nama") }, { menu = false; onRename() })
                DropdownMenuItem({ Text("Hapus", color = cs.error) }, { menu = false; onDelete() })
            }
        }
    }
}
