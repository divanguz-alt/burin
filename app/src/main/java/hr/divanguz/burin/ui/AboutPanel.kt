package hr.divanguz.burin.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.BuildConfig
import hr.divanguz.burin.data.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Version, updates from GitHub, location on/off, and where the data comes from. */
@Composable
fun AboutPanel(vm: AppModel, onEnableLocation: () -> Unit) {
    val p = LocalPal.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf(vm.latest) }
    var status by remember {
        mutableStateOf(
            vm.latest?.let { if (it.versionCode > BuildConfig.VERSION_CODE) "Nova verzija ${it.name} (${it.size / 1_000_000} MB)." else "Imaš najnoviju verziju." }.orEmpty(),
        )
    }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Postavke", style = Type.of(22.sp, FontWeight.Bold, p.ink), modifier = Modifier.padding(top = 16.dp))
        Text("Burin ${BuildConfig.VERSION_NAME}", style = Type.of(15.sp, color = p.ink2), modifier = Modifier.padding(top = 2.dp))

        Hairline(strong = true, modifier = Modifier.padding(top = 18.dp))
        Text("Ažuriranja", style = Type.of(17.sp, FontWeight.SemiBold, if (vm.updateAvailable) p.accent else p.ink), modifier = Modifier.padding(top = 10.dp))
        if (status.isNotEmpty()) Text(status, style = Type.of(14.sp, color = p.ink2, lineHeight = 20.sp), modifier = Modifier.padding(top = 4.dp))
        val r = release
        if (r == null || r.versionCode <= BuildConfig.VERSION_CODE) {
            Link(if (busy) "Provjeravam…" else "Provjeri ima li nove verzije") {
                if (busy) return@Link
                busy = true; status = ""
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { Updater.latest() } }
                        .onSuccess {
                            release = it
                            status = if (it.versionCode > BuildConfig.VERSION_CODE) "Nova verzija ${it.name} (${it.size / 1_000_000} MB)." else "Imaš najnoviju verziju."
                        }
                        .onFailure { status = it.message ?: "Provjera nije uspjela." }
                    busy = false
                }
            }
        } else {
            Link(if (busy) "Preuzimam…" else "Preuzmi i instaliraj ${r.name}") {
                if (busy) return@Link
                if (Updater.needsInstallPermission(context)) {
                    status = "Dopusti Burinu instaliranje aplikacija, pa se vrati i dodirni opet."
                    context.startActivity(Updater.installPermissionIntent(context))
                    return@Link
                }
                busy = true
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            Updater.download(context, r) { f -> scope.launch { status = "Preuzimam… ${(f * 100).toInt()} %" } }
                        }
                    }.onSuccess { install(context, it) ; status = "Android će pitati za potvrdu." }
                        .onFailure { status = it.message ?: "Preuzimanje nije uspjelo." }
                    busy = false
                }
            }
        }

        Hairline(strong = true, modifier = Modifier.padding(top = 18.dp))
        Text("Lokacija", style = Type.of(17.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.padding(top = 10.dp))
        Text(
            if (vm.locationOn) "Prvo mjesto u popisu je ono gdje jesi (približna lokacija, samo dok je aplikacija otvorena)."
            else "Isključena. Vidiš samo favorite.",
            style = Type.of(14.sp, color = p.ink2, lineHeight = 20.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        if (vm.locationOn) Link("Isključi lokaciju") { vm.setLocation(false) } else Link("Uključi lokaciju", onClick = onEnableLocation)

        Hairline(strong = true, modifier = Modifier.padding(top = 18.dp))
        Text("Izvori", style = Type.of(17.sp, FontWeight.SemiBold, p.ink), modifier = Modifier.padding(top = 10.dp))
        Text(
            "Prognoza: Open-Meteo (CC BY 4.0), modeli DWD ICON, ECMWF i drugi.\n" +
                "Zrak, UV i pelud: Copernicus CAMS preko Open-Meteo.\n" +
                "Upozorenja: DHMZ (meteo.hr), samo za Hrvatsku.\n" +
                "Radar: RainViewer, zadnja 2 sata.\n" +
                "Karta: OpenFreeMap, © OpenStreetMap suradnici.\n" +
                "Traženje mjesta: Open-Meteo Geocoding (GeoNames).",
            style = Type.of(14.sp, color = p.ink2, lineHeight = 21.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        Text("Vremenska prognoza kao novinski list: boja papira prati vrijeme.", style = Type.of(14.sp, color = p.ink2, lineHeight = 20.sp), modifier = Modifier.padding(top = 12.dp))
        Text("Kod: github.com/divanguz-alt/burin · MIT licenca", style = Type.of(13.sp, color = p.ink2), modifier = Modifier.padding(top = 12.dp))
        Link("Natrag", modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)) { vm.aboutOpen = false }
    }
}

private fun install(context: Context, file: java.io.File) = Updater.install(context, file)
