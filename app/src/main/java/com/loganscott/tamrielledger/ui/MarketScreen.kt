package com.loganscott.tamrielledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.SeriesState
import com.loganscott.tamrielledger.data.GearPiece
import com.loganscott.tamrielledger.data.Pt
import com.loganscott.tamrielledger.data.Quality
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.data.Traits
import com.loganscott.tamrielledger.data.Tradeable
import com.loganscott.tamrielledger.ui.components.CategoryChips
import com.loganscott.tamrielledger.ui.components.ChoiceRow
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.PriceChart
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.SearchField
import com.loganscott.tamrielledger.ui.components.Sparkline
import com.loganscott.tamrielledger.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Chart time ranges. Prices are recorded once a day, so 1D compares today with yesterday. */
enum class Range(val label: String, val days: Long?) {
    D1("1D", 1), W1("1W", 7), M1("1M", 30), M3("3M", 91), M6("6M", 182), Y1("1Y", 365), ALL("All", null);

    fun slice(points: List<Pt>): List<Pt> {
        val d = days ?: return points
        val from = LocalDate.now(ZoneOffset.UTC).minusDays(d)
        return points.filter { !it.day.isBefore(from) }
    }
}

private val LONG_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy")

/** Change from the first to the last point, as a fraction. */
private fun change(points: List<Pt>): Double? {
    if (points.size < 2) return null
    val first = points.first().price
    return if (first > 0) (points.last().price - first) / first else null
}

@Composable
fun MarketScreen(vm: AppViewModel, state: SavedState, contentPadding: PaddingValues) {
    var range by rememberSaveable { mutableStateOf(Range.M1) }
    LaunchedEffect(state.server) { vm.loadResourceSeries() }

    val open = vm.marketOpen
    if (open != null) {
        BackHandler { vm.marketOpen = null }
        val gear = vm.catalog.gearById[open]
        if (gear != null) GearChart(vm, state, gear, range, { range = it }, contentPadding)
        else vm.catalog.byId[open]?.let { MaterialChart(vm, state, it, range, { range = it }, contentPadding) }
            ?: run { vm.marketOpen = null }
        return
    }
    MarketList(vm, state, range, { range = it }, contentPadding)
}

// ---------------------------------------------------------------------------------------------
// List
// ---------------------------------------------------------------------------------------------

@Composable
private fun MarketList(vm: AppViewModel, state: SavedState, range: Range, onRange: (Range) -> Unit, contentPadding: PaddingValues) {
    var gearMode by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val series = (vm.resourceSeries as? SeriesState.Ready)?.series.orEmpty()
    val gearIndex = rememberGearIndex(vm.catalog, state)
    val firstDay = series.values.mapNotNull { it.firstOrNull()?.day }.minOrNull()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 24.dp),
    ) {
        item { ScreenTitle("Market", "Prices over time, like the stock exchange") }
        item { HistoryNote(firstDay, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        item { RangeRow(range, onRange, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        item {
            ChoiceRow(
                options = listOf(false, true),
                selected = gearMode,
                label = { if (it) "Weapons & Armor" else "Materials" },
                onSelect = { gearMode = it; category = null },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item { SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp)) }
        item {
            CategoryChips(
                if (gearMode) vm.catalog.gearSlots else vm.catalog.categories,
                category, { category = it }, Modifier.padding(vertical = 10.dp),
            )
        }

        if (gearMode) {
            filterGear(vm.catalog.gear, query, category).groupBy { it.set }.forEach { (set, pieces) ->
                item(key = "mg-$set") { OrnamentHeader(set, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                items(pieces, key = { "m-" + it.id }) { g ->
                    GearRow(g, priceRange(gearIndex[g.id], state)) { vm.marketOpen = g.id }
                }
            }
        } else {
            if (vm.resourceSeries is SeriesState.Loading) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Spinner() } }
            }
            filterResources(vm.catalog.items, query, category).groupBy { it.category }.forEach { (cat, resources) ->
                item(key = "mh-$cat") { OrnamentHeader(cat, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                items(resources, key = { "m-" + it.id }) { r ->
                    val pts = range.slice(series[r.id].orEmpty())
                    TickerRow(r, pts, state.prices[r.id]?.ttcPrice ?: pts.lastOrNull()?.price) { vm.marketOpen = r.id }
                }
            }
        }
    }
}

@Composable
private fun TickerRow(item: Tradeable, points: List<Pt>, price: Double?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(item, 44.dp)
        Text(
            item.title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            maxLines = 2,
        )
        Sparkline(points, Modifier.width(64.dp).height(28.dp))
        Column(Modifier.width(92.dp), horizontalAlignment = Alignment.End) {
            if (price != null) GoldAmount(Format.unit(price), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 13.dp)
            else Text("—", style = MaterialTheme.typography.titleMedium)
            ChangeText(change(points))
        }
    }
}

@Composable
private fun ChangeText(c: Double?, big: Boolean = false) {
    val style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
    if (c == null) {
        Text("—", style = style, color = Palette.ParchmentFaint)
        return
    }
    val flat = abs(c) < 0.0005
    val pct = abs(c) * 100
    Text(
        when {
            flat -> "● 0.0%"
            c > 0 -> "▲ %.1f%%".format(pct)
            else -> "▼ %.1f%%".format(pct)
        },
        style = style,
        color = when { flat -> Palette.ParchmentDim; c > 0 -> Palette.Moss; else -> Palette.Ember },
    )
}

@Composable
private fun RangeRow(range: Range, onRange: (Range) -> Unit, modifier: Modifier = Modifier) {
    ChoiceRow(
        options = Range.entries,
        selected = range,
        label = { it.label },
        onSelect = onRange,
        modifier = modifier.horizontalScroll(rememberScrollState()),
    )
}

@Composable
private fun HistoryNote(firstDay: LocalDate?, modifier: Modifier = Modifier) {
    val days = firstDay?.let { java.time.temporal.ChronoUnit.DAYS.between(it, LocalDate.now(ZoneOffset.UTC)) + 1 }
    if (days != null && days >= 365) return
    Text(
        if (firstDay == null) "Price history is recorded once a day. Charts fill in as the days go by."
        else "Recording since ${firstDay.format(LONG_DATE)} ($days day${if (days == 1L) "" else "s"}). " +
            "Longer ranges fill in as the days go by.",
        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
        modifier = modifier,
    )
}

@Composable
private fun Spinner() = CircularProgressIndicator(Modifier.size(28.dp), color = Palette.Gold, strokeWidth = 2.dp)

// ---------------------------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------------------------

@Composable
private fun MaterialChart(
    vm: AppViewModel, state: SavedState, item: Tradeable, range: Range, onRange: (Range) -> Unit, contentPadding: PaddingValues,
) {
    val all = (vm.resourceSeries as? SeriesState.Ready)?.series?.get(item.key).orEmpty()
    ChartPage(vm, item, item.subtitle, all, range, onRange, contentPadding, loading = vm.resourceSeries is SeriesState.Loading) {}
}

@Composable
private fun GearChart(
    vm: AppViewModel, state: SavedState, piece: GearPiece, range: Range, onRange: (Range) -> Unit, contentPadding: PaddingValues,
) {
    LaunchedEffect(piece.id, state.server) { vm.loadGearSeries(piece.id) }
    val seriesState = vm.gearSeries[piece.id]
    val series = (seriesState as? SeriesState.Ready)?.series.orEmpty()
    val variants = rememberGearIndex(vm.catalog, state)[piece.id].orEmpty()

    // Default to the most valuable Legendary trait (or the highest quality there is).
    val qualities = (variants.map { it.qualityIndex } + series.keys.mapNotNull { it.substringBefore('|').toIntOrNull() })
        .distinct().sortedDescending()
    var quality by rememberSaveable(piece.id) { mutableStateOf(qualities.firstOrNull() ?: Quality.LEGENDARY.ordinal) }
    val traits = (variants.filter { it.qualityIndex == quality }.map { it.trait } +
        series.keys.filter { it.startsWith("$quality|") }.mapNotNull { it.substringAfter('|').toIntOrNull() })
        .distinct()
        .sortedByDescending { t -> state.prices[piece.variant(quality, t).key]?.price ?: 0.0 }
    var trait by rememberSaveable(piece.id, quality) { mutableStateOf(traits.firstOrNull() ?: 0) }

    val variant = piece.variant(quality, trait)
    val points = series["$quality|$trait"].orEmpty()

    ChartPage(vm, variant, "${piece.set} · ${piece.type}", points, range, onRange, contentPadding, loading = seriesState !is SeriesState.Ready) {
        Text("QUALITY", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        ChoiceRow(qualities, quality, { Quality.fromIndex(it).label }, { quality = it }, Modifier.horizontalScroll(rememberScrollState()))
        Spacer(Modifier.height(6.dp))
        Text("TRAIT", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        ChoiceRow(traits, trait, { Traits.name(it) }, { trait = it }, Modifier.horizontalScroll(rememberScrollState()))
    }
}

@Composable
private fun ChartPage(
    vm: AppViewModel,
    item: Tradeable,
    caption: String,
    all: List<Pt>,
    range: Range,
    onRange: (Range) -> Unit,
    contentPadding: PaddingValues,
    loading: Boolean,
    selectors: @Composable () -> Unit,
) {
    val points = range.slice(all)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = { vm.marketOpen = null }) {
                Text("‹  MARKET", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(item, 64.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall)
                    Text(caption, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Column { selectors() } }
        item {
            OrnatePanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    val last = points.lastOrNull()?.price ?: all.lastOrNull()?.price
                    if (last != null) GoldAmount(Format.unit(last), MaterialTheme.typography.displayMedium, coinSize = 24.dp)
                    else Text("No price yet", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.padding(bottom = 6.dp)) {
                        ChangeText(change(points), big = true)
                        Text(range.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                RangeRow(range, onRange)
                Spacer(Modifier.height(8.dp))
                when {
                    loading && all.isEmpty() -> Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner() }
                    points.size < 2 -> {
                        PriceChart(points, height = 160.dp)
                        Text(
                            if (all.size < 2) "Only one day recorded so far. The line appears after the next daily update."
                            else "Not enough days in this range yet. Try a longer range.",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        )
                    }
                    else -> {
                        PriceChart(points)
                        Text("Press and drag on the chart to see each day.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { StatsPanel(points, all, range) }
    }
}

@Composable
private fun StatsPanel(points: List<Pt>, all: List<Pt>, range: Range) {
    OrnatePanel(Modifier.fillMaxWidth()) {
        Text("RECORD BOOK", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        Spacer(Modifier.height(6.dp))
        val hi = points.maxByOrNull { it.price }
        val lo = points.minByOrNull { it.price }
        val ath = all.maxByOrNull { it.price }
        val atl = all.minByOrNull { it.price }
        StatRow("${range.label} high", hi)
        StatRow("${range.label} low", lo)
        Spacer(Modifier.height(6.dp))
        StatRow("All-time high", ath)
        StatRow("All-time low", atl)
        all.firstOrNull()?.let {
            Text(
                "All-time = since recording began on ${it.day.format(LONG_DATE)}.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun StatRow(label: String, pt: Pt?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (pt == null) Text("—", style = MaterialTheme.typography.bodyLarge)
        else {
            Column(horizontalAlignment = Alignment.End) {
                GoldAmount(Format.unit(pt.price), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 13.dp)
                Text(pt.day.format(LONG_DATE), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
