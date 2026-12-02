package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.loganscott.tamrielledger.AccountViewModel
import com.loganscott.tamrielledger.data.GamePlatform
import com.loganscott.tamrielledger.data.LinkedPlatform
import com.loganscott.tamrielledger.data.Megaserver
import com.loganscott.tamrielledger.data.Profile
import com.loganscott.tamrielledger.ui.components.ChoiceRow
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.OrnamentHeader
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

/**
 * Edits the display name and linked platforms. Used full-screen right after an account is
 * created, and from the Profile tab later.
 *
 * @param lockedPlatformIds platforms that still have characters and so can't be removed.
 */
@Composable
fun ProfileEditor(
    initial: Profile?,
    email: String?,
    lockedPlatformIds: Set<String>,
    onSave: (Profile) -> Unit,
    onCancel: (() -> Unit)?,
    onSignOut: (() -> Unit)? = null,
) {
    var name by rememberSaveable { mutableStateOf(initial?.displayName ?: "") }
    val platforms = remember {
        mutableStateListOf<LinkedPlatform>().apply { addAll(initial?.platforms?.ifEmpty { null } ?: listOf(LinkedPlatform.new())) }
    }
    var notice by remember { mutableStateOf<String?>(null) }

    val valid = name.isNotBlank() && platforms.isNotEmpty() && platforms.all { it.gamertag.isNotBlank() }
    val isSetup = initial == null

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle(
            if (isSetup) "Your Profile" else "Edit Profile",
            if (isSetup) "Tell the ledger who you are" else email,
        )

        OrnatePanel(Modifier.fillMaxWidth()) {
            Text("DISPLAY NAME", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                placeholder = { Text("What should we call you?") },
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = themedFieldColors(),
                shape = RoundedCornerShape(4.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        OrnamentHeader("Where you play")
        Text(
            "Add each platform you play on and the name you use there. " +
                "Your characters will belong to one of these.",
            style = MaterialTheme.typography.bodySmall,
        )

        platforms.forEachIndexed { index, p ->
            PlatformCard(
                platform = p,
                onChange = { platforms[index] = it },
                onRemove = if (platforms.size > 1) {
                    {
                        if (p.id in lockedPlatformIds) {
                            notice = "Move or delete the characters on ${p.title} before removing it."
                        } else {
                            platforms.removeAt(index)
                        }
                    }
                } else null,
            )
        }
        notice?.let { Text(it, color = Palette.Ember, style = MaterialTheme.typography.bodyMedium) }

        if (platforms.size < AccountViewModel.MAX_PLATFORMS) {
            TextButton(onClick = { platforms.add(LinkedPlatform.new(GamePlatform.XBOX)) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("+ ADD ANOTHER PLATFORM", style = MaterialTheme.typography.labelLarge, color = Palette.Gold)
            }
        }

        GoldButton(
            if (isSetup) "Enter Tamriel" else "Save profile",
            onClick = { onSave(Profile(name.trim(), platforms.map { it.copy(gamertag = it.gamertag.trim()) })) },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!valid) {
            Text(
                "Fill in a display name and a name for every platform.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            onCancel?.let {
                TextButton(onClick = it) { Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim) }
            }
            onSignOut?.let {
                TextButton(onClick = it) { Text("SIGN OUT", style = MaterialTheme.typography.labelLarge, color = Palette.ParchmentDim) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PlatformCard(platform: LinkedPlatform, onChange: (LinkedPlatform) -> Unit, onRemove: (() -> Unit)?) {
    OrnatePanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PLATFORM", style = MaterialTheme.typography.labelMedium, color = Palette.Gold, modifier = Modifier.weight(1f))
            onRemove?.let {
                TextButton(onClick = it) { Text("REMOVE", style = MaterialTheme.typography.labelMedium, color = Palette.Ember) }
            }
        }
        ChoiceRow(
            options = GamePlatform.entries,
            selected = platform.platform,
            label = { it.label },
            onSelect = { onChange(platform.copy(platform = it)) },
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        )
        Spacer(Modifier.height(8.dp))
        Text("MEGASERVER", style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
        ChoiceRow(
            options = Megaserver.entries,
            selected = platform.megaserver,
            label = { it.label },
            onSelect = { onChange(platform.copy(megaserver = it)) },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = platform.gamertag,
            onValueChange = { onChange(platform.copy(gamertag = it.take(40))) },
            label = { Text(platform.platform.handleLabel) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = themedFieldColors(),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (platform.platform == GamePlatform.PC) {
            Text(
                "PC prices update automatically from the Tamriel Trade Centre.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            Text(
                "Console prices aren't tracked online, so set your own prices in the Price Book.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
