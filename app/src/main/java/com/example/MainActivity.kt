package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.EdgeGlowMode
import com.example.ui.components.EdgeGlowOverlay
import com.example.ui.screens.CallScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.PowersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AgentAITheme
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AgentViewModel

object AgentRoutes {
    const val CHAT = "chat"
    const val CALL = "call"
    const val POWERS = "powers"
    const val SETTINGS = "settings"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: AgentViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val edgeGlowMode by viewModel.edgeGlowMode.collectAsStateWithLifecycle()

            AgentAITheme(
                activeMood = settings.selectedMood,
                themeStyle = settings.themeStyle,
                appLanguage = settings.appLanguage
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AgentMainShell(viewModel = viewModel)
                    if (settings.edgeGlowEnabled && edgeGlowMode != EdgeGlowMode.OFF) {
                        EdgeGlowOverlay(mode = edgeGlowMode)
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentMainShell(viewModel: AgentViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AgentRoutes.CHAT
    val ext = LocalAgentColors.current
    val strings = LocalAppStrings.current

    val navTabs = listOf(
        NavTab(AgentRoutes.CHAT, strings.navAgent, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
        NavTab(AgentRoutes.CALL, strings.navCall, Icons.Rounded.Call, Icons.Outlined.Call),
        NavTab(AgentRoutes.POWERS, strings.navPowers, Icons.Rounded.Bolt, Icons.Outlined.Bolt),
        NavTab(AgentRoutes.SETTINGS, strings.navSettings, Icons.Rounded.Tune, Icons.Outlined.Tune)
    )

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(AgentRoutes.CHAT) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = ext.surfaceGlass,
                    modifier = Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    navTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ext.accent,
                                selectedTextColor = TextPrimary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = ext.accent.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
                Scaffold(
                    containerColor = ext.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    AgentNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        onNavigateToSettings = { navigateTo(AgentRoutes.SETTINGS) },
                        modifier = Modifier
                            .padding(innerPadding)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = ext.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = ext.surfaceGlass,
                        tonalElevation = 0.dp
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ext.accent,
                                    selectedTextColor = TextPrimary,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                    indicatorColor = ext.accent.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                AgentNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    onNavigateToSettings = { navigateTo(AgentRoutes.SETTINGS) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun AgentNavHost(
    navController: androidx.navigation.NavHostController,
    viewModel: AgentViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = AgentRoutes.CHAT,
        modifier = modifier
    ) {
        composable(AgentRoutes.CHAT) {
            ChatScreen(
                viewModel = viewModel,
                onNavigateToSettings = onNavigateToSettings
            )
        }
        composable(AgentRoutes.CALL) {
            CallScreen(viewModel = viewModel)
        }
        composable(AgentRoutes.POWERS) {
            PowersScreen(viewModel = viewModel)
        }
        composable(AgentRoutes.SETTINGS) {
            SettingsScreen(viewModel = viewModel)
        }
    }
}
