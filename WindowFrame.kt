package com.superdex.wm

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Bingkai jendela: bilah judul (seret untuk memindah, ketuk dua kali untuk maximize),
 * tombol minimize/maximize/close, dan pegangan resize di kanan, bawah, dan pojok kanan-bawah.
 * Konten aplikasi tetap hidup (state tidak hilang) saat jendela di-minimize.
 */
@Composable
fun WindowFrame(
    win: WindowState,
    wm: WindowManager,
    areaWidthPx: Int,
    areaHeightPx: Int,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val focused = wm.focusedId == win.id

    // Animasi muncul / minimize / maximize
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val visible = appeared && !win.minimized && !win.closing
    val anim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "winVisibility"
    )
    val hidden = (win.minimized || win.closing) && anim < 0.01f

    // Biarkan jendela menyelesaikan animasi keluar sebelum benar-benar dihapus.
    LaunchedEffect(win.closing) {
        if (win.closing) {
            delay(240)
            wm.finishClose(win.id)
        }
    }

    val fullW = areaWidthPx
    val fullH = areaHeightPx
    val wPx = if (win.maximized) fullW else win.w
    val hPx = if (win.maximized) fullH else win.h
    val xPx = if (win.maximized) 0 else win.x
    val yPx = if (win.maximized) 0 else win.y
    val corner = if (win.maximized) 0.dp else 14.dp
    val shape = RoundedCornerShape(corner)

    Box(
        Modifier
            .offset { IntOffset(xPx, yPx) }
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                if (hidden) layout(0, 0) {} else layout(p.width, p.height) { p.place(0, 0) }
            }
            .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
            .graphicsLayer {
                alpha = anim
                val s = 0.92f + 0.08f * anim
                scaleX = s
                scaleY = s
                translationY = (1f - anim) * 40f
            }
            .shadow(if (focused) 18.dp else 6.dp, shape)
            .clip(shape)
            .border(1.dp, if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape)
            .pointerInput(win.id) {
                // Fokuskan jendela pada sentuhan apa pun tanpa menelan event
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (ev.changes.any { it.pressed } && wm.focusedId != win.id) wm.focus(win.id)
                    }
                }
            }
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                TitleBar(win, wm, focused)
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }

        if (!win.maximized) {
            // Resize: sisi kanan
            Box(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(8.dp)
                    .padding(bottom = 20.dp, top = 40.dp)
                    .pointerInput(win.id) {
                        detectDragGestures { c, d -> c.consume(); wm.resizeBy(win, d.x.roundToInt(), 0) }
                    }
            )
            // Resize: sisi bawah
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(8.dp)
                    .padding(end = 20.dp)
                    .pointerInput(win.id) {
                        detectDragGestures { c, d -> c.consume(); wm.resizeBy(win, 0, d.y.roundToInt()) }
                    }
            )
            // Resize: pojok kanan-bawah (dengan ikon pegangan)
            Box(
                Modifier.align(Alignment.BottomEnd).size(28.dp)
                    .pointerInput(win.id) {
                        detectDragGestures { c, d ->
                            c.consume()
                            wm.resizeBy(win, d.x.roundToInt(), d.y.roundToInt())
                        }
                    },
                contentAlignment = Alignment.BottomEnd
            ) {
                Icon(
                    Icons.Default.DragHandle, null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = -45f }
                )
            }
        }
    }
}

@Composable
private fun TitleBar(win: WindowState, wm: WindowManager, focused: Boolean) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(if (focused) cs.surfaceVariant else cs.surfaceVariant.copy(alpha = 0.6f))
            .pointerInput(win.id, win.maximized) {
                if (!win.maximized) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        wm.moveBy(win, drag.x.roundToInt(), drag.y.roundToInt())
                    }
                }
            }
            .pointerInput(win.id) {
                detectTapGestures(onDoubleTap = { wm.toggleMaximize(win.id) })
            }
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(win.app.icon, null, tint = win.app.tint, modifier = Modifier.size(18.dp))
        Text(
            win.app.title,
            color = cs.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp)
        )
        CaptionButton(Icons.Default.Remove, "Minimize", Color.Unspecified) { wm.minimize(win.id) }
        CaptionButton(
            if (win.maximized) Icons.Default.FilterNone else Icons.Default.CropSquare,
            if (win.maximized) "Restore" else "Maximize", Color.Unspecified
        ) { wm.toggleMaximize(win.id) }
        CaptionButton(Icons.Default.Close, "Close", cs.error) { wm.close(win.id) }
    }
}

@Composable
private fun CaptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    hoverTint: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, desc,
            tint = if (hoverTint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else hoverTint,
            modifier = Modifier.size(18.dp)
        )
    }
}
