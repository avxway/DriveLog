package com.drivelog.app.ui.glass

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of the soft top edge of a page. The content starts below it. */
val PageFade = 12.dp

/** A page that scrolls below the status bar and behind the navigation bar. */
@Composable
fun GlassPage(
    @StringRes title: Int,
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding())
            .fadeAtTop()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding.forPage(top = PageFade)),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageTitle(title)
        content()
    }
}

@Composable
fun PageTitle(@StringRes title: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier.semantics { heading() },
    )
}

/** The same padding with [top] and the usual margin at the sides. */
@Composable
fun PaddingValues.forPage(top: Dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(direction) + 16.dp,
        top = top,
        end = calculateEndPadding(direction) + 16.dp,
        bottom = calculateBottomPadding() + 8.dp,
    )
}

fun Modifier.fadeAtTop(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val height = PageFade.toPx()
        drawRect(
            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = height),
            size = Size(size.width, height),
            blendMode = BlendMode.DstIn,
        )
    }

/** For places without room to grow, whose text is large already or only repeats an icon. */
@Composable
fun LimitedFontScale(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limited = Density(density.density, density.fontScale.coerceAtMost(max))
    CompositionLocalProvider(LocalDensity provides limited, content = content)
}
