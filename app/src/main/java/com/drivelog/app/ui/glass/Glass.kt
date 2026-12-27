package com.drivelog.app.ui.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.drivelog.app.ui.theme.Light
import com.drivelog.app.ui.theme.LocalLook
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

val CardShape = RoundedCornerShape(28.dp)

/** Android can blur what is behind something since version 12, and bend it since version 13. */
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** What [glass] shows through. Null in themes without glass and where Android cannot blur. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Puts [floating] on top of [content]. Any [glass] in [floating] shows [content] through. */
@Composable
fun GlassScene(
    content: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    floating: @Composable BoxScope.() -> Unit,
) {
    val backdrop = if (canBlur && LocalLook.current.isGlass) rememberLayerBackdrop() else null
    Box(modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            content = content,
        )
        CompositionLocalProvider(LocalBackdrop provides backdrop) { floating() }
    }
}

/**
 * Real liquid glass: blurs what is behind and bends it at the edges. For the few things that float
 * above others. It is too much work for the phone to use on every card of a list. Without a
 * [LocalBackdrop] it is a plain opaque surface.
 */
@Composable
fun Modifier.glass(
    shape: RoundedCornerShape,
    tint: Color = LocalLook.current.tint,
    /** From 0 to 1. Pressed glass swells and lights up. */
    press: () -> Float = { 0f },
): Modifier {
    val look = LocalLook.current
    val backdrop = LocalBackdrop.current
    val swell: GraphicsLayerScope.() -> Unit = {
        val scale = 1f + press() * 6.dp.toPx() / size.maxDimension.coerceAtLeast(1f)
        scaleX = scale
        scaleY = scale
    }
    val surface = if (backdrop == null) {
        graphicsLayer(swell)
            .shadow(look.shadow, shape)
            .background(tint.compositeOver(look.raised), shape)
    } else {
        drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(10.dp.toPx())
                lens(refractionHeight = 16.dp.toPx(), refractionAmount = 28.dp.toPx())
            },
            layerBlock = swell,
            onDrawSurface = {
                drawRect(tint)
                drawRect(Color.White, alpha = 0.12f * press().coerceIn(0f, 1f))
            },
        )
    }
    return surface.border(RimWidth, look.rim, shape)
}

/** The surface of cards: things that lie flat on [GlassBackground], without the work of [glass]. */
@Composable
fun Modifier.flatGlass(shape: Shape = CardShape): Modifier {
    val look = LocalLook.current
    return clip(shape)
        .background(look.card)
        .border(RimWidth, look.rim, shape)
}

/**
 * The surface of flat things in front of cards, solid enough to hide them.
 *
 * @param alpha less than 1 only where Android blurs what is behind.
 */
@Composable
fun Modifier.raisedGlass(shape: Shape, alpha: Float = 1f): Modifier {
    val look = LocalLook.current
    return shadow(if (alpha == 1f) look.shadow else 0.dp, shape)
        .clip(shape)
        .background(look.raised.copy(alpha = alpha))
        .then(if (look.isGlass) Modifier.background(look.card) else Modifier)
        .border(RimWidth, look.rim, shape)
}

/** What lies behind a page. For glass that is soft lights in the dark, or there is nothing to see through it. */
@Composable
fun GlassBackground() {
    val look = LocalLook.current
    if (look.isGlass) Lights(look.lights) else Spacer(Modifier.fillMaxSize().background(look.colors.background))
}

@Composable
private fun Lights(lights: List<Light>) {
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val brushes = lights.map {
                    Brush.radialGradient(
                        colors = listOf(it.color, Color.Transparent),
                        center = Offset(it.x * size.width, it.y * size.height),
                        radius = it.radius * size.maxDimension,
                    )
                }
                onDrawBehind {
                    drawRect(Color(0xFF030608))
                    brushes.forEach { drawRect(it) }
                }
            },
    )
}

private val RimWidth = 0.75.dp
