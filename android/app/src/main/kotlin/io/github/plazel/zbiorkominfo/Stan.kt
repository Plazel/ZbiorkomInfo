package io.github.plazel.zbiorkominfo

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class Aplikacja : Application() {
    lateinit var stan: Stan
    override fun onCreate() { super.onCreate(); io.github.plazel.zbiorkominfo.core.Feeds.RELAY = BuildConfig.POSREDNIK; stan = Stan(this); Odswiezanie.zaplanuj(this) }
}
val Context.stan: Stan get() = (applicationContext as Aplikacja).stan

/** Wszystko, co dotyczy wybranego miasta: dane i liczone z nich widoki. */
class Miasto(val kod: String, val z: Source, val clock: Clock = Clock()) {
    val obszar = areaOfCity(kod); val ix: Index = z.index(obszar); val bo = Boards(ix, z, clock, kod); val tt get() = bo.tt; val views = Views(bo.tt); val feeds = Feeds(z, clock); val live = Live(bo, feeds)
    val pal = Palette(ix); val search = Search(bo); val planner by lazy { Planner(bo, z) }; val sekcje = Sections.of(ix, kod); val alerts = Alerts(feeds, kod)
    /** przebiegi linii na mapie – tylko linie tego miasta */
    val mapa: MapData? by lazy { z.file(MapData.path(obszar))?.let { b -> runCatching { MapData.read(b) { id -> ix.byId[id]?.let { inCity(it, kod) } == true } }.getOrNull() } }
    fun poNumerze(n: String): Route? = ix.routes.firstOrNull { it.n == n && inCity(it, kod) } ?: ix.routes.firstOrNull { it.n == n }
}

enum class Sekcja(val tytul: String, val ikona: String) { ROZKLADY("Rozkłady", "nav_tt"), MAPA("Mapa", "nav_map"), ODJAZDY("Odjazdy", "nav_dep"), POLACZENIA("Połączenia", "nav_jp"), AKTUALNOSCI("Aktualności", "nav_news") }

sealed interface Ekran {
    data class Linia(val id: String) : Ekran
    data class Rozklad(val id: String, val di: Int, val si: Int) : Ekran
    data class Przystanek(val st: StopSel) : Ekran
    /** kurs na mapie: przebieg pojazdu z listą przystanków */
    class Kurs(val run: Run?, val veh: Vehicle?) : Ekran
    data object Ustawienia : Ekran
    data object Szukaj : Ekran
    data object Miasta : Ekran
}

/** Przejścia: osobna historia dla każdej sekcji; wstecz z początku sekcji wraca do Rozkładów. */
class Nawigacja(start: Sekcja) {
    var sekcja by mutableStateOf(start); private set
    private val st: Map<Sekcja, SnapshotStateList<Ekran>> = Sekcja.entries.associateWith { mutableStateListOf() }
    /** okna nad sekcją: wyszukiwarka, miasta, ustawienia */
    var okno by mutableStateOf<Ekran?>(null)
    val stos: SnapshotStateList<Ekran> get() = st.getValue(sekcja)
    val ekran: Ekran? get() = stos.lastOrNull()
    val mozeWstecz: Boolean get() = okno != null || stos.isNotEmpty() || sekcja != Sekcja.ROZKLADY
    fun idz(e: Ekran) { okno = null; if (stos.lastOrNull() != e) stos.add(e) }
    fun idzW(s: Sekcja, e: Ekran?) { okno = null; sekcja = s; if (e == null) stos.clear() else if (stos.lastOrNull() != e) stos.add(e) }
    fun zamien(e: Ekran) { if (stos.isNotEmpty()) stos[stos.size - 1] = e else stos.add(e) }
    /** dotknięcie sekcji na pasku: przejście, a w otwartej sekcji – powrót na jej początek */
    fun wybierz(s: Sekcja) { okno = null; if (s == sekcja) stos.clear() else sekcja = s }
    fun wstecz(): Boolean { if (okno != null) { okno = null; return true }; if (stos.isNotEmpty()) { stos.removeAt(stos.size - 1); return true }; if (sekcja != Sekcja.ROZKLADY) { sekcja = Sekcja.ROZKLADY; return true }; return false }
    fun odNowa() { st.values.forEach { it.clear() }; okno = null; sekcja = Sekcja.ROZKLADY }
}

class Stan(val app: Application, val baza: Baza = Baza(File(app.filesDir, "dane"), BuildConfig.DANE), val zakres: CoroutineScope = MainScope()) {
    val prefs = app.getSharedPreferences("zi", Context.MODE_PRIVATE)
    var miasto by mutableStateOf<Miasto?>(null); private set
    var kod by mutableStateOf(prefs.getString("miasto", null)); private set
    var brak by mutableStateOf(false); private set
    var wczytuje by mutableStateOf(false); private set
    /** pobieranie rozkładów miasta w tle: ile plików z ilu */
    var postep by mutableStateOf<Baza.Postep?>(null); private set
    var sprawdzono by mutableStateOf(prefs.getLong("sprawdzono", 0)); private set
    var alerty by mutableStateOf<List<Alert>>(emptyList()); private set
    var alertyBrak by mutableStateOf(true); private set
    /** numer odświeżenia – zmiana przerysowuje widoki po pobraniu nowych danych */
    var wersja by mutableIntStateOf(0)
    /** przystanek wybrany w wyszukiwarce dla tablicy odjazdów */
    var wybranyDoOdjazdow by mutableStateOf<StopSel?>(null)
    val nav = Nawigacja(Sekcja.ROZKLADY); val aktualizator = Aktualizator(app, zakres)

    var motyw by Zapis("motyw", "auto"); var bezWariantow by ZapisB("bezWariantow"); var bezZajezdni by ZapisB("bezZajezdni"); var pojazdy by ZapisB("pojazdy"); var opoznieniaKolor by ZapisB("opoznieniaKolor")
    var podklad by Zapis("podklad", "mapa"); var przeszle by ZapisB("przeszle")
    var ulubione by Zapis("ulubione", "")

    inner class Zapis(private val k: String, d: String) { private var v by mutableStateOf(prefs.getString(k, d) ?: d); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: String) { v = x; prefs.edit().putString(k, x).apply() } }
    inner class ZapisB(private val k: String) { private var v by mutableStateOf(prefs.getBoolean(k, false)); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: Boolean) { v = x; prefs.edit().putBoolean(k, x).apply() } }

    // ulubione: „l|miasto|linia” i „p|miasto|przystanek|miasto Trójmiasta”
    fun lubi(k: String) = ulubione.split('\n').contains(k)
    fun przelacz(k: String) { val l = ulubione.split('\n').filter { it.isNotEmpty() }; ulubione = (if (k in l) l - k else l + k).joinToString("\n") }
    fun kluczLinii(id: String) = "l|$kod|$id"
    fun kluczPrzystanku(s: StopSel) = "p|$kod|${s.name}|${s.town ?: ""}"
    val lubianeLinie: List<Route> get() = miasto?.let { m -> ulubione.split('\n').filter { it.startsWith("l|${m.kod}|") }.mapNotNull { m.ix.byId[it.split('|')[2]] } }.orEmpty()
    val lubianePrzystanki: List<StopSel> get() = miasto?.let { m -> ulubione.split('\n').filter { it.startsWith("p|${m.kod}|") }.map { it.split('|') }.filter { it[2] in m.bo.stopNames }.map { StopSel(it[2], m.kod, town = it.getOrNull(3)?.ifEmpty { null }) } }.orEmpty()

    private var praca: Job? = null; private var ap: Job? = null
    init { kod?.let { wczytaj(it) } ?: run { nav.okno = Ekran.Miasta } }

    /** wybór miasta: aplikacja zaczyna się od listy linii nowego miasta */
    fun wybierz(k: String) { val to = k == kod && miasto != null; nav.odNowa(); if (to) return; kod = k; prefs.edit().putString("miasto", k).apply(); wczytaj(k) }

    fun wczytaj(k: String) {
        praca?.cancel(); brak = false; wczytuje = true; if (miasto?.kod != k) { miasto = null; alerty = emptyList(); alertyBrak = true }
        praca = zakres.launch {
            val m = withContext(Dispatchers.IO) { runCatching { (baza.local(areaOfCity(k)) ?: baza.first(areaOfCity(k)))?.let { Miasto(k, it) } }.getOrNull() }
            wczytuje = false; if (m == null) { brak = true; return@launch }
            miasto = m; utrudnienia(); odswiez(false)
            withContext(Dispatchers.IO) { val l = (listOf(areaOfCity(k)) + (prefs.getString("obszary", "") ?: "").split(',')).filter { it.isNotEmpty() }.distinct().take(3); prefs.edit().putString("obszary", l.joinToString(",")).apply(); baza.keepOnly(l.toSet()) }
        }
    }

    /** Pobiera nowsze rozkłady, jeśli są. true – dane są aktualne, false – brak połączenia. */
    suspend fun odswiez(pokaz: Boolean = true): Boolean {
        val k = kod ?: return false; val a = areaOfCity(k)
        val w = withContext(Dispatchers.IO) { runCatching { baza.sync(a) { p -> if (p.total > 0) zakres.launch { postep = p } } }.getOrDefault(Baza.Wynik.BRAK_SIECI) }
        zakres.launch { postep = null }
        if (w != Baza.Wynik.BRAK_SIECI) { sprawdzono = System.currentTimeMillis(); prefs.edit().putLong("sprawdzono", sprawdzono).apply() }
        if (w == Baza.Wynik.NOWE && kod == k) { val m = withContext(Dispatchers.IO) { runCatching { Miasto(k, baza.local(a)!!) }.getOrNull() }; if (m != null && kod == k) { miasto = m; wersja++ } }
        if (pokaz) utrudnienia(); return w != Baza.Wynik.BRAK_SIECI
    }

    fun utrudnienia() { val m = miasto ?: return; ap?.cancel(); ap = zakres.launch { while (true) { val l = withContext(Dispatchers.IO) { runCatching { m.alerts.load() }.getOrNull() }; if (l != null && miasto?.kod == m.kod) { alerty = l; alertyBrak = false }; delay(180000) } } }

    /** powrót do aplikacji: dane starsze niż godzina sprawdzane w tle */
    fun powrot() { if (miasto != null && System.currentTimeMillis() - sprawdzono > 3600000L) zakres.launch { odswiez() }; aktualizator.sprawdzCicho() }
}
