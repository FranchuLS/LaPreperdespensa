package es.lapreperdespensa

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.LinkProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.view.WindowCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.ImageRequest
import es.lapreperdespensa.ui.screens.AddScreen
import es.lapreperdespensa.ui.screens.AlertsScreen
import es.lapreperdespensa.ui.screens.AuthScreen
import es.lapreperdespensa.ui.screens.HistoryScreen
import es.lapreperdespensa.ui.screens.HomeScreen
import es.lapreperdespensa.ui.screens.ListScreen
import es.lapreperdespensa.ui.screens.MembersScreen
import es.lapreperdespensa.ui.screens.ChooseSyncRole
import es.lapreperdespensa.ui.screens.ClientPairingScreen
import es.lapreperdespensa.ui.screens.ClientPinScreen
import es.lapreperdespensa.ui.screens.CentralSyncScreen
import es.lapreperdespensa.ui.screens.ClientSyncScreen
import es.lapreperdespensa.ui.theme.PreperTheme
import es.lapreperdespensa.ui.theme.Cream
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.viewmodel.SessionViewModel
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(es.lapreperdespensa.i18n.AppLocales.wrap(newBase))
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = syncOnWifi()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = syncOnWifi()
    }

    private fun syncOnWifi() {
        lifecycleScope.launch {
            val app = application as PreperApp
            if (app.syncSettings.configuration.first().role == "client") app.syncCoordinator.synchronize()
        }
    }

    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        applySystemBars()
    }

    private fun applySystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars()
        val app = application as PreperApp
        setContent {
            PreperTheme {
                Surface(Modifier.fillMaxSize()) {
                    Root(app, openAlerts = intent.getBooleanExtra("open_alerts", false), onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= 33) requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val app = application as PreperApp
            if (app.syncSettings.configuration.first().role == "client") {
                app.syncCoordinator.synchronize()
            } else {
                app.repository.expireOverdue(LocalDate.now())
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(request, networkCallback)
    }

    override fun onStop() {
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        super.onStop()
    }
}

@Composable
private fun Root(app: PreperApp, openAlerts: Boolean, onRequestNotifications: () -> Unit) {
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
    val configuration by app.syncSettings.configuration.collectAsStateWithLifecycle(initialValue = null)
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(4600); splash = false }
    if (splash) {
        Splash()
    } else if (!state.ready) {
        Text(stringResource(R.string.splash_loading_inventory), modifier = Modifier.padding(24.dp))
    } else if (configuration == null) {
        Text(stringResource(R.string.splash_loading_config), modifier = Modifier.padding(24.dp))
    } else if (configuration!!.role == "unconfigured") {
        ChooseSyncRole(app, state.members)
    } else if (configuration!!.role == "client_pending") {
        ClientPairingScreen(app)
    } else if (configuration!!.role == "client" && state.members.isEmpty()) {
        ClientPinScreen(app, configuration!!)
    } else if (actor == null) {
        AuthScreen(app.session, state.members)
    } else {
        LaunchedEffect(actor.id) { onRequestNotifications() }
        LaunchedEffect(actor.id, configuration!!.role) {
            if (configuration!!.role == "client") app.syncCoordinator.synchronize()
        }
        val nav = rememberNavController()
        LaunchedEffect(actor.id, openAlerts) {
            if (openAlerts) nav.navigate("alerts")
        }
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(app.repository, actor.name, configuration!!.role, onNavigate = { nav.navigate(it) }, onLogout = {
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
            composable("alerts") { AlertsScreen(app.repository, onHome = { nav.popBackStack("home", false) }) }
            composable("members") { MembersScreen(app.session, app.syncSettings, state.members,
                configuration!!.role == "central", onHome = { nav.popBackStack("home", false) }) }
            composable("sync") {
                if (configuration!!.role == "central") {
                    CentralSyncScreen(app, configuration!!, state.members, actor, onHome = { nav.popBackStack("home", false) })
                } else {
                    ClientSyncScreen(app, configuration!!, actor, onHome = { nav.popBackStack("home", false) })
                }
            }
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
    Column(
        Modifier.fillMaxSize().background(Cream).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(270.dp).background(Paper, RoundedCornerShape(32.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(R.raw.splash).build(),
                imageLoader = loader,
                contentDescription = stringResource(R.string.splash_welcome_animation),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(248.dp),
            )
        }
        Spacer(Modifier.height(30.dp))
        LabelPill(stringResource(R.string.splash_tagline))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.home_brand_label), style = MaterialTheme.typography.headlineMedium,
            color = Forest, textAlign = TextAlign.Center)
        Text(stringResource(R.string.splash_subtitle), style = MaterialTheme.typography.bodyMedium,
            color = Muted, textAlign = TextAlign.Center)
    }
}
