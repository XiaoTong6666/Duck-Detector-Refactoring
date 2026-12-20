/*
 * Copyright 2026 Duck Apps Contributor
 * If you have any questions, suggestions, or other inquiries, please email Eltavine <me@eltavine.com>.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.eltavine.duckdetector.features.settings.ui.components

import android.os.Build
import android.os.Trace
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

internal fun Modifier.wallEdgeFade(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
            val fade = 36.dp.toPx().coerceAtMost(size.minDimension / 4)
            fun stops(fraction: Float) = arrayOf(
                0f to Color.Transparent,
                fraction * 0.4f to Color.Black.copy(alpha = 0.35f),
                fraction to Color.Black,
                1f - fraction to Color.Black,
                1f - fraction * 0.4f to Color.Black.copy(alpha = 0.35f),
                1f to Color.Transparent,
            )
            val horizontal = Brush.horizontalGradient(*stops(fade / size.width))
            val vertical = Brush.verticalGradient(*stops(fade / size.height))
            val horizontalEdge = wallFadeClipEdge(fade, size.width)
            val verticalEdge = wallFadeClipEdge(fade, size.height)
            var traceAreaReported = false
            onDrawWithContent {
                drawContent()
                val trace = Build.VERSION.SDK_INT >= 29 && Trace.isEnabled()
                if (trace) {
                    if (!traceAreaReported) {
                        traceAreaReported = true
                        val full = size.width * size.height * 2
                        val written = (horizontalEdge?.times(2) ?: size.width) * size.height +
                            size.width * (verticalEdge?.times(2) ?: size.height)
                        Trace.setCounter("Duck.Contributor.wall_mask_full_px", full.toLong())
                        Trace.setCounter("Duck.Contributor.wall_mask_scissor_px", written.toLong())
                    }
                    Trace.beginSection("Duck.Contributor.wall_mask_record")
                } else {
                    traceAreaReported = false
                }
                try {
                    drawWallEdgeMask(horizontal, horizontalEdge, horizontal = true)
                    drawWallEdgeMask(vertical, verticalEdge, horizontal = false)
                } finally {
                    if (trace) Trace.endSection()
                }
            }
        }

/** Keep the original midpoint transition, pixel centers, and AA guard inside either clip. */
internal fun wallFadeClipEdge(fadePx: Float, extentPx: Float): Float? {
    val guardedFade = ceil(fadePx) + 2f
    return guardedFade.takeIf { it.isFinite() && it > 0f && it * 2f < extentPx }
}

private fun DrawScope.drawWallEdgeMask(brush: Brush, edge: Float?, horizontal: Boolean) {
    if (edge == null) {
        drawRect(brush, blendMode = BlendMode.DstIn)
    } else if (horizontal) {
        // Keep the original full-resolution brush and draw size. Only the canvas clip
        // changes: in the middle the original DstIn multiplied the destination by one.
        clipRect(right = edge) { drawRect(brush, blendMode = BlendMode.DstIn) }
        clipRect(left = size.width - edge) { drawRect(brush, blendMode = BlendMode.DstIn) }
    } else {
        clipRect(bottom = edge) { drawRect(brush, blendMode = BlendMode.DstIn) }
        clipRect(top = size.height - edge) { drawRect(brush, blendMode = BlendMode.DstIn) }
    }
}
