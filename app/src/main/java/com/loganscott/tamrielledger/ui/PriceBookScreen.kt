package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.SyncStatus
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.ui.components.CategoryChips
import com.loganscott.tamrielledger.ui.components.ChoiceRow
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.data.Quality
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.SearchField
import com.loganscott.tamrielledger.ui.components.TrendBadge
import com.loganscott.tamrielledger.ui.components.priceSourceText
import com.loganscott.tamrielledger.ui.theme.Palette

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PriceBookScreen(vm: AppViewModel, state: SavedState, sync: SyncStatus, contentPadding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    var gearMode by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openGear by rememberSaveable { mutableStateOf<String?>(null) }
    val gearIndex = rememberGearIndex(vm.catalog, state)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item { ScreenTitle("Price Book", "What the markets of Tamriel are paying") }

        item { SyncPanel(vm, state, sync, Modifier.padding(16.dp)) }

        item {
            ChoiceRow(
                options = listOf(false, true),
                selected = gearMode,
                label = { if (it) "Weapons & Armor" else "Materials" },
                onSelect = { gearMode = it; category = null },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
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
            val list = filterGear(vm.catalog.gear, query, category)
            list.groupBy { it.set }.forEach { (set, pieces) ->
                item(key = "gh-$set") { OrnamentHeader(set, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                items(pieces, key = { it.id }) { g ->
                    GearRow(g, priceRange(gearIndex[g.id], state)) { openGear = g.id }
                }
            }
            if (list.isEmpty()) item { NoMatch() }
        } else {
            val list = filterResources(vm.catalog.items, query, category)
            list.groupBy { it.category }.forEach { (cat, resources) ->
                item(key = "h-$cat") { OrnamentHeader(cat, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                items(resources, key = { it.id }) { r ->
                    val rec = state.prices[r.id] ?: PriceRecord()
                    ResourceRow(
                        item = r,
                        record = rec,
                        caption = priceSourceText(rec),
                        onClick = { openKey = r.id },
                        trailing = {
                            Column(horizontalAlignment = Alignment.End) {
                                val p = rec.price
                                if (p != null) {
                                    GoldAmount(Format.unit(p), MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 14.dp)
                                } else {
                                    Text("—", style = MaterialTheme.typography.titleMedium)
                                }
                                TrendBadge(rec.trend)
                            }
                        },
                    )
                }
            }
            if (list.isEmpty()) item { NoMatch() }
        }
    }

    openGear?.let { id ->
        vm.catalog.gearById[id]?.let { piece ->
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { openGear = null },
                containerColor = Palette.Leather,
                sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        ItemIcon(piece.variant(Quality.LEGENDARY.ordinal, 0), 64.dp)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(piece.name, style = MaterialTheme.typography.titleLarge)
                            Text("${piece.set} · ${piece.type}", style = MaterialTheme.typography.bodySmall)
                            Text("Champion Point 160 prices", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    VariantChooser(piece, gearIndex[piece.id].orEmpty(), state) { v -> openKey = v.key }
                }
            }
        }
    }
    openKey?.let { key ->
        vm.catalog.tradeable(key)?.let { item ->
            PriceDetailDialog(vm, item, state.prices[key] ?: PriceRecord(), onDismiss = { openKey = null })
        }
    }
}

@Composable
private fun NoMatch() {
    Text(
        "Nothing matches.",
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
fun SyncPanel(vm: AppViewModel, state: SavedState, sync: SyncStatus, modifier: Modifier = Modifier) {
    OrnatePanel(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("TAMRIEL TRADE CENTRE", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                Text(state.server.label, style = MaterialTheme.typography.bodyMedium)
                val line = when (sync) {
                    SyncStatus.Running -> "Fetching today's prices…"
                    is SyncStatus.Failed -> sync.message
                    else -> state.lastSyncAt?.let { "Updated ${Format.ago(it)}" }
                        ?: "Showing prices from ${Format.date(vm.catalog.seededAt)}"
                }
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sync is SyncStatus.Failed) Palette.Ember else Palette.ParchmentDim,
                )
            }
            if (sync == SyncStatus.Running) {
                CircularProgressIndicator(Modifier.size(28.dp), color = Palette.Gold, strokeWidth = 2.dp)
            } else {
                GoldButton("Sync", vm::syncNow)
            }
        }
    }
}
