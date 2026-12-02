package com.loganscott.tamrielledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.loganscott.tamrielledger.AccountViewModel
import com.loganscott.tamrielledger.AppViewModel
import com.loganscott.tamrielledger.Format
import com.loganscott.tamrielledger.data.GameCharacter
import com.loganscott.tamrielledger.data.Profile
import com.loganscott.tamrielledger.data.SavedState
import com.loganscott.tamrielledger.ui.components.ChoiceRow
import com.loganscott.tamrielledger.ui.components.GoldAmount
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.ItemIcon
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.ShieldGlyph
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

/** Gold value of everything a character carries, at current prices (unpriced items count as 0). */
private fun inventoryValue(c: GameCharacter, state: SavedState): Double =
    c.inventory.entries.sumOf { (key, qty) -> (state.prices[key]?.price ?: 0.0) * qty }

@Composable
fun CharactersScreen(
    account: AccountViewModel,
    app: AppViewModel,
    state: SavedState,
    profile: Profile,
    characters: List<GameCharacter>,
    contentPadding: PaddingValues,
) {
    val open = account.openCharacterId?.let { id -> characters.firstOrNull { it.id == id } }
    if (open != null) {
        BackHandler { account.openCharacterId = null }
        CharacterDetail(account, app, state, profile, open, contentPadding)
    } else {
        CharacterList(account, state, profile, characters, contentPadding)
    }
}

// ---------------------------------------------------------------------------------------------
// List
// ---------------------------------------------------------------------------------------------

@Composable
private fun CharacterList(
    account: AccountViewModel,
    state: SavedState,
    profile: Profile,
    characters: List<GameCharacter>,
    contentPadding: PaddingValues,
) {
    var creating by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("Characters", "Your heroes and the wares they carry") }

        if (characters.isNotEmpty()) {
            item {
                val total = characters.sumOf { inventoryValue(it, state) }
                OrnatePanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ALL CHARACTERS", style = MaterialTheme.typography.labelLarge, color = Palette.Gold, modifier = Modifier.weight(1f))
                        GoldAmount(Format.total(total), MaterialTheme.typography.headlineMedium.copy(color = Palette.GoldBright), coinSize = 20.dp)
                    }
                }
            }
        }

        profile.platforms.forEach { platform ->
            val mine = characters.filter { it.platformId == platform.id }
            item(key = "h-${platform.id}") {
                OrnamentHeader("${platform.platform.label} · ${platform.gamertag}", Modifier.padding(top = 8.dp))
            }
            if (mine.isEmpty()) {
                item(key = "e-${platform.id}") {
                    Text(
                        "No characters on ${platform.platform.label} yet.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = Palette.ParchmentDim,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            items(mine, key = { it.id }) { c ->
                CharacterCard(c, inventoryValue(c, state)) { account.openCharacterId = c.id }
            }
        }

        // Characters whose platform was removed from the profile still need to be reachable.
        val orphans = characters.filter { c -> profile.platform(c.platformId) == null }
        if (orphans.isNotEmpty()) {
            item { OrnamentHeader("Other", Modifier.padding(top = 8.dp)) }
            items(orphans, key = { it.id }) { c ->
                CharacterCard(c, inventoryValue(c, state)) { account.openCharacterId = c.id }
            }
        }

        item {
            GoldButton("New character", { creating = true }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }

    if (creating) {
        NewCharacterDialog(
            profile = profile,
            characters = characters,
            onDismiss = { creating = false },
            onCreate = { name, platformId ->
                account.addCharacter(name, platformId)
                creating = false
            },
        )
    }
}

@Composable
private fun CharacterCard(c: GameCharacter, value: Double, onClick: () -> Unit) {
    OrnatePanel(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShieldGlyph(Modifier.padding(end = 14.dp).size(36.dp), Palette.Gold)
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleLarge)
                val n = c.inventory.size
                Text(
                    if (n == 0) "Empty bags" else "${Format.quantity(c.inventory.values.sum())} items · $n type${if (n == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            GoldAmount(Format.total(value), MaterialTheme.typography.titleLarge.copy(color = Palette.GoldBright), coinSize = 16.dp)
        }
    }
}

@Composable
private fun NewCharacterDialog(
    profile: Profile,
    characters: List<GameCharacter>,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var platformId by rememberSaveable { mutableStateOf(profile.platforms.first().id) }
    val full = characters.count { it.platformId == platformId } >= AccountViewModel.MAX_CHARACTERS_PER_PLATFORM

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Leather,
        title = { Text("New character", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                NameField(name) { name = it }
                if (profile.platforms.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    Text("PLAYS ON", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                    ChoiceRow(
                        options = profile.platforms.map { it.id },
                        selected = platformId,
                        label = { id -> profile.platform(id)?.let { "${it.platform.label} · ${it.gamertag}" } ?: id },
                        onSelect = { platformId = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
                if (full) {
                    Text(
                        "That platform already has ${AccountViewModel.MAX_CHARACTERS_PER_PLATFORM} characters.",
                        color = Palette.Ember, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, platformId) }, enabled = name.isNotBlank() && !full) {
                Text("CREATE", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim) }
        },
    )
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(40)) },
        label = { Text("Character name") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = themedFieldColors(),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

// ---------------------------------------------------------------------------------------------
// Detail: one character's inventory
// ---------------------------------------------------------------------------------------------

@Composable
private fun CharacterDetail(
    account: AccountViewModel,
    app: AppViewModel,
    state: SavedState,
    profile: Profile,
    c: GameCharacter,
    contentPadding: PaddingValues,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val platform = profile.platform(c.platformId)
    val rows = c.inventory.entries
        .mapNotNull { (key, qty) -> app.catalog.tradeable(key)?.let { it to qty } }
        .sortedByDescending { (r, qty) -> (state.prices[r.key]?.price ?: 0.0) * qty }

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
            TextButton(onClick = { account.openCharacterId = null }) {
                Text("‹  ALL CHARACTERS", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        }
        item {
            OrnatePanel(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(c.name, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        platform?.let { "${it.platform.label} · ${it.megaserver.name} · ${it.gamertag}" } ?: "No platform",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("CARRYING", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
                    GoldAmount(Format.total(inventoryValue(c, state)), MaterialTheme.typography.displayMedium, coinSize = 26.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { renaming = true }) {
                            Text("RENAME", style = MaterialTheme.typography.labelMedium, color = Palette.ParchmentDim)
                        }
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("DELETE", style = MaterialTheme.typography.labelMedium, color = Palette.Ember)
                        }
                    }
                }
            }
        }

        item { OrnamentHeader("Inventory", Modifier.padding(top = 4.dp)) }

        if (rows.isEmpty()) {
            item {
                Text(
                    "Nothing here yet. Add the materials and gear this character is carrying.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = Palette.ParchmentDim,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        } else {
            item {
                OrnatePanel(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                    rows.forEach { (r, qty) ->
                        val unit = state.prices[r.key]?.price
                        Row(
                            Modifier.fillMaxWidth().clickable { editingId = r.key }.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ItemIcon(r, 44.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Column { Text(r.title, style = MaterialTheme.typography.bodyLarge); if (r is com.loganscott.tamrielledger.data.GearVariant) Text(r.subtitle, style = MaterialTheme.typography.bodySmall) }
                                Text(
                                    "${Format.quantity(qty)} × ${unit?.let { Format.unit(it) } ?: "no price"}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                unit?.let { Format.total(it * qty) } ?: "—",
                                style = MaterialTheme.typography.titleMedium.copy(color = Palette.GoldBright),
                            )
                        }
                    }
                }
            }
        }

        item {
            GoldButton("Add item", { picking = true }, Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }

    if (picking) {
        ResourcePickerSheet(app, state, onDismiss = { picking = false }) { r ->
            picking = false
            editingId = r.key
        }
    }
    editingId?.let { id ->
        app.catalog.tradeable(id)?.let { r ->
            QuantityDialog(
                resource = r,
                current = c.inventory[id] ?: 0,
                onDismiss = { editingId = null },
                onSave = { qty -> account.setQuantity(c.id, id, qty); editingId = null },
            )
        }
    }
    if (renaming) {
        var name by remember { mutableStateOf(c.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = Palette.Leather,
            title = { Text("Rename character", style = MaterialTheme.typography.headlineSmall) },
            text = { NameField(name) { name = it } },
            confirmButton = {
                TextButton(onClick = { account.renameCharacter(c.id, name); renaming = false }, enabled = name.isNotBlank()) {
                    Text("SAVE", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) { Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim) }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.Leather,
            title = { Text("Delete ${c.name}?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("This removes the character and its inventory from your account.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { account.deleteCharacter(c.id); confirmDelete = false }) {
                    Text("DELETE", style = MaterialTheme.typography.labelLarge, color = Palette.Ember)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("KEEP", style = MaterialTheme.typography.labelLarge, color = Palette.Gold) }
            },
        )
    }
}

@Composable
private fun QuantityDialog(resource: com.loganscott.tamrielledger.data.Tradeable, current: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    val qty = Format.parseQuantity(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Leather,
        icon = { ItemIcon(resource, 56.dp) },
        title = { Text(resource.title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { ch -> ch.isDigit() || ch in ",kK" }.take(10) },
                label = { Text("How many?") },
                singleLine = true,
                isError = text.isNotBlank() && qty == null,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = Palette.GoldBright),
                colors = themedFieldColors(),
                shape = RoundedCornerShape(4.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(qty ?: 0) }, enabled = qty != null) {
                Text("SAVE", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        },
        dismissButton = {
            Row {
                if (current > 0) {
                    TextButton(onClick = { onSave(0) }) { Text("REMOVE", style = MaterialTheme.typography.labelLarge, color = Palette.Ember) }
                }
                TextButton(onClick = onDismiss) { Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim) }
            }
        },
    )
}
