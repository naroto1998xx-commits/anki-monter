package com.anki.stepbystep.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.anki.stepbystep.ui.screens.DecksScreen
import com.anki.stepbystep.ui.screens.HomeScreen
import com.anki.stepbystep.ui.screens.SettingsScreen
import com.anki.stepbystep.ui.screens.StatsScreen
import com.anki.stepbystep.ui.screens.StudyScreen
import com.anki.stepbystep.ui.screens.TriggersScreen
import com.anki.stepbystep.ui.theme.BrandGradient

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("home", "الرئيسية", Icons.Filled.Home),
    Tab("decks", "الملفات", Icons.Filled.Folder),
    Tab("triggers", "التطبيقات", Icons.Filled.Apps),
    Tab("stats", "التقدم", Icons.Filled.BarChart),
    Tab("settings", "الإعدادات", Icons.Filled.Settings)
)

@Composable
fun AppNav(viewModel: MainViewModel, startOnStudy: Boolean = false) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBars = currentRoute != "study"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBars) {
                ModernBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = if (startOnStudy) "study" else "home",
            modifier = Modifier.padding(padding)
        ) {
            composable("home") {
                HomeScreen(
                    viewModel = viewModel,
                    onStudy = { navController.navigate("study") },
                    onOpenDecks = { navController.navigate("decks") },
                    onOpenSettings = { navController.navigate("settings") }
                )
            }
            composable("decks") { DecksScreen(viewModel) }
            composable("triggers") { TriggersScreen(viewModel) }
            composable("stats") { StatsScreen(viewModel) }
            composable("settings") { SettingsScreen(viewModel, onOpenTriggers = { navController.navigate("triggers") }) }
            composable("study") {
                StudyScreen(viewModel, onClose = {
                    if (!navController.popBackStack()) navController.navigate("home")
                })
            }
        }
    }
}

@Composable
private fun ModernBottomBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    // Floating "pill" navigation: the selected tab grows into a gradient capsule
    // with its label; the others show only their icon.
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = colors.surface,
            shadowElevation = 18.dp,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TABS.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val weight by animateFloatAsState(if (selected) 2.1f else 1f, label = "tabWeight")
                    val tint by animateColorAsState(
                        if (selected) Color.White else colors.onSurfaceVariant,
                        label = "tabTint"
                    )
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(50.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .then(if (selected) Modifier.background(BrandGradient) else Modifier)
                            .clickable { onNavigate(tab.route) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp),
                                tint = tint
                            )
                            AnimatedVisibility(visible = selected) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tint,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
