/*
 * --------------------------------------------------------------------------
 * Project: SunnahApp
 * Created by Faisal Khan (http://github.com/faisalcodes) on July 06, 2023
 *
 * Copyright (c) 2023 All rights reserved.
 * --------------------------------------------------------------------------
 */

package com.alfaazplus.sunnah.ui.components.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun rememberWavyStroke(width: Dp = 2.dp): Stroke {
    val density = LocalDensity.current

    return remember(density, width) {
        Stroke(
            width = with(density) { width.toPx() },
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun LoaderIndicator(
    size: Dp = 28.dp,
) {
    CircularProgressIndicator(
        strokeWidth = 2.dp,
        strokeCap = StrokeCap.Round,
        modifier = Modifier.size(size)
    )
}

@Composable
fun Loader(
    fill: Boolean = false,
    size: Dp = 28.dp,
) {
    if (fill) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            LoaderIndicator(size)
        }
    } else {
        LoaderIndicator(size)
    }
}