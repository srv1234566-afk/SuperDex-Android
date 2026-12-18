package com.superdex.data

import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast

/**
 * Kontrol sistem lewat API resmi Android.
 *
 * Batasan Android modern (tidak bisa dilewati aplikasi biasa):
 *  - Wi-Fi, Bluetooth, dan Mode Pesawat TIDAK bisa di-toggle langsung oleh aplikasi
 *    (Android 10+ / aplikasi non-sistem). Status dibaca dengan benar dan tombol membuka
 *    panel/pengaturan sistem resmi.
 *  - Volume media dikontrol langsung lewat AudioManager.
 *  - Kecerahan diatur untuk jendela SuperDex lewat WindowManager.LayoutParams
 *    (tidak butuh izin dan tidak mengubah kecerahan sistem).
 */
object SystemControls {

    fun activityOf(ctx: Context): Activity? {
        var c: Context? = ctx
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    fun wifiEnabled(ctx: Context): Boolean = runCatching {
        (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
    }.getOrDefault(false)

    /** null = perangkat tanpa Bluetooth. */
    fun bluetoothEnabled(ctx: Context): Boolean? = runCatching {
        val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        adapter?.isEnabled
    }.getOrNull()

    fun airplaneOn(ctx: Context): Boolean = runCatching {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    }.getOrDefault(false)

    fun openWifi(ctx: Context) {
        val action = if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        else Settings.ACTION_WIFI_SETTINGS
        launch(ctx, Intent(action))
    }

    fun openBluetooth(ctx: Context) = launch(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    fun openAirplane(ctx: Context) = launch(ctx, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))

    fun openAppSettings(ctx: Context) = launch(
        ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
    )

    fun openAllFilesAccess(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                launch(ctx, Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else openAppSettings(ctx)
    }

    private fun launch(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Pengaturan ini tidak tersedia di perangkat Anda", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(ctx, "Tidak diizinkan membuka pengaturan ini", Toast.LENGTH_SHORT).show()
        }
    }

    // --- Volume (STREAM_MUSIC) ---
    private fun audio(ctx: Context) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun volumeFraction(ctx: Context): Float {
        val a = audio(ctx)
        val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return a.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun setVolumeFraction(ctx: Context, f: Float) {
        val a = audio(ctx)
        val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { a.setStreamVolume(AudioManager.STREAM_MUSIC, (f * max).toInt().coerceIn(0, max), 0) }
    }

    // --- Kecerahan jendela aplikasi ---
    fun windowBrightness(activity: Activity?): Float {
        val b = activity?.window?.attributes?.screenBrightness ?: return 0.7f
        return if (b < 0f) 0.7f else b
    }

    fun setWindowBrightness(activity: Activity?, v: Float) {
        val w = activity?.window ?: return
        val lp = w.attributes
        lp.screenBrightness = v.coerceIn(0.05f, 1f)
        w.attributes = lp
    }

    // --- Izin penyimpanan ---
    fun hasSharedStorageAccess(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
}
