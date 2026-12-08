package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Keeps the device screen awake while active video playback is running
 * and clears both View.keepScreenOn and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
 * immediately on pause, background audio-only mode, or exit.
 */
@Composable
fun KeepScreenAwakeEffect(keepAwake: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current

    DisposableEffect(keepAwake, view, context) {
        val window = context.findHostActivity()?.window
        if (keepAwake) {
            view.keepScreenOn = true
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

/**
 * Enters true immersive fullscreen mode (hiding status/notification bar and navigation bar)
 * while playing videos, and restores system bars cleanly when exiting playback.
 */
@Composable
fun ImmersivePlaybackEffect(enabled: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current

    fun applyImmersive(immersive: Boolean) {
        val window = context.findHostActivity()?.window ?: return
        val controller = WindowCompat.getInsetsController(window, view)
        if (immersive) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = window.attributes
                if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                    attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    window.attributes = attrs
                }
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (enabled) {
            applyImmersive(true)
        }
    }

    DisposableEffect(enabled, view, context) {
        applyImmersive(enabled)
        onDispose {
            applyImmersive(false)
        }
    }
}
