package com.superdex.data

import android.content.Context
import java.io.File
import java.time.LocalDate

data class CalEvent(val date: LocalDate, val time: String, val title: String)

/** Penyimpanan acara kalender: satu baris per acara "yyyy-MM-dd|HH:mm|judul". */
object CalendarStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "events.txt")

    fun load(ctx: Context): List<CalEvent> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val p = line.split("|", limit = 3)
            if (p.size < 3) return@mapNotNull null
            val d = runCatching { LocalDate.parse(p[0]) }.getOrNull() ?: return@mapNotNull null
            CalEvent(d, p[1], p[2])
        }
    }

    fun save(ctx: Context, events: List<CalEvent>) {
        file(ctx).writeText(events.joinToString("\n") { "${it.date}|${it.time}|${it.title.replace('|', ' ').replace('\n', ' ')}" })
    }
}
