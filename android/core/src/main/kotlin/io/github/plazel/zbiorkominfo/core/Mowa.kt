package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Część zapowiedzi: tekst i język głosu, którym jest czytana. „ ‖ ” w tekście – przerwa między komunikatami. */
data class Czesc(val t: String, val l: String)

/** Ustawienia zapowiedzi: język słów wokół nazwy, dodatkowe komunikaty (przesiadki, koniec trasy), nazwy stacji także po angielsku, słowo „Przystanek” zamiast gongu. */
class OpcjeMowy(val lang: String = "pl", val extra: Boolean = true, val en: Boolean = false, val slowo: Boolean = false)

/**
 * Teksty zapowiedzi mSIP i mKomputera – te same co na stronie (gdSegs, gdNameSaid…): skróty czytane w całości, liczebniki słowami, miejscowość oddzielona od nazwy.
 * Słowniki (miejscowości, tłumaczenia dworców) są w mowa.json, robionym ze strony skryptem t/android/mowa.mjs; zgodność sprawdza PorownajMowe.
 */
class Mowa(private val ix: Index, private val city: String) {
    val jezykNazw = JEZYK[city] ?: "pl"
    private val tri = city in setOf("gda", "sop", "gdy", "wej", "all")
    private val towns by lazy { slowa.towns("towns") }
    private val townRe by lazy { Regex("^(" + towns.joinToString("|") { Regex.escape(it) } + ")\\s+(?=\\S)(.+)$") }
    private val triRe by lazy { Regex("^(" + slowa.towns("tri").sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")\\s+(\\p{Lu}.*)$") }
    private val km: Set<String> by lazy { val a = LinkedHashSet(slowa.towns("townsX")); ix.stops.values.forEach { if (it.area == "km" && !KMX.containsMatchIn(it.name)) a.add(it.name) }
        a.filterTo(HashSet()) { x -> x.endsWith(" Zdrój") || x.split(' ').let { w -> (1 until w.size).none { w.subList(0, it).joinToString(" ") in a } } } }
    private val metro: Map<String, Set<String>> by lazy { val o = HashMap<String, HashSet<String>>(); ix.routes.filter { it.cat == "metro" && "prg" in it.cities }.forEach { r -> r.sn.forEach { o.getOrPut(it) { HashSet() }.add(r.n) } }; o }

    private fun townSplit(n: String): Pair<String, String>? { val m = townRe.find(n) ?: return null; return if (m.groupValues[2][0] in "-–") null else m.groupValues[1] to m.groupValues[2] }
    private fun townSay(t: String, name: String): String { val ts = townSplit(name) ?: return t; return if (!SAME_ST.containsMatchIn(ts.second) && name in t) t.split(name).joinToString(ts.first + ": " + DASHP.replace(ts.second, " – ")) else t }

    /** [next] – następny przystanek (inaczej: przystanek, na którym pojazd stoi), [last] – kraniec, [req] – na żądanie, [zone] – zmiana strefy; [rail] – pociąg, [linia] – numer linii */
    fun segs(next: Boolean, name: String, last: Boolean, req: Boolean, zone: Boolean, rail: Boolean, linia: String, o: OpcjeMowy): List<Czesc> =
        segs0(next, name, last, req, zone, rail, linia, o).map { (t, l) -> Czesc(when (l) { "pl" -> fix(townSay(t, name)); "cs" -> LINKY.replace(t, "linky es"); "sk" -> sk(t); else -> t }, l) }

    private fun segs0(next: Boolean, name: String, last: Boolean, req: Boolean, zone: Boolean, rail: Boolean, linia: String, o: OpcjeMowy): List<Pair<String, String>> {
        val l = o.lang; val nl = jezykNazw; val tx = TXT.getValue(l); val st = if (rail) 2 else 0; val out = ArrayList<Triple<String, String, Int>>()
        if (next) out.add(Triple(tx[st] + ":", l, 0)) else if (o.slowo && l in STOPW) out.add(Triple(STOPW.getValue(l), l, 0))
        out.add(Triple(said(name, nl), nl, 1))
        val tr = if (l != "pl" && nl == "pl" && (STN.containsMatchIn(name) || rail)) (if (l == "en") railEn(name) else null) ?: parts(name, l) else null
        if (l == "pl" && nl != "pl") trnPl(name, nl)?.let { out.add(Triple("$it.", "pl", 2)) }
        fun dodaj(x: List<Pair<String, String>>) = x.forEachIndexed { i, (t, j) -> out.add(Triple(if (i == x.size - 1 && t.last() !in ".!?") "$t." else t, j, 2)) }
        if (tr != null) dodaj(tr)
        if (o.en && nl == "pl" && !(tr != null && l == "en")) enStation(name)?.let { dodaj(it) }
        if (o.extra && l == "cs" && tri) { if (SKM.containsMatchIn(name) || PKM.containsMatchIn(name) || name.startsWith("Toruńska") && name.length == 8) out.add(Triple("Přestup na linky S.", "cs", 3))
            else if (PKPD.containsMatchIn(name) && !name.startsWith("Sucharskiego")) out.add(Triple("Přestup na linky S a další vlakové spoje.", "cs", 3)) }
        if (o.extra && city == "prg") { val ml = metro[name].orEmpty().sorted().filter { it != linia }
            if (ml.isNotEmpty()) { val j = when (l) { "pl" -> " i "; "de" -> " und "; "en" -> " and "; "nl" -> " en "; "no" -> " og "; else -> " a " }; val q = if (ml.size > 1) ml.dropLast(1).joinToString(", ") + j + ml.last() else ml[0]
                out.add(Triple((METRO[l] ?: METRO.getValue("cs")) + q + ".", if (l in METRO) l else "cs", 3)) } }
        if (zone && next) ZONE[l]?.let { out.add(Triple(it, l, 6)) }
        if (last && o.extra) out.add(Triple(tx[st + 1] + ".", l, 4))
        if (req && !last) out.add(Triple(tx[4] + ".", l, 5))
        val a = ArrayList<Triple<String, String, Int>>()
        out.forEach { x -> val p = a.lastOrNull()
            if (p != null && p.second == x.second) a[a.size - 1] = Triple(p.first + (if (p.third >= 3 && x.third >= 3 && p.third != x.third) " ‖ " else if (p.third == x.third || p.third == 0 || p.first.last() in ".!?") " " else if (x.third == 5) ". " else ", ") + x.first, x.second, x.third) else a.add(x) }
        return a.map { it.first to it.second }
    }

    /** nazwa przystanku tak, jak się ją czyta, zakończona kropką */
    fun said(name: String, nl: String = jezykNazw): String { var n = PR.replace(name, "$1Park and Ride")
        if (nl == "pl" && city in TRI_CITIES && !STN.containsMatchIn(n)) triRe.find(n)?.let { if (!TRI_NOT.containsMatchIn(it.groupValues[2])) n = it.groupValues[1] + ": " + it.groupValues[2] }
        if (nl == "pl" && city == "km" && !PKPE.containsMatchIn(n)) { val w = n.split(' '); for (k in w.size - 1 downTo 1) { val p = w.subList(0, k).joinToString(" "); val r = w.subList(k, w.size).joinToString(" "); if (p in km && !KM_NOT.matches(r)) { n = "$p: $r"; break } } }
        if (nl == "pl") {
            n = JP.replace(n, "$1Jana Pawła ")
            n = KING.replace(n) { m -> val d = roman(m.groupValues[3]); if (d == 0) m.value else { val q = ord(d); m.groupValues[1] + m.groupValues[2] + " " + (if (QUEEN.matches(m.groupValues[2])) ej(q) else q) } }
            n = ROMU.replace(n) { m -> val d = roman(m.groupValues[2].uppercase()); if (d == 0) m.value else { val q = ord(d); m.groupValues[1] + (if (FEM.matches(m.groupValues[3])) ej(q) else q) + " " + m.groupValues[3] } }
            n = E2.replace(n, " dwa"); n = E1.replace(n, " jeden")
            n = DATE.replace(n) { m -> val d = m.groupValues[2].toInt(); if (d in 1..31) m.groupValues[1] + ord(d) + " " + m.groupValues[3].lowercase() else m.value }
            n = UNIT.replace(n) { m -> val q = ord(m.groupValues[2].toInt()); m.groupValues[1] + (if (FEM.matches(m.groupValues[3])) ej(q) else q) + " " + m.groupValues[3].lowercase() }
            n = LECIE.replace(n) { m -> val p = pre(m.groupValues[2].toInt()); if (p.isEmpty()) m.value else m.groupValues[1] + p + m.groupValues[3].lowercase() }
            fun cap(w: String, c: String) = if (c == c.uppercase()) w.replaceFirstChar { it.uppercaseChar() } else w
            n = ADW.replace(n) { it.groupValues[1] + cap("dworzec", it.groupValues[2]) + " " }; n = AAUT.replace(n) { it.groupValues[1] + cap("autobusowy", it.groupValues[2]) + " " }; n = APRZ.replace(n) { it.groupValues[1] + cap("przystanek", it.groupValues[2]) + " " }
            n = SPC.replace(n, " ").trim()
        }
        if (nl == "de") DE.forEach { (a, b) -> n = a.replace(n, b) }
        if (city == "ldz") n = LDZ.replace(n, "$1 - $2")
        if (nl == "pl") { n = KRZ.replace(n, "$1Trzech Krzyży"); n = NUM.replace(n) { it.groupValues[1] + card(it.groupValues[2].toInt()) } }
        n = PAUSE.replace(n, ", ")
        return if (n.last() in ".!?") n else "$n."
    }

    /** nazwa przystanku mówiąca, czym jest dworzec albo port, po polsku – do czeskich i niemieckich nazw */
    fun trnPl(name: String, nl: String): String? { TRN_PL[nl]?.forEach { (re, t) -> if (re.containsMatchIn(name)) return t?.let { re.replaceFirst(name, it) } }; return null }

    private fun parts(name: String, l: String): List<Pair<String, String>>? { val w = STW[l] ?: return null; if (name.startsWith("Sucharskiego")) return null
        slowa.trn(name, l)?.let { g -> if (g.any { it.second == "pl" }) return g
            val pl = LEAD.replace(TAIL.replace(DWG.replace(STRZ.replace(name, ""), ""), ""), "").trim(); return if (pl.isNotEmpty() && !ONLY.matches(pl) && g.none { pl in it.first }) g + (pl to "pl") else g }
        fun e(k: String) = listOf(w.getValue(k) to l)
        if (AIR.containsMatchIn(name)) return e("air"); if (FERRY.containsMatchIn(name)) return e("ferry"); if (MAIN.containsMatchIn(name)) return e("main"); if ("Dworzec Centralny" in name) return e("cen")
        if (EAST.containsMatchIn(name)) return e("east"); if (WEST.containsMatchIn(name)) return e("west"); if (BUS.containsMatchIn(name)) return e("bus")
        STR.find(name)?.let { m -> val pl = TAIL.replace(DWG.replace(m.groupValues[1], ""), "").trim(); val k = w.getValue(if (m.groupValues[2] == "PKP") "rail" else "skm"); val u = k.replaceFirstChar { it.uppercaseChar() }
            return if (pl.isNotEmpty()) (if (l == "en") listOf(pl to "pl", k to l) else listOf(u to l, pl to "pl")) else listOf(u to l) }
        return if (DWA.containsMatchIn(name) || RAILST.containsMatchIn(name)) e("st") else null }
    private fun railEn(name: String): List<Pair<String, String>>? { if (name.startsWith("Sucharskiego")) return null; val m = STR.find(name) ?: return null; if (BIG.containsMatchIn(name)) return null
        val pl = TAIL.replace(DWG.replace(m.groupValues[1], ""), "").trim(); val en = if (m.groupValues[2] == "PKP") "railway station" else "suburban train station"; return if (pl.isNotEmpty()) listOf(pl to "pl", en to "en") else listOf(en.replaceFirstChar { it.uppercaseChar() } to "en") }
    private fun enStation(name: String): List<Pair<String, String>>? { if (name.startsWith("Sucharskiego")) return null; if (!ENST.containsMatchIn(name) && !RAILST.containsMatchIn(name)) return null
        railEn(name)?.let { return it }; slowa.trn(name, "en")?.let { return it }; fun e(t: String) = listOf(t to "en")
        if (AIR.containsMatchIn(name)) return e("Airport"); if (FERRY2.containsMatchIn(name)) return e("Ferry Terminal"); if (MAIN.containsMatchIn(name)) return e("Main Station"); if ("Dworzec Centralny" in name) return e("Central Station")
        if (EAST.containsMatchIn(name)) return e("East Station"); if (WEST.containsMatchIn(name)) return e("West Station"); if (BUS2.containsMatchIn(name)) return e("Bus Station")
        STR2.find(name)?.let { m -> val pl = TAIL2.replace(DWG.replace(m.groupValues[1], ""), "").trim(); return if (pl.isNotEmpty()) listOf(pl to "pl", "railway station" to "en") else e("Railway Station") }
        return if (DWZ.containsMatchIn(name) || RAILST.containsMatchIn(name)) e("Station") else null }

    private class Slowa(val o: JsonObject) { fun towns(k: String) = o.getAsJsonArray(k).map { it.asString }
        fun trn(n: String, l: String): List<Pair<String, String>>? = o.getAsJsonObject("trn").getAsJsonObject(n)?.getAsJsonArray(l)?.map { it.asJsonArray[0].asString to it.asJsonArray[1].asString } }

    companion object {
        private val slowa by lazy { Slowa(Mowa::class.java.getResourceAsStream("/mowa.json")!!.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }) }
        val JEZYK = mapOf("prg" to "cs", "bts" to "sk", "fl" to "de", "ber" to "de", "ham" to "de", "ffo" to "de", "muc" to "de", "kol" to "de", "kie" to "de", "ffm" to "de", "brn" to "cs", "ost" to "cs", "ams" to "nl", "haa" to "nl", "osl" to "no", "brg" to "no")
        val TXT = mapOf("pl" to listOf("Następny przystanek", "Przystanek końcowy", "Następna stacja", "Stacja końcowa", "Przystanek na żądanie"), "de" to listOf("Nächste Haltestelle", "Endhaltestelle", "Nächster Halt", "Endstation", "Halt auf Verlangen"),
            "en" to listOf("Next stop", "Last stop", "Next station", "Last station", "Request stop"), "cs" to listOf("Příští zastávka", "Konečná zastávka", "Příští stanice", "Konečná stanice", "Zastávka na znamení"), "sk" to listOf("Nasledujúca zastávka", "Konečná zastávka", "Nasledujúca stanica", "Konečná stanica", "Zastávka na znamenie"),
            "nl" to listOf("Volgende halte", "Eindhalte", "Volgend station", "Eindstation", "Halte op verzoek"), "no" to listOf("Neste holdeplass", "Endeholdeplass", "Neste stasjon", "Endestasjon", "Holdeplass på signal"))
        private val ZONE = mapOf("pl" to "Uwaga! Zmiana strefy taryfowej.", "en" to "Attention! Fare zone change.", "de" to "Achtung! Wechsel der Tarifzone.", "cs" to "Pozor! Změna tarifního pásma.", "sk" to "Pozor! Zmena tarifného pásma.", "nl" to "Let op! Wijziging van tariefzone.", "no" to "Obs! Ny takstsone.")
        private val STOPW = mapOf("pl" to "Przystanek:", "en" to "Stop:", "de" to "Haltestelle:", "cs" to "Zastávka:", "sk" to "Zastávka:", "nl" to "Halte:", "no" to "Holdeplass:")
        private val METRO = mapOf("nl" to "Overstappen op metrolijn ", "no" to "Bytte til T-bane linje ", "cs" to "Přestup na metro ", "sk" to "Prestup na metro ", "pl" to "Przesiadka do metra, linia ", "de" to "Umstieg zur Metro, Linie ", "en" to "Change here for metro line ")
        private val STW = mapOf("en" to mapOf("main" to "Main Station", "cen" to "Central Station", "east" to "East Station", "west" to "West Station", "bus" to "Bus Station", "air" to "Airport", "ferry" to "Ferry Terminal", "rail" to "railway station", "skm" to "suburban train station", "st" to "station"),
            "de" to mapOf("main" to "Hauptbahnhof", "cen" to "Zentralbahnhof", "east" to "Ostbahnhof", "west" to "Westbahnhof", "bus" to "Busbahnhof", "air" to "Flughafen", "ferry" to "Fährterminal", "rail" to "Bahnhof", "skm" to "S-Bahn-Station", "st" to "Bahnhof"),
            "cs" to mapOf("main" to "hlavní nádraží", "cen" to "centrální nádraží", "east" to "východní nádraží", "west" to "západní nádraží", "bus" to "autobusové nádraží", "air" to "letiště", "ferry" to "přístaviště trajektů", "rail" to "nádraží", "skm" to "zastávka příměstské železnice", "st" to "nádraží"),
            "sk" to mapOf("main" to "hlavná stanica", "cen" to "centrálna stanica", "east" to "východná stanica", "west" to "západná stanica", "bus" to "autobusová stanica", "air" to "letisko", "ferry" to "prístav trajektov", "rail" to "železničná stanica", "skm" to "zastávka prímestskej železnice", "st" to "stanica"))

        // granica słowa jak na stronie (tylko litery A–Z, cyfry i „_”) – Android i komputer rozumieją samo \b inaczej
        private const val B = "(?:(?<=[A-Za-z0-9_])(?![A-Za-z0-9_])|(?<![A-Za-z0-9_])(?=[A-Za-z0-9_]))"
        private fun re(p: String, i: Boolean = false) = Regex(p.replace("\\b", B), if (i) setOf(RegexOption.IGNORE_CASE) else emptySet())
        private val KMX = re("\\s(I|II|PKP)$"); private val SAME_ST = re("^(PKP|SKM|PKM|PKS)(\\s*/?\\s*(PKP|SKM|PKM|PKS))*$"); private val DASHP = re("\\s*[-–]\\s*"); private val LINKY = re("\\blinky S\\b")
        private val STN = re("\\b(PKP|SKM|PKM|PKS|Dworzec|Dw\\.|Lotnisko|Port Lotniczy|Terminal|Prom|Przeprawa|Przystań|(?<!Nowy )Port|Marina|Stacja|Hbf|Bf|Bahnhof|Flughafen|Fähre|Fähranleger|Hafen|nádraží|nádr\\.|letiště|přístaviště|stanica|letisko|prístav|Airport|Station)\\b", true)
        private val SKM = re("\\bSKM\\b"); private val PKM = re("\\bPKM\\b"); private val PKPD = re("\\bPKP\\b|Dworzec G[łl]|^Dworzec PKS$"); private val PKPE = re("\\bPKP$")
        private val PR = re("(^|[^\\p{L}\\d])P\\s*\\+\\s*R(?![\\p{L}\\d])")
        private val TRI_NOT = re("^(I|II|III|IV|PKP|SKM|PKM|Główn[ay]|Dolna|Górna|Dolny|Górny|Dolne|Górne|Wielka|Mała|Wielki|Mały|Wielkie|Małe|Nowy|Nowa|Nowe|Stary|Stara|Stare|Zachód|Wschód|Północ|Południe|Centrum|Zachodnia|Wschodnia|Północna|Południowa|Pętla|Zdrój)(\\s|$)")
        private val KM_NOT = re("(Zdrój|I|II|III|Dolna|Górna|Wielka|Mała|Wyżna|Niżna|Dolny|Górny|Wielki|Mały|Wyżny|Niżny|Dolne|Górne|Wielkie|Małe|Wyżne|Niżne|Nowy|Stary|Nowa|Stara|Nowe|Stare)")
        private const val KINGS = "Jana|Pawła|Władysława|Kazimierza|Zygmunta|Augusta|Stefana|Bolesława|Mieszka|Henryka|Ludwika|Leona|Piusa|Benedykta|Fryderyka|Karola|Ottona|Stanisława|Aleksandra|Mikołaja|Piotra|Jakuba|Wacława|Przemysła|Przemysława|Konrada|Leszka|Jerzego|Ferdynanda|Wilhelma|Ryszarda|Edwarda|Grzegorza|Innocentego|Bonifacego|Klemensa|Sykstusa|Urbana|Franciszka|Gustawa|Waldemara|Eryka|Krystiana|Filipa|Karola|Józefa|Leopolda|Napoleona"
        private const val QUEENS = "Elżbiety|Jadwigi|Katarzyny|Bony|Anny|Marii|Wiktorii|Krystyny|Małgorzaty|Izabeli"
        private val JP = re("(^|[^\\p{L}])JP\\s*(?=II(?![\\p{L}\\d]))"); private val KING = re("(^|[^\\p{L}])($KINGS|$QUEENS)\\s+([IVX]{1,6})(?![\\p{L}\\d])"); private val QUEEN = re("($QUEENS)")
        private val ROMU = re("(^|[^\\p{L}\\d])([IVX]{1,6})\\s+(pułku|batalionu|dywizjonu|korpusu|szwadronu|regimentu|wieku|dywizji|brygady|armii|kompanii|eskadry|flotylli|wojny)(?!\\p{L})", true); private val FEM = re("(dywizji|brygady|armii|kompanii|eskadry|flotylli|wojny)", true)
        private val E2 = re("\\sII$"); private val E1 = re("\\sI$"); private val SPC = re("\\s{2,}"); private val KRZ = re("(^|\\s)3\\s+Krzyży"); private val NUM = re("(^|[\\s,(])(\\d{1,3})(?=$|[\\s,).])"); private val PAUSE = re("\\s+[-–]\\s+"); private val LDZ = re("(\\p{Ll})-(\\p{Lu})(?!urie)")
        private val DATE = re("(^|[^\\p{L}\\d])([12]?\\d|3[01])(?:\\s*-?\\s*go)?\\.?\\s+(stycznia|lutego|marca|kwietnia|maja|czerwca|lipca|sierpnia|września|października|listopada|grudnia)(?!\\p{L})", true)
        private val UNIT = re("(^|[^\\p{L}\\d])([1-9]\\d?)(?:\\s*-?\\s*(?:go|ej))?\\.?\\s+(pułku|batalionu|dywizjonu|korpusu|szwadronu|regimentu|dywizji|brygady|armii|kompanii|eskadry|flotylli)(?!\\p{L})", true)
        private val LECIE = re("(^|[^\\p{L}\\d])(\\d{1,4})\\s*-?\\s*(lecia|lecie|leciu|leciem)(?!\\p{L})", true)
        private val ADW = re("(^|[^\\p{L}])([Dd])w\\.\\s*"); private val AAUT = re("(^|[^\\p{L}])([Aa])ut\\.\\s*"); private val APRZ = re("(^|[^\\p{L}])([Pp])rzyst\\.\\s*")
        private val STRZ = re("\\s*/?\\s*\\b(PKP|SKM|PKM|PKS)\\b"); private val DWG = re("\\bDworzec\\b|\\bDw\\."); private val DWA = re("\\bDworzec\\b|\\bDw\\."); private val DWZ = re("\\bDworzec\\b"); private val TAIL = re("[/\\-–\\s]+$"); private val TAIL2 = re("[-–\\s]+$"); private val LEAD = re("^[/\\-–\\s]+")
        private val ONLY = re("(Główny|G[łl]\\.|Centralny|Wschodni|Zachodni|Autobusowy)", true); private val AIR = re("Port Lotniczy|Lotnisko", true); private val FERRY = re("Terminal Promowy|\\bProm\\b|Przeprawa", true); private val FERRY2 = re("Terminal Promowy|\\bProm\\b", true)
        private val MAIN = re("Dworzec G[łl]|Dw\\. G[łl]"); private val EAST = re("Dworzec Wsch|Dw\\. Wsch"); private val WEST = re("Dworzec Zach|Dw\\. Zach"); private val BUS = re("Dworzec (PKS|Autobusowy)|\\bPKS\\b", true); private val BUS2 = re("Dworzec (PKS|Autobusowy)", true)
        private val STR = re("^(.*?)\\s*/?\\s*\\b(PKP|SKM|PKM)\\b"); private val STR2 = re("^(.*?)\\s*\\b(PKP|SKM|PKM)\\b"); private val RAILST = re("\\bStacja\\b(?:\\s+kolejowa)?\\s*\\)?\\s*$", true)
        private val BIG = re("Dworzec G[łl]|Dw\\. G[łl]|Dworzec (Centralny|Wsch|Zach|PKS|Autobusowy)|Dw\\. (Wsch|Zach)", true); private val ENST = re("\\bPKP\\b|\\bSKM\\b|\\bPKM\\b|\\bDworzec\\b|\\bDw\\.|Port Lotniczy|Lotnisko|Terminal Promowy|\\bProm\\b", true)

        private val U = listOf("", "pierwszego", "drugiego", "trzeciego", "czwartego", "piątego", "szóstego", "siódmego", "ósmego", "dziewiątego", "dziesiątego", "jedenastego", "dwunastego", "trzynastego", "czternastego", "piętnastego", "szesnastego", "siedemnastego", "osiemnastego", "dziewiętnastego")
        private val T = listOf("", "", "dwudziestego", "trzydziestego", "czterdziestego", "pięćdziesiątego", "sześćdziesiątego", "siedemdziesiątego", "osiemdziesiątego", "dziewięćdziesiątego")
        private fun ord(d: Int) = if (d < 20) U[d] else T[d / 10] + (if (d % 10 > 0) " " + U[d % 10] else "")
        private val EGO = Regex("ego(?![A-Za-z0-9_])"); private fun ej(x: String) = EGO.replace(x, "ej")
        private fun roman(r: String): Int { val v = mapOf('I' to 1, 'V' to 5, 'X' to 10); var t = 0; for (i in r.indices) { val a = v.getValue(r[i]); val b = r.getOrNull(i + 1)?.let { v.getValue(it) } ?: 0; t += if (a < b) -a else a }; return if (t in 1..39) t else 0 }
        private val PU = listOf("", "jedno", "dwu", "trzy", "cztero", "pięcio", "sześcio", "siedmio", "ośmio", "dziewięcio"); private val PN = listOf("dziesięcio", "jedenasto", "dwunasto", "trzynasto", "czternasto", "piętnasto", "szesnasto", "siedemnasto", "osiemnasto", "dziewiętnasto")
        private val PT = listOf("", "", "dwudziesto", "trzydziesto", "czterdziesto", "pięćdziesięcio", "sześćdziesięcio", "siedemdziesięcio", "osiemdziesięcio", "dziewięćdziesięcio")
        private fun pre(d: Int) = when { d == 100 -> "stu"; d == 1000 -> "tysiąc"; d < 10 -> PU[d]; d < 20 -> PN[d - 10]; d < 100 -> PT[d / 10] + PU[d % 10]; else -> "" }
        private val J = listOf("zero", "jeden", "dwa", "trzy", "cztery", "pięć", "sześć", "siedem", "osiem", "dziewięć", "dziesięć", "jedenaście", "dwanaście", "trzynaście", "czternaście", "piętnaście", "szesnaście", "siedemnaście", "osiemnaście", "dziewiętnaście")
        private val D10 = listOf("", "", "dwadzieścia", "trzydzieści", "czterdzieści", "pięćdziesiąt", "sześćdziesiąt", "siedemdziesiąt", "osiemdziesiąt", "dziewięćdziesiąt"); private val H = listOf("", "sto", "dwieście", "trzysta", "czterysta", "pięćset", "sześćset", "siedemset", "osiemset", "dziewięćset")
        private fun card(v: Int): String { if (v < 20) return J[v]; val h = v / 100; val r = v % 100; val w = ArrayList<String>(); if (h > 0) w.add(H[h]); if (r > 0) { if (r < 20) w.add(J[r]) else { w.add(D10[r / 10]); if (r % 10 > 0) w.add(J[r % 10]) } }; return w.joinToString(" ") }

        private val DE = listOf(re("\\bAbzw\\.") to "Abzweigung", re("\\bSt\\.-\\s*") to "Sankt-", re("\\bSt\\.\\s*") to "Sankt ", re("\\bP\\+R\\b") to "Park and Ride", re("\\s*\\(DK\\)") to ", Dänemark", re("\\s*\\(TGZ\\)") to "", re("\\bHLA\\s*/\\s*") to "Handelslehranstalt, ", re("\\bStr\\.") to "Straße",
            re("([a-zäöüß])str\\.") to "$1straße", re("-Str\\.") to "-Straße", re("\\bBf\\.\\s*") to "Bahnhof ", re("\\bCh\\.") to "Chaussee", re("-A\\./") to "-Allee/", re("\\bA\\./") to "Allee/", re("\\bFranz\\.\\s") to "Französisch ", re("\\bKrkhs\\.\\s*") to "Krankenhaus ",
            re("\\bEv\\.\\s") to "Evangelisches ", re("-Zentr\\.") to "-Zentrum", re("\\(b\\.\\s*") to "(bei ", re("\\bDt\\.\\s") to "Deutscher ", re("\\bProm\\.") to "Promenade", re("\\bDoku\\.-zentrum") to "Dokumentationszentrum", re("\\bPl\\.") to "Platz", re("\\bKr\\.\\s") to "Kreis ", re("\\s*/\\s*") to ", ",
            re("^U\\s*\\+\\s*S\\s+") to "U- und S-Bahnhof ", re("^S\\s*\\+\\s*U\\s+") to "S- und U-Bahnhof ", re("^U\\s+") to "U-Bahnhof ", re("^S\\s+") to "S-Bahnhof ", re("\\bBhf\\b\\.?") to "Bahnhof")
        private val TRN_PL = mapOf("cs" to listOf(re("^Hlavní nádraží$") to "Dworzec Główny", re("^Nádraží (.+)$") to "Dworzec $1", re("^(.+) nádraží$") to "Dworzec $1", re("^Náměstí (.+)$") to "Plac $1", re("^(.+) náměstí$") to "Plac $1", re("^Sídliště (.+)$") to "Osiedle $1", re("^Nemocnice (.+)$") to "Szpital $1",
                re("^(.+) nemocnice$") to "Szpital $1", re("^Letiště (.+)$") to "Lotnisko $1", re("^Výstaviště (.+)$") to "Tereny wystawowe $1", re("^Výstaviště$") to "Tereny wystawowe", re("^Hradčanská$") to null),
            "de" to listOf(re("^ZOB$") to "Dworzec autobusowy", re("\\bZOB\\b") to "dworzec autobusowy", re("^Bahnhof$") to "Dworzec kolejowy", re("^(.+) Bahnhof$") to "$1, dworzec kolejowy", re("^Hauptbahnhof$") to "Dworzec Główny", re("^(.+)-Hospital$") to "Szpital $1", re("^(.+)krankenhaus$", true) to "Szpital $1",
                re("^Hafen$") to "Port", re("^(.+) Hafen$") to "$1, port", re("^Rathaus$") to "Ratusz", re("^(.+)schule$", true) to "Szkoła $1", re("^Friedhof$") to "Cmentarz", re("^(.+)friedhof$", true) to "Cmentarz $1", re("^(.+)-?Platz$") to "Plac $1"))

        private const val DWUCZ1 = "Śmigłego|Rydza|Grota|Boya|Bora|Skłodowskiej|Curie|Kossak|Przerwy|Kelles|Bieruta|Konopnickiej|Struga|Leszczyńskiego|Sienkiewicza|Kraszewskiego|Wańkowicza|Orła|Szyc|Ruszczyca|Nałęcz|Starzyńskiego|Wyszyńskiego"
        private const val DWUCZ2 = "Rydza|Śmigłego|Roweckiego|Żeleńskiego|Komorowskiego|Curie|Skłodowskiej|Szczuckiej|Tetmajera|Krajewskiego|Białego|Kozłowskiego"
        private val SAY: List<Pair<Regex, (MatchResult) -> String>> = listOf<Pair<Regex, (MatchResult) -> String>>(re("Groddecka") to { _ -> "Grodeka" }, re("Traugutta") to { _ -> "Trauguta" }, re("Westerplatte") to { _ -> "Westerplate" }, re("\\bMPGK\\b") to { _ -> "Miejskie Przedsiębiorstwo Gospodarki Komunalnej" }, re("\\bZAiKS\\b") to { _ -> "Związek Autorów i Kompozytorów Scenicznych" },
            re("\\bOSP\\b") to { _ -> "Ochotnicza Straż Pożarna" }, re("\\bRSP\\b") to { _ -> "Rolnicza Spółdzielnia Produkcyjna" }, re("\\bGS\\b") to { _ -> "Gminna Spółdzielnia" }, re("\\bUKW\\b") to { _ -> "Uniwersytet Kazimierza Wielkiego" }, re("(^|[^\\p{L}])Ł\\.\\s*(?=\\p{L})") to { m -> m.groupValues[1] + "Łódź " }, re("(^|[^\\p{L}.])Dw\\.\\s*(?=\\p{L})") to { m -> m.groupValues[1] + "Dworzec " },
            re("Gł\\.(?=\\s|$)") to { _ -> "Główny" }, re("(?<!\\p{L})ROS(?!\\p{L})") to { _ -> "er o es" }, re("Św\\.\\s*(\\p{Lu}\\p{L}*)") to { m -> val w = m.groupValues[1]; (if (w.last() in "aą") "Świętego " else if (w.last() in "yi") "Świętej " else "Święty ") + w },
            re("Grudnia\\s*['‘’]70") to { _ -> "Grudnia siedemdziesiątego roku" }, re("Experyment") to { _ -> "Eksperyment" }, re("\\bFoch") to { _ -> "Fosz" }, re("(^|[^\\p{L}])[Pp]l\\.\\s*(?=\\p{Lu})") to { m -> m.groupValues[1] + "Plac " }, re("(\\p{L})\\s*-\\s*Plac ") to { m -> m.groupValues[1] + " – Plac " },
            re("(?<!\\p{L})($DWUCZ1)-($DWUCZ2)(?!\\p{L})") to { m -> m.groupValues[1] + " " + m.groupValues[2] })
        fun fix(t: String) = SAY.fold(t) { x, (a, f) -> a.replace(x, f) }
        private fun w(x: String) = Regex("(?<![\\p{L}.])$x(?![\\p{L}])")
        private val SK = listOf(w("MiÚ") to "Miestny úrad", w("Stn\\.\\s*ÚNS") to "Stanica ústredná nákladná stanica", w("Stn\\.") to "Stanica", w("Pod Dev\\.") to "Pod Devínskou", w("Dev\\.") to "Devínska", w("Nem\\.") to "Nemocnica", w("PD") to "Poľnohospodárske družstvo", w("P\\.\\s*Biskupice") to "Podunajské Biskupice", w("Záh\\.") to "Záhorská", w("V\\.\\s*hrdlo") to "Vlčie hrdlo",
            w("T\\.\\s*P\\.\\s*Kolakoviča") to "Tomislava Poglajena Kolakoviča", w("Nám\\.\\s*A\\.") to "Námestie Andreja", w("Nám\\.\\s*Ľ\\.") to "Námestie Ľudovíta", w("Nám\\.") to "Námestie", w("nám\\.") to "námestie", w("sv\\.") to "svätého", w("nábr\\.") to "nábrežie", w("Slov\\.\\s*nár\\.") to "Slovenský národný", w("Nár\\.\\s*onkol\\.") to "Národný onkologický", w("Ekonom\\.") to "Ekonomická",
            w("Prezident\\.") to "Prezidentská", w("Shop\\.") to "Shopping", w("vod\\.") to "vodných", w("OC") to "obchodné centrum", w("DK") to "Dom kultúry", w("ZŠ") to "Základná škola", w("Úrad BSK") to "Úrad Bratislavského samosprávneho kraja", w("BSK") to "Bratislavský samosprávny kraj", w("SR") to "Slovenskej republiky", w("SNP") to "Slovenského národného povstania", w("SND") to "Slovenské národné divadlo",
            w("STU") to "Slovenská technická univerzita", w("NÚSCH") to "Národný ústav srdcových a cievnych chorôb", w("ČOV") to "Čistiareň odpadových vôd", w("MVE") to "Malá vodná elektráreň", w("VE") to "Vodné elektrárne", w("NKD") to "en ká dé", w("II") to "dva", Regex("(?<!\\d)29\\.\\s*augusta") to "dvadsiateho deviateho augusta", Regex("(?<!\\d)8\\.\\s*mája") to "ôsmeho mája")
        fun sk(t: String) = SK.fold(t) { x, (a, b) -> a.replace(x, b) }
        /** poprawki dla głosów telefonu: nazwy, które czytają źle, zapisane tak, jak się je wymawia (GD_SAY_AS) */
        private val AS = mapOf("Munketoft" to "Mungketoft", "ZOB" to "Zentraler Omnibusbahnhof", "Stolema" to "Stollema", "Washingtonplatz" to "Woschingtenplatz", "Adelby" to "Adelbü", "Adelbyer" to "Adelbüer", "Adelbylund" to "Adelbülund", "Fröslee" to "Fröhsleh", "Skole" to "Skohle", "Krusau" to "Kruhsau", "Nerong" to "Nehrong", "Sonwik" to "Sonnwiek", "Tarup" to "Tahrup", "Rude" to "Ruhde")
        private val WORD = Regex("[A-Za-zÀ-ž]+"); fun sayAs(t: String) = WORD.replace(t) { AS[it.value] ?: it.value }
    }
}
