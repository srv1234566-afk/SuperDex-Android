package com.superdex.data

import androidx.compose.runtime.mutableStateListOf

data class DexNotification(
    val id: Long,
    val title: String,
    val text: String,
    val time: Long,
    val app: AppId?
)

/**
 * Pusat notifikasi internal SuperDex. Android tidak mengizinkan aplikasi biasa
 * membaca notifikasi aplikasi lain tanpa NotificationListenerService, jadi pusat ini
 * menampilkan peristiwa dari SuperDex sendiri (pengingat kalender, catatan tersimpan, dll.).
 */
class NotificationCenter {
    val items = mutableStateListOf<DexNotification>()
    private var counter = 0L

    fun post(title: String, text: String, app: AppId? = null) {
        items.add(0, DexNotification(++counter, title, text, System.currentTimeMillis(), app))
        while (items.size > 50) items.removeAt(items.lastIndex)
    }

    fun dismiss(id: Long) {
        items.removeAll { it.id == id }
    }

    fun clear() = items.clear()
}
