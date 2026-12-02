package hr.divanguz.burin.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import hr.divanguz.burin.data.Source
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

        SourceSection(vm)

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

/** Settings → Izvor prognoze: one source, or the average of the ticked ones. */
@Composable
private fun SourceSection(vm: AppModel) {
    val p = LocalPal.current
    val choice = vm.source
    androidx.compose.runtime.LaunchedEffect(vm.current?.key) { vm.compareSources() }
    val readings = vm.readings
    Hairline(strong = true, modifier = Modifier.padding(top = 18.dp))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Izvor prognoze", style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
        Row(Modifier.semantics { contentDescription = "Način" }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(false to "jedan", true to "prosjek").forEach { (avg, label) ->
                val on = choice.average == avg
                Box(
                    Modifier.heightIn(min = 44.dp).clickable(role = Role.Tab) { vm.chooseSource(choice.copy(average = avg)) }.semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = Type.of(15.sp, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.ink else p.ink2).copy(textDecoration = if (on) TextDecoration.Underline else null))
                }
            }
        }
    }
    Text(
        (if (choice.average) "Temperature i kiša su prosjek označenih, nebo ono što kaže većina. DHMZ-ova izmjerena temperatura ostaje kakva jest."
        else "Vjetar, izlazak sunca, UV i zrak uvijek su s Open-Meteo.") +
            (vm.comparedFor?.let { " Ispod svakog piše što sada kaže za ${it.name}." } ?: ""),
        style = Type.of(13.sp, color = p.ink2, lineHeight = 18.sp),
    )
    Source.entries.forEach { s ->
        val on = if (choice.average) s in choice.chosen else choice.single == s
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(role = if (choice.average) Role.Checkbox else Role.RadioButton) {
                        vm.chooseSource(
                            if (choice.average) choice.copy(chosen = if (on) choice.chosen - s else choice.chosen + s)
                            else choice.copy(single = s),
                        )
                    }
                    .semantics { selected = on },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A filled square is chosen: the same mark the warnings use.
                Box(
                    Modifier.size(12.dp)
                        .then(if (on) Modifier.background(p.ink) else Modifier.border(1.5.dp, p.ink2)),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(s.label, style = Type.of(16.sp, if (on) FontWeight.SemiBold else FontWeight.Normal, p.ink))
                    Text(
                        if (readings == null) "Pitam…" else readings[s].orEmpty(),
                        style = Type.of(14.sp, color = p.ink, lineHeight = 19.sp),
                    )
                    Text(s.note, style = Type.of(12.sp, color = p.ink2, lineHeight = 16.sp))
                }
            }
            Hairline()
        }
    }
}

private fun install(context: Context, file: java.io.File) = Updater.install(context, file)
