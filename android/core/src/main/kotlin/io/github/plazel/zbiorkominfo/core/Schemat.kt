package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Spis schematów: zestawy linii każdego miasta i pliki (data/schemat/spis.json). */
class SpisSchematow(o: JsonObject) { private val m = o["m"].asJsonObject; private val w = o["w"].asJsonObject
    fun zestawy(miasto: String): List<String> = m.arr(miasto).map { it.asString }
    /** układ, w którym każda linia ma własny pas („-o”); nie ma go, gdy w zestawie nie ma linii jednego koloru. [scal] – linie jednego koloru wspólnym pasem („Scalaj kierunki”) */
    fun klucz(miasto: String, z: String, scal: Boolean = false) = "${miasto}_$z".let { if (!scal && w.has("$it-o")) "$it-o" else it }
    companion object { val PUSTY = SpisSchematow(JsonObject().apply { add("m", JsonObject()); add("w", JsonObject()) }); private fun szyny(r: Route) = r.t in setOf("tram", "trol", "rail") && !r.nt; private fun nocna(r: Route) = r.t == "night" || r.nt
        /** czy linia należy do zestawu: szyny · dzienne albo częste (największe miasta) · nocne */
        fun wZestawie(r: Route, z: String) = if (z == "nocne") nocna(r) else !nocna(r) && (z == "dzienne" || szyny(r) || z == "czeste" && r.f) }
    /** zestaw z największą liczbą podanych linii (przy remisie najprostszy); null – żadnej z nich nie ma na schematach */
    fun zestawDla(miasto: String, linie: List<Route>): String? { var b: String? = null; var n = 0; zestawy(miasto).forEach { z -> val k = linie.count { wZestawie(it, z) }; if (k > n) { n = k; b = z } }; return b }
}

/**
 * Schemat sieci w miejscu podkładu mapy: układ policzony z góry (schematy.mjs), rysowany wprost z danych w każdej klatce – jak na stronie (moduł SM w index.html: smPrep, smStrokes, smStops, smZnak, smBusy, smRanges).
 * Jednostki – punkty układu; przebiegi linii w dziesiątych częściach punktu.
 */
class Schemat(o: JsonObject, val klucz: String, val zestaw: String) {
    /** każda linia we własnym pasie */ val osobno = klucz.endsWith("-o")
    /** cały rysunek: lewy, górny, szerokość, wysokość */ val ramka = o.arr("box").let { doubleArrayOf(it[0].asDouble - 40, it[1].asDouble - 40, it[2].asDouble - it[0].asDouble + 80, it[3].asDouble - it[1].asDouble + 80) }
    /** kawałek przebiegu: prosta (r = 0) albo łuk o promieniu r (s – zgodnie z ruchem wskazówek zegara) */
    class Kawalek(val x: Double, val y: Double, val x2: Double, val y2: Double, val r: Double, val s: Boolean) { val klucz: List<Double> = if (x < x2 || x == x2 && y <= y2) listOf(x, y, x2, y2, r, if (r > 0 && s) 1.0 else 0.0) else listOf(x2, y2, x, y, r, if (r > 0 && !s) 1.0 else 0.0)
        /** środek łuku i kąty: początkowy i rozpiętość (radiany; dodatnia – zgodnie z ruchem wskazówek zegara) */
        fun luk(): DoubleArray { val dx = x2 - x; val dy = y2 - y; val l = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }; val h = sqrt(max(0.0, r * r - l * l / 4)) * (if (s) 1 else -1); val cx = (x + x2) / 2 - dy / l * h; val cy = (y + y2) / 2 + dx / l * h; val a = atan2(y - cy, x - cx); var b = atan2(y2 - cy, x2 - cx) - a; if (s) { while (b < 0) b += 2 * Math.PI } else while (b > 0) b -= 2 * Math.PI; return doubleArrayOf(cx, cy, a, b) } }
    class Linia(val id: String, val w: Double, val p: DoubleArray, val k: List<Kawalek>) { val b = doubleArrayOf(1e9, 1e9, -1e9, -1e9).also { b -> for (i in p.indices step 2) { val x = p[i] / 10; val y = p[i + 1] / 10; b[0] = min(b[0], x); b[1] = min(b[1], y); b[2] = max(b[2], x); b[3] = max(b[3], y) } } }
    /** znak linii: numer linii w pliku, szerokość, położenie */ class Znaczek(val li: Int, val w: Double, val x: Double, val y: Double, /** kończy tu tylko część kursów linii (kursy skrócone) – znak odwrócony */ val czesc: Boolean = false)
    class Przystanek(val n: String, val linie: List<Int>, val ids: Set<String>, val belki: List<DoubleArray>, val r: Double, /** wyrównanie nazwy (0 – do lewej, 2 – do prawej, inaczej środek), miejsce, obrót w stopniach, wielkość */ val an: Int, val tx: Double, val ty: Double, val rot: Double, val fs: Double, val tekst: List<String>, val id: String?, val kraniec: Boolean, val znaki: List<Znaczek>, /** kierunek strzałki – przystanek tylko w jedną stronę */ val od: Double?, /** dalszy ciąg trasy poza schematem */ val dalej: Boolean, /** węzeł przesiadkowy: po jednym słupku każdego jego przystanku (Brętowo PKM i Gdańsk Brętowo) */ val wezel: List<String> = emptyList()) {
        val cx = (belki[0][0] + belki[0][2]) / 2; val cy = (belki[0][1] + belki[0][3]) / 2
        val b = doubleArrayOf(1e9, 1e9, -1e9, -1e9).also { b -> belki.forEach { f -> for (i in f.indices step 2) { b[0] = min(b[0], f[i]); b[1] = min(b[1], f[i + 1]); b[2] = max(b[2], f[i]); b[3] = max(b[3], f[i + 1]) } } }
        /** punkt symbolu najbliżej nazwy – względem niego nazwa jest powiększana z daleka */ val ax = max(b[0], min(b[2], tx)); val ay = max(b[1], min(b[3], ty + (if (rot != 0.0) 0.0 else tekst.size * fs * .58))); val waga = ids.size + (if (kraniec) 2.5 else 0.0) + (if (dalej) 2 else 0); var kat = 0.0; internal set }
    class Strzalka(val li: Int, val s: Double, val x: Double, val y: Double, /** linie, które jadą tędy w drugą stronę */ val b: List<Int>?)

    val linie: List<Linia>; val przystanki: List<Przystanek>; val numery: List<List<Znaczek>>; private val strzalki: List<Strzalka>; val kolory: Map<String, String>; val poLinii: Map<String, List<Linia>>; /** od najważniejszych */ val wazne: List<Przystanek>
    private val geo = HashMap<Int, (Double) -> DoubleArray>()

    init { fun zn(b: JsonArray, czesc: Boolean = false) = Znaczek(b[0].asInt, b[1].asDouble, b[2].asDouble, b[3].asDouble, czesc)
        linie = o.arr("L").map { val a = it.asJsonArray; val (p, k) = przebieg(a[2].asString); Linia(a[0].asString, a[1].asDouble, p, k) }; poLinii = linie.filter { it.p.isNotEmpty() }.groupBy { it.id }
        numery = o.arr("N").map { e -> e.asJsonArray.map { zn(it.asJsonArray) } }; kolory = o["C"]?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()?.associate { it.key to it.value.asString }.orEmpty()
        strzalki = o.arr("J").flatMap { e -> val a = e.asJsonArray; val li = a[0].asInt; if (linie.getOrNull(li)?.k.isNullOrEmpty()) emptyList() else (1 until a.size()).map { i -> val z = a[i]; val s = if (z.isJsonArray) z.asJsonArray[0].asDouble else z.asDouble; val q = punkt(li, s); Strzalka(li, s, q[0], q[1], if (z.isJsonArray && z.asJsonArray.size() > 1) z.asJsonArray.drop(1).map { it.asInt } else null) } }
        przystanki = o.arr("S").map { e -> val s = e.asJsonObject; val l = s.arr("l").map { it.asInt }; val t = s.arr("t"); val d = s.has("d") && s["d"].asString != "0"
            Przystanek(s["n"].asString, l, l.mapTo(LinkedHashSet()) { linie[it].id }, s.arr("b").map { b -> b.asJsonArray.map { it.asDouble }.toDoubleArray() }, s["r"].asDouble, t[0].asInt, t[1].asDouble, t[2].asDouble, t[3].asDouble, t[4].asDouble, t[5].asJsonArray.map { it.asString }, s.s("id"), s.has("T"), s.arr("g").map { zn(it.asJsonArray) } + s.arr("gs").map { zn(it.asJsonArray, true) },
                if (s.has("o0")) null else s.d("od"), d, s.arr("w").map { it.asString }).also { x -> if (d) { val p = linie[l[0]].p; val n = p.size; val e0 = hypot(p[0] / 10 - x.cx, p[1] / 10 - x.cy) < hypot(p[n - 2] / 10 - x.cx, p[n - 1] / 10 - x.cy); x.kat = if (e0) atan2(p[1] - p[3], p[0] - p[2]) else atan2(p[n - 1] - p[n - 3], p[n - 2] - p[n - 4]) } } }
        wazne = przystanki.sortedWith { a, b -> b.waga.compareTo(a.waga).let { if (it != 0) it else a.n.compareTo(b.n) } } }

    /** punkt i kierunek jazdy w odległości [s] od początku przebiegu linii */
    fun punkt(li: Int, s: Double) = geo.getOrPut(li) { geometria(linie[li].k) }(s)

    /** dotknięcie: przystanek albo null; [k] – jednostki na piksel, [t] – promień w pikselach, [pomin] – linie, do których zawęża się wybór */
    fun trafiony(x: Double, y: Double, k: Double, t: Double, zazn: Set<String>?): Przystanek? { var b: Przystanek? = null; var bd = t
        for (s in przystanki) { if (s.dalej || zazn != null && s.ids.none { it in zazn }) continue; val m = (bd + 20) * k; if (x < s.b[0] - m || x > s.b[2] + m || y < s.b[1] - m || y > s.b[3] + m) continue
            for (q in s.belki) for (i in 0 until q.size - 3 step 2) { val d = odcinek(x, y, q[i], q[i + 1], q[i + 2], q[i + 3]) / k - s.r / k; if (d < bd) { bd = d; b = s } } }; return b }
    /** linie pod palcem (z daleka pasy mają po 1–2 px: także sąsiednie, w które nie da się trafić osobno) */
    fun linieW(x: Double, y: Double, k: Double): List<String> { val t = 8 * k; var best = t; val o = LinkedHashMap<String, Double>()
        linie.forEach { l -> if (x < l.b[0] - t - 9 || x > l.b[2] + t + 9 || y < l.b[1] - t - 9 || y > l.b[3] + t + 9) return@forEach; var d = 1e9; for (i in 0 until l.p.size - 3 step 2) d = min(d, odcinek(x, y, l.p[i] / 10, l.p[i + 1] / 10, l.p[i + 2] / 10, l.p[i + 3] / 10)); d = max(0.0, d - l.w / 2); if (d <= t) { o[l.id] = min(d, o[l.id] ?: 1e9); best = min(best, d) } }
        return o.filter { it.value <= best + max(1.0, 1.5 * k) }.keys.toList() }

    /** prostokąt obejmujący linie; null – żadnej z nich tu nie ma */
    fun ramkaLinii(ids: List<String>): DoubleArray? { val q = ids.flatMap { poLinii[it].orEmpty() }; return if (q.isEmpty()) null else doubleArrayOf(q.minOf { it.b[0] }, q.minOf { it.b[1] }, q.maxOf { it.b[2] }, q.maxOf { it.b[3] }) }
    /** czy którakolwiek z linii przechodzi przez prostokąt (albo żadnej tu nie ma) */
    fun widac(ids: List<String>, x0: Double, y0: Double, x1: Double, y1: Double): Boolean { val q = ids.flatMap { poLinii[it].orEmpty() }; return q.isEmpty() || q.any { l -> (2 until l.p.size step 2).any { i -> przecina(x0, y0, x1, y1, l.p[i - 2] / 10, l.p[i - 1] / 10, l.p[i] / 10, l.p[i + 1] / 10) } } }
    private fun przecina(x0: Double, y0: Double, x1: Double, y1: Double, a: Double, b: Double, c: Double, d: Double): Boolean { var t0 = 0.0; var t1 = 1.0; for ((p, q) in listOf(a - c to a - x0, c - a to x1 - a, b - d to b - y0, d - b to y1 - b)) { if (p == 0.0) { if (q < 0) return false } else { val r = q / p; if (p < 0) t0 = max(t0, r) else t1 = min(t1, r) } }; return t0 <= t1 }

    // ---- to, co zależy od zaznaczenia i kolorów: liczone raz
    /** fragment kresek z ramką [b] – rysowane są tylko te w kadrze; [d] – kolejne kawałki, [linie] – łamane */
    class Czesc(val b: DoubleArray) { val d = ArrayList<Kawalek>(); val linie = ArrayList<DoubleArray>() }
    class Pas(val kolor: String, val w: Double, val czesci: List<Czesc>)
    class Belki(val on: Boolean, val r: Double, val c: Czesc)
    class Znaczki(val kolor: String, val w: Double, val c: Czesc)
    /** podpis: nazwa przystanku ([s]) albo numery na linii ([e]); [o] – prostokąt względem punktu (ax, ay), [u] – najmniejsza wielkość, [km] – skala, do której go widać */
    class Podpis(val s: Przystanek?, val e: List<Znaczek>?, val ax: Double, val ay: Double, val u: Double, val pd: Double, val cr: Double, val sr: Double, val o: DoubleArray) { var km = 1e9; internal set; /** widoczność: 0–1, −1 – jeszcze nierysowany */ var al = -1.0; val klucz: Any get() = s ?: e!![0].let { Triple(it.li, it.x, it.y) } }

    /** kreski do rysowania: linie jednego pasa razem, każdy kawałek raz; pas podzielony na fragmenty z ramką */
    fun pasy(ids: Set<String>?, kolor: (String) -> String?): List<Pas> { class G(val c: String, val w: Double) { val s = HashSet<List<Double>>(); val a = ArrayList<Czesc>(); var o: Czesc? = null }; val g = LinkedHashMap<String, G>()
        linie.forEach { l -> val c = kolor(l.id); if (c == null || l.k.isEmpty() || ids != null && l.id !in ids) return@forEach; val q = g.getOrPut(if (osobno) "l" + l.id else c) { G(c, l.w) }
            for (z in l.k) { if (!q.s.add(z.klucz)) continue; var o = q.o; val x0 = min(z.x, z.x2); val y0 = min(z.y, z.y2); val x1 = max(z.x, z.x2); val y1 = max(z.y, z.y2)
                if (o == null || o.d.size > 70 || max(o.b[2], x1) - min(o.b[0], x0) > MX || max(o.b[3], y1) - min(o.b[1], y0) > MX) { o = Czesc(doubleArrayOf(x0, y0, x1, y1)); q.a.add(o); q.o = o }
                val b = o.b; b[0] = min(b[0], x0); b[1] = min(b[1], y0); b[2] = max(b[2], x1); b[3] = max(b[3], y1); o.d.add(z) } }
        g.values.forEach { q -> q.a.forEach { o -> for (i in 0..3) o.b[i] = (o.b[i] + (if (i < 2) -1 else 1) * (q.w * 5 + 60)) / 10 } }; return g.values.map { Pas(it.c, it.w, it.a) } }
    /** zwykłe przystanki (belki) jednej wielkości i okolicy razem; najpierw przygaszone */
    fun belki(zazn: Set<String>?): List<Belki> { val g = LinkedHashMap<List<Any>, Belki>(); val ce = 800.0
        for (s in przystanki) { if (s.dalej || s.od != null) continue; val on = zazn == null || s.ids.any { it in zazn }; val q = g.getOrPut(listOf(on, s.r, floor(s.cx / ce), floor(s.cy / ce))) { Belki(on, s.r, Czesc(doubleArrayOf(1e9, 1e9, -1e9, -1e9))) }; q.c.linie.addAll(s.belki); val m = s.r + 4; val b = q.c.b; b[0] = min(b[0], s.b[0] - m); b[1] = min(b[1], s.b[1] - m); b[2] = max(b[2], s.b[2] + m); b[3] = max(b[3], s.b[3] + m) }
        return g.values.sortedBy { it.on } }
    /** znaczki kierunku (<<<<<) na odcinkach, którymi linia jeździ tylko w jedną stronę; [tekst] – biały albo czarny, zależnie od koloru linii */
    fun znaczki(zazn: Set<String>?, kolor: (String) -> String?, tekst: (String) -> String): List<Znaczki> { val g = LinkedHashMap<List<Any>, Znaczki>(); val p = HashMap<String, HashMap<Long, DoubleArray>>(); val ce = 900.0
        for (z in strzalki) { val l = linie[z.li]; val c0 = kolor(l.id); if (c0 == null || zazn != null && l.id !in zazn || z.b != null && z.b.any { j -> val i = linie[j].id; kolor(i) != null && (zazn == null || i in zazn) }) continue
            val x = floor(z.x / 40).toLong(); val y = floor(z.y / 40).toLong(); val m = p.getOrPut(if (osobno) "l" + l.id else c0) { HashMap() }; var jest = false; for (i in -1..1) for (j in -1..1) m[(x + i) * 100000 + y + j]?.let { if (abs(it[0] - z.x) + abs(it[1] - z.y) < 30) jest = true }; if (jest) continue; m[x * 100000 + y] = doubleArrayOf(z.x, z.y)
            val c = tekst(c0); val a = l.w; val q = g.getOrPut(listOf(c, a, floor(z.x / ce), floor(z.y / ce))) { Znaczki(c, a, Czesc(doubleArrayOf(1e9, 1e9, -1e9, -1e9))) }; val b = q.c.b; b[0] = min(b[0], z.x - a * 1.5); b[1] = min(b[1], z.y - a * 1.5); b[2] = max(b[2], z.x + a * 1.5); b[3] = max(b[3], z.y + a * 1.5)
            for (n in -2..2) { val s = z.s + n * a * .44; val pp = punkt(z.li, s + a * .15); val t = punkt(z.li, s - a * .15); val h = a * .34; q.c.linie.add(doubleArrayOf(t[0] - t[3] * h, t[1] + t[2] * h, pp[0], pp[1], t[0] + t[3] * h, t[1] - t[2] * h)) } }; return g.values.toList() }

    private fun podpis(s: Przystanek, mierz: (String, Boolean) -> Double): Podpis { val w = s.tekst.maxOf { mierz(it, s.kraniec) } * s.fs / 20; val h = s.tekst.size * s.fs * 1.16; var a = if (s.an == 0) 0.0 else if (s.an == 2) -w else -w / 2; var c = a + w; var d = h; s.znaki.forEach { g -> a = min(a, g.x); c = max(c, g.x + g.w); d = max(d, g.y + BH) }
        val cr = cos(s.rot * Math.PI / 180); val sr = sin(s.rot * Math.PI / 180); val p = listOf(a to 0.0, c to 0.0, c to d, a to d).map { (px, py) -> doubleArrayOf(s.tx - s.ax + px * cr - py * sr, s.ty - s.ay + px * sr + py * cr) }
        return Podpis(s, null, s.ax, s.ay, FPX / s.fs, if (s.kraniec || s.dalej) 5.0 else 9.0, cr, sr, doubleArrayOf(p.minOf { it[0] }, p.minOf { it[1] }, p.maxOf { it[0] }, p.maxOf { it[1] })) }
    /** mapa zajętości linii: jaka część prostokąta leży na liniach */
    private fun zajetosc(zazn: Set<String>?): (Double, Double, Double, Double) -> Double { var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9; val q = ArrayList<DoubleArray>(); val seen = HashSet<Pair<List<Double>, Double>>()
        for (l in linie) if (zazn == null || l.id in zazn) for (c in l.k) { if (!seen.add(c.klucz to l.w)) continue; val p = doubleArrayOf(c.x / 10, c.y / 10, c.x2 / 10, c.y2 / 10); q.add(p); x0 = min(x0, min(p[0], p[2])); y0 = min(y0, min(p[1], p[3])); x1 = max(x1, max(p[0], p[2])); y1 = max(y1, max(p[1], p[3])) }
        if (q.isEmpty()) return { _, _, _, _ -> 0.0 }; val c = max(6.0, sqrt((x1 - x0 + 20) * (y1 - y0 + 20) / 1.5e6)); val w = ceil((x1 - x0) / c).toInt() + 2; val h = ceil((y1 - y0) / c).toInt() + 2; val s = IntArray((w + 1) * (h + 1))
        for (p in q) { val n = max(1, ceil(hypot(p[2] - p[0], p[3] - p[1]) / c * 1.5).toInt()); for (i in 0..n) s[(floor((p[1] + (p[3] - p[1]) * i / n - y0) / c).toInt() + 1) * (w + 1) + floor((p[0] + (p[2] - p[0]) * i / n - x0) / c).toInt() + 1] = 1 }
        for (j in 1..h) { var r = 0; for (i in 1..w) { r += s[j * (w + 1) + i]; s[j * (w + 1) + i] = s[(j - 1) * (w + 1) + i] + r } }
        fun gx(v: Double) = Math.round((v - x0) / c).toInt().coerceIn(0, w)
        fun gy(v: Double) = Math.round((v - y0) / c).toInt().coerceIn(0, h) * (w + 1)
        return { a, b, e, f -> val i = gx(a); val j = gy(b); val k = gx(e); val l = gy(f); (s[l + k] - s[l + i] - s[j + k] + s[j + i]) * c * c / max(1.0, (e - a) * (f - b)) } }
    /** podpisy i skala, powyżej której każdy ustępuje ważniejszym – zależy tylko od skali, więc przy przesuwaniu nic nie znika i nie wraca; [mierz] – szerokość tekstu przy wielkości 20 (pogrubiony) */
    fun podpisy(zazn: Set<String>?, cur: Przystanek?, mierz: (String, Boolean) -> Double): List<Podpis> { val out = ArrayList<Podpis>(); (if (cur != null) listOf(cur) + wazne.filter { it !== cur } else wazne).forEach { s -> if (zazn == null || s.ids.any { it in zazn }) out.add(podpis(s, mierz)) }; val zaj = zajetosc(zazn)
        for (e0 in numery) { val e = if (zazn != null) e0.filter { b -> linie.getOrNull(b.li)?.id in zazn } else e0; if (e.isEmpty()) continue; val x = e.sumOf { it.x } / e.size; val y = e.sumOf { it.y } / e.size
            out.add(Podpis(null, e, x, y, 12.5 / 22, 7.0, 1.0, 0.0, doubleArrayOf(e.minOf { it.x - x - it.w / 2 }, e.minOf { it.y - y - 11 }, e.maxOf { it.x - x + it.w / 2 }, e.maxOf { it.y - y + 11 }))) }
        val ce = 90.0; var l: List<Podpis> = out; var pk = .9; var k = 1.2; while (k < 30 && l.size > 1) { val g = HashMap<Long, ArrayList<DoubleArray>>(); val m = ArrayList<Podpis>()
            for (it in l) { val z = max(1 / k, it.u); val q = z * k; val p = if (q > 1) min(it.pd, (q - 1) * 30 - 1) else -2.0; val x = it.ax / k; val y = it.ay / k; val a = x + it.o[0] * z; val b = y + it.o[1] * z; val c = x + it.o[2] * z; val d = y + it.o[3] * z; var h = false
                if (q > 1) szukaj@ for (i in floor((a - p) / ce).toLong()..floor((c + p) / ce).toLong()) for (j in floor((b - p) / ce).toLong()..floor((d + p) / ce).toLong()) g[i * 8192 + j]?.forEach { r -> if (a - p < r[2] && c + p > r[0] && b - p < r[3] && d + p > r[1]) { h = true; return@forEach } }.also { if (h) break@szukaj }
                // powiększona nazwa zwykłego przystanku nie może leżeć na linii – wtedy ustępuje
                if (!h && it.s != null && !it.s.kraniec && !it.s.dalej && it.s !== cur && q > 1.12 && zaj((a + 1.5) * k, (b + 1.5) * k, (c - 1.5) * k, (d - 1.5) * k) > .07) h = true
                if (h) { it.km = pk; continue }; m.add(it); val mm = if (it.e != null && q > 1) 26 else 0; val r = doubleArrayOf(a - mm, b - mm, c + mm, d + mm); for (i in floor(r[0] / ce).toLong()..floor(r[2] / ce).toLong()) for (j in floor(r[1] / ce).toLong()..floor(r[3] / ce).toLong()) g.getOrPut(i * 8192 + j) { ArrayList() }.add(r) }
            l = m; pk = k; k *= 1.07 }
        return out }

    /** widok: lewy górny róg i jednostki na piksel (gęstość 1) dla okna [w] × [h]; [blisko] – punkt i skala, inaczej całość (bardzo rozległa sieć – środek miasta) */
    fun widok(w: Double, h: Double, blisko: DoubleArray?, zaZnak: Boolean = false): DoubleArray { val fit = max(ramka[2] / w, ramka[3] / h) * 1.03; val far = min(fit, if (w < 700) 9.0 else 7.5); fun cl(p: Double, a: Double, l: Double, q: Double) = if (l <= 2 * q) a + l / 2 else max(a + q, min(a + l - q, p))
        if (blisko != null && !zaZnak) { val k = min(blisko[2], far); return doubleArrayOf(cl(blisko[0], ramka[0], ramka[2], w * k / 2 * .8) - w * k / 2, cl(blisko[1], ramka[1], ramka[3], h * k / 2 * .8) - h * k / 2, k) }
        var cx = ramka[0] + ramka[2] / 2; var cy = ramka[1] + ramka[3] / 2; if (far < fit) { val o = wazne.take(12); cx = cl(o.map { it.cx }.sorted()[o.size / 2], ramka[0], ramka[2], w * far / 2); cy = cl(o.map { it.cy }.sorted()[o.size / 2], ramka[1], ramka[3], h * far / 2) }; return doubleArrayOf(cx - w * far / 2, cy - h * far / 2, far) }
    /** fragment sieci widoczny na mapie ([g]: lewa, dolna, prawa, górna – stopnie) → miejsce i skala na schemacie */
    fun miejsce(g: DoubleArray, st: (String) -> Stop?, zazn: Set<String>?, w: Double, h: Double): DoubleArray? { val mx = (g[0] + g[2]) / 2; val my = (g[1] + g[3]) / 2; val tu = ArrayList<Przystanek>(); var b: Przystanek? = null; var bd = 1e18
        przystanki.forEach { s -> val q = s.id?.takeIf { !s.dalej }?.let(st) ?: return@forEach; if (zazn != null && s.ids.none { it in zazn }) return@forEach; val dx = (q.lon - mx) * .58; val dy = q.lat - my; val d = dx * dx + dy * dy; if (q.lon in g[0]..g[2] && q.lat in g[1]..g[3]) tu.add(s); if (d < bd) { bd = d; b = s } }
        if (tu.size < 3) return b?.let { doubleArrayOf(it.cx, it.cy, 1.9) }; fun q(f: (Przystanek) -> Double) = tu.map(f).sorted().let { it[floor(it.size * .12).toInt()] to it[ceil(it.size * .88).toInt() - 1] }
        val (x0, x1) = q { it.cx }; val (y0, y1) = q { it.cy }; return doubleArrayOf((x0 + x1) / 2, (y0 + y1) / 2, max(1.3, min(3.6, max((x1 - x0) / w, (y1 - y0) / h) * 1.25))) }
    /** przystanek o tej nazwie (także jeden z kilku pod wspólną nazwą „A / B”) */
    /** znak z przystankiem o tych słupkach (także jednym z przystanków węzła), a gdy takiego nie ma – o tej nazwie */
    fun znak(ids: Set<String>, nazwa: String) = przystanki.firstOrNull { it.id in ids } ?: przystanki.firstOrNull { q -> q.wezel.any { it in ids } } ?: przystanek(nazwa)
    /** ten sam przystanek z innego zestawu (węzeł ma w nazwie wszystkie swoje przystanki: „A / B”) */
    fun odpowiednik(o: Przystanek) = przystanek(o.n) ?: o.n.split(" / ").firstNotNullOfOrNull { przystanek(it) }
    fun przystanek(nazwa: String) = przystanki.firstOrNull { it.n == nazwa } ?: przystanki.firstOrNull { nazwa in it.n.split(" / ") }

    companion object {
        /** napis przystanku węzła na przełączniku odjazdów: pusty, gdy żaden inny nie ma tych samych ikon ([l] – nazwy przystanków o tych samych ikonach, razem z nim); inaczej nazwa bez początku wspólnego z innym (jak mpShort na stronie) */
        fun krotko(n: String, l: List<String>): String { fun kon(s: String, i: Int) = i == s.length || s[i].isWhitespace() || s[i] in "/(,-"
            fun f(x: String): String { var b = 0; for (g in l) if (g != x) { var i = 1; while (i <= x.length && i <= g.length && x[i - 1] == g[i - 1]) { if (kon(x, i) && kon(g, i)) b = max(b, i); i++ } }; return x.substring(b).trimStart(' ', '-', '–', '/', '(', ',').trimEnd(' ', ')') }
            val t = f(n); return if (l.size < 2) "" else if (l.any { it != n && f(it) == t }) n else t }
        /** najmniejsza wielkość nazwy na ekranie i wysokość znaku linii przy krańcu (jak ZN w schematy.mjs) */ const val FPX = 10.5; const val BH = 20.0; private const val MX = 7000
        fun odcinek(x: Double, y: Double, a: Double, b: Double, c: Double, d: Double): Double { val dx = c - a; val dy = d - b; val l = dx * dx + dy * dy; val t = if (l > 0) (((x - a) * dx + (y - b) * dy) / l).coerceIn(0.0, 1.0) else 0.0; return hypot(x - a - t * dx, y - b - t * dy) }
        private val ZETON = Regex("[Mla]|-?[0-9]+")
        /** przebieg „M..l..a..” → punkty (łuki: środek i koniec) i kawałki */
        fun przebieg(d: String): Pair<DoubleArray, List<Kawalek>> { val t = ZETON.findAll(d).map { it.value }.toList(); val p = ArrayList<Double>(); val k = ArrayList<Kawalek>(); var x = 0.0; var y = 0.0; var i = 0; var c = ""
            while (i < t.size) { if (t[i] == "M" || t[i] == "l" || t[i] == "a") c = t[i++]; if (c == "M") { x = t[i++].toDouble(); y = t[i++].toDouble(); p.add(x); p.add(y); continue }
                var r = 0.0; var s = false; if (c == "a") { r = t[i].toDouble(); s = t[i + 4] != "0"; i += 5 }; val x2 = x + t[i++].toDouble(); val y2 = y + t[i++].toDouble()
                if (c == "a") { val dx = x2 - x; val dy = y2 - y; val l = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }; val h = sqrt(max(0.0, r * r - l * l / 4)); val f = (r - h) * (if (s) 1 else -1); p.add((x + x2) / 2 + dy / l * f); p.add((y + y2) / 2 - dx / l * f) }
                p.add(x2); p.add(y2); k.add(Kawalek(x, y, x2, y2, r, s)); x = x2; y = y2 }; return p.toDoubleArray() to k }
        private class Lk(val s: Double, val l: Double, val r: Double, val w: Int, val x: Double, val y: Double, val a: Double, val ux: Double, val uy: Double)
        private fun geometria(k: List<Kawalek>): (Double) -> DoubleArray { val a = ArrayList<Lk>(); var s0 = 0.0
            for (q in k) { val dx = (q.x2 - q.x) / 10; val dy = (q.y2 - q.y) / 10; val l = hypot(dx, dy); if (l < 1e-6) continue; val r = q.r / 10; val z = if (r > 0 && l < 2 * r * .9999) { val h = sqrt(r * r - l * l / 4) * (if (q.s) 1 else -1); val cx = (q.x + q.x2) / 20 - dy / l * h; val cy = (q.y + q.y2) / 20 + dx / l * h; Lk(s0, 2 * r * asin(l / 2 / r), r, if (q.s) 1 else -1, cx, cy, atan2(q.y / 10 - cy, q.x / 10 - cx), 0.0, 0.0) } else Lk(s0, l, 0.0, 0, q.x / 10, q.y / 10, 0.0, dx / l, dy / l); a.add(z); s0 += z.l }
            return f@{ s -> if (a.isEmpty()) return@f doubleArrayOf(0.0, 0.0, 1.0, 0.0); var i = 0; var j = a.size - 1; while (i < j) { val m = (i + j + 1) / 2; if (a[m].s <= s) i = m else j = m - 1 }; val z = a[i]; val q = (s - z.s).coerceIn(0.0, z.l); if (z.r == 0.0) doubleArrayOf(z.x + z.ux * q, z.y + z.uy * q, z.ux, z.uy) else { val v = z.a + z.w * q / z.r; val c = cos(v); val n = sin(v); doubleArrayOf(z.x + z.r * c, z.y + z.r * n, -n * z.w, c * z.w) } } } }
}
