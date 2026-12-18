package com.superdex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.superdex.data.DexState
import com.superdex.data.NotificationCenter
import com.superdex.ui.DexEnv
import com.superdex.ui.DexRoot
import com.superdex.wm.WindowManager
import kotlinx.coroutines.delay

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
            var introVisible by remember { mutableStateOf(false) }
            var desktopReady by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                introVisible = true
                env.state.loadCustomWallpaper()
                // Beri waktu untuk animasi logo sebelum desktop ditampilkan.
                delay(1650)
                desktopReady = true
            }

            Crossfade(
                targetState = desktopReady,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "superdexLaunchTransition"
            ) { ready ->
                if (ready) {
                    DexRoot(env)
                } else {
                    SuperDexLaunchScreen(visible = introVisible)
                }
            }
        }
    }
}

/** Layar pembuka SuperDex: logo masuk dengan efek scale/fade, lalu crossfade ke desktop. */
@Composable
private fun SuperDexLaunchScreen(visible: Boolean) {
    val logoScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.78f,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "superdexLogoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "superdexLogoAlpha"
    )
    val loadingProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 1450, easing = FastOutSlowInEasing),
        label = "superdexLoadingProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF061326),
                        Color(0xFF102D50),
                        Color(0xFF1C4770)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Soft glow behind the app mark.
        Box(
            modifier = Modifier
                .size(250.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x554CA8FF), Color(0x004CA8FF))
                    ),
                    shape = CircleShape
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                alpha = logoAlpha
                scaleX = logoScale
                scaleY = logoScale
            }
        ) {
            Box(
                modifier = Modifier
                    .size(94.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4F9DE8), Color(0xFF24558B))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DesktopWindows,
                    contentDescription = "SuperDex",
                    tint = Color.White,
                    modifier = Modifier.size(52.dp)
                )
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = "SuperDex",
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "YOUR DESKTOP. YOUR WAY.",
                color = Color(0xFFB9D4F2),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp
            )
            Spacer(Modifier.height(30.dp))
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(loadingProgress.coerceIn(0f, 1f))
                        .background(Color(0xFF8ABEFF), CircleShape)
                )
            }
        }
    }
}
