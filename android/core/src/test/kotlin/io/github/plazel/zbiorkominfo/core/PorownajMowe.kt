package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File

// Porównanie zapowiedzi mSIP ze stroną: argument – plik z „node t/android/mowa.mjs wzorzec plik.json”
fun main(args: Array<String>) { val w = JsonParser.parseString(File(args[0]).readText()).asJsonObject; val dane = Dane(File("../data")); var n = 0; var zle = 0
    w.entrySet().forEach { (c, v0) -> val v = v0.asJsonArray; val m = Mowa(dane.index(areaOfCity(c)), c); val nazwy = v[0].asJsonArray.map { it.asString }
        v.drop(1).forEach { q0 -> val q = q0.asJsonArray; val o = OpcjeMowy(q[0].asString, true, q[2].asBoolean, q[1].asString == "word"); val t = q[3].asJsonArray
            nazwy.forEachIndexed { i, x -> val kol = i % 4 == 3; val moje = m.segs(i % 2 == 0, x, i % 5 == 0, i % 3 == 0, i % 7 == 0, kol, if (kol) "S1" else "A", o).joinToString("|") { it.l + ":" + it.t }; n++
                if (moje != t[i].asString) { zle++; if (zle <= 25) println("$c ${o.lang} $x\n   aplikacja $moje\n   strona    ${t[i].asString}") } } } }
    println("porównań $n, różnic $zle") }
