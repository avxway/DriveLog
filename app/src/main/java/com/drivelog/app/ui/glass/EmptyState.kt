package com.drivelog.app.ui.glass

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A page that has nothing to show yet. [drawing] gets the color of its lines and one for the main thing. */
@Composable
fun EmptyState(
    @StringRes title: Int,
    @StringRes body: Int,
    contentPadding: PaddingValues,
    drawing: DrawScope.(line: Color, accent: Color) -> Unit,
) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxSize()
            // Does not fit on a phone on its side with large text.
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier
                .padding(bottom = 16.dp)
                .size(width = 176.dp, height = 110.dp)
                .drawBehind { drawing(line, accent) },
        )
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun DrawScope.pen(width: Float = 2.5f) = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Draws lines through points that are given as parts of the size. */
private fun DrawScope.lines(color: Color, vararg points: Pair<Float, Float>) {
    val path = Path()
    points.forEachIndexed { i, (x, y) ->
        if (i == 0) path.moveTo(x * size.width, y * size.height) else path.lineTo(x * size.width, y * size.height)
    }
    drawPath(path, color, style = pen())
}

/** A road that leads over the horizon to a pin on the map. */
fun DrawScope.drawRoad(line: Color, accent: Color) {
    lines(line, 0f to 0.62f, 0.16f to 0.62f, 0.28f to 0.44f, 0.38f to 0.62f, 0.62f to 0.62f, 0.76f to 0.36f, 0.9f to 0.62f, 1f to 0.62f)
    lines(line, 0.44f to 0.62f, 0.22f to 1f)
    lines(line, 0.56f to 0.62f, 0.78f to 1f)
    for ((from, to) in listOf(0.68f to 0.74f, 0.81f to 0.9f)) lines(line, 0.5f to from, 0.5f to to)

    // The pin: a circle that narrows to a point.
    val radius = size.height * 0.15f
    val center = Offset(size.width / 2, size.height * 0.2f)
    val pin = Path().apply {
        moveTo(center.x, size.height * 0.54f)
        cubicTo(center.x - radius * 0.3f, center.y + radius * 1.5f, center.x - radius, center.y + radius, center.x - radius, center.y)
        cubicTo(center.x - radius, center.y - radius * 1.34f, center.x + radius, center.y - radius * 1.34f, center.x + radius, center.y)
        cubicTo(center.x + radius, center.y + radius, center.x + radius * 0.3f, center.y + radius * 1.5f, center.x, size.height * 0.54f)
        close()
    }
    drawPath(pin, accent, style = pen())
    drawCircle(accent, radius * 0.32f, center)
}

/** Bars that grow, under a rising line. */
fun DrawScope.drawBars(line: Color, accent: Color) {
    val width = size.width * 0.13f
    listOf(0.24f, 0.36f, 0.3f, 0.5f).forEachIndexed { i, height ->
        drawRoundRect(
            color = line,
            topLeft = Offset(size.width * (0.14f + i * 0.2f), size.height * (1 - height)),
            size = Size(width, size.height * height - 2.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = pen(),
        )
    }
    lines(line, 0.04f to 0.99f, 0.96f to 0.99f)
    lines(accent, 0.2f to 0.56f, 0.4f to 0.4f, 0.6f to 0.46f, 0.8f to 0.16f)
    drawCircle(accent, 4.dp.toPx(), Offset(size.width * 0.8f, size.height * 0.16f))
}
