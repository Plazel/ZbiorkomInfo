package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject

/** Komunikat przewoźnika. info – aktualność, nie zmiana w ruchu; box – ramka nad listą linii. */
class Alert(val title: String, val text: String, val url: String, val lines: List<String>, val from: Long?, val to: Long?, val info: Boolean, val rail: Boolean = false, val box: Boolean = false, val id: String? = null, /** kolejność w liście (Berlin: najpierw duże zmiany) */ val prio: Int = 0,
    /** treść przewoźnika bez tłumaczenia – z niej odczytywane są objazdy ([Objazdy]) */ val title0: String = title, val text0: String = text, /** oznaczone przez przewoźnika jako aktualność */ val info0: Boolean = false, /** Berlin: rodzaj zmiany, odcinek „A ↔ B” i stacja */ val rodzaj: String? = null, val odcinek: String? = null, val stacja: String? = null) {
    /** klucz przeczytanej aktualności – ten sam co na stronie */ val newsKey: String get() = id ?: (title + "|" + text.take(80))
    val key: String get() = title + "|" + text.length
}

/** Komunikaty o utrudnieniach i aktualności – z tych samych źródeł co na stronie. */
class Alerts(val feeds: Feeds, val city: String) {
    private val grp = if (city in TRI_CITIES) "tri" else city
    private val tram by lazy { if (city == "ber") feeds.src.index("ber").routes.filter { it.t == "tram" }.map { it.n }.toSet() else emptySet() }

    fun load(): List<Alert> {
        val now = feeds.clock.ms(); val out = ArrayList<Alert>()
        val jobs = ArrayList<() -> List<Alert>>()
        if (grp == "tri") jobs.add { feeds.json(Feeds.PROXY + "alerts", 120000)?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asJsonObject }?.map { alert(it, null) }.orEmpty() }
        RT[grp]?.forEach { u -> jobs.add { rt(u, now) } }
        if (grp in JSON) jobs.add { local(now) }
        RAIL[grp]?.let { (re, ag) -> ag.forEach { (a, all) -> jobs.add { rail(a, all, re, now) } } }
        jobs.add { announcements(now) }
        val seen = HashSet<String>()
        Live.par(jobs) { it() }.forEach { l -> l?.forEach { if (it.title.isNotEmpty() && seen.add(it.title)) out.add(it) } }
        return out
    }

    private fun rt(u: String, now: Long): List<Alert> = feeds.raw(u, 120000)?.let { b -> runCatching { GtfsRt.alerts(b, now) }.getOrNull() }.orEmpty().map { Alert(it.title, it.text, it.url.ifEmpty { PAGE[grp] ?: "" }, it.routes, it.from, it.to, info(it.title, it.url, it.routes, false)) }

    /** komunikaty przewoźników kolejowych dotyczące miasta */
    private fun rail(ag: String, all: Boolean, re: Regex, now: Long): List<Alert> = feeds.raw("https://api.zbiorkom.live/api6-open/pkp/gtfsRealtime/$ag/serviceAlerts", 120000)?.let { b -> runCatching { GtfsRt.alerts(b, now) }.getOrNull() }.orEmpty().filter { a ->
        val trip = a.trips.isNotEmpty() && a.routes.isEmpty() && a.stops.isEmpty(); re.containsMatchIn(a.title) || !trip && (all || re.containsMatchIn(a.text.take(240))) }.map { Alert(it.title, it.text, it.url, emptyList(), it.from, it.to, ROZKL.containsMatchIn(it.title), rail = true) }

    /** pliki zebrane przez stronę (data/alerts_*.json) – odświeżane razem z nią */
    private fun local(now: Long): List<Alert> { val j = (feeds.src.file("alerts_$grp.json") ?: return emptyList()).json()?.asJsonObject ?: return emptyList(); val page = j.s("url")
        return j.arr("alerts").map { it.asJsonObject }.filter { a -> val s = isoMs(a.s("start")); val e = isoMs(a.s("end")); (s == null || s <= now + (if (grp == "ber") 0 else 3 * 86400000L)) && (e == null || e >= now) }.map { alert(it, page) }.sortedBy { it.prio } }

    private fun alert(o: JsonObject, page: String?): Alert { val t = o.s("title") ?: ""; val u = o.s("url")?.ifEmpty { null } ?: page ?: ""; val l = o.arr("lines").map { it.asString }
        return Alert(if (grp == "ber") Bvg.title(t, o.s("station") ?: "", l) else t, (o.s("text") ?: "").let { if (grp == "ber") Bvg.text(it) else it }, u, l, isoMs(o.s("start")), isoMs(o.s("end")), if (grp == "ber") false else o["info"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true || info(t, u, l, false), id = o.s("id")?.takeIf { grp == "tri" }, prio = if (grp != "ber") 0 else if (Regex("Haltestelle verlegt", RegexOption.IGNORE_CASE).containsMatchIn(t)) 2 else if (BIG.containsMatchIn(t) || l.any { it.matches(Regex("U\\d.*")) || it in tram }) 0 else 1, title0 = t, text0 = o.s("text") ?: "", info0 = o["info"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true, rodzaj = o.s("kind"), odcinek = o.s("stretch"), stacja = o.s("station")) }

    /** ogłoszenia administratora strony; dopóki nic nie zapisał – uwaga o rozkładach Krynicy */
    private fun announcements(now: Long): List<Alert> { val cs = if (grp == "tri") listOf("gda", "sop", "gdy", "all") else listOf(grp); val j = feeds.json(Feeds.PROXY + "konto/konfig", 600000)?.takeIf { it.isJsonObject }?.asJsonObject
        if (j == null || !j.has("ann") || !(j["annSet"]?.takeIf { it.isJsonPrimitive }?.asBoolean ?: j.arr("ann").any())) return if (grp == "km") listOf(KM) else emptyList()
        return j.arr("ann").map { it.asJsonObject }.filter { a -> a.s("c") in cs && (isoMs(a.s("from")) ?: 0) <= now && (isoMs(a.s("to")) ?: Long.MAX_VALUE) > now }.map { Alert(it.s("title") ?: "", (it.s("text") ?: "").replace(TAG, ""), "", emptyList(), isoMs(it.s("from")), isoMs(it.s("to")), false, box = it["box"]?.takeIf { b -> b.isJsonPrimitive }?.asBoolean ?: false) } }

    companion object {
        private fun zb(c: String) = "https://api.zbiorkom.live/api6-open/$c/gtfsRealtime/default/serviceAlerts"
        private val RT = mapOf("waw" to listOf(zb("warsaw")), "lub" to listOf(zb("lublin")), "wro" to listOf(zb("wroclaw")), "krk" to listOf("https://gtfs.ztp.krakow.pl/ServiceAlerts_A.pb", "https://gtfs.ztp.krakow.pl/ServiceAlerts_T.pb"))
        private val JSON = setOf("ldz", "wro", "ber", "prg", "poz", "byd", "ns", "wej"); private val PAGE = mapOf("krk" to "https://ztp.krakow.pl/kmk/komunikaty")
        private val RAIL = mapOf("tri" to (Regex("gda[nń]sk|gdyni|sopot", RegexOption.IGNORE_CASE) to listOf("SKMT" to true, "PR" to false, "IC" to false)), "waw" to (Regex("warszaw", RegexOption.IGNORE_CASE) to listOf("SKM" to true, "KM" to false, "PR" to false, "IC" to false)),
            "krk" to (Regex("krak[oó]w", RegexOption.IGNORE_CASE) to listOf("KML" to false, "PR" to false, "IC" to false)), "poz" to (Regex("pozna[nń]", RegexOption.IGNORE_CASE) to listOf("KW" to false, "PR" to false, "IC" to false)))
        private val BIG = Regex("Sperrung|Ersatzverkehr|Unterbrechung|Kein Halt", RegexOption.IGNORE_CASE)
        /** aktualności przewoźnika – ta sama lista co w sekcji Aktualności na stronie (wiadomości WTP Warszawa nie są dostępne do pobrania) */ fun news(l: List<Alert>, city: String) = if (city == "waw") emptyList() else l.filter { it.info && !it.rail }
        /** utrudnienia w mieście; komunikaty kolejowe są tylko na tablicach stacji */ fun traffic(l: List<Alert>) = l.filter { !it.info && !it.rail }
        /** utrudnienia na tablicy przystanku: na stacji kolejowej – przewoźników kolejowych, gdzie indziej – miejskie */ fun board(l: List<Alert>, kolej: Boolean) = l.filter { !it.info && it.rail == kolej }
        private val TAG = Regex("</?[biu]>"); private val ROZKL = Regex("rozk[łl]ad\\p{L}* jazdy", RegexOption.IGNORE_CASE)
        private val KM = Alert("Uwaga dotycząca komunikacji gminy Krynica-Zdrój", "Ze względu na brak dostępu do aktualnych i pozbawionych błędów merytorycznych rozkładów jazdy dla linii organizowanych przez Krynicę-Zdrój rozkłady linii od 10 do 18 mogą zawierać błędy. Numeracja linii służy jedynie lepszej organizacji strony i nie jest stosowana przez przewoźnika. Przy sprawdzaniu rozkładów zaleca się korzystanie z wyszukiwarki połączeń i linii łączonych.", "", emptyList(), null, null, false, box = true)
        private val IU = setOf(RegexOption.IGNORE_CASE)
        private val CHG = Regex("zmian\\p{L}* (tras|rozkład|przystank|kurs|w kursowaniu|organizacji)|objazd|zawiesz|wstrzym|utrudni|zamkni|skróc|awari|opóźni|nie kursuj|przeniesi|nieczynn|zastępcz|wyłącz|zdarzeni|wypad|kolizj", IU)
        private val LNS = Regex("(?:^|[\\s(])(?:Lini[aei]|linii|tramwaj\\p{L}*|autobus\\p{L}*|trolejbus\\p{L}*)\\s+(?:nr\\s+)?[A-Z]{0,2}\\d{1,3}[A-Z]?(?![\\p{L}\\d])", IU)
        private val STP = Regex("lokalizacj\\p{L}* przystank|przystank\\p{L}* tymczas", IU); private val HM = Regex("^\\s*\\d{1,2}:\\d{2}\\s")
        fun info(t: String, url: String, lines: List<String>, kind: Boolean): Boolean {
            if ("ztm.gda.pl/komunikaty/" in url || HM.containsMatchIn(t) || LNS.containsMatchIn(t) || CHG.containsMatchIn(t) || STP.containsMatchIn(t)) return false
            return "/aktualnosci/pozostale/" in url || lines.isEmpty() && !kind
        }

        /** komunikaty dotyczące linii: po podanych numerach, a gdy ich nie ma – po numerze wymienionym w tekście */
        fun forLine(r: Route, l: List<Alert>): List<Alert> {
            val re = Regex("(?:lini\\p{L}*|tramwaj\\p{L}*|autobus\\p{L}*|Linie|Tram|Bus|linky?|l\\.)\\s*:?\\s+(?:nr\\.?\\s*)?(?:[A-Z]{0,2}\\d{1,3}[A-Z]?(?:\\s*,\\s*|\\s+(?:i|oraz|und|a|and)\\s+))*" + Regex.escape(r.n) + "(?![\\p{L}\\d])", IU)
            return l.filter { a -> !a.rail && !a.box && (if (a.lines.isNotEmpty()) r.n in a.lines else re.containsMatchIn(a.title + "\n" + a.text)) }
        }
        private val TL = Regex("^\\s*(?:linia|linie|linii|line|lines|linie\\s+nr\\.?)\\s+([\\p{L}\\d]+(?:\\s*(?:,|i|oraz|und|and|a)\\s*[\\p{L}\\d]+)*)\\s*[:–-]\\s*", IU); private val AND = Regex("\\s*(?:,|(?<![\\p{L}\\d])(?:i|oraz|und|and|a)(?![\\p{L}\\d]))\\s*")
        /** nagłówek bez przedrostka „Linia 11:”, gdy numery są pokazane obok jako znaki */
        fun title(a: Alert): String { val m = TL.find(a.title) ?: return a.title; val n = m.groupValues[1].split(AND).filter { it.isNotEmpty() }; val s = a.lines.map { it.uppercase() }.toSet(); if (n.isEmpty() || !n.all { it.uppercase() in s }) return a.title
            val r = a.title.drop(m.value.length); return if (r.isEmpty()) a.title else r.replaceFirstChar { it.uppercase() } }
        private val WS = Regex("[\\s\\u00a0\\u202f]+"); private val HEAD = Regex("^(?:Linia|Linie|Linii|Line|Lines|Linka|Linky|Linien)\\s+(?:nr\\s+)?[\\p{L}\\d-]{1,6}(?:\\s*(?:,|i|oraz|und|a|and|&)\\s*[\\p{L}\\d-]{1,6})*\\s*:?$"); private val BUL = Regex("^[•·▪-]$"); private val BRK = Regex("^\\[(.+)]$")
        /** akapity treści: tekst i czy to nagłówek części („Linia 6:”) */
        fun paragraphs(a: Alert): List<Pair<String, Boolean>> {
            val out = ArrayList<String>(); a.text.replace("**", "").split('\n').map { it.replace(WS, " ").trim() }.forEach { x -> if (x.isEmpty()) return@forEach; val p = out.lastOrNull()
                if (p != null && BUL.matches(p)) out[out.size - 1] = "• $x"
                else if (p != null && p.last() !in ".!?:;…”»)\"" && !HEAD.matches(p) && (x[0].isLowerCase() || x[0] in "(„\"")) out[out.size - 1] = "$p $x" else out.add(x) }
            if (out.isNotEmpty() && out[0].equals(a.title.trim(), true)) out.removeAt(0)
            return out.map { x -> BRK.find(x)?.let { it.groupValues[1] to true } ?: (x to HEAD.matches(x)) }
        }
    }
}

/** Skąd pochodzą rozkłady przewoźnika: nazwa i adres (te same podpisy co na stronie). */
object Sources {
    private val T: Map<String, Pair<String, String>> = listOf(
        listOf("ZTM Gdańsk") to ("ZTM Gdańsk" to "https://ckan.multimediagdansk.pl/dataset/tristar"),
        listOf("ZKM Gdynia") to ("ZKM Gdynia" to "https://zkmgdynia.pl"),
        listOf("ZDMiKP Bydgoszcz", "MZK Wejherowo") to ("mkuran.pl" to "https://mkuran.pl/gtfs/"),
        listOf("ZTM Poznań") to ("ZTM Poznań" to "https://www.ztm.poznan.pl/pl/dla-deweloperow/"),
        listOf("MPK Łódź") to ("ZDiT Łódź" to "https://otwarte.miasto.lodz.pl"),
        listOf("MPK Wrocław", "ZTM Lublin", "ZTM Warszawa") to ("zbiorkom.live" to "https://zbiorkom.live"),
        listOf("DPB Bratislava") to ("DPB (data.bratislava.sk)" to "https://data.bratislava.sk/pages/gtfs_navod"),
        listOf("GVB Amsterdam", "HTM Den Haag") to ("OVapi" to "https://gtfs.ovapi.nl/"),
        listOf("Ruter Oslo", "Skyss Bergen") to ("Entur" to "https://developer.entur.org/"),
        listOf("DPMB Brno") to ("KORDIS JMK (data.brno.cz)" to "https://data.brno.cz/datasets/379d2e9a7907460c8ca7fda1f3e84328/about"),
        listOf("DPO Ostrava") to ("CIS JŘ – Patrick Zandl (CC BY 4.0)" to "https://github.com/tangero/jizdni-rady-czech-republic"),
        listOf("PID Praha") to ("PID" to "https://pid.cz/o-systemu/opendata/"),
        listOf("ZTM GZM") to ("ZTM GZM (otwartedane.metropoliagzm.pl)" to "https://otwartedane.metropoliagzm.pl"),
        listOf("MVG München") to ("MVV" to "https://www.mvv-muenchen.de/fahrplanauskunft/fuer-entwickler/opendata/index.html"),
        listOf("KVB Köln") to ("VRS" to "https://www.vrs.de/fahren/fahrplanauskunft/opendata-/-openservice"),
        listOf("SVF Frankfurt (Oder)", "VBB Berlin") to ("VBB" to "https://www.vbb.de/vbb-services/api-open-data/datensaetze/"),
        listOf("traffiQ Frankfurt") to ("gtfs.de" to "https://gtfs.de"),
        listOf("SAD Prešov") to ("SAD Prešov" to ""),
        listOf("hvv Hamburg") to ("hvv (Transparenzportal Hamburg)" to "https://suche.transparenz.hamburg.de/?q=hvv%20gtfs"),
        listOf("ZTP Kraków") to ("ZTP Kraków" to "https://gtfs.ztp.krakow.pl"),
        listOf("MPK Nowy Sącz") to ("MPK Nowy Sącz" to "https://www.mpk.nowysacz.pl"),
        listOf("RAFATEX") to ("RAFATEX" to "https://www.rafatex.pl/rozklad.html"),
        listOf("Gmina Podegrodzie") to ("Komunikacja Gminy Podegrodzie" to "https://komunikacjapodegrodzie.pl/rozklad-jazdy/"),
        listOf("KVG Kiel", "Autokraft Kiel GmbH", "Aktiv Bus Flensburg", "Verkehrsbetriebe Schleswig-Flensburg GmbH", "Norddeutsche Verkehrsbetriebe NF Mitte", "DB Regio AG Nord", "Nordbahn (direkt)", "Dänische Staatsbahnen") to ("NAH.SH (opendata.schleswig-holstein.de)" to "https://opendata.schleswig-holstein.de/dataset?q=gtfs"),
    ).flatMap { (k, v) -> k.map { it to v } }.toMap()
    private val RAIL = Regex("^(Koleje |POLREGIO|PKP |SKM Warszawa|Warszawska Kolej Dojazdowa)")
    fun of(op: String): Pair<String, String>? = T[op] ?: when {
        RAIL.containsMatchIn(op) -> "zbiorkom.live" to "https://zbiorkom.live"
        op.startsWith("Zapopradzie") -> "Zapopradzie" to "https://zapopradzie.pl"
        op.startsWith("MPGK") -> "MPGK Krynica-Zdrój" to "https://mpgk-krynica.pl"
        op.startsWith("Linia transgraniczna") -> "krynica.org.pl" to "https://krynica.org.pl"
        else -> null
    }
}
