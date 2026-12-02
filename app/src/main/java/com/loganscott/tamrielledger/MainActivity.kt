package com.loganscott.tamrielledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loganscott.tamrielledger.data.GamePlatform
import com.loganscott.tamrielledger.data.Profile
import com.loganscott.tamrielledger.data.ProfileState
import com.loganscott.tamrielledger.ui.AuthScreen
import com.loganscott.tamrielledger.ui.CalculatorScreen
import com.loganscott.tamrielledger.ui.CharactersScreen
import com.loganscott.tamrielledger.ui.MarketScreen
import com.loganscott.tamrielledger.ui.PriceBookScreen
import com.loganscott.tamrielledger.ui.ProfileEditor
import com.loganscott.tamrielledger.ui.ProfileScreen
import com.loganscott.tamrielledger.ui.components.Backdrop
import com.loganscott.tamrielledger.ui.components.BookGlyph
import com.loganscott.tamrielledger.ui.components.BustGlyph
import com.loganscott.tamrielledger.ui.components.ChartGlyph
import com.loganscott.tamrielledger.ui.components.FadeRule
import com.loganscott.tamrielledger.ui.components.GoldButton
import com.loganscott.tamrielledger.ui.components.IconCache
import com.loganscott.tamrielledger.ui.components.LocalIconCache
import com.loganscott.tamrielledger.ui.components.ScalesGlyph
import com.loganscott.tamrielledger.ui.components.ShieldGlyph
import com.loganscott.tamrielledger.ui.theme.Palette
import com.loganscott.tamrielledger.ui.theme.TamrielTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val account: AccountViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val icons = IconCache(assets)

        setContent {
            TamrielTheme {
                CompositionLocalProvider(LocalIconCache provides remember { icons }) {
                    Backdrop { Root(vm, account) }
                }
            }
        }
    }
}

@Composable
private fun Root(vm: AppViewModel, account: AccountViewModel) {
    val user by account.user.collectAsStateWithLifecycle()
    val profileState by account.profile.collectAsStateWithLifecycle()

    // Saving a profile with a PC platform points Trade Centre prices at that megaserver.
    val saveProfile = { profile: Profile, isNew: Boolean ->
        account.saveProfile(profile, isNew)
        profile.platforms.firstOrNull { it.platform == GamePlatform.PC }?.let { vm.setServer(it.megaserver.ttcServer) }
        account.editingProfile = false
    }

    if (user == null) {
        AuthScreen(account)
        return
    }
    when (val ps = profileState) {
        ProfileState.Loading, ProfileState.SignedOut -> Loading()
        ProfileState.Missing -> ProfileEditor(
            initial = null,
            email = user?.email,
            lockedPlatformIds = emptySet(),
            onSave = { saveProfile(it, true) },
            onCancel = null,
            onSignOut = account::signOut,
        )
        is ProfileState.Error -> ErrorState(ps.message, account::signOut)
        is ProfileState.Ready -> {
            val characters by account.characters.collectAsStateWithLifecycle()
            if (account.editingProfile) {
                BackHandler { account.editingProfile = false }
                ProfileEditor(
                    initial = ps.profile,
                    email = user?.email,
                    lockedPlatformIds = characters.map { it.platformId }.toSet(),
                    onSave = { saveProfile(it, false) },
                    onCancel = { account.editingProfile = false },
                )
            } else {
                MainTabs(vm, account, ps.profile, user?.email)
            }
        }
    }
}

@Composable
private fun MainTabs(vm: AppViewModel, account: AccountViewModel, profile: Profile, email: String?) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val characters by account.characters.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(account.message) {
        account.message?.let {
            snackbar.showSnackbar(it)
            account.message = null
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = { BottomTabs(vm.tab) { vm.tab = it } },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, containerColor = Palette.LeatherHigh, contentColor = Palette.Parchment)
            }
        },
    ) { padding ->
        when (vm.tab) {
            Tab.CALCULATOR -> CalculatorScreen(vm, state, padding)
            Tab.PRICES -> PriceBookScreen(vm, state, sync, padding)
            Tab.MARKET -> MarketScreen(vm, state, padding)
            Tab.CHARACTERS -> CharactersScreen(account, vm, state, profile, characters, padding)
            Tab.PROFILE -> ProfileScreen(vm, account, profile, email, characters.size, state, sync, padding)
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(40.dp), color = Palette.Gold, strokeWidth = 2.dp)
    }
}

@Composable
private fun ErrorState(message: String, onSignOut: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge)
        Text("Check your connection, then reopen the app.", style = MaterialTheme.typography.bodySmall)
        GoldButton("Sign out", onSignOut)
    }
}

@Composable
private fun BottomTabs(current: Tab, onSelect: (Tab) -> Unit) {
    Column {
        FadeRule(Modifier.fillMaxWidth())
        NavigationBar(containerColor = Palette.Leather.copy(alpha = 0.97f), tonalElevation = 0.dp) {
            val colors = NavigationBarItemDefaults.colors(
                selectedIconColor = Palette.GoldBright,
                selectedTextColor = Palette.GoldBright,
                unselectedIconColor = Palette.ParchmentFaint,
                unselectedTextColor = Palette.ParchmentFaint,
                indicatorColor = Palette.GoldDeep.copy(alpha = 0.35f),
            )
            Tab.entries.forEach { tab ->
                val selected = tab == current
                val tint = if (selected) Palette.GoldBright else Palette.ParchmentDim
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    colors = colors,
                    icon = {
                        val m = Modifier.size(26.dp)
                        when (tab) {
                            Tab.CALCULATOR -> ScalesGlyph(m, tint)
                            Tab.PRICES -> BookGlyph(m, tint)
                            Tab.MARKET -> ChartGlyph(m, tint)
                            Tab.CHARACTERS -> ShieldGlyph(m, tint)
                            Tab.PROFILE -> BustGlyph(m, tint)
                        }
                    },
                    label = {
                        Text(
                            when (tab) {
                                Tab.CALCULATOR -> "Calculator"
                                Tab.PRICES -> "Prices"
                                Tab.MARKET -> "Market"
                                Tab.CHARACTERS -> "Characters"
                                Tab.PROFILE -> "Profile"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.Unspecified),
                        )
                    },
                )
            }
        }
    }
}
