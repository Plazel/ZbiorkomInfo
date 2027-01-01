package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.LocalDate
import java.util.PriorityQueue

// mKomputer – komputer pokładowy dla kierowcy. Zasady jak na stronie (funkcje mk* w index.html).

/** true – administrator znów ustawia mKomputer i uprawnienia kierowców w Zarządzaniu; false (jak MK_ADM na stronie, decyzja użytkownika 1.01.2027) – kierowca zmienia wszystko sam. */
var MK_ADM = false

/** Ustawienia mKomputera: nadane kierowcom przez administratora (pole mk konta) i [wlasne] kierowcy. */
class MkUstawienia(val o: JsonObject?, wlasne: JsonObject? = null) {
    private fun b(x: JsonObject?, k: String) = x?.get(k)?.takeIf { it.isJsonPrimitive }?.asString != "false"
    private val p = o?.takeIf { MK_ADM }?.get("perm")?.takeIf { it.isJsonObject }?.asJsonObject
    /** własne ustawienia zapowiedzi */ val ann = b(p, "ann"); /** komunikaty specjalne */ val spec = b(p, "spec"); val mic = b(p, "mic"); /** kursy bez brygady */ val free = b(p, "free"); /** wyłączanie zapowiedzi */ val voice = b(p, "voice")
    /** zmiana miasta; bez niej – miasto przypisane */ val city = b(p, "city"); val cityId = p?.s("cityId")
    private val w = wlasne?.takeIf { !MK_ADM }; private fun w(k: String) = w?.get(k)?.takeIf { it.isJsonObject }?.asJsonObject?.s("v")
    val l2 = w("l2") ?: o?.s("l2"); val en = w("en")?.let { it == "true" } ?: (o?.get("en")?.takeIf { it.isJsonPrimitive }?.asBoolean == true)
    /** wartość administratora: voice, lang, gong */ fun od(k: String) = o?.s(k)?.takeIf { it.isNotEmpty() }
    /** komunikaty specjalne: własne administratora albo wbudowane; każdy w językach [JEZYKI] */
    val komunikaty: List<List<String>> = o?.arr("msgs")?.mapNotNull { x -> x.takeIf { it.isJsonArray }?.asJsonArray?.map { it.takeIf { q -> q.isJsonPrimitive }?.asString.orEmpty() } }?.takeIf { it.isNotEmpty() } ?: KOMUNIKATY
    /** trasy zmienione przez administratora */
    val trasy: List<ZmianaAdm> = o?.takeIf { MK_ADM }?.arr("awr")?.mapNotNull { x -> val q = x.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null; if (q["on"]?.takeIf { it.isJsonPrimitive }?.asString == "false" || q["ps"]?.isJsonArray != true) null else ZmianaAdm(q.s("c") ?: "", q.s("r") ?: "", q.arr("ps").map { it.asString }) }.orEmpty()

    /** własny wybór kierowcy obowiązuje, dopóki administrator nie zmieni swojego ustawienia; [wlasne]: {k: {v, base}} */
    fun wybor(k: String, wlasne: JsonObject?, domyslne: String): String { val a = od(k); if (ann) wlasne?.get(k)?.takeIf { it.isJsonObject }?.asJsonObject?.let { if (!MK_ADM || it.s("base") == a) it.s("v")?.let { v -> return v } }; return a ?: domyslne }

    companion object { val JEZYKI = listOf("pl", "en", "de", "sk", "cs", "nl", "no")
        val KOMUNIKATY: List<List<String>> by lazy { JsonParser.parseString(MkUstawienia::class.java.getResourceAsStream("/komunikaty.json")!!.use { String(it.readBytes(), Charsets.UTF_8) }).asJsonArray.map { x -> x.asJsonArray.map { it.asString } } }
        val OBJAZD get() = KOMUNIKATY[2]
        fun kraniec(e: String) = listOf("Uwaga, zmiana trasy. Pojazd kończy kurs na przystanku $e.", "Attention, route change. This vehicle terminates at $e.", "Achtung, Umleitung. Dieses Fahrzeug endet an der Haltestelle $e.", "Pozor, zmena trasy. Vozidlo končí na zastávke $e.", "Pozor, změna trasy. Vůz končí na zastávce $e.", "Let op, routewijziging. Dit voertuig eindigt bij halte $e.", "Obs, endret kjørerute. Denne vognen avslutter ved $e.") } }
class ZmianaAdm(val miasto: String, val linia: String, val ps: List<String>)

/** Rozkład brygad jednego dnia (data/bg/<przewoźnik>_<n>.json). Kurs brygady: linia, odjazd, skąd, przyjazd, dokąd. */
class PlanBrygad(o: JsonObject, private val src: String) {
    class KursB(val linia: String, val od: Int, val z: String, val przyj: Int, val dokad: String)
    class Brygada(val nazwa: String, val kursy: List<KursB>) { val od get() = kursy.minOf { it.od }; val do_ get() = kursy.maxOf { it.przyj } }
    val brygady: List<Brygada>
    init { val s = o.arr("S").map { it.asString.replace(SLUPEK, "") }; val l = o.arr("L").map { it.asString }
        brygady = o.arr("B").map { x -> val b = x.asJsonArray; val k = b[2].asJsonArray.map { t -> val q = t.asJsonArray; KursB(l[q[0].asInt], q[1].asInt, s[q[2].asInt], q[3].asInt, s[q[4].asInt]) }; Brygada(etykieta(b[0].asString, k), k) } }
    private fun etykieta(b: String, k: List<KursB>): String { if (src != "ztm") return b; val c = LinkedHashMap<String, Int>(); k.forEach { c.merge(it.linia, 1, Int::plus) }; return c.entries.maxByOrNull { it.value }!!.key + "/" + (NR.find(b)?.groupValues?.get(1) ?: b) }
    /** brygady, które mają choć jeden kurs tej linii */ fun linii(n: String) = brygady.filter { b -> b.kursy.any { it.linia == n } }.sortedWith(compareBy(Natural) { it.nazwa })
    /** brygada wpisana jako „linia/brygada” */
    fun szukaj(n: String, br: String): Brygada? { val chce = nb(br); return linii(n).firstOrNull { b -> val m = LAB.find(b.nazwa); if (m != null) nb(m.groupValues[2]) == chce && nb(m.groupValues[1]) == nb(n) else nb(b.nazwa) == chce } }
    companion object { private val SLUPEK = Regex("\\s+\\d{2}$"); private val NR = Regex("-(\\d+)$"); private val LAB = Regex("([A-Za-z0-9]+)[^0-9]+([A-Za-z0-9]+)$"); private val ZERA = Regex("^0+(?=\\w)"); private fun nb(x: String) = x.uppercase().replace(ZERA, "")
        val ZRODLA = mapOf("ZTM Gdańsk" to "ztm", "ZTM Warszawa" to "waw", "ZTM Poznań" to "poz", "ZTP Kraków" to "krk", "ZDMiKP Bydgoszcz" to "byd")
        /** plan dnia: najpierw spis dat, potem plik; null – przewoźnik nie podaje brygad tego dnia */
        fun wczytaj(src: String, d: LocalDate, czytaj: (String) -> ByteArray?): PlanBrygad? { val i = czytaj("bg/$src.json")?.json()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null; val k = i["dates"]?.asJsonObject?.get("%04d%02d%02d".format(d.year, d.monthValue, d.dayOfMonth))?.asString ?: return null
            return czytaj("bg/${src}_$k.json")?.json()?.takeIf { it.isJsonObject }?.let { PlanBrygad(it.asJsonObject, src) } } } }

/** Kurs prowadzony w mKomputerze. [p] – miejsce: 2·j – pojazd stoi na przystanku j, 2·j+1 – jedzie do następnego. */
class Bieg(val r: Route, val ids: List<String>, val st: List<Stop>, val off: DoubleArray, val t0: Int, val head: String, val zadanie: Set<String>, val brygada: String?, val run: Run?, val p: Int = 0, /** kurs przed zmianą trasy */ val orig: Bieg? = null) {
    val last get() = ids.size - 1; fun t(j: Int) = t0 + off[j]
    val k get() = p shr 1; val stoi get() = p % 2 == 0; /** przystanek obecny albo następny */ val j get() = if (stoi) k else minOf(k + 1, last)
    fun na(p: Int) = Bieg(r, ids, st, off, t0, head, zadanie, brygada, run, p.coerceIn(0, 2 * last), orig)
    private fun trasa(ids: List<String>, st: List<Stop>, off: DoubleArray, head: String) = Bieg(r, ids, st, off, t0, head, zadanie, brygada, if (ids == this.ids) run else null, 0, null)
    /** minęła północ: minuty liczone od nowego dnia */ fun przesun(dni: Int): Bieg = Bieg(r, ids, st, off, t0 + dni * 1440, head, zadanie, brygada, run?.przesun(dni), p, orig?.przesun(dni))
    private fun z(orig: Bieg?) = Bieg(r, ids, st, off, t0, head, zadanie, brygada, run, p, orig)

    /** dotknięty przystanek: inny staje się następnym; następny dotknięty drugi raz – pojazd na nim stoi; obecny – zapowiedź jeszcze raz */
    fun dotkniety(q: Int): Bieg { val np = if (q == j) 2 * q else if (q > 0) 2 * q - 1 else 0; return if (np == p) this else na(np) }

    /** przejście na inny przebieg tego samego kursu: zostaje ten sam obecny albo następny przystanek, jeśli jest w obu */
    fun przenies(b: Bieg): Bieg { val n = if (stoi) k else minOf(k + 1, last); var jj = -1; var i = n; while (i < ids.size && jj < 0) { jj = b.ids.indexOf(ids[i]); i++ }; i--; if (jj < 0) jj = b.last; return b.na(maxOf(0, if (stoi && i == n) 2 * jj else 2 * jj - 1)) }

    /** kurs po zmienionej trasie [ps]: czasy wstawionych przystanków pośrodku sąsiednich, za ostatnim znanym – z odległości (ok. 17 km/h z postojami) */
    fun zmieniony(ps0: List<String>, ix: Index): Bieg? { val s = ids.toHashSet(); var a = ps0.indexOfFirst { it in s }; if (a < 0) return null; var b = ps0.indexOfLast { it in s }; if (ids.last() !in ps0) b = ps0.size - 1; if (ids[0] !in ps0) a = 0
        val ps = ps0.subList(a, b + 1).filter { ix.stops[it] != null || it in s }; if (ps.size < 2) return null; val o = arrayOfNulls<Double>(ps.size); ps.forEachIndexed { i, id -> if (id in s) o[i] = off[ids.indexOf(id)] }; val sst = ps.map { id -> ix.stops[id] ?: st[ids.indexOf(id)] }
        var i = 0; while (i < o.size) { if (o[i] == null) { val x = i - 1; var y = i + 1; while (y < o.size && o[y] == null) y++
                if (y >= o.size && x >= 0) { for (q in i until y) o[q] = o[q - 1]!! + distM(sst[q - 1].lat, sst[q - 1].lon, sst[q].lat, sst[q].lon) / 280 + .3 }
                else { val o0 = if (x >= 0) o[x]!! else o[y]!!; val o1 = if (y < o.size) o[y]!! else o0; for (q in i until y) o[q] = o0 + (o1 - o0) * (q - x) / (y - x) }; i = y }; i++ }
        val nowy = trasa(ps, sst, DoubleArray(ps.size) { o[it]!! }, if (ps.last() != ids.last()) sst.last().name else head); return przenies(nowy).z(this.z(null)) }
    /** z powrotem na trasę z rozkładu */ fun zwykly(): Bieg = orig?.let { przenies(it) } ?: this

    /** przebieg po ulicach i torach; [mapa] – plik mapy miasta (null – jeszcze niewczytany) */
    fun przebieg(ix: Index, mapa: MapData?): Course = if (run != null) Course.of(run, ix, mapa?.lines?.get(r.id)) else Course.odcinkami(ids, st, mapa?.lines?.values.orEmpty())

    companion object {
        /** słupki z trasy linii (po nich dobierane są zmiany trasy), a do pokazania – z peronem tego kursu */
        fun z(x: Run, tt: Timetable, brygada: String?): Bieg { val ids = x.ps.map { x.d.stops[it].id }; val st = x.ps.mapIndexed { i, p -> tt.ix.stops[tt.stopOf(x.d, x.pi, i)] ?: tt.stop(x.d, p) }
            return Bieg(x.r, ids, st, DoubleArray(x.off.size) { x.off[it].toDouble() }, x.t0, tt.name(x.d, x.ps.last()), x.ps.indices.filter { x.d.stops[x.ps[it]].onRequest }.mapTo(HashSet()) { ids[it] }, brygada, x) }
        /** zapisany kurs (po zamknięciu aplikacji) */
        fun json(b: Bieg, miasto: String): JsonObject { val x = if (b.orig != null) b.przenies(b.orig) else b; return JsonObject().apply { addProperty("c", miasto); addProperty("id", x.r.id); add("ps", JsonArray().apply { x.ids.forEach { add(it) } }); add("off", JsonArray().apply { x.off.forEach { add(it) } }); addProperty("t0", x.t0); addProperty("head", x.head); add("req", JsonArray().apply { x.zadanie.forEach { add(it) } }); addProperty("p", x.p); if (x.brygada != null) addProperty("duty", x.brygada) } }
        fun z(o: JsonObject, bo: Boards): Bieg? { val r = bo.ix.byId[o.s("id") ?: return null] ?: return null; val ids = o.arr("ps").map { it.asString }; val st = ids.map { bo.ix.stops[it] ?: return null }; val off = o.arr("off").map { it.asDouble }.toDoubleArray(); if (ids.size < 2 || off.size != ids.size) return null; val t0 = o.d("t0")?.toInt() ?: return null
            val p = o.d("p")?.toInt() ?: 0; kursyDnia(bo, r).firstOrNull { it.t0 == t0 && it.ps.map { i -> it.d.stops[i].id } == ids }?.let { return z(it, bo.tt, o.s("duty")).na(p) }
            return Bieg(r, ids, st, off, t0, o.s("head") ?: "", o.arr("req").mapTo(HashSet()) { it.asString }, o.s("duty"), null, p.coerceIn(0, 2 * (ids.size - 1))) }

        /** dzisiejsze kursy linii od pierwszego przystanku: kierunkami, w kierunku według godzin */
        fun kursyDnia(bo: Boards, r: Route): List<Run> { val l = runCatching { bo.src.line(r) }.getOrNull() ?: return emptyList(); val d = bo.clock.today(); return l.dirs.flatMapIndexed { di, x -> val p = x.planOn(d); (0 until p.size).map { Run(r, l, di, p.prof(it), p.t0(it)) }.sortedBy { it.t0 + it.off[0] } } }
        /** zmiana trasy administratora pasująca do kursu: największa część wspólna przystanków */
        fun zmianaAdm(b: Bieg, miasto: String, l: List<ZmianaAdm>): ZmianaAdm? { val s = b.ids.toHashSet(); return l.filter { it.miasto == miasto && it.linia == b.r.id }.map { x -> x to x.ps.count { it in s } }.filter { it.second > 1 }.maxByOrNull { it.second }?.first }
    }
}

/** Miejsce kursu według GPS (zasada mSIP): najbliższy odcinek trasy, od obecnego przystanku najwyżej cztery do przodu, na przystanku – do 40 m od niego. */
class MkGps { private var ustalone = false
    fun odNowa() { ustalone = false }
    /** nowe miejsce albo null (za daleko od trasy lub nic się nie zmieniło) */
    fun krok(b: Bieg, la: Double, lo: Double, dokl: Float, reczne: Boolean): Int? { val last = b.last; val cs = Math.cos(la * Math.PI / 180)
        fun x(i: Int) = (b.st[i].lon - lo) * cs * 111320
        fun y(i: Int) = (b.st[i].lat - la) * 110540
        val fresh = !ustalone; val j0 = b.k; var bj = j0; var bd = 1e9
        for (i in (if (fresh) 0 else j0) until (if (fresh) last else minOf(last, j0 + 4))) { val dx = x(i + 1) - x(i); val dy = y(i + 1) - y(i); val l2 = dx * dx + dy * dy; val u = if (l2 > 0) (-(x(i) * dx + y(i) * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val d = Math.hypot(x(i) + u * dx, y(i) + u * dy); if (d < bd - 1) { bd = d; bj = i } }
        if (bd > (if (fresh) 150 else 500) || fresh && dokl >= 100) return null; ustalone = true
        val dA = Math.hypot(x(bj), y(bj)); val nb = minOf(last, bj + 1); val dB = Math.hypot(x(nb), y(nb)); val np = if (dB < 40) 2 * nb else if (dA < 40) 2 * bj else minOf(2 * last, 2 * bj + 1)
        return if ((np > b.p || fresh && np != b.p) && !reczne) np else null } }

/** Zapowiedzi mKomputera: przystanki, linia i kierunek, komunikaty w języku miasta i w drugim języku. */
class MkMowa(private val mowa: Mowa, private val ust: MkUstawienia, lang: String) {
    val miasta = mowa.jezykNazw.takeIf { it in MkUstawienia.JEZYKI } ?: "pl"; val lang = if (lang == "auto" || lang !in MkUstawienia.JEZYKI) miasta else lang
    val drugi = (ust.l2 ?: "en").let { if (it != miasta) it else if (miasta == "en") "pl" else "en" }
    fun przystanek(b: Bieg, next: Boolean, j: Int, slowo: Boolean, strefa: Boolean): List<Czesc> = mowa.segs(next, b.st[j].name, j == b.last, next && b.ids[j] in b.zadanie, next && strefa, b.r.t == "rail", b.r.n, OpcjeMowy(lang, true, ust.en, slowo))
    fun linia(b: Bieg): List<Czesc> { val (a, k) = LINIA.getValue(lang); return listOf(Czesc("$a ${b.r.n}, $k:", lang), Czesc(mowa.said(b.head), miasta)) }
    /** komunikat w językach [MkUstawienia.JEZYKI]; nazwy przystanków w obcym zdaniu czyta głos języka miasta */
    fun komunikat(m: List<String>, nazwy: Collection<String>): List<Czesc> { val o = ArrayList<Czesc>()
        fun w(l: String) = m.getOrNull(MkUstawienia.JEZYKI.indexOf(l))?.takeIf { it.isNotEmpty() }
        w(miasta)?.let { o.add(Czesc(it, miasta)) }; if (drugi != miasta) w(drugi)?.let { o.add(Czesc(it, drugi)) }
        if (o.isEmpty()) m.indexOfFirst { it.isNotEmpty() }.takeIf { it >= 0 }?.let { o.add(Czesc(m[it], MkUstawienia.JEZYKI[it])) }; return podziel(o, nazwy) }
    private fun podziel(l: List<Czesc>, nazwy: Collection<String>): List<Czesc> { val ns = nazwy.distinct().filter { it.length > 2 }.sortedByDescending { it.length }; if (ns.isEmpty()) return l; val re = Regex(ns.joinToString("|") { Regex.escape(it) }); val out = ArrayList<Czesc>()
        l.forEach { c -> if (c.l == miasta || !re.containsMatchIn(c.t)) { out.add(c); return@forEach }; var i = 0
            fun dodaj(t: String, j: String) { val x = t.trim(); if (x.isEmpty()) return; if (ZNAKI.matches(x) && out.isNotEmpty()) out[out.size - 1] = Czesc(out.last().t + x, out.last().l) else out.add(Czesc(x, j)) }
            re.findAll(c.t).forEach { m -> dodaj(c.t.substring(i, m.range.first), c.l); dodaj(m.value, miasta); i = m.range.last + 1 }; dodaj(c.t.substring(i), c.l) }; return out }
    private companion object { val ZNAKI = Regex("^[.,;:!?]+$"); val LINIA = mapOf("pl" to ("Linia" to "kierunek"), "en" to ("Line" to "destination"), "de" to ("Linie" to "Richtung"), "cs" to ("Linka" to "směr"), "sk" to ("Linka" to "smer"), "nl" to ("Lijn" to "richting"), "no" to ("Linje" to "retning")) }
}

/** Meldunek kierowcy dla administratora (tabela „Statusy” na stronie): kurs, przerwa albo wylogowanie. */
object Meldunek {
    fun kurs(b: Bieg, cel: String, kolor: String, miasto: String, pojazd: String, lat: Double?, lon: Double?, gps: Boolean, spoznienie: String, kursy: List<String>?) = JsonObject().apply { addProperty("s", "run"); addProperty("l", b.r.n); addProperty("rid", b.r.id); addProperty("t", b.r.t); addProperty("c", kolor); addProperty("dest", cel); addProperty("duty", b.brygada); addProperty("city", miasto); addProperty("veh", pojazd)
        add("st", JsonArray().apply { for (q in maxOf(0, b.j - 1)..minOf(b.last, b.j + 4)) add(JsonArray().apply { add(BoardTime.clock(b.t(q))); add(b.st[q].name); add(if (q == b.j) 1 else if (q < b.j) -1 else 0) }) })
        addProperty("lat", lat?.let { Math.round(it * 1e5) / 1e5 }); addProperty("lon", lon?.let { Math.round(it * 1e5) / 1e5 }); addProperty("gps", gps); addProperty("late", spoznienie); if (kursy != null) add("trips", kursy.tab()) }
    fun przerwa(brygada: String, linia: String?, miasto: String, pojazd: String, kursy: List<String>?) = JsonObject().apply { addProperty("s", "break"); addProperty("duty", brygada); addProperty("l", linia); addProperty("city", miasto); addProperty("veh", pojazd); if (kursy != null) add("trips", kursy.tab()) }
    fun koniec() = JsonObject().apply { addProperty("s", "off") }
    private fun List<String>.tab() = JsonArray().also { a -> take(60).forEach { a.add(it) } }

    /** Kiedy wysłać: po zmianie (minięty przystanek, nowy kurs) nie częściej niż co 20 s, a w trakcie kursu dla samego położenia – co 3 minuty. */
    class Kiedy { private var ost = ""; private var ms = 0L
        fun teraz(o: JsonObject, t: Long): Boolean { val k = klucz(o); val dt = t - ms; if (if (k == ost) o.s("s") == "off" || dt < 180000 else ost.isNotEmpty() && dt < 20000) return false; ost = k; ms = t; return true }
        /** nic się nie zmieniło od ostatniego meldunku */ fun taSama(o: JsonObject) = klucz(o) == ost
        private fun klucz(o: JsonObject) = o.deepCopy().apply { listOf("lat", "lon", "late").forEach { remove(it) } }.toString()
        /** nie udało się wysłać: następna próba od razu */ fun odNowa() { ost = "" } }
    /** „+1:20” – opóźnienie, „−0:40” – przed czasem */
    fun spoznienie(min: Double): String { val s = Math.round(min * 60); val a = Math.abs(s); return (if (s > 0) "+" else if (s < 0) "−" else "") + a / 60 + ":" + "%02d".format(a % 60) }
}

/** Sieć połączeń między przystankami (data/net_*.json): objazd wyznaczany po ulicach, którymi jeżdżą linie tego rodzaju. */
class SiecPolaczen(o: JsonObject, private val ix: Index, rodzaj: String, private val ulice: JsonObject?) {
    private val g = LinkedHashMap<String, LinkedHashSet<String>>(); private val nazwy = HashMap<String, ArrayList<String>>()
    init { o.arr(rodzaj).forEach { e -> val p = e.asString; val i = p.indexOf(' '); g.getOrPut(p.substring(0, i)) { LinkedHashSet() }.add(p.substring(i + 1)) }; g.keys.forEach { id -> ix.stops[id]?.let { nazwy.getOrPut(it.name) { ArrayList() }.add(id) } } }
    val pusta get() = g.isEmpty()
    /** dokąd można jechać z przystanku – także z jego pozostałych słupków */
    private fun dalej(u: String): Set<String> { val o = LinkedHashSet(g[u].orEmpty()); val x = ix.stops[u] ?: return o; nazwy[x.name]?.forEach { v -> val y = ix.stops[v]; if (v != u && y != null && distM(x.lat, x.lon, y.lat, y.lon) < 300) { o.add(v); o.addAll(g[v].orEmpty()) } }; return o }
    /** nazwy przystanków osiągalnych z [a], najbliższe pierwsze */
    fun osiagalne(a: String): List<String> { val seen = hashSetOf(a); val q = ArrayDeque(listOf(a)); val n = LinkedHashSet<String>(); while (q.isNotEmpty()) { val u = q.removeFirst(); if (u != a) ix.stops[u]?.let { n.add(it.name) }; dalej(u).forEach { if (seen.add(it)) q.add(it) } }; return n.toList() }

    private val slowa = HashMap<String, List<String>>()
    private fun naUlicy(id: String, v: String): Boolean { val w = slowa.getOrPut(v) { slowa(v) }; if (w.isEmpty()) return false
        fun ma(t: String?) = t != null && slowa(t).let { l -> w.all { x -> l.any { slowoTo(it, x) } } }
        return ma(ix.stops[id]?.name) || ma(ulice?.s(id)) }
    private fun droga(a: String, b: String, omijane: Set<String>, ul: List<String>): List<String>? { class W(val d: Double, val nr: Int, val id: String); var nr = 0; val d = HashMap<String, Double>(); val p = HashMap<String, String>(); val done = HashSet<String>(); val q = PriorityQueue<W>(compareBy<W> { it.d }.thenBy { it.nr }); d[a] = 0.0; q.add(W(0.0, nr++, a)); val vs = HashMap<String, Boolean>()
        while (q.isNotEmpty()) { val x = q.poll()!!; val u = x.id; if (!done.add(u)) continue; if (u == b) break; val su = ix.stops[u]
            dalej(u).forEach { v -> if (v in omijane && v != b) return@forEach; val sv = ix.stops[v]; if (su == null || sv == null) return@forEach; val nd = x.d + distM(su.lat, su.lon, sv.lat, sv.lon) * (if (vs.getOrPut(v) { ul.any { naUlicy(v, it) } }) .55 else 1.0); if (nd < (d[v] ?: Double.MAX_VALUE)) { d[v] = nd; p[v] = u; q.add(W(nd, nr++, v)) } }
            if (done.size > 4000) break }
        if (b !in d || b !in done) return null; val o = ArrayDeque(listOf(b)); while (o.first() != a) o.addFirst(p.getValue(o.first())); return o.toList() }

    /** objazd od przystanku [a] kursu: do nowego krańca [kraniec] (dowolny słupek o tej nazwie) albo z powrotem na trasę w [powrot]; null – nie udało się */
    fun objazd(b: Bieg, a: Int, ul: List<String>, kraniec: String?, powrot: Int?): List<String>? { val od = b.ids[a]
        var s = if (kraniec != null) ix.order.mapNotNull { ix.stops[it] }.filter { it.name == kraniec && it.id in g }.mapNotNull { droga(od, it.id, emptySet(), ul) }.minByOrNull { it.size }
            else { val m = b.ids.subList(a + 1, powrot!!).filter { id -> ul.none { naUlicy(id, it) } }; droga(od, b.ids[powrot], m.toSet(), ul) ?: droga(od, b.ids[powrot], (if (m.size > 2) m.subList(1, m.size - 1) else emptyList()).toSet(), ul) } ?: return null
        // (słupki jednego przystanku: jeden – na początku pierwszy, dalej ostatni)
        val o = ArrayList<String>(); s.forEach { id -> if (o.isNotEmpty() && ix.stops[o.last()]?.name == ix.stops[id]?.name) { if (o.size > 1) o[o.size - 1] = id } else o.add(id) }; s = o; if (s.size < 2) return null
        return b.ids.subList(0, a) + s + (if (powrot != null) b.ids.subList(powrot + 1, b.ids.size) else emptyList()) }

    companion object {
        val OBSZARY = setOf("tri", "waw", "ldz", "lub", "wro", "krk", "poz", "byd", "wej", "ns", "ber", "prg"); fun rodzaj(r: Route) = if (r.t == "tram") "tram" else if (r.t == "rail") "rail" else "bus"
        // porównanie nazw ulic: rdzenie wyrazów (dtWords, dtSame na stronie)
        private val BEZ = setOf("ul", "al", "pl", "os", "i", "oraz", "na", "do", "od", "w", "z", "ze", "przez", "przy", "im", "sw", "gen", "ks"); private val KON = listOf("owiami", "ami", "ach", "owie", "owi", "ego", "emu", "iej", "ych", "ich", "ym", "im", "ej", "em", "om", "ow", "ie", "iu", "ia", "ii", "u", "y", "i", "a", "e", "o")
        private val INTER = Regex("[„”\"'’().,;:]"); private val DZIEL = Regex("[\\s\\-–/]+"); private val CYFRY = Regex("^\\d+$"); private val NIEZN = Regex("[^a-z0-9]")
        internal fun slowa(s: String) = fold(s).replace(INTER, " ").split(DZIEL).filter { it.isNotEmpty() && it !in BEZ }
        internal fun rdzen(w0: String): String { val w = fold(w0).replace(NIEZN, ""); if (CYFRY.matches(w) || w.length <= 4) return w; for (e in KON) if (w.endsWith(e) && w.length - e.length >= 4) return w.dropLast(e.length); return w }
        internal fun slowoTo(a: String, b: String): Boolean { val x = rdzen(a); val y = rdzen(b); if (x.isEmpty() || y.isEmpty()) return false; if (x == y) return true; if (CYFRY.matches(x) || CYFRY.matches(y)) return false; val n = minOf(x.length, y.length)
            if (n >= 4 && (x.startsWith(y) || y.startsWith(x)) && Math.abs(x.length - y.length) <= 3) return true; return n >= 4 && x.take(3) == y.take(3) && lev(x, y) <= 2 }
        private fun lev(a: String, b: String): Int { val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { if (it == 0) i else if (i == 0) it else 0 } }; for (i in 1..a.length) for (j in 1..b.length) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); return d[a.length][b.length] }
    }
}
