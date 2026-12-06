package hr.divanguz.burin.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.model.Kind
import hr.divanguz.burin.model.Palettes
import hr.divanguz.burin.model.Scene

fun sceneOf(r: Report?): Scene = r?.forecast?.current?.let { Scene.of(Kind.of(it.code), it.isDay) } ?: Scene.RAIN

@Composable
fun BurinApp(vm: AppModel, onEnableLocation: () -> Unit) {
    val places = vm.places
    val place = vm.current
    val report = place?.let { vm.reports[it.key] }

    BackHandler(enabled = vm.aboutOpen || vm.panelOpen || vm.tab != Tab.TODAY) {
        when {
            vm.aboutOpen -> vm.aboutOpen = false
            vm.panelOpen && places.isNotEmpty() -> { vm.panelOpen = false; vm.search("") }
            vm.tab != Tab.TODAY -> vm.tab = Tab.TODAY
        }
    }
    LaunchedEffect(vm.tab) { if (vm.tab == Tab.RADAR) vm.loadRadar() }

    // While swiping between places the header and nav colours move with the finger, page by page.
    val onPager = !vm.aboutOpen && !vm.panelOpen && place != null && vm.tab == Tab.TODAY
    val pos = vm.swipePos
    val chrome = if (onPager && vm.swiping && places.size > 1) {
        val a = floor(pos).toInt().coerceIn(0, places.size - 1)
        val b = (a + 1).coerceAtMost(places.size - 1)
        fun pal(i: Int) = Palettes.of(sceneOf(vm.reports[places[i].key])).toPal()
        pal(a).mix(pal(b), (pos - a).coerceIn(0f, 1f))
    } else Palettes.of(sceneOf(report)).toPal()
    PalProvider(chrome, immediate = onPager && vm.swiping) {
        val p = LocalPal.current
        Box(Modifier.fillMaxSize().background(p.paper)) {
            Column(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(horizontal = 22.dp),
            ) {
                // Age of what's shown: plain under an hour, "staro" in the accent after it, red after
                // two hours or when the last try failed (the old report stays on screen).
                val now = vm.tick.let { System.currentTimeMillis() }
                val age = report?.let { now - it.fetchedAt } ?: 0L
                val failed = place?.let { vm.errors[it.key] } != null && place?.let { vm.loading[it.key] } != true
                val stale = when {
                    report == null -> Stale.NO
                    failed || age >= 2 * 60 * 60_000L -> Stale.RED
                    age >= 60 * 60_000L -> Stale.OLD
                    else -> Stale.NO
                }
                Header(
                    name = place?.name ?: "Burin",
                    isHere = place?.here == true,
                    open = vm.panelOpen,
                    stamp = report?.forecast?.current?.time?.let {
                        stamp(it) + when {
                            failed -> " · nije osvježeno"
                            stale != Stale.NO -> " · staro"
                            else -> ""
                        }
                    }.orEmpty(),
                    stale = stale,
                    onToggle = {
                        if (vm.panelOpen && places.isEmpty()) return@Header
                        vm.panelOpen = !vm.panelOpen; vm.aboutOpen = false; vm.search("")
                    },
                    settingsOpen = vm.aboutOpen,
                    updateAvailable = vm.updateAvailable,
                    onSettings = { vm.aboutOpen = !vm.aboutOpen; vm.panelOpen = false; vm.search("") },
                )
                DoubleRule()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        vm.aboutOpen -> AboutPanel(vm, onEnableLocation)
                        vm.panelOpen || place == null -> PlacesPanel(vm, onEnableLocation)
                        vm.tab == Tab.TODAY -> TodayPager(vm)
                        vm.tab == Tab.RADAR -> RadarPage(place, report, vm.radar, vm.radarError)
                        vm.tab == Tab.FORECAST -> ForecastPage(report)
                        vm.tab == Tab.HEALTH -> HealthPage(report, vm.euAqi, vm::showEuAqi)
                    }
                }
                if (!vm.panelOpen && !vm.aboutOpen && vm.tab == Tab.TODAY) {
                    PageMarks(places.size, vm.page, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp))
                }
                BottomNav(vm.tab) { t ->
                    vm.panelOpen = false; vm.aboutOpen = false; vm.search("")
                    vm.tab = t
                }
            }
        }
    }
}

/** Swipe between here and the favourites; the colours follow the page you land on. */
@Composable
private fun TodayPager(vm: AppModel) {
    val places = vm.places
    val pager = rememberPagerState(initialPage = vm.page.coerceIn(0, (places.size - 1).coerceAtLeast(0))) { places.size }
    LaunchedEffect(vm.page, places.size) {
        if (vm.page in places.indices && pager.currentPage != vm.page) pager.scrollToPage(vm.page)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { if (it != vm.page && it in vm.places.indices) vm.onPage(it) }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress to pager.currentPage + pager.currentPageOffsetFraction }
            .collect { (moving, at) -> vm.swiping = moving; vm.swipePos = at }
    }
    HorizontalPager(pager, modifier = Modifier.fillMaxSize(), key = { places.getOrNull(it)?.key ?: it }, beyondViewportPageCount = 1) { i ->
        val pl = places.getOrNull(i) ?: return@HorizontalPager
        // Each page in its own weather's colours, so swiping shows the next place's paper coming in.
        PalProvider(Palettes.of(sceneOf(vm.reports[pl.key]))) {
            val p = LocalPal.current
            Box(Modifier.fillMaxSize().clipToBounds().background(p.paper)) {
                TodayPage(
                    report = vm.reports[pl.key],
                    loading = vm.loading[pl.key] == true,
                    error = vm.errors[pl.key],
                    onRefresh = { vm.refresh(pl, force = true) },
                    onForecast = { vm.tab = Tab.FORECAST },
                    onHealth = { vm.tab = Tab.HEALTH },
                    euAqi = vm.euAqi,
                    pageOffset = { (pager.currentPage - i) + pager.currentPageOffsetFraction },
                )
            }
        }
    }
}
