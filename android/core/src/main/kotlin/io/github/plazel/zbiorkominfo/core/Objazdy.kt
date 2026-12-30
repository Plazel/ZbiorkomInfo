package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import java.util.PriorityQueue

/** Zmiana trasy linii w jednym kierunku odczytana z komunikatu. [pominiete] i pozostałe miejsca to numery wierszy listy przystanków kierunku ([Dir.stops]). */
class Objazd(val di: Int, val pewnosc: Double, val wiersze: List<Wiersz>, val pominiete: Set<Int>, /** przystanki tylko na objeździe */ val dodane: List<Dodany>, /** po którym wierszu je pokazać (−1 – na początku) */ val poSi: Int, /** skąd linia zjeżdża i gdzie wraca */ val od: Int?, val doSi: Int?, /** kolejne przystanki objazdu razem z oboma końcami */ val droga: List<String>?) {
    class Dodany(val id: String, /** przejeżdżany bez zatrzymania */ val bez: Boolean)
    class Wiersz(val id: String, val si: Int, val stan: String)
    var tytul = ""
}

/**
 * Objazdy i kursy odwołane odczytane z komunikatów przewoźników – próbnie („BETA”). Ten sam sposób co na stronie (dtParse, dtRead, dtFor, dtCxlParse, dtCxl w index.html;
 * zgodność: t/android/objazdy.js + PorownajObjazdy): czego nie da się odczytać z pewnością, tego nie ma – sam komunikat i tak jest pokazany.
 */
class Objazdy(private val src: Source, private val bo: Boards) {
    private val ix get() = bo.ix
    private class Wynik(val klucz: String, val l: Line, val v: Map<Int, Objazd>?)
    private val wyniki = HashMap<String, Wynik>()
    private var ostatniaSiec: Triple<String, String, Map<String, Set<String>>?>? = null
    private val ulice: JsonObject? by lazy { src.file("ulice_tri.json")?.json()?.takeIf { it.isJsonObject }?.asJsonObject }

    private fun siec(g: String, k: String): Map<String, Set<String>>? { ostatniaSiec?.let { if (it.first == g && it.second == k) return it.third }
        val a = src.file("net_$g.json")?.json()?.takeIf { it.isJsonObject }?.asJsonObject?.takeIf { it.has(k) }?.arr(k); val m = a?.let { l -> HashMap<String, LinkedHashSet<String>>().apply { l.forEach { e -> val p = e.asString; val i = p.indexOf(' '); getOrPut(p.substring(0, i)) { LinkedHashSet() }.add(p.substring(i + 1)) } } }
        ostatniaSiec = Triple(g, k, m); return m }

    /** zmiany trasy linii teraz: kierunek → zmiana; null – brak */
    @Synchronized fun dla(r: Route, l: Line, g: String, komunikaty: List<Alert>, teraz: Long): Map<Int, Objazd>? { if (g !in SiecPolaczen.OBSZARY) return null
        val moje = moje(r, g, komunikaty, teraz); if (moje.isEmpty()) return null; val k = moje.joinToString("/") { it.title + "|" + it.text }; wyniki[r.id]?.let { if (it.klucz == k && it.l === l) return it.v }
        val st = if (g == "tri") ulice else null; val G = siec(g, SiecPolaczen.rodzaj(r)); val o = LinkedHashMap<Int, Objazd>()
        moje.forEach { a -> runCatching { czytaj(a, r, l, g, G, st) }.getOrDefault(emptyList()).forEach { x -> if (x.pewnosc >= .7 && x.di !in o) { x.tytul = a.title; o[x.di] = x } } }
        return o.ifEmpty { null }.also { wyniki[r.id] = Wynik(k, l, it) } }

    /** kursy odwołane dzisiaj: kierunek → „numer profilu, minuta początku” */
    fun odwolane(r: Route, l: Line, g: String, komunikaty: List<Alert>, teraz: Long, dzis: Day): Map<Int, Set<Pair<Int, Int>>>? { if (g !in SiecPolaczen.OBSZARY) return null
        val p = moje(r, g, komunikaty, teraz).flatMap { odwolania(it.title + ". " + it.text) }; if (p.isEmpty()) return null; fun nf(s: String) = fold(s).replace(NIE_LIT, " ").trim()
        fun szukaj(pierwszy: Boolean): Map<Int, Set<Pair<Int, Int>>>? { val o = HashMap<Int, Set<Pair<Int, Int>>>(); l.dirs.forEachIndexed { di, d -> val s = HashSet<Pair<Int, Int>>(); val pl = d.planOn(dzis)
            for (i in 0 until pl.size) { val t0 = pl.t0(i); val pi = pl.prof(i); val pr = d.prof[pi]; val ps = d.pats[pr.pat]
                if (p.any { q -> if (q.skad.isEmpty()) t0 + pr.off[0] in q.min else { val f = nf(q.skad); (0 until if (pierwszy) 1 else ps.size - 1).any { j -> val st = ix.stops[d.stops[ps[j]].id]; if (st == null) false else { val n = nf(st.name)
                    (n == f || n.endsWith(" $f") || f.endsWith(" $n") || n.startsWith("$f ")) && !(q.slupek.isNotEmpty() && st.pole.isNotEmpty() && st.pole.padStart(2, '0') != q.slupek) && t0 + pr.off[j] in q.min } } } }) s.add(pi to t0) }
            if (s.isNotEmpty()) o[di] = s }; return o.ifEmpty { null } }
        return szukaj(true) ?: szukaj(false) }

    /** komunikaty o linii obowiązujące teraz; powrót na stałą trasę znosi wcześniejsze objazdy; w Trójmieście bez aktualności (te zmiany są już w rozkładzie) */
    private fun moje(r: Route, g: String, k: List<Alert>, teraz: Long): List<Alert> { val l = Alerts.forLine(r, k).filter { a -> (a.from == null || a.from <= teraz) && (a.to == null || a.to >= teraz) && !(g == "tri" && a.info0) }
        val pow = l.filter { POWROT.containsMatchIn(it.title) || POWROT.containsMatchIn(it.text.take(160)) }; if (pow.isEmpty()) return l; val rt = pow.maxOf { it.from ?: 0L }; return l.filter { it !in pow && rt != 0L && (it.from ?: 0L) > rt } }

    // ---------- komunikat → zmiana trasy ----------
    /** odległość liczona jak na stronie (kula), nie w przybliżeniu płaskim */ private fun odl(a: Double, b: Double, c: Double, d: Double): Double { val r = Math.PI / 180; val h = Math.pow(Math.sin((c - a) * r / 2), 2.0) + Math.cos(a * r) * Math.cos(c * r) * Math.pow(Math.sin((d - b) * r / 2), 2.0); return 12742000 * Math.asin(Math.sqrt(h)) }
    private fun ocena(fraza: String, st: Stop): Int { val p = SiecPolaczen.slowa(fraza); val n = SiecPolaczen.slowa(st.name); if (n.isEmpty() || p.isEmpty()) return 0; val nr = NR2.find(fraza)?.groupValues?.get(1)
        if (n.any { w -> p.none { SiecPolaczen.slowoTo(it, w) } }) return 0; if (p.any { x -> !CYFRY.matches(x) && SiecPolaczen.rdzen(x) !in OGOLNE && n.none { SiecPolaczen.slowoTo(x, it) } }) return 0
        return 10 * n.size + if (nr != null) (if (nr == st.pole) 5 else -100) else 0 }
    private fun znajdz(f: String, ids: List<String>, po: Int? = null, /** przy równej ocenie ostatni, a nie pierwszy */ ostatni: Boolean = false): Int { var b = -1; var bs = 0; ids.forEachIndexed { i, id -> if (po != null && i <= po) return@forEachIndexed; val st = ix.stops[id] ?: return@forEachIndexed; val s = ocena(f, st); if (s > bs || s == bs && s > 0 && ostatni) { bs = s; b = i } }; return b }
    private fun maSlowa(t: String?, w: List<String>) = !t.isNullOrEmpty() && SiecPolaczen.slowa(t).let { l -> w.all { x -> l.any { SiecPolaczen.slowoTo(it, x) } } }
    private fun wNazwie(id: String, v: String): Boolean { val w = SiecPolaczen.slowa(v); return w.isNotEmpty() && w.all { x -> SiecPolaczen.slowa(ix.stops[id]?.name ?: "").any { SiecPolaczen.slowoTo(it, x) } } }
    private fun naUlicy(id: String, st: JsonObject?, v: String): Boolean { val w = SiecPolaczen.slowa(v); return w.isNotEmpty() && (maSlowa(ix.stops[id]?.name, w) || maSlowa(st?.s(id), w)) }
    private fun droga(g: Map<String, Set<String>>, a: String, b: String, omijane: Set<String>, ul: List<String>, st: JsonObject?): List<String>? { class W(val d: Double, val nr: Int, val id: String); var nr = 0; val d = HashMap<String, Double>(); val p = HashMap<String, String>(); val gotowe = HashSet<String>(); val q = PriorityQueue<W>(compareBy<W> { it.d }.thenBy { it.nr }); d[a] = 0.0; q.add(W(0.0, nr++, a)); val vs = HashMap<String, Boolean>()
        while (q.isNotEmpty()) { val x = q.poll()!!; val u = x.id; if (!gotowe.add(u)) continue; if (u == b) break; val su = ix.stops[u]
            g[u].orEmpty().forEach { v -> if (v in omijane && v != b) return@forEach; val sv = ix.stops[v]; if (su == null || sv == null) return@forEach; val nd = x.d + odl(su.lat, su.lon, sv.lat, sv.lon) * (if (vs.getOrPut(v) { ul.any { naUlicy(v, st, it) } }) .55 else 1.0); if (nd < (d[v] ?: Double.MAX_VALUE)) { d[v] = nd; p[v] = u; q.add(W(nd, nr++, v)) } }
            if (gotowe.size > 4000) break }
        if (b !in d || b !in gotowe) return null; val o = ArrayDeque(listOf(b)); while (o.first() != a) o.addFirst(p.getValue(o.first())); return o.toList() }

    /** jeden komunikat → zmienione kierunki linii */
    internal fun czytaj(al: Alert, r: Route, l: Line, g: String, G: Map<String, Set<String>>?, st: JsonObject?): List<Objazd> { val out = ArrayList<Objazd>(); val glowa = if (al.title0.isNotEmpty()) al.title0 + ".\n" else ""
        val txt = odstepy(if (g == "ber") czescDe(al.text0, r.n) else if (g == "prg") glowa + al.text0 else czesci(odstepy(glowa + al.text0), listOf(r.n))[r.n] ?: ""); if (txt.isEmpty()) return out
        val ev = if (g == "ber") trescDe(txt, al) else if (g == "prg") trescCs(txt) else tresc(txt); if (ev.od == null && ev.pomin.isEmpty() && ev.przerwa == null && ev.skrocona == null && !(ev.zamkniete.isNotEmpty() && st != null)) return out
        fun wKier(h: String, x: String) = SiecPolaczen.slowa(x).any { w -> SiecPolaczen.slowa(h).any { SiecPolaczen.slowoTo(it, w) } }
        l.dirs.forEachIndexed { di, d -> val P = d.pats.firstOrNull()?.takeIf { it.size > 1 } ?: IntArray(d.stops.size) { it }; val ids = P.map { d.stops[it].id }; val last = ids.size - 1
            ev.kierunek?.let { k -> if (l.dirs.any { wKier(it.head, k) } && !wKier(d.head, k)) return@forEachIndexed }
            var pew = 1.0; val skip = LinkedHashSet<Int>(); ev.pomin.forEach { f -> val i = znajdz(f, ids); if (i >= 0) skip.add(i) }
            ev.przerwa?.let { (x, y) -> var a = znajdz(x, ids); var b = znajdz(y, ids); if (a > b) { val t = a; a = b; b = t }; if (a >= 0 && b > a) for (i in a + 1 until b) skip.add(i) else pew = minOf(pew, .5) }
            ev.skrocona?.let { (x, y) -> var a = znajdz(x, ids); var b = znajdz(y, ids); if (a > b) { val t = a; a = b; b = t }; if (a >= 0 && b > a) ids.indices.forEach { if (it < a || it > b) skip.add(it) } else pew = minOf(pew, .5) }
            var fi = ev.od?.let { znajdz(it, ids) } ?: -1; var ti = -1; ev.dokad?.let { ti = znajdz(it, ids, fi) }
            // (od skrzyżowania „Sienkiewicza/Wigury”: ostatni przystanek przed skrętem)
            val x2 = ev.odX; if (ev.od != null && fi < 0 && x2 != null) for (i in 0 until last) { if (wNazwie(ids[i], x2.first) && wNazwie(ids[i], x2.second)) { fi = maxOf(0, i - 1); break }; if (wNazwie(ids[i], x2.first) && wNazwie(ids[i + 1], x2.second)) { fi = i; break } }
            if (ev.od != null && fi < 0) pew = 0.0
            // (ulica, w którą linia nie może skręcić: jej przystanki tuż za skrzyżowaniem nie są obsługiwane)
            var xe = fi; if (fi >= 0 && x2 != null) while (xe + 1 < last && wNazwie(ids[xe + 1], x2.second)) { xe++; skip.add(xe) }
            val pw = ev.powrot; if (fi >= 0 && ti < 0 && pw != null && xe > fi && xe + 1 < ids.size) for (i in fi + 1..xe) if (wNazwie(ids[i], pw)) { ti = xe + 1; break }
            if (fi >= 0 && ti < 0 && pw != null) { var nm = znajdz(pw, ids, xe, true); if (nm < 0) nm = ids.indices.firstOrNull { it > xe && wNazwie(ids[it], pw) } ?: -1; if (nm < 0 && st != null) nm = ids.indices.firstOrNull { it > xe && naUlicy(ids[it], st, pw) } ?: -1
                val ls = maxOf(fi, skip.maxOrNull() ?: fi); ti = if (nm > fi) nm else if (ls + 1 < ids.size) ls + 1 else -1; if (ev.pomin.isNotEmpty() && skip.isNotEmpty() && ls > fi && ls + 1 < ids.size && ti > ls + 1) ti = ls + 1 }
            // („między X i Y”: przeciwny kierunek najpierw mija Y)
            val dok = ev.dokad; if (dok != null && pw == null && ti < 0) { val f2 = znajdz(dok, ids); val t2 = if (f2 >= 0) znajdz(ev.od ?: "", ids, f2) else -1; if (t2 > f2) { fi = f2; ti = t2 } }
            if (dok != null && ti < 0) pew = 0.0
            // (podana tylko zamknięta ulica: przystanki linii przy niej nie są obsługiwane)
            if (fi < 0 && ev.od == null && st != null && ev.zamkniete.isNotEmpty() && OBJ.containsMatchIn(txt)) { val on = ids.indices.filter { i -> i > 0 && i < last && ev.zamkniete.any { naUlicy(ids[i], st, it.replace(PRZED_UL, "")) } }; if (on.isNotEmpty()) { fi = on.first() - 1; ti = on.last() + 1; pew = .7 } }
            var add: List<Objazd.Dodany> = emptyList(); var po = -1; var dr: List<String>? = null; var fr: Int? = null; var to: Int? = null
            if (fi >= 0 && ti > fi) { for (i in fi + 1 until ti) skip.add(i); val om = skip.map { ids[it] }.toSet(); val A = ix.stops.getValue(ids[fi]); fun odA(id: String) = ix.stops[id]!!.let { odl(A.lat, A.lon, it.lat, it.lon) }
                val uz = ev.zastepcze.mapNotNull { f -> var b: String? = null; var bs = 0; ix.order.forEach { id -> val x = ix.stops[id] ?: return@forEach; val s = ocena(f, x); if (s > bs && odl(x.lat, x.lon, A.lat, A.lon) < 5000) { bs = s; b = id } }; b }
                var mid: List<String> = emptyList(); if (ev.wszystkie != null || uz.isEmpty()) { val p = G?.let { droga(it, ids[fi], ids[ti], om, ev.przez + ev.zastepcze, st) }; if (p != null) mid = if (p.size > 2) p.subList(1, p.size - 1) else emptyList() else pew = minOf(pew, .7) }
                if (uz.isNotEmpty()) { val s = mid.toSet(); mid = mid + uz.filter { it !in s }; if (ev.wszystkie == null) mid = mid.filter { it in uz } }
                if (ev.bezDodanych && uz.isEmpty()) mid = emptyList(); if (ev.wszystkie == null) mid = mid.sortedBy { odA(it) }
                add = mid.filter { it !in ids }.map { Objazd.Dodany(it, ev.wszystkie == false) }; skip.removeAll { ids[it] in mid }; po = maxOf(fi, ti - 1); fr = P[fi]; to = P[ti]; dr = listOf(ids[fi]) + mid + ids[ti] }
            if (skip.isEmpty() && add.isEmpty() && dr == null) return@forEachIndexed
            val w = ArrayList<Objazd.Wiersz>(); ids.forEachIndexed { i, id -> w.add(Objazd.Wiersz(id, P[i], if (i in skip) "skip" else "ok")); if (i == po) add.forEach { w.add(Objazd.Wiersz(it.id, -1, if (it.bez) "pass" else "add")) } }
            out.add(Objazd(di, pew, w, skip.map { P[it] }.toSet(), add, if (po >= 0) P[po] else -1, fr, to, dr)) }
        return out }

    /** to, co zmienia się według treści komunikatu (sformułowania przewoźników) */
    internal class Tresc { var od: String? = null; var dokad: String? = null; var odX: Pair<String, String>? = null; var przez: List<String> = emptyList(); val zamkniete = ArrayList<String>(); var pomin: List<String> = emptyList(); var zastepcze: List<String> = emptyList(); var wszystkie: Boolean? = null; var kierunek: String? = null; var powrot: String? = null; var przerwa: Pair<String, String>? = null; var skrocona: Pair<String, String>? = null; var bezDodanych = false }
    class Odwolanie(val skad: String, val slupek: String, val min: List<Int>)

    companion object {
        private val I = RegexOption.IGNORE_CASE; private val NR2 = Regex("(?<![A-Za-z0-9_])(\\d{2})(?![A-Za-z0-9_])"); private val CYFRY = Regex("\\d+"); private val NIE_LIT = Regex("[^\\p{L}\\d]+"); private val BIALE = Regex("[ \\t\\r\\u000b\\f\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]"); private val WS = Regex("\\s+")
        private val OGOLNE = setOf("przystan", "przystanek", "przystanku", "petl", "petli", "kranc", "kraniec", "krancu", "zespol", "tramwaj", "autobus")
        private val OBJ = Regex("objazd|zmian\\p{L}* tras|kursuj"); private val PRZED_UL = Regex("^(?:ul|al|Al|pl|Pl|ulicy|alei)\\s+")
        private val POWROT = Regex("powr[óo]t\\p{L}*\\s+(?:\\p{L}+\\s+){0,3}na\\s+sta[łl]\\p{L}*\\s+tras|wraca\\p{L}*\\s+(?:\\p{L}+\\s+){0,3}na\\s+sta[łl]\\p{L}*\\s+tras|przywr[óo]c\\p{L}*\\s+(?:\\p{L}+\\s+){0,2}(?:sta[łl]\\p{L}*\\s+)?tras|koniec\\s+objazd|zako[ńn]czeni\\p{L}*\\s+objazd|odwo[łl]ani\\p{L}*\\s+objazd", I)
        /** wszystkie rodzaje odstępów jako zwykła spacja – wyrażenia na telefonie znają tylko zwykłą */ private fun odstepy(t: String) = t.replace(BIALE, " ")

        private val CZESC = Regex("(?:^|\\n)\\s*Lini[ae]\\s+([0-9A-ZŻ]{1,4}(?:\\s*(?:,|i|oraz)\\s*[0-9A-ZŻ]{1,4})*)\\s*(?:\\([^)\\n]*\\))?\\s*[:\\n]"); private val SPOJ = Regex("\\s*(?:,|i|oraz)\\s*")
        /** części komunikatu według linii („Linia 6: …”); wstęp zostaje przy każdej */
        internal fun czesci(t: String, linie: List<String>): Map<String, String> { val m = CZESC.findAll(t).toList(); val o = LinkedHashMap<String, String>(); if (m.isEmpty()) { linie.forEach { o[it] = t }; return o }
            m.forEachIndexed { k, x -> val b = t.substring(x.range.last + 1, if (k + 1 < m.size) m[k + 1].range.first else t.length); x.groupValues[1].split(SPOJ).forEach { l -> o[l] = (o[l]?.let { it + "\n" } ?: "") + b } }
            val g = t.substring(0, m[0].range.first); o.keys.toList().forEach { o[it] = g + "\n" + o[it] }; return o }

        private val LISTA = Regex("\\s*,\\s*|\\s+oraz\\s+|\\s+i\\s+(?=[A-ZŁŚŻŹĆ„\"])"); private val CUDZ = Regex("^[„\"]|[”\"]$"); private val CUDZ2 = Regex("[„”\"]")
        private fun lista(s: String) = s.split(LISTA).map { it.replace(CUDZ, "").trim() }.filter { it.isNotEmpty() }
        private val SKR = Regex("(?<!\\p{L})(ul|al|Al|pl|Pl|os|Os|gen|ks|św|Św|im|godz|nr|ok|tzw|ew|dot)\\.\\s*")
        private const val SN = "[A-ZŁŚŻŹĆ0-9][\\p{L}\\d-]*(?:\\s+(?:z|i|w|na|im|de)?\\s*[A-ZŁŚŻŹĆ][\\p{L}\\d-]*)*"
        private val ZAMK = Regex("(?:zablokowan|zamknięci|wstrzymani|utrudnie|remont|awari)\\p{L}*[^.]*?(?<![A-Za-z0-9_])na\\s+(?:(?:ul|al|Al|pl|Pl|ulicy|alei|ulicach)\\s+)?($SN)")
        private val KIER = Regex("w kierunku\\s+(?:krańca\\s+|pętli\\s+|przystanku\\s+)?([A-ZŁŚŻŹĆ„\"][^,.;]+?)(?=[,.;]|\\s+(?:od|do)\\s|\\z)")
        private val R1 = Regex("kursuj[\\p{L}\\d]*\\s+(?:w obu kierunkach\\s+)?(?:na odcinku\\s+|między\\s+|pomiędzy\\s+)(?:przystankami\\s+)?[„\"]?(.+?)[”\"]?\\s+(?:i|a|–|-)\\s+[„\"]?(.+?)[”\"]?\\s+(?:(bez zatrzyma[nń]|z obsługą wszystkich przystanków|z obsługą przystanków)\\s+)?(?:przez|ulicami|objazdem)\\s+(.+?)(?:\\.|\\z)")
        private val R2 = Regex("Od\\s+(?:pętli|krańca|przystanku|placu)?\\s*[„\"]?([^,]+?)[”\"]?\\s+(?:autobusy|tramwaje|trolejbusy|pojazdy)\\s+kursuj[\\p{L}\\d]*\\s+(.+?)\\s+do\\s+(?:ul|al|Al|ulicy|alei|przystanku|pętli)?\\s*[„\"]?([^,.]+?)[”\"]?\\s+i\\s+dalej\\s+(?:po\\s+)?stał[\\p{L}\\d]*\\s+tras[\\p{L}\\d]*")
        private val R3 = Regex("od\\s+(?:przystanku|pętli|krańca)\\s+(?:•\\s*)?[„\"]?([^„”\"•]+?)[”\"]?\\s*(\\d{2})?\\s+(?:pojad\\p{L}*|kursuj\\p{L}*|skierowan\\p{L}*)\\s+(?:objazdem\\s+)?(?:ul|ulicami|al|Al|przez)?\\s*:?\\s*(.+?)\\s*[–—-]\\s*dalej\\s+(?:po\\s+)?stał\\p{L}*\\s+tras\\p{L}*")
        private val R4 = Regex("(?:skierowan\\p{L}*|kursuj\\p{L}*)\\s+(?:objazdem|na objazd)\\s+od\\s+(?:przystanku|skrzyżowania|pętli|ul|al|ulicy)?\\s*[„\"]?(.+?)[”\"]?\\s+(?:ulicami\\s+|przez\\s+)(?:ul\\s+|ulice\\s+)?(.+?)\\s+(?:na\\s+(?:swoj|stał)\\p{L}*\\s+tras\\p{L}*|do\\s+(?:przystanku\\s+)?[„\"]?(.+?)[”\"]?)(?=[.,;]|\\s+i\\s+dalej|\\z)")
        private val R5 = Regex("kursowa\\p{L}*\\s+ulicami\\s*:?\\s*(.+?)\\s+i\\s+dalej\\s+(?:własn|stał|swoj)\\p{L}*\\s+tras\\p{L}*"); private val R6 = Regex("od przystanku\\s+[„\"]?(.+?)[”\"]?\\s+do przystanku\\s+[„\"]?(.+?)[”\"]?\\s+.*?(?:przez|ulicami)\\s+(.+?)(?:\\.|\\z)")
        private val PRZERWA = Regex("nie\\s+kursuj\\p{L}*\\s+(?:w obu kierunkach\\s+)?(?:na odcinku|między|pomiędzy)\\s+(?:przystankami\\s+)?[„\"]?(.+?)[”\"]?\\s+(?:–|-|—|a|i)\\s+[„\"]?(.+?)[”\"]?(?=[,.;]|\\s+(?:w kierunku|z powodu|ze względu)|\\z)")
        private val SKROT = Regex("(?:skróconą trasą|na skróconej trasie|na trasie skróconej|kursuj\\p{L}* na trasie(?: skróconej)?)\\s*:?\\s*[„\"]?([^,.;–—-]+?)[”\"]?\\s+(?:–|—|-)\\s+[„\"]?([^,.;]+?)[”\"]?(?=[,.;]|\\z)")
        private val WAW = Regex("(?:^|\\s)(?:l\\.?|lini[ai])\\s*[0-9A-Z]{1,4}\\s*>\\s*([^:]+?)\\s*:")
        private val UL3 = Regex("(?<!\\p{L})(?:ul|al|Al|ulicę|ulicami|ulicą)\\s+"); private val UL2 = Regex("(?<!\\p{L})(?:ul|al|Al)\\s+"); private val UL4 = Regex("(?<!\\p{L})(?:ul|al|Al|pl|Pl)\\s+"); private val NAW = Regex("\\([^)]*\\)"); private val KRESKA = Regex("\\s*[–—]\\s*|\\s+-\\s+"); private val UKOSNIK = Regex("\\s*/\\s*")
        private val POMIN = listOf(Regex("z\\s+pominięciem\\s+przystank\\p{L}*\\s*:?\\s*(.+?)(?:\\.(?:\\s|\\z)|\\z)"), Regex("(?:Zawieszon\\p{L}*|Wstrzyman\\p{L}*)\\s+(?:zostanie|będzie|jest)?\\s*obsług\\p{L}*\\s+(?:komunikacyjn\\p{L}*\\s+)?przystank\\p{L}*\\s*:?\\s*(.+?)(?:\\.(?:\\s|\\z)|\\z)"),
            Regex("Nieobsługiwan[\\p{L}\\d]*\\s+(?:są|będą|jest|będzie)?\\s*przystan[\\p{L}\\d]*\\s*:?\\s*(.+?)(?:\\.|\\z)"), Regex("(?:nie\\s+(?:są|będą)\\s+obsługiwane|nie\\s+(?:jest|będzie)\\s+obsługiwany)\\s+przystan[\\p{L}\\d]*\\s*:?\\s*(.+?)(?:\\.|\\z)"),
            Regex("przystan\\p{L}*\\s+([^.]+?)\\s+(?:nie (?:są|będą|jest|będzie) obsługiwan\\p{L}*|zostan\\p{L}* zawieszon\\p{L}*|(?:jest|są|będą)\\s+nieczynn\\p{L}*)", I))
        private val ZAST = listOf(Regex("(?:Na trasie objazdu|Na trasie objazdowej|Na objeździe)\\s+(?:obowiązuj[\\p{L}\\d]*|obsługiwan[\\p{L}\\d]*\\s+(?:jest|są))\\s+przystan[\\p{L}\\d]*\\s*:?\\s*(.+?)(?:\\.|\\z)"), Regex("(?<!\\p{L})obsługiwan\\p{L}*\\s+(?:będzie|jest|są|będą)\\s+(?:dodatkowo\\s+)?przystan\\p{L}*\\s*:?\\s*(.+?)(?:\\.|\\z)"),
            Regex("(?:będą|będzie|są|jest)\\s+(?:dodatkowo\\s+|zastępczo\\s+)?obsługiwan\\p{L}*\\s+(?:dodatkowo\\s+)?przystan\\p{L}*\\s*:?\\s*(.+?)(?:\\.(?:\\s|\\z)|\\z)"))
        private val WSZ = Regex("obsługiwane\\s+(?:są|będą)\\s+wszystkie\\s+przystanki\\s+(?:na\\s+)?(?:trasie\\s+)?objazd", I); private val BEZ_Z = Regex("bez\\s+zatrzyma[nń]|bez\\s+obsługi\\s+przystank", I); private val W_KIER = Regex("^(.+?)\\s+w kierunku\\s+(.+)\\z"); private val SAM = Regex("przystan\\p{L}*", I); private val PRZ = Regex("^przystanek\\s+", I)

        internal fun tresc(txt: String): Tresc { val t = odstepy(txt).replace("**", "").replace(WS, " ").replace(SKR, "$1 "); val e = Tresc(); fun MatchResult.g(i: Int) = groups[i]?.value
            ZAMK.findAll(t).forEach { e.zamkniete.add(it.groupValues[1]) }; KIER.find(t)?.let { e.kierunek = it.groupValues[1].replace(CUDZ2, "") }
            val a = R1.find(t); val b = if (a == null) R2.find(t) else null; val c = if (a == null && b == null) R3.find(t) else null; val d = if (a == null && b == null && c == null) R4.find(t) else null; val f = if (a == null && b == null && c == null && d == null) R5.find(t) else null; val g = if (a == null && b == null && c == null && d == null && f == null) R6.find(t) else null
            if (a != null) { e.od = a.g(1); e.dokad = a.g(2); a.g(3)?.let { e.wszystkie = !it.startsWith("bez") }; e.przez = lista(a.groupValues[4].replace(UL3, "")) }
            else if (b != null) { e.od = b.g(1); e.przez = lista(b.groupValues[2].replace(UL2, "")); e.powrot = b.g(3) }
            else if (c != null) { e.od = c.groupValues[1] + (c.g(2)?.let { " $it" } ?: ""); e.przez = c.groupValues[3].replace(NAW, " ").split(KRESKA).map { it.replace(UL4, "").trim() }.filter { it.isNotEmpty() }; e.powrot = e.przez.lastOrNull(); e.bezDodanych = true }
            else if (d != null) { d.groupValues[1].split(UKOSNIK).let { if (it.size == 2) e.odX = it[0] to it[1] }; e.od = d.groupValues[1].replace(UKOSNIK, " "); e.przez = lista(d.groupValues[2].replace(UL2, "")); val x = d.g(3); if (!x.isNullOrEmpty()) e.dokad = x else e.powrot = e.przez.lastOrNull() }
            else if (f != null) { e.przez = lista(f.groupValues[1].replace(UL2, "").replace(Regex("^…+"), "")); e.od = e.przez.firstOrNull(); e.powrot = e.przez.lastOrNull() }
            else if (g != null) { e.od = g.g(1); e.dokad = g.g(2); e.przez = lista(g.groupValues[3].replace(UL2, "")) }
            PRZERWA.find(t)?.let { e.przerwa = it.groupValues[1] to it.groupValues[2] }; SKROT.find(t)?.let { e.skrocona = it.groupValues[1] to it.groupValues[2] }; if (e.kierunek.isNullOrEmpty()) WAW.find(t)?.let { e.kierunek = it.groupValues[1].trim() }
            val p = ArrayList<String>(); POMIN.forEach { re -> re.findAll(t).forEach { p.addAll(lista(it.groupValues[1])) } }; val z = ArrayList<String>(); ZAST.forEach { re -> re.findAll(t).forEach { z.addAll(lista(it.groupValues[1])) } }
            if (WSZ.containsMatchIn(t)) e.wszystkie = true; if (BEZ_Z.containsMatchIn(t)) e.wszystkie = false
            val q = p.map { x -> W_KIER.find(x)?.let { k -> if (e.kierunek.isNullOrEmpty()) e.kierunek = k.groupValues[2].replace(Regex("[„”\"*]"), "").trim(); k.groupValues[1] } ?: x }.filter { !SAM.matches(it.trim()) }
            val cl = { x: String -> x.replace(PRZ, "").replace("(n/ż)", "").replace(CUDZ2, "").replace(WS, " ").trim() }; e.pomin = q.map { cl(it) }.distinct().filter { it.isNotEmpty() }; e.zastepcze = z.map { cl(it) }.distinct().filter { it.isNotEmpty() }; return e }

        // ---------- Berlin (BVG, po niemiecku) ----------
        internal fun czescDe(t: String, n: String): String { val re = Regex("(?<![A-Za-z0-9_+])" + Regex.escape(n) + "(?![A-Za-z0-9_])"); val l = t.split('\n'); val m = l.filter { re.containsMatchIn(it) }; return m.ifEmpty { l }.joinToString("\n") }
        private val D_CL = Regex("^(?:der |die |dem |den )?(?:Haltestelle |Hst\\.? |Bahnhof )", I); private val D_K = Regex("[\\s.]+\\z"); private val D_L = Regex("\\s*,\\s*|\\s+und\\s+"); private val D_Z = Regex("\\n|(?<=[a-zäöüß)])\\.\\s+(?=[A-ZÄÖÜ])"); private val D_POM = Regex("Ersatzverkehr|Shuttle|Nutzen Sie|Alternative|statt|anstelle", I); private val D_OBU = Regex("beide[n]? Richtung", I)
        private val D_KIER = Regex("Richtung\\s+(.+?)(?=\\s+(?:von|zwischen|ab|bis|nicht|fährt|fahren|hält|halten|wird|werden|kein|über|via)(?![A-Za-z0-9_])|\\s*[:.,;]|\\s+Umleitung|\\z)"); private val D_UM = Regex("Umleitung|umgeleitet", I); private val D_VON = Regex("(?<!aufgrund\\s|infolge\\s|wegen\\s)(?<![A-Za-z0-9_])von\\s+(?!dort(?![A-Za-z0-9_])|Bauarbeiten(?![A-Za-z0-9_]))([^.:;]+?)\\s+bis\\s+([^.:;]+?)(?:\\s+via\\s+(.+?))?\\.?\\z")
        private val D_ZW = Regex("zwischen\\s+([^↔]+?)\\s*↔\\s*([^↔]+?)(?=\\s+(?:via|wegen|aufgrund|und weiter)(?![A-Za-z0-9_])|[.;]|\\z)"); private val D_KU = Regex("fährt\\s+(?:nur\\s+)?zwischen\\s+([^↔]+?)\\s*↔\\s*([^↔]+?)(?=\\s+(?:und weiter|wegen|aufgrund)(?![A-Za-z0-9_])|[.;]|\\z)"); private val D_VIA = Regex("(?<![A-Za-z0-9_])[Vv]ia\\s+(.+?)\\.?\\z"); private val D_WEITER = Regex("\\s+und weiter.*\\z"); private val D_PKT = Regex("^•\\s*")
        private val D_SK = listOf(Regex("Haltestellen?\\s+(.+?)\\s+(?:entfällt|entfallen|wird nicht (?:bedient|angefahren)|werden nicht (?:bedient|angefahren))"), Regex("(?:hält|halten)(?![A-Za-z0-9_]).*?(?<![A-Za-z0-9_])nicht\\s+(?:mehr\\s+)?(?:im Bahnhof|an der Haltestelle|in der Haltestelle|an|in)\\s+(.+?)\\z"))
        internal fun trescDe(txt: String, al: Alert): Tresc { val e = Tresc(); val cl = { x: String? -> (x ?: "").replace(D_CL, "").replace(D_K, "").trim() }; val lst = { x: String -> x.split(D_L).map { cl(it) }.filter { it.isNotEmpty() } }; val strz = { t: String -> t.count { it == '↔' } }; val sk = ArrayList<String>(); val kind = al.rodzaj ?: ""
            val czysty = Regex("^Umleitung(?![A-Za-z0-9_])").containsMatchIn(kind) && !Regex("Ersatzverkehr|Unterbrechung").containsMatchIn(kind)
            odstepy(txt).replace("**", "").replace("[", "").replace("]", "").split(D_Z).map { it.replace(WS, " ").replace(D_PKT, "").trim() }.filter { it.isNotEmpty() }.forEach { t -> if (D_POM.containsMatchIn(t)) return@forEach
                if (e.kierunek.isNullOrEmpty() && !D_OBU.containsMatchIn(t)) D_KIER.find(t)?.let { e.kierunek = cl(it.groupValues[1]) }; val um = D_UM.containsMatchIn(t); val m1 = if (e.od.isNullOrEmpty() && um) D_VON.find(t) else null; val m2 = if (m1 == null && e.od.isNullOrEmpty() && um) D_ZW.find(t)?.takeIf { strz(t) == 1 } else null
                if (m1 != null) { e.od = cl(m1.groupValues[1]); e.dokad = cl(m1.groupValues[2].replace(D_WEITER, "")); m1.groups[3]?.value?.takeIf { it.isNotEmpty() }?.let { e.przez = lst(it) } } else if (m2 != null) { e.od = cl(m2.groupValues[1]); e.dokad = cl(m2.groupValues[2]) }
                else if (e.skrocona == null && !um && strz(t) == 1 && "und weiter" !in t) D_KU.find(t)?.let { e.skrocona = cl(it.groupValues[1]) to cl(it.groupValues[2]) }
                if (um && e.przez.isEmpty()) D_VIA.find(t)?.let { e.przez = lst(it.groupValues[1]) }; D_SK.forEach { re -> re.findAll(t).forEach { sk.addAll(lst(it.groupValues[1])) } } }
            val od = al.odcinek; if (e.od.isNullOrEmpty() && czysty && !od.isNullOrEmpty() && strz(od) == 1) { val (a, b) = od.replace("\u200b", "").split('↔'); e.od = cl(a); e.dokad = cl(b) }
            if (Regex("Kein Halt", I).containsMatchIn(kind) && !al.stacja.isNullOrEmpty() && sk.isEmpty()) sk.add(cl(al.stacja.replace("\u200b", ""))); e.pomin = sk; if (e.od.isNullOrEmpty()) e.od = null; if (e.dokad.isNullOrEmpty()) e.dokad = null; if (e.kierunek.isNullOrEmpty()) e.kierunek = null; return e }

        // ---------- Praga (PID, po czesku) ----------
        private const val CZ = "A-ZÁČĎÉĚÍŇÓŘŠŤÚŮÝŽ"
        private fun blokCs(hd: String) = Regex("(?:^|\\n|\\.\\s)\\s*(?:•\\s*)?$hd\\s*(?:se\\s+)?(?:zastávk[ay]\\s+)?:?\\s*([\\s\\S]*?)(?=\\n\\s*(?:•\\s*)?(?:Ruší|Zřizuje|Zavádí|Přesouvá|Opatření|Během|Linky?\\s|\\d{3}(?![A-Za-z0-9_]))|•\\s*(?:Ruší|Zřizuje|Zavádí|Přesouvá)|\\n\\s*\\n|\\z)")
        private val CS_R = blokCs("Ruší\\s+se"); private val CS_Z = blokCs("(?:Zřizuje|Zavádí)\\s+se"); private val CS_W = Regex("\\n|•"); private val CS_N = Regex("\\(.*?\\)"); private val CS_S = Regex("\\s+ve směru.*\\z"); private val CS_P = Regex("\\s*,\\s+(?=[$CZ])|\\s+a\\s+(?=[$CZ])"); private val CS_O = Regex("\\s+[–-]\\s+|\\s+v\\s+(?:ulici|pravidelné|prostoru)|,\\s*a to(?![A-Za-z0-9_])|:"); private val CS_T = Regex("^zastávk[ay]\\s+"); private val CS_I = Regex("^[${CZ}0-9]")
        private val CS_KIER = Regex("ve směru\\s+(?:ulice\\s+)?(.+?)(?=\\s+(?:je|jsou|se|do)\\s|[,.;)]|\\z)"); private val CS_1 = Regex("do zastávky\\s+(.+?)\\s+beze změny,?\\s+dále po odklonové trase\\s+(?:přes\\s+(.+?)\\s+)?do zastávky\\s+(.+?)(?=\\s+a\\s+dále|[,.;]|\\z)"); private val CS_2 = Regex("[Vv] úseku\\s+(.+?)\\s+[–-]\\s+(.+?)\\s+(?:jsou|je)\\s+link[ay]?\\s+veden[aáy]?\\s+po odklonové trase")
        private val CS_3 = Regex("mezi zastávkami\\s+(.+?)\\s+a\\s+(.+?)\\s+(?:je|jsou)\\s+link[ay]?\\s+veden[aáy]?\\s+(?:po odklonové trase|odklonem)(?:\\s+(?:přes|ulicemi)\\s+(.+?))?(?=[.;]|\\z)"); private val CS_A = Regex("\\s*,\\s*|\\s+a\\s+")
        internal fun trescCs(txt: String): Tresc { val raw = odstepy(txt).replace("**", "").replace(Regex("[„“”\"]"), ""); val e = Tresc()
            fun poz(re: Regex): List<String> { val o = ArrayList<String>(); re.findAll(raw).forEach { q -> q.groupValues[1].split(CS_W).forEach { l0 -> val l = l0.replace(CS_N, "").replaceFirst(CS_S, "").trim(); if (l.isNotEmpty()) l.split(CS_P).forEach { x0 -> val x = x0.split(CS_O)[0].replace(CS_T, "").replace(D_K, "").trim(); if (x.isNotEmpty() && x.length < 60 && CS_I.containsMatchIn(x)) o.add(x) } } }; return o }
            e.pomin = poz(CS_R); e.zastepcze = poz(CS_Z); val t = raw.replace(WS, " "); CS_KIER.find(t)?.let { e.kierunek = it.groupValues[1].trim() }; val a = CS_1.find(t); val b = if (a == null) CS_2.find(t) else null; val c = if (a == null && b == null) CS_3.find(t) else null
            if (a != null) { e.od = a.groupValues[1]; e.dokad = a.groupValues[3]; a.groups[2]?.value?.let { e.przez = it.split(CS_A) } } else if (b != null) { e.od = b.groupValues[1]; e.dokad = b.groupValues[2] } else if (c != null) { e.od = c.groupValues[1]; e.dokad = c.groupValues[2]; c.groups[3]?.value?.let { e.przez = it.split(CS_A) } }
            return e }

        // ---------- odwołane kursy ----------
        private val O_ZD = Regex("(?<=[.!?])\\s+(?=\\p{Lu})|\\n"); private val O_SL = Regex("odwoła|zawieszon|nie zostan\\p{L}* zrealizowan|nie odjedzie|nie wyjedzie|entfällt|entfallen|fällt aus|fallen aus|zrušen|nepojede", I); private val O_G = Regex("(?<![\\d:])(\\d{1,2})[:.](\\d{2})(?!\\d)")
        private val O_SK = Regex("(?<![A-Za-z0-9_])(?:z|ze|od|ab|von|z?\\s*kra[ńn]ca|z\\s+p[ęe]tli|z\\s+przystanku|ze\\s+zast[áa]vky|z\\s+zast[áa]vky)\\s+(?:kra[ńn]ca\\s+|p[ęe]tli\\s+|przystanku\\s+|zast[áa]vky\\s+|Haltestelle\\s+)?((?:\\p{Lu}|\\d)[\\p{L}\\d .'’\\-/]*?)(?=\\s+(?:z\\s+godz|o\\s+godz|godz|w\\s+godz|um\\s|v\\s|o\\s+\\d|\\d{1,2}[:.]\\d{2})|[,;:(]|\\z)"); private val O_NR = Regex("^(.*\\S)\\s+(\\d{2})\\z")
        internal fun odwolania(tx: String): List<Odwolanie> = odstepy(tx).replace(Regex("\\*\\*|__"), "").replace(WS, " ").split(O_ZD).mapNotNull { z -> if (!O_SL.containsMatchIn(z)) return@mapNotNull null; val m = O_G.findAll(z).map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.filter { it < 1740 }.toList(); if (m.isEmpty()) return@mapNotNull null
            var s = O_SK.find(z)?.groupValues?.get(1)?.trim() ?: ""; var n = ""; O_NR.find(s)?.let { s = it.groupValues[1]; n = it.groupValues[2] }; Odwolanie(s, n, m) }
    }
}
