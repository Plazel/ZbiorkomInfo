package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader

/** Wynik wyszukiwania: linia albo przystanek (także słupek; town – miasto Trójmiasta przy powtarzającej się nazwie). */
class Hit(val route: Route?, val stop: String?, val pole: String?, val town: String?, val score: Double)

/** Wyszukiwarka linii i przystanków miasta. */
class Search(val bo: Boards) {
    private val lines = bo.ix.routes.filter { inCity(it, bo.city) }
    private class S(val n: String, val f: String, val towns: List<String>)
    private val stops: List<S> by lazy { bo.stopNames.map { n -> S(n, fold(n), bo.stopsNamed(n).filter { it.area in StopSel.TRI3 && !it.rail }.map { it.area }.distinct().sorted()) } }

    fun find(q: String, onlyStops: Boolean = false, limit: Int = 40): List<Hit> {
        val raw = q.trim(); if (raw.isEmpty()) return emptyList(); val f = fold(raw); val out = ArrayList<Hit>()
        if (!onlyStops) lines.forEach { r -> val n = r.n.lowercase(); if (n == f) out.add(Hit(r, null, null, null, 1.0)) else if (n.startsWith(f)) out.add(Hit(r, null, null, null, 2 + n.length / 100.0)) }
        val pm = POLE.find(raw); val pn = pm?.let { fold(it.groupValues[1].trim()) }; val pp = pm?.groupValues?.get(2)
        stops.forEach { s ->
            if (pn != null && s.f.startsWith(pn)) poles(s).filter { it.startsWith(pp!!) || it.removePrefix("0") == pp }.forEach { out.add(Hit(null, s.n, it, null, 2.5 + s.n.length / 1000.0)) }
            else if (pn == null && s.f == f) poles(s).forEach { out.add(Hit(null, s.n, it, null, 3.5)) }
            if (f.length < 2 && f[0].isDigit()) return@forEach
            val sc = if (s.f.startsWith(f)) 3.0 else if (s.f.split(SEP).any { it.startsWith(f) }) 4.0 else if (s.f.contains(f)) 5.0 else return@forEach
            if (bo.city == "all" && s.towns.size > 1) s.towns.forEach { out.add(Hit(null, s.n, null, it, sc + s.n.length / 1000.0)) } else out.add(Hit(null, s.n, null, null, sc + s.n.length / 1000.0))
        }
        return out.sortedBy { it.score }.take(limit)
    }
    private fun poles(s: S) = bo.poles(StopSel(s.n, bo.city))

    /** najbliższe przystanki: nazwa, odległość w metrach */
    fun near(la: Double, lo: Double, max: Double = 5000.0, n: Int = 12): List<Pair<StopSel, Int>> {
        val best = LinkedHashMap<String, Pair<StopSel, Double>>(); val areas = areasOf(bo.city, lines)
        bo.ix.stops.values.forEach { s -> if (s.lat == 0.0 || s.area.isNotEmpty() && s.area !in areas || s.name !in bo.stopNames) return@forEach; val d = distM(la, lo, s.lat, s.lon); if (d > max) return@forEach
            val o = best[s.name]; if (o == null || d < o.second) best[s.name] = StopSel(s.name, bo.city, town = if (bo.city == "all" && s.area in StopSel.TRI3) s.area else null) to d }
        return best.values.sortedBy { it.second }.take(n).map { it.first to Math.round(it.second).toInt() }
    }

    companion object {
        private val POLE = Regex("^(.*\\D)\\s+(\\d{1,3}[a-zA-Z]?)$"); private val SEP = Regex("[\\s\\-–/.,]+")
        fun areasOf(city: String, lines: List<Route>): Set<String> { val a = lines.flatMap { it.cities }.toHashSet(); if ("gda" in a || "gdy" in a || "sop" in a) a.add("oth"); if ("km" in a) a.add("kmx"); if ("krk" in a) a.add("krkx"); if ("prg" in a) a.add("prgx"); return a }
        /** odległość do najbliższego przystanku każdego miasta z data/miasta.json (bez kolei; siatka co ok. 350 m) */
        private fun miasta(b: ByteArray, la: Double, lo: Double): Map<String, Double> { val o = HashMap<String, Double>(); val cz = Math.cos(la * Math.PI / 180) * 111320; var q = 200.0
            val r = JsonReader(b.inputStream().reader()); r.beginObject()
            while (r.hasNext()) when (r.nextName()) {
                "q" -> q = r.nextDouble()
                "c" -> { r.beginObject()
                    while (r.hasNext()) { val k = r.nextName().let { if (it == "kmx") "km" else it }; if (k != "oth" && k !in Cities.names) { r.skipValue(); continue }; var bd = o[k] ?: 1e12; r.beginObject()
                        while (r.hasNext()) { val y = r.nextName().toDouble() / q; var x = 0; r.nextString().split(' ').forEach { x += it.toInt(); bd = minOf(bd, Math.hypot((x / q - lo) * cz, (y - la) * 110540)) } }
                        r.endObject(); o[k] = bd }
                    r.endObject() }
                else -> r.skipValue()
            }
            return o }
        /** miasto według położenia: kod i odległość do najbliższego przystanku */
        fun cityAt(b: ByteArray, la: Double, lo: Double): Pair<String, Double>? = najblizsze(miasta(b, la, lo))
        /** okolice Trójmiasta – najbliższe z trzech miast */
        private fun najblizsze(o: Map<String, Double>) = o.minByOrNull { it.value }?.let { (k, d) -> (if (k == "oth") StopSel.TRI3.minByOrNull { o[it] ?: 1e12 } ?: "gda" else k) to d }
        /** inne miasto, w którym jest telefon – gdy przystanki wybranego miasta [city] nie są równie blisko; null – telefon jest w wybranym mieście albo daleko od każdego */
        fun otherCity(b: ByteArray, la: Double, lo: Double, city: String): String? { val o = miasta(b, la, lo); val (c, d) = najblizsze(o) ?: return null; val own = (if (city == "all") StopSel.TRI3 + "oth" else if (city in StopSel.TRI3) listOf(city, "oth") else listOf(city)).minOf { o[it] ?: 1e12 }; return c.takeIf { d < 3000 && c != city && own > d + 350 } }
    }
}
