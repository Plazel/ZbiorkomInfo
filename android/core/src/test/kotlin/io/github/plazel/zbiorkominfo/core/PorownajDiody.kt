package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File

// Porównanie tablic kierunkowych ze stroną, dioda w diodę: argument – plik z t/android/diody.mjs
fun main(args: Array<String>) { var zle = 0; var n = 0; val t0 = System.nanoTime()
    JsonParser.parseString(File(args[0]).readText()).asJsonArray.forEach { x -> val o = x.asJsonObject; val t = Tablica.z(o["s"].asJsonObject); val sx = o["sx"].asInt; val a = Diody.obraz(t, sx); n++
        val pal = o["pal"].asJsonArray.map { if (it.isJsonNull) 0 else Diody.kolor(it.asString) }; val g = o["g"].asString; val inne = (0 until Diody.W * Diody.H).count { a.siatka[it] != pal[g[it] - '0'] }
        val pom = o["pom"].asJsonArray.map { it.asString }; val ok = inne == 0 && a.plynie == o["f"].asBoolean && a.pole == o["l"].asInt && a.pominiete == pom
        if (!ok) { zle++; if (zle <= 12) println("inne diody $inne, przewijanie ${a.plynie}/${o["f"]}, pole ${a.pole}/${o["l"]}, pominięte ${a.pominiete}/$pom: ${o["s"]}") } }
    println("tablic $n, różnic $zle, ${(System.nanoTime() - t0) / 1000000} ms") }
