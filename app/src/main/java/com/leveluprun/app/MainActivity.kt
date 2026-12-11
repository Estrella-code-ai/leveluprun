package com.leveluprun.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.leveluprun.app.system.SystemEvent
import com.leveluprun.app.ui.screens.ActivityDetailScreen
import com.leveluprun.app.ui.screens.HistoryScreen
import com.leveluprun.app.ui.screens.HomeScreen
import com.leveluprun.app.ui.screens.PlanScreen
import com.leveluprun.app.ui.screens.RecordScreen
import com.leveluprun.app.ui.screens.RouteScreen
import com.leveluprun.app.ui.screens.SessionScreen
import com.leveluprun.app.ui.screens.SettingsScreen
import com.leveluprun.app.ui.theme.LevelUpTheme
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permissionLauncher.launch(perms.toTypedArray())

        val app = application as LevelUpApp
        setContent {
            LevelUpTheme {
                AppRoot(app)
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Sistema", Icons.Filled.Shield),
    Tab("record", "Entrenar", Icons.Filled.DirectionsRun),
    Tab("history", "Historial", Icons.Filled.History),
    Tab("plan", "Plan", Icons.Filled.FitnessCenter),
    Tab("settings", "Ajustes", Icons.Filled.Settings),
)

@Composable
fun AppRoot(app: LevelUpApp) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var dialog by remember { mutableStateOf<SystemEvent?>(null) }

    LaunchedEffect(Unit) {
        app.system.events.collect { e ->
            if (e is SystemEvent.LevelUp || e is SystemEvent.QuestCompleted) dialog = e
        }
    }

    Scaffold(
        containerColor = Sys.Bg,
        bottomBar = {
            NavigationBar(containerColor = Sys.Panel) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = { navigateTab(nav, t.route) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Sys.Glow, selectedTextColor = Sys.Glow,
                            indicatorColor = Sys.Blue.copy(alpha = 0.2f),
                            unselectedIconColor = Sys.Muted, unselectedTextColor = Sys.Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(app, onSession = { nav.navigate("session") }, onOpen = { nav.navigate("activity/$it") }) }
            composable("session") { SessionScreen(app, onRun = { navigateTab(nav, "record") }, onBack = { nav.popBackStack() }, onRoutes = { nav.navigate("routes") }) }
            composable("record") { RecordScreen(app, onSaved = { id -> nav.navigate("activity/$id") }, onRoutes = { nav.navigate("routes") }) }
            composable("routes") { RouteScreen(app, onUse = { navigateTab(nav, "record") }, onBack = { nav.popBackStack() }) }
            composable("history") { HistoryScreen(app, onOpen = { nav.navigate("activity/$it") }) }
            composable("plan") { PlanScreen(app) }
            composable("settings") { SettingsScreen(app, onImported = { nav.navigate("activity/$it") }) }
            composable("activity/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                ActivityDetailScreen(app, e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() })
            }
        }
    }

    dialog?.let { e ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = Sys.PanelAlt,
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("ACEPTAR", style = SysLabel, color = Sys.Glow) } },
            title = { Text("[ SISTEMA ]", style = SysLabel.copy(fontSize = 16.sp), color = Sys.Blue) },
            text = {
                Column {
                    when (e) {
                        is SystemEvent.LevelUp -> {
                            Text("¡Has subido de nivel!", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Sys.Text)
                            Text("Nivel ${e.newLevel}", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Sys.Glow)
                            Text("+3 puntos de estadística disponibles", color = Sys.Muted)
                            if (e.rankChanged) {
                                Text(
                                    "Tu rango ha cambiado: ${e.rank.title}", color = Sys.rankColor(e.rank.letter),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        is SystemEvent.QuestCompleted -> {
                            Text("Misión diaria completada", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Sys.Text)
                            Text("Recompensas: +40 XP · +1 VIT · Recuperación del estado", color = Sys.Muted)
                        }
                        else -> {}
                    }
                }
            },
        )
    }
}

private fun navigateTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
