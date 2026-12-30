package io.github.plazel.zbiorkominfo.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * „Scalaj kierunki” na mapie (na stronie mergeDirs): nitki obu kierunków linii biegnące obok siebie (do 60 m, równolegle, co najmniej 60 m) jako jedna linia środkiem; tam, gdzie się rozchodzą – osobno, rozwidlenie ze środka.
 * Punkty x, y w jednostkach mapy (ok. 111 m, [Rzut]). Zmiana na stronie = zmiana tutaj; zgodność: t/android/scalanie.mjs + PorownajScalanie.
 */
object Scalanie {
    private const val U = 60.0 / 111; private const val ST = 8.0 / 111; private const val NB = 8
    private class Para(val j: Int, val x: Double, val y: Double, val jest: Boolean)

    private fun gesto(c: DoubleArray): DoubleArray { val o = ArrayList<Double>(); o.add(c[0]); o.add(c[1])
        for (i in 1 until c.size / 2) { val px = c[2 * i - 2]; val py = c[2 * i - 1]; val dx = c[2 * i] - px; val dy = c[2 * i + 1] - py; val n = max(1, ceil(hypot(dx, dy) / ST).toInt()); for (k in 1..n) { o.add(px + dx * k / n); o.add(py + dy * k / n) } }
        return o.toDoubleArray() }
    private fun kom(v: Double) = floor(v / U).toInt()
    private fun kl(x: Int, y: Int) = x.toLong().shl(32) xor (y.toLong() and 0xffffffffL)

    fun kierunki(c: List<DoubleArray>): List<DoubleArray> { val r = c.map(::gesto)
        val siatki = r.map { p -> HashMap<Long, ArrayList<Int>>().also { g -> for (i in 1 until p.size / 2) { val ax = p[2 * i - 2]; val ay = p[2 * i - 1]; val bx = p[2 * i]; val by = p[2 * i + 1]; for (x in kom(min(ax, bx))..kom(max(ax, bx))) for (y in kom(min(ay, by))..kom(max(ay, by))) g.getOrPut(kl(x, y)) { ArrayList() }.add(i) } } }
        val pary = r.mapIndexed { i, p -> val n = p.size / 2; arrayOfNulls<Para>(n).also { w -> for (k in 0 until n) { val px = p[2 * k]; val py = p[2 * k + 1]; val a0 = max(0, k - 3); val b0 = min(n - 1, k + 3); val ux0 = p[2 * b0] - p[2 * a0]; val uy0 = p[2 * b0 + 1] - p[2 * a0 + 1]; val ul = hypot(ux0, uy0).let { if (it == 0.0) 1.0 else it }; val ux = ux0 / ul; val uy = uy0 / ul; var bd = U; val gx = kom(px); val gy = kom(py)
            r.forEachIndexed { j, q -> if (j != i) for (x in gx - 1..gx + 1) for (y in gy - 1..gy + 1) siatki[j][kl(x, y)]?.forEach { s -> val ax = q[2 * s - 2]; val ay = q[2 * s - 1]; val dx = q[2 * s] - ax; val dy = q[2 * s + 1] - ay; val l = dx * dx + dy * dy
                if (l != 0.0) { val t = (((px - ax) * dx + (py - ay) * dy) / l).coerceIn(0.0, 1.0); val zx = ax + t * dx; val zy = ay + t * dy; val d = hypot(zx - px, zy - py); if (d < bd && abs((ux * dx + uy * dy) / sqrt(l)) > .8) { bd = d; w[k] = Para(j, zx, zy, true) } } } } } } }
        // krótkie przerwy w parze wypełnione, krótkie pary (drobne zbliżenia) pominięte
        pary.forEach { p -> val n = p.size; var k = 0
            while (k < n) { if (p[k] != null) { k++; continue }; var e = k; while (e < n && p[e] == null) e++; if (k > 0 && e < n && e - k <= 5) for (x in k until e) p[x] = Para(p[k - 1]!!.j, 0.0, 0.0, false); k = e }
            k = 0; while (k < n) { if (p[k] == null) { k++; continue }; var e = k; while (e < n && p[e] != null) e++; if (e - k < NB) for (x in k until e) p[x] = null; k = e } }
        fun srodek(i: Int, k: Int): DoubleArray { val q = pary[i][k]!!; val ax = r[i][2 * k]; val ay = r[i][2 * k + 1]; if (q.jest) return doubleArrayOf((ax + q.x) / 2, (ay + q.y) / 2)
            var m = k; while (m > 0 && pary[i][m]?.jest == false) m--; val z = pary[i][m]?.takeIf { it.jest } ?: return doubleArrayOf(ax, ay); return doubleArrayOf(ax + (z.x - r[i][2 * m]) / 2, ay + (z.y - r[i][2 * m + 1]) / 2) }
        val out = ArrayList<DoubleArray>()
        r.forEachIndexed { i, p -> var cur = ArrayList<DoubleArray>(); fun koniec() { if (cur.size > 1) out.add(DoubleArray(cur.size * 2) { cur[it / 2][it % 2] }); cur = ArrayList() }
            for (k in 0 until p.size / 2) { val q = pary[i][k]
                if (q == null) { if (cur.isEmpty() && k > 0 && pary[i][k - 1] != null) cur.add(srodek(i, k - 1)); cur.add(doubleArrayOf(p[2 * k], p[2 * k + 1])) }
                else if (i < q.j) cur.add(srodek(i, k)) else if (cur.isNotEmpty()) { cur.add(srodek(i, k)); koniec() } }
            koniec() }
        return out }
}
