package cl.tiendavalo

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import cl.tiendavalo.ui.DayDetailScreen
import cl.tiendavalo.ui.HistoryScreen
import cl.tiendavalo.ui.LoginScreen
import cl.tiendavalo.ui.StoreViewModel
import cl.tiendavalo.ui.TodayScreen
import cl.tiendavalo.ui.clearWebSession
import cl.tiendavalo.ui.theme.Fondo
import cl.tiendavalo.ui.theme.TiendaValoTheme

class MainActivity : ComponentActivity() {
    private val vm: StoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TiendaValoTheme {
                val loggedIn by vm.loggedIn.collectAsState()
                if (loggedIn) MainScaffold(vm) else LoginScreen(vm::onLoggedIn)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(vm: StoreViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var menu by remember { mutableStateOf(false) }

    // Pedir permiso de notificaciones (Android 13+) una vez dentro de la app.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(
        containerColor = Fondo,
        topBar = {
            if (route != "dia/{date}") {
                TopAppBar(
                    title = { Text(if (route == "historial") "Historial" else "Tienda de hoy") },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Fondo),
                    actions = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menú") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Cerrar sesión") },
                                    onClick = {
                                        menu = false
                                        clearWebSession()
                                        vm.logout()
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (route != "dia/{date}") {
                NavigationBar(containerColor = Fondo) {
                    NavigationBarItem(
                        selected = route == "hoy" || route == null,
                        onClick = { nav.navigate("hoy") { popUpTo("hoy") { inclusive = true } } },
                        icon = { Icon(Icons.Default.ShoppingCart, null) },
                        label = { Text("Hoy") },
                    )
                    NavigationBarItem(
                        selected = route == "historial",
                        onClick = { nav.navigate("historial") { popUpTo("hoy") } },
                        icon = { Icon(Icons.Default.DateRange, null) },
                        label = { Text("Historial") },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "hoy", modifier = Modifier.padding(padding)) {
            composable("hoy") { TodayScreen(vm) }
            composable("historial") { HistoryScreen(vm) { date -> nav.navigate("dia/$date") } }
            composable("dia/{date}", arguments = listOf(navArgument("date") { type = NavType.StringType })) {
                DayDetailScreen(vm, it.arguments?.getString("date").orEmpty()) { nav.popBackStack() }
            }
        }
    }
}
