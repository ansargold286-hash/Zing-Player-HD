package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Clean, zero-dark-spot corner logo blur coverage regions shared across ALL video channels
 * (Zing TV, Zing Kids, Zing Short, and Zing Player HD).
 *
 * The actual pixel blur of external network logos/watermarks is performed smoothly on GPU via
 * [com.example.media.CornerWatermarkBlurGlEffect] with zero dark/black blobs and full-resolution
 * preservation across the rest of the frame, while each channel's own logo renders sharply above.
 */
@Composable
fun ChannelOtherLogoBlurOverlay(
    tagPrefix: String,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val edgePad = if (compact) 6.dp else 12.dp
    val cornerW = if (compact) 74.dp else 112.dp
    val cornerH = if (compact) 26.dp else 38.dp
    val wideCornerW = if (compact) 84.dp else 126.dp

    @Composable
    fun BlurRegionMarker(cornerSuffix: String, width: androidx.compose.ui.unit.Dp, padModifier: Modifier) {
        Box(
            modifier = padModifier
                .padding(edgePad)
                .width(width)
                .height(cornerH)
                .semantics {
                    contentDescription = "Auto-blur external watermark region ($cornerSuffix)"
                }
                .testTag("${tagPrefix}_other_logo_blur_$cornerSuffix")
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("${tagPrefix}_other_logo_blur_overlay")
    ) {
        BlurRegionMarker("top_left", cornerW, Modifier.align(Alignment.TopStart))
        BlurRegionMarker("top_right", cornerW, Modifier.align(Alignment.TopEnd))
        BlurRegionMarker("bottom_left", wideCornerW, Modifier.align(Alignment.BottomStart))
        BlurRegionMarker("bottom_right", cornerW, Modifier.align(Alignment.BottomEnd))
    }
}
