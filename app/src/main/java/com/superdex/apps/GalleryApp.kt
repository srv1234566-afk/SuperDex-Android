package com.superdex.apps

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superdex.data.AppId
import com.superdex.data.SystemControls
import com.superdex.ui.LocalDex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Img(val uri: Uri, val name: String)

private object BitmapCache {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 12).toInt().coerceAtLeast(4 * 1024 * 1024)) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
    }
    fun get(k: String): ImageBitmap? = cache.get(k)
    fun put(k: String, v: ImageBitmap) { cache.put(k, v) }
}

private fun decode(ctx: Context, uri: Uri, targetPx: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: return@runCatching null
    val orientation = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
    val deg = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (deg != 0f) {
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
        if (rotated !== bmp) bmp.recycle()
        bmp = rotated
    }
    bmp.asImageBitmap()
}.getOrNull()

@Composable
private fun Photo(uri: Uri, targetPx: Int, modifier: Modifier, scale: ContentScale) {
    val ctx = LocalDex.current.activity
    val key = "$uri@$targetPx"
    val bmp by produceState(BitmapCache.get(key), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { decode(ctx, uri, targetPx) }?.also { BitmapCache.put(key, it) }
        }
    }
    val b = bmp
    if (b != null) Image(b, null, modifier, contentScale = scale)
    else Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

private fun queryImages(ctx: Context): List<Img> {
    val out = ArrayList<Img>()
    val proj = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    runCatching {
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, null, null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val idI = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nI = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (c.moveToNext() && out.size < 600) {
                out.add(Img(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(idI)), c.getString(nI) ?: "foto"))
            }
        }
    }
    return out
}

@Composable
fun GalleryApp() {
    val env = LocalDex.current
    val ctx = env.activity
    val scope = rememberCoroutineScope()
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    fun granted() = ctx.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var hasPerm by remember { mutableStateOf(granted()) }
    var denied by remember { mutableStateOf(false) }
    var device by remember { mutableStateOf<List<Img>>(emptyList()) }
    val picked = remember { mutableStateListOf<Img>() }
    var loading by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Int?>(null) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPerm = it; denied = !it
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        uris.forEach { u -> if (picked.none { it.uri == u }) picked.add(0, Img(u, u.lastPathSegment ?: "foto")) }
    }

    LaunchedEffect(env.resumeTick) { hasPerm = granted() }
    LaunchedEffect(hasPerm) {
        if (hasPerm) {
            loading = true
            device = withContext(Dispatchers.IO) { queryImages(ctx) }
            loading = false
        }
    }

    val all = remember(device, picked.toList()) { picked.toList() + device }
    val vi = viewing

    if (vi != null && vi in all.indices) {
        Viewer(all, vi, onIndex = { viewing = it }, onClose = { viewing = null },
            onWallpaper = { img ->
                scope.launch {
                    val ok = env.state.setWallpaperFromUri(img.uri)
                    Toast.makeText(ctx, if (ok) "Wallpaper diganti" else "Gagal memakai gambar ini", Toast.LENGTH_SHORT).show()
                    if (ok) env.notifications.post("Wallpaper diganti", img.name, AppId.GALLERY)
                }
            })
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (all.isEmpty()) "Galeri" else "${all.size} foto", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Default.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Pilih foto")
            }
            if (!hasPerm) {
                Spacer(Modifier.width(6.dp))
                Button(onClick = {
                    if (denied) SystemControls.openAppSettings(ctx) else permLauncher.launch(perm)
                }) { Text(if (denied) "Buka pengaturan" else "Izinkan akses") }
            }
        }
        when {
            all.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            all.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.PhotoLibrary, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hasPerm) "Tidak ada foto di perangkat ini." else "Izinkan akses foto untuk menampilkan galeri perangkat, " +
                        "atau pilih foto secara manual tanpa izin.",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (denied) Text("Izin ditolak. Buka pengaturan aplikasi untuk mengaktifkannya.", fontSize = 12.sp,
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(all.size, key = { all[it].uri.toString() }) { i ->
                    Photo(all[i].uri, 256, Modifier.aspectRatio(1f).clickable { viewing = i }, ContentScale.Crop)
                }
            }
        }
    }
}

@Composable
private fun Viewer(
    list: List<Img>, index: Int, onIndex: (Int) -> Unit, onClose: () -> Unit, onWallpaper: (Img) -> Unit
) {
    val img = list[index]
    var scale by remember(index) { mutableFloatStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (e.key) {
                Key.DirectionRight -> { if (index < list.lastIndex) onIndex(index + 1); true }
                Key.DirectionLeft -> { if (index > 0) onIndex(index - 1); true }
                Key.Escape -> { onClose(); true }
                else -> false
            }
        }
    ) {
        Photo(
            img.uri, 2048,
            Modifier.fillMaxSize()
                .pointerInput(index) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            ContentScale.Fit
        )
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Kembali", tint = Color.White) }
            Text("${img.name}  (${index + 1}/${list.size})", color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
            TextButton(onClick = { onWallpaper(img) }) {
                Icon(Icons.Default.Wallpaper, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp)); Text("Jadikan wallpaper", color = Color.White)
            }
        }
        IconButton(
            onClick = { if (index > 0) onIndex(index - 1) }, enabled = index > 0,
            modifier = Modifier.align(Alignment.CenterStart)
        ) { Icon(Icons.Default.ChevronLeft, "Sebelumnya", tint = Color.White, modifier = Modifier.size(36.dp)) }
        IconButton(
            onClick = { if (index < list.lastIndex) onIndex(index + 1) }, enabled = index < list.lastIndex,
            modifier = Modifier.align(Alignment.CenterEnd)
        ) { Icon(Icons.Default.ChevronRight, "Berikutnya", tint = Color.White, modifier = Modifier.size(36.dp)) }
    }
}
