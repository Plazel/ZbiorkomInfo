package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Pojazd na mapie. t0 – minuta początku kursu od dzisiejszej północy (gdy znana), delay – sekundy, est – położenie z rozkładu. */
class Vehicle(val id: String, val label: String, val line: String, val head: String, val lat: Double, val lon: Double, val bearing: Double?, val ts: Long, val delay: Int? = null, val t0: Double? = null,
    val brigade: String = "", val model: String = "", val est: Boolean = false, val run: Run? = null, val route: Route? = null, val up: List<Triple<String, Double, Int?>> = emptyList(), val tid: String = "", /** numer przystanku, przy którym jest (at) albo do którego jedzie, podany przez przewoźnika */ val si: Int? = null, val at: Boolean = false) {
    /** sam numer brygady („6/3” → „3”) */ val brNr get() = brigade.substringAfterLast('/').trimStart('0')
}

internal fun JsonObject.s(k: String): String? = get(k)?.takeIf { it.isJsonPrimitive }?.asString
internal fun JsonObject.d(k: String): Double? = get(k)?.takeIf { it.isJsonPrimitive }?.asString?.toDoubleOrNull()
internal fun JsonObject.arr(k: String): JsonArray = get(k)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()
internal fun ByteArray.json(): JsonElement? = runCatching { JsonParser.parseString(String(this, Charsets.UTF_8)) }.getOrNull()
internal fun isoMs(t: String?): Long? = t?.let { x -> runCatching { OffsetDateTime.parse(x).toInstant().toEpochMilli() }.getOrNull() ?: runCatching { Instant.parse(x).toEpochMilli() }.getOrNull() }

/** Opis kursu z GTFS-RT w rozkładzie: numer linii, minuta początku, numer pierwszego przystanku. */
class RtTrip(val line: String, val t0: Int?, val seq0: Int?)

/** Pobieranie danych na żywo – wspólna pamięć odpowiedzi, żeby kilka widoków nie pytało serwera osobno. */
class Feeds(val src: Source, val clock: Clock) {
    private class Hit(val t: Long, val v: Any?)
    private val mem = ConcurrentHashMap<String, Hit>(); private val locks = ConcurrentHashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    fun <T> cached(key: String, ttl: Long, f: () -> T?): T? {
        fun hit() = mem[key]?.takeIf { clock.ms() - it.t in 0 until (if (it.v == null) minOf(ttl, 8000) else ttl) }
        hit()?.let { return it.v as T? }
        synchronized(locks.getOrPut(key) { Any() }) { hit()?.let { return it.v as T? }; val v = f(); if (mem.size > 400) mem.entries.removeIf { clock.ms() - it.value.t > 120000 }; mem[key] = Hit(clock.ms(), v); return v }
    }
    /** najpierw wprost z serwera przewoźnika, a gdy nie odpowiada – przez pośrednika strony */
    private fun get(url: String): ByteArray? = src.fetch(url) ?: if (RELAY) src.fetch(PROXY + "?url=" + URLEncoder.encode(url, "UTF-8")) else null
    fun trips(url: String): List<TripUpd>? = cached("tu$url", if ("vbb.de" in url || "api.zbiorkom.live" in url) 60000 else 20000) { get(url)?.let { b -> runCatching { GtfsRt.trips(b) }.getOrNull() } }
    fun vehicles(url: String): List<VehPos>? = cached("vp$url", 5000) { get(url)?.let { b -> runCatching { GtfsRt.vehicles(b) }.getOrNull() } }
    fun json(url: String, ttl: Long): JsonElement? = cached("js$url", ttl) { get(url)?.json() }
    fun raw(url: String, ttl: Long): ByteArray? = cached("rw$url", ttl) { get(url) }

    /** spis kursów GTFS-RT obszaru: klucz pliku → identyfikator kursu → kurs */
    fun rtIndex(area: String): Map<String, Map<String, RtTrip>>? = cached("ix$area", 6 * 3600000L) {
        src.file("rt/$area.json")?.let { b ->
            val r = com.google.gson.stream.JsonReader(b.inputStream().reader()); val out = HashMap<String, Map<String, RtTrip>>()
            fun num(): Int? = if (!r.hasNext()) null else if (r.peek() == com.google.gson.stream.JsonToken.NUMBER) r.nextDouble().toInt() else { r.skipValue(); null }
            r.beginObject()
            while (r.hasNext()) {
                if (r.nextName() != "f") { r.skipValue(); continue }
                r.beginObject()
                while (r.hasNext()) {
                    val k = r.nextName(); val m = HashMap<String, RtTrip>(); r.beginObject()
                    while (r.hasNext()) { val id = r.nextName(); r.beginArray(); val n = r.nextString(); val a = num(); val q = num(); while (r.hasNext()) r.skipValue(); r.endArray(); m[id] = RtTrip(n, a, q) }
                    r.endObject(); out[k] = m
                }
                r.endObject()
            }
            r.endObject(); out
        }
    }

    companion object {
        /** dane przewoźników przez serwer strony, gdy bezpośrednio się nie da; wyłączane w testach uruchamianych poza telefonem */
        @Volatile var RELAY = true
        const val PROXY = "https://divine-limit-0a3b.latka1500.workers.dev/"
        private fun zb(c: String) = "https://api.zbiorkom.live/api6-open/$c/gtfsRealtime/default/tripUpdates"
        val TRIPS: Map<String, List<Pair<String, String>>> = mapOf("waw" to listOf("W" to zb("warsaw")), "ldz" to listOf("L" to zb("lodz")), "lub" to listOf("U" to zb("lublin")), "wro" to listOf("R" to zb("wroclaw")),
            "poz" to listOf("P" to "https://www.ztm.poznan.pl/pl/dla-deweloperow/getGtfsRtFile?file=trip_updates.pb"), "krk" to listOf("KA" to "https://gtfs.ztp.krakow.pl/TripUpdates_A.pb", "KT" to "https://gtfs.ztp.krakow.pl/TripUpdates_T.pb"),
            "prg" to listOf("G" to "https://api.golemio.cz/v2/vehiclepositions/gtfsrt/trip_updates.pb"), "gzm" to listOf("Z" to "https://gtfsrt.transportgzm.pl:5443/gtfsrt/gzm/tripUpdates"),
            "osl" to listOf("O" to "https://api.entur.io/realtime/v1/gtfs-rt/trip-updates?datasource=RUT"), "ber" to listOf("B" to "https://production.gtfsrt.vbb.de/data"))
        val POS: Map<String, List<Pair<String, String>>> = mapOf("poz" to listOf("P" to "https://www.ztm.poznan.pl/pl/dla-deweloperow/getGtfsRtFile?file=vehicle_positions.pb"),
            "krk" to listOf("KA" to "https://gtfs.ztp.krakow.pl/VehiclePositions_A.pb", "KT" to "https://gtfs.ztp.krakow.pl/VehiclePositions_T.pb"), "prg" to listOf("G" to "https://api.golemio.cz/v2/vehiclepositions/gtfsrt/vehicle_positions.pb"),
            "gzm" to listOf("Z" to "https://gtfsrt.transportgzm.pl:5443/gtfsrt/gzm/vehiclePositions"), "ams" to listOf("A" to "https://gtfs.ovapi.nl/nl/vehiclePositions.pb"), "haa" to listOf("D" to "https://gtfs.ovapi.nl/nl/vehiclePositions.pb"), "brn" to listOf("N" to "https://kordis-jmk.cz/gtfs/gtfsReal.dat"))
        val ZB = mapOf("waw" to "warsaw", "ldz" to "lodz", "lub" to "lublin", "wro" to "wroclaw")
        val ZB_BOX = mapOf("tricity" to "18.1,54.25,18.9,54.8", "warsaw" to "20.3,51.85,21.75,52.65", "lodz" to "19.0,51.5,19.85,52.0", "lublin" to "22.35,51.1,22.8,51.4", "wroclaw" to "16.75,50.95,17.3,51.25")
        /** miasta bez położeń pojazdów: 'tt' – z rozkładu, 'dl' – z rozkładu i opóźnień, 'tu' – z czasów kursów */
        val EST = mapOf("km" to "tt", "ns" to "tt", "byd" to "dl", "ost" to "tt", "osl" to "tu", "ber" to "tu")
        class RailFeed(val url: String, val rid: Regex, val lines: Set<String>)
        val RAIL = listOf(RailFeed("https://api.zbiorkom.live/api6-open/pkp/gtfsRealtime/SKMT/tripUpdates", Regex("^SKMT"), setOf("S1", "R3", "RE3", "R31", "RE31")),
            RailFeed("https://api.zbiorkom.live/api6-open/pkp/gtfsRealtime/PR/tripUpdates", Regex("^PR(?!zka)"), setOf("S2", "S22", "R", "R3", "RE3", "R11", "R12", "RE7", "R31", "RE31")))
    }
}

class Delay(val dl: Double?, val later: Boolean)

/** Dane na żywo miasta: odjazdy z przystanku, pojazdy, godziny śledzonego kursu – te same reguły co na stronie. */
/** [przebiegi] – linia z pliku mapy (przebiegi wariantów), jeżeli jest wczytany albo da się wczytać */
class Live(val bo: Boards, val feeds: Feeds, private val przebiegi: (String) -> MapLine? = { null }) {
    private val ix get() = bo.ix; private val city get() = bo.city; private val clock get() = bo.clock; private val src get() = bo.src
    private val tri = city in TRI_CITIES
    /** pojazdy Trójmiasta są pokazywane razem, niezależnie od wybranego miasta */
    private fun near(r: Route) = if (tri) areaOf(r) == "tri" else inCity(r, city)

    // ---- nazwy kierunków w danych na żywo
    private val dash: Set<String> by lazy { ix.stops.values.map { it.name }.filter { DASH.containsMatchIn(it) }.toHashSet() }
    fun fixHead(h0: String): String { val h = h0.replace(SWK, "$1Świętokrzyska"); if (!DSP.containsMatchIn(h)) return h; val j = h.replace(DSP, "-"); return if (j in dash) j else h }

    // ---- odjazdy z przystanku
    /** odjazdy na tablicę: rozkład, a gdy są – dane na żywo (null, gdy miasto ich nie podaje albo serwer nie odpowiada) */
    fun departures(st: StopSel, sch: List<Board>): List<Board>? {
        val nowM = clock.nowM()
        val live = when { tri -> { val a = ztm(st); val b = rail(st); if (a != null && b != null) a + b else a ?: b }; city == "byd" -> bydgoszcz(st, sch); else -> gtfsRt(st, nowM) }
        val l = if (live.isNullOrEmpty()) (if (tri) gpsLive(sch, nowM) else null) ?: live else live
        if (l.isNullOrEmpty()) return null
        return merge(sch, l)
    }

    fun merge(sch: List<Board>, live0: List<Board>): List<Board> {
        val live = live0.map { l -> val m = sch.firstOrNull { d -> d.r.n == l.r.n && d.head.isNotEmpty() && Math.abs(d.t - l.sch) <= 1.5 && sameHead(l.head, d.head) }
            if (m == null) l else l.copy(head = m.head, run = l.run ?: m.run, k = if (l.run == null) m.k else l.k) }
        return if (live[0].run != null && live[0].sid.isEmpty()) (live + sch.filter { d -> live.none { it.r.n == d.r.n && Math.abs(it.sch - d.t) <= 1 } }).sortedBy { it.t }
        else { val last = live.maxOf { it.sch }; (live + sch.filter { d -> d.t > last + 1 && live.none { it.r.n == d.r.n && Math.abs(it.sch - d.t) <= 1.5 } }).sortedBy { it.t } }
    }

    private fun ztm(st: StopSel): List<Board>? {
        val ids = bo.stopsNamed(st.name).filter { DIG.matches(it.id) && it.area in setOf("gda", "sop", "gdy", "oth") && (st.area == null || it.area == st.area || it.area == "oth") && (st.poles.isEmpty() || it.pole in st.poles) }
        if (ids.isEmpty()) return null
        val got = par(ids) { s -> feeds.json("https://ckan2.multimediagdansk.pl/departures?stopId=${s.id}", 9000)?.takeIf { it.isJsonObject && it.asJsonObject.has("departures") }?.let { s to it.asJsonObject.arr("departures") } }.filterNotNull()
        if (got.isEmpty()) return null
        val out = got.flatMap { (s, a) -> a.mapNotNull { x ->
            val o = x.asJsonObject; val et = isoMs(o.s("estimatedTime")); val th = isoMs(o.s("theoreticalTime")); val t = et ?: th ?: return@mapNotNull null
            val n = o.s("routeShortName") ?: o.s("routeId") ?: return@mapNotNull null
            val r = ix.routes.firstOrNull { it.n == n && areaOf(it) == "tri" } ?: Route("rt$n", n, if (n.length <= 2 && n.all { it.isDigit() }) "tram" else if (n.startsWith("N")) "night" else "bus", "", false, listOf("gda"), emptyList(), emptyList(), emptyList(), null, null, null, null, null, false, null)
            val live = o.s("status") == "REALTIME" && et != null
            Trip(Board(clock.minutes(t), clock.minutes(th ?: t), r, fixHead(o.s("headsign") ?: ""), s.pole, st.name, s.id, live, if (live && th != null) ((t - th) / 1000).toInt() else 0), isoMs(o.s("scheduledTripStartTime")))
        } }
        return fixDelays(out)
    }
    private class Trip(val b: Board, val start: Long?)

    // opóźnienie tramwaju z tablicy ZTM dotyczy jego ostatniego przystanku – prawdziwe wynika z położenia pojazdu na trasie kursu
    private fun fixDelays(l: List<Trip>): List<Board> {
        val v = if (l.any { it.b.live && it.start != null }) gps() else null; val nowM = clock.nowM()
        return l.map { x ->
            val b = x.b; if (!b.live || x.start == null || v == null) return@map b
            val any = v.any { it.line == b.r.n && it.start == x.start }; val veh = vehOf(v, b.r.n, x.start, b.head)
            if (any && veh == null) return@map b
            if (veh == null) { val t0 = clock.minutes(x.start); return@map if (t0 > nowM - 1) b.copy(t = b.sch, live = false, delay = 0) else b }
            val pd = vehDelay(veh) ?: return@map b
            b.copy(t = b.sch + pd / 60.0, delay = pd)
        }
    }

    class Gps(val id: String, val code: String, val line: String, val head: String, val start: Long?, val gen: Long?, val lat: Double, val lon: Double, val delay: Int?, val dir: Double?, val service: String)
    fun gps(): List<Gps>? = feeds.cached("gps", 5000) {
        feeds.json("https://ckan2.multimediagdansk.pl/gpsPositions?v=2", 4000)?.takeIf { it.isJsonObject }?.asJsonObject?.arr("vehicles")?.mapNotNull { x -> val o = x.asJsonObject
            Gps(o.s("vehicleId") ?: return@mapNotNull null, o.s("vehicleCode") ?: "", o.s("routeShortName") ?: "", o.s("headsign") ?: "", isoMs(o.s("scheduledTripStartTime")), isoMs(o.s("generated")), o.d("lat") ?: return@mapNotNull null, o.d("lon") ?: return@mapNotNull null, o.d("delay")?.toInt(), o.d("direction"), o.s("vehicleService") ?: "") }?.takeIf { it.isNotEmpty() }
    }
    private fun vehOf(v: List<Gps>, n: String, start: Long, head: String): Gps? { val l = v.filter { it.line == n && it.start == start }; return if (l.size > 1 && head.isNotEmpty()) l.firstOrNull { sameHead(fixHead(it.head), head) } else l.firstOrNull() }

    private val vdl = ConcurrentHashMap<String, Int>()
    /** opóźnienie pojazdu ZTM: godzina z rozkładu w miejscu, w którym jest, względem chwili wysłania położenia */
    fun vehDelay(v: Gps): Int? = vdl["${v.id}|${v.gen}"] ?: calcDelay(v)?.also { if (vdl.size > 800) vdl.clear(); vdl["${v.id}|${v.gen}"] = it }
    private fun calcDelay(v: Gps): Int? {
        val rs = ix.routes.filter { it.n == v.line && areaOf(it) == "tri" }; if (rs.isEmpty() || v.start == null) return null
        val tS = clock.minutes(v.start); val nowM = clock.minutes(v.gen ?: clock.ms()); val fd = v.delay; val exp = nowM - (fd ?: 0) / 60.0
        val cs = Math.cos(v.lat * Math.PI / 180); val head = fixHead(v.head)
        var bs = Double.MAX_VALUE; var bt = 0.0; var b0 = 0; var end = false; var any = false
        rs.forEach { r -> val l = runCatching { src.line(r) }.getOrNull() ?: return@forEach
            bo.days().forEach { (day, sh) -> l.dirs.forEach { d -> val p = d.planOn(day)
                for (i in 0 until p.size) { val t0 = p.t0(i) + sh; if (Math.abs(t0 - tS) > 5) continue
                    val pr = d.prof[p.prof(i)]; val ps = d.pats[pr.pat]; if (head.isNotEmpty() && !sameHead(head, bo.tt.name(d, ps.last()))) continue
                    val pen = Math.abs(t0 - tS) * 30
                    for (j in 0 until ps.size - 1) { val a = bo.tt.stop(d, ps[j]); val b = bo.tt.stop(d, ps[j + 1]); if (a.lat == 0.0 || b.lat == 0.0) continue
                        val ax = (a.lon - v.lon) * cs * 111320; val ay = (a.lat - v.lat) * 110540; val dx = (b.lon - v.lon) * cs * 111320 - ax; val dy = (b.lat - v.lat) * 110540 - ay; val l2 = dx * dx + dy * dy
                        val u = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val dist = Math.hypot(ax + u * dx, ay + u * dy); if (dist > 400) continue
                        val t = t0 + pr.off[j] + (pr.off[j + 1] - pr.off[j]) * u; val sc = dist + 60 * Math.abs(t - exp) + pen
                        if (sc < bs) { any = true; bs = sc; bt = t; b0 = t0; end = j == ps.size - 2 && (1 - u) * Math.sqrt(l2) < 150 } } } } } }
        if (!any || end) return fd
        var x = if (nowM < b0) 0 else Math.round((nowM - bt) * 60).toInt()
        if (fd != null && Math.abs(x - fd) > 600) x = fd
        return x
    }

    private fun gpsLive(sch: List<Board>, nowM: Double): List<Board>? {
        val v = gps() ?: return null
        return sch.filter { it.run != null && it.t >= nowM - 3 && it.t <= nowM + 90 }.mapNotNull { d ->
            val veh = v.firstOrNull { it.line == d.r.n && it.start != null && Math.abs(clock.minutes(it.start) - d.run!!.t0) <= 1.5 && sameHead(it.head, d.head) } ?: return@mapNotNull null
            val pd = vehDelay(veh) ?: return@mapNotNull null; val t = d.t + pd / 60.0
            if (t < nowM - .5) null else d.copy(t = t, sch = d.t, live = true, delay = pd)
        }.sortedBy { it.t }.takeIf { it.isNotEmpty() }
    }

    private fun gtfsRt(st: StopSel, nowM: Double): List<Board>? {
        val fs = Feeds.TRIPS[city] ?: return null; val idx = feeds.rtIndex(city) ?: return null
        val byN = bo.routesAt(st.name).associateBy { it.n }; if (byN.isEmpty()) return null
        val out = ArrayList<Board>(); var ok = false
        for ((fk, url) in fs) { val ents = feeds.trips(url) ?: continue; ok = true; val x = idx[fk] ?: continue
            for (e in ents) { val q = x[e.tid] ?: continue; val r = byN[q.line] ?: continue; val s = q.t0 ?: continue
                val m = match(r, s, nowM, -300.0, 180.0) { d, pi -> at(d, pi, st) } ?: continue
                val (run, k) = m; val dl = delayAt(e, fk, q.seq0, run, k).dl ?: continue; if (dl < -900) continue
                val tS = run.t0 + run.off[k]; val t = tS + dl / 60; if (t < nowM - 1 || t > nowM + 120) continue
                out.add(Board(t, tS.toDouble(), r, bo.tt.name(run.d, run.ps.last()), ix.stops[bo.tt.stopOf(run.d, run.pi, k)]?.pole ?: "", st.name, "", true, Math.round(dl).toInt(), run, k)) } }
        return if (ok) out else null
    }
    private fun at(d: Dir, pi: Int, st: StopSel): Int { val ps = d.pats[d.prof[pi].pat]; for (j in 0 until ps.size - 1) if (bo.tt.name(d, ps[j]) == st.name && (st.poles.isEmpty() || (ix.stops[bo.tt.stopOf(d, pi, j)]?.pole ?: "") in st.poles)) return j; return -1 }

    /** kurs linii o danej minucie początku – z wczoraj, dziś i jutra najbliższy teraz */
    private fun match(r: Route, start: Int, nowM: Double, lo: Double, hi: Double, at: (Dir, Int) -> Int): Pair<Run, Int>? {
        val l = runCatching { src.line(r) }.getOrNull() ?: return null; var best: Pair<Run, Int>? = null
        bo.days().forEach { (day, sh) -> l.dirs.forEachIndexed { di, d -> val p = d.planOn(day)
            for (i in 0 until p.size) { if (Math.abs(p.t0(i) - start) > 1) continue; val t0 = p.t0(i) + sh; if (t0 < nowM + lo || t0 > nowM + hi) continue
                val k = at(d, p.prof(i)); if (k < 0) continue; val b = best; if (b == null || Math.abs(t0 - nowM) < Math.abs(b.first.t0 - nowM)) best = Run(r, l, di, p.prof(i), t0) to k } } }
        return best
    }

    /** opóźnienie (s) kursu GTFS-RT na przystanku k: ostatnia informacja z tego albo wcześniejszego przystanku */
    fun delayAt(e: TripUpd, fk: String, seq0: Int?, run: Run, k: Int): Delay {
        val d = run.d; val ps = run.ps; var dl: Double? = null; var pos = -1; var later = false; val b0 = clock.ms() / 1000.0 - clock.nowM() * 60
        e.upd.forEach { u ->
            var j = -1; if (!u.sid.isNullOrEmpty()) { val id = fk + u.sid; for (q in ps.indices) if (d.stops[ps[q]].id == id) { j = q; break } }
            if (j < 0 && u.seq != null && seq0 != null) j = u.seq - seq0
            if (j !in ps.indices) return@forEach; if (j > k) { later = true; return@forEach }
            if (j >= pos) { val v = if (u.time != null) u.time - (b0 + (run.t0 + run.off[j]) * 60) else u.delay?.toDouble(); if (v != null) { dl = v; pos = j } }
        }
        if (dl == null && !later && e.delay != null) dl = e.delay.toDouble()
        return Delay(dl, later)
    }

    // ---- Bydgoszcz: tablice przystankowe ZDMiKP
    private val bydMap: Map<String, Int> by lazy { src.file("byd_live.json")?.json()?.asJsonObject?.entrySet()?.associate { it.key to it.value.asInt }.orEmpty() }
    fun bydgoszcz(st: StopSel, sch: List<Board>): List<Board>? {
        val ids = bo.stopsNamed(st.name).filter { it.id.startsWith("b") && (st.poles.isEmpty() || it.pole in st.poles) }.mapNotNull { s -> bydMap[(s.id.drop(1).toIntOrNull() ?: return@mapNotNull null).toString()]?.let { it to s.pole } }; if (ids.isEmpty()) return null
        val got = par(ids) { (i, pole) -> feeds.cached("byd$i", 15000) { (if (Feeds.RELAY) src.fetch(Feeds.PROXY + "byd?p=$i", 6000) else null)?.json()?.takeIf { it.isJsonObject }?.asJsonObject?.get("d")?.takeIf { it.isJsonArray }?.asJsonArray }?.map { it.asJsonObject to pole } }
        if (got.all { it == null }) return null
        val nowM = clock.nowM(); val s = sch.filter { it.t > nowM - 40 && it.t < nowM + 120 }; val used = HashSet<Board>(); val out = ArrayList<Board>()
        fun w1(t: String) = fold(t).replace(NAZ, " ").trim().split(' ').first().take(5)
        got.filterNotNull().flatten().sortedBy { it.first.d("iMinHastaPaso") ?: 0.0 }.forEach { (e, pole) ->
            val n = (e.s("sLinea") ?: "").trim(); if (n.isEmpty()) return@forEach; val t = nowM + maxOf(0.0, e.d("iMinHastaPaso") ?: 0.0); val dest = e.s("sDestino") ?: ""
            val r = ix.routes.firstOrNull { it.n == n && it.id.startsWith("b") } ?: ix.routes.firstOrNull { it.n == n && inCity(it, "byd") } ?: return@forEach; val dw = w1(dest)
            val c = s.filter { it !in used && it.r.n == n && (pole.isEmpty() || it.pole.isEmpty() || it.pole == pole) && it.t >= t - 30 && it.t <= t + 5 }
            val m = c.filter { dw.isNotEmpty() && fold(it.head).contains(dw) }.minByOrNull { Math.abs(it.t - t) } ?: c.minByOrNull { Math.abs(it.t - t) }
            if (m != null) { used.add(m); out.add(m.copy(t = t, sch = m.t, live = true, delay = Math.round((t - m.t) * 60).toInt()).let { b -> Board(b.t, b.sch, b.r, b.head, b.pole, b.stop, "", true, b.delay, b.run, b.k) }) }
            else out.add(Board(t, t, r, dest, pole, st.name, "", true, 0))
        }
        return out
    }

    // ---- pociągi Trójmiasta (SKM, PKM) z GTFS-RT
    private class Tr(val e: TripUpd, val t: Array<Double?>, val dsh: Int?)
    class RailMatch(val run: Run, val j0: Int, val t: Array<Double?>, val sc: Double)
    private fun railMatch(ents: List<TripUpd>, rs: List<Route>, nowM: Double, want: ((Dir, Int) -> Int)?): Map<TripUpd, RailMatch> {
        val res = HashMap<TripUpd, RailMatch>(); val byS = HashMap<Long, ArrayList<Tr>>(); val bk = HashMap<Int, ArrayList<Pair<Tr, Int>>>(); val td = clock.today()
        for (e in ents) { val nS = (e.upd.maxOfOrNull { it.seq ?: -1 } ?: -1) + 1; if (nS < 2) continue
            val t = arrayOfNulls<Double>(nS); e.upd.forEach { u -> if (u.seq != null && u.time != null) t[u.seq] = clock.minutes(u.time * 1000) }
            val x = Tr(e, t, if (e.date.length == 8) runCatching { (dayOf(e.date) - td) * 1440 }.getOrNull() else null)
            HM.find(e.start)?.let { m -> byS.getOrPut((m.groupValues[1].toLong() * 60 + m.groupValues[2].toLong()) * 1000 + nS) { ArrayList() }.add(x) }
            t.forEachIndexed { q, v -> if (v != null && v >= nowM - 400 && v <= nowM + 300) bk.getOrPut(Math.floor(v).toInt()) { ArrayList() }.add(x to q) } }
        fun put(x: Tr, m: RailMatch) { val o = res[x.e]; if (o == null || m.sc < o.sc) res[x.e] = m }
        rs.forEach { r -> val l = runCatching { src.line(r) }.getOrNull() ?: return@forEach
            bo.days().forEach { (day, sh) -> l.dirs.forEachIndexed { di, d -> val p = d.planOn(day)
                for (i in 0 until p.size) { val t0 = p.t0(i) + sh; if (t0 < nowM - 300 || t0 > nowM + 180) continue; val pi = p.prof(i); val off = d.prof[pi].off; val n = off.size; if (want != null && want(d, pi) < 0) continue
                    byS[p.t0(i) * 1000L + n]?.forEach { x -> if (x.dsh == null || x.dsh == sh) put(x, RailMatch(Run(r, l, di, pi, t0), 0, x.t, -1 + Math.abs(t0 - nowM) / 1e4)) }
                    if (n < 6) continue; val s0 = t0 + off[0]
                    for (b in s0 - 3..s0 + 8) bk[b]?.forEach { (x, j0) -> if (j0 + n > x.t.size) return@forEach; var lo = 1e9; var hi = -1e9
                        for (q in 0 until n) { val v = x.t[j0 + q] ?: continue; val df = v - (t0 + off[q]); if (df < lo) lo = df; if (df > hi) hi = df }
                        if (hi - lo <= 1.5 && lo >= -3 && lo <= 8) put(x, RailMatch(Run(r, l, di, pi, t0), j0, x.t, Math.abs(lo))) } } } } }
        return res
    }
    private fun railDelay(m: RailMatch, k: Int, nowM: Double): Double? {
        val off = m.run.off; var cur: Double? = null; var pos = -1
        for (i in off.indices) { val x = m.t[i + m.j0] ?: continue; val sch = m.run.t0 + off[i]; val dev = x - sch; if (x > nowM) break; val c = cur; if (c != null && dev < c - 1.5 && sch + c > nowM) break; cur = dev; pos = i }
        if (pos < 0) return null
        if (k <= pos) return m.t[k + m.j0]?.let { (it - (m.run.t0 + off[k])) * 60 }
        return maxOf(0.0, cur!!) * 60
    }
    private fun rail(st: StopSel): List<Board>? {
        val rs = bo.routesAt(st.name).filter { it.t == "rail" }; if (rs.isEmpty()) return null
        val nowM = clock.nowM(); val out = LinkedHashMap<String, Pair<Double, Board>>(); var ok = false
        for (f in Feeds.RAIL) { val l = rs.filter { it.n in f.lines }; if (l.isEmpty()) continue; val ents = feeds.trips(f.url) ?: continue; ok = true
            railMatch(ents.filter { f.rid.containsMatchIn(it.rid) }, l, nowM) { d, pi -> at(d, pi, st) }.values.forEach { m -> val run = m.run; val k = at(run.d, run.pi, st)
                val dl = railDelay(m, k, nowM) ?: return@forEach; if (dl < -600 || dl > 7200) return@forEach
                val tS = run.t0 + run.off[k]; val t = tS + dl / 60; if (t < nowM - 1 || t > nowM + 120) return@forEach
                val o = out[run.key]; if (o != null && o.first <= m.sc) return@forEach
                out[run.key] = m.sc to Board(t, tS.toDouble(), run.r, bo.tt.name(run.d, run.ps.last()), ix.stops[bo.tt.stopOf(run.d, run.pi, k)]?.pole ?: "", st.name, "", true, Math.round(dl).toInt(), run, k) } }
        return if (ok) out.values.map { it.second } else null
    }

    // ---- pojazdy na mapie
    val vehiclesLive: Boolean get() = tri || city in Feeds.ZB || city in Feeds.POS
    val vehiclesAny: Boolean get() = vehiclesLive || city in Feeds.EST

    fun vehicles(): List<Vehicle>? {
        if (tri) { val a = par(listOf(0, 1)) { if (it == 0) gps()?.map { v -> Vehicle("z" + v.id, v.code, v.line, fixHead(v.head), v.lat, v.lon, v.dir, v.gen ?: clock.ms(), vehDelay(v), v.start?.let(clock::minutes), SERV.replace(v.service) { m -> "${m.groupValues[1].toInt()}/${m.groupValues[2].toInt()}" }, route = null) } else zb("tricity", "GDYNIA") }
            return if (a.all { it == null }) null else a.filterNotNull().flatten() }
        Feeds.ZB[city]?.let { return zb(it, null) }
        Feeds.POS[city]?.let { fs -> val idx = feeds.rtIndex(city); return fs.mapNotNull { (fk, url) -> feeds.vehicles(url)?.let { fk to it } }.takeIf { it.isNotEmpty() }?.flatMap { (fk, l) -> val x = idx?.get(fk).orEmpty()
            l.mapNotNull { e -> val q = x[e.tid]; if (q == null || e.lat == null || e.lon == null) null else Vehicle(fk + e.vid, if (city == "gzm") gzm(e.label.ifEmpty { e.vid }) else e.label.ifEmpty { e.vid }, q.line, "", e.lat, e.lon, e.brg, e.ts?.times(1000) ?: clock.ms(), null, q.t0?.toDouble(), tid = e.tid, si = if (e.seq != null && q.seq0 != null) e.seq - q.seq0 else null, at = e.stopped) } } }
        return if (city in Feeds.EST) estimated() else null
    }
    private fun zb(c: String, ag: String?): List<Vehicle>? {
        val a = feeds.json("https://api.zbiorkom.live/api6-open/$c/positions/${Feeds.ZB_BOX[c]}" + (if (ag != null) "?agencies=$ag" else ""), 5000)?.takeIf { it.isJsonObject }?.asJsonObject?.arr("positions") ?: return null
        return a.mapNotNull { q -> val o = q.asJsonObject; val loc = o.arr("location"); val n = o.s("routeName"); if (loc.size() < 2 || n.isNullOrEmpty()) return@mapNotNull null; val v = o.getAsJsonObject("vehicle")
            Vehicle("zb${v.s("agency")}:${v.s("type")}:${v.s("id")}", v.s("id") ?: "", n, full(o.s("headsign") ?: ""), loc[1].asDouble, loc[0].asDouble, o.d("bearing"), o.d("timestamp")?.toLong() ?: clock.ms(), o.d("delay")?.let { (it / 1000).toInt() }, null, o.s("brigade") ?: "", v.s("model") ?: "",
                up = o.arr("upcomingStops").mapNotNull { u -> val z = u.asJsonObject; z.d("scheduledDeparture")?.let { Triple(full(z.s("name") ?: ""), clock.minutes(it.toLong()), z.d("sequence")?.toInt()) } }) }
    }

    /** położenia z rozkładu (i opóźnień, gdy miasto je podaje) – miasta bez położeń pojazdów */
    private fun estimated(): List<Vehicle> {
        val nowM = clock.nowM(); val out = ArrayList<Vehicle>(); val seen = HashSet<String>(); val dl = runDelays()
        ix.routes.filter { inCity(it, city) }.forEach { r -> bo.runs(r, nowM - 30, nowM + 5) { run ->
            if (!seen.add(run.key)) return@runs; val e = dl?.get(r.n + "|" + Math.floorMod(run.t0, 1440)); val off = run.off
            var k = off.indexOfFirst { run.t0 + it > nowM }; if (k < 0) k = off.size - 1
            val rd = e?.let { delayAt(it.first, it.second, it.third, run, k).dl }; val sh = (rd ?: 0.0) / 60
            val t = nowM - sh; if (t < run.t0 + off[0] || t > run.t0 + off.last()) return@runs; val j = off.indexOfFirst { run.t0 + it > t }; if (j < 1) return@runs
            val f = (t - run.t0 - off[j - 1]) / maxOf(.1, (off[j] - off[j - 1]).toDouble()); val c = Course.of(run, ix, przebiegi(run.r.id)); val p = c.at(j - 1, f) ?: return@runs
            out.add(Vehicle("e" + run.key, "", r.n, bo.tt.name(run.d, run.ps.last()), p[0], p[1], p[2], clock.ms(), rd?.let { Math.round(it).toInt() }, run.t0.toDouble(), est = true, run = run, route = r)) } }
        return out
    }
    private fun runDelays(): Map<String, Triple<TripUpd, String, Int?>>? {
        val fs = Feeds.TRIPS[city] ?: return null; val idx = feeds.rtIndex(city) ?: return null; val m = HashMap<String, Triple<TripUpd, String, Int?>>()
        fs.forEach { (fk, u) -> val x = idx[fk].orEmpty(); feeds.trips(u)?.forEach { e -> val q = x[e.tid]; if (q?.t0 != null) m[q.line + "|" + Math.floorMod(q.t0, 1440)] = Triple(e, fk, q.seq0) } }
        return m
    }

    // ---- śledzony kurs
    fun routeOf(v: Vehicle): Route? = v.route ?: ix.routes.filter { it.n == v.line && near(it) }.let { l -> l.firstOrNull { v.id.startsWith("z") && !v.id.startsWith("zb") && it.op.startsWith("ZTM Gd") } ?: l.firstOrNull { v.id.startsWith("zbGDYNIA") && it.op.startsWith("ZKM") } ?: l.firstOrNull { it.t != "repl" } ?: l.firstOrNull() }

    /** kurs z rozkładu, którym jedzie pojazd */
    fun runOf(v: Vehicle): Run? {
        v.run?.let { return it }; val nowM = clock.nowM(); var best: Run? = null; var bs = 1e18
        ix.routes.filter { it.n == v.line && near(it) }.forEach { r -> bo.runs(r, nowM - 60, nowM + 60) { run ->
            val head = bo.tt.name(run.d, run.ps.last()); if (v.head.isNotEmpty() && !sameHead(v.head, head)) return@runs
            val sc = when {
                v.up.isNotEmpty() -> if (onRun(run, v)) offRoute(run, v) else return@runs
                v.t0 != null -> { val a = minOf(Math.abs(run.t0 - v.t0), Math.abs(run.t0 - 1440 - v.t0), Math.abs(run.t0 + 1440 - v.t0)); if (a > 3) return@runs; a * 100 + offRoute(run, v) }
                else -> { val o = offRoute(run, v); if (o > 400) return@runs; o + 60 * Math.abs(nowM - (v.delay ?: 0) / 60.0 - timeNear(run, v)) }
            }
            if (sc < bs) { bs = sc; best = run } } }
        return best
    }
    private fun onRun(run: Run, v: Vehicle) = v.up.any { (n, m, sq) -> val f = fold(n); run.ps.indices.any { j -> Math.abs(run.t0 + run.off[j] - m) <= 1.01 && (j == sq || fold(bo.tt.name(run.d, run.ps[j])) == f) } }
    private fun near(run: Run, v: Vehicle): Triple<Double, Int, Double> { var b = Triple(1e9, 0, 0.0); val ps = run.ps
        for (j in 0 until ps.size - 1) { val a = bo.tt.stop(run.d, ps[j]); val c = bo.tt.stop(run.d, ps[j + 1]); if (a.lat == 0.0 || c.lat == 0.0) continue; val cs = Math.cos(v.lat * Math.PI / 180)
            val ax = (a.lon - v.lon) * cs * 111320; val ay = (a.lat - v.lat) * 110540; val dx = (c.lon - v.lon) * cs * 111320 - ax; val dy = (c.lat - v.lat) * 110540 - ay; val l2 = dx * dx + dy * dy
            val u = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val q = Math.hypot(ax + u * dx, ay + u * dy); if (q < b.first - 1e-9) b = Triple(q, j, u) }
        return b }
    private fun offRoute(run: Run, v: Vehicle) = near(run, v).first
    private fun timeNear(run: Run, v: Vehicle): Double { val (_, j, u) = near(run, v); return run.t0 + run.off[j] + (run.off[minOf(j + 1, run.off.size - 1)] - run.off[j]) * u }

    /** godziny kursu na kolejnych przystankach (minuty od północy) z opóźnieniem i pojazd, gdy go widać */
    class Track(val run: Run, val times: DoubleArray, val next: Int, val veh: Vehicle?, val lat: Double, val lon: Double, val bearing: Double?, val delay: Int?, val live: Boolean) {
        /** przystanek, na którym pojazd stoi (true), albo do którego jedzie (false); [st] – przystanki kursu */
        fun miejsce(st: List<Stop>): Pair<Int, Boolean> { val si = veh?.si?.takeIf { it in st.indices }; if (si != null) return si to veh.at; val n = next.coerceIn(st.indices); val r = if (veh != null) 60.0 else 40.0; fun tu(i: Int) = i in st.indices && st[i].lat != 0.0 && distM(lat, lon, st[i].lat, st[i].lon) < r
            return if (tu(n - 1)) n - 1 to true else n to tu(n) } }
    fun track(run: Run, vid: String?, all: List<Vehicle>?): Track {
        val nowM = clock.nowM(); val off = run.off; val head = bo.tt.name(run.d, run.ps.last())
        val v = all?.filter { !it.est }?.let { l -> l.firstOrNull { it.id == vid } ?: l.filter { it.line == run.r.n && (it.head.isEmpty() || sameHead(it.head, head)) && (if (it.up.isNotEmpty()) onRun(run, it) else it.t0 != null && Math.abs(it.t0 - run.t0) <= 2) }.minByOrNull { offRoute(run, it) } }
        var dl: Int? = null; val e = if (tri) null else runDelays()?.get(run.r.n + "|" + Math.floorMod(run.t0, 1440))
        val t = DoubleArray(off.size) { (run.t0 + off[it]).toDouble() }
        if (e != null) { for (k in off.indices) { val x = delayAt(e.first, e.second, e.third, run, k).dl; if (x != null) t[k] += x / 60 }; var k = t.indexOfFirst { it > nowM }; if (k < 0) k = t.size - 1; dl = Math.round((t[k] - run.t0 - off[k]) * 60).toInt() }
        else if (run.r.t == "rail" && tri) { Feeds.RAIL.filter { run.r.n in it.lines }.forEach { f -> if (dl == null) feeds.trips(f.url)?.let { en -> railMatch(en.filter { f.rid.containsMatchIn(it.rid) }, listOf(run.r), nowM, null).values.filter { it.run.key == run.key }.minByOrNull { it.sc }?.let { m ->
            for (k in off.indices) railDelay(m, k, nowM)?.let { t[k] += it / 60 }; var k = t.indexOfFirst { it > nowM }; if (k < 0) k = t.size - 1; dl = Math.round((t[k] - run.t0 - off[k]) * 60).toInt() } } } }
        else if (v != null) { dl = v.delay ?: if (v.t0 != null || v.up.isNotEmpty()) Math.round(maxOf(-5.0, nowM - timeNear(run, v)) * 60).toInt() else null; dl?.let { x -> for (k in t.indices) t[k] += x / 60.0 } }
        val c = Course.of(run, ix, przebiegi(run.r.id))
        if (v != null) { val s = c.snap(v.lat, v.lon); var nx = c.nextAfter(s?.get(3) ?: -1.0); if (nx < 0) { nx = t.indexOfFirst { it > nowM }; if (nx < 0) nx = t.size - 1 }
            return Track(run, t, nx, v, s?.get(0) ?: v.lat, s?.get(1) ?: v.lon, s?.get(2) ?: v.bearing, dl, dl != null) }
        val j = t.indexOfFirst { it > nowM }
        val p = when { j == 0 -> c.at(0, 0.0); j < 0 -> c.at(t.size - 2, 1.0); else -> c.at(j - 1, (nowM - t[j - 1]) / maxOf(.1, t[j] - t[j - 1])) }
        return Track(run, t, if (j < 0) t.size - 1 else j, null, p?.get(0) ?: 0.0, p?.get(1) ?: 0.0, p?.get(2), dl, dl != null)
    }

    companion object {
        private val DIG = Regex("^\\d+$"); private val DASH = Regex("\\S-\\S"); private val DSP = Regex("\\s-\\s"); private val SWK = Regex("(^|\\s)Świętokrz\\.?(?=\\s|$)"); private val NAZ = Regex("[^a-z0-9 ]"); private val HM = Regex("^(\\d+):(\\d+)"); private val SERV = Regex("^(\\d+)-(\\d+)$")
        private val DW = Regex("(^|[^a-z])dw\\.\\s*"); private val NOAL = Regex("[^a-z0-9]"); private val DWF = Regex("(^|[^\\p{L}.])Dw\\.\\s*(?=\\p{L})"); private val GZ = Regex("^(\\d+)_(\\d+)(?:_|$)")
        fun full(t: String) = t.replace(DWF, "$1Dworzec ")
        fun gzm(t: String): String { val m = GZ.find(t) ?: return t; val a = m.groupValues[1]; val b = m.groupValues[2]; return (if (b.startsWith(a + "00")) b.drop(a.length + 2) else b).trimStart('0').ifEmpty { "0" } }
        fun sameHead(h: String, head: String): Boolean { if (h.isEmpty()) return true; val a = nm(h); val b = nm(head); return a.isEmpty() || b.isEmpty() || a.contains(b.take(8)) || b.contains(a.take(8)) }
        private fun nm(x: String) = fold(x).replace(DW, "$1dworzec ").replace(NOAL, "")
        private val pool = Executors.newCachedThreadPool { r -> Thread(r, "na-zywo").apply { isDaemon = true } }
        fun <A, B> par(l: List<A>, f: (A) -> B): List<B?> = if (l.size < 2) l.map { runCatching { f(it) }.getOrNull() } else l.map { x -> pool.submit(Callable { f(x) }) }.map { runCatching { it.get() }.getOrNull() }
    }
}

/** Przebieg kursu po ulicach i torach z położeniami przystanków wzdłuż niego. */
class Course(val lat: DoubleArray, val lon: DoubleArray, val stops: DoubleArray?, private val pts: List<Stop>) {
    val cum = DoubleArray(lat.size).also { c -> for (i in 1 until c.size) c[i] = c[i - 1] + distM(lat[i - 1], lon[i - 1], lat[i], lon[i]) }
    /** punkt w odległości [s] od początku: szerokość, długość, kierunek */ fun atS(s: Double): DoubleArray { var i = cum.binarySearch(s).let { if (it < 0) -it - 1 else it }.coerceIn(1, cum.size - 1); while (i > 1 && cum[i] == cum[i - 1]) i--
        val l = cum[i] - cum[i - 1]; val u = if (l > 0) ((s - cum[i - 1]) / l).coerceIn(0.0, 1.0) else 0.0; return doubleArrayOf(lat[i - 1] + (lat[i] - lat[i - 1]) * u, lon[i - 1] + (lon[i] - lon[i - 1]) * u, brg(lat[i - 1], lon[i - 1], lat[i], lon[i])) }
    /** położenie w części f odcinka za przystankiem j: szerokość, długość, kierunek jazdy */
    fun at(j: Int, f: Double): DoubleArray? { val g = f.coerceIn(0.0, 1.0); val s = stops
        if (s != null) return atS(s[j] + (s[j + 1] - s[j]) * g)
        val a = pts.getOrNull(j) ?: return null; val b = pts.getOrNull(j + 1) ?: return null; return doubleArrayOf(a.lat + (b.lat - a.lat) * g, a.lon + (b.lon - a.lon) * g, brg(a.lat, a.lon, b.lat, b.lon)) }
    /** najbliższy punkt przebiegu (do 300 m), najchętniej tylko między odległościami [od] i [do_]: szerokość, długość, kierunek, droga od początku */
    fun snap(la: Double, lo: Double, od: Double = -1.0, do_: Double = 1e18): DoubleArray? { var b = 300.0; var s = -1.0; val cs = Math.cos(la * Math.PI / 180)
        for (i in 1 until lat.size) { if (cum[i] < od || cum[i - 1] > do_) continue; val ax = (lon[i - 1] - lo) * cs * 111320; val ay = (lat[i - 1] - la) * 110540; val dx = (lon[i] - lo) * cs * 111320 - ax; val dy = (lat[i] - la) * 110540 - ay; val l2 = dx * dx + dy * dy
            val u = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val q = Math.hypot(ax + u * dx, ay + u * dy); if (q < b) { b = q; s = cum[i - 1] + u * (cum[i] - cum[i - 1]) } }
        return if (s < 0) null else atS(s).let { doubleArrayOf(it[0], it[1], it[2], s) } }
    /** punkty przebiegu między dwiema odległościami od początku */
    fun between(a: Double, b: Double): List<Int> = cum.indices.filter { cum[it] > a && cum[it] < b }
    fun nextAfter(s: Double): Int { val p = stops; if (s < 0 || p == null) return -1; val j = p.indexOfFirst { it > s + 15 }; return if (j < 0) p.size - 1 else j }
    companion object {
        fun brg(a: Double, b: Double, c: Double, d: Double) = Math.toDegrees(Math.atan2((d - b) * Math.cos(a * Math.PI / 180), c - a)).let { (it + 360) % 360 }
        private val mem = java.util.Collections.synchronizedMap(object : LinkedHashMap<String, Course>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Course>?) = size > 600 })
        /** [ml] – linia z pliku mapy: przebiegi wariantów (plik linii ma tylko przebieg trasy podstawowej każdego kierunku) */
        fun of(run: Run, ix: Index, ml: MapLine?): Course = mem.getOrPut("${run.r.id}|${run.di}|${run.d.prof[run.pi].pat}|${ix.generated}|${ml != null}") { make(run.d, run.di, run.ps, ix, ml) }
        /** droga szukana w przebiegu dla kolejnych przystanków: odległości od początku albo null, gdy któryś jest dalej niż [max] m albo nie po kolei */
        private fun along(c: Course, p: List<Stop>, max: Double): DoubleArray? { val s = DoubleArray(p.size); var from = 1; val n = c.lat.size
            for (q in p.indices) { val x = p[q]; var bd = 1e18; var bi = -1; var bsv = 0.0; val cs = Math.cos(x.lat * Math.PI / 180); val od = if (q > 0) s[q - 1] else 0.0
                for (i in from until n) { val ax = (c.lon[i - 1] - x.lon) * cs * 111320; val ay = (c.lat[i - 1] - x.lat) * 110540; val dx = (c.lon[i] - x.lon) * cs * 111320 - ax; val dy = (c.lat[i] - x.lat) * 110540 - ay; val l2 = dx * dx + dy * dy
                    val u = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val w = Math.hypot(ax + u * dx, ay + u * dy); if (w < bd - 1e-6) { bd = w; bi = i; bsv = c.cum[i - 1] + u * (c.cum[i] - c.cum[i - 1]) } }
                if (bi < 0 || bd > max) return null; s[q] = maxOf(bsv, od); from = bi }
            return s }
        private fun course(s: Shape, p: List<Stop>) = Course(DoubleArray(s.size) { s.lat(it) }, DoubleArray(s.size) { s.lon(it) }, null, p)
        /**
         * Przystanki po kolei wzdłuż przebiegu: trasa podstawowa kierunku, potem przebieg wariantu o tych samych przystankach (z pliku mapy), a gdy żaden nie pasuje w całości –
         * każdy odcinek osobno z tego przebiegu linii, który przez oba przystanki przechodzi. Prosto tylko tam, gdzie linia nie ma żadnego przebiegu.
         */
        fun make(d: Dir, di: Int, ps: IntArray, ix: Index, ml: MapLine?): Course {
            val ids = ps.map { d.stops[it].id }; val p = ids.map { ix.stops[it] ?: Stop("", "", "", 0.0, 0.0, "", false) }; val z = p.filter { it.lat != 0.0 }
            val sh = d.shape?.takeIf { it.size >= 4 }?.let { course(Shape(it), p) }
            if (z.size == p.size && p.size > 1) {
                sh?.let { c -> along(c, p, 44.5)?.let { return Course(c.lat, c.lon, it, p) } }
                val vr = ml?.vr.orEmpty().sortedBy { if (it.d == di) 0 else 1 }.filter { it.shape.size > 1 }
                vr.firstOrNull { it.stops == ids }?.let { v -> val c = course(v.shape, p); along(c, p, 300.0)?.let { return Course(c.lat, c.lon, it, p) } }
                val wz = listOfNotNull(sh) + vr.map { course(it.shape, emptyList()) }
                if (wz.isNotEmpty()) { val la = ArrayList<Double>(); val lo = ArrayList<Double>(); val nr = IntArray(p.size); la.add(p[0].lat); lo.add(p[0].lon); var ost = -1
                    for (q in 1 until p.size) { val para = listOf(p[q - 1], p[q]); val prosto = distM(p[q - 1].lat, p[q - 1].lon, p[q].lat, p[q].lon); var naj: Pair<Course, DoubleArray>? = null; var koszt = 1e18
                        for ((i, c) in wz.withIndex()) for (x in pary(c, para)) { val k = x[1] - x[0] + 4 * (x[2] + x[3]) + if (i == ost) 0.0 else 15.0; if (x[1] - x[0] <= prosto * 4 + 600 && k < koszt) { koszt = k; naj = c to x; nr[q] = i } }
                        naj?.let { (c, x) -> ost = nr[q]; val a = c.atS(x[0]); val b = c.atS(x[1]); if (q == 1) { la[0] = a[0]; lo[0] = a[1] } else { la.add(a[0]); lo.add(a[1]) }; c.between(x[0], x[1]).forEach { i -> la.add(c.lat[i]); lo.add(c.lon[i]) }; la.add(b[0]); lo.add(b[1]) } ?: run { ost = -1; la.add(p[q].lat); lo.add(p[q].lon) }
                        nr[q] = la.size - 1 }
                    val c = Course(la.toDoubleArray(), lo.toDoubleArray(), null, p); return Course(c.lat, c.lon, DoubleArray(p.size) { c.cum[nr[it]] }, p) } }
            val c = Course(DoubleArray(z.size) { z[it].lat }, DoubleArray(z.size) { z[it].lon }, null, p); return if (z.size == p.size) Course(c.lat, c.lon, c.cum, p) else c
        }
        /** przebieg zmienionej trasy: każdy odcinek z najkrótszego przebiegu linii, która jedzie z jednego przystanku prosto do drugiego; prosto tylko tam, gdzie żadna nie jedzie */
        fun odcinkami(ids: List<String>, p: List<Stop>, linie: Collection<MapLine>): Course { val la = arrayListOf(p[0].lat); val lo = arrayListOf(p[0].lon); val nr = IntArray(p.size); val chce = HashMap<String, ArrayList<Pair<Course, Int>>>(); val pary = (1 until ids.size).mapTo(HashSet()) { ids[it - 1] + ">" + ids[it] }
            linie.forEach { l -> l.vr.forEach { v -> if (v.shape.size > 1) { var c: Course? = null; for (i in 1 until v.stops.size) { val k = v.stops[i - 1] + ">" + v.stops[i]; if (k in pary) chce.getOrPut(k) { ArrayList() }.add((c ?: course(v.shape, emptyList()).also { c = it }) to i) } } } }
            for (q in 1 until p.size) { val para = listOf(p[q - 1], p[q]); chce[ids[q - 1] + ">" + ids[q]]?.mapNotNull { (c, _) -> pary(c, para).minByOrNull { it[1] - it[0] }?.let { c to it } }?.minByOrNull { (_, x) -> x[1] - x[0] }?.let { (c, x) -> val a = c.atS(x[0]); val b = c.atS(x[1]); if (q == 1) { la[0] = a[0]; lo[0] = a[1] } else { la.add(a[0]); lo.add(a[1]) }; c.between(x[0], x[1]).forEach { i -> la.add(c.lat[i]); lo.add(c.lon[i]) }; la.add(b[0]); lo.add(b[1]) } ?: run { la.add(p[q].lat); lo.add(p[q].lon) }
                nr[q] = la.size - 1 }
            val c = Course(la.toDoubleArray(), lo.toDoubleArray(), null, p); return Course(c.lat, c.lon, DoubleArray(p.size) { c.cum[nr[it]] }, p) }
        /** miejsca na przebiegu, w których są kolejno oba przystanki (do 80 m od niego): od, do, odległości przystanków */
        private fun pary(c: Course, p: List<Stop>): List<DoubleArray> { val m = p.map { x -> val o = ArrayList<DoubleArray>(); val cs = Math.cos(x.lat * Math.PI / 180); var bd = 1e9; var bs = 0.0
                for (i in 1 until c.lat.size) { val ax = (c.lon[i - 1] - x.lon) * cs * 111320; val ay = (c.lat[i - 1] - x.lat) * 110540; val dx = (c.lon[i] - x.lon) * cs * 111320 - ax; val dy = (c.lat[i] - x.lat) * 110540 - ay; val l2 = dx * dx + dy * dy
                    val u = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val w = Math.hypot(ax + u * dx, ay + u * dy)
                    if (w > 80) { if (bd < 81) o.add(doubleArrayOf(bs, bd)); bd = 1e9 } else if (w < bd) { bd = w; bs = c.cum[i - 1] + u * (c.cum[i] - c.cum[i - 1]) } }
                if (bd < 81) o.add(doubleArrayOf(bs, bd)); o }
            return m[0].flatMap { a -> m[1].filter { it[0] > a[0] + 1 }.map { b -> doubleArrayOf(a[0], b[0], a[1], b[1]) } } }
    }
}
