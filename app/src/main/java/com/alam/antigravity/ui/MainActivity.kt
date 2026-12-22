package com.alam.antigravity.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alam.antigravity.R
import com.alam.antigravity.llm.ProviderRouter
import com.alam.antigravity.ui.screens.ChatScreen
import com.alam.antigravity.ui.screens.ProvidersScreen
import com.alam.antigravity.ui.screens.SettingsScreen
import com.alam.antigravity.ui.theme.AntigravityTheme
import com.alam.antigravity.ui.theme.Glass
import com.alam.antigravity.ui.theme.GlassBanner
import org.koin.androidx.compose.getViewModel

class MainActivity : ComponentActivity() {

    private val providerRouter: ProviderRouter by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AntigravityAppTheme(providerRouter)
        }
    }
}

@Composable
fun AntigravityAppTheme(providerRouter: ProviderRouter) {
    val themeName by providerRouter.settingsStore?.theme?.collectAsStateWithLifecycle() ?: "OBSIDIAN_DARK"
    val navController = rememberNavController()
    var selectedTab by remember { mutableStateOf(0) }
    
    AntigravityTheme(themeName = themeName) {
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = AntigravityTheme.colorScheme.background
        ) {
            NavHost(navController, startDestination = "chat") {
                composable("chat") { ChatScreen(providerRouter = providerRouter) }
                composable("providers") { ProvidersScreen(providerRouter = providerRouter) }
                composable("settings") { SettingsScreen(providerRouter = providerRouter) }
            }
            
            // Bottom Navigation Bar
            GlassBanner(themeName = themeName) {
                NavigationBar(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = Color.Transparent,
                    containerColor = Color.Transparent,
                    contentColor = AntigravityTheme.colorScheme.onSurface
                ) {
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_chat), contentDescription = "Chat") },
                        label = { Text("Chat", fontSize = 10.sp) },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0; navController.navigate("chat") { popUpTo("chat") { inclusive = true }; launchSingleTop = true } }
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_api), contentDescription = "Providers") },
                        label = { Text("Providers", fontSize = 10.sp) },
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1; navController.navigate("providers") { popUpTo("providers") { inclusive = true }; launchSingleTop = true } }
                    )
                    NavigationBarItem(
                        icon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings") },
                        label = { Text("Settings", fontSize = 10.sp) },
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2; navController.navigate("settings") { popUpTo("settings") { inclusive = true }; launchSingleTop = true } }
                    )
                }
            }
        }
    }
}