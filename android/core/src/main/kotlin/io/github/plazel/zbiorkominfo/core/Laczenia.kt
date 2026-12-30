package io.github.plazel.zbiorkominfo.core

import java.text.Collator
import java.util.Locale

/** Łączenia linii na liście: gotowe grupy miasta i własne (autoGroups, bigGroups, renderGroups na stronie). Linie podawane numerami, jak w zapisie konta. */
class Laczenia(private val ix: Index, private val city: String) {
    private val area = areaOfCity(city)
    /** linie według numeru: najpierw z tego obszaru */
    private val nr = HashMap<String, Route>().apply { ix.routes.forEach { if (areaOf(it) == area) put(it.n, it) }; ix.routes.forEach { if (areaOf(it) != area) putIfAbsent(it.n, it) } }
    private val zbiory = HashMap<String, Set<String>>()
    fun linia(n: String): Route? = nr[n]
    private fun wMiescie(n: String) = nr[n]?.let { inCity(it, city) } == true
    private fun sn(n: String) = synchronized(zbiory) { zbiory.getOrPut(n) { nr[n]?.sn?.toSet().orEmpty() } }
    /** liczba przystanków wspólnych dla wszystkich linii */
    fun wspolnych(l: List<String>): Int = l.map(::sn).let { s -> s.firstOrNull()?.count { x -> s.all { x in it } } ?: 0 }

    private fun koncowka(n: String) = if (n.length == 3 && n.all { it in '0'..'9' }) n.substring(1) else null
    private fun gotowe(): List<List<String>> {
        val by = LinkedHashMap<String, ArrayList<String>>(); ix.routes.forEach { r -> if (inCity(r, city) && r.t != "night") koncowka(r.n)?.let { by.getOrPut(r.op + "|" + it) { ArrayList() }.add(r.n) } }
        val v = by.entries.filter { it.value.size > 1 }.sortedWith { a, b -> Natural.compare(a.key, b.key) }.map { it.value.sorted() }.filter { it.joinToString("+") !in BEZ }.map { g -> if (g.joinToString("+") == "112+212+512") g - "512" else g }.filter { it.size > 1 && wspolnych(it) >= MIN }
        if (city in DUZE) { val st = (when (city) { "poz" -> listOf(listOf("12", "14", "15", "16")); "ham" -> listOf(listOf("U2", "U4")); else -> emptyList() }).map { g -> g.filter(::wMiescie) }.filter { it.size > 1 }; val juz = st.map { it.sorted() }.toSet(); return st + duze().filter { it.sorted() !in juz } }
        val st = STALE[city] ?: TRI
        return st.map { g -> g.filter(::wMiescie) }.filter { g -> g.size > 1 && (city == "km" || g.all { nr.getValue(it).t == "rail" } || wspolnych(g) >= MIN) } + v
    }

    /** duże miasta: linie jednego rodzaju z długim wspólnym odcinkiem – pary i trójki, każda linia najwyżej w dwóch grupach */
    private fun duze(): List<List<String>> {
        val rs = ix.routes.filter { inCity(it, city) && it.t != "night" && it.sn.size >= 4 }; val n = rs.size; val rodz = rs.map { when (it.t) { "tram" -> 't'; "rail" -> 'r'; else -> 'b' } }; val s = rs.map { it.sn.toSet() }; val min = mapOf('t' to 6, 'r' to 5, 'b' to 8)
        val at = LinkedHashMap<String, ArrayList<Int>>(); s.forEachIndexed { i, x -> x.forEach { at.getOrPut(it) { ArrayList() }.add(i) } }; val c = IntArray(n * n); at.values.forEach { a -> for (x in a.indices) for (y in x + 1 until a.size) if (rodz[a[x]] == rodz[a[y]]) c[a[x] * n + a[y]]++ }
        val pary = ArrayList<IntArray>(); for (i in 0 until n) for (j in i + 1 until n) { val q = c[i * n + j]; if (q >= min.getValue(rodz[i]) && q >= .35 * minOf(s[i].size, s[j].size)) pary.add(intArrayOf(i, j, q)) }; pary.sortBy { -it[2] }
        val uzyte = IntArray(n); val out = ArrayList<List<String>>(); val byly = HashSet<String>()
        fun dodaj(vararg g: Int) { val k = g.map { rs[it].n }.sortedWith(Natural); val kl = k.joinToString("+"); if (kl in byly) return; if (city == "fl") { val b = k.map { it.replace(AB, "") }; if (b.toSet().size < b.size) return }; if (g.any { uzyte[it] >= 2 }) return; byly.add(kl); g.forEach { uzyte[it]++ }; out.add(k) }
        pary.forEach { (i, j, q) -> if (uzyte[i] >= 2 || uzyte[j] >= 2) return@forEach; val cc = IntArray(n); s[i].forEach { x -> if (x in s[j]) at.getValue(x).forEach { cc[it]++ } }; var best = -1; var bc = 0
            for (k in 0 until n) { val w = cc[k]; if (w == 0 || k == i || k == j || rodz[k] != rodz[i]) continue; if (w >= min.getValue(rodz[i]) && w >= .6 * q && w > bc) { bc = w; best = k } }; if (best >= 0) dodaj(i, j, best); dodaj(i, j) }
        return out.take(40)
    }

    /** Łączenia do pokazania: gotowe razem z własnymi [moje], w jednym porządku, powtórzone raz. */
    fun lista(moje: List<Wlasne>): List<List<String>> { val m = moje.filter(::tutaj).map { it.l }.filter { it.size > 1 && it.all(::wMiescie) }.map { it.sortedWith(Natural) }; val pl = Collator.getInstance(Locale("pl"))
        fun rang(g: List<String>) = nr.getValue(g[0]).let { r -> if (r.t == "tram") 0 else if (r.t == "rail") 1 else if (g[0][0].let { it in 'A'..'Z' || it in 'a'..'z' }) 3 else 2 }
        fun num(n: String) = n.filter { it in '0'..'9' }.toIntOrNull() ?: 0
        return (gotowe().filter { !usuniete(it) }.map { it.sortedWith(Natural) } + m).distinct().sortedWith(compareBy<List<String>> { rang(it) }.thenBy { num(it[0]) }.thenComparator { a, b -> pl.compare(a[0], b[0]) }.thenBy { it.size }) }

    // ---- własne łączenia: miasto albo Trójmiasto razem
    val zakres = if (city in listOf("gda", "sop", "gdy", "all")) "tri" else city
    private fun usuniete(l: List<String>) = l.sorted().joinToString("+") in OFF[zakres].orEmpty()
    fun tutaj(w: Wlasne) = w.c == zakres && (w.u || !usuniete(w.l))
    fun moje(l: List<Wlasne>) = l.filter { w -> tutaj(w) && w.l.any(::wMiescie) }
    fun nowe(l: List<String>) = Wlasne(zakres, l, usuniete(l))
    fun jest(l: List<Wlasne>, g: List<String>) = l.any { tutaj(it) && it.l.sorted() == g.sorted() }

    /** linie do dodania do [juz] wybranych – najpierw te z największą liczbą wspólnych przystanków */
    fun pasujace(juz: List<String>): List<Pair<Route, Int>> { val r = nr.values.filter { it.n !in juz && wMiescie(it.n) }; return if (juz.isEmpty()) emptyList() else r.map { it to wspolnych(juz + it.n) }.filter { it.second >= 2 }.sortedWith(compareBy<Pair<Route, Int>> { -it.second }.thenComparator { a, b -> Natural.compare(a.first.n, b.first.n) }) }
    /** „3+8” wpisane w wyszukiwarce: numery znalezionych linii, gdy jest ich co najmniej dwie */
    fun zTekstu(t: String): List<Route>? = if ('+' !in t) null else t.split('+').map { it.trim().uppercase() }.filter { it in nr }.distinct().takeIf { it.size > 1 }?.map { nr.getValue(it) }

    /** czy wszystkie linie jadą razem w tę samą stronę przez co najmniej [MIN] przystanków – gotowe łączenie bez tego nie jest pokazywane */
    fun dobre(p: Polaczone, ile: Int) = p.kierunki.any { it.linie.size >= ile && it.przystanki.size >= MIN }
    /** linie, których kursy jadą z przystanku a do b; [linia] – rozkład linii albo null, gdy nie dało się go wczytać */
    fun miedzy(a: String, b: String, tt: Timetable, linia: (Route) -> Line?): List<Route> = ix.routes.filter { inCity(it, city) }.filter { r -> r.allStops.let { a in it && b in it } && linia(r)?.dirs?.any { d -> d.pats.any { p -> val i = p.indexOfFirst { tt.name(d, it) == a }; i >= 0 && (i + 1 until p.size).any { tt.name(d, p[it]) == b } } } == true }.sortedWith { x, y -> Natural.compare(x.n, y.n) }.distinctBy { it.n }

    /** własne łączenie: [c] – miasto (tri – Trójmiasto), [u] – dodane mimo wyłączenia z gotowych */
    data class Wlasne(val c: String, val l: List<String>, val u: Boolean = false)
    companion object { const val MIN = 5; private val AB = Regex("\\s*[AB]$"); private val BEZ = setOf("156+256", "110+210", "127+227"); private val OFF = mapOf("tri" to listOf("2+6"))
        private val DUZE = setOf("poz", "krk", "waw", "wej", "ldz", "fl", "prg", "ber", "ham", "wro", "lub", "bts", "gzm", "ams", "haa", "osl", "brg", "brn", "ost", "ffo", "muc", "kol", "kie", "ffm")
        private fun g(t: String) = t.split(' ').map { it.split('+') }
        private val STALE = mapOf("km" to g("10+11+13+14+15+16+17+6+7+8+9 13+14+15 11+16+17 11+12+16 6+7+8+9 K7+K7P P30+TLK+K7+K7P"), "ns" to g("K7+K7P 7+23 14+15 11+24+49 11+43 43+47 25+30 25+27+30 26+37 1+26+37 19+33 19+21+22+33 5+45 2+40 7+28 23+28"), "byd" to g("3+5+10 7+11 3+5+7+10+11 2+11 4+6 69+83+89 61+71 71+77 81+82 62+90 52+59+60 57+80 95+97"))
        private val TRI = g("3+6+7 2+4+11 2+4 2+3+4+6+7+11 10+12 8+9 7+10 S2+R11 M32+132 117+144 169+171+179 S+21+31 S+21 255+256 N4+N14 N6+N16") }
}
