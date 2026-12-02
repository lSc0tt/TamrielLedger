package com.loganscott.tamrielledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.Pt
import com.loganscott.tamrielledger.ui.theme.Garamond
import com.loganscott.tamrielledger.ui.theme.Palette
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val DAY = DateTimeFormatter.ofPattern("MMM d")
private val DAY_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy")

/**
 * Single-series price line, stock-ticker style:
 *  - 2dp gold line with a faint wash beneath, recessive 1px gridlines, clean y ticks (1K / 10K)
 *  - the range's high and low marked with ringed dots and labels
 *  - press and drag to scrub: a crosshair snaps to the nearest day and a tooltip shows date + price
 * Text uses text colours, never the line colour.
 */
@Composable
fun PriceChart(points: List<Pt>, modifier: Modifier = Modifier, height: Dp = 240.dp) {
    val measurer = rememberTextMeasurer()
    var scrub by remember(points) { mutableStateOf<Int?>(null) }
    val axisStyle = TextStyle(fontFamily = Garamond, fontSize = 12.sp, color = Palette.ParchmentDim, fontFeatureSettings = "lnum")
    val tipStyle = TextStyle(fontFamily = Garamond, fontSize = 14.sp, color = Palette.Parchment, fontFeatureSettings = "lnum")
    val markStyle = TextStyle(fontFamily = Garamond, fontSize = 12.sp, color = Palette.Parchment, fontFeatureSettings = "lnum")

    val description = if (points.isEmpty()) "No price history" else
        "Price from ${points.first().day.format(DAY)} to ${points.last().day.format(DAY)}: " +
            "${Format.unit(points.first().price)} to ${Format.unit(points.last().price)} gold"

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .pointerInput(points) {
                detectTapGestures(
                    onPress = { o ->
                        scrub = nearestIndex(o.x, size.width.toFloat(), points.size)
                        tryAwaitRelease()
                        scrub = null
                    },
                )
            }
            .pointerInput(points) {
                detectDragGestures(
                    onDragStart = { o -> scrub = nearestIndex(o.x, size.width.toFloat(), points.size) },
                    onDrag = { change, _ -> scrub = nearestIndex(change.position.x, size.width.toFloat(), points.size) },
                    onDragEnd = { scrub = null },
                    onDragCancel = { scrub = null },
                )
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            if (points.isEmpty()) return@Canvas
            val prices = points.map { it.price }
            val ticks = niceTicks(prices.min(), prices.max())
            val yMin = ticks.first(); val yMax = ticks.last()

            val labelW = ticks.maxOf { measurer.measure(Format.compact(it), axisStyle).size.width }.toFloat()
            val left = labelW + 8.dp.toPx()
            val right = size.width - 6.dp.toPx()
            val top = 26.dp.toPx()      // room for the scrub tooltip
            val bottom = size.height - 22.dp.toPx()
            val xOf = { i: Int -> if (points.size == 1) (left + right) / 2 else left + (right - left) * i / (points.size - 1) }
            val yOf = { p: Double -> (bottom - (bottom - top) * ((p - yMin) / (yMax - yMin))).toFloat() }

            // Gridlines and y labels.
            for (t in ticks) {
                val y = yOf(t)
                drawLine(Palette.LeatherLine, Offset(left, y), Offset(right, y), 1f)
                val l = measurer.measure(Format.compact(t), axisStyle)
                drawText(l, topLeft = Offset(left - l.size.width - 6.dp.toPx(), y - l.size.height / 2))
            }
            // X labels: first and last day (plus middle when there's room).
            val xLabels = if (points.size >= 5) listOf(0, points.size / 2, points.lastIndex) else listOf(0, points.lastIndex).distinct()
            for (i in xLabels) {
                val l = measurer.measure(points[i].day.format(DAY), axisStyle)
                val x = (xOf(i) - l.size.width / 2).coerceIn(left, right - l.size.width)
                drawText(l, topLeft = Offset(x, bottom + 4.dp.toPx()))
            }

            // Wash + line.
            val line = Path()
            points.forEachIndexed { i, p -> if (i == 0) line.moveTo(xOf(i), yOf(p.price)) else line.lineTo(xOf(i), yOf(p.price)) }
            if (points.size > 1) {
                val area = Path().apply {
                    addPath(line)
                    lineTo(xOf(points.lastIndex), bottom)
                    lineTo(xOf(0), bottom)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(Palette.Gold.copy(alpha = 0.14f), Palette.Gold.copy(alpha = 0.02f)), startY = top, endY = bottom))
                drawPath(line, Palette.Gold, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // High / low markers for this range.
            val hi = prices.indices.maxBy { prices[it] }
            val lo = prices.indices.minBy { prices[it] }
            if (points.size > 1 && prices[hi] != prices[lo]) {
                marker(measurer, markStyle, Offset(xOf(hi), yOf(prices[hi])), "High ${Format.compact(prices[hi])}", above = true, left, right)
                marker(measurer, markStyle, Offset(xOf(lo), yOf(prices[lo])), "Low ${Format.compact(prices[lo])}", above = false, left, right)
            } else {
                drawCircle(Palette.Leather, 6.dp.toPx(), Offset(xOf(points.lastIndex), yOf(prices.last())))
                drawCircle(Palette.Gold, 4.dp.toPx(), Offset(xOf(points.lastIndex), yOf(prices.last())))
            }

            // Scrub crosshair + tooltip.
            scrub?.let { i ->
                val x = xOf(i); val y = yOf(prices[i])
                drawLine(Palette.ParchmentDim, Offset(x, top), Offset(x, bottom), 1f)
                drawCircle(Palette.Leather, 7.dp.toPx(), Offset(x, y))
                drawCircle(Palette.GoldBright, 5.dp.toPx(), Offset(x, y))
                val tip = measurer.measure("${points[i].day.format(DAY_YEAR)}  ·  ${Format.unit(prices[i])} g", tipStyle)
                val pad = 6.dp.toPx()
                val tx = (x - tip.size.width / 2).coerceIn(left, right - tip.size.width)
                drawRoundRect(
                    Palette.LeatherHigh,
                    topLeft = Offset(tx - pad, 0f),
                    size = Size(tip.size.width + pad * 2, tip.size.height + pad),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(
                    Palette.GoldDeep,
                    topLeft = Offset(tx - pad, 0f),
                    size = Size(tip.size.width + pad * 2, tip.size.height + pad),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(1f),
                )
                drawText(tip, topLeft = Offset(tx, pad / 2))
            }
        }
    }
}

private fun DrawScope.marker(
    measurer: TextMeasurer, style: TextStyle, at: Offset, text: String, above: Boolean, left: Float, right: Float,
) {
    // 8dp dot with a 2dp ring in the surface colour so it stands off the line.
    drawCircle(Palette.Leather, 6.dp.toPx(), at)
    drawCircle(Palette.GoldBright, 4.dp.toPx(), at)
    val l = measurer.measure(text, style)
    val x = (at.x - l.size.width / 2).coerceIn(left, right - l.size.width)
    val y = if (above) at.y - l.size.height - 6.dp.toPx() else at.y + 6.dp.toPx()
    drawText(l, topLeft = Offset(x, y))
}

private fun nearestIndex(x: Float, width: Float, count: Int): Int? {
    if (count == 0) return null
    if (count == 1) return 0
    return ((x / width) * (count - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(0, count - 1)
}

/** 3–5 round tick values spanning [lo, hi]. */
private fun niceTicks(lo: Double, hi: Double): List<Double> {
    if (lo == hi) {
        val pad = if (lo == 0.0) 1.0 else abs(lo) * 0.1
        return niceTicks(lo - pad, hi + pad)
    }
    val rough = (hi - lo) / 4
    val mag = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= rough }
    val start = floor(lo / step) * step
    val end = ceil(hi / step) * step
    return generateSequence(start) { it + step }.takeWhile { it <= end + step / 2 }.toList().map { maxOf(0.0, it) }.distinct()
}

/** Tiny trend line for list rows. */
@Composable
fun Sparkline(points: List<Pt>, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val prices = points.map { it.price }
        val lo = prices.min(); val hi = prices.max()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = size.width * i / (points.size - 1)
            val y = (size.height - size.height * ((p.price - lo) / span)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Palette.Gold.copy(alpha = 0.8f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
