package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.text.Normalizer

/** Znak albo piktogram z diod; [mt] – wiersz, nad którym stoją znaki diakrytyczne małej litery. */
class Znaczek(val w: Int, val h: Int, val mt: Int, private val px: BooleanArray) { operator fun get(x: Int, y: Int) = px[y * w + x] }

/** Kroje tablicy przygotowane ze strony (narzedzia/diody.mjs): tu tylko odczyt. */
internal object Kroje {
    class Znak(val dx: Int, val x: Int, val p: List<String>)
    class Kroj(val nazwa: String, val cap: Int, val gap: Int, val space: Int, val znaki: Map<String, Znak>, val duze: Map<Int, Znaczek>, val male: Map<Int, Znaczek>)

    private val wiersze: Map<String, String> by lazy { Kroje::class.java.getResourceAsStream("/diody.txt")!!.bufferedReader().use { r -> r.readLines().filter { it.isNotEmpty() }.associateBy { it.substringBefore('|') } } }
    private val mem = java.util.concurrent.ConcurrentHashMap<String, Kroj>()

    private fun bity(w: Int, h: Int, hex: String) = BooleanArray(w * h) { i -> Character.digit(hex[i / 4], 16) shr (3 - i % 4) and 1 == 1 }
    private fun znaczki(s: String, mt: Boolean = false): Map<Int, Znaczek> = if (s.isEmpty()) emptyMap() else s.split(',').associate { q -> val a = q.split(':'); val w = a[1].toInt(); val h = a[2].toInt(); a[0].toInt() to Znaczek(w, h, if (mt) a[3].toInt() else 0, bity(w, h, a.last())) }
    fun kroj(n: String): Kroj = mem.getOrPut(n) { val a = wiersze.getValue(n).split('|'); Kroj(n, a[1].toInt(), a[2].toInt(), a[3].toInt(), a[4].split(';').associate { m -> val b = m.split(':'); b[0] to Znak(b[1].toInt(), b[2].toInt(), b[3].split('/')) }, znaczki(a[5]), znaczki(a[6], true)) }
    fun duzy(h: Int, dx: Int, f: String) = kroj("D${h}_${dx}_$f")
    val numer: Map<Int, Znaczek> by lazy { znaczki(wiersze.getValue("NUM").split('|')[2]) }
    val nocny: Map<Int, Znaczek> by lazy { znaczki(wiersze.getValue("SQ").split('|')[2]) }
    val odstepNumeru: Int by lazy { wiersze.getValue("NUM").split('|')[1].toInt() }
    val piktogramy: Map<String, Znaczek> by lazy { wiersze.getValue("PIC").split('|')[2].split(',').associate { q -> val (k, w, h, b) = q.split(':'); k to Znaczek(w.toInt(), h.toInt(), 0, bity(w.toInt(), h.toInt(), b)) } }
}

/** Ustawienia tablicy – te same pola, co zapisane tablice konta na stronie. */
data class Tablica(
    val line: String = "", val color: String = "#0063b5", val digits: String = "auto", val mode: String = "color", val box: String = "on", val top: String = "", val bottom: String = "", val align: String = "center",
    val picto: String = "none", val xt: List<String> = emptyList(), val xb: List<String> = emptyList(), val ink: String = "white", val rows2: String = "small", val long: String = "fit", val case: String = "upper", val flap: String = "std", val id: String? = null,
) {
    /** teksty pokazywane po kolei: pierwszy oba wiersze główne, potem kolejne (wiersz bez kolejnego tekstu – swój główny) */
    val wersje: List<Tablica> get() { val n = 1 + maxOf(xt.size, xb.size); return if (n < 2) listOf(this) else (0 until n).map { i -> copy(top = xt.getOrNull(i - 1)?.trim()?.ifEmpty { null } ?: top.trim(), bottom = xb.getOrNull(i - 1)?.trim()?.ifEmpty { null } ?: bottom.trim()) } }
    val tytul: String get() = ((if (line.isNotEmpty()) "$line → " else "") + listOf(top, bottom).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ").ifEmpty { "bez kierunku" }).uppercase()
    /** folder na liście zapisanych: numer linii */
    val folder: String get() = line.trim().uppercase()
    val pusta: Boolean get() = line.isBlank() && top.isBlank()

    fun json(): JsonObject = JsonObject().apply { mapOf("line" to line, "color" to color, "digits" to digits, "box" to box, "top" to top, "bottom" to bottom, "align" to align, "picto" to picto).forEach { (k, v) -> addProperty(k, v) }
        add("xt", JsonArray().apply { xt.forEach { add(it) } }); add("xb", JsonArray().apply { xb.forEach { add(it) } }); addProperty("every", 6); mapOf("ink" to ink, "rows2" to rows2, "mode" to mode, "long" to long, "case" to case, "flap" to flap).forEach { (k, v) -> addProperty(k, v) } }
    /** do zapisania na koncie: identyfikator, czas i folder linii */
    fun zapis(id: String, t: Long): JsonObject = json().apply { addProperty("id", id); addProperty("t", t); addProperty("fd", folder) }

    companion object {
        const val CO_ILE_S = 6
        val START = Tablica(line = "6", color = "#d2001a", top = "Jelitkowo")
        val KOLORY = listOf("#d2001a", "#d95300", "#ffd500", "#3f7d00", "#006b2d", "#00726c", "#0063b5", "#1c3a9e", "#66217c", "#bf0067", "#734419", "#545c66", "#8b0000", "#e8401c", "#f5a300", "#7ab800", "#00a19a", "#0098d4", "#003f87", "#9b2589", "#e5007d", "#a5682a", "#000000", "#8a939c")
        val PIKTOGRAMY = listOf("none" to "Brak", "train" to "Pociąg", "plane" to "Samolot", "cemetery" to "Cmentarz", "candle" to "Znicz", "ferry" to "Prom", "lion" to "Lew", "pine" to "Sosna", "sbahn" to "S-Bahn", "ubahn" to "U-Bahn", "faehre" to "Prom (F)", "metroWaw" to "Metro (Warszawa)", "metroPrg" to "Metro (Praga)", "hospital" to "Szpital", "factory" to "Fabryka", "park" to "Park", "pr" to "P+R", "castle" to "Zamek", "shipyard" to "Stocznia", "beach" to "Plaża", "detour" to "Objazd")
        /** znaki diakrytyczne: małe i wielkie, w grupach liter podstawowych, alfabetycznie */
        fun znaki(wielkie: Boolean): List<List<String>> = (if (wielkie) ZN_D else ZN_M).split(' ').map { g -> g.map { it.toString() } }
        private const val ZN_M = "áâåäą čć ď éêěëėę íîïį ĺľł ňń ôöőó ŕř šś ť úûůüűų ýÿ žźż"
        private const val ZN_D = "ÁÂÅÄĄ ČĆ Ď ÉÊĚËĖĘ ÍÎÏİĮ ĹĽŁ ŇŃ ÔÖŐÓ ŔŘ ŠŚ Ť ÚÛŮÜŰŲ ÝŸ ŽŹŻ"

        /** tablica z konta albo zapamiętana w telefonie; pola, których nie ma, jak w nowej tablicy (starsze zapisy strony: anim, fr, box, ink) */
        fun z(o: JsonObject): Tablica {
            fun t(k: String, d: String) = o.s(k) ?: d
            val b = Tablica(); val box = t("box", b.box); val ink = t("ink", b.ink)
            fun lista(k: String) = o[k]?.takeIf { it.isJsonArray }?.asJsonArray?.map { x -> x.takeIf { it.isJsonPrimitive }?.asString ?: "" }
            var xt = lista("xt"); var xb = lista("xb"); if (xt == null || xb == null) { val fr = o[("fr")]?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { f -> f.takeIf { it.isJsonObject }?.asJsonObject?.let { (it.s("t") ?: "") to (it.s("b") ?: "") } } ?: t("alts", "").split('\n').map { it.trim() }.filter { it.isNotEmpty() }.map { it to it }; val a = t("anim", "none")
                xt = if (a == "top" || a == "both") fr.map { it.first }.dropLastWhile { it.isBlank() } else emptyList(); xb = if (a == "bottom" || a == "both") fr.map { it.second }.dropLastWhile { it.isBlank() } else emptyList() }
            return Tablica(t("line", ""), t("color", b.color), t("digits", b.digits), t("mode", if (box == "off") (if (ink == "amber") "amber" else "white") else "color"), box, t("top", ""), t("bottom", ""), t("align", b.align), t("picto", "none"), xt, xb, ink, t("rows2", b.rows2), t("long", b.long), t("case", b.case), t("flap", b.flap), o.s("id")) }
    }
}

/** Układ tablicy 200 × 24 diody – odpowiednik render() ze strony, dioda w diodę (PorownajDiody). */
object Diody {
    const val W = 200; const val H = 24
    /** miejsce na piktogram: stałe, żeby zmiana symbolu nie zmieniała napisu */
    private const val PIC = 23
    private const val BRAK = 100000

    /** [siatka] – kolor każdej diody (0 – zgaszona), [pole] – od której kolumny jest napis, [plynie] – wiersz się przewija, [pominiete] – znaki, których nie ma w krojach */
    class Obraz(val siatka: IntArray, val plynie: Boolean, val pole: Int, val pominiete: List<String>)

    private class Poz(val g: Znaczek?, val space: Int = 0, val znaki: List<String> = emptyList(), val mt: Int = 0, val lcx: Int? = null, val adv: Int? = null)
    private class Napis(val poz: List<Poz>, val w: Int, val sp: Int, val pom: List<String>)
    private class Wiersz(val s: Napis, val f: Kroje.Kroj, val cap: Int)
    private fun interface Pisz { fun set(x: Int, y: Int, c: Int) }

    private val MARK = mapOf('\u0301' to "acute", '\u030c' to "caron", '\u0302' to "circ", '\u0308' to "diaer", '\u030a' to "ring", '\u0307' to "dot", '\u030b' to "dacute", '\u0328' to "ogonek")
    private val ZAMIANA = mapOf('–' to '-', '—' to '-', '‐' to '-', '’' to '\'', '‘' to '\'', '`' to '\'', '´' to '\'', '"' to '\'', '„' to '\'', '“' to '\'', '”' to '\'').entries.associate { it.key.code to it.value.code }
    private fun kody(s: String): IntArray = s.codePoints().toArray()
    private fun tekst(c: Int) = String(Character.toChars(c))
    private fun mala(c: Int) = tekst(c).let { it != it.uppercase() }

    private fun napis(t: String, f: Kroje.Kroj, case: String, sp0: Int? = null): Napis {
        val poz = ArrayList<Poz>(); val pom = ArrayList<String>(); val up = when (case) { "lower" -> t.lowercase(); "mixed" -> t; else -> t.uppercase() }
        for (ch in kody(up)) {
            if (ch == 32 || ch == 160) { poz.add(Poz(null, f.space)); continue }
            if (f.male.isNotEmpty() && mala(ch)) {
                var b: Int? = ch; val mk = ArrayList<String>()
                if (f.male[ch] == null) { val d = Normalizer.normalize(tekst(ch), Normalizer.Form.NFD); b = d[0].code; for (m in d.drop(1)) MARK[m]?.let { mk.add(it) } ?: run { b = null } }
                if (b != null && mk.isNotEmpty()) { if (b == 'i'.code) b = 'ı'.code else if (b == 'j'.code) b = 'ȷ'.code }
                val g = b?.let { f.male[it] }
                if (g != null) { if (mk.firstOrNull() == "caron" && (b == 'd'.code || b == 't'.code || b == 'l'.code)) poz.add(Poz(g, 0, listOf("lcaron"), g.mt, g.w, g.w + 2)) else poz.add(Poz(g, 0, mk, g.mt)); continue }
            }
            val duza = if (case == "upper") tekst(ch) else tekst(ch).uppercase(); val k0 = kody(duza); var base: Int? = if (k0.size == 1) k0[0] else null; var mk: List<String> = emptyList()
            if (base == null || f.duze[base] == null) { val d = Normalizer.normalize(duza, Normalizer.Form.NFD); val l = ArrayList<String>(); var ok = true; for (m in d.drop(1)) MARK[m]?.let { l.add(it) } ?: run { ok = false }; base = if (ok) d[0].code else null; mk = l }
            if (base != null && f.duze[base] == null) ZAMIANA[base]?.let { base = it }
            val g = base?.let { f.duze[it] }; if (g == null) { pom.add(tekst(ch)); continue }
            if (base == 'L'.code && mk.firstOrNull() == "caron") mk = listOf("lcaron")
            poz.add(Poz(g, 0, mk))
        }
        while (poz.isNotEmpty() && poz.last().space > 0) poz.removeAt(poz.size - 1)
        while (poz.isNotEmpty() && poz.first().space > 0) poz.removeAt(0)
        val sp = sp0 ?: f.gap; var w = 0
        poz.forEachIndexed { i, p -> w += if (p.space > 0) p.space else p.adv ?: p.g!!.w; if (i < poz.size - 1) w += sp }
        return Napis(poz, w, sp, pom)
    }

    private fun wzor(o: Pisz, p: List<String>, x0: Int, y0: Int, c: Int, r: Int) = p.forEachIndexed { y, s -> for (x in s.indices) if (s[x] == '#' && x0 + x < r) o.set(x0 + x, y0 + y, c) }
    private fun znaczek(o: Pisz, b: Znaczek, x0: Int, y0: Int, c: Int, r: Int) { for (y in 0 until b.h) for (x in 0 until b.w) if (b[x, y] && x0 + x < r) o.set(x0 + x, y0 + y, c) }
    private fun rysuj(o: Pisz, s: Napis, f: Kroje.Kroj, x0: Int, capTop: Int, c: Int, r: Int) { var x = x0
        for (p in s.poz) { if (p.space > 0) { x += p.space + s.sp; continue }; val g = p.g!!; znaczek(o, g, x, capTop, c, r)
            for (mk in p.znaki) { val m = f.znaki[mk] ?: continue; val mw = m.p[0].length
                when (mk) { "ogonek" -> wzor(o, m.p, x + g.w - 2, capTop + f.cap, c, r); "lcaron" -> wzor(o, m.p, x + (p.lcx ?: m.x), capTop + (if (p.lcx != null) p.mt else 0), c, r)
                    else -> wzor(o, m.p, x + Math.floorDiv(g.w - mw, 2) + m.dx, capTop + p.mt - f.gap - m.p.size, c, r) } }
            x += (p.adv ?: g.w) + s.sp } }

    /** najwyższa i najniższa zapalona dioda każdej kolumny napisu (względem góry wielkich liter) */
    private class Obrys(val s: Napis, f: Kroje.Kroj) { private val z = 24; val gora = IntArray(s.w + 2 * z) { BRAK }; val dol = IntArray(s.w + 2 * z) { -BRAK }; val w = s.w
        init { rysuj({ x, y, _ -> val i = x + z; if (i in gora.indices) { if (y < gora[i]) gora[i] = y; if (y > dol[i]) dol[i] = y } }, s, f, 0, 0, 1, Int.MAX_VALUE) }
        fun dolAt(x: Int) = dol.getOrElse(x + z) { -BRAK }
        inline fun kolumny(f: (Int, Int) -> Unit) { for (i in gora.indices) if (gora[i] != BRAK) f(i - z, gora[i]) }
        val maxDol = dol.maxOrNull() ?: -BRAK; val minGora = gora.minOrNull() ?: BRAK }

    fun jasnosc(hex: String): Double { val n = hex.removePrefix("#").toIntOrNull(16) ?: 0
        fun k(v: Int) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * k(n shr 16 and 255) + 0.7152 * k(n shr 8 and 255) + 0.0722 * k(n and 255) }
    fun kolor(hex: String): Int = (0xFF000000 or (hex.removePrefix("#").toLongOrNull(16) ?: 0)).toInt()

    /** tryb tablicy (biały, bursztynowy, kolorowy, FlipDot) przełożony na kolor diod, pole numeru i cyfry */
    private fun wTrybie(s: Tablica): Tablica = when (s.mode) { "color", "flap" -> s.copy(ink = "white", box = "on", digits = "auto"); else -> { val con = s.digits == "contrast"; s.copy(ink = s.mode, box = if (con) "on" else "off", color = if (s.mode == "amber") "#ffa31a" else "#ffffff", digits = if (con) "dark" else "auto") } }

    /** obraz tablicy; [sx] – o ile diod przesunięty jest przewijany wiersz */
    fun obraz(t: Tablica, sx: Int = 0): Obraz = render(wTrybie(t), sx)
    /** FlipDot: krążki żółte (true) i czarne */
    fun krazki(t: Tablica, sx: Int = 0): Pair<BooleanArray, Boolean> = render(wTrybie(t.copy(mode = "white", digits = if (t.flap == "contrast") "contrast" else "auto")), sx).let { o -> BooleanArray(W * H) { i -> o.siatka[i] != 0 } to o.plynie }

    private fun render(st: Tablica, sx: Int): Obraz {
        val case = if (st.case == "lower" || st.case == "mixed") st.case else "upper"; val g = IntArray(W * H); val siatka = Pisz { x, y, c -> if (x in 0 until W && y in 0 until H) g[y * W + x] = c }
        val bialy = kolor(if (st.ink == "amber") "#ffa31a" else "#ffffff"); val pom = ArrayList<String>(); val fL = Kroje.kroj("L")

        // 1. numer linii
        var boxW = 0; val nr = st.line.filterNot { it.isWhitespace() || it == '\uFEFF' }
        if (nr.isNotEmpty()) { val cz = ArrayList<Pair<Znaczek, Int>>(); val kody = kody(nr)
            fun maly(c: Int) = kody(tekst(c).uppercase()).singleOrNull()?.let { fL.duze[it] }?.let { it to 22 - it.h }
            if (NOCNA.matches(nr)) { if (mala(kody[0])) maly(kody[0])?.let { cz.add(it) } else cz.add(Kroje.numer.getValue('N'.code) to 2); for (c in kody.drop(1)) cz.add(Kroje.nocny.getValue(c) to 2) }
            else for (c in kody) { if (mala(c)) { maly(c)?.let { cz.add(it) } ?: pom.add(tekst(c)) } else Kroje.numer[c]?.let { cz.add(it to 2) } ?: fL.duze[c]?.let { cz.add(it to 6) } ?: pom.add(tekst(c)) }
            if (cz.isNotEmpty()) { val gap = Kroje.odstepNumeru; val inner0 = cz.sumOf { it.first.w } + gap * (cz.size - 1)
                fun swieci(b: Znaczek) = (0 until b.w).filter { x -> (0 until b.h).any { y -> b[x, y] } }
                val lead = swieci(cz.first().first).firstOrNull() ?: 0; val trail = swieci(cz.last().first).lastOrNull()?.let { cz.last().first.w - 1 - it } ?: 0; val inner = inner0 - lead - trail
                boxW = if (cz.size == 1) maxOf(H, inner + 6) else inner + 6; val bezPola = st.box == "off"; val ciemne = !bezPola && (st.digits == "dark" || st.digits != "white" && jasnosc(st.color) > 0.55)
                if (!bezPola) { val k = kolor(st.color); for (y in 0 until H) for (x in 0 until boxW) siatka.set(x, y, k) }
                var x = Math.floorDiv(boxW - inner, 2) - lead; cz.forEach { (b, y) -> znaczek(siatka, b, x, y, if (ciemne) 0 else bialy, W); x += b.w + gap } } }

        // 2. kierunek
        val pic = Kroje.piktogramy[st.picto]; val areaL = if (boxW > 0) boxW + 3 else 3; val picL = if (pic != null) W - 3 - PIC else W; val areaR = if (pic != null) picL - 4 else W - 3; val avail = areaR - areaL
        val scroll = st.long == "scroll"; val fitW = if (scroll) Int.MAX_VALUE else avail; val top = st.top.trim(); val bottom = st.bottom.trim(); val wiersze = ArrayList<Wiersz>(); val lewo = st.align == "left"
        /* najmniejszy odstęp wierszy: każda dioda dolnego co najmniej o pusty wiersz niżej niż górnego w tej samej i sąsiednich kolumnach */
        fun odstep(a: Obrys, b: Obrys, start: Int): Int { var d = start; if (scroll && (a.w > avail || b.w > avail)) return maxOf(d, a.maxDol - b.minGora + 2)
            val tw = maxOf(a.w, b.w); val oa = if (lewo) 0 else Math.floorDiv(tw - a.w, 2); val ob = if (lewo) 0 else Math.floorDiv(tw - b.w, 2)
            b.kolumny { xs, t -> for (dx in -1..1) { val u = a.dolAt(xs + ob + dx - oa); if (u != -BRAK) d = maxOf(d, u - t + 2) } }; return d }

        if (top.isNotEmpty() && bottom.isNotEmpty() && st.rows2 == "equal") {
            fun para(f: Kroje.Kroj, sp: Int): Pair<Obrys, Pair<Obrys, IntArray>>? { val a = Obrys(napis(top, f, case, sp), f); val b = Obrys(napis(bottom, f, case, sp), f); if (a.w > fitW || b.w > fitW) return null
                val cap = f.cap; val minA = minOf(0, a.minGora); val maxB = maxOf(cap - 1, b.maxDol)
                for (gap in intArrayOf(2, 1)) { val d = odstep(a, b, cap + gap); if (d + cap > H - 2 || d + maxB + 1 - minA > H) continue
                    var c1 = 1 + Math.floorDiv(H - 2 - (d + cap), 2); c1 = maxOf(c1, -minA); if (c1 + d + maxB > H - 1) c1 = H - 1 - d - maxB; if (c1 < 1 || c1 + d + cap > H - 1) continue; return a to (b to intArrayOf(c1, c1 + d)) }
                return null }
            var jest = false
            szukaj@ for ((n, sp) in ROWNE) { val f = Kroje.kroj(n); val r = para(f, sp) ?: continue; wiersze.add(Wiersz(r.first.s, f, r.second.second[0])); wiersze.add(Wiersz(r.second.first.s, f, r.second.second[1])); jest = true; break@szukaj }
            if (!jest) { val f = Kroje.kroj("T"); wiersze.add(Wiersz(napis(top, f, case, 1), f, 4)); wiersze.add(Wiersz(napis(bottom, f, case, 1), f, 16)) }
        } else if (top.isNotEmpty() && bottom.isNotEmpty()) {
            fun pasuje(t: String, o: List<Pair<String, Int>>): Pair<Napis, Kroje.Kroj> { var r: Pair<Napis, Kroje.Kroj>? = null; for ((k, sp) in o) { val f = Kroje.kroj(k); val q = napis(t, f, case, sp) to f; r = q; if (q.first.w <= fitW) break }; return r!! }
            var (t, tf) = pasuje(top, listOf("M" to 2, "M" to 1, "S" to 1, "T" to 1)); val (b, bf) = pasuje(bottom, listOf("S" to 2, "S" to 1, "T" to 1)); val ob = Obrys(b, bf)
            fun ustaw(ts: Napis, f: Kroje.Kroj): IntArray? { val a = Obrys(ts, f); val d = if (scroll && (ts.w > avail || b.w > avail)) a.maxDol - ob.minGora + 2 else odstep(a, ob, 0); val b0 = minOf(17, H - 1 - ob.maxDol); val tMin = maxOf(0, -a.minGora); val t0 = minOf(if (f.nazwa == "M") 3 else 5, b0 - d); return if (t0 >= tMin) intArrayOf(t0, b0) else null }
            var pos = ustaw(t, tf)
            if (pos == null && tf.nazwa == "M") { val f = Kroje.kroj("S"); val s2 = napis(top, f, case, 1); if (s2.w <= fitW) ustaw(s2, f)?.let { t = s2; tf = f; pos = it } }
            val q = pos ?: intArrayOf(if (tf.nazwa == "M") 3 else 5, if (b.poz.any { "ogonek" in it.znaki }) 16 else 17); wiersze.add(Wiersz(t, tf, q[0])); wiersze.add(Wiersz(b, bf, q[1]))
        } else if (top.isNotEmpty() || bottom.isNotEmpty()) { val txt = top.ifEmpty { bottom }; val proba = napis(txt, fL, case); val needTop = if (proba.poz.any { p -> p.znaki.any { it != "ogonek" && it != "lcaron" } }) 3 else 0; val desc = proba.poz.any { it.g != null && it.g.h > fL.cap }; val ogonek = proba.poz.any { "ogonek" in it.znaki }
            var w: Wiersz? = null
            szukaj@ for (pas in intArrayOf(2, 1)) for (h in minOf(21, 22 - needTop) downTo (if (pas == 2) 15 else if (desc) 13 else 15)) { val base = if (desc) minOf(22, H - Math.round(3 * h / 13.0).toInt()) else 22; if (base - h < needTop) continue
                for ((f, sp) in if (pas == 2) DUZE2 else DUZE1) { val k = Kroje.duzy(h, pas, f); val t = napis(txt, k, case, sp); if (t.w <= fitW) { val dn = if (desc) Math.round(3 * h / 13.0).toInt() else if (ogonek) 2 else 0; w = Wiersz(t, k, maxOf(needTop, minOf(H - dn - h, needTop + Math.round((H - needTop - h - dn) / 2.0).toInt()))); break@szukaj } } }
            var r = w ?: Wiersz(proba, fL, 7); if (!scroll && r.s.w > avail) r = Kroje.kroj("M").let { Wiersz(napis(txt, it, case), it, 8) }; if (!scroll && r.s.w > avail) r = Kroje.kroj("S").let { Wiersz(napis(txt, it, case), it, 9) }; wiersze.add(r) }
        wiersze.forEach { pom.addAll(it.s.pom) }

        // wiersz przewijany od prawej do lewej, z odstępem 40 diod
        var plynie = false
        if (scroll) for (i in wiersze.indices.reversed()) { val l = wiersze[i]; if (l.s.w <= avail) continue; plynie = true; val p = l.s.w + 40; val off = Math.floorMod(sx, p); val okno = Pisz { x, y, c -> if (x in areaL until areaR) siatka.set(x, y, c) }
            for (b in intArrayOf(areaL - off, areaL - off + p)) rysuj(okno, l.s, l.f, b, l.cap, bialy, areaR); wiersze.removeAt(i) }
        val tw = minOf(avail, wiersze.maxOfOrNull { it.s.w } ?: 0); val gl = if (lewo) areaL else areaL + Math.floorDiv(areaR - areaL - tw, 2)
        wiersze.forEach { l -> rysuj(siatka, l.s, l.f, if (l.s.w >= tw || lewo) gl else gl + Math.floorDiv(tw - l.s.w, 2), l.cap, bialy, gl + tw) }

        // 3. piktogram
        if (pic != null) znaczek(siatka, pic, picL + Math.floorDiv(PIC - pic.w, 2), Math.floorDiv(H - pic.h, 2), bialy, W)
        return Obraz(g, plynie, areaL, pom.distinct())
    }

    private val NOCNA = Regex("[nN]\\d+")
    private val ROWNE = listOf(9, 8, 7, 6).flatMap { h -> listOf("0.45", "0.39", "0.33").flatMap { f -> listOf(2, 1).map { "D${h}_1_$f" to it } } } + listOf("S" to 1, "T" to 1)
    private val DUZE2 = listOf("0.5" to 2, "0.5" to 1, "0.45" to 1, "0.42" to 1); private val DUZE1 = listOf("0.45" to 2, "0.45" to 1, "0.39" to 2, "0.39" to 1, "0.33" to 1, "0.27" to 1)

    /** piktogram na środku pola 27 × 24 (wybór na liście) */
    fun piktogram(k: String): BooleanArray? = Kroje.piktogramy[k]?.let { p -> val ox = Math.floorDiv(27 - p.w, 2); val oy = Math.floorDiv(24 - p.h, 2); BooleanArray(27 * 24) { i -> val x = i % 27 - ox; val y = i / 27 - oy; x in 0 until p.w && y in 0 until p.h && p[x, y] } }
}
