package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.SyncStatus
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.data.Server
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.theme.Palette

@Composable
fun SettingsScreen(vm: AppViewModel, state: SavedState, sync: SyncStatus, contentPadding: PaddingValues) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 24.dp)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle("Settings")

        SyncPanel(vm, state, sync)

        OrnatePanel(Modifier.fillMaxWidth()) {
            Text("MEGASERVER", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Server.entries.forEach { s ->
                    val sel = s == state.server
                    GoldButton(
                        (if (sel) "◆ " else "") + s.name,
                        onClick = { vm.setServer(s) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Trade Centre prices come from PC players. On Xbox or PlayStation, " +
                    "set your own prices in the Price Book. Yours always win over the Trade Centre's.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Update prices daily", style = MaterialTheme.typography.bodyLarge)
                    Text("Fetches fresh prices when the app opens, once a day", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = state.autoSync,
                    onCheckedChange = vm::setAutoSync,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Palette.GoldBright,
                        checkedTrackColor = Palette.GoldDeep,
                        uncheckedThumbColor = Palette.ParchmentDim,
                        uncheckedTrackColor = Palette.Ink,
                        uncheckedBorderColor = Palette.LeatherLine,
                    ),
                )
            }
        }

        OrnatePanel(Modifier.fillMaxWidth()) {
            Text("YOUR RECORDS", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoldButton("Clear my prices", { confirm = "prices" }, Modifier.weight(1f))
                GoldButton("Clear ledger", { confirm = "ledger" }, Modifier.weight(1f))
            }
        }

        OrnatePanel(Modifier.fillMaxWidth()) {
            Text("ABOUT", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            Spacer(Modifier.height(6.dp))
            Text("Tamriel Ledger 1.0", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Prices: Tamriel Trade Centre (tamrieltradecentre.com). " +
                    "Item icons via UESP (uesp.net), © ZeniMax Online Studios. " +
                    "The Elder Scrolls Online is a trademark of ZeniMax Media Inc. " +
                    "This is an unofficial fan-made app. " +
                    "Fonts: Cinzel and EB Garamond (SIL Open Font License).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Palette.Leather,
            title = { Text(if (what == "prices") "Clear your prices?" else "Clear the ledger?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    if (what == "prices") "Every resource goes back to the Trade Centre price."
                    else "Removes every line from the calculator ledger.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (what == "prices") vm.clearAllMyPrices() else vm.clearLedger()
                    confirm = null
                }) { Text("CLEAR", style = MaterialTheme.typography.labelLarge, color = Palette.Ember) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) {
                    Text("KEEP", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                }
            },
        )
    }
}
