package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File

/** Tłumaczenia nie mogą zmieniać nazw przystanków i kierunków: SprawdzJezyki KATALOG_DATA KATALOG_SŁOWNIKÓW → nazwy zmienione w każdym języku; do tego przykłady tekstów z danymi. */
fun main(a: Array<String>) {
    val nazwy = HashSet<String>(); File(a[0], "ix").listFiles()!!.filter { it.extension == "json" }.forEach { f -> val o = JsonParser.parseString(f.readText()).asJsonObject; o["stops"].asJsonObject.entrySet().forEach { (_, v) -> nazwy += v.asJsonArray[0].asString } }
    println("nazw: ${nazwy.size}")
    for (l in Jezyk.NAZWY.keys - "pl") { val j = Jezyk(l, File(a[1], "$l.json").readText()); val t = System.nanoTime(); val z = nazwy.filter { j.tr(it) != it }; println("$l ${(System.nanoTime() - t) / 1000 / nazwy.size} µs na nazwę, zmienione: ${z.size} ${z.take(40).map { "$it→${j.tr(it)}" }}")
        println("   " + listOf("Rozkład obowiązuje tylko do wtorku, 5\u00a0stycznia", "Poniedziałek 28.12", "jutro, środa 30.12.2026", "Brygada 3", "Odjazd za 5 min, linia 113", "3 min opóźnienia", "Kurs przez: Traugutta", "6: Kurs do: Oliwa przez: Brama Wyżynna", "Kierunek: Dworzec Główny\nPrzystanek: Oliwa\nOdjazd: 12:30", "Linia nie kursuje w dniach 26.12 – 27.12.2026.", "co ok. 12 min", "KIERUNEK", "2 kursy", "peron 3", "Rozkłady · 12.3 MB", "Nowa wersja 1.9", "W dni robocze").joinToString(" | ") { j.tr(it).replace("\n", "⏎") }) }
}
