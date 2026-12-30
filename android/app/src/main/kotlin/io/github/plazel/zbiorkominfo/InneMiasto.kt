package io.github.plazel.zbiorkominfo

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.Cities
import io.github.plazel.zbiorkominfo.core.Search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Telefon w innym mieście niż wybrane: pytanie, czy je zmienić, a po zaznaczeniu „Zawsze…” zmiana od razu (ustawienie [Stan.miastoAuto]).
 * Sprawdzane po uruchomieniu i po powrocie do aplikacji oraz przy okazji sekcji, które i tak szukają położenia; w tle – nic.
 */
class InneMiasto(private val s: Stan) {
    /** miasto, o które trzeba zapytać */ var pytanie by mutableStateOf<String?>(null); private set
    private var ost = 0L; private var praca: Job? = null; /** miasto wybrane ręcznie – nie wracać do tego, w którym jest telefon */ private var reczne = false
    /** odmowa dla pary „wybrane, wykryte” – na dobę */
    private fun odmowa(x: String) = s.prefs.getString("nieMiasto", "")!!.split('|').let { it.size == 3 && it[0] == s.kod && it[1] == x && System.currentTimeMillis() - (it[2].toLongOrNull() ?: 0) < 86400000L }
    private fun odmow(x: String) = s.prefs.edit().putString("nieMiasto", "${s.kod}|$x|${System.currentTimeMillis()}").apply()
    private val mozna get() = s.kod != null && s.miasto != null && s.miastoAuto != NIE && s.miastoStale == null && s.jazda.k == null && s.komputer.b == null
    /** użytkownik wybrał miasto z listy */ fun wybrano() { reczne = true; pytanie = null }

    /** po uruchomieniu i powrocie: nie częściej niż co 5 minut */
    fun sprawdz() { val t = System.currentTimeMillis(); if (t - ost < 300000 || praca?.isActive == true || !mozna || !maZgode(s.app) || !wlaczoneGps(s.app)) return
        praca = s.zakres.launch { var p: Polozenie? = null; withTimeoutOrNull(15000) { polozenia(s.app).collectUntil { p = it; it.dokl < 1500 } }; p?.takeIf { it.dokl < 3000 }?.let { ost = t; jest(it) } } }

    /** telefon jest w miejscu [p] */
    suspend fun jest(p: Polozenie) { val k = s.kod ?: return; if (!mozna || p.dokl > 3000) return
        val x = withContext(Dispatchers.IO) { (s.miasto?.z?.file("miasta.json"))?.let { b -> runCatching { Search.otherCity(b, p.lat, p.lon, k) }.getOrNull() } }; if (s.kod != k || !mozna) return
        if (x == null) { pytanie = null; reczne = false; return }; if (reczne) { reczne = false; odmow(x); return }; if (odmowa(x)) return; if (s.miastoAuto == ZAWSZE) zmien(x) else pytanie = x }

    fun zmien(x: String) { val q = s.nav.sekcja; pytanie = null; s.wybierz(x); s.nav.wybierz(q); reczne = false; if (s.miastoAuto == ZAWSZE) Toast.makeText(s.app, tr("Miasto: ${Cities.name(x)}"), Toast.LENGTH_LONG).show() }
    fun nie() { pytanie?.let(::odmow); pytanie = null }

    companion object { const val PYTAJ = "pytaj"; const val ZAWSZE = "zawsze"; const val NIE = "nie"; val WYBOR = listOf(PYTAJ to "Pytaj", ZAWSZE to "Zmieniaj zawsze", NIE to "Nie zmieniaj") }
}

/** Pytanie o zmianę miasta z możliwością wyboru na stałe. */
@Composable
fun OknoInnegoMiasta(s: Stan) { val q = s.inneMiasto; val x = q.pytanie ?: return; var zawsze by remember(x) { mutableStateOf(false) }; val k = Zi.k
    Okno({ q.nie() }) { T("Zmienić miasto?", size = 17.sp, w = FontWeight.Bold); Column { Dana("Położenie telefonu", Cities.name(x)); Kreska(); Dana("Wybrane miasto", s.kod?.let { Cities.name(it) } ?: ""); Kreska()
            Row(Modifier.fillMaxWidth().dotyk(role = Role.Checkbox) { zawsze = !zawsze }.semantics { selected = zawsze }.heightIn(min = 50.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Pole01(zawsze); T("Zawsze zmieniaj automatycznie", Modifier.weight(1f)) } }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Nie zmieniaj", glowny = false) { q.nie() }; PrzyciskT("Zmień miasto") { if (zawsze) s.miastoAuto = InneMiasto.ZAWSZE; q.zmien(x) } } } }

/** pole wyboru: puste albo z „ptaszkiem” */
@Composable
fun Pole01(on: Boolean) { val k = Zi.k; Box(Modifier.size(20.dp).rog(Rog.maly).background(if (on) k.fg else k.bg).ramka(if (on) k.fg else k.grey, 1.5.dp, Rog.maly), Alignment.Center) { if (on) Ikona("zaznacz", 13.dp, k.bg) } }
