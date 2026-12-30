package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File
import kotlin.math.abs

/** „Scalaj kierunki” aplikacji = mergeDirs strony: wzorzec z t/android/scalanie.mjs. ./uruchom.sh PorownajScalanie wzorzec.json */
fun main(args: Array<String>) { var bad = 0; var pkt = 0; var n = 0; fun t(e: com.google.gson.JsonElement) = e.asJsonArray.map { l -> l.asJsonArray.map { it.asDouble }.toDoubleArray() }
    JsonParser.parseString(File(args[0]).readText()).asJsonArray.forEach { e -> val o = e.asJsonObject; val a = t(o["out"]); val b = Scalanie.kierunki(t(o["in"])); n++; pkt += a.sumOf { it.size / 2 }
        if (a.size != b.size || a.indices.any { i -> a[i].size != b[i].size || a[i].indices.any { abs(a[i][it] - b[i][it]) > 1e-9 } }) { bad++; if (bad < 6) println("${o["id"].asString}: strona ${a.map { it.size }}, aplikacja ${b.map { it.size }}") } }
    println("linii $n, punktów $pkt, różnic $bad") }
