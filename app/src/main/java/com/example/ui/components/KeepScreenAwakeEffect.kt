package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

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
