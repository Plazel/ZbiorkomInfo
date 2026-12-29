package io.github.plazel.zbiorkominfo.core

/** Numery linii w tekście komunikatu – tylko po słowie „linia”, „tramwaj”, „autobus”… i w wyliczeniu po nim. */
object Miejsca {
    private val KW = Regex("(?<![\\p{L}])(?:lini\\p{L}*|tramwaj\\p{L}*|autobus\\p{L}*|trolejbus\\p{L}*|Linien?|Tram|Bus|link\\p{L}*)\\s*:?\\s+(?:nr\\.?\\s*)?", RegexOption.IGNORE_CASE)
    private val NUM = Regex("^(?:[A-Z]{0,3}\\d{1,3}[A-Z]?|[A-Z]{1,3})(?![\\p{L}\\d]|[:.]\\d)"); private val SEP = Regex("^(?:\\s*,\\s*(?:oraz\\s+|i\\s+)?|\\s+(?:i|oraz|a|und|and)\\s+|\\s*/\\s*)(?:lini\\p{L}*\\s+)?(?:nr\\.?\\s*)?")
    fun linii(t: String, lines: List<String>, ok: (String) -> Boolean): List<Pair<Int, Int>> { val out = ArrayList<Pair<Int, Int>>()
        KW.findAll(t).forEach { k -> var i = k.range.last + 1; if (out.isNotEmpty() && i <= out.last().second) return@forEach
            while (true) { val m = NUM.find(t.substring(i)) ?: break; val n = m.value; if (!ok(n) || lines.isNotEmpty() && n !in lines && n.none { it.isDigit() }) break; out.add(i to i + n.length); i += n.length; val s = SEP.find(t.substring(i)) ?: break; i += s.value.length } }
        return out }
}
