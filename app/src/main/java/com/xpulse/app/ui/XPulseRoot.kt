package com.xpulse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.ui.screens.*
import com.xpulse.app.ui.theme.XP

private val TABS = listOf("Home", "Performance", "Gaming", "Audio", "Network", "History", "Settings")

@Composable
fun XPulseRoot(hub: MonitorHub) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = XP.Bg,
        bottomBar = {
            NavigationBar(containerColor = XP.Surface, tonalElevation = 0.dp) {
                TABS.forEachIndexed { i, name ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { TabIcon(i, if (tab == i) XP.Red else XP.TextDim) },
                        label = { Text(name, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = XP.Red,
                            unselectedTextColor = XP.TextDim,
                            indicatorColor = XP.SurfaceHi
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(XP.Bg).statusBarsPadding()) {
            when (tab) {
                0 -> HomeScreen(hub) { tab = it }
                1 -> PerformanceScreen(hub)
                2 -> GamingScreen(hub)
                3 -> AudioScreen(hub)
                4 -> NetworkScreen(hub)
                5 -> HistoryScreen(hub)
                else -> SettingsScreen(hub)
            }
        }
    }
}

@Composable
fun ScreenColumn(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("X-", color = XP.Red, fontSize = 22.sp, style = MaterialTheme.typography.titleLarge)
            Text("PULSE", color = XP.Text, fontSize = 22.sp, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Text(title, color = XP.TextDim, style = MaterialTheme.typography.titleMedium)
        }
        if (subtitle != null) Text(subtitle, color = XP.TextDim, style = MaterialTheme.typography.bodySmall)
        content()
        Spacer(Modifier.height(8.dp))
    }
}
