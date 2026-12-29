package io.github.plazel.zbiorkominfo.core

/** Komunikaty BVG (Berlin) po polsku – te same formy zdań co na stronie (BVG_T, BVG_RULES w index.html): tłumaczone jest tylko całe zdanie znanej postaci, pozostałe zostają po niemiecku. */
object Bvg {
    private val T = mapOf(
        "or" to "lub",
        "runsNotBau" to "{L}: z powodu prac budowlanych linia nie kursuje na odcinku {A}.",
        "nightSev" to "W nocy kursuje komunikacja zastępcza.",
        "asUsual" to "W {1} i {2} {L} kursuje normalnie.",
        "breakAt" to "Uwaga: przerwa w ruchu na stacji {S}.",
        "arr" to "Przyjazd: {S}.",
        "dep" to "Odjazd: {S}.",
        "untilT" to "Do {1} {2} obowiązują zmienione trasy tramwajów.",
        "dir" to "w kierunku {1}",
        "back" to "wstecz",
        "fwd" to "dalej w kierunku jazdy",
        "before" to "przed zwykłe miejsce",
        "in" to "na",
        "vor" to "przed",
        "hinter" to "za",
        "auf" to "na",
        "gegenüber" to "naprzeciwko",
        "an" to "przy",
        "bau" to "prac budowlanych",
        "stau" to "korka",
        "gleis" to "stanu torów",
        "moved" to "{L}: przystanek {S}[ ({D})] przeniesiony o {N} m {W}.",
        "movedAt" to "{L}: przystanek {S}[ ({D})] przeniesiony {P} {X}.",
        "detour" to "{L}: objazd z powodu prac budowlanych[ ({D})][ od {F} do {T}][ przez {V}].",
        "runs" to "{L} kursuje na odcinku {A}[ i dalej jako {C}].",
        "runsNot" to "{L} nie kursuje na odcinku {A}.",
        "runsOnly" to "{L} kursuje tylko na odcinku {A}.",
        "instead" to "Zamiast {L} korzystaj z linii {C} na odcinku {A}.",
        "use" to "Korzystaj z linii {C}.",
        "sev" to "Komunikacja zastępcza {C} na odcinku {A}.",
        "shuttle" to "Autobus wahadłowy na odcinku {A}.",
        "noStop" to "Z powodu prac budowlanych {L} ({D}) nie zatrzymuje się na stacji {S}.",
        "reach" to "Aby dojechać do stacji {S}, jedź do następnej stacji {T} i stamtąd wróć.",
        "noStopL" to "{L}: z powodu {R} linia ({D}) nie zatrzymuje się na przystanku {S}.",
        "extraStop" to "{L}: z powodu prac budowlanych linia zatrzymuje się dodatkowo na przystanku {S}.",
        "sevL" to "{L}: komunikacja zastępcza z powodu prac budowlanych na odcinku {A}.",
        "restrT" to "Z powodu prac budowlanych występują utrudnienia na liniach tramwajowych {L}.",
        "restrTram" to "Z powodu prac budowlanych występują utrudnienia w ruchu tramwajowym.",
        "period" to "{1} {2} – {3} {4}",
        "daysOnly" to "tylko od {1} do {2}, w godz. {3}–{4}",
        "night" to "(w nocy)")
    private val DNI = listOf("poniedziałku", "wtorku", "środy", "czwartku", "piątku", "soboty", "niedzieli"); private val DNI1 = listOf("poniedziałek", "wtorek", "środę", "czwartek", "piątek", "sobotę", "niedzielę"); private val DEW = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    private val HD = mapOf("Ersatzverkehr" to "Komunikacja zastępcza", "Alternative Linien" to "Linie alternatywne", "Geänderte Routen" to "Zmienione trasy", "Hinweis" to "Uwaga", "Achtung" to "Uwaga", "Die Linie fährt" to "Linia kursuje", "Die Linien fahren" to "Linie kursują", "Tramverkehr" to "Ruch tramwajowy", "Ersatzhaltestellen" to "Przystanki zastępcze")
    private val TI = mapOf("Haltestelle verlegt" to "Przeniesiony przystanek", "Umleitung" to "Objazd", "Ersatzverkehr" to "Komunikacja zastępcza", "Kein Halt" to "Bez zatrzymania", "Zusätzlicher Halt" to "Dodatkowy przystanek", "Unterbrechung" to "Przerwa w ruchu", "Unterbrechung wegen Gleiszustand" to "Przerwa w ruchu z powodu stanu torów", "Sperrung wegen Bauarbeiten" to "Zamknięcie z powodu prac budowlanych", "Sperrung" to "Zamknięcie", "Nur Nachts" to "Tylko w nocy")

    private val KAW = Regex("\\[([^\\]]*)]"); private val CZ = Regex("\\{(\\w)\\}")
    /** {X} – część, [ … ] – kawałek pomijany, gdy jego części nie ma */
    private fun fmt(f: String, v: Map<String, String?>) = KAW.replace(f) { m -> if (CZ.findAll(m.groupValues[1]).all { !v[it.groupValues[1]].isNullOrEmpty() }) m.groupValues[1] else "" }.let { x -> CZ.replace(x) { v[it.groupValues[1]] ?: "" } }
    private const val VW = "(?:(?:Tram|Bus|U-Bahn|Fähre)\\s+)?"
    private class R(re: String, val k: String, val f: (List<String?>) -> Map<String, String?>?) { val re = Regex(re) }
    private fun t(k: String) = T.getValue(k); private fun dir(x: String?) = x?.let { fmt(t("dir"), mapOf("1" to it)) }
    private val RULES = listOf(
        R("^(?:Bus|Tram|U-Bahn) ([^:]+): Verlegung der Haltestelle (.+?)(?: Richtung (.+?))? um (\\d+) Meter (entgegen(?:gesetzt)? der Fahrtrichtung|weiter in Fahrtrichtung|vor den regulären Standort)\\.$", "moved") { m -> mapOf("L" to m[1], "S" to m[2], "D" to dir(m[3]), "N" to m[4], "W" to t(if ("entgegen" in m[5]!!) "back" else if ("weiter" in m[5]!!) "fwd" else "before")) },
        R("^(?:Bus|Tram|U-Bahn) ([^:]+): Verlegung der Haltestelle (.+?)(?: Richtung (.+?))? (in|vor|hinter|auf|gegenüber|an) (?:der |die |den |dem |das )?(.+?)\\.$", "movedAt") { m -> mapOf("L" to m[1], "S" to m[2], "D" to dir(m[3]), "P" to T[m[4]], "X" to m[5]) },
        R("^(?:Bus|Tram) ([^:]+): Umleitung aufgrund von Bauarbeiten(?: Richtung (.+?))?(?: (?:von|zwischen) (.+?) (?:bis|↔) (.+?))?(?: via (.+?))?\\.*$", "detour") { m -> mapOf("L" to m[1], "D" to dir(m[2]), "F" to m[3], "T" to m[4], "V" to m[5]) },
        R("^$VW(\\S+) fährt zwischen (.+?)(?: und weiter als $VW(.+?))?\\.?$", "runs") { m -> mapOf("L" to m[1], "A" to m[2], "C" to m[3]?.replace(Regex(" oder $VW"), " " + t("or") + " ")) },
        R("^$VW(\\S+) fährt nicht zwischen (.+?)\\.?$", "runsNot") { m -> mapOf("L" to m[1], "A" to m[2]) },
        R("^$VW(\\S+) fährt nur zwischen (.+?)\\.?$", "runsOnly") { m -> mapOf("L" to m[1], "A" to m[2]) },
        R("^Nutzen Sie anstelle (?:der Linie )?$VW(\\S+) die (?:Tram|Bus)?[Ll]inien? $VW(.+?) zwischen (.+?)\\.$", "instead") { m -> mapOf("L" to m[1], "C" to m[2], "A" to m[3]) },
        R("^Nutzen Sie die Linien? $VW(.+?)\\.$", "use") { m -> mapOf("C" to m[1]) },
        R("^Ersatzverkehr\\s+$VW(.+?) zwischen (.+?)\\.?$", "sev") { m -> mapOf("C" to m[1], "A" to m[2]) },
        R("^Bus\\s*-Shuttle zwischen (.+?)\\.$", "shuttle") { m -> mapOf("A" to m[1]) },
        R("^Aufgrund von Bauarbeiten hält $VW(\\S+) Richtung (.+?) nicht an (.+?)\\.$", "noStop") { m -> mapOf("L" to m[1], "D" to dir(m[2]), "S" to m[3]) },
        R("^Um (.+?) ?zu erreichen, fahren Sie bitte bis zum nächsten (?:U-)?Bahnhof (.+?) und von dort wieder zurück\\.$", "reach") { m -> mapOf("S" to m[1], "T" to m[2]) },
        R("^(?:Bus|Tram) ([^:]+): Die Linie hält aufgrund (von Bauarbeiten|eines Staus) Richtung (.+?) nicht an (.+?)\\.$", "noStopL") { m -> mapOf("L" to m[1], "R" to t(if ("Stau" in m[2]!!) "stau" else "bau"), "D" to dir(m[3]), "S" to m[4]) },
        R("^(?:Bus|Tram) ([^:]+): Die Linie hält aufgrund von Bauarbeiten zusätzlich an (.+?)\\.$", "extraStop") { m -> mapOf("L" to m[1], "S" to m[2]) },
        R("^(?:Bus|Tram) ([^:]+): Ersatzverkehr aufgrund von Bauarbeiten zwischen (.+?)\\.$", "sevL") { m -> mapOf("L" to m[1], "A" to m[2]) },
        R("^Aufgrund von Bauarbeiten kommt es bei den Tramlinien $VW(.+?) zu Einschränkungen\\.$", "restrT") { m -> mapOf("L" to m[1]) },
        R("^Aufgrund von Bauarbeiten kommt es zu Einschränkungen im Tramverkehr\\.$", "restrTram") { emptyMap() },
        R("^(\\d+\\.\\d+\\.), (\\d+:\\d+) Uhr bis (\\d+\\.\\d+\\.), (\\d+:\\d+) Uhr$", "period") { m -> mapOf("1" to m[1], "2" to m[2], "3" to m[3], "4" to m[4]) },
        R("^(?:Bus|Tram) ([^:]+): Die Linie fährt aufgrund von Bauarbeiten nicht zwischen (.+?)\\.$", "runsNotBau") { m -> mapOf("L" to m[1], "A" to m[2]) },
        R("^Nachts fährt ein Ersatzverkehr\\.$", "nightSev") { emptyMap() },
        R("^(\\w+) und (\\w+) fährt die (\\S+) wie gewohnt\\.$", "asUsual") { m -> if (m[1] in DEW && m[2] in DEW) mapOf("1" to DNI1[DEW.indexOf(m[1])], "2" to DNI1[DEW.indexOf(m[2])], "L" to m[3]) else null },
        R("^Bitte beachten Sie die Unterbrechung (.+?)\\.$", "breakAt") { m -> mapOf("S" to m[1]) },
        R("^Ankunft (.+?)\\.$", "arr") { m -> mapOf("S" to m[1]) }, R("^Abfahrt ([^,]+?)\\.$", "dep") { m -> mapOf("S" to m[1]) },
        R("^bis (\\d+\\.\\d+\\.), (\\d+:\\d+) Uhr gelten für die Tram geänderte Routen\\.$", "untilT") { m -> mapOf("1" to m[1], "2" to m[2]) },
        R("^nur (\\w+) bis (\\w+), jeweils (\\d+:\\d+) Uhr bis (\\d+:\\d+) Uhr$", "daysOnly") { m -> if (m[1] in DEW && m[2] in DEW) mapOf("1" to DNI[DEW.indexOf(m[1])], "2" to DNI[DEW.indexOf(m[2])], "3" to m[3], "4" to m[4]) else null })
    private val NOC = Regex("^\\(nachts\\)\\s*")
    private fun zdanie(x: String): String? { val y = x.replace(NOC, "").replace("\u200b", "").trim()
        for (r in RULES) { val m = r.re.find(y) ?: continue; val v = r.f(m.groups.map { it?.value }) ?: continue; return (if (NOC.containsMatchIn(x)) t("night") + " " else "") + fmt(t(r.k), v) }
        return null }
    private val LN = Regex("^(•\\s*)?(.*)$"); private val NAG = Regex("^\\[(.+)]$"); private val KROPKA = Regex("(?<=(?<!\\b(?:Str|str|Pl|Bhf|bzw|ca|Nr|St|Ev))\\.)\\s+(?=[A-ZÄÖÜ(])")
    fun text(t: String) = t.split('\n').joinToString("\n") { l -> val b = LN.find(l) ?: return@joinToString l; val pre = b.groupValues[1]; val c = b.groupValues[2]
        NAG.find(c)?.let { h -> "[" + (HD[h.groupValues[1]] ?: h.groupValues[1]) + "]" } ?: (pre + (zdanie(c) ?: c.split(KROPKA).joinToString(" ") { zdanie(it) ?: it })) }
    private val TYT = Regex("^([^:]+?)(:\\s*(.*))?$"); private val SPR = Regex("^Sperrung (.+)$"); private val OG = Regex("^(Haltestelle verlegt|Umleitung|Ersatzverkehr|Zusätzlicher Halt|Unterbrechung|Nur Nachts|Sperrung wegen Bauarbeiten)$", RegexOption.IGNORE_CASE)
    private fun tytul(x: String): String { val m = TYT.find(x) ?: return x; val k = m.groupValues[1].trim(); val rest = m.groupValues[3]; TI[k]?.let { return it + if (rest.isNotEmpty()) ": " + (TI[rest] ?: text(rest)) else "" }
        SPR.find(k)?.let { return TI.getValue("Sperrung") + ": " + it.groupValues[1] + if (rest.isNotEmpty()) ": $rest" else "" }; return x }
    /** ogólny nagłówek („Umleitung”) – z przystankiem i liniami, żeby komunikaty się odróżniały */
    fun title(t: String, station: String, lines: List<String>) = if (OG.matches(t)) tytul(t) + ": " + listOf(station, lines.joinToString(", ")).filter { it.isNotEmpty() }.joinToString(" · ") else tytul(t)
}
