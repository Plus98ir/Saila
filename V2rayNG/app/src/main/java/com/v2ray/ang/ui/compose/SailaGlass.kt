package com.v2ray.ang.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * Saila's backdrop behind every screen: dynamic accent-tinted flowing silk wave ribbons and soft
 * corner glows that automatically match the user's chosen accent color across Glass, Nexus, Black,
 * and White looks. Paths and brushes are built once per size/theme via drawWithCache so repaints
 * never allocate.
 */
@Composable
fun SailaBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val dark = LocalDarkTheme.current
    val style = LocalSailaStyle.current
    val accent = MaterialTheme.colorScheme.primary
    val deep = lerp(accent, Color.Black, 0.45f)
    val bright = lerp(accent, Color.White, 0.18f)
    val gridStep = with(LocalDensity.current) { 32.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val r = max(w, h).coerceAtLeast(1f)

                fun glowBrush(color: Color, alpha: Float, x: Float, y: Float, radius: Float) =
                    Brush.radialGradient(
                        colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
                        center = Offset(w * x, h * y),
                        radius = r * radius
                    )

                val bgColor: Color
                val waveIntensity: Float
                val glows: List<Brush>
                val drawGrid: Boolean

                when (style) {
                    SailaStyle.Glass -> {
                        val k = if (dark) 1f else 0.30f
                        bgColor = if (dark) Color(0xFF07070A) else Color(0xFFF3F5FA)
                        waveIntensity = k
                        glows = listOf(
                            glowBrush(accent, 0.32f * k, 0.04f, 0.06f, 0.50f),
                            glowBrush(deep, 0.28f * k, 0.96f, 0.36f, 0.48f),
                            glowBrush(deep, 0.24f * k, 0.06f, 0.92f, 0.46f),
                            glowBrush(accent, 0.26f * k, 0.96f, 0.94f, 0.46f),
                        )
                        drawGrid = false
                    }

                    SailaStyle.Nexus -> {
                        bgColor = Color(0xFF07070C)
                        waveIntensity = 0.88f
                        glows = listOf(
                            glowBrush(accent, 0.28f, 0.05f, 0.06f, 0.48f),
                            glowBrush(deep, 0.25f, 0.95f, 0.35f, 0.46f),
                            glowBrush(deep, 0.22f, 0.94f, 0.94f, 0.44f),
                        )
                        drawGrid = true
                    }

                    SailaStyle.Black -> {
                        bgColor = Color(0xFF000000)
                        waveIntensity = 0.32f
                        glows = listOf(glowBrush(accent, 0.12f, 0.5f, 0.25f, 0.50f))
                        drawGrid = false
                    }

                    SailaStyle.White -> {
                        bgColor = Color(0xFFF5F7FB)
                        waveIntensity = 0.22f
                        glows = listOf(
                            glowBrush(accent, 0.10f, 0.08f, 0.08f, 0.52f),
                            glowBrush(accent, 0.08f, 0.92f, 0.92f, 0.52f),
                        )
                        drawGrid = false
                    }
                }

                val waves = buildSilkWaves(w, h, accent, deep, bright, waveIntensity)
                val gridColor = Color.White.copy(alpha = 0.035f)

                onDrawBehind {
                    drawRect(bgColor)
                    for (i in waves.indices) {
                        val (path, brush) = waves[i]
                        drawPath(path, brush)
                    }
                    for (i in glows.indices) {
                        drawRect(glows[i])
                    }
                    if (drawGrid) {
                        var x = 0f
                        while (x < size.width) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                            x += gridStep
                        }
                        var y = 0f
                        while (y < size.height) {
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                            y += gridStep
                        }
                    }
                }
            },
        content = content
    )
}

/** Pre-builds layered, smoothly feathered translucent silk-wave ribbons along the screen edges. */
private fun buildSilkWaves(
    w: Float,
    h: Float,
    accent: Color,
    deep: Color,
    bright: Color,
    intensity: Float,
): List<Pair<Path, Brush>> {
    fun a(v: Float) = (v * intensity).coerceIn(0f, 1f)

    // Top-left sweeping wave
    val topLeft = Path().apply {
        moveTo(-20f, -20f)
        lineTo(w * 0.48f, -20f)
        cubicTo(w * 0.28f, h * 0.12f, w * 0.16f, h * 0.22f, -20f, h * 0.28f)
        close()
    }
    val topLeftBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to accent.copy(alpha = a(0.42f)),
            0.55f to deep.copy(alpha = a(0.18f)),
            1f to deep.copy(alpha = 0f)
        ),
        start = Offset(0f, 0f),
        end = Offset(w * 0.45f, h * 0.26f)
    )

    // Right-side outer silk wave
    val rightWave = Path().apply {
        moveTo(w + 20f, h * 0.08f)
        cubicTo(w * 0.68f, h * 0.20f, w * 0.74f, h * 0.44f, w + 20f, h * 0.60f)
        close()
    }
    val rightWaveBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to accent.copy(alpha = a(0.44f)),
            0.52f to deep.copy(alpha = a(0.20f)),
            1f to deep.copy(alpha = 0f)
        ),
        start = Offset(w, h * 0.25f),
        end = Offset(w * 0.68f, h * 0.45f)
    )

    // Right-side inner luminous fold
    val rightFold = Path().apply {
        moveTo(w + 20f, h * 0.16f)
        cubicTo(w * 0.80f, h * 0.27f, w * 0.84f, h * 0.42f, w + 20f, h * 0.52f)
        close()
    }
    val rightFoldBrush = Brush.linearGradient(
        colors = listOf(bright.copy(alpha = a(0.30f)), accent.copy(alpha = 0f)),
        start = Offset(w, h * 0.22f),
        end = Offset(w * 0.78f, h * 0.46f)
    )

    // Mid-left soft silk swell
    val leftSwell = Path().apply {
        moveTo(-20f, h * 0.34f)
        cubicTo(w * 0.22f, h * 0.48f, w * 0.15f, h * 0.66f, -20f, h * 0.78f)
        close()
    }
    val leftSwellBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to deep.copy(alpha = a(0.36f)),
            0.5f to accent.copy(alpha = a(0.14f)),
            1f to accent.copy(alpha = 0f)
        ),
        start = Offset(0f, h * 0.48f),
        end = Offset(w * 0.24f, h * 0.60f)
    )

    // Bottom-left silk ribbon
    val botLeft = Path().apply {
        moveTo(-20f, h * 0.78f)
        cubicTo(w * 0.18f, h * 0.85f, w * 0.30f, h * 0.93f, w * 0.44f, h + 20f)
        lineTo(-20f, h + 20f)
        close()
    }
    val botLeftBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to accent.copy(alpha = a(0.40f)),
            0.55f to deep.copy(alpha = a(0.15f)),
            1f to deep.copy(alpha = 0f)
        ),
        start = Offset(0f, h),
        end = Offset(w * 0.40f, h * 0.78f)
    )

    // Bottom-right silk ribbon
    val botRight = Path().apply {
        moveTo(w + 20f, h * 0.74f)
        cubicTo(w * 0.80f, h * 0.83f, w * 0.68f, h * 0.92f, w * 0.58f, h + 20f)
        lineTo(w + 20f, h + 20f)
        close()
    }
    val botRightBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to accent.copy(alpha = a(0.44f)),
            0.55f to deep.copy(alpha = a(0.18f)),
            1f to deep.copy(alpha = 0f)
        ),
        start = Offset(w, h),
        end = Offset(w * 0.60f, h * 0.76f)
    )

    return listOf(
        topLeft to topLeftBrush,
        rightWave to rightWaveBrush,
        rightFold to rightFoldBrush,
        leftSwell to leftSwellBrush,
        botLeft to botLeftBrush,
        botRight to botRightBrush,
    )
}

/** Card surface in the current look: dark obsidian glass (Glass/Nexus), AMOLED Black, or crisp White. */
@Composable
fun Modifier.glass(shape: Shape, strong: Boolean = false): Modifier {
    val dark = LocalDarkTheme.current
    return when (LocalSailaStyle.current) {
        SailaStyle.Glass -> {
            if (dark) {
                val fill = Color(0xFF12121A).copy(alpha = if (strong) 0.88f else 0.78f)
                this.clip(shape)
                    .background(fill)
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (strong) 0.16f else 0.14f),
                                Color.White.copy(alpha = 0.05f)
                            )
                        ),
                        shape
                    )
            } else {
                val fill = Color.White.copy(alpha = if (strong) 0.92f else 0.84f)
                this.clip(shape)
                    .background(fill)
                    .border(1.dp, Color(0xFFE2E7F0), shape)
            }
        }

        SailaStyle.Nexus -> this.clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF141521).copy(alpha = if (strong) 0.90f else 0.84f),
                        Color(0xFF0C0D16).copy(alpha = if (strong) 0.92f else 0.84f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = if (strong) 0.15f else 0.13f), shape)

        SailaStyle.Black -> this.clip(shape)
            .background(Color(if (strong) 0xFF141519 else 0xFF101115))
            .border(1.dp, Color(0xFF22242C), shape)

        SailaStyle.White -> this.clip(shape)
            .background(Color.White.copy(alpha = 0.95f))
            .border(1.dp, Color(0xFFE2E7F0), shape)
    }
}

/** Menu fill: the themed surface, slightly see-through in the glass looks. */
@Composable
fun sailaMenuColor(): Color {
    val style = LocalSailaStyle.current
    val alpha = if (style == SailaStyle.Glass || style == SailaStyle.Nexus) 0.985f else 1f
    return MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
}

@Composable
fun sailaMenuBorder() = androidx.compose.foundation.BorderStroke(
    1.dp,
    if (LocalDarkTheme.current) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
)
