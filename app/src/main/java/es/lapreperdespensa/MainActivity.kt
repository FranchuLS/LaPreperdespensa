package es.lapreperdespensa

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.ImageRequest
import es.lapreperdespensa.ui.screens.AddScreen
import es.lapreperdespensa.ui.screens.AuthScreen
import es.lapreperdespensa.ui.screens.HistoryScreen
import es.lapreperdespensa.ui.screens.HomeScreen
import es.lapreperdespensa.ui.screens.ListScreen
import es.lapreperdespensa.ui.screens.MembersScreen
import es.lapreperdespensa.ui.theme.PreperTheme
import es.lapreperdespensa.ui.viewmodel.SessionViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PreperApp
        setContent {
            PreperTheme {
                Surface(Modifier.fillMaxSize()) {
                    Root(app, onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= 33) requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    })
                }
            }
        }
    }
}

@Composable
private fun Root(app: PreperApp, onRequestNotifications: () -> Unit) {
    val factory = remember(app) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SessionViewModel(app.repository, app.session) as T
        }
    }
    val sessionViewModel: SessionViewModel = viewModel(factory = factory)
    val state by sessionViewModel.uiState.collectAsStateWithLifecycle()
    val actor = state.actor
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2100); splash = false }
    if (splash) {
        Splash()
    } else if (!state.ready) {
        Text("Cargando inventario…", modifier = Modifier.padding(24.dp))
    } else if (actor == null) {
        AuthScreen(app.session, state.members)
    } else {
        LaunchedEffect(actor.id) { onRequestNotifications() }
        val nav = rememberNavController()
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(actor.name, onNavigate = { nav.navigate(it) }, onLogout = {
                    // This callback launches in the screen scope.
                    nav.navigate("logout")
                })
            }
            composable("logout") {
                LaunchedEffect(Unit) {
                    app.session.logout()
                    nav.popBackStack("home", false)
                }
            }
            composable("add") { AddScreen(app.repository, actor, onHome = { nav.popBackStack("home", false) }) }
            composable("subtract") {
                ListScreen(app.repository, actor, mode = "subtract", onHome = { nav.popBackStack("home", false) })
            }
            composable("search") {
                ListScreen(app.repository, actor, mode = "search", onHome = { nav.popBackStack("home", false) })
            }
            composable("browse") {
                ListScreen(app.repository, actor, mode = "browse", onHome = { nav.popBackStack("home", false) })
            }
            composable("delete") {
                ListScreen(app.repository, actor, mode = "delete", onHome = { nav.popBackStack("home", false) })
            }
            composable("history") { HistoryScreen(app.repository, onHome = { nav.popBackStack("home", false) }) }
            composable("members") { MembersScreen(app.session, state.members, onHome = { nav.popBackStack("home", false) }) }
        }
    }
}

@Composable
private fun Splash() {
    val context = LocalContext.current
    val loader = remember(context) {
        ImageLoader.Builder(context).components {
            if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
        }.build()
    }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(R.raw.splash).build(),
            imageLoader = loader,
            contentDescription = "Animación de bienvenida",
            modifier = Modifier.fillMaxSize(0.75f),
        )
        Spacer(Modifier.height(16.dp))
        Text("La preperdespensa", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    }
}
