package hr.divanguz.burin

import android.Manifest
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import hr.divanguz.burin.ui.LocalMotion
import hr.divanguz.burin.ui.motionOn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import hr.divanguz.burin.model.Palettes
import hr.divanguz.burin.ui.AppModel
import hr.divanguz.burin.ui.BurinApp
import hr.divanguz.burin.ui.sceneOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppModel by viewModels()
    private val motion = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        motion.value = motionOn(this)
        enableEdgeToEdge()
        setContent {
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) vm.setLocation(true)
                vm.onLocationPermission(granted)
            }
            val enableLocation = {
                if (vm.hasLocationPermission()) { vm.setLocation(true); vm.onLocationPermission(true) }
                else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            LaunchedEffect(Unit) {
                // With permission the resume hook below locates; without it, ask once.
                if (vm.locationOn && !vm.hasLocationPermission()) ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            // Status and navigation bar icons dark on light paper, light on the night paper.
            val dark = Palettes.of(sceneOf(vm.current?.let { vm.reports[it.key] })).dark
            SideEffect {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CompositionLocalProvider(LocalMotion provides motion.value) { BurinApp(vm, enableLocation) }
        }
        // Back in the app after a while: refresh what's stale and look where we are again.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                motion.value = motionOn(this@MainActivity)
                vm.refreshAll()
                if (vm.locationOn && vm.hasLocationPermission() && !vm.locating) vm.onLocationPermission(true)
                // While the app is on screen: fetch again when the network comes back, and every
                // minute look whether a report has grown older than 10 minutes (no request otherwise).
                val net = getSystemService(ConnectivityManager::class.java)
                val back = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) { runOnUiThread { vm.retryFailed() } }
                }
                runCatching { net.registerDefaultNetworkCallback(back) }
                try {
                    while (true) { delay(60_000); vm.refreshAll(); vm.tick++ }
                } finally {
                    runCatching { net.unregisterNetworkCallback(back) }
                }
            }
        }
    }
}
