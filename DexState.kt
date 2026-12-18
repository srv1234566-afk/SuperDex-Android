package com.superdex.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** State global desktop: tema, wallpaper, posisi ikon. Disimpan di SharedPreferences. */
class DexState(private val app: Context) {
    private val sp = app.getSharedPreferences("superdex", Context.MODE_PRIVATE)
    private val wallpaperFile get() = File(app.filesDir, "wallpaper.jpg")

    var darkMode by mutableStateOf(sp.getBoolean("dark", true))
        private set
    var wallpaperIndex by mutableIntStateOf(sp.getInt("wp", 0))
        private set
    var useCustomWallpaper by mutableStateOf(sp.getBoolean("wp_custom", false))
        private set
    var customWallpaper by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Posisi ikon desktop dalam sel grid (kolom, baris). */
    val iconCells = mutableStateMapOf<AppId, IntOffset>()

    init {
        loadIcons()
    }

    fun setDark(v: Boolean) {
        darkMode = v
        sp.edit().putBoolean("dark", v).apply()
    }

    fun setWallpaper(index: Int) {
        wallpaperIndex = index
        useCustomWallpaper = false
        sp.edit().putInt("wp", index).putBoolean("wp_custom", false).apply()
    }

    /** Dipanggil sekali saat start untuk memuat wallpaper kustom dari penyimpanan internal. */
    suspend fun loadCustomWallpaper() {
        if (!useCustomWallpaper) return
        val bmp = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(wallpaperFile.absolutePath) }.getOrNull()
        }
        if (bmp != null) customWallpaper = bmp.asImageBitmap() else useCustomWallpaper = false
    }

    /** Menyalin gambar pilihan pengguna ke penyimpanan internal (diperkecil) dan memakainya. */
    suspend fun setWallpaperFromUri(uri: Uri): Boolean {
        val bmp: Bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSide / sample > 2400) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = app.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (decoded != null) {
                    wallpaperFile.outputStream().use { out ->
                        decoded.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                }
                decoded
            }.getOrNull()
        } ?: return false
        customWallpaper = bmp.asImageBitmap()
        useCustomWallpaper = true
        sp.edit().putBoolean("wp_custom", true).apply()
        return true
    }

    // --- Posisi ikon desktop (kolom demi kolom, menyesuaikan ukuran layar) ---
    private var gridRows = 6
    private var gridCols = 2

    private fun loadIcons() {
        val saved = sp.getString("icons", null)
        if (saved.isNullOrBlank()) return
        saved.split(";").forEach { entry ->
            val parts = entry.split(":")
            val id = AppId.fromName(parts[0]) ?: return@forEach
            val xy = parts.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: return@forEach
            if (xy.size == 2) iconCells[id] = IntOffset(xy[0], xy[1])
        }
    }

    /** Dipanggil saat ukuran desktop berubah: ikon di luar grid atau belum punya posisi dipindah ke sel kosong. */
    fun setGrid(rows: Int, cols: Int) {
        gridRows = rows.coerceAtLeast(1)
        gridCols = cols.coerceAtLeast(1)
        var changed = false
        AppId.entries.forEach { id ->
            val c = iconCells[id]
            val bad = c == null || c.x !in 0 until gridCols || c.y !in 0 until gridRows ||
                iconCells.any { (k, v) -> k != id && v == c }
            if (bad) {
                iconCells.remove(id)
                iconCells[id] = firstFreeCell()
                changed = true
            }
        }
        if (changed) saveIcons()
    }

    fun resetIcons() {
        iconCells.clear()
        AppId.entries.forEach { iconCells[it] = firstFreeCell() }
        saveIcons()
    }

    private fun firstFreeCell(): IntOffset {
        for (col in 0 until gridCols) for (row in 0 until gridRows) {
            val c = IntOffset(col, row)
            if (c !in iconCells.values) return c
        }
        return IntOffset(0, 0)
    }

    /** Memindahkan ikon; jika sel tujuan terisi, kedua ikon saling bertukar tempat. */
    fun moveIcon(id: AppId, cell: IntOffset) {
        val old = iconCells[id] ?: return
        val occupant = iconCells.entries.firstOrNull { it.key != id && it.value == cell }?.key
        iconCells[id] = cell
        if (occupant != null) iconCells[occupant] = old
        saveIcons()
    }

    private fun saveIcons() {
        val s = iconCells.entries.joinToString(";") { "${it.key.name}:${it.value.x},${it.value.y}" }
        sp.edit().putString("icons", s).apply()
    }
}
