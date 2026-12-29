package io.github.plazel.zbiorkominfo

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
    val mapa: MapData? get() = mapaL.value; val mapaJest get() = mapaL.isInitialized()
    private val mapaL = lazy { z.file(MapData.path(obszar))?.let { b -> runCatching { MapData.read(b) { id -> ix.byId[id]?.let { inCity(it, kod) } == true } }.getOrNull() } }
    /** spisy liczone raz, poza wątkiem ekranu – inaczej pierwsze dotknięcie przystanku albo mapy czekałoby na nie */
    fun rozgrzej() = apply { bo.stopNames.size; bo.stopsNamed(""); srodek; zasieg; search.find("a") }
    val zasieg: List<org.maplibre.android.geometry.LatLng> by lazy { liczZasieg() }; val srodek: DoubleArray by lazy { liczSrodek() }
    fun poNumerze(n: String): Route? = ix.routes.firstOrNull { it.n == n && inCity(it, kod) } ?: ix.routes.firstOrNull { it.n == n }
}

/** [klucz] – nazwa w „Dostępnych komponentach” strony; bez klucza sekcja jest zawsze. [pasek] – na dolnym pasku telefonu (pozostałe w szufladzie) */
enum class Sekcja(val tytul: String, val ikona: String, val klucz: String? = null, val pasek: Boolean = true) { HOME("Home", "nav_home"), ROZKLADY("Rozkłady", "nav_tt"), MAPA("Mapa", "nav_map", "map"), ODJAZDY("Odjazdy", "nav_dep", "dep"), POLACZENIA("Połączenia", "nav_jp", "jp"), AKTUALNOSCI("Aktualności", "nav_news", "news", false) }

sealed interface Ekran {
    data class Linia(val id: String) : Ekran
    data class Rozklad(val id: String, val di: Int, val si: Int) : Ekran
    data class Przystanek(val st: StopSel) : Ekran
    /** kurs na mapie: przebieg pojazdu z listą przystanków */
    class Kurs(val run: Run?, val veh: Vehicle?) : Ekran
    data object Ustawienia : Ekran
    data object Miasta : Ekran
    data object Wiadomosci : Ekran
}

/** Przejścia: osobna historia dla każdej sekcji; wstecz z początku sekcji wraca do ekranu startowego ([start]). */
class Nawigacja(private val start: () -> Sekcja) {
    var sekcja by mutableStateOf(start()); private set
    private val st: Map<Sekcja, SnapshotStateList<Ekran>> = Sekcja.entries.associateWith { mutableStateListOf() }
    /** dla każdego ekranu na stosie: sekcja, z której do niego przyszliśmy (null – z tej samej) */
    private val skad: Map<Sekcja, ArrayList<Sekcja?>> = Sekcja.entries.associateWith { ArrayList() }
    /** sekcja otwarta w całości z innej („Pokaż na mapie”): dokąd wraca cofnięcie z jej początku */
    private val korzen = mutableStateMapOf<Sekcja, Sekcja>()
    /** okna nad sekcją: miasta, ustawienia */
    var okno by mutableStateOf<Ekran?>(null)
    /** kierunek ostatniego przejścia: 1 – głębiej, -1 – cofnięcie, 0 – inna sekcja */
    var ruch = 0; private set
    val stos: SnapshotStateList<Ekran> get() = st.getValue(sekcja)
    val ekran: Ekran? get() = stos.lastOrNull()
    /** kurs otwarty na mapie – także, gdy mapy akurat nie widać */
    val kurs: Ekran.Kurs? get() = st.getValue(Sekcja.MAPA).lastOrNull() as? Ekran.Kurs
    /** do otwartej sekcji przyszło się z treści innej: cofnięcie wraca tam od razu */
    val zTresci: Boolean get() = stos.isEmpty() && korzen[sekcja] != null
    val mozeWstecz: Boolean get() = okno != null || stos.isNotEmpty() || sekcja != start() || korzen[sekcja] != null
    private fun dodaj(e: Ekran, z: Sekcja?) { stos.add(e); skad.getValue(sekcja).add(z) }
    private fun czysc(s: Sekcja) { st.getValue(s).clear(); skad.getValue(s).clear(); korzen.remove(s) }
    fun idz(e: Ekran) { ruch = 1; okno = null; if (stos.lastOrNull() != e) dodaj(e, null) }
    fun zamien(e: Ekran) { ruch = 1; if (stos.isNotEmpty()) stos[stos.size - 1] = e else dodaj(e, null) }
    /** przejście z treści do innej sekcji: cofnięcie wraca tam, skąd się przyszło */
    fun idzW(s: Sekcja, e: Ekran?) { val z = sekcja.takeIf { it != s }; ruch = if (z == null) 1 else 0; okno = null; sekcja = s; if (e == null) { czysc(s); if (z != null) korzen[s] = z } else if (stos.lastOrNull() != e || z != null) dodaj(e, z) }
    /** dotknięcie sekcji na pasku: przejście, a w otwartej sekcji – powrót na jej początek */
    fun wybierz(s: Sekcja) { ruch = 0; okno = null; if (s == sekcja) czysc(s) else sekcja = s }
    fun wstecz(): Boolean { ruch = -1; if (okno != null) { okno = null; return true }
        if (stos.isNotEmpty()) { val s = sekcja; stos.removeAt(stos.size - 1); skad.getValue(s).let { it.removeAt(it.size - 1) }?.let { sekcja = it }; return true }
        korzen.remove(sekcja)?.let { sekcja = it; return true }; start().let { if (sekcja != it) { sekcja = it; return true } }; return false }
    fun odNowa() { ruch = 0; Sekcja.entries.forEach { czysc(it) }; okno = null; sekcja = start() }
}

class Stan(val app: Application, val baza: Baza = Baza(File(app.filesDir, "dane"), BuildConfig.DANE), val zakres: CoroutineScope = MainScope(), konta0: ((Stan) -> Konta)? = null) {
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
    /** czy ostatnio były aktualności tego miasta – pasek sekcji nie zmienia się w trakcie wczytywania */
    val byly: Boolean get() = prefs.getBoolean("aktualnosci_$kod", true)
    /** numer odświeżenia – zmiana przerysowuje widoki po pobraniu nowych danych */
    var wersja by mutableIntStateOf(0)
    /** przystanek wybrany w wyszukiwarce dla tablicy odjazdów */
    var wybranyDoOdjazdow by mutableStateOf<StopSel?>(null)
    /** miasta, na które użytkownik nie chciał się przełączyć */ var nieTo by mutableStateOf(emptySet<String>())
    val okolica = Okolica()
    val szuflada = Szuflada(); val aktualizator = Aktualizator(app, zakres)

    /** [klucz strony] – ustawienie wspólne z kontem */
    var motyw by Zapis("motyw", "auto", "ztm.theme"); var bezWariantow by ZapisB("bezWariantow", "ztm.hideVar"); var bezZajezdni by ZapisB("bezZajezdni", "ztm.hideDepot"); var pojazdy by ZapisB("pojazdy"); var opoznieniaKolor by ZapisB("opoznieniaKolor")
    var podklad by Zapis("podklad", "mapa"); var przeszle by ZapisB("przeszle")
    /** ekran po uruchomieniu; sekcja wyłączona przez administratora – Rozkłady */
    var start by Zapis("start", Sekcja.HOME.name)
    val poczatek: Sekcja get() = Sekcja.entries.firstOrNull { it.name == start && jest(it) } ?: Sekcja.ROZKLADY
    fun jest(x: Sekcja) = x.klucz == null || !konta.wylaczone(x.klucz)

    inner class Zapis(private val k: String, d: String, private val konto: String? = null) { private var v by mutableStateOf(prefs.getString(k, d) ?: d); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: String) { if (v == x) return; v = x; prefs.edit().putString(k, x).apply(); if (konto != null) konta.ustawiono(konto, if (konto == "ztm.theme") MOTYW.getValue(x) else x) } }
    inner class ZapisB(private val k: String, private val konto: String? = null) { private var v by mutableStateOf(prefs.getBoolean(k, false)); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: Boolean) { if (v == x) return; v = x; prefs.edit().putBoolean(k, x).apply(); if (konto != null) konta.ustawiono(konto, x) } }

    val konta: Konta = konta0?.invoke(this) ?: Konta(this)
    val nav = Nawigacja { poczatek }   // po ustawieniach i koncie: od nich zależy sekcja, od której się zaczyna
    /** ustawienia wspólne z kontem, w zapisie strony */
    fun ustawieniaKonta(): Map<String, Any> = mapOf("ztm.theme" to MOTYW.getValue(motyw), "ztm.hideVar" to bezWariantow, "ztm.hideDepot" to bezZajezdni)
    /** ustawienia z konta; [domyslne] – zmiana roli: czego rola nie ma zapisanego, wraca do domyślnych */
    fun zKonta(tak: (String) -> Boolean?, tekst: (String) -> String?, domyslne: Boolean) { (tekst("ztm.theme")?.let { t -> MOTYW.entries.firstOrNull { it.value == t }?.key } ?: "auto".takeIf { domyslne })?.let { motyw = it }; (tak("ztm.hideVar") ?: false.takeIf { domyslne })?.let { bezWariantow = it }; (tak("ztm.hideDepot") ?: false.takeIf { domyslne })?.let { bezZajezdni = it } }
    /** sekcje na pasku i w szufladzie; Aktualności – tylko, gdy przewoźnik jakieś podał */
    val sekcje: List<Sekcja> get() = Sekcja.entries.filter { jest(it) && (it != Sekcja.AKTUALNOSCI || (if (alertyBrak) byly else alerty.any { a -> a.info }) || nav.sekcja == it) }
    /** po zmianie roli albo uprawnień: otwarta sekcja mogła zostać wyłączona */
    fun sekcjeZmienione() { if (!jest(nav.sekcja)) nav.odNowa() }

    // ulubione rozkłady i przystanki: bez konta w telefonie, po zalogowaniu – na koncie, te same co na stronie
    private var bezKonta by mutableStateOf(prefs.getString("ulubione", null)?.let { t -> runCatching { com.google.gson.JsonParser.parseString(t).asJsonObject }.getOrNull() } ?: com.google.gson.JsonObject())
    val lokalne: com.google.gson.JsonObject get() = bezKonta
    private val dok get() = konta.dane ?: bezKonta
    private fun zapisz(z: com.google.gson.JsonObject) { if (konta.konto != null) konta.zmien(z) else { val n = bezKonta.deepCopy(); DaneKonta.zastosuj(n, z); bezKonta = n; prefs.edit().putString("ulubione", n.toString()).apply() } }
    fun lubi(u: Ulubiony) = DaneKonta.rozklady(dok, kod ?: "").any { it.id == u.id && it.di == u.di && it.si == u.si }
    fun lubi(p: StopSel) = DaneKonta.przystanki(dok, kod ?: "").any { it.n == p.name && it.town == p.town }
    fun przelacz(u: Ulubiony) { zapisz(DaneKonta.zmiana(kod ?: return, u, !lubi(u))) }
    fun przelacz(p: StopSel) { zapisz(DaneKonta.zmiana(kod ?: return, UlubionyP(p.name, town = p.town), !lubi(p))) }
    val lubianeRozklady: List<Pair<Ulubiony, Route>> get() = miasto?.let { m -> DaneKonta.rozklady(dok, m.kod).mapNotNull { u -> m.ix.byId[u.id]?.let { u to it } } }.orEmpty()
    val lubianePrzystanki: List<StopSel> get() = miasto?.let { m -> DaneKonta.przystanki(dok, m.kod).filter { it.n in m.bo.stopNames }.map { StopSel(it.n, m.kod, town = it.town) } }.orEmpty()

    private var praca: Job? = null; private var ap: Job? = null
    init { kod?.let { wczytaj(it) } ?: run { nav.okno = Ekran.Miasta } }

    /** wybór miasta: aplikacja zaczyna się od początku */
    fun wybierz(k: String) { val to = k == kod && miasto != null; nav.odNowa(); if (to) return; kod = k; prefs.edit().putString("miasto", k).apply(); wczytaj(k) }

    fun wczytaj(k: String) {
        praca?.cancel(); brak = false; wczytuje = true; if (miasto?.kod != k) { miasto = null; alerty = emptyList(); alertyBrak = true }
        praca = zakres.launch {
            val m = withContext(Dispatchers.IO) { runCatching { (baza.local(areaOfCity(k)) ?: baza.first(areaOfCity(k)))?.let { Miasto(k, it).rozgrzej() } }.getOrNull() }
            wczytuje = false; if (m == null) { brak = true; return@launch }
            miasto = m; utrudnienia(); zakres.launch(Dispatchers.Default) { m.mapa }; odswiez(false)
            withContext(Dispatchers.IO) { val l = (listOf(areaOfCity(k)) + (prefs.getString("obszary", "") ?: "").split(',')).filter { it.isNotEmpty() }.distinct().take(3); prefs.edit().putString("obszary", l.joinToString(",")).apply(); baza.keepOnly(l.toSet()) }
        }
    }

    /** Pobiera nowsze rozkłady, jeśli są. true – dane są aktualne, false – brak połączenia. */
    suspend fun odswiez(pokaz: Boolean = true): Boolean {
        val k = kod ?: return false; val a = areaOfCity(k)
        val w = withContext(Dispatchers.IO) { runCatching { baza.sync(a) { p -> if (p.total > 0) zakres.launch { postep = p } } }.getOrDefault(Baza.Wynik.BRAK_SIECI) }
        zakres.launch { postep = null }
        if (w != Baza.Wynik.BRAK_SIECI) { sprawdzono = System.currentTimeMillis(); prefs.edit().putLong("sprawdzono", sprawdzono).apply() }
        if (w == Baza.Wynik.NOWE && kod == k) { val m = withContext(Dispatchers.IO) { runCatching { Miasto(k, baza.local(a)!!).rozgrzej() }.getOrNull() }; if (m != null && kod == k) { miasto = m; wersja++ } }
        if (pokaz) utrudnienia(); return w != Baza.Wynik.BRAK_SIECI
    }

    fun utrudnienia() { val m = miasto ?: return; ap?.cancel(); ap = zakres.launch { while (true) { val l = withContext(Dispatchers.IO) { runCatching { m.alerts.load() }.getOrNull() }; if (l != null && miasto?.kod == m.kod) { alerty = l; alertyBrak = false; prefs.edit().putBoolean("aktualnosci_${m.kod}", l.any { it.info }).apply() }; delay(180000) } } }

    /** powrót do aplikacji: dane starsze niż godzina sprawdzane w tle */
    fun powrot() { if (miasto != null && System.currentTimeMillis() - sprawdzono > 3600000L) zakres.launch { odswiez() }; aktualizator.sprawdzCicho() }
    private companion object { val MOTYW = mapOf("auto" to "auto", "jasny" to "light", "ciemny" to "dark") }
}
