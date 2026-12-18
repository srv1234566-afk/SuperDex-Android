package com.superdex.ui

import android.app.ActivityOptions
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import com.superdex.apps.AppContent
import com.superdex.data.AppId
import com.superdex.data.CalendarStore
import com.superdex.data.DexNotification
import com.superdex.data.InstalledAndroidApp
import com.superdex.data.SystemControls
import com.superdex.data.queryInstalledAndroidApps
import com.superdex.wm.WindowFrame
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
private val TASKBAR_HEIGHT = 56.dp
private val PINNED = listOf(AppId.FILES, AppId.BROWSER, AppId.NOTES, AppId.TERMINAL)

private enum class Panel { NONE, LAUNCHER, QUICK, NOTIFS }

@Composable
fun DexRoot(env: DexEnv) {
    val st = env.state
    DexTheme(st.darkMode) {
        CompositionLocalProvider(LocalDex provides env) {
            Box(Modifier.fillMaxSize()) {
                WallpaperLayer()
                BoxWithConstraints(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                ) {
                    Desktop(env, maxWidth, maxHeight)
                }
            }
        }
    }
}

@Composable
private fun WallpaperLayer() {
    val st = LocalDex.current.state
    val custom = st.customWallpaper
    if (st.useCustomWallpaper && custom != null) {
        Image(custom, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (st.darkMode) 0.35f else 0.05f)))
    } else {
        val wp = Wallpapers[st.wallpaperIndex.coerceIn(0, Wallpapers.lastIndex)]
        Box(Modifier.fillMaxSize().background(wp.brush(st.darkMode)))
    }
}

@Composable
private fun Desktop(env: DexEnv, width: Dp, height: Dp) {
    val wm = env.wm
    val st = env.state
    val density = LocalDensity.current
    // BoxWithConstraints memberi ukuran area aktual. Saat layar diputar, di-resize,
    // atau Activity dipindah ke desktop/window mode layar eksternal, ukuran ini berubah.
    val areaH = height - TASKBAR_HEIGHT
    val wPx = with(density) { width.roundToPx() }
    val hPx = with(density) { areaH.roundToPx() }
    val compact = width < 600.dp

    LaunchedEffect(wPx, hPx, density.density, compact) {
        wm.updateMetrics(wPx, hPx, density.density, compact)
    }

    var panel by remember { mutableStateOf(Panel.NONE) }
    fun toggle(p: Panel) { panel = if (panel == p) Panel.NONE else p }

    // Notifikasi awal + pengingat acara kalender hari ini
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        env.notifications.post("Selamat datang di SuperDex", "Ketuk ikon di taskbar atau tekan Ctrl+Spasi untuk membuka launcher.")
        val today = LocalDate.now()
        val todays = runCatching { CalendarStore.load(ctx).filter { it.date == today } }.getOrDefault(emptyList())
        todays.sortedBy { it.time }.forEach {
            env.notifications.post("Acara hari ini • ${it.time}", it.title, AppId.CALENDAR)
        }
    }

    BackHandler(enabled = panel != Panel.NONE) { panel = Panel.NONE }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    val keyHandler: (KeyEvent) -> Boolean = handler@{ e ->
        if (e.type != KeyEventType.KeyDown) return@handler false
        val alt = e.isAltPressed
        val ctrl = e.isCtrlPressed
        val meta = e.isMetaPressed
        when {
            alt && e.key == Key.Tab -> wm.cycle()
            alt && e.key == Key.F4 -> wm.closeFocused()
            ctrl && e.key == Key.Spacebar -> toggle(Panel.LAUNCHER)
            ctrl && alt && e.key == Key.T -> { wm.open(AppId.TERMINAL); panel = Panel.NONE }
            ctrl && alt && e.key == Key.N -> toggle(Panel.NOTIFS)
            ctrl && alt && e.key == Key.Q -> toggle(Panel.QUICK)
            meta && e.key == Key.D -> wm.showDesktop()
            meta && e.key == Key.E -> wm.open(AppId.FILES)
            meta && e.key == Key.DirectionUp -> wm.toggleMaximizeFocused()
            meta && e.key == Key.DirectionDown -> wm.minimizeFocused()
            e.key == Key.Escape && panel != Panel.NONE -> panel = Panel.NONE
            else -> return@handler false
        }
        true
    }

    Box(
        Modifier.fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent(keyHandler)
    ) {
        // ---- Area desktop + jendela ----
        Box(Modifier.fillMaxWidth().height(areaH)) {
            DesktopSurface(env, width, areaH, onBackgroundTap = { panel = Panel.NONE })
            wm.windows.toList().forEach { win ->
                key(win.id) {
                    WindowFrame(win, wm, wPx, hPx) { AppContent(win.app) }
                }
            }
        }

        // ---- Scrim untuk menutup panel ----
        if (panel != Panel.NONE) {
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null
                ) { panel = Panel.NONE }
            )
        }

        // ---- Panel ----
        val panelMaxH = areaH - 16.dp
        AnimatedVisibility(
            visible = panel == Panel.LAUNCHER,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = TASKBAR_HEIGHT + 8.dp),
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 6 } + scaleIn(tween(220), 0.96f),
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 8 } + scaleOut(tween(160), 0.97f)
        ) {
            LauncherPanel(
                modifier = Modifier.width(minOf(440.dp, width - 16.dp)).heightIn(max = minOf(520.dp, panelMaxH)),
                onClose = { panel = Panel.NONE }
            )
        }
        AnimatedVisibility(
            visible = panel == Panel.QUICK,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = TASKBAR_HEIGHT + 8.dp),
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 6 } + scaleIn(tween(220), 0.96f),
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 8 } + scaleOut(tween(160), 0.97f)
        ) {
            QuickSettingsPanel(
                modifier = Modifier.width(minOf(340.dp, width - 16.dp)).heightIn(max = panelMaxH),
                onClose = { panel = Panel.NONE }
            )
        }
        AnimatedVisibility(
            visible = panel == Panel.NOTIFS,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = TASKBAR_HEIGHT + 8.dp),
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 6 } + scaleIn(tween(220), 0.96f),
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 8 } + scaleOut(tween(160), 0.97f)
        ) {
            NotificationPanel(
                modifier = Modifier.width(minOf(360.dp, width - 16.dp)).heightIn(max = panelMaxH),
                onClose = { panel = Panel.NONE }
            )
        }

        // ---- Taskbar ----
        Taskbar(
            compact = compact,
            launcherOpen = panel == Panel.LAUNCHER,
            onLauncher = { toggle(Panel.LAUNCHER) },
            onNotifs = { toggle(Panel.NOTIFS) },
            onQuick = { toggle(Panel.QUICK) },
            onAppClick = { panel = Panel.NONE; wm.toggleFromTaskbar(it) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

// ---------------------------------------------------------------------------
// Permukaan desktop: ikon yang bisa diseret + menu konteks (tekan lama)
// ---------------------------------------------------------------------------
@Composable
private fun DesktopSurface(env: DexEnv, width: Dp, height: Dp, onBackgroundTap: () -> Unit) {
    val st = env.state
    val density = LocalDensity.current
    val cellW = 96.dp
    val cellH = 108.dp
    val pad = 8.dp
    val cols = ((width - pad * 2) / cellW).toInt().coerceAtLeast(1)
    val rows = ((height - pad * 2) / cellH).toInt().coerceAtLeast(1)
    LaunchedEffect(cols, rows) { st.setGrid(rows, cols) }

    var menuAt by remember { mutableStateOf<IntOffset?>(null) }

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(
                onTap = { onBackgroundTap() },
                onLongPress = { menuAt = IntOffset(it.x.roundToInt(), it.y.roundToInt()) }
            )
        }
    ) {
        val cw = with(density) { cellW.roundToPx() }
        val ch = with(density) { cellH.roundToPx() }
        val padPx = with(density) { pad.roundToPx() }
        AppId.entries.forEach { app ->
            val cell = st.iconCells[app] ?: return@forEach
            DesktopIcon(
                app = app, cell = cell, cw = cw, ch = ch, padPx = padPx, cols = cols, rows = rows,
                cellW = cellW, cellH = cellH,
                onOpen = { env.wm.open(app) },
                onDrop = { st.moveIcon(app, it) }
            )
        }

        menuAt?.let { pos ->
            Box(Modifier.offset { pos }) {
                DropdownMenu(expanded = true, onDismissRequest = { menuAt = null }) {
                    DropdownMenuItem(
                        text = { Text("Ganti wallpaper") },
                        leadingIcon = { Icon(Icons.Default.Wallpaper, null) },
                        onClick = {
                            st.setWallpaper((st.wallpaperIndex + 1) % Wallpapers.size); menuAt = null
                        })
                    DropdownMenuItem(
                        text = { Text(if (st.darkMode) "Mode terang" else "Mode gelap") },
                        leadingIcon = { Icon(Icons.Default.Contrast, null) },
                        onClick = { st.setDark(!st.darkMode); menuAt = null })
                    DropdownMenuItem(
                        text = { Text("Rapikan ikon") },
                        leadingIcon = { Icon(Icons.Default.GridView, null) },
                        onClick = { st.resetIcons(); menuAt = null })
                    DropdownMenuItem(
                        text = { Text("Pengaturan") },
                        leadingIcon = { Icon(Icons.Default.Settings, null) },
                        onClick = { env.wm.open(AppId.SETTINGS); menuAt = null })
                }
            }
        }
    }
}

@Composable
private fun DesktopIcon(
    app: AppId, cell: IntOffset, cw: Int, ch: Int, padPx: Int, cols: Int, rows: Int,
    cellW: Dp, cellH: Dp, onOpen: () -> Unit, onDrop: (IntOffset) -> Unit
) {
    val st = LocalDex.current.state
    var drag by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    val labelColor = if (st.useCustomWallpaper || st.darkMode) Color.White else Color(0xFF14233A)

    Column(
        Modifier
            .offset { IntOffset(padPx + cell.x * cw + drag.x.roundToInt(), padPx + cell.y * ch + drag.y.roundToInt()) }
            .size(cellW, cellH)
            .zIndex(if (dragging) 1f else 0f)
            .pointerInput(cell) {
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        val tx = ((cell.x * cw + drag.x) / cw).roundToInt().coerceIn(0, cols - 1)
                        val ty = ((cell.y * ch + drag.y) / ch).roundToInt().coerceIn(0, rows - 1)
                        drag = Offset.Zero
                        dragging = false
                        onDrop(IntOffset(tx, ty))
                    },
                    onDragCancel = { drag = Offset.Zero; dragging = false }
                ) { change, amount -> change.consume(); drag += amount }
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppBadge(app, 56.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            app.title, color = labelColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, fontWeight = FontWeight.Medium,
            style = androidx.compose.ui.text.TextStyle(
                shadow = Shadow(Color.Black.copy(alpha = if (labelColor == Color.White) 0.6f else 0f), Offset(0f, 1f), 4f)
            )
        )
    }
}

/** Ikon aplikasi dengan gaya seragam: kotak membulat bertint + ikon berwarna. */
@Composable
fun AppBadge(app: AppId, size: Dp) {
    val dark = LocalDex.current.state.darkMode
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
            .background(if (dark) Color(0xFF14283F).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.9f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.matchParentSize().background(app.tint.copy(alpha = if (dark) 0.16f else 0.22f))
        )
        Icon(app.icon, app.title, tint = app.tint, modifier = Modifier.size(size * 0.55f))
    }
}

// ---------------------------------------------------------------------------
// Taskbar
// ---------------------------------------------------------------------------
@Composable
private fun Taskbar(
    compact: Boolean,
    launcherOpen: Boolean,
    onLauncher: () -> Unit,
    onNotifs: () -> Unit,
    onQuick: () -> Unit,
    onAppClick: (AppId) -> Unit,
    modifier: Modifier = Modifier
) {
    val env = LocalDex.current
    val wm = env.wm
    val cs = MaterialTheme.colorScheme
    val shown = (PINNED + wm.windows.map { it.app }).distinct()

    Surface(
        modifier = modifier.fillMaxWidth().height(TASKBAR_HEIGHT),
        color = cs.surface.copy(alpha = 0.93f),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TaskButton(launcherOpen, onLauncher) {
                Icon(Icons.Default.GridView, "Launcher", tint = cs.primary, modifier = Modifier.size(24.dp))
            }
            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(cs.outline.copy(alpha = 0.4f)))

            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                shown.forEach { app ->
                    val win = wm.windows.firstOrNull { it.app == app }
                    val isFocused = win != null && !win.minimized && wm.focusedId == win.id
                    val indicatorW by animateDpAsState(if (isFocused) 16.dp else 6.dp, tween(180), label = "ind")
                    Box(
                        Modifier.padding(horizontal = 2.dp).size(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (isFocused) cs.primary.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onAppClick(app) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(app.icon, app.title, tint = app.tint, modifier = Modifier.size(26.dp))
                        if (win != null) {
                            Box(
                                Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                                    .size(indicatorW, 3.dp).clip(CircleShape)
                                    .background(if (win.minimized) cs.outline else cs.primary)
                            )
                        }
                    }
                }
            }

            // Tray
            TaskButton(false, { wm.showDesktop() }) {
                Icon(Icons.Default.DesktopWindows, "Tampilkan desktop", tint = cs.onSurface, modifier = Modifier.size(22.dp))
            }
            TaskButton(false, onNotifs) {
                BadgedBox(badge = {
                    if (env.notifications.items.isNotEmpty()) Badge { Text("${env.notifications.items.size.coerceAtMost(99)}") }
                }) {
                    Icon(Icons.Default.Notifications, "Notifikasi", tint = cs.onSurface, modifier = Modifier.size(22.dp))
                }
            }
            TaskButton(false, onQuick) {
                Icon(Icons.Default.Tune, "Quick settings", tint = cs.onSurface, modifier = Modifier.size(22.dp))
            }
            Clock(compact)
        }
    }
}

@Composable
private fun TaskButton(active: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun Clock(compact: Boolean) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }
    val time = remember(now / 60_000) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
    val date = remember(now / 60_000) {
        SimpleDateFormat(if (compact) "d MMM" else "EEE, d MMM yyyy", Locale.getDefault()).format(Date(now))
    }
    Column(Modifier.padding(start = 6.dp, end = 4.dp), horizontalAlignment = Alignment.End) {
        Text(time, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------
// Panel
// ---------------------------------------------------------------------------
@Composable
private fun PanelSurface(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 8.dp,
        shadowElevation = 20.dp
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun LauncherPanel(modifier: Modifier, onClose: () -> Unit) {
    val env = LocalDex.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var installedApps by remember { mutableStateOf<List<InstalledAndroidApp>>(emptyList()) }

    // Muat ulang daftar ketika launcher dibuka atau tombol refresh ditekan.
    LaunchedEffect(refreshKey) {
        installedApps = runCatching { queryInstalledAndroidApps(context) }.getOrDefault(emptyList())
    }

    val normalizedQuery = query.trim()
    val builtInApps = remember(normalizedQuery) {
        AppId.entries.filter { it.title.contains(normalizedQuery, ignoreCase = true) }
    }
    val externalApps = remember(installedApps, normalizedQuery) {
        installedApps.filter { it.label.contains(normalizedQuery, ignoreCase = true) }
    }

    PanelSurface(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                IconButton(onClick = { refreshKey++ }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Muat ulang aplikasi")
                }
            },
            placeholder = { Text("Cari aplikasi") },
            shape = RoundedCornerShape(16.dp)
        )
        Spacer(Modifier.height(10.dp))

        if (builtInApps.isEmpty() && externalApps.isEmpty()) {
            Text(
                if (normalizedQuery.isBlank()) "Tidak ada aplikasi yang ditemukan"
                else "Tidak ada aplikasi bernama \"$normalizedQuery\"",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(84.dp),
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (builtInApps.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Aplikasi SuperDex",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(builtInApps, key = { "builtin-${it.name}" }) { app ->
                        Column(
                            Modifier.clip(RoundedCornerShape(14.dp))
                                .clickable { env.wm.open(app); onClose() }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AppBadge(app, 52.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                app.title,
                                fontSize = 12.sp,
                                maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurface,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (externalApps.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Aplikasi di HP (${externalApps.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(externalApps, key = { "external-${it.packageName}" }) { app ->
                        ExternalAppTile(app = app) {
                            val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launchIntent == null) {
                                Toast.makeText(context, "Aplikasi ${app.label} tidak bisa dibuka", Toast.LENGTH_SHORT).show()
                            } else {
                                runCatching {
                                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    val launchOptions = ActivityOptions.makeCustomAnimation(
                                        context,
                                        android.R.anim.fade_in,
                                        android.R.anim.fade_out
                                    ).toBundle()
                                    context.startActivity(launchIntent, launchOptions)
                                    onClose()
                                }.onFailure {
                                    Toast.makeText(context, "Gagal membuka ${app.label}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { env.wm.showDesktop(); onClose() }) {
                Icon(Icons.Default.DesktopWindows, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tampilkan desktop")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { env.state.setDark(!env.state.darkMode) }) {
                Icon(
                    if (env.state.darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                    if (env.state.darkMode) "Mode terang" else "Mode gelap"
                )
            }
        }
    }
}

@Composable
private fun ExternalAppTile(app: InstalledAndroidApp, onClick: () -> Unit) {
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon.toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
    }
    Column(
        Modifier.clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = app.label,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(13.dp))
            )
        } else {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Android, contentDescription = app.label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            fontSize = 12.sp,
            maxLines = 1,
            color = MaterialTheme.colorScheme.onSurface,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickSettingsPanel(modifier: Modifier, onClose: () -> Unit) {
    val env = LocalDex.current
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val tick = env.resumeTick

    val wifi = remember(tick) { SystemControls.wifiEnabled(ctx) }
    val bt = remember(tick) { SystemControls.bluetoothEnabled(ctx) }
    val airplane = remember(tick) { SystemControls.airplaneOn(ctx) }
    var volume by remember(tick) { mutableFloatStateOf(SystemControls.volumeFraction(ctx)) }
    var brightness by remember(tick) { mutableFloatStateOf(SystemControls.windowBrightness(env.activity)) }
    val battery = remember(tick) { batteryText(ctx) }

    PanelSurface(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quick Settings", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = cs.onSurface,
                modifier = Modifier.weight(1f))
            if (battery != null) {
                Icon(Icons.Default.BatteryStd, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Text(" $battery", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QsTile(Icons.Default.Wifi, "Wi-Fi", if (wifi) "Aktif • ketuk untuk panel" else "Mati • ketuk untuk panel",
                    wifi, Modifier.weight(1f)) { SystemControls.openWifi(ctx) }
                QsTile(Icons.Default.Bluetooth, "Bluetooth",
                    if (bt == null) "Tidak tersedia" else if (bt) "Aktif • buka pengaturan" else "Mati • buka pengaturan",
                    bt == true, Modifier.weight(1f)) { SystemControls.openBluetooth(ctx) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QsTile(Icons.Default.AirplanemodeActive, "Mode Pesawat",
                    if (airplane) "Aktif • buka pengaturan" else "Mati • buka pengaturan",
                    airplane, Modifier.weight(1f)) { SystemControls.openAirplane(ctx) }
                QsTile(Icons.Default.Contrast, "Mode Gelap", if (env.state.darkMode) "Aktif" else "Mati",
                    env.state.darkMode, Modifier.weight(1f)) { env.state.setDark(!env.state.darkMode) }
            }
            Spacer(Modifier.height(14.dp))
            SliderRow(Icons.Default.BrightnessMedium, "Kecerahan (jendela SuperDex)", brightness) {
                brightness = it; SystemControls.setWindowBrightness(env.activity, it)
            }
            SliderRow(Icons.Default.VolumeUp, "Volume media", volume) {
                volume = it; SystemControls.setVolumeFraction(ctx, it)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Android tidak mengizinkan aplikasi biasa menyalakan/mematikan Wi-Fi, Bluetooth, dan Mode Pesawat secara langsung, " +
                    "jadi tombol tersebut membuka panel pengaturan resmi sistem. Volume dan mode gelap berubah langsung.",
                fontSize = 11.sp, color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QsTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String,
    active: Boolean, modifier: Modifier, onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        color = if (active) cs.primary else cs.surfaceVariant,
        contentColor = if (active) cs.onPrimary else cs.onSurface
    ) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
            Text(sub, fontSize = 10.sp, maxLines = 2, lineHeight = 12.sp)
        }
    }
}

@Composable
private fun SliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: Float, onChange: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(label, fontSize = 12.sp, color = cs.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = cs.onSurface)
            Slider(value = value.coerceIn(0f, 1f), onValueChange = onChange, modifier = Modifier.weight(1f).padding(start = 8.dp))
        }
    }
}

private fun batteryText(ctx: android.content.Context): String? {
    val i = ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val status = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
    val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    return "${level * 100 / scale}%" + if (charging) " ⚡" else ""
}

@Composable
private fun NotificationPanel(modifier: Modifier, onClose: () -> Unit) {
    val env = LocalDex.current
    val cs = MaterialTheme.colorScheme
    val items = env.notifications.items

    PanelSurface(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Notifikasi", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = cs.onSurface,
                modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) TextButton(onClick = { env.notifications.clear() }) { Text("Hapus semua") }
        }
        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.NotificationsNone, null, Modifier.size(40.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Tidak ada notifikasi", color = cs.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { n -> NotifCard(n) { onClose() } }
            }
        }
    }
}

@Composable
private fun NotifCard(n: DexNotification, onOpened: () -> Unit) {
    val env = LocalDex.current
    val cs = MaterialTheme.colorScheme
    val time = remember(n.time) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(n.time)) }
    Surface(
        shape = RoundedCornerShape(14.dp), color = cs.surfaceVariant,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = n.app != null) {
            n.app?.let { env.wm.open(it) }
            env.notifications.dismiss(n.id)
            onOpened()
        }
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(n.app?.icon ?: Icons.Default.Info, null, tint = n.app?.tint ?: cs.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(n.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = cs.onSurface)
                Text(n.text, fontSize = 12.sp, color = cs.onSurfaceVariant)
                Text(time, fontSize = 10.sp, color = cs.outline)
            }
            IconButton(onClick = { env.notifications.dismiss(n.id) }) {
                Icon(Icons.Default.Close, "Hapus", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            }
        }
    }
}