package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.PriceRecord
import com.loganscott.tamrielledger.data.PriceSource
import com.loganscott.tamrielledger.data.Resource
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.ui.components.CategoryChips
import com.loganscott.tamrielledger.ui.components.FadeRule
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.SearchField
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

/** Filters the catalog by search text and category. */
fun filterResources(all: List<Resource>, query: String, category: String?): List<Resource> {
    val q = query.trim()
    return all.filter { r ->
        (category == null || r.category == category) &&
            (q.isEmpty() || r.name.contains(q, ignoreCase = true) || r.category.contains(q, ignoreCase = true))
    }
}

/** One resource row: icon, name, caption, price on the right. */
@Composable
fun ResourceRow(
    resource: Resource,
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
        ItemIcon(resource, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(resource.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
            Text(caption, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourcePickerSheet(vm: AppViewModel, state: SavedState, onDismiss: () -> Unit, onPick: (Resource) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Palette.Leather,
        dragHandle = { FadeRule(Modifier.padding(vertical = 14.dp).width(120.dp)) },
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Text(
                "CHOOSE A RESOURCE",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            SearchField(query, { query = it }, Modifier.padding(16.dp))
            CategoryChips(vm.catalog.categories, category, { category = it })
            Spacer(Modifier.height(8.dp))
            val list = filterResources(vm.catalog.items, query, category)
            LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.id }) { r ->
                    ResourceRow(r, state.prices[r.id] ?: PriceRecord(), r.category, onClick = { onPick(r) })
                }
                if (list.isEmpty()) item {
                    Text(
                        "Nothing in the ledger by that name.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

/** Shows a resource's prices and lets Dad set his own. */
@Composable
fun PriceDetailDialog(
    vm: AppViewModel,
    resource: Resource,
    record: PriceRecord,
    onDismiss: () -> Unit,
    showCalculatorButton: Boolean = true,
) {
    val uri = LocalUriHandler.current
    var input by remember(resource.id) { mutableStateOf(record.myPrice?.let { Format.unit(it).replace(",", "") } ?: "") }
    val parsed = Format.parseAmount(input)
    val save = {
        if (parsed != null) { vm.setMyPrice(resource.id, parsed); onDismiss() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        OrnatePanel(Modifier.padding(20.dp).fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(resource, 72.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(resource.name, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${resource.category} · ${resource.quality.name.lowercase().replaceFirstChar { it.uppercase() }}",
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
                        GoldButton("Use TTC", { vm.setMyPrice(resource.id, null); onDismiss() }, Modifier.weight(1f))
                    }
                }

                if (record.history.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    OrnamentHeader("Price history")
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
                        GoldButton("Calculate", { vm.select(resource.id, goToCalculator = true); onDismiss() }, Modifier.weight(1f))
                    }
                    GoldButton("Open TTC", { uri.openUri(vm.ttcUrl(resource)) }, Modifier.weight(1f))
                }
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
