package com.superdex.apps

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superdex.data.SystemControls
import com.superdex.ui.LocalDex
import com.superdex.ui.Wallpapers
import kotlinx.coroutines.launch

private val SHORTCUTS = listOf(
    "Ctrl + Spasi" to "Buka / tutup launcher",
    "Alt + Tab" to "Beralih jendela",
    "Alt + F4" to "Tutup jendela aktif",
    "Meta + ↑" to "Maximize / restore jendela aktif",
    "Meta + ↓" to "Minimize jendela aktif",
    "Meta + D" to "Tampilkan desktop",
    "Meta + E" to "Buka Files",
    "Ctrl + Alt + T" to "Buka Terminal",
    "Ctrl + Alt + N" to "Pusat notifikasi",
    "Ctrl + Alt + Q" to "Quick Settings",
    "Esc" to "Tutup panel"
)

@Composable
fun SettingsApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val st = env.state
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val cfg = LocalConfiguration.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = st.setWallpaperFromUri(uri)
            Toast.makeText(ctx, if (ok) "Wallpaper diganti" else "Gagal memakai gambar ini", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("Tampilan")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mode gelap", color = cs.onSurface)
                Text("Berlaku untuk seluruh desktop dan aplikasi", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            Switch(checked = st.darkMode, onCheckedChange = { st.setDark(it) })
        }
        Text("Wallpaper", color = cs.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Wallpapers.forEachIndexed { i, wp ->
                val sel = !st.useCustomWallpaper && st.wallpaperIndex == i
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(10.dp))
                            .background(wp.brush(st.darkMode))
                            .border(if (sel) 3.dp else 1.dp, if (sel) cs.primary else cs.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable { st.setWallpaper(i) }
                    )
                    Text(wp.name, fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("Pilih gambar sendiri")
            }
            if (st.useCustomWallpaper) OutlinedButton(onClick = { st.setWallpaper(st.wallpaperIndex) }) { Text("Kembali ke bawaan") }
        }
        OutlinedButton(onClick = { st.resetIcons() }) { Text("Rapikan ikon desktop") }

        HorizontalDivider()
        Section("Layar & monitor eksternal")
        val dm = remember { ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager }
        val displays = remember(env.resumeTick, cfg.screenWidthDp, cfg.screenHeightDp) { dm.displays.toList() }
        InfoRow("Area SuperDex", "${cfg.screenWidthDp} × ${cfg.screenHeightDp} dp")
        InfoRow("Kepadatan", "${cfg.densityDpi} dpi")
        InfoRow("Orientasi", if (cfg.screenWidthDp > cfg.screenHeightDp) "Landscape" else "Portrait")
        displays.forEach { d ->
            val mode = d.mode
            InfoRow(
                (if (d.displayId == android.view.Display.DEFAULT_DISPLAY) "Layar utama" else "Layar eksternal") + " #${d.displayId}",
                "${d.name} • ${mode.physicalWidth}×${mode.physicalHeight} @ ${mode.refreshRate.toInt()} Hz"
            )
        }
        Text(
            "Saat perangkat terhubung ke monitor dan mode desktop Android aktif (mis. Samsung DeX, Developer options → " +
                "Enable desktop mode), SuperDex berjalan di layar tersebut dan otomatis menyesuaikan resolusinya. " +
                "SuperDex juga bisa dipilih sebagai aplikasi Home.",
            fontSize = 12.sp, color = cs.onSurfaceVariant
        )

        HorizontalDivider()
        Section("Izin")
        val sharedOk = remember(env.resumeTick) { SystemControls.hasSharedStorageAccess(ctx) }
        val photosOk = remember(env.resumeTick) {
            val p = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES else android.Manifest.permission.READ_EXTERNAL_STORAGE
            ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        InfoRow("Akses berkas (Files)", if (sharedOk) "Diizinkan" else "Belum diizinkan")
        InfoRow("Akses foto (Gallery)", if (photosOk) "Diizinkan" else "Belum diizinkan")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { SystemControls.openAllFilesAccess(ctx) }) { Text("Akses berkas") }
            OutlinedButton(onClick = { SystemControls.openAppSettings(ctx) }) { Text("Izin aplikasi") }
        }

        HorizontalDivider()
        Section("Perangkat")
        val am = remember { ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager }
        val mem = remember(env.resumeTick) { ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) } }
        InfoRow("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
        InfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        InfoRow("RAM", "${Formatter.formatShortFileSize(ctx, mem.availMem)} bebas dari ${Formatter.formatShortFileSize(ctx, mem.totalMem)}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { SystemControls.openWifi(ctx) }) { Text("Wi-Fi") }
            OutlinedButton(onClick = { SystemControls.openBluetooth(ctx) }) { Text("Bluetooth") }
            OutlinedButton(onClick = { SystemControls.openAirplane(ctx) }) { Text("Mode Pesawat") }
        }

        HorizontalDivider()
        Section("Pintasan keyboard")
        SHORTCUTS.forEach { (k, d) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(6.dp), color = cs.surfaceVariant) {
                    Text(k, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Text(d, fontSize = 13.sp, color = cs.onSurface, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Text("Meta = tombol Windows/Command pada keyboard eksternal.", fontSize = 11.sp, color = cs.onSurfaceVariant)

        HorizontalDivider()
        Section("Tentang")
        val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }
        InfoRow("SuperDex", "versi $ver")
        Text("Desktop environment dalam satu aplikasi, bukan pengganti antarmuka sistem Android.", fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun Section(title: String) {
    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(v, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.6f))
    }
}
