package com.loganscott.tamrielledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loganscott.tamrielledger.ui.CalculatorScreen
import com.loganscott.tamrielledger.ui.PriceBookScreen
import com.loganscott.tamrielledger.ui.SettingsScreen
import com.loganscott.tamrielledger.ui.components.Backdrop
import com.loganscott.tamrielledger.ui.components.BookGlyph
import com.loganscott.tamrielledger.ui.components.CogGlyph
import com.loganscott.tamrielledger.ui.components.FadeRule
import com.loganscott.tamrielledger.ui.components.IconCache
import com.loganscott.tamrielledger.ui.components.LocalIconCache
import com.loganscott.tamrielledger.ui.components.ScalesGlyph
import com.loganscott.tamrielledger.ui.theme.Palette
import com.loganscott.tamrielledger.ui.theme.TamrielTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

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
                    val state by vm.state.collectAsStateWithLifecycle()
                    val sync by vm.sync.collectAsStateWithLifecycle()
                    Backdrop {
                        Scaffold(
                            containerColor = Color.Transparent,
                            bottomBar = { BottomTabs(vm.tab) { vm.tab = it } },
                        ) { padding ->
                            when (vm.tab) {
                                Tab.CALCULATOR -> CalculatorScreen(vm, state, padding)
                                Tab.PRICES -> PriceBookScreen(vm, state, sync, padding)
                                Tab.SETTINGS -> SettingsScreen(vm, state, sync, padding)
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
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
                        Box(Modifier.size(26.dp)) {
                            val m = Modifier.size(26.dp)
                            when (tab) {
                                Tab.CALCULATOR -> ScalesGlyph(m, tint)
                                Tab.PRICES -> BookGlyph(m, tint)
                                Tab.SETTINGS -> CogGlyph(m, tint)
                            }
                        }
                    },
                    label = {
                        Text(
                            when (tab) {
                                Tab.CALCULATOR -> "Calculator"
                                Tab.PRICES -> "Prices"
                                Tab.SETTINGS -> "Settings"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.Unspecified),
                        )
                    },
                )
            }
        }
    }
}
