package com.loganscott.tamrielledger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.loganscott.tamrielledger.AccountViewModel
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.OrnatePanel
import com.loganscott.tamrielledger.ui.components.ScalesGlyph
import com.loganscott.tamrielledger.ui.components.ScreenTitle
import com.loganscott.tamrielledger.ui.components.themedFieldColors
import com.loganscott.tamrielledger.ui.theme.Palette

@Composable
fun AuthScreen(vm: AccountViewModel) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }

    val emailOk = email.trim().let { it.contains('@') && it.contains('.') }
    val canSubmit = !vm.busy && emailOk && password.length >= 6 && (!creating || password == confirm)
    val submit = {
        if (canSubmit) {
            if (creating) vm.createAccount(email, password) else vm.signIn(email, password)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        ScalesGlyph(Modifier.size(72.dp), Palette.Gold)
        ScreenTitle("Tamriel Ledger", "A merchant's companion for the Elder Scrolls Online")

        OrnatePanel(Modifier.fillMaxWidth()) {
            Text(
                if (creating) "CREATE YOUR ACCOUNT" else "SIGN IN",
                style = MaterialTheme.typography.labelLarge,
                color = Palette.Gold,
            )
            Spacer(Modifier.height(12.dp))
            Field("Email", email, { email = it; vm.clearAuthMessages() }, KeyboardType.Email)
            Spacer(Modifier.height(10.dp))
            Field("Password", password, { password = it; vm.clearAuthMessages() }, KeyboardType.Password, secret = true)
            if (creating) {
                Spacer(Modifier.height(10.dp))
                Field("Confirm password", confirm, { confirm = it; vm.clearAuthMessages() }, KeyboardType.Password, secret = true)
                val hint = when {
                    password.isNotEmpty() && password.length < 6 -> "Passwords need at least 6 characters."
                    confirm.isNotEmpty() && confirm != password -> "The passwords don't match."
                    else -> null
                }
                hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }

            vm.authError?.let {
                Text(it, color = Palette.Ember, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
            }
            vm.authInfo?.let {
                Text(it, color = Palette.Moss, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
            }

            Spacer(Modifier.height(16.dp))
            if (vm.busy) {
                CircularProgressIndicator(
                    Modifier.align(Alignment.CenterHorizontally).size(32.dp),
                    color = Palette.Gold, strokeWidth = 2.dp,
                )
            } else {
                GoldButton(
                    if (creating) "Create account" else "Enter",
                    onClick = { submit() },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!creating) {
                TextButton(onClick = { vm.resetPassword(email) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("FORGOT PASSWORD?", style = MaterialTheme.typography.labelMedium, color = Palette.ParchmentDim)
                }
            }
        }

        TextButton(onClick = { creating = !creating; confirm = ""; vm.clearAuthMessages() }) {
            Text(
                if (creating) "Already have an account? Sign in" else "New here? Create an account",
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                color = Palette.Gold,
            )
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType,
    secret: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = themedFieldColors(),
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
