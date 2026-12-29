package io.github.plazel.zbiorkominfo.core

import java.io.File
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/** Kafelek mapy wektorowej (Mapbox Vector Tile): tylko warstwy i właściwości potrzebne do podkładu mapki okolicy. */
class Kafelek(val warstwy: Map<String, List<Obiekt>>, val bok: Int) {
    /** [typ]: 2 – linia, 3 – obszar; [czesci]: kolejne x, y w jednostkach kafelka */
    class Obiekt(val typ: Int, val klasa: String, val tunel: Boolean, val boczny: Boolean, val nazwa: String?, val czesci: List<IntArray>)

    private class Czyt(val b: ByteArray, var i: Int, val k: Int) {
        fun jest() = i < k
        fun v(): Long { var r = 0L; var s = 0; while (true) { val x = b[i++].toInt(); r = r or ((x and 0x7f).toLong() shl s); if (x >= 0) return r; s += 7 } }
        fun n() = v().toInt()
        /** następne pole o długości: jego zakres */ fun pod(): Czyt { val n = n(); val c = Czyt(b, i, i + n); i += n; return c }
        fun pomin(typ: Int) { when (typ) { 0 -> v(); 1 -> i += 8; 2 -> { val n = n(); i += n }; 5 -> i += 4; else -> throw IllegalArgumentException("pole $typ") } }
        fun tekst() = String(b, i, k - i, Charsets.UTF_8)
    }

    companion object {
        private val WARSTWY = setOf("water", "waterway", "landcover", "landuse", "park", "building", "transportation", "transportation_name")

        fun czytaj(b: ByteArray): Kafelek { val c = Czyt(b, 0, b.size); val w = HashMap<String, List<Obiekt>>(); var bok = 4096
            while (c.jest()) { val t = c.n(); if (t == 26) warstwa(c.pod())?.let { (n, l, e) -> w[n] = l; bok = e } else c.pomin(t and 7) }; return Kafelek(w, bok) }

        private fun warstwa(c: Czyt): Triple<String, List<Obiekt>, Int>? { var n = ""; val f = ArrayList<Czyt>(); val kl = ArrayList<String>(); val wa = ArrayList<String?>(); var bok = 4096
            while (c.jest()) { val t = c.n(); when (t) { 10 -> { n = c.pod().tekst(); if (n !in WARSTWY) return null }; 18 -> f.add(c.pod()); 26 -> kl.add(c.pod().tekst()); 34 -> wa.add(wartosc(c.pod())); 40 -> bok = c.n(); else -> c.pomin(t and 7) } }
            return Triple(n, f.mapNotNull { obiekt(it, kl, wa) }, bok) }
        /** tekst, a dla liczb i prawdy – ich zapis */
        private fun wartosc(c: Czyt): String? { var o: String? = null; while (c.jest()) { val t = c.n(); when (t) { 10 -> o = c.pod().tekst(); 32, 40, 56 -> o = c.v().toString(); else -> c.pomin(t and 7) } }; return o }

        private fun obiekt(c: Czyt, kl: List<String>, wa: List<String?>): Obiekt? { var typ = 0; var g: Czyt? = null; var klasa = ""; var tunel = false; var boczny = false; var nazwa: String? = null; var obcy: String? = null
            while (c.jest()) { val t = c.n(); when (t) { 18 -> { val p = c.pod(); while (p.jest()) { val k = kl.getOrNull(p.n()); val v = wa.getOrNull(p.n()); when (k) { "class" -> klasa = v ?: ""; "brunnel" -> tunel = v == "tunnel"; "service" -> boczny = true; "name" -> nazwa = v; "name:latin" -> obcy = v } } }
                24 -> typ = c.n(); 34 -> g = c.pod(); else -> c.pomin(t and 7) } }
            val q = g ?: return null; if (typ < 2) return null; return Obiekt(typ, klasa, tunel, boczny, nazwa ?: obcy, ksztalt(q)) }

        private fun ksztalt(c: Czyt): List<IntArray> { val out = ArrayList<IntArray>(); var a = IntArray(32); var n = 0; var x = 0; var y = 0; fun koniec() { if (n >= 4) out.add(a.copyOf(n)); n = 0 }
            while (c.jest()) { val p = c.n(); val ile = p ushr 3; when (p and 7) { 1, 2 -> repeat(ile) { if (p and 7 == 1) koniec(); val dx = c.n(); val dy = c.n(); x += (dx ushr 1) xor -(dx and 1); y += (dy ushr 1) xor -(dy and 1); if (n + 2 > a.size) a = a.copyOf(a.size * 2); a[n++] = x; a[n++] = y }; 7 -> {}; else -> throw IllegalArgumentException("kształt") } }
            koniec(); return out }

        fun mx(lo: Double) = (lo + 180) / 360
        fun my(la: Double) = sin(la * PI / 180).let { .5 - ln((1 + it) / (1 - it)) / (4 * PI) }
    }
}

/** Kafelki mapy zapisane w telefonie (ostatnio używane), pobierane z [adres] – OpenFreeMap. */
class Kafelki(private val dir: File, private val adres: String) {
    class Kaf(val x: Int, val y: Int, val k: Kafelek)

    /** adres kafelków zmienia się z każdym wydaniem mapy; bez połączenia – ostatni znany */
    private fun wzor(): String? { val f = File(dir, "adres"); val stary = runCatching { f.readText() }.getOrNull(); if (stary != null && System.currentTimeMillis() - f.lastModified() < 86400000L) return stary
        val n = Http.get("$adres/planet")?.takeIf { it.ok }?.let { r -> Regex("\"tiles\"\\s*:\\s*\\[\\s*\"([^\"]+)\"").find(String(r.body))?.groupValues?.get(1)?.replace("\\/", "/") } ?: return stary; dir.mkdirs(); f.writeText(n); return n }

    /** null – brak połączenia */
    fun kafelek(z: Int, x: Int, y: Int): Kaf? { val f = File(dir, "$z-$x-$y"); val b = if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30 * 86400000L) f.readBytes() else {
            val r = wzor()?.let { Http.get(it.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")) }; if (r?.ok == true) { dir.mkdirs(); val t = File(dir, "$z-$x-$y.tmp"); t.writeBytes(r.body); t.renameTo(f); r.body } else if (f.exists()) f.readBytes() else return null }
        return runCatching { Kaf(x, y, Kafelek.czytaj(b)) }.getOrElse { f.delete(); null } }

    fun porzadek(ile: Int = 80) { val l = dir.listFiles()?.filter { it.name[0].isDigit() }.orEmpty(); if (l.size > ile) l.sortedBy { it.lastModified() }.take(l.size - ile).forEach { it.delete() } }

    companion object { /** kafelki zakrywające prostokąt o środku ([la], [lo]) i wielkości w ułamkach świata */
        fun zakres(la: Double, lo: Double, w: Double, h: Double, z: Int = 14): List<Pair<Int, Int>> { val n = 2.0.pow(z); val x = Kafelek.mx(lo); val y = Kafelek.my(la)
            fun q(v: Double) = floor(v * n).toInt()
            return (q(y - h / 2)..q(y + h / 2)).flatMap { b -> (q(x - w / 2)..q(x + w / 2)).map { a -> a to b } } } }
}
