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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class Aplikacja : Application() {
    lateinit var stan: Stan
    override fun onCreate() { super.onCreate(); io.github.plazel.zbiorkominfo.core.Feeds.RELAY = BuildConfig.POSREDNIK; stan = Stan(this); Powiadomienia.kanaly(this)
        // wersja 1.0 odświeżała rozkłady w tle co 12 godzin – teraz nic nie działa, gdy aplikacja jest zamknięta
        if (stan.prefs.getInt("tlo", 0) < 1) { runCatching { androidx.work.WorkManager.getInstance(this).cancelUniqueWork("rozklady") }; stan.prefs.edit().putInt("tlo", 1).apply() } }
}
val Context.stan: Stan get() = stanTestow ?: (applicationContext as Aplikacja).stan
/** tylko testy: usługi i odbiorniki dostają ten stan (aplikacja w Robolectric jest zwykłą Application) */ var stanTestow: Stan? = null

/** zegar rozkładów – w testach ekranów ustawiany na wybraną godzinę */ var ZEGAR: () -> Clock = { Clock() }

/** Wszystko, co dotyczy wybranego miasta: dane i liczone z nich widoki. */
class Miasto(val kod: String, val z: Source, val clock: Clock = ZEGAR()) {
    val obszar = areaOfCity(kod); val ix: Index = z.index(obszar); val bo = Boards(ix, z, clock, kod); val tt get() = bo.tt; val views = Views(bo.tt); val feeds = Feeds(z, clock); val live = Live(bo, feeds) { przebiegi(it) }
    val pal = Palette(ix); val search = Search(bo); val planner by lazy { Planner(bo, z) }; val laczenia by lazy { Laczenia(ix, kod) }; val laczenie by lazy { Laczenie(bo.tt, z) }; val sekcje = Sections.of(ix, kod); /** kolejność znaków linii przy krańcu */ val kolejnosc by lazy { Sections.kolejnosc(ix, kod) }; val alerts = Alerts(feeds, kod)
    /** objazdy i odwołane kursy odczytane z komunikatów (BETA) */ val objazdy by lazy { Objazdy(z, bo) }; /** zbiór komunikatów miasta */ val komunikatyOd = if (kod in TRI_CITIES) "tri" else kod
    private val punktyMapy by lazy { z.file(MapData.path(obszar))?.let { b -> runCatching { MapData.punkty(b) { id -> ix.byId[id]?.let { inCity(it, kod) } == true } }.getOrNull() } }
    fun rysunekObjazdu(r: Route, l: Line, o: Objazd): RysunekObjazdu? { val g = mapa ?: return null; return RysunekObjazdu.z(g, punktyMapy ?: return null, ix, r, l, o) }
    /** przebiegi linii na mapie – tylko linie tego miasta */
    val mapa: MapData? get() = mapaL ?: synchronized(this) { mapaL ?: z.file(MapData.path(obszar))?.let { b -> runCatching { MapData.read(b) { id -> ix.byId[id]?.let { inCity(it, kod) } == true } }.getOrNull() }.also { mapaL = it } }; val mapaJest get() = mapaL != null
    @Volatile private var mapaL: MapData? = null
    /** schematy sieci miasta */ val spisSchematow: SpisSchematow? get() = spisS ?: z.file("schemat/spis.json")?.let { b -> runCatching { SpisSchematow(com.google.gson.JsonParser.parseString(String(b)).asJsonObject) }.getOrNull() }.also { spisS = it }; @Volatile private var spisS: SpisSchematow? = null; val schematy = java.util.concurrent.ConcurrentHashMap<String, Schemat>()
    fun schemat(klucz: String, zestaw: String): Schemat? = schematy[klucz] ?: synchronized(schematy) { schematy[klucz] ?: z.file("schemat/$klucz.json")?.let { b -> runCatching { Schemat(com.google.gson.JsonParser.parseString(String(b)).asJsonObject, klucz, zestaw) }.getOrNull() }?.also { schematy[klucz] = it } }
    /** linia z przebiegami wariantów */ fun przebiegi(id: String) = mapa?.lines?.get(id)
    /** spisy liczone raz, poza wątkiem ekranu – inaczej pierwsze dotknięcie przystanku albo mapy czekałoby na nie */
    fun rozgrzej() = apply { bo.stopNames.size; bo.stopsNamed(""); srodek; zasieg; search.find("a") }
    val zasieg: List<org.maplibre.android.geometry.LatLng> by lazy { liczZasieg() }; val srodek: DoubleArray by lazy { liczSrodek() }
    fun poNumerze(n: String): Route? = ix.routes.firstOrNull { it.n == n && inCity(it, kod) } ?: ix.routes.firstOrNull { it.n == n }
}

/** [klucz] – nazwa w „Dostępnych komponentach” strony; bez klucza sekcja jest zawsze. [pasek] – na dolnym pasku telefonu (pozostałe w oknie „Więcej”) */
/** mKomputer wyłączony w aplikacji i na stronie (decyzja użytkownika 1.01.2027), kod zostaje. Przywrócenie: true tutaj, MK_ON=true w index.html i RECORD_AUDIO w AndroidManifest.xml. (var – testy włączają go na czas próby) */
var MKOMPUTER_JEST = false
/** wiadomości od administratora wyłączone w aplikacji i na stronie (decyzja użytkownika 1.01.2027), kod zostaje. Przywrócenie: true tutaj i MSG_ON=true w index.html. (var – jak wyżej) */
var WIADOMOSCI_SA = false

enum class Sekcja(val tytul: String, val ikona: String, val klucz: String? = null, val pasek: Boolean = true, /** tylko z „Dla nerdów” */ val nerd: Boolean = false) { HOME("Home", "nav_home"), ROZKLADY("Rozkłady", "nav_tt"), MAPA("Mapa", "nav_map", "map"), ODJAZDY("Odjazdy", "nav_dep", "dep"), POLACZENIA("Połączenia", "nav_jp", "jp"), MSIP("mSIP", "nav_guide", "guide", false), /** komputer pokładowy – kierowca i administrator */ MKOMPUTER("mKomputer", "nav_mk", "mk", false), AKTUALNOSCI("Aktualności", "nav_news", "news", false), TAKTY("Takty", "nav_takt", "takt", false, true), TABLICA("Tablica Kierunkowa", "nav_dbd", "dbd", false, true) }

sealed interface Ekran {
    data class Linia(val id: String) : Ekran
    data class Rozklad(val id: String, val di: Int, val si: Int) : Ekran
    data class Przystanek(val st: StopSel) : Ekran
    /** rozkład brygad linii */ data class Brygady(val id: String) : Ekran
    /** kilka linii razem: wspólne przystanki i wspólny rozkład */ data class Lacznie(val ids: List<String>) : Ekran
    data class RozkladLacznie(val ids: List<String>, val ki: Int, val i: Int) : Ekran
    /** dodawanie i usuwanie własnych łączeń */ data object OpcjeLaczen : Ekran
    /** kurs na mapie: przebieg pojazdu z listą przystanków */
    class Kurs(val run: Run?, val veh: Vehicle?, /** odjazd, z którego kurs otwarto (przypomnienie) */ val b: Board? = null, val town: String? = null, /** dzień i brygada kursu z rozkładu brygad */ val dzien: Int? = null, val brygada: String? = null) : Ekran
    /** ustawienia: lista działów albo wybrany dział */ data class Ustawienia(val dzial: Dzial? = null) : Ekran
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
    /** sekcja wybrana na pasku – ekrany przesuwają się w bok, w stronę wybranego przycisku */
    var zPaska = false; private set
    val stos: SnapshotStateList<Ekran> get() = st.getValue(sekcja)
    val ekran: Ekran? get() = stos.lastOrNull()
    /** kurs otwarty na mapie – także, gdy mapy akurat nie widać */
    val kurs: Ekran.Kurs? get() = st.getValue(Sekcja.MAPA).lastOrNull() as? Ekran.Kurs
    /** do otwartej sekcji przyszło się z treści innej: cofnięcie wraca tam od razu */
    val zTresci: Boolean get() = stos.isEmpty() && korzen[sekcja] != null
    val mozeWstecz: Boolean get() = okno != null || stos.isNotEmpty() || sekcja != start() || korzen[sekcja] != null
    private fun dodaj(e: Ekran, z: Sekcja?) { stos.add(e); skad.getValue(sekcja).add(z) }
    private fun czysc(s: Sekcja) { st.getValue(s).clear(); skad.getValue(s).clear(); korzen.remove(s) }
    fun idz(e: Ekran) { ruch = 1; zPaska = false; okno = null; if (stos.lastOrNull() != e) dodaj(e, null) }
    fun zamien(e: Ekran) { ruch = 1; zPaska = false; if (stos.isNotEmpty()) stos[stos.size - 1] = e else dodaj(e, null) }
    /** przejście z treści do innej sekcji: cofnięcie wraca tam, skąd się przyszło */
    fun idzW(s: Sekcja, e: Ekran?) { val z = sekcja.takeIf { it != s }; ruch = if (z == null) 1 else 0; zPaska = false; okno = null; sekcja = s; if (e == null) { czysc(s); if (z != null) korzen[s] = z } else if (stos.lastOrNull() != e || z != null) dodaj(e, z) }
    /** dotknięcie sekcji na pasku: przejście, a w otwartej sekcji – powrót na jej początek */
    fun wybierz(s: Sekcja) { ruch = 0; zPaska = okno == null; okno = null; if (s == sekcja) czysc(s) else sekcja = s }
    fun wstecz(): Boolean { ruch = -1; zPaska = false; if (okno != null) { okno = (okno as? Ekran.Ustawienia)?.dzial?.let { Ekran.Ustawienia(it.rodzic) }; return true }
        if (stos.isNotEmpty()) { val s = sekcja; stos.removeAt(stos.size - 1); skad.getValue(s).let { it.removeAt(it.size - 1) }?.let { sekcja = it }; return true }
        korzen.remove(sekcja)?.let { sekcja = it; return true }; start().let { if (sekcja != it) { sekcja = it; return true } }; return false }
    fun ustawienia(d: Dzial? = null, glebiej: Boolean = true) { ruch = if (glebiej) 1 else 0; zPaska = false; okno = Ekran.Ustawienia(d) }
    fun odNowa() { ruch = 0; zPaska = false; Sekcja.entries.forEach { czysc(it) }; okno = null; sekcja = start() }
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
    var alerty by mutableStateOf<List<Alert>>(emptyList()); internal set
    var alertyBrak by mutableStateOf(true); private set
    /** numer odświeżenia – zmiana przerysowuje widoki po pobraniu nowych danych */
    var wersja by mutableIntStateOf(0)
    /** przystanek wybrany w wyszukiwarce dla tablicy odjazdów */
    var wybranyDoOdjazdow by mutableStateOf<StopSel?>(null); /** … i dla mSIP (null – najbliższy) */ var msipPrzystanek by mutableStateOf<StopSel?>(null)
    /** telefon w innym mieście niż wybrane: pytać, zmieniać zawsze albo nic nie robić */ var miastoAuto by Zapis("miastoAuto", InneMiasto.PYTAJ); val inneMiasto = InneMiasto(this)
    /** otwarte okno „Przypomnij o odjeździe”: odjazd i miejscowość przystanku */ var przypomnij by mutableStateOf<Pair<Board, String?>?>(null)
    /** kurs pokazany w podglądzie, dopóki trwa przytrzymanie odjazdu */ var podglad by mutableStateOf<Podgladany?>(null)
    val okolica = Okolica(); /** otwarty panel „Więcej” */ var wiecej by mutableStateOf(false)
    val szukanie = Szukanie(); val ostatnie = Ostatnie(prefs); val aktualizator = Aktualizator(app, zakres) { jazda.k == null }

    /** [klucz strony] – ustawienie wspólne z kontem */
    var motyw by Zapis("motyw", "auto", "ztm.theme"); 
    private var jezykZ by Zapis("jezyk", ""); private var jezykT by mutableStateOf(Slowa.telefonu(app.resources.configuration.locales))
    /** język tekstów – te same co na stronie */ val jezyk: String get() = jezykZ.takeIf { it in Jezyk.NAZWY } ?: jezykT
    /** wybór w ustawieniach: język albo [TELEFONU]. Dopóki nic nie wybrano, jest język telefonu (chyba że konto ma zapisany inny); wybrany język telefonu dotyczy tylko tego urządzenia – konto i strona go nie znają. */
    var wyborJezyka: String get() = jezykZ.takeIf { it in Jezyk.NAZWY } ?: TELEFONU; set(x) { if (x != TELEFONU && x !in Jezyk.NAZWY) return; val p = jezyk; jezykZ = x; if (x != TELEFONU) konta.ustawiono("ztm.lang", x); nowyJezyk(p) }
    /** język telefonu zmieniony w trakcie działania aplikacji */ fun jezykTelefonu(l: android.os.LocaleList) { val p = jezyk; jezykT = Slowa.telefonu(l); nowyJezyk(p) }
    private fun nowyJezyk(byl: String) { if (jezyk == byl) return; Slowa.wczytaj(app, jezyk); Powiadomienia.kanaly(app) }
    init { Slowa.wczytaj(app, jezyk) }
    var bezWariantow by ZapisB("bezWariantow", "ztm.hideVar"); var bezZajezdni by ZapisB("bezZajezdni", "ztm.hideDepot"); /** objazdy z komunikatów (BETA) */ var objazdy by ZapisB("objazdy"); var pojazdy by ZapisB("pojazdy"); var opoznieniaKolor by ZapisB("opoznieniaKolor"); /** „+3” obok numeru linii opóźnionego pojazdu na mapie */ var opoznieniaMin by ZapisB("opoznieniaMin"); /** zapamiętany wybór, także przy wyłączonym „Dla nerdów” */ var brygadyZ by ZapisB("brygady")
    /** numer brygady obok numeru linii na mapie – tylko przy „Dla nerdów” */ var brygady: Boolean get() = nerdy && konta.konto != null && brygadyZ; set(x) { brygadyZ = x }
    /** Takty i Tablica Kierunkowa – jak na stronie tylko po zalogowaniu (wybór zostaje do następnego logowania) */ var nerdy by ZapisB("nerdy", "ztm.tools"); var tablicaAuto by ZapisB("tablicaAuto")
    var podklad by Zapis("podklad", "mapa"); /** „Scalaj kierunki”: na schemacie linie jednego koloru wspólnym pasem, na mapie oba kierunki zaznaczonej linii razem (na stronie ztm.mapMgDir – też tylko na urządzeniu) */ var scalaj by ZapisB("scalaj"); var przeszle by ZapisB("przeszle"); /** Odjazdy: osobna tablica dla słupków każdego kierunku (na stronie „Dwie tablice obok siebie”) */ var kierunki by ZapisB("kierunki", d = true)
    // mSIP – te same ustawienia co na stronie, wspólne z kontem
    var msipGlos by Zapis("msipGlos", "f", "ztm.gdVoice"); var msipGong by Zapis("msipGong", "poz", "ztm.gdGong"); var msipZrodlo by Zapis("msipZrodlo", "veh", "ztm.gdSrc"); var msipAuto by ZapisB("msipAuto", "ztm.gdAuto"); var msipLinie by ZapisB("msipLinie", "ztm.gdChips", true); var msipDodatkowe by ZapisB("msipDodatkowe", "ztm.gdExtra", true)
    /** miejsce na trasie z położenia telefonu, a nie pojazdu */ var msipTelefon: Boolean get() = msipZrodlo == "phone"; set(x) { msipZrodlo = if (x) "phone" else "veh" }
    // powiadomienia
    var powJazda by ZapisB("powJazda", d = true); var powUtrudnienia by ZapisB("powUtrudnienia"); private var przedZ by Zapis("przedMin", "5"); /** ile minut przed odjazdem przypominać */ var przedMin: Int get() = przedZ.toIntOrNull() ?: 5; set(x) { przedZ = x.toString() }
    /** „Widok domyślny” – sekcja po uruchomieniu; wyłączona przez administratora – Rozkłady; kierowca zaczyna od mKomputera */
    var start by Zapis("start", Sekcja.HOME.name)
    val poczatek: Sekcja get() { if (kierowca && jest(Sekcja.MKOMPUTER)) return Sekcja.MKOMPUTER; val u = uklad.tylko(::jest); return (u.pasek + u.wiecej).let { w -> w.firstOrNull { it.name == start } ?: w.firstOrNull() } ?: Sekcja.ROZKLADY }
    private var ukladZ by Zapis("pasek", ""); /** które sekcje są na dolnym pasku, w oknie „Więcej” i ukryte (tylko w tym telefonie – pasek strony jest inny) */ val uklad: UkladPaska get() = UkladPaska.z(ukladZ, kierowca)
    fun ustawUklad(u: UkladPaska) { ukladZ = if (u.zapis() == UkladPaska.domyslny(kierowca).zapis()) "" else u.zapis() }
    /** zalogowany kierowca: mKomputer zamiast mSIP, bez Odjazdów i Połączeń – jak na stronie */ val kierowca: Boolean get() = MKOMPUTER_JEST && konta.konto != null && konta.rola == Rola.KIEROWCA
    /** miasto przypisane kierowcy bez prawa zmiany miasta */ val miastoStale: String? get() = if (kierowca) MkUstawienia(konta.konto?.mk).let { u -> u.cityId?.takeIf { !u.city && it in Cities.names } } else null
    fun jest(x: Sekcja) = (x != Sekcja.MKOMPUTER || MKOMPUTER_JEST && konta.konto != null) && !(kierowca && (x == Sekcja.MSIP || x == Sekcja.ODJAZDY || x == Sekcja.POLACZENIA)) && (!x.nerd || nerdy && konta.konto != null) && (x.klucz == null || !konta.wylaczone(x.klucz))

    inner class Zapis(private val k: String, d: String, private val konto: String? = null) { private var v by mutableStateOf(prefs.getString(k, d) ?: d); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: String) { if (v == x) return; v = x; prefs.edit().putString(k, x).apply(); if (konto != null) konta.ustawiono(konto, if (konto == "ztm.theme") MOTYW.getValue(x) else x) } }
    inner class ZapisB(private val k: String, private val konto: String? = null, d: Boolean = false) { private var v by mutableStateOf(prefs.getBoolean(k, d)); operator fun getValue(t: Any?, p: Any?) = v; operator fun setValue(t: Any?, p: Any?, x: Boolean) { if (v == x) return; v = x; prefs.edit().putBoolean(k, x).apply(); if (konto != null) konta.ustawiono(konto, x) } }

    val konta: Konta = konta0?.invoke(this) ?: Konta(this)
    /** trwająca jazda (mSIP) */ val jazda = Prowadzenie(this); /** kurs prowadzony przez kierowcę */ val komputer = Komputer(this); val przypomnienia = Przypomnienia(this)
    val nav = Nawigacja { poczatek }   // po ustawieniach i koncie: od nich zależy sekcja, od której się zaczyna
    /** ustawienia wspólne z kontem, w zapisie strony */
    fun ustawieniaKonta(): Map<String, Any> = mapOf("ztm.theme" to MOTYW.getValue(motyw), "ztm.hideVar" to bezWariantow, "ztm.hideDepot" to bezZajezdni, "ztm.tools" to nerdy, "ztm.gdVoice" to msipGlos, "ztm.gdGong" to msipGong, "ztm.gdSrc" to msipZrodlo, "ztm.gdAuto" to msipAuto, "ztm.gdChips" to msipLinie, "ztm.gdExtra" to msipDodatkowe) + (if (jezykZ in Jezyk.NAZWY) mapOf("ztm.lang" to jezykZ) else emptyMap()) + if (jest(Sekcja.MKOMPUTER)) komputer.naKonto() else emptyMap()
    /** ustawienia z konta; [domyslne] – zmiana roli: czego rola nie ma zapisanego, wraca do domyślnych */
    fun zKonta(tak: (String) -> Boolean?, tekst: (String) -> String?, domyslne: Boolean, obiekt: (String) -> com.google.gson.JsonObject? = { null }) { komputer.zKonta(tak("ztm.mkVoice"), obiekt("ztm.mkLook"), domyslne); (tekst("ztm.theme")?.let { t -> MOTYW.entries.firstOrNull { it.value == t }?.key } ?: "auto".takeIf { domyslne })?.let { motyw = it }; tekst("ztm.lang")?.let { if (jezykZ != TELEFONU) wyborJezyka = it }; (tak("ztm.hideVar") ?: false.takeIf { domyslne })?.let { bezWariantow = it }; (tak("ztm.hideDepot") ?: false.takeIf { domyslne })?.let { bezZajezdni = it }; (tak("ztm.tools") ?: false.takeIf { domyslne })?.let { nerdy = it; sekcjeZmienione() }
        (tekst("ztm.gdVoice")?.takeIf { it == "m" || it == "f" } ?: "f".takeIf { domyslne })?.let { msipGlos = it }; (tekst("ztm.gdGong")?.takeIf { it == "off" || it == "word" || it in Glos.GONGI } ?: "poz".takeIf { domyslne })?.let { msipGong = it }; (tekst("ztm.gdSrc")?.takeIf { it == "veh" || it == "phone" } ?: "veh".takeIf { domyslne })?.let { msipZrodlo = it }
        (tak("ztm.gdAuto") ?: false.takeIf { domyslne })?.let { msipAuto = it }; (tak("ztm.gdChips") ?: true.takeIf { domyslne })?.let { msipLinie = it }; (tak("ztm.gdExtra") ?: true.takeIf { domyslne })?.let { msipDodatkowe = it } }
    /** sekcje na pasku i w oknie „Więcej” */
    val sekcje: List<Sekcja> get() = Sekcja.entries.filter { jest(it) }
    /** po zmianie roli albo uprawnień: otwarta sekcja mogła zostać wyłączona */
    fun sekcjeZmienione() { if (!jest(Sekcja.MKOMPUTER)) komputer.koniec(); miastoStale?.let { if (it != kod) wybierz(it) }; if (!jest(nav.sekcja)) nav.odNowa() }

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

    /** własne łączenia linii – na koncie te same co na stronie */ val laczenia: List<Laczenia.Wlasne> get() = DaneKonta.laczenia((konta.konto?.let { DaneKonta.ustawienia(dok, it, konta.rola) } ?: dok["st"]?.takeIf { it.isJsonObject && konta.konto == null }?.asJsonObject)?.get("ztm.custom")?.takeIf { it.isJsonArray }?.asJsonArray)
    fun laczenie(w: Laczenia.Wlasne, jest: Boolean) { zapisz(DaneKonta.zmiana(konta.konto, konta.rola, w, jest)) }

    /** identyfikatory ulubionych linii miasta – także, gdy rozkłady nie są wczytane (praca w tle) */ fun ulubioneLinie(m: String): Set<String> = DaneKonta.rozklady(dok, m).map { it.id }.toSet()

    private var praca: Job? = null; private var ap: Job? = null
    init { kod?.let { wczytaj(it) } ?: run { nav.okno = Ekran.Miasta } }

    /** wybór miasta: aplikacja zaczyna się od początku */
    fun wybierz(k: String) { if (miastoStale.let { it != null && it != k }) return; val to = k == kod && miasto != null; nav.odNowa(); if (to) return; jazda.koniec(); komputer.koniec(); msipPrzystanek = null; kod = k; prefs.edit().putString("miasto", k).apply(); wczytaj(k) }

    fun wczytaj(k: String) {
        praca?.cancel(); brak = false; wczytuje = true; if (miasto?.kod != k) { miasto = null; alerty = emptyList(); alertyBrak = true }
        praca = zakres.launch {
            val m = withContext(Dispatchers.IO) { runCatching { (baza.local(areaOfCity(k)) ?: baza.first(areaOfCity(k)))?.let { Miasto(k, it).rozgrzej() } }.getOrNull() }
            wczytuje = false; if (m == null) { brak = true; return@launch }
            if (wPamieci.isEmpty()) wPamieci = setOf(areaOfCity(k))   // pierwsze wybrane miasto; pozostałe – w ustawieniach
            miasto = m; Slowa.nazwy = m.bo.stopNames; utrudnienia(); zakres.launch(Dispatchers.Default) { m.mapa }; withContext(Dispatchers.IO) { baza.keepOnly(wPamieci + areaOfCity(k)) }; odswiez(false, reczne = false)
        }
    }

    /** Pobiera nowsze rozkłady, jeśli są. true – dane są aktualne, false – brak połączenia. */
    suspend fun odswiez(pokaz: Boolean = true, reczne: Boolean = true): Boolean {
        val k = kod ?: return false; val a = areaOfCity(k); czekaNaWifi = !reczne && tylkoWifi && platnaSiec(); if (czekaNaWifi) { if (pokaz) utrudnienia(); return false }
        val sp = withContext(Dispatchers.IO) { runCatching { baza.nowySpis() }.getOrNull() }; val w = pobierz(a, sp)
        zakres.launch { (wPamieci - a).forEach { pobierz(it, sp) } }
        if (w != Baza.Wynik.BRAK_SIECI) { sprawdzono = System.currentTimeMillis(); prefs.edit().putLong("sprawdzono", sprawdzono).apply() }
        if (w == Baza.Wynik.NOWE && kod == k) { val m = withContext(Dispatchers.IO) { runCatching { Miasto(k, baza.local(a)!!).rozgrzej() }.getOrNull() }; if (m != null && kod == k) { miasto = m; Slowa.nazwy = m.bo.stopNames; wersja++ } }
        if (pokaz) utrudnienia(); return w != Baza.Wynik.BRAK_SIECI
    }

    // rozkłady zapisane w telefonie: całe obszary wybrane w ustawieniach; pozostałe miasta – tylko to, co właśnie jest oglądane
    private var wPamieciS by mutableStateOf((prefs.getString("zapisane", null) ?: prefs.getString("obszary", "")!!).split(',').filter { it.isNotEmpty() }.toSet())
    var wPamieci: Set<String> get() = wPamieciS; private set(x) { wPamieciS = x; prefs.edit().putString("zapisane", x.joinToString(",")).apply() }
    var tylkoWifi by ZapisB("tylkoWifi"); /** nowsze rozkłady nie zostały sprawdzone, bo jest tylko sieć komórkowa */ var czekaNaWifi by mutableStateOf(false); private set
    /** obszar właśnie pobierany */ var pobierany by mutableStateOf<String?>(null); private set
    /** zmienia się po każdym pobraniu i usunięciu – wielkości na ekranie liczone od nowa */ var pamiecNr by mutableIntStateOf(0); private set
    private fun platnaSiec() = app.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    private val poKolei = kotlinx.coroutines.sync.Mutex()
    private suspend fun pobierz(a: String, sp: Baza.Spis? = null): Baza.Wynik = poKolei.withLock { val caly = a in wPamieci; if (!caly && a != kod?.let(::areaOfCity)) return@withLock Baza.Wynik.TE_SAME; pobierany = a
        val w = withContext(Dispatchers.IO) { runCatching { if (baza.first(a) == null) Baza.Wynik.BRAK_SIECI else baza.sync(a, caly, sp) { p -> if (p.total > 0) zakres.launch { if (pobierany == a) postep = p } } }.getOrDefault(Baza.Wynik.BRAK_SIECI) }; pobierany = null; zakres.launch { if (pobierany == null) postep = null }; pamiecNr++; w }
    /** wybór miast w ustawieniach: pobranie od razu albo usunięcie z telefonu (oglądane miasto zostaje, dopóki jest otwarte) */
    fun wPamieci(a: String, tak: Boolean) { wPamieci = if (tak) wPamieci + a else wPamieci - a; zakres.launch { if (tak) pobierz(a) else { withContext(Dispatchers.IO) { baza.keepOnly(wPamieci + listOfNotNull(kod?.let(::areaOfCity))) }; pamiecNr++ } } }

    /** aplikacja na ekranie – poza nim nic nie jest odświeżane */
    val widac = kotlinx.coroutines.flow.MutableStateFlow(true)
    fun utrudnienia() { val m = miasto ?: return; ap?.cancel(); ap = zakres.launch { while (true) { widac.first { it }; val l = withContext(Dispatchers.IO) { runCatching { m.alerts.load() }.getOrNull() }; if (l != null && miasto?.kod == m.kod) { alerty = l; alertyBrak = false}; delay(180000) } } }

    /** powrót do aplikacji: dane starsze niż godzina sprawdzane w tle */
    fun powrot() { if (miasto != null && System.currentTimeMillis() - sprawdzono > 3600000L) zakres.launch { odswiez(reczne = false) }; aktualizator.sprawdzSamo(); inneMiasto.sprawdz(); if (!KomputerWTle.dziala) KomputerWTle.sprawdz(this) }
    private companion object { val MOTYW = mapOf("auto" to "auto", "jasny" to "light", "ciemny" to "dark") }
}
