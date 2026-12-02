package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.priceSourceText
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

private val QUICK_QUANTITIES = listOf(1L, 10L, 25L, 50L, 100L, 200L, 1000L)

@Composable
fun CalculatorScreen(vm: AppViewModel, state: SavedState, contentPadding: PaddingValues) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var editingPrice by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    val resource = vm.selected
    val record = state.prices[resource.key] ?: com.loganscott.tamrielledger.data.PriceRecord()
    val unit = record.price
    val qty = vm.quantity
    val total = if (unit != null && qty != null) unit * qty else null

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { ScreenTitle("Merchant's Scales", "Weigh your wares against the market") }

        // --- Chosen resource ----------------------------------------------------------------
        item {
            OrnatePanel(Modifier.fillMaxWidth().clickable { picking = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(resource, 80.dp)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(resource.title, style = MaterialTheme.typography.headlineSmall)
                        Text(resource.subtitle, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        if (unit != null) {
                            GoldAmount("${Format.unit(unit)} each", MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright), coinSize = 14.dp)
                        }
                        Text(
                            priceSourceText(record),
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            modifier = Modifier.clickable { editingPrice = true },
                        )
                    }
                    Text("⇄", style = MaterialTheme.typography.headlineMedium, color = Palette.Gold)
                }
                Text(
                    "Tap to choose a different item",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = Palette.ParchmentFaint,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // --- Quantity ------------------------------------------------------------------------
        item {
            OrnatePanel(Modifier.fillMaxWidth()) {
                Text("QUANTITY", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−") { vm.quantityText = ((qty ?: 0) - 1).coerceAtLeast(0).toString() }
                    OutlinedTextField(
                        value = vm.quantityText,
                        onValueChange = { vm.quantityText = it.filter { c -> c.isDigit() || c in ",.kKmM" }.take(12) },
                        singleLine = true,
                        isError = vm.quantityText.isNotBlank() && qty == null,
                        textStyle = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center, fontSize = 30.sp),
                        colors = themedFieldColors(),
                        shape = RoundedCornerShape(4.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                    StepButton("+") { vm.quantityText = ((qty ?: 0) + 1).coerceAtMost(Format.MAX_QUANTITY).toString() }
                }
                LazyRow(
                    Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(QUICK_QUANTITIES) { q ->
                        val sel = q == qty
                        OutlinedButton(
                            onClick = { vm.quantityText = q.toString(); focus.clearFocus() },
                            shape = RoundedCornerShape(3.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (sel) Palette.Gold else Palette.LeatherLine),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = if (sel) Palette.GoldDeep.copy(alpha = 0.4f) else Palette.Ink.copy(alpha = 0.4f),
                                contentColor = if (sel) Palette.GoldBright else Palette.Parchment,
                            ),
                        ) { Text(Format.quantity(q), style = MaterialTheme.typography.bodyLarge.copy(color = androidx.compose.ui.graphics.Color.Unspecified)) }
                    }
                }
            }
        }

        // --- Total ---------------------------------------------------------------------------
        item {
            OrnatePanel(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("WORTH", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                    Spacer(Modifier.height(4.dp))
                    when {
                        unit == null -> TextButton(onClick = { editingPrice = true }) {
                            Text("No price yet — tap to set one", style = MaterialTheme.typography.bodyLarge, color = Palette.Gold)
                        }
                        total == null -> Text("Enter a quantity", style = MaterialTheme.typography.bodyLarge)
                        else -> {
                            GoldAmount(Format.total(total), MaterialTheme.typography.displayLarge, coinSize = 30.dp)
                            Text(
                                "${Format.quantity(qty!!)} × ${Format.unit(unit)} gold",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Palette.ParchmentDim,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    GoldButton(
                        "Add to ledger",
                        onClick = { vm.addToLedger(); focus.clearFocus() },
                        enabled = qty != null && qty > 0,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // --- Ledger --------------------------------------------------------------------------
        if (state.ledger.isNotEmpty()) {
            item { OrnamentHeader("Ledger", Modifier.padding(top = 8.dp)) }
            item {
                OrnatePanel(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 8.dp)) {
                    var grand = 0.0
                    var missing = false
                    state.ledger.forEachIndexed { index, line ->
                        val r = vm.catalog.tradeable(line.resourceId) ?: return@forEachIndexed
                        val p = state.prices[r.key]?.price
                        if (p == null) missing = true else grand += p * line.quantity
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.select(r.key); vm.quantityText = line.quantity.toString() }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ItemIcon(r, 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(r.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${Format.quantity(line.quantity)} × ${p?.let { Format.unit(it) } ?: "?"}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                p?.let { Format.total(it * line.quantity) } ?: "—",
                                style = MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright),
                            )
                            Text(
                                "✕",
                                color = Palette.ParchmentFaint,
                                modifier = Modifier.clickable { vm.removeLine(index) }.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            )
                        }
                    }
                    com.loganscott.tamrielledger.ui.components.FadeRule(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("TOTAL", style = MaterialTheme.typography.labelLarge, color = Palette.Gold, modifier = Modifier.weight(1f))
                        GoldAmount(Format.total(grand), MaterialTheme.typography.headlineMedium.copy(color = Palette.GoldBright), coinSize = 20.dp)
                    }
                    if (missing) {
                        Text(
                            "Some items have no price yet and aren't counted.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                    TextButton(onClick = vm::clearLedger, modifier = Modifier.align(Alignment.End).padding(end = 6.dp)) {
                        Text("CLEAR LEDGER", style = MaterialTheme.typography.labelMedium, color = Palette.ParchmentDim)
                    }
                }
            }
        }
    }

    if (picking) {
        ResourcePickerSheet(vm, state, onDismiss = { picking = false }) { r ->
            vm.select(r.key)
            picking = false
        }
    }
    if (editingPrice) {
        PriceDetailDialog(vm, resource, record, onDismiss = { editingPrice = false }, showCalculatorButton = false)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        contentPadding = PaddingValues(0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Palette.GoldDeep),
        modifier = Modifier.size(52.dp),
    ) { Text(label, style = MaterialTheme.typography.headlineMedium) }
}
