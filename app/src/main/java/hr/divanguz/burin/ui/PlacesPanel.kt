package hr.divanguz.burin.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.divanguz.burin.data.Place
import hr.divanguz.burin.model.Kind
import hr.divanguz.burin.model.Words
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The place list the header folds open: a search field, "here", favourites. Not an overlay — the page
 * itself turns into the list, like an almanac's table of contents.
 */
@Composable
fun PlacesPanel(vm: AppModel, onEnableLocation: () -> Unit) {
    val p = LocalPal.current
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            BasicTextField(
                value = vm.query,
                onValueChange = vm::search,
                singleLine = true,
                textStyle = Type.of(17.sp, color = p.ink),
                cursorBrush = SolidColor(p.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().height(50.dp).semantics { contentDescription = "Traži mjesto" },
                decorationBox = { inner ->
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (vm.query.isEmpty()) Text("Traži grad ili mjesto", style = Type.of(17.sp, color = p.ink2))
                            inner()
                        }
                        Hairline(strong = true, thickness = 2.dp)
                    }
                },
            )
        }

        if (vm.query.trim().length >= 2) {
            Section("Rezultati")
            when {
                vm.searching && vm.results.isEmpty() -> Note("Tražim…")
                vm.searchError -> Note("Pretraga nije uspjela. Provjeri vezu.")
                vm.results.isEmpty() -> Note("Nema mjesta »${vm.query.trim()}«.")
                else -> vm.results.forEach { pl -> PlaceRow(vm, pl, showCountry = true) }
            }
        } else {
            Section("Ovdje")
            val here = vm.here
            when {
                !vm.locationOn -> Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Lokacija je isključena.", style = Type.of(15.sp, color = p.ink2), modifier = Modifier.weight(1f))
                    Link("Uključi", onClick = onEnableLocation)
                }
                here == null -> Note(if (vm.locating) "Tražim gdje si…" else "Lokacija još nije poznata.")
                else -> PlaceRow(vm, here, isHere = true)
            }
            Section("Favoriti")
            val favs = vm.favourites.filter { f -> vm.here?.takeIf { vm.locationOn }?.same(f) != true }
            if (favs.isEmpty()) Note("Još nema favorita. Potraži mjesto i dodirni zvjezdicu.")
            favs.forEach { pl -> PlaceRow(vm, pl) }
        }

        Text(
            "Zvjezdica sprema mjesto u favorite. Na ekranu Danas između njih prelaziš povlačenjem lijevo i desno.",
            style = Type.of(13.sp, color = p.ink2, lineHeight = 19.sp),
            modifier = Modifier.padding(top = 18.dp),
        )
        Link("O aplikaciji i ažuriranja", color = p.ink2, modifier = Modifier.padding(bottom = 12.dp)) { vm.aboutOpen = true }
    }
}

@Composable
private fun Section(title: String) {
    val p = LocalPal.current
    Column(Modifier.padding(top = 18.dp)) {
        Text(title, style = Type.of(13.sp, FontWeight.Medium, p.ink2), modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
        Hairline(strong = true)
    }
}

@Composable
private fun Note(text: String) {
    val p = LocalPal.current
    Text(text, style = Type.of(15.sp, color = p.ink2, lineHeight = 21.sp), modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun PlaceRow(vm: AppModel, place: Place, isHere: Boolean = false, showCountry: Boolean = false) {
    val p = LocalPal.current
    val report = vm.reports[place.key]
    val selected = vm.current?.same(place) == true
    val fav = vm.isFavourite(place)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 58.dp).clickable(role = Role.Button, onClickLabel = "Otvori prognozu") { vm.select(place) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        place.name,
                        style = Type.of(17.sp, if (selected) FontWeight.Bold else FontWeight.Medium, p.ink)
                            .copy(textDecoration = if (selected) TextDecoration.Underline else null),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOfNotNull(
                        if (isHere) "Ovdje si" else null,
                        place.admin.takeIf { it.isNotBlank() },
                        place.country.takeIf { showCountry && it.isNotBlank() },
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = Type.of(13.sp, color = p.ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                report?.forecast?.current?.let { c ->
                    MiniIcon(Kind.of(c.code), c.isDay)
                    Text(Words.deg(c.temp), style = Type.of(17.sp, color = p.ink), textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                }
            }
            if (isHere) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { LocationArrow(p.ink2, Modifier.size(14.dp)) }
            } else {
                Box(
                    Modifier.size(44.dp)
                        .clickable(role = Role.Checkbox, onClickLabel = if (fav) "Makni iz favorita" else "Dodaj u favorite") { vm.toggleFavourite(place) }
                        .semantics { contentDescription = "Favorit ${place.name}"; stateDescription = if (fav) "u favoritima" else "nije u favoritima" },
                    contentAlignment = Alignment.Center,
                ) { Star(fav) }
            }
        }
        Hairline()
    }
}

@Composable
private fun Star(filled: Boolean) {
    val p = LocalPal.current
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 20f
        val path = Path()
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5
            val r = if (k % 2 == 1) 3.6f else 8.6f
            val pt = Offset((10 + cos(a) * r).toFloat() * s, (10.6f + sin(a).toFloat() * r) * s)
            if (k == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
        if (filled) drawPath(path, p.accent)
        drawPath(path, if (filled) p.accent else p.ink2, style = Stroke(1.5f * s, join = StrokeJoin.Round))
    }
}
