package io.github.plazel.zbiorkominfo.core

/** Kolory linii i sekcje listy – te same reguły co na stronie (PALETTE, autoColors, sections). */
class Palette(val ix: Index) {
    private val auto: Map<String, String> by lazy(LazyThreadSafetyMode.PUBLICATION) { autoColors() }

    /** kolor linii (linie kolorowe i kolej); #rrggbb */
    fun of(r: Route): String = r.k ?: AREA[areaOf(r)]?.get(r.n) ?: auto[r.id] ?: byNumber(r.n)
    fun text(r: Route): String = if (r.kt != null && (r.f || r.t == "rail")) r.kt!! else "#fff"
    fun autoOf(r: Route) = auto[r.id]

    private fun byNumber(n: String): String { TRI[n]?.let { return it }; var h = 0L; n.codePoints().forEach { c -> h = (h * 31 + (if (c > 0xffff) Character.highSurrogate(c).code else c)) and 0xffffffffL }; return EXTRA[(h % EXTRA.size).toInt()] }

    private fun autoColors(): Map<String, String> {
        val groups = LinkedHashMap<String, ArrayList<Route>>(); val out = HashMap<String, String>()
        ix.routes.forEach { r -> val a = areaOf(r); if (!r.f || r.k != null || r.t == "night" || a == "tri" || AREA[a]?.containsKey(r.n) == true) return@forEach; groups.getOrPut(a + "|" + (r.cat ?: r.t)) { ArrayList() }.add(r) }
        if (groups.isEmpty()) return out
        val pos = HashMap<String, DoubleArray>()
        groups.forEach { (gk, l) ->
            val ga = gk.substringBefore('|') + "|"; l.sortWith { a, b -> Natural.compare(a.n, b.n) }
            val n = l.size; val o = IntArray(n * n); val at = HashMap<String, ArrayList<Int>>()
            l.forEachIndexed { i, r -> r.sn.toSet().forEach { at.getOrPut(it) { ArrayList() }.add(i) } }
            at.values.forEach { a -> for (x in a.indices) for (y in x + 1 until a.size) { o[a[x] * n + a[y]]++; o[a[y] * n + a[x]]++ } }
            val grp = ArrayList<List<Int>>(); for (i in 0 until n) grp.add(listOf(i))
            val f = DoubleArray(n * n); var cap = (n + PAL.size - 1) / PAL.size
            if (n > PAL.size) {
                if (pos.isEmpty()) ORDER(ix).forEach { s -> val k = s.area.removeSuffix("x") + "|" + s.name; if (k !in pos) pos[k] = doubleArrayOf(s.lon, s.lat) }
                val cen = l.map { r -> var x = 0.0; var y = 0.0; var m = 0; r.sn.forEach { nm -> pos[ga + nm]?.let { x += it[0]; y += it[1]; m++ } }; if (m > 0) doubleArrayOf(x / m, y / m) else null }
                for (i in 0 until n) for (j in i + 1 until n) { val a = cen[i]; val b = cen[j]; val v = if (j - i == 1) -1.0 else if (a != null && b != null) Math.hypot(a[0] - b[0], (a[1] - b[1]) * .6) else 1e9; f[i * n + j] = v; f[j * n + i] = v }
            }
            var adj = false
            while (grp.size > PAL.size) {
                var bi = -1; var bj = -1; var bv = -1; var fi = -1; var fj = -1; var fv = -2.0
                for (i in grp.indices) { val gi = grp[i]; val a = gi[0] * n; for (j in i + 1 until grp.size) { val gj = grp[j]; val q = a + gj[0]; if (gi.size + gj.size > cap) continue; var d = f[q]; if (d < 0 && !adj) continue; val v = o[q]
                    if (v >= 2) { if (v > bv) { bv = v; bi = i; bj = j } } else { if (d == 1e9) d = 0.0; if (d > fv) { fv = d; fi = i; fj = j } } } }
                if (bi < 0) { bi = fi; bj = fj }
                if (bi < 0) { if (cap < n) cap++ else adj = true; continue }
                val a = grp[bi][0]; val b = grp[bj][0]
                for (k in 0 until n) { if (o[b * n + k] > o[a * n + k]) { o[a * n + k] = o[b * n + k]; o[k * n + a] = o[b * n + k] }; if (f[b * n + k] < f[a * n + k]) { f[a * n + k] = f[b * n + k]; f[k * n + a] = f[b * n + k] } }
                grp[bi] = grp[bi] + grp[bj]; grp.removeAt(bj)
            }
            grp.sortBy { it.min() }; grp.forEachIndexed { ci, g -> g.forEach { out[l[it].id] = PAL[ci % PAL.size] } }
        }
        return out
    }

    companion object {
        /** słupki w kolejności pliku – pierwszy o danej nazwie daje położenie */
        private fun ORDER(ix: Index) = ix.order.mapNotNull { ix.stops[it] }
        private val TRI = mapOf("4" to "#2e9d48", "7" to "#6d4c41", "127" to "#bf360c", "141" to "#2e7d32", "147" to "#ad1457", "26" to "#7b1fa2", "27" to "#00897b", "137" to "#ef6c00", "190" to "#5c6bc0", "R" to "#8b1a1a", "S1" to "#1f9a3e", "S2" to "#d7263d", "S22" to "#d7263d", "R3" to "#b1120f", "RE3" to "#b1120f", "R11" to "#aec812", "R12" to "#f4a84a", "RE7" to "#ec7e05", "R31" to "#0e9bd3", "RE31" to "#0e9bd3", "194" to "#00838f", "2" to "#2e9d48", "3" to "#f07c00", "6" to "#d7263d", "8" to "#3a5fbf", "9" to "#5a2d82", "10" to "#0a8f8f", "11" to "#c2185b", "12" to "#0b6fa8",
            "148" to "#9e7b00", "154" to "#1565c0", "199" to "#b71c1c", "213" to "#6a1b9a", "295" to "#00838f", "T8" to "#3a5fbf", "M32" to "#bf360c")
        private val EXTRA = listOf("#e4572e", "#2a6fdb", "#3c9d3c", "#9c27b0", "#00838f", "#ef6c00", "#5c6bc0", "#c0392b", "#16a085", "#8e44ad", "#d35400", "#2c7a7b")
        private val AREA = mapOf("ns" to mapOf("7" to "#ef6c00", "23" to "#ef6c00", "41" to "#2a6fdb"))
        private val PAL = listOf("#d7263d", "#2e9d48", "#1f5fbf", "#f07c00", "#7b2d8e", "#0a8f8f", "#c2185b", "#6d4c41", "#7c8a0e", "#1a237e", "#8b1a1a", "#b8860b")
    }
}

class Section(val name: String, val icon: String, val lines: List<Route>)

object Sections {
    private val LETTER = Regex("^[A-Z]$"); private val XN = Regex("^X\\d+$"); private val WEXP = Regex("^(E-?\\d+|[45]\\d\\d)$"); private val EN = Regex("^E\\d+$")
    private val WORD = Regex("^\\p{Lu}\\p{Ll}{3,}$"); private val CN = Regex("^C\\d+$"); private val LN = Regex("^L-?\\d+$")
    private val GM = Regex("^(M\\d+|AP\\d*)$"); private val G8 = Regex("^(8[0-7]\\d|880)$"); private val SZ = Regex("^Sz\\d+$")
    private val SEAS = Regex("^(C\\d+|3\\d\\d|6\\d|6\\d\\d)$"); private val N9 = Regex("^9\\d\\d?$"); private val N7 = Regex("^7\\d\\d$"); private val SN = Regex("^S\\d.*"); private val SLOWO = Regex("^\\p{Lu}\\p{Ll}{3,}")
    private val TRI = setOf("gda", "sop", "gdy", "all")

    fun express(r: Route, c: String) = r.t in setOf("bus", "repl") && (c in TRI + "wro" && LETTER.matches(r.n) || c in setOf("ham", "ber") && XN.matches(r.n) || c == "waw" && WEXP.matches(r.n) || c == "brn" && EN.matches(r.n))

    /** nazwa symbolu rodzaju pojazdu */
    fun icon(r: Route, c: String): String = when { r.cat == "ferry" || r.cat == "metro" || r.cat == "cable" -> r.cat; r.nt -> "nighttram"; express(r, c) -> "exp"; r.t in setOf("tram", "trol", "bus", "night", "rail", "repl") -> r.t; else -> "bus" }

    /** kolejność znaków linii przy krańcach: jak na liście linii – rodzaje po kolei, SKM i S-Bahn przed innymi pociągami, numery rosnąco. W Krynicy i Nowym Sączu sekcje są według przewoźników, czego przy krańcu nie widać –
     *  autobusy razem, po numerach (na stronie lineOrd). Linie, których nie ma na liście – na końcu, po numerach. */
    fun kolejnosc(ix: Index, city: String): Comparator<Route> { val l = of(ix, city).flatMap { it.lines }
        fun gr(r: Route) = if (r.t == "rail") 2 else if (r.g == "n") 1 else 0
        fun slowo(r: Route) = if (SLOWO.containsMatchIn(r.n)) 1 else 0
        val k = if (city != "km" && city != "ns") l else l.withIndex().sortedWith { a, b -> val x = a.value; val y = b.value; (gr(x) - gr(y)).takeIf { it != 0 } ?: (if (gr(x) < 2) (slowo(x) - slowo(y)).takeIf { it != 0 } ?: Natural.compare(x.n, y.n) else 0).takeIf { it != 0 } ?: (a.index - b.index) }.map { it.value }
        val m = HashMap<String, Int>(); k.forEachIndexed { i, r -> m.putIfAbsent(r.id, i) }; return Comparator { a, b -> ((m[a.id] ?: 1000000) - (m[b.id] ?: 1000000)).takeIf { it != 0 } ?: Natural.compare(a.n, b.n) } }

    fun of(ix: Index, city: String): List<Section> {
        val rs = ix.routes.filter { inCity(it, city) }
        fun nRank(n: String) = when { WORD.matches(n) -> 4; n.first().isDigit() -> 2; city == "brn" -> 6; city == "muc" && n.length > 1 && n[0] == 'E' && n[1].isDigit() -> 6; n == "R" -> 1; else -> 0 }
        fun by(f: (Route) -> Boolean) = rs.filter(f).sortedWith(compareBy<Route> { if (it.t == "rail" && SN.matches(it.n)) -1 else 0 }.thenBy { nRank(it.n) }.thenComparator { a, b -> Natural.compare(a.n, b.n) })
        val l = when (city) {
            "km" -> listOf(Section("Komunikacja Gminy Muszyna", "bus", by { it.op.startsWith("Zapopradzie") }), Section("Komunikacja Gminy Krynica-Zdrój", "bus", by { it.op.startsWith("MPGK") }),
                Section("Przewoźnicy prywatni", "bus", by { it.cat == "priv" }), Section("Autobusy transgraniczne", "bus", by { it.cat == "xb" }), Section("Kolej", "rail", by { it.t == "rail" }))
            "ns" -> listOf(Section("Autobusy", "bus", by { it.g == "m" || it.g == "p" }), Section("Linie nocne", "night", by { it.g == "n" }), Section("Komunikacja Gminy Podegrodzie", "bus", by { it.op == "Gmina Podegrodzie" }),
                Section("Przewoźnicy prywatni", "bus", by { it.cat == "priv" }), Section("Kolej", "rail", by { it.t == "rail" }))
            else -> {
                val tri = city in TRI; val bt = setOf("bus", "trol", "repl")
                val own = rs.filter { r -> r.t == "repl" && r.id.endsWith("E") && rs.any { it !== r && it.n == r.n && it.id + "E" == r.id } }.toSet()
                fun tk(r: Route): String {
                    val n = r.n
                    if (r in own) return "sub"; if (r.cat == "reg") return "reg"; if (r.cat == "ferry") return "ferry"
                    if (CN.matches(n) && (r.t in bt || r.t == "tram")) return "seas"
                    if (r.t !in bt) return r.t
                    if (city == "waw" && LN.matches(n)) return "local"
                    if (city == "gzm") { if (GM.matches(n)) return "metr"; if (G8.matches(n)) return "exp"; if (SZ.matches(n)) return "local" }
                    if (city in setOf("ham", "ber", "muc", "ffm", "kie") && XN.matches(n) || city == "wro" && LETTER.matches(n) || city == "waw" && WEXP.matches(n) || city == "brn" && EN.matches(n)) return "exp"
                    if (!tri) return r.t
                    if (LETTER.matches(n)) return "exp"; if (SEAS.matches(n)) return "seas"
                    if (N9.matches(n) || N7.matches(n) && r.op != "ZKM Gdynia") return "repl"
                    return r.t
                }
                val k = rs.associateWith(::tk)
                listOf(
                    Section("Tramwaje", "tram", by { k[it] == "tram" }), Section("Trolejbusy", "trol", by { k[it] == "trol" }), Section("Autobusy", "bus", by { k[it] == "bus" }), Section("Linie metropolitalne", "bus", by { k[it] == "metr" }),
                    Section(if (city == "gzm") "Linie przyspieszone" else "Autobusy pospieszne", "exp", by { k[it] == "exp" }), Section(if (city == "gzm") "Linie szkolne" else "Linie lokalne", "bus", by { k[it] == "local" }),
                    Section("Linie zastępcze i specjalne", "repl", by { k[it] == "repl" || k[it] == "seas" }), Section("Linie nocne", if (rs.any { it.t == "night" && it.nt }) "nightmix" else "night", by { it.t == "night" }),
                    Section("Linie regionalne", "bus", by { it.cat == "reg" }), Section("Promy", "ferry", by { it.cat == "ferry" }), Section("Metro", "metro", by { it.cat == "metro" }), Section("Kolej linowa", "cable", by { it.cat == "cable" }),
                    Section("Kolej", "rail", by { it.t == "rail" && it.cat !in setOf("metro", "cable", "reg") }))
            }
        }
        return l.filter { it.lines.isNotEmpty() }
    }
}

object Cities {
    /** kod → nazwa, nazwa z przyimkiem */
    val names: Map<String, Pair<String, String>> = linkedMapOf("gda" to ("Gdańsk" to "w Gdańsku"), "sop" to ("Sopot" to "w Sopocie"), "gdy" to ("Gdynia" to "w Gdyni"), "all" to ("Trójmiasto" to "w Trójmieście"), "ams" to ("Amsterdam" to "w Amsterdamie"), "haa" to ("Haga" to "w Hadze"), "osl" to ("Oslo" to "w Oslo"), "brg" to ("Bergen" to "w Bergen"), "brn" to ("Brno" to "w Brnie"), "ost" to ("Ostrawa" to "w Ostrawie"), "gzm" to ("Górnośląsko-Zagłębiowska Metropolia" to "w Górnośląsko-Zagłębiowskiej Metropolii"), "km" to ("Krynica-Zdrój i Muszyna" to "w Krynicy-Zdroju i Muszynie"), "byd" to ("Bydgoszcz" to "w Bydgoszczy"), "ns" to ("Nowy Sącz" to "w Nowym Sączu"), "poz" to ("Poznań" to "w Poznaniu"), "krk" to ("Kraków" to "w Krakowie"), "waw" to ("Warszawa" to "w Warszawie"), "wej" to ("Wejherowo" to "w Wejherowie"), "ldz" to ("Łódź" to "w Łodzi"), "fl" to ("Flensburg" to "we Flensburgu"), "prg" to ("Praga" to "w Pradze"), "ber" to ("Berlin" to "w Berlinie"), "ham" to ("Hamburg" to "w Hamburgu"), "wro" to ("Wrocław" to "we Wrocławiu"), "lub" to ("Lublin" to "w Lublinie"), "bts" to ("Bratysława" to "w Bratysławie"), "ffo" to ("Frankfurt nad Odrą" to "we Frankfurcie nad Odrą"), "muc" to ("Monachium" to "w Monachium"), "kol" to ("Kolonia" to "w Kolonii"), "kie" to ("Kilonia" to "w Kilonii"), "ffm" to ("Frankfurt nad Menem" to "we Frankfurcie nad Menem"))
    fun name(c: String) = names[c]?.first ?: c
}
