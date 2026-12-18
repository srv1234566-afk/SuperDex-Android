package com.superdex.wm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.superdex.data.AppId
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Satu jendela aplikasi. Semua ukuran dalam piksel. */
class WindowState(val id: Int, val app: AppId, x: Int, y: Int, w: Int, h: Int) {
    var x by mutableIntStateOf(x)
    var y by mutableIntStateOf(y)
    var w by mutableIntStateOf(w)
    var h by mutableIntStateOf(h)
    var minimized by mutableStateOf(false)
    var maximized by mutableStateOf(false)
    var closing by mutableStateOf(false)
}

/**
 * Window manager internal. Urutan di [windows] = urutan z (elemen terakhir paling depan).
 * Satu jendela per aplikasi; membuka aplikasi yang sudah terbuka akan memfokuskannya.
 */
class WindowManager {
    val windows = mutableStateListOf<WindowState>()
    var focusedId by mutableIntStateOf(-1)
        private set

    private var nextId = 1
    private var deskW = 0
    private var deskH = 0
    private var density = 1f
    private var compact = false

    val minW get() = (320 * density).toInt()
    val minH get() = (240 * density).toInt()

    /**
     * Dipanggil setiap kali area aplikasi berubah (rotasi, resize window, split screen,
     * atau desktop/windowing pada layar eksternal). Ukuran jendela disimpan dalam px,
     * sehingga saat density/ukuran layar berubah kita konversi lewat dp dan tata ulang
     * posisi serta ukuran agar jendela tidak tertinggal dengan ukuran layar sebelumnya.
     */
    fun updateMetrics(widthPx: Int, heightPx: Int, density: Float, compact: Boolean) {
        if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return

        val oldWidth = deskW
        val oldHeight = deskH
        val oldDensity = this.density.coerceAtLeast(0.1f)

        if (oldWidth > 0 && oldHeight > 0 &&
            (oldWidth != widthPx || oldHeight != heightPx || oldDensity != density)
        ) {
            val oldAreaDp = (oldWidth / oldDensity) * (oldHeight / oldDensity)
            val newAreaDp = (widthPx / density) * (heightPx / density)
            val scale = if (oldAreaDp > 0f && newAreaDp > 0f) {
                sqrt(newAreaDp / oldAreaDp).coerceIn(0.70f, 1.75f)
            } else 1f

            windows.filterNot { it.maximized || it.closing }.forEach { win ->
                val centerXRatio = (win.x + win.w / 2f) / oldWidth.toFloat()
                val centerYRatio = (win.y + win.h / 2f) / oldHeight.toFloat()
                val minWidth = minOf((320f * density).roundToInt(), widthPx)
                val minHeight = minOf((240f * density).roundToInt(), heightPx)

                win.w = (win.w / oldDensity * density * scale)
                    .roundToInt().coerceIn(minWidth, widthPx)
                win.h = (win.h / oldDensity * density * scale)
                    .roundToInt().coerceIn(minHeight, heightPx)
                win.x = (centerXRatio * widthPx - win.w / 2f).roundToInt()
                win.y = (centerYRatio * heightPx - win.h / 2f).roundToInt()
            }
        }

        deskW = widthPx
        deskH = heightPx
        this.density = density
        this.compact = compact
        windows.forEach { clamp(it) }
    }

    fun open(app: AppId) {
        val existing = windows.firstOrNull { it.app == app }
        if (existing != null) { focus(existing.id); return }
        val dp = density
        val w = (deskW * 0.62f).toInt().coerceIn(minOf((420 * dp).toInt(), deskW), maxOf(minOf((900 * dp).toInt(), deskW), 1))
        val h = (deskH * 0.74f).toInt().coerceIn(minOf((360 * dp).toInt(), deskH), maxOf(minOf((680 * dp).toInt(), deskH), 1))
        val step = (windows.size % 6) * (30 * dp).toInt()
        val x = ((deskW - w) / 2 - (60 * dp).toInt() + step).coerceIn(0, maxOf(0, deskW - w))
        val y = ((deskH - h) / 4 + step).coerceIn(0, maxOf(0, deskH - h))
        val win = WindowState(nextId++, app, x, y, w, h)
        if (compact) win.maximized = true
        windows.add(win)
        focusedId = win.id
    }

    fun focus(id: Int) {
        val win = windows.firstOrNull { it.id == id && !it.closing } ?: return
        win.minimized = false
        if (windows.last() !== win) {
            windows.remove(win)
            windows.add(win)
        }
        focusedId = id
    }

    /** Mulai animasi tutup; jendela dihapus setelah animasi selesai di WindowFrame. */
    fun close(id: Int) {
        val win = windows.firstOrNull { it.id == id } ?: return
        if (win.closing) return
        win.closing = true
        if (focusedId == id) focusTopVisible()
    }

    /** Dipanggil oleh WindowFrame setelah animasi tutup selesai. */
    fun finishClose(id: Int) {
        windows.removeAll { it.id == id }
        if (focusedId == id || windows.none { it.id == focusedId && !it.minimized && !it.closing }) {
            focusTopVisible()
        }
    }

    fun minimize(id: Int) {
        windows.firstOrNull { it.id == id && !it.closing }?.minimized = true
        if (focusedId == id) focusTopVisible()
    }

    fun toggleMaximize(id: Int) {
        val win = windows.firstOrNull { it.id == id && !it.closing } ?: return
        win.maximized = !win.maximized
        if (!win.maximized) clamp(win)
        focus(id)
    }

    /** Klik ikon di taskbar: buka / fokus / minimize. */
    fun toggleFromTaskbar(app: AppId) {
        val win = windows.firstOrNull { it.app == app && !it.closing }
        when {
            win == null -> open(app)
            win.minimized -> focus(win.id)
            focusedId == win.id -> minimize(win.id)
            else -> focus(win.id)
        }
    }

    /** Alt+Tab: bawa jendela paling belakang ke depan. */
    fun cycle() {
        if (windows.size < 2) return
        focus(windows.first().id)
    }

    fun showDesktop() {
        windows.forEach { it.minimized = true }
        focusedId = -1
    }

    fun closeFocused() {
        if (focusedId != -1) close(focusedId)
    }

    fun minimizeFocused() {
        if (focusedId != -1) minimize(focusedId)
    }

    fun toggleMaximizeFocused() {
        if (focusedId != -1) toggleMaximize(focusedId)
    }

    fun moveBy(win: WindowState, dx: Int, dy: Int) {
        val keep = (120 * density).toInt()
        win.x = (win.x + dx).coerceIn(-(win.w - keep), maxOf(-(win.w - keep), deskW - keep))
        win.y = (win.y + dy).coerceIn(0, maxOf(0, deskH - (40 * density).toInt()))
    }

    fun resizeBy(win: WindowState, dw: Int, dh: Int) {
        if (dw != 0) win.w = (win.w + dw).coerceIn(minOf(minW, deskW), maxOf(deskW - maxOf(win.x, 0), minOf(minW, deskW)))
        if (dh != 0) win.h = (win.h + dh).coerceIn(minOf(minH, deskH), maxOf(deskH - win.y, minOf(minH, deskH)))
    }

    private fun clamp(win: WindowState) {
        if (deskW <= 0 || deskH <= 0) return
        win.w = win.w.coerceAtMost(deskW)
        win.h = win.h.coerceAtMost(deskH)
        win.x = win.x.coerceIn(0, maxOf(0, deskW - win.w))
        win.y = win.y.coerceIn(0, maxOf(0, deskH - win.h))
    }

    private fun focusTopVisible() {
        focusedId = windows.lastOrNull { !it.minimized && !it.closing }?.id ?: -1
    }
}
