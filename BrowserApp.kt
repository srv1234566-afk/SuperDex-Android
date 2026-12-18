package com.superdex.apps

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.superdex.ui.LocalDex
import java.net.URLEncoder

private const val HOME = "https://duckduckgo.com/"

/** Mengubah teks di address bar menjadi URL: alamat web langsung dibuka, selain itu dicari. */
internal fun normalizeUrl(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return HOME
    val hasScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)
    if (hasScheme) return t
    val looksLikeHost = !t.contains(' ') && (t.contains('.') || t.startsWith("localhost"))
    return if (looksLikeHost) "https://$t" else "https://duckduckgo.com/?q=" + URLEncoder.encode(t, "UTF-8")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserApp() {
    val ctx = LocalDex.current.activity
    var address by remember { mutableStateOf(HOME) }
    var editing by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var canBack by remember { mutableStateOf(false) }
    var canForward by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(HOME) }

    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    currentUrl = url
                    if (!editing) address = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    canBack = view.canGoBack(); canForward = view.canGoForward()
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    canBack = view.canGoBack(); canForward = view.canGoForward()
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme?.lowercase()
                    if (scheme == "http" || scheme == "https") return false
                    // mailto:, tel:, intent: dll. diserahkan ke aplikasi lain
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(ctx, "Tidak ada aplikasi untuk tautan ini", Toast.LENGTH_SHORT).show()
                    }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
            }
            // Unduhan ditangani oleh pengelola unduhan/browser sistem
            setDownloadListener { url, _, _, _, _ ->
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(ctx, "Tidak bisa membuka unduhan", Toast.LENGTH_SHORT).show()
                }
            }
            loadUrl(HOME)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            web.stopLoading()
            web.webViewClient = WebViewClient()
            web.destroy()
        }
    }

    fun go() {
        val u = normalizeUrl(address)
        address = u
        web.loadUrl(u)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { web.goBack() }, enabled = canBack) { Icon(Icons.Default.ArrowBack, "Kembali") }
            IconButton(onClick = { web.goForward() }, enabled = canForward) { Icon(Icons.Default.ArrowForward, "Maju") }
            IconButton(onClick = { if (progress in 1..99) web.stopLoading() else web.reload() }) {
                Icon(if (progress in 1..99) Icons.Default.Close else Icons.Default.Refresh, "Muat ulang")
            }
            IconButton(onClick = { address = HOME; web.loadUrl(HOME) }) { Icon(Icons.Default.Home, "Beranda") }
            OutlinedTextField(
                value = address, onValueChange = { address = it },
                modifier = Modifier.weight(1f).padding(vertical = 4.dp).onFocusChanged { editing = it.isFocused },
                singleLine = true,
                placeholder = { Text("Cari atau ketik alamat") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
            )
            IconButton(onClick = {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(ctx, "Tidak ada browser lain", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Default.OpenInBrowser, "Buka di browser sistem") }
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        else Spacer(Modifier.height(4.dp))
        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
    }
}
