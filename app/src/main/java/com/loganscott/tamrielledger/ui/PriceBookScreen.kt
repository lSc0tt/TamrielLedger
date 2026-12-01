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
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.SearchField
import com.loganscott.tamrielledger.ui.components.TrendBadge
import com.loganscott.tamrielledger.ui.components.priceSourceText
import com.loganscott.tamrielledger.ui.theme.Palette

@Composable
fun PriceBookScreen(vm: AppViewModel, state: SavedState, sync: SyncStatus, contentPadding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    val list = filterResources(vm.catalog.items, query, category)
    val grouped = list.groupBy { it.category }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item { ScreenTitle("Price Book", "What the markets of Tamriel are paying") }

        item { SyncPanel(vm, state, sync, Modifier.padding(16.dp)) }

        item { SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp)) }
        item { CategoryChips(vm.catalog.categories, category, { category = it }, Modifier.padding(vertical = 10.dp)) }

        grouped.forEach { (cat, resources) ->
            item(key = "h-$cat") { OrnamentHeader(cat, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
            items(resources, key = { it.id }) { r ->
                val rec = state.prices[r.id] ?: PriceRecord()
                ResourceRow(
                    resource = r,
                    record = rec,
                    caption = priceSourceText(rec),
                    onClick = { openId = r.id },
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
        if (list.isEmpty()) item {
            Text(
                "No resources match.",
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                modifier = Modifier.padding(24.dp),
            )
        }
    }

    openId?.let { id ->
        vm.catalog.byId[id]?.let { r ->
            PriceDetailDialog(vm, r, state.prices[id] ?: PriceRecord(), onDismiss = { openId = null })
        }
    }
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
