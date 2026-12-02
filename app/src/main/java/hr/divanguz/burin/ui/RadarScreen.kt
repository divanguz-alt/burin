package hr.divanguz.burin.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import hr.divanguz.burin.data.Place
import hr.divanguz.burin.data.RadarFrame
import hr.divanguz.burin.data.RainViewer
import hr.divanguz.burin.data.Report
import hr.divanguz.burin.model.Words
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Point
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Radar: the last two hours from RainViewer on a map, then the rain ahead for this place in 15-minute steps. */
@Composable
fun RadarPage(place: Place, report: Report?, frames: List<RadarFrame>, failed: Boolean) {
    val p = LocalPal.current
    var frame by remember(frames) { mutableIntStateOf((frames.size - 1).coerceAtLeast(0)) }
    var playing by remember { mutableStateOf(false) }
    var span by remember { mutableIntStateOf(2) }

    LaunchedEffect(playing, frames) {
        if (!playing || frames.isEmpty()) return@LaunchedEffect
        frame = 0
        while (frame < frames.size - 1) { delay(450); frame++ }
        delay(450)
        playing = false
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val at = frames.getOrNull(frame)
        val zone = ZoneId.systemDefault()
        val t = at?.let { LocalDateTime.ofInstant(Instant.ofEpochSecond(it.time), zone) }
        val ago = at?.let { ((System.currentTimeMillis() / 1000 - it.time) / 60).toInt() }
        val live = frame == frames.size - 1
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Radar, zadnja 2 sata", style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
            Text(
                when {
                    t == null -> if (failed) "radar nije stigao" else "učitavam…"
                    live -> "%02d:%02d · zadnja slika".format(t.hour, t.minute)
                    else -> "%02d:%02d · prije %d min".format(t.hour, t.minute, ago)
                },
                style = Type.of(13.sp, if (live) FontWeight.Normal else FontWeight.SemiBold, if (live) p.ink2 else p.ink),
            )
        }
        RadarMap(place, frames, frame, Modifier.fillMaxWidth().height(340.dp))
        Text("© OpenFreeMap · © OpenStreetMap · radar RainViewer", style = Type.of(11.sp, color = p.ink2), modifier = Modifier.padding(top = 4.dp))

        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(
                Modifier.widthIn(min = 72.dp).heightIn(min = 44.dp).clickable(role = Role.Button, enabled = frames.size > 1) { playing = !playing },
                contentAlignment = androidx.compose.ui.Alignment.CenterStart,
            ) {
                Text(if (playing) "Stani" else "Pokreni", style = Type.of(16.sp, FontWeight.SemiBold, p.ink).copy(textDecoration = TextDecoration.Underline))
            }
            Scrubber(frame, frames.size, Modifier.weight(1f)) { playing = false; frame = it }
        }

        // Ahead.
        val f = report?.forecast
        Hairline(strong = true, thickness = 2.dp, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Unaprijed", style = Type.of(17.sp, FontWeight.SemiBold, p.ink))
            Row(Modifier.semantics { contentDescription = "Raspon prognoze" }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(2, 6, 12).forEach { h ->
                    val on = span == h
                    Box(Modifier.heightIn(min = 44.dp).widthIn(min = 36.dp).clickable(role = Role.Tab) { span = h }.semantics { selected = on }, contentAlignment = androidx.compose.ui.Alignment.Center) {
                        Text("$h h", style = Type.of(15.sp, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.ink else p.ink2).copy(textDecoration = if (on) TextDecoration.Underline else null))
                    }
                }
            }
        }
        if (f == null) {
            Text("Učitavam prognozu…", style = Type.of(15.sp, color = p.ink2))
            return@Column
        }
        val q = if (f.quarters.size >= 8) f.quarters.take(span * 4).map { LocalDateTime.parse(it.time) to it.precip }
        else f.hours.take(span).map { LocalDateTime.parse(it.time) to it.precip / 4 }
        Text(aheadSentence(q, span), style = Type.of(18.sp, color = p.ink, lineHeight = 25.sp), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        RainBars(q.map { it.second }, "Kiša idućih $span ${hoursWord(span)} po 15 minuta")
        val every = when (span) { 2 -> 2; 6 -> 6; else -> 12 } // ticks every 30 min / 1.5 h / 3 h (in quarters)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            q.indices.filter { it % every == 0 }.plus(q.size).forEach { i ->
                val label = if (i == 0) "sada" else q.getOrNull(i)?.first?.let { "%02d:%02d".format(it.hour, it.minute) }
                    ?: q.lastOrNull()?.first?.plusMinutes(15)?.let { "%02d:%02d".format(it.hour, it.minute) }.orEmpty()
                Text(label, style = Type.of(12.sp, color = p.ink2))
            }
        }
        Text(
            if (f.quarters.size >= 8) "Prošlost je radarska snimka, budućnost je model (Open-Meteo, 15-minutni koraci)."
            else "Prošlost je radarska snimka, budućnost je prognoza po satima (${report?.source}).",
            style = Type.of(12.sp, color = p.ink2, lineHeight = 17.sp),
            modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
        )
    }
}

/** A hairline track with a square thumb; tap or drag to pick a radar frame. */
@Composable
private fun Scrubber(value: Int, count: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    val p = LocalPal.current
    val last = (count - 1).coerceAtLeast(1)
    fun pick(x: Float, w: Float) = ((x / w).coerceIn(0f, 1f) * last).let { kotlin.math.round(it).toInt() }
    androidx.compose.foundation.Canvas(
        modifier.height(44.dp)
            .semantics {
                contentDescription = "Vrijeme radarske slike"
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(value.toFloat(), 0f..last.toFloat(), (count - 2).coerceAtLeast(0))
                setProgress { v -> onChange(kotlin.math.round(v).toInt().coerceIn(0, last)); true }
            }
            .pointerInput(count) { detectTapGestures { onChange(pick(it.x, size.width.toFloat())) } }
            .pointerInput(count) { detectHorizontalDragGestures { change, _ -> onChange(pick(change.position.x, size.width.toFloat())) } },
    ) {
        val y = size.height / 2
        val x = if (count < 2) size.width else value / last.toFloat() * size.width
        drawLine(p.rule, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 3.dp.toPx())
        drawLine(p.ink, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(x, y), 3.dp.toPx())
        for (i in 0..last step 6) {
            val tx = i / last.toFloat() * size.width
            drawLine(p.ink2, androidx.compose.ui.geometry.Offset(tx, y + 6.dp.toPx()), androidx.compose.ui.geometry.Offset(tx, y + 11.dp.toPx()), 1.dp.toPx())
        }
        val s = 18.dp.toPx()
        drawRect(p.ink, androidx.compose.ui.geometry.Offset((x - s / 2).coerceIn(0f, size.width - s), y - s / 2), androidx.compose.ui.geometry.Size(s, s))
    }
}

/** "2 sata", "6 sati", "12 sati". */
fun hoursWord(n: Int) = if (n % 10 in 2..4 && n % 100 !in 12..14) "sata" else "sati"

/** "Kiša od 14:20, najjača oko 15:15." / "Suho idućih 6 sati." */
fun aheadSentence(q: List<Pair<LocalDateTime, Double>>, span: Int): String {
    fun hm(t: LocalDateTime) = "%02d:%02d".format(t.hour, t.minute)
    val wet = q.map { it.second >= 0.05 }
    val first = wet.indexOf(true)
    if (first < 0) return "Suho idućih $span ${hoursWord(span)}."
    val end = (first + 1 until q.size).firstOrNull { !wet[it] && (it + 1 >= q.size || !wet[it + 1]) }
    val peak = (first until (end ?: q.size)).maxByOrNull { q[it].second } ?: first
    val start = if (first == 0) "Kiša pada" else "Kiša od ${hm(q[first].first)}"
    val peakText = if (peak != first) ", najjača oko ${hm(q[peak].first)}" else ""
    val endText = if (end != null) ", prestaje oko ${hm(q[end].first)}." else "."
    return start + peakText + endText
}

/** The MapLibre map: OpenFreeMap underneath (light or dark with the page), radar frames on top, the place marked. */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun RadarMap(place: Place, frames: List<RadarFrame>, frame: Int, modifier: Modifier) {
    val context = LocalContext.current
    val p = LocalPal.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = p.dark
    val holder = remember { arrayOfNulls<MapLibreMap>(1) }
    val styleState = remember { mutableStateOf<Style?>(null) }
    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply { onCreate(null) }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }
    // Load (or reload, when day turns to night) the base style.
    LaunchedEffect(dark) {
        styleState.value = null
        mapView.getMapAsync { map ->
            holder[0] = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.uiSettings.isLogoEnabled = false
            map.setMaxZoomPreference(10.0)
            map.setMinZoomPreference(3.0)
            map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/" + if (dark) "dark" else "positron")) { style ->
                styleState.value = style
            }
        }
    }
    // Centre on the place.
    LaunchedEffect(place.key) {
        mapView.getMapAsync { map ->
            map.cameraPosition = CameraPosition.Builder().target(LatLng(place.lat, place.lon)).zoom(6.6).build()
        }
    }
    // Radar frames: one raster layer each, only the chosen one visible, so scrubbing doesn't reload tiles.
    val style = styleState.value
    LaunchedEffect(style, frames) {
        style ?: return@LaunchedEffect
        style.layers.filter { it.id.startsWith("radar-") }.forEach { style.removeLayer(it) }
        style.sources.filter { it.id.startsWith("radar-") || it.id == "place" }.forEach { style.removeSource(it) }
        frames.forEachIndexed { i, fr ->
            val tiles = TileSet("tileset", fr.tiles).apply { maxZoom = RainViewer.MAX_ZOOM.toFloat(); minZoom = 0f }
            style.addSource(RasterSource("radar-src-$i", tiles, 256))
            style.addLayer(RasterLayer("radar-$i", "radar-src-$i").withProperties(
                PropertyFactory.rasterOpacity(0f),
                PropertyFactory.rasterFadeDuration(0f),
            ))
        }
        style.addSource(GeoJsonSource("place", Point.fromLngLat(place.lon, place.lat)))
        style.addLayer(CircleLayer("radar-place", "place").withProperties(
            PropertyFactory.circleRadius(5.5f),
            PropertyFactory.circleColor(p.ink.toArgb()),
            PropertyFactory.circleStrokeColor(p.paper.toArgb()),
            PropertyFactory.circleStrokeWidth(2.5f),
        ))
    }
    LaunchedEffect(style, frames, frame) {
        style ?: return@LaunchedEffect
        frames.indices.forEach { i ->
            style.getLayer("radar-$i")?.setProperties(PropertyFactory.rasterOpacity(if (i == frame) 0.78f else 0f))
        }
    }
    LaunchedEffect(style, place.key) {
        (style?.getSource("place") as? GeoJsonSource)?.setGeoJson(Point.fromLngLat(place.lon, place.lat))
    }
    AndroidView(
        factory = {
            // Let the map pan inside the scrolling page.
            mapView.setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
            mapView
        },
        modifier = modifier.background(p.rule),
    )
}
