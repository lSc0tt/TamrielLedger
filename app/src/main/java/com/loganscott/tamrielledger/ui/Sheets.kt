package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.Catalog
import com.loganscott.tamrielledger.data.GearPiece
import com.loganscott.tamrielledger.data.GearVariant
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.PriceSource
import com.loganscott.tamrielledger.data.Quality
import com.loganscott.tamrielledger.data.Resource
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.data.Tradeable
import com.loganscott.tamrielledger.data.Traits
import com.loganscott.tamrielledger.ui.components.CategoryChips
import com.loganscott.tamrielledger.ui.components.ChoiceRow
import com.loganscott.tamrielledger.ui.components.FadeRule
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.SearchField
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

// ---------------------------------------------------------------------------------------------
// Filtering and gear helpers
// ---------------------------------------------------------------------------------------------

/** Filters the materials by search text and category. */
fun filterResources(all: List<Resource>, query: String, category: String?): List<Resource> {
    val q = query.trim()
    return all.filter { r ->
        (category == null || r.category == category) &&
            (q.isEmpty() || r.name.contains(q, ignoreCase = true) || r.category.contains(q, ignoreCase = true))
    }
}

/** Filters gear by search text (name, set or type) and slot (Weapons / Armor / Jewelry). */
fun filterGear(all: List<GearPiece>, query: String, slot: String?): List<GearPiece> {
    val q = query.trim()
    return all.filter { g ->
        (slot == null || g.slot == slot) &&
            (q.isEmpty() || g.name.contains(q, true) || g.set.contains(q, true) || g.type.contains(q, true))
    }
}

/** Every quality+trait of each gear piece that has a price, built once per price-book change. */
@Composable
fun rememberGearIndex(catalog: Catalog, state: SavedState): Map<String, List<GearVariant>> = remember(state.prices) {
    val out = HashMap<String, MutableList<GearVariant>>()
    for (key in state.prices.keys) {
        val v = if (GearVariant.isGearKey(key)) catalog.tradeable(key) as? GearVariant else null
        if (v != null) out.getOrPut(v.piece.id) { mutableListOf() } += v
    }
    out
}

/** Lowest and highest price across a piece's qualities and traits. */
fun priceRange(variants: List<GearVariant>?, state: SavedState): Pair<Double, Double>? {
    val prices = variants.orEmpty().mapNotNull { state.prices[it.key]?.price }
    return if (prices.isEmpty()) null else prices.min() to prices.max()
}

// ---------------------------------------------------------------------------------------------
// Rows
// ---------------------------------------------------------------------------------------------

/** One item row: icon, name, caption, price on the right. */
@Composable
fun ResourceRow(
    item: Tradeable,
    record: PriceRecord,
    caption: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {
        val p = record.price
        if (p != null) GoldAmount(Format.unit(p), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright))
        else Text("—", style = MaterialTheme.typography.titleMedium)
    },
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemIcon(item, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
            Text(caption, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

/** A gear piece row showing its price range across traits. */
@Composable
fun GearRow(piece: GearPiece, range: Pair<Double, Double>?, onClick: () -> Unit) {
    // Show the piece at Legendary quality so the frame is gold, like a top drop.
    ResourceRow(
        item = piece.variant(Quality.LEGENDARY.ordinal, 0),
        record = PriceRecord(),
        caption = piece.type,
        onClick = onClick,
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                if (range == null) Text("—", style = MaterialTheme.typography.titleMedium)
                else {
                    GoldAmount(Format.total(range.second), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 14.dp)
                    Text("from ${Format.total(range.first)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Quality & trait chooser
// ---------------------------------------------------------------------------------------------

/**
 * Lists a gear piece's prices for one quality, one row per trait. Tapping a trait calls [onPick].
 */
@Composable
fun VariantChooser(
    piece: GearPiece,
    variants: List<GearVariant>,
    state: SavedState,
    onPick: (GearVariant) -> Unit,
) {
    val qualities = variants.map { it.qualityIndex }.distinct().sortedDescending()
    var quality by rememberSaveable(piece.id) { mutableStateOf(qualities.firstOrNull() ?: Quality.LEGENDARY.ordinal) }

    Column {
        Text("QUALITY", style = MaterialTheme.typography.labelMedium, color = Palette.Gold, modifier = Modifier.padding(horizontal = 16.dp))
        ChoiceRow(
            options = qualities,
            selected = quality,
            label = { Quality.fromIndex(it).label },
            onSelect = { quality = it },
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text("TRAIT", style = MaterialTheme.typography.labelMedium, color = Palette.Gold, modifier = Modifier.padding(horizontal = 16.dp))
        val rows = variants.filter { it.qualityIndex == quality }
            .map { it to state.prices[it.key]?.price }
            .sortedByDescending { it.second ?: -1.0 }
        if (rows.isEmpty()) {
            Text(
                "No prices for this quality yet.",
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                modifier = Modifier.padding(16.dp),
            )
        }
        rows.forEach { (v, price) ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(v) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Traits.name(v.trait), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (price != null) GoldAmount(Format.unit(price), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 14.dp)
                else Text("—", style = MaterialTheme.typography.titleMedium)
                Text("  ›", style = MaterialTheme.typography.titleMedium, color = Palette.ParchmentFaint)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Picker sheet (materials or gear)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourcePickerSheet(vm: AppViewModel, state: SavedState, onDismiss: () -> Unit, onPick: (Tradeable) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    var gearMode by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var openGear by rememberSaveable { mutableStateOf<String?>(null) }
    val gearIndex = rememberGearIndex(vm.catalog, state)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.Leather,
        dragHandle = { FadeRule(Modifier.padding(vertical = 14.dp).width(120.dp)) },
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            val piece = openGear?.let { vm.catalog.gearById[it] }
            if (piece != null) {
                // Step 2 for gear: choose quality and trait.
                TextButton(onClick = { openGear = null }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("‹  BACK", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(piece.variant(Quality.LEGENDARY.ordinal, 0), 56.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(piece.name, style = MaterialTheme.typography.titleLarge)
                        Text("${piece.set} · ${piece.type}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    VariantChooser(piece, gearIndex[piece.id].orEmpty(), state) { onPick(it) }
                }
                return@Column
            }

            Text("CHOOSE AN ITEM", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            ChoiceRow(
                options = listOf(false, true),
                selected = gearMode,
                label = { if (it) "Weapons & Armor" else "Materials" },
                onSelect = { gearMode = it; category = null },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            )
            SearchField(query, { query = it }, Modifier.padding(16.dp))
            CategoryChips(if (gearMode) vm.catalog.gearSlots else vm.catalog.categories, category, { category = it })
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f)) {
                if (gearMode) {
                    val list = filterGear(vm.catalog.gear, query, category)
                    items(list, key = { it.id }) { g ->
                        GearRow(g, priceRange(gearIndex[g.id], state)) { openGear = g.id }
                    }
                    if (list.isEmpty()) item { EmptyNote() }
                } else {
                    val list = filterResources(vm.catalog.items, query, category)
                    items(list, key = { it.id }) { r ->
                        ResourceRow(r, state.prices[r.id] ?: PriceRecord(), r.category, onClick = { onPick(r) })
                    }
                    if (list.isEmpty()) item { EmptyNote() }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote() {
    Text(
        "Nothing in the ledger by that name.",
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
        modifier = Modifier.padding(24.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// Price detail
// ---------------------------------------------------------------------------------------------

/** Shows an item's prices and lets Dad set his own. */
@Composable
fun PriceDetailDialog(
    vm: AppViewModel,
    item: Tradeable,
    record: PriceRecord,
    onDismiss: () -> Unit,
    showCalculatorButton: Boolean = true,
) {
    val uri = LocalUriHandler.current
    var input by remember(item.key) { mutableStateOf(record.myPrice?.let { Format.unit(it).replace(",", "") } ?: "") }
    val parsed = Format.parseAmount(input)
    val save = {
        if (parsed != null) { vm.setMyPrice(item.key, parsed); onDismiss() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        OrnatePanel(Modifier.padding(20.dp).fillMaxWidth(), padding = PaddingValues(20.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(item, 72.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(item.title, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            if (item is GearVariant) "${item.piece.set} · ${item.subtitle}"
                            else "${item.subtitle} · ${item.quality.label}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                LabeledValue("Trade Centre average") {
                    val t = record.ttcPrice
                    if (t != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GoldAmount(Format.unit(t), MaterialTheme.typography.titleLarge.copy(color = Palette.GoldBright))
                            Text("  ${Format.ago(record.ttcAt ?: 0)}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else Text("No data from the Trade Centre", style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(14.dp))
                Text("YOUR PRICE", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                Text(
                    "Overrides the Trade Centre price everywhere in the app. \"15k\" works too.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    placeholder = { Text(record.ttcPrice?.let { Format.unit(it) } ?: "e.g. 250") },
                    suffix = { Text("gold", style = MaterialTheme.typography.bodySmall) },
                    isError = input.isNotBlank() && parsed == null,
                    textStyle = MaterialTheme.typography.titleLarge.copy(color = Palette.GoldBright),
                    colors = themedFieldColors(),
                    shape = RoundedCornerShape(4.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoldButton("Save", { save() }, Modifier.weight(1f), enabled = parsed != null)
                    if (record.myPrice != null) {
                        GoldButton("Use TTC", { vm.setMyPrice(item.key, null); onDismiss() }, Modifier.weight(1f))
                    }
                }

                if (record.history.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    OrnamentHeader("Recent changes")
                    Spacer(Modifier.height(6.dp))
                    record.history.asReversed().take(10).forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Format.dateTime(p.at), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                if (p.source == PriceSource.MINE) "yours  " else "TTC  ",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            GoldAmount(Format.unit(p.price), MaterialTheme.typography.bodyLarge, coinSize = 12.dp)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (showCalculatorButton) {
                        GoldButton("Calculate", { vm.select(item.key, goToCalculator = true); onDismiss() }, Modifier.weight(1f))
                    }
                    GoldButton("Open TTC", { uri.openUri(vm.ttcUrl(item)) }, Modifier.weight(1f))
                }
                GoldButton(
                    "View chart",
                    {
                        vm.marketOpen = if (item is GearVariant) item.piece.id else item.key
                        vm.tab = com.loganscott.tamrielledger.Tab.MARKET
                        onDismiss()
                    },
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                )
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("CLOSE", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim)
                }
            }
        }
    }
}

@Composable
private fun LabeledValue(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        Spacer(Modifier.height(4.dp))
        content()
    }
}
