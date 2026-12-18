package com.superdex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.superdex.data.DexState
import com.superdex.data.NotificationCenter
import com.superdex.ui.DexEnv
import com.superdex.ui.DexRoot
import com.superdex.wm.WindowManager

class MainActivity : ComponentActivity() {
    private lateinit var env: DexEnv

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        env = DexEnv(this, DexState(applicationContext), WindowManager(), NotificationCenter())

        // Baca ulang status sistem (Wi-Fi, Bluetooth, dll.) setiap kembali dari layar Pengaturan.
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                env.resumeTick++
            }
        })

        setContent {
            LaunchedEffect(Unit) { env.state.loadCustomWallpaper() }
            DexRoot(env)
        }
    }
}
