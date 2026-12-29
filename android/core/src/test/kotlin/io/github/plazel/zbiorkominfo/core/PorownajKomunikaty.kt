package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File

/** Aktualności i utrudnienia w aplikacji a na stronie: ./uruchom.sh PorownajKomunikaty KATALOG (z t/android/komunikaty.js). */
fun main(a: Array<String>) { val dir = File(a[0]); val w = JsonParser.parseString(File(dir, "wzorzec.json").readText()).asJsonObject; val dane = Dane(File("../data")); val clock = Clock(ms = { w["T"].asLong }); Feeds.RELAY = true; var zle = 0; var n = 0
    val net = w["net"].asJsonObject.entrySet().filter { !it.value.isJsonNull }.associate { it.key to File(dir, it.value.asString) }; val brak = HashSet<String>()
    w["cities"].asJsonObject.entrySet().forEach { (c, v0) -> val v = v0.asJsonObject; val src = Atrapa(dane) { u -> net[u]?.readBytes() ?: run { if (u !in w["net"].asJsonObject.keySet()) brak.add(u); null } }; val l = Alerts(Feeds(src, clock), c).load()
        fun st(k: String, i: Boolean?) = v[k].asJsonArray.map { it.asJsonObject }.filter { i == null || it["i"].asBoolean == i }.map { o -> o["t"].asString + " " + (o["x"]?.asString ?: "") + " " + o["l"].asJsonArray.map { it.asString } }
        fun por(co: String, s: List<String>, k: List<String>) { n += s.size; if (s == k || co == "kolej" && s.sorted() == k.sorted()) return; val m = s - k.toSet(); val z = k - s.toSet(); zle += maxOf(m.size, z.size, 1); println("$c $co: strona ${s.size}, aplikacja ${k.size}${if (m.isEmpty() && z.isEmpty()) " – inna kolejność" else ""}\n   brak: ${m.take(4)}\n   zbędne: ${z.take(4)}") }
        val op = { x: Alert -> x.title + " " + x.text + " " + x.lines }
        por("aktualności", if (c == "waw") emptyList() else st("l", true), Alerts.news(l, c).map(op)); por("utrudnienia", st("l", false), Alerts.traffic(l).map(op)); por("kolej", st("k", null).map { it.replace(Regex(" \\[.*?]$"), "").trimEnd() }, l.filter { it.rail }.map { it.title }) }
    if (brak.isNotEmpty()) println("adresy, o które strona nie pyta: $brak"); println("porównano $n, różnic $zle") }
