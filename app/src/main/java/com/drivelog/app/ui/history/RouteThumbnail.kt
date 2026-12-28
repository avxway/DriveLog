package com.drivelog.app.ui.history

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.drivelog.app.model.RouteOutline

/** The shape of the route, with a ring at the start and a dot at the end. Leaves its place empty without one. */
@Composable
fun RouteThumbnail(outline: RouteOutline?, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val endColor = MaterialTheme.colorScheme.onSurface
    Spacer(
        modifier
            .size(52.dp)
            .drawWithCache {
                val margin = 5.dp.toPx()
                val side = size.minDimension - 2 * margin
                fun at(outline: RouteOutline, i: Int) =
                    Offset(margin + outline.xs[i] * side, margin + outline.ys[i] * side)
                val path = Path()
                if (outline != null) {
                    at(outline, 0).let { path.moveTo(it.x, it.y) }
                    for (i in 1..outline.xs.lastIndex) at(outline, i).let { path.lineTo(it.x, it.y) }
                }
                val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    if (outline == null) return@onDrawBehind
                    drawPath(path, lineColor, style = line)
                    drawCircle(endColor, 3.dp.toPx(), at(outline, 0), style = Stroke(1.5.dp.toPx()))
                    drawCircle(endColor, 3.5.dp.toPx(), at(outline, outline.xs.lastIndex))
                }
            },
    )
}
