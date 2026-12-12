package com.example.ui.components

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ZingScreenProfile(
    val widthDp: Dp,
    val heightDp: Dp,
    val smallestWidthDp: Int,
    val densityDpi: Int,
    val aspectRatio: Float,
    val isTelevision: Boolean,
    val isLandscape: Boolean,
    val isLargeScreen: Boolean,
    val isTvOrWideLandscape: Boolean,
    val textScale: Float,
    val iconScale: Float,
    val horizontalPadding: Dp,
    val sectionSpacing: Dp,
    val maxContentWidth: Dp
)

fun computeZingScreenProfile(
    widthDp: Int,
    heightDp: Int,
    smallestWidthDp: Int,
    densityDpi: Int,
    isTelevision: Boolean
): ZingScreenProfile {
    val safeW = widthDp.coerceAtLeast(240)
    val safeH = heightDp.coerceAtLeast(240)
    val isLandscape = safeW > safeH
    val isLargeScreen = smallestWidthDp >= 600 || safeW >= 600
    val isTvOrWideLandscape = isTelevision || (isLandscape && safeW >= 640)

    val textScale = when {
        isTelevision -> 1.14f
        isLargeScreen -> 1.07f
        safeW < 340 -> 0.94f
        else -> 1.0f
    }
    val iconScale = when {
        isTelevision -> 1.16f
        isLargeScreen -> 1.08f
        else -> 1.0f
    }
    val horizontalPadding = when {
        isTelevision -> 24.dp
        isLargeScreen -> 20.dp
        else -> 14.dp
    }
    val sectionSpacing = when {
        isTelevision -> 16.dp
        isLargeScreen -> 14.dp
        else -> 10.dp
    }
    val maxContentWidth = when {
        isTelevision -> 1280.dp
        isLargeScreen -> 960.dp
        else -> 900.dp
    }

    return ZingScreenProfile(
        widthDp = safeW.dp,
        heightDp = safeH.dp,
        smallestWidthDp = smallestWidthDp,
        densityDpi = densityDpi,
        aspectRatio = safeW.toFloat() / safeH.toFloat(),
        isTelevision = isTelevision,
        isLandscape = isLandscape,
        isLargeScreen = isLargeScreen,
        isTvOrWideLandscape = isTvOrWideLandscape,
        textScale = textScale,
        iconScale = iconScale,
        horizontalPadding = horizontalPadding,
        sectionSpacing = sectionSpacing,
        maxContentWidth = maxContentWidth
    )
}

fun isTelevisionContext(context: Context, configuration: Configuration): Boolean {
    val uiMaskMode = (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    if (uiMaskMode) return true
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    return hasLeanback && !hasTouchscreen
}

@Composable
fun rememberZingScreenProfile(): ZingScreenProfile {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isTv = remember(context, configuration.uiMode) {
        isTelevisionContext(context, configuration)
    }
    return remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        configuration.smallestScreenWidthDp,
        configuration.densityDpi,
        configuration.orientation,
        isTv
    ) {
        computeZingScreenProfile(
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp,
            smallestWidthDp = configuration.smallestScreenWidthDp,
            densityDpi = configuration.densityDpi,
            isTelevision = isTv
        )
    }
}
