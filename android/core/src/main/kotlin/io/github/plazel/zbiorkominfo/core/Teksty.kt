package io.github.plazel.zbiorkominfo.core

/** Porządek alfabetyczny (polski, liczby według wartości) – taki sam na każdym urządzeniu, niezależnie od systemowego Collatora. */
object Natural : Comparator<String> {
    private const val LETTERS = "aąbcćdeęfghijklłmnńoópqrsśtuvwxyzźż"
    private fun letterRank(c: Char): Int { val i = LETTERS.indexOf(c); return if (i >= 0) 1000 + i * 10 else -1 }

    private fun rank(c0: Char): Int {
        val c = c0.lowercaseChar()
        letterRank(c).let { if (it > 0) return it }
        if (c.isDigit()) return 500 + Character.digit(c, 10)
        if (c.isWhitespace()) return 1
        if (c.isLetter()) {
            val b = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)[0]
            letterRank(b).let { if (it > 0) return it }
            return 5000 + c.code
        }
        val p = "_-‐–—,;:!?.'‘’\"„”()[]{}@*/\\&#%".indexOf(c)
        return if (p >= 0) 2 + p else 300 + (c.code and 127)
    }

    override fun compare(a: String, b: String): Int {
        var i = 0; var j = 0; var tie = 0
        while (i < a.length && j < b.length) {
            val x = a[i]; val y = b[j]
            if (x.isDigit() && y.isDigit()) {
                var i2 = i; while (i2 < a.length && a[i2].isDigit()) i2++
                var j2 = j; while (j2 < b.length && b[j2].isDigit()) j2++
                val p = a.substring(i, i2).trimStart('0'); val q = b.substring(j, j2).trimStart('0')
                if (p.length != q.length) return p.length - q.length
                val c = p.compareTo(q); if (c != 0) return c
                i = i2; j = j2; continue
            }
            val r = rank(x) - rank(y); if (r != 0) return r
            if (tie == 0 && x != y) {
                val lx = x.lowercaseChar(); val ly = y.lowercaseChar()
                tie = if (lx != ly) lx.compareTo(ly) else if (x.isLowerCase()) -1 else 1
            }
            i++; j++
        }
        val r = (a.length - i) - (b.length - j)
        return if (r != 0) r else tie
    }
}

/** bez znaków diakrytycznych, małymi literami – do wyszukiwania */
fun fold(t: String?): String {
    if (t.isNullOrEmpty()) return ""
    val n = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD)
    val sb = StringBuilder(n.length)
    for (c in n) if (c !in '\u0300'..'\u036f') sb.append(if (c == 'ł') 'l' else c)
    return sb.toString()
}

private val DW = Regex("(^|[^a-z])dw\\.\\s*")
private fun headKey(x: String): String { val f = DW.replace(fold(x), "$1dworzec "); return buildString { f.forEach { if (it in 'a'..'z' || it in '0'..'9') append(it) } } }

/** ten sam kierunek zapisany inaczej („Dw. Centralny” – „Dworzec Centralny”) */
fun sameHead(h: String?, head: String): Boolean {
    if (h.isNullOrEmpty()) return true
    val a = headKey(h); val b = headKey(head)
    if (a.isEmpty() || b.isEmpty()) return true
    return a.contains(b.take(8)) || b.contains(a.take(8))
}
