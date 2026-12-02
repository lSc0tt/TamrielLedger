package com.loganscott.tamrielledger.ui.components

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.PriceSource
import com.loganscott.tamrielledger.data.Tradeable
import com.loganscott.tamrielledger.ui.theme.Cinzel
import com.loganscott.tamrielledger.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Icons
// ---------------------------------------------------------------------------------------------

/** Decodes the bundled 64×64 game icons once and keeps them. Main-thread only. */
class IconCache(private val assets: AssetManager) {
    private val cache = HashMap<String, ImageBitmap?>()
    fun get(name: String): ImageBitmap? = cache.getOrPut(name) {
        runCatching { assets.open("icons/$name.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }
            .getOrNull()
    }
}

val LocalIconCache = staticCompositionLocalOf<IconCache> { error("IconCache not provided") }

/** An inventory-style slot: dark well, quality-coloured rim, the item's game icon inside. */
@Composable
fun ItemIcon(item: Tradeable, size: Dp, modifier: Modifier = Modifier) {
    val rim = Palette.quality(item.quality)
    val shape = RoundedCornerShape(size * 0.12f)
    Box(
        modifier
            .size(size)
            .background(
                Brush.radialGradient(listOf(rim.copy(alpha = 0.28f), Color(0xFF0B0805))),
                shape,
            )
            .border(1.5.dp, Brush.verticalGradient(listOf(rim, rim.copy(alpha = 0.45f))), shape),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = item.icon?.let { LocalIconCache.current.get(it) }
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize().padding(size * 0.06f),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
            )
        } else {
            Text(
                item.title.take(1),
                fontFamily = Cinzel,
                fontSize = (size.value * 0.42f).sp,
                color = rim,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Panels and dividers
// ---------------------------------------------------------------------------------------------

/** Full-screen leather backdrop with a warm lantern glow near the top. */
@Composable
fun Backdrop(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Ink)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0xFF3A2616).copy(alpha = 0.85f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.08f),
                        radius = size.maxDimension * 0.75f,
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        0.7f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f),
                    )
                )
            },
        content = content,
    )
}

/** Framed panel: a double gold rule with small diamonds at the corners. */
@Composable
fun OrnatePanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .drawBehind { drawOrnateFrame() }
            .padding(padding),
        content = content,
    )
}

private fun DrawScope.drawOrnateFrame() {
    val r = 6.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(Palette.LeatherHigh.copy(alpha = 0.92f), Palette.Leather.copy(alpha = 0.92f))),
        cornerRadius = CornerRadius(r),
    )
    drawRoundRect(Palette.GoldDeep, cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
    val inset = 4.dp.toPx()
    drawRoundRect(
        Palette.Gold.copy(alpha = 0.22f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius(r * 0.6f),
        style = Stroke(0.8.dp.toPx()),
    )
    val d = 3.5.dp.toPx()
    for (c in listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))) {
        drawDiamond(c, d, Palette.Gold)
    }
}

private fun DrawScope.drawDiamond(center: Offset, half: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - half)
        lineTo(center.x + half, center.y)
        lineTo(center.x, center.y + half)
        lineTo(center.x - half, center.y)
        close()
    }
    drawPath(p, color)
}

/** "──── ◆ TITLE ◆ ────" section heading. */
@Composable
fun OrnamentHeader(title: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FadeRule(Modifier.weight(1f), reverse = false)
        Text(
            "◆  ${title.uppercase()}  ◆",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        FadeRule(Modifier.weight(1f), reverse = true)
    }
}

@Composable
fun FadeRule(modifier: Modifier = Modifier, reverse: Boolean = false) {
    Canvas(modifier.height(1.dp)) {
        val colors = listOf(Color.Transparent, Palette.Gold.copy(alpha = 0.7f))
        drawRect(Brush.horizontalGradient(if (reverse) colors.reversed() else colors))
    }
}

/** Large screen title with a thin rule under it. */
@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title.uppercase(), style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
            )
        }
        Row(Modifier.padding(top = 8.dp).width(220.dp), verticalAlignment = Alignment.CenterVertically) {
            FadeRule(Modifier.weight(1f))
            Canvas(Modifier.size(10.dp)) { drawDiamond(center, size.minDimension / 2, Palette.Gold) }
            FadeRule(Modifier.weight(1f), reverse = true)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Gold
// ---------------------------------------------------------------------------------------------

@Composable
fun Coin(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Brush.radialGradient(listOf(Palette.GoldBright, Palette.Gold, Palette.GoldDeep), center = center - Offset(r * 0.3f, r * 0.3f), radius = r * 1.3f), r)
        drawCircle(Color(0xFF5E4718), r, style = Stroke(r * 0.14f))
        drawCircle(Palette.GoldDeep.copy(alpha = 0.8f), r * 0.55f, style = Stroke(r * 0.1f))
    }
}

/** A gold amount with a coin, e.g. "12,620 ●". */
@Composable
fun GoldAmount(text: String, style: TextStyle, modifier: Modifier = Modifier, coinSize: Dp? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, style = style)
        Coin(coinSize ?: (style.fontSize.value * 0.7f).dp)
    }
}

/** Small caption describing where a price came from. */
@Composable
fun priceSourceText(rec: PriceRecord): String = when (rec.source) {
    PriceSource.MINE -> "Your price · ${Format.ago(rec.myAt ?: 0)}"
    PriceSource.TTC -> "Trade Centre avg · ${Format.ago(rec.ttcAt ?: 0)}"
    null -> "No price yet — tap to set"
}

@Composable
fun TrendBadge(trend: Double?, modifier: Modifier = Modifier) {
    if (trend == null || abs(trend) < 0.005) return
    val up = trend > 0
    Text(
        (if (up) "▲ " else "▼ ") + "${(abs(trend) * 100).let { if (it >= 10) "%.0f".format(it) else "%.1f".format(it) }}%",
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
        color = if (up) Palette.Moss else Palette.Ember,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------------------------
// Inputs
// ---------------------------------------------------------------------------------------------

@Composable
fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) Palette.Gold else Palette.LeatherLine),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = Palette.GoldDeep.copy(alpha = 0.18f),
            contentColor = Palette.GoldBright,
            disabledContentColor = Palette.ParchmentFaint,
        ),
    ) {
        // Clear the style's own colour so the button's enabled/disabled content colour applies.
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge.copy(color = Color.Unspecified))
    }
}

@Composable
fun themedFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Palette.Gold,
    unfocusedBorderColor = Palette.GoldDeep,
    focusedContainerColor = Color(0x66000000),
    unfocusedContainerColor = Color(0x44000000),
    cursorColor = Palette.GoldBright,
    focusedLabelColor = Palette.Gold,
    unfocusedLabelColor = Palette.ParchmentDim,
    focusedPlaceholderColor = Palette.ParchmentFaint,
    unfocusedPlaceholderColor = Palette.ParchmentFaint,
)

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Search…", style = MaterialTheme.typography.bodyMedium.copy(color = Color.Unspecified)) },
        leadingIcon = { SearchGlyph(Modifier.size(20.dp), Palette.ParchmentDim) },
        trailingIcon = if (value.isNotEmpty()) {
            { Text("✕", color = Palette.ParchmentDim, modifier = Modifier.padding(8.dp).clickableNoRipple { onValueChange("") }) }
        } else null,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = themedFieldColors(),
        shape = RoundedCornerShape(4.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    )
}

@Composable
fun CategoryChips(categories: List<String>, selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(listOf<String?>(null) + categories) { cat ->
            val isSel = cat == selected
            FilterChip(
                selected = isSel,
                onClick = { onSelect(cat) },
                label = { Text(cat ?: "All", style = MaterialTheme.typography.labelMedium.copy(color = Color.Unspecified)) },
                shape = RoundedCornerShape(3.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Palette.Leather.copy(alpha = 0.8f),
                    labelColor = Palette.ParchmentDim,
                    selectedContainerColor = Palette.GoldDeep.copy(alpha = 0.45f),
                    selectedLabelColor = Palette.GoldBright,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSel,
                    borderColor = Palette.LeatherLine,
                    selectedBorderColor = Palette.Gold,
                ),
            )
        }
    }
}

/** A row of mutually exclusive chips, e.g. PC / Xbox / PlayStation. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { opt ->
            val isSel = opt == selected
            FilterChip(
                selected = isSel,
                onClick = { onSelect(opt) },
                label = { Text(label(opt), style = MaterialTheme.typography.labelMedium.copy(color = Color.Unspecified)) },
                shape = RoundedCornerShape(3.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Palette.Ink.copy(alpha = 0.5f),
                    labelColor = Palette.ParchmentDim,
                    selectedContainerColor = Palette.GoldDeep.copy(alpha = 0.45f),
                    selectedLabelColor = Palette.GoldBright,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true, selected = isSel,
                    borderColor = Palette.LeatherLine, selectedBorderColor = Palette.Gold,
                ),
            )
        }
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, onClick = onClick)

// ---------------------------------------------------------------------------------------------
// Hand-drawn glyphs (tab bar etc.)
// ---------------------------------------------------------------------------------------------

@Composable
fun ScalesGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawCircle(color, w * 0.06f, Offset(w * 0.5f, h * 0.12f))
        drawLine(color, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.86f), w * 0.08f)
        drawLine(color, Offset(w * 0.3f, h * 0.9f), Offset(w * 0.7f, h * 0.9f), w * 0.09f)
        drawLine(color, Offset(w * 0.1f, h * 0.24f), Offset(w * 0.9f, h * 0.24f), w * 0.07f)
        for (cx in listOf(w * 0.18f, w * 0.82f)) {
            drawLine(color, Offset(cx, h * 0.26f), Offset(cx - w * 0.14f, h * 0.56f), w * 0.04f)
            drawLine(color, Offset(cx, h * 0.26f), Offset(cx + w * 0.14f, h * 0.56f), w * 0.04f)
            drawArc(color, 0f, 180f, true, Offset(cx - w * 0.16f, h * 0.46f), Size(w * 0.32f, h * 0.2f))
        }
    }
}

@Composable
fun BookGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val stroke = Stroke(w * 0.075f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val left = Path().apply {
            moveTo(w * 0.5f, h * 0.28f); quadraticTo(w * 0.3f, h * 0.16f, w * 0.06f, h * 0.2f)
            lineTo(w * 0.06f, h * 0.8f); quadraticTo(w * 0.3f, h * 0.76f, w * 0.5f, h * 0.88f); close()
        }
        val right = Path().apply {
            moveTo(w * 0.5f, h * 0.28f); quadraticTo(w * 0.7f, h * 0.16f, w * 0.94f, h * 0.2f)
            lineTo(w * 0.94f, h * 0.8f); quadraticTo(w * 0.7f, h * 0.76f, w * 0.5f, h * 0.88f); close()
        }
        drawPath(left, color, style = stroke)
        drawPath(right, color, style = stroke)
        for (y in listOf(0.38f, 0.5f, 0.62f)) {
            drawLine(color.copy(alpha = 0.7f), Offset(w * 0.15f, h * y), Offset(w * 0.4f, h * (y + 0.03f)), w * 0.04f)
            drawLine(color.copy(alpha = 0.7f), Offset(w * 0.6f, h * (y + 0.03f)), Offset(w * 0.85f, h * y), w * 0.04f)
        }
    }
}

@Composable
fun CogGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val teeth = 8
        for (i in 0 until teeth) {
            rotate(i * 360f / teeth) {
                drawRect(color, Offset(center.x - r * 0.14f, center.y - r * 0.98f), Size(r * 0.28f, r * 0.4f))
            }
        }
        drawCircle(color, r * 0.68f)
        drawCircle(Palette.Leather, r * 0.3f)
    }
}

/** Heater shield with a cross: the Characters tab. */
@Composable
fun ShieldGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val shield = Path().apply {
            moveTo(w * 0.14f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.48f)
            quadraticTo(w * 0.84f, h * 0.8f, w * 0.5f, h * 0.94f)
            quadraticTo(w * 0.16f, h * 0.8f, w * 0.14f, h * 0.48f)
            close()
        }
        drawPath(shield, color, style = Stroke(w * 0.08f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(color, Offset(w * 0.5f, h * 0.26f), Offset(w * 0.5f, h * 0.76f), w * 0.07f)
        drawLine(color, Offset(w * 0.3f, h * 0.42f), Offset(w * 0.7f, h * 0.42f), w * 0.07f)
    }
}

/** Head and shoulders: the Profile tab. */
@Composable
fun BustGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawCircle(color, w * 0.19f, Offset(w * 0.5f, h * 0.32f), style = Stroke(w * 0.08f))
        val shoulders = Path().apply {
            moveTo(w * 0.12f, h * 0.92f)
            quadraticTo(w * 0.14f, h * 0.6f, w * 0.5f, h * 0.6f)
            quadraticTo(w * 0.86f, h * 0.6f, w * 0.88f, h * 0.92f)
        }
        drawPath(shoulders, color, style = Stroke(w * 0.08f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

/** A rising price line over an axis: the Market tab. */
@Composable
fun ChartGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val round = androidx.compose.ui.graphics.StrokeCap.Round
        drawLine(color, Offset(w * 0.1f, h * 0.1f), Offset(w * 0.1f, h * 0.9f), w * 0.07f, cap = round)
        drawLine(color, Offset(w * 0.1f, h * 0.9f), Offset(w * 0.92f, h * 0.9f), w * 0.07f, cap = round)
        val line = Path().apply {
            moveTo(w * 0.2f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.48f)
            lineTo(w * 0.58f, h * 0.6f)
            lineTo(w * 0.86f, h * 0.24f)
        }
        drawPath(
            line, color,
            style = Stroke(w * 0.08f, cap = round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
        )
        drawCircle(color, w * 0.07f, Offset(w * 0.86f, h * 0.24f))
    }
}

@Composable
fun SearchGlyph(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val r = size.minDimension * 0.3f
        val c = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(color, r, c, style = Stroke(size.width * 0.1f))
        val a = Math.toRadians(45.0)
        drawLine(
            color,
            Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()),
            Offset(size.width * 0.92f, size.height * 0.92f),
            size.width * 0.12f,
        )
    }
}
