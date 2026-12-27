package com.drivelog.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.drivelog.app.ui.theme.LocalLook
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val Edge = 4.dp

/**
 * A glass bar with [count] tabs and a drop of glass on the selected one. The drop flows to a tab that
 * is tapped, and can be dragged.
 */
@Composable
fun GlassTabs(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    tab: @Composable BoxScope.(index: Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(selected.toFloat()) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val flow = spring<Float>(dampingRatio = 0.75f, stiffness = 380f)
    val follow = spring<Float>(stiffness = Spring.StiffnessMediumLow * 4)
    LaunchedEffect(selected) { position.animateTo(selected.toFloat(), flow) }
    // While moving, the drop is a lens. At rest it is flat, so the selected tab stays easy to read.
    val lensing = animateFloatAsState(
        targetValue = if (isDragging || position.isRunning) 1f else 0f,
        label = "lens",
    )

    BoxWithConstraints(modifier.height(height)) {
        val tabWidth = (maxWidth - Edge * 2) / count
        val density = LocalDensity.current
        val tabWidthPx = with(density) { tabWidth.toPx() }
        val edgePx = with(density) { Edge.toPx() }
        val barWidthPx = with(density) { maxWidth.toPx() }
        val drop = Modifier
            .offset { IntOffset((Edge.toPx() + position.value * tabWidthPx).roundToInt(), 0) }
            .padding(vertical = Edge)
            .width(tabWidth)
            .fillMaxHeight()

        val dropColor = LocalLook.current.selected
        val bar = if (LocalBackdrop.current != null) rememberLayerBackdrop() else null
        Box(if (bar != null) Modifier.layerBackdrop(bar) else Modifier) {
            Box(Modifier.fillMaxSize().glass(CircleShape))
            if (bar == null) Box(drop.background(dropColor, CircleShape))
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Row(
                Modifier
                    .fillMaxSize()
                    .selectableGroup()
                    // The drop follows the finger, so a tap that slips still opens the tab under it.
                    .draggable(
                        state = rememberDraggableState { pixels ->
                            fingerX += pixels
                            val target = (fingerX / tabWidthPx - 0.5f).coerceIn(0f, count - 1f)
                            scope.launch { position.animateTo(target, follow) }
                        },
                        orientation = Orientation.Horizontal,
                        reverseDirection = isRtl,
                        onDragStarted = { start ->
                            isDragging = true
                            val x = if (isRtl) barWidthPx - start.x else start.x
                            fingerX = x - edgePx
                        },
                        onDragStopped = {
                            isDragging = false
                            val target = (fingerX / tabWidthPx).toInt().coerceIn(0, count - 1)
                            scope.launch { position.animateTo(target.toFloat(), flow) }
                            if (target != selected) onSelect(target)
                        },
                    )
                    .padding(horizontal = Edge),
            ) {
                repeat(count) { index ->
                    val interactionSource = remember { MutableInteractionSource() }
                    // The whole cell can be touched, not only the capsule in it.
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = index == selected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = Edge)
                                .fillMaxSize()
                                .clip(CircleShape)
                                .indication(interactionSource, LocalIndication.current),
                            contentAlignment = Alignment.Center,
                            content = { tab(index) },
                        )
                    }
                }
            }
        }
        if (bar != null) Box(drop.glassDrop(bar, dropColor) { lensing.value })
    }
}

private fun Modifier.glassDrop(bar: Backdrop, color: Color, lensing: () -> Float) = drawBackdrop(
    backdrop = bar,
    shape = { CircleShape },
    effects = {
        lens(
            refractionHeight = 12.dp.toPx() * lensing(),
            refractionAmount = 18.dp.toPx() * lensing(),
            chromaticAberration = true,
        )
    },
    shadow = null,
    layerBlock = {
        scaleX = 1f + 0.12f * lensing()
        scaleY = 1f + 0.12f * lensing()
    },
    onDrawSurface = { drawRect(color) },
)
