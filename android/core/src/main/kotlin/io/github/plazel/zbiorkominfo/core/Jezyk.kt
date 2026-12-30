package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.concurrent.ConcurrentHashMap

/**
 * Tłumaczenia tekstów aplikacji – odpowiednik trS() ze strony. Słownik (assets/jezyki) robi i18n_app.py: słowniki strony + teksty samej aplikacji.
 * Kluczem jest tekst polski: najpierw cały, potem wzory z miejscami na dane („Brygada {}”), na końcu fragmenty. Tekst nieznany (nazwa przystanku, komunikat przewoźnika) zostaje bez zmian.
 */
class Jezyk(val kod: String, o: JsonObject) {
    constructor(kod: String, json: String) : this(kod, JsonParser.parseString(json).asJsonObject)

    private class Wzor(val re: Regex, /** najdłuższy stały kawałek – bez niego nie warto sprawdzać */ val staly: String, val wynik: List<String>, val waga: Int)
    private val d = HashMap<String, String>().apply { o["d"].asJsonObject.entrySet().forEach { put(it.key, it.value.asString) } }
    /** fragmenty podmieniane w środku tekstu: tylko kilkuwyrazowe – pojedyncze słowa psuły nazwy przystanków („Głosków” → „Voiceków”) */
    private val ph = o["ph"].asJsonArray.map { it.asJsonArray[0].asString to it.asJsonArray[1].asString }.filter { ' ' in it.first.trim() }
    private val wd = o["wd"].asJsonArray.map { it.asString }; private val mc = o["mc"].asJsonArray.map { it.asString }; private val data = o["data"].asString
    private val wzory = o["w"].asJsonArray.map { wzor(it.asJsonArray[0].asString, it.asJsonArray[1].asString) }.sortedByDescending { it.waga }
    private val pamiec = ConcurrentHashMap<String, String>()

    private fun wzor(pl: String, t: String): Wzor { val st = pl.split(MIEJSCE); val m = MIEJSCE.findAll(pl).map { it.value }.toList()
        val re = buildString { append("^"); st.forEachIndexed { i, s -> append(Regex.escape(s)); m.getOrNull(i)?.let { append(when (it) { "{n}" -> "(\\d+)"; "{d}" -> "(\\d{1,2}\\.\\d\\d(?:\\.\\d{4})?)"; "{g}" -> "(\\d{1,2}:\\d\\d)"; else -> "(\\S(?:.*?\\S)?)" }) } }; append("$") }
        return Wzor(Regex(re), st.maxByOrNull { it.length }!!, t.split(MIEJSCE), st.sumOf { it.length } * 4 + m.count { it != "{}" }) }

    fun tr(t: String): String { if (!LITERY.containsMatchIn(t)) return t
        pamiec[t]?.let { return it }; val a = t.indexOfFirst { !it.isWhitespace() }; val b = t.indexOfLast { !it.isWhitespace() } + 1; val c = t.substring(a, b); val w = licz(c)
        val r = if (w == null || w == c) t else t.substring(0, a) + w + t.substring(b); if (pamiec.size > 6000) pamiec.clear(); pamiec[t] = r; return r }

    private fun licz(c: String): String? { d[c]?.let { return it }
        if ('\n' in c) return c.split('\n').joinToString("\n") { tr(it) }
        DZIEN.matchEntire(c)?.let { m -> val (jutro, n, dd) = m.destructured; val i = WD.indexOf(n.lowercase()); if (i >= 0) return (if (jutro.isEmpty()) "" else tr("jutro") + ", ") + (if (n[0].isUpperCase()) wd[i].replaceFirstChar { it.uppercase() } else wd[i]) + " " + dd }
        SLOWNIE.matchEntire(c)?.let { m -> val (n, x, mies) = m.destructured; val i = WD_D.indexOf(n); val q = MC_D.indexOf(mies); if (i >= 0 && q >= 0) return data.replace("{w}", wd[i]).replace("{n}", x).replace("{m}", mc[q]) }
        for (w in wzory) { if (w.staly !in c) continue; val m = w.re.matchEntire(c) ?: continue; return buildString { w.wynik.forEachIndexed { i, s -> append(s); if (i < w.wynik.size - 1) append(tr(m.groupValues[i + 1])) } } }
        UWAGA.matchEntire(c)?.let { m -> return m.groupValues[1] + ": " + tr(m.groupValues[2]) }
        if (c.length > 3 && c == c.uppercase()) d[c.lowercase().replaceFirstChar { it.uppercase() }]?.let { return it.uppercase() }
        if (" · " in c) return c.split(" · ").joinToString(" · ") { tr(it) }
        var o = c; for ((p, q) in ph) if (p in o) o = o.replace(p, q); return o }

    companion object {
        /** języki strony – ta sama kolejność i nazwy */ val NAZWY = linkedMapOf("pl" to "Polski", "en" to "English", "de" to "Deutsch", "sk" to "Slovenčina", "cs" to "Čeština", "nl" to "Nederlands", "no" to "Norsk")
        private val MIEJSCE = Regex("\\{[ndg]?\\}"); private val LITERY = Regex("\\p{L}{2}")
        private val WD = listOf("niedziela", "poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota"); private val WD_D = listOf("niedzieli", "poniedziałku", "wtorku", "środy", "czwartku", "piątku", "soboty")
        private val MC_D = listOf("stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca", "sierpnia", "września", "października", "listopada", "grudnia")
        private val DZIEN = Regex("(jutro, )?(\\p{L}+) (\\d\\d\\.\\d\\d(?:\\.\\d{4})?)"); private val SLOWNIE = Regex("(\\p{L}+), (\\d+)[ \\u00a0](\\p{L}+)")
        /** uwaga jednej linii w łączeniu */ private val UWAGA = Regex("([^\\s:]{1,15}): ((?:Kurs |Nie kursuje ).+)")
    }
}
