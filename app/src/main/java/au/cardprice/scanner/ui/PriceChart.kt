package au.cardprice.scanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import au.cardprice.scanner.data.PricePoint

@Composable
fun PriceChart(points: List<PricePoint>, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = "Price history line chart" }) {
        if (points.size < 2) return@Canvas
        val min = points.minOf { it.price }
        val max = points.maxOf { it.price }
        val span = (max - min).takeIf { it > 0 } ?: 1.0
        val d0 = points.first().epochDay
        val days = (points.last().epochDay - d0).coerceAtLeast(1)
        val pad = 8.dp.toPx()
        fun x(p: PricePoint) = (p.epochDay - d0).toFloat() / days * size.width
        fun y(p: PricePoint) = size.height - pad - ((p.price - min) / span).toFloat() * (size.height - 2 * pad)

        val line = Path().apply {
            points.forEachIndexed { i, p -> if (i == 0) moveTo(x(p), y(p)) else lineTo(x(p), y(p)) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, C.Accent.copy(alpha = 0.12f))
        drawPath(line, C.Accent, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
    }
}
