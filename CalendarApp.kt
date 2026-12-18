package com.superdex.apps

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superdex.data.AppId
import com.superdex.data.CalEvent
import com.superdex.data.CalendarStore
import com.superdex.ui.LocalDex
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val cs = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    val events = remember { mutableStateListOf<CalEvent>().also { it.addAll(CalendarStore.load(ctx)) } }
    var adding by remember { mutableStateOf(false) }

    fun persist() = CalendarStore.save(ctx, events.toList())

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        val grid: @Composable (Modifier) -> Unit = { m ->
            MonthGrid(month, today, selected, events, m,
                onPrev = { month = month.minusMonths(1) },
                onNext = { month = month.plusMonths(1) },
                onToday = { month = YearMonth.from(today); selected = today },
                onSelect = { selected = it; if (YearMonth.from(it) != month) month = YearMonth.from(it) })
        }
        val list: @Composable (Modifier) -> Unit = { m ->
            DayEvents(selected, events.filter { it.date == selected }.sortedBy { it.time }, m,
                onAdd = { adding = true },
                onDelete = { events.remove(it); persist() })
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                grid(Modifier.weight(1.3f).fillMaxHeight())
                VerticalDivider()
                list(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                grid(Modifier.weight(1.2f).fillMaxWidth())
                HorizontalDivider()
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    if (adding) {
        var title by remember { mutableStateOf("") }
        var h by remember { mutableIntStateOf(9) }
        var min by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Acara baru • ${selected.dayOfMonth} ${selected.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${selected.year}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Judul") })
                    OutlinedButton(onClick = {
                        TimePickerDialog(ctx, { _, hh, mm -> h = hh; min = mm }, h, min, true).show()
                    }) {
                        Icon(Icons.Default.Schedule, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text("Jam %02d:%02d".format(h, min))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank(), onClick = {
                    val t = "%02d:%02d".format(h, min)
                    events.add(CalEvent(selected, t, title.trim()))
                    persist()
                    env.notifications.post("Acara ditambahkan", "${title.trim()} • $selected $t", AppId.CALENDAR)
                    adding = false
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth, today: LocalDate, selected: LocalDate, events: List<CalEvent>, modifier: Modifier,
    onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit, onSelect: (LocalDate) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val eventDays = remember(events.toList(), month) {
        events.filter { YearMonth.from(it.date) == month }.map { it.date }.toSet()
    }
    Column(modifier.padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev) { Icon(Icons.Default.ChevronLeft, "Bulan sebelumnya") }
            Text(
                "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}",
                fontWeight = FontWeight.Bold, fontSize = 17.sp, color = cs.onSurface,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, "Bulan berikutnya") }
            TextButton(onClick = onToday) { Text("Hari ini") }
        }
        Row(Modifier.fillMaxWidth()) {
            // Minggu dimulai hari Senin
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.SHORT, Locale.getDefault()), fontSize = 11.sp,
                    color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
            }
        }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (week in 0 until 6) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (col in 0 until 7) {
                        val dayNum = week * 7 + col - lead + 1
                        if (dayNum < 1 || dayNum > month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val date = month.atDay(dayNum)
                            val isToday = date == today
                            val isSel = date == selected
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) cs.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                                    .border(if (isSel) 1.5.dp else 0.dp, if (isSel) cs.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { onSelect(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape)
                                        .background(if (isToday) cs.primary else androidx.compose.ui.graphics.Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$dayNum", fontSize = 13.sp,
                                        color = if (isToday) cs.onPrimary else cs.onSurface,
                                        fontWeight = if (isToday || isSel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                                if (date in eventDays) {
                                    Box(
                                        Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp)
                                            .clip(CircleShape).background(cs.secondary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayEvents(date: LocalDate, list: List<CalEvent>, modifier: Modifier, onAdd: () -> Unit, onDelete: (CalEvent) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())}, ${date.dayOfMonth} " +
                        "${date.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${date.year}",
                    fontWeight = FontWeight.Bold, color = cs.onSurface
                )
                Text(if (list.isEmpty()) "Tidak ada acara" else "${list.size} acara", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            FilledTonalButton(onClick = onAdd) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Acara")
            }
        }
        Spacer(Modifier.height(8.dp))
        if (list.isEmpty()) {
            Text("Ketuk “Acara” untuk menambahkan jadwal pada tanggal ini.", fontSize = 13.sp, color = cs.onSurfaceVariant)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list) { e ->
                    Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant) {
                        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(e.time, fontWeight = FontWeight.Bold, color = cs.primary, fontSize = 14.sp)
                            Text(e.title, color = cs.onSurface, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                            IconButton(onClick = { onDelete(e) }) { Icon(Icons.Default.Delete, "Hapus acara", tint = cs.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}
