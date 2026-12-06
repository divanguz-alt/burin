package hr.divanguz.burin.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hr.divanguz.burin.data.Place
import hr.divanguz.burin.data.PlaceSearch
import hr.divanguz.burin.data.RadarFrame
import hr.divanguz.burin.data.RainViewer
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.data.Here
import hr.divanguz.burin.data.Store
import hr.divanguz.burin.data.SourceChoice
import hr.divanguz.burin.data.Source
import hr.divanguz.burin.data.Forecast
import hr.divanguz.burin.model.Words
import hr.divanguz.burin.data.Updater
import hr.divanguz.burin.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val title: String) { TODAY("Danas"), RADAR("Radar"), FORECAST("Prognoza"), HEALTH("Zdravlje") }

/** App state: which places, their reports, the open tab and the place list. */
class AppModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)

    var here by mutableStateOf(store.here)
        private set
    var favourites by mutableStateOf(store.favourites)
        private set
    /** A searched place being looked at without being a favourite. */
    var visiting by mutableStateOf<Place?>(null)
        private set
    var page by mutableIntStateOf(0)
    var tab by mutableStateOf(Tab.TODAY)
    /** The pager's position (page + fraction) and whether a swipe is moving it; drives the chrome colours. */
    var swipePos by mutableFloatStateOf(0f)
    var swiping by mutableStateOf(false)
    var panelOpen by mutableStateOf(false)
    var aboutOpen by mutableStateOf(false)
    /** The newest GitHub release, looked up once per start; null until known or when offline. */
    var latest by mutableStateOf<Updater.Release?>(null)
    val updateAvailable: Boolean get() = (latest?.versionCode ?: 0) > BuildConfig.VERSION_CODE
    var locating by mutableStateOf(false)
        private set
    var locationOn by mutableStateOf(store.useLocation)
        private set

    val reports = mutableStateMapOf<String, Report>()
    val errors = mutableStateMapOf<String, String>()
    val loading = mutableStateMapOf<String, Boolean>()

    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<List<Place>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf(false)
        private set
    private var searchJob: Job? = null

    var radar by mutableStateOf<List<RadarFrame>>(emptyList())
        private set
    var radarError by mutableStateOf(false)
        private set
    private var radarAt = 0L

    /** Pages in swipe order: here, then favourites, then a visited place. */
    val places: List<Place>
        get() {
            val h = here?.takeIf { locationOn }
            val favs = favourites.filter { f -> h == null || !f.same(h) }
            val v = visiting?.takeIf { vis -> (listOfNotNull(h) + favs).none { it.same(vis) } }
            return listOfNotNull(h) + favs + listOfNotNull(v)
        }

    val current: Place? get() = places.getOrNull(page.coerceIn(0, (places.size - 1).coerceAtLeast(0)))

    init {
        (listOfNotNull(here) + favourites).forEach { p -> store.cached(p)?.let { reports[p.key] = it } }
        // Open on the place last looked at.
        store.lastPlaceKey?.let { k -> places.indexOfFirst { it.key == k }.takeIf { it >= 0 }?.let { page = it } }
        if (places.isEmpty() && !locationOn) panelOpen = true
        refreshAll()
        viewModelScope.launch { latest = runCatching { withContext(Dispatchers.IO) { Updater.latest() } }.getOrNull() }
    }

    fun hasLocationPermission(): Boolean =
        getApplication<Application>().checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Called with the permission answer (and on every start while location is on). */
    fun onLocationPermission(granted: Boolean) {
        if (!granted) {
            setLocation(false)
            return
        }
        locating = true
        viewModelScope.launch {
            val found = runCatching { Here.locate(getApplication()) }.getOrNull()
            locating = false
            if (found != null) {
                val moved = here?.same(found) != true || here?.name != found.name
                val wasOn = current?.here == true
                here = found
                store.here = found
                if (moved && wasOn) page = 0
                refresh(found, force = moved)
            } else if (here != null) {
                refresh(here!!)
            }
        }
    }

    fun setLocation(on: Boolean) {
        locationOn = on
        store.useLocation = on
        page = page.coerceIn(0, (places.size - 1).coerceAtLeast(0))
        if (!on && places.isEmpty()) panelOpen = true
    }

    fun select(place: Place) {
        val i = places.indexOfFirst { it.same(place) }
        if (i >= 0) {
            page = i
        } else {
            visiting = place
            page = places.indexOfFirst { it.same(place) }.coerceAtLeast(0)
        }
        store.lastPlaceKey = place.key
        panelOpen = false
        search("")
        refresh(place)
    }

    fun onPage(i: Int) {
        page = i
        places.getOrNull(i)?.let { store.lastPlaceKey = it.key; refresh(it) }
    }

    fun isFavourite(p: Place) = favourites.any { it.same(p) }

    fun toggleFavourite(p: Place) {
        val cur = current
        favourites = if (isFavourite(p)) favourites.filterNot { it.same(p) } else favourites + p.copy(here = false)
        store.favourites = favourites
        if (visiting?.let { v -> favourites.any { it.same(v) } } == true) visiting = null
        // Stay on the same place after the list changes.
        cur?.let { c -> places.indexOfFirst { it.same(c) }.takeIf { it >= 0 }?.let { page = it } }
        page = page.coerceIn(0, (places.size - 1).coerceAtLeast(0))
        store.prune()
        if (isFavourite(p)) refresh(p)
    }

    fun moveFavourite(p: Place, by: Int) {
        val i = favourites.indexOfFirst { it.same(p) }
        val j = i + by
        if (i < 0 || j !in favourites.indices) return
        val cur = current
        favourites = favourites.toMutableList().apply { add(j, removeAt(i)) }
        store.favourites = favourites
        cur?.let { c -> places.indexOfFirst { it.same(c) }.takeIf { it >= 0 }?.let { page = it } }
    }

    /**
     * A new report for [place] when the one on screen is older than [MAX_AGE_MS] (or [force]). A failed
     * fetch is tried again a few times (the network is often not up yet right after the phone wakes);
     * if it still fails the old report stays and [errors] says so, which the header shows in red.
     */
    fun refresh(place: Place, force: Boolean = false) {
        val key = place.key
        if (loading[key] == true) return
        val shown = reports[key]
        if (!force && errors[key] == null && shown != null && shown.sourceKey == store.source.key &&
            System.currentTimeMillis() - shown.fetchedAt < MAX_AGE_MS
        ) return
        loading[key] = true
        viewModelScope.launch {
            for ((i, wait) in RETRY_MS.withIndex()) {
                delay(wait)
                val got = runCatching { store.report(place, if (force) 0 else MAX_AGE_MS) }
                if (got.isSuccess) {
                    reports[key] = got.getOrThrow(); errors.remove(key); break
                }
                if (i == RETRY_MS.lastIndex) errors[key] = "Prognoza nije stigla"
            }
            loading[key] = false
        }
    }

    var euAqi by mutableStateOf(store.euAqi)
        private set

    fun showEuAqi(eu: Boolean) { euAqi = eu; store.euAqi = eu }

    /** Each source's answer for [comparedFor] as one line ("8° · vedro · sutra 14° / 6°"), null while loading. */
    var readings by mutableStateOf<Map<Source, String>?>(null)
        private set
    var comparedFor by mutableStateOf<Place?>(null)
        private set
    private var comparedAt = 0L

    /** Asks every source about the current place; again only after 10 min or for another place. */
    fun compareSources() {
        val place = current ?: return
        if (comparedFor?.key == place.key && System.currentTimeMillis() - comparedAt < 10 * 60_000L && readings != null) return
        comparedFor = place
        readings = null
        viewModelScope.launch {
            val all = store.compare(place)
            if (comparedFor?.key != place.key) return@launch
            readings = all.mapValues { (s, r) -> r.fold({ it?.let { (f, obs) -> reading(f, obs) } ?: "samo u Hrvatskoj" }, { "ne odgovara" }) }
            comparedAt = System.currentTimeMillis()
        }
    }

    private fun reading(f: Forecast, observed: String?): String {
        val c = f.current
        val tomorrow = f.days.getOrNull(1)
        return buildString {
            append(Words.deg(c.temp))
            observed?.let { append(" (izmjereno u ").append(it.removeSuffix("h")).append("\u00A0h)") }
            append(" · ").append(Words.sky(c.code, c.isDay).lowercase())
            tomorrow?.let { append(" · sutra ").append(Words.deg(it.max)).append(" / ").append(Words.deg(it.min)) }
            val rain = f.hours.take(12).sumOf { it.precip }
            append(" · ").append(if (rain < 0.1) "suho 12 h" else "kiša ${Words.mm(rain)} mm u 12 h")
        }
    }

    var source by mutableStateOf(store.source)
        private set

    /** A new forecast source: saved, and every place fetched again. */
    fun chooseSource(choice: SourceChoice) {
        if (choice.average && choice.chosen.isEmpty()) return
        source = choice
        store.source = choice
        refreshAll(force = true)
    }

    fun refreshAll(force: Boolean = false) {
        places.forEach { refresh(it, force) }
    }

    /** The network is back: try again the places whose last fetch failed or is old. */
    fun retryFailed() = refreshAll()

    /** Bumped every minute while the app is open, so the header's age colour follows the clock. */
    var tick by mutableIntStateOf(0)

    fun search(q: String) {
        query = q
        searchJob?.cancel()
        searchError = false
        if (q.trim().length < 2) { results = emptyList(); searching = false; return }
        searching = true
        searchJob = viewModelScope.launch {
            delay(300)
            val r = runCatching { withContext(Dispatchers.IO) { PlaceSearch.search(q) } }
            results = r.getOrDefault(emptyList())
            searchError = r.isFailure
            searching = false
        }
    }

    fun loadRadar() {
        if (System.currentTimeMillis() - radarAt < 5 * 60_000L && radar.isNotEmpty()) return
        viewModelScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { RainViewer.fetch() } }
            r.getOrNull()?.takeIf { it.isNotEmpty() }?.let { radar = it; radarAt = System.currentTimeMillis() }
            radarError = r.isFailure
        }
    }
}

/** A report older than this is fetched again whenever the app is looked at. */
const val MAX_AGE_MS = 10 * 60_000L
/** Waits before each try of one refresh: now, then again after 3, 10 and 30 seconds. */
private val RETRY_MS = listOf(0L, 3_000L, 10_000L, 30_000L)
