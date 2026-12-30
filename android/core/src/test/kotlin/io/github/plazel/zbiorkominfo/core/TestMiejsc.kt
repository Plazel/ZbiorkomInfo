package io.github.plazel.zbiorkominfo.core

import java.io.File

/** Miasto według położenia (data/miasta.json) i linie w tekście komunikatów. */
fun main(a: Array<String>) {
    val b = File(a.getOrElse(0) { "../data" }, "miasta.json").readBytes(); var zle = 0
    val w = listOf(Triple("gda", 54.3520, 18.6466), Triple("sop", 54.4418, 18.5601), Triple("gdy", 54.5189, 18.5305), Triple("waw", 52.2297, 21.0122), Triple("krk", 50.0614, 19.9366), Triple("wro", 51.1079, 17.0385), Triple("poz", 52.4064, 16.9252), Triple("ldz", 51.7592, 19.4560), Triple("gzm", 50.2649, 19.0238), Triple("byd", 53.1235, 18.0084), Triple("ns", 49.6249, 20.6910), Triple("km", 49.4218, 20.9594), Triple("prg", 50.0875, 14.4213), Triple("ber", 52.5200, 13.4050), Triple("osl", 59.9139, 10.7522), Triple("bts", 48.1486, 17.1077), Triple("ams", 52.3676, 4.9041), Triple("lub", 51.2465, 22.5684))
    w.forEach { (c, la, lo) -> val r = Search.cityAt(b, la, lo); val ok = r != null && r.first == c && r.second < 1500; if (!ok) { zle++; println("ŹLE $c: $r") } }
    val m = Search.cityAt(b, 54.0, 23.0); println("Mazury (bez miasta): $m"); if (m != null && m.second < 20000) zle++
    // inne miasto niż wybrane: wybrane (skąd), położenie, oczekiwane
    listOf(listOf("gda", "gda", null), listOf("gda", "krk", "krk"), listOf("all", "gdy", null), listOf("all", "waw", "waw"), listOf("gda", "gdy", "gdy"), listOf("ns", "krk", "krk"), listOf("km", "krk", "krk"), listOf("km", "ns", "ns"), listOf("waw", "sop", "sop"), listOf("wej", "wej", null)).forEach { (c, g, o) -> val p = w.firstOrNull { it.first == g }; val (la, lo) = if (p != null) p.second to p.third else 54.6058 to 18.2350; val x = Search.otherCity(b, la, lo, c!!); if (x != o && g != "wej") { zle++; println("ŹLE wybrane $c, telefon $g: $x zamiast $o") } }
    if (Search.otherCity(b, 54.0, 23.0, "gda") != null) { zle++; println("ŹLE: Mazury") }
    println("miast: ${w.size}, niezaliczone: $zle"); if (zle > 0) System.exit(1)
}
