package io.github.plazel.zbiorkominfo.core

import java.time.LocalDate
import java.time.LocalDateTime

/** Dzień jako liczba dni od 1.01.1970 – arytmetyka na datach bez stref czasowych. */
typealias Day = Int

fun dayOf(y: Int, m: Int, d: Int): Day = LocalDate.of(y, m, d).toEpochDay().toInt()
fun dayOf(d: LocalDate): Day = d.toEpochDay().toInt()

/** „20261224” → dzień */
fun dayOf(s: String): Day = dayOf(s.substring(0, 4).toInt(), s.substring(4, 6).toInt(), s.substring(6, 8).toInt())

val Day.date: LocalDate get() = LocalDate.ofEpochDay(toLong())

/** 0 – niedziela … 6 – sobota (jak getDay() na stronie) */
val Day.dow: Int get() = Math.floorMod(this + 4, 7)
val Day.monday: Day get() = this - (dow + 6) % 7
val Day.ymd: String get() = date.let { "%04d%02d%02d".format(it.year, it.monthValue, it.dayOfMonth) }
val Day.mmdd: String get() = ymd.substring(4)

/** „24.12” */
val Day.dm: String get() = date.let { "%02d.%02d".format(it.dayOfMonth, it.monthValue) }
val Day.dmy: String get() = dm + "." + date.year

private val DN_WIN = arrayOf("w niedzielę", "w poniedziałek", "we wtorek", "w środę", "w czwartek", "w piątek", "w sobotę")
private val DN = arrayOf("Niedziela", "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota")
private val DN_DO = arrayOf("niedzieli", "poniedziałku", "wtorku", "środy", "czwartku", "piątku", "soboty")
private val MC_D = arrayOf("stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca", "sierpnia", "września", "października", "listopada", "grudnia")

/** „w sobotę 02.01.2027” */
fun dayLabel(d: Day) = DN_WIN[d.dow] + " " + d.dmy
/** „Czwartek 24.12” */
fun dayNameDm(d: Day) = DN[d.dow] + " " + d.dm
fun dayNameLower(d: Day) = DN[d.dow].lowercase()
fun untilText(d: Day) = "Rozkład obowiązuje tylko do ${DN_DO[d.dow]}, ${d.date.dayOfMonth}\u00a0${MC_D[d.date.monthValue - 1]}"
fun estText(d: Day?) = if (d == null) "Rozkład przewidywany" else "Rozkład przewidywany – opublikowano do ${DN_DO[d.dow]}, ${d.date.dayOfMonth}\u00a0${MC_D[d.date.monthValue - 1]}"

/** daty kolumny: „28.12 – 31.12”, „04.01, 05.01” */
fun dmList(l: List<Day>): String {
    val g = ArrayList<IntArray>()
    l.sorted().forEach { a -> val x = g.lastOrNull(); if (x != null && x[1] + 1 == a) x[1] = a else g.add(intArrayOf(a, a)) }
    return g.joinToString(", ") { (a, b) -> if (a == b) a.dm else if (a + 1 == b) a.dm + ", " + b.dm else a.dm + " – " + b.dm }
}

/** minuta zegara: 1450 → „00:10” */
fun hm(min: Double): String { val m = Math.floorMod(Math.round(min).toInt(), 1440); return "%02d:%02d".format(m / 60, m % 60) }
fun hm(min: Int): String = hm(min.toDouble())
fun LocalDateTime.minuteOfDay(): Int = hour * 60 + minute

/** Święta państwa (landu) miasta – te same reguły co na stronie. */
object Holidays {
    private val COUNTRY = mapOf(
        "ffm" to "de-he", "fl" to "de-sh", "kie" to "de-sh", "ber" to "de-be", "ham" to "de-hh", "ffo" to "de-bb", "muc" to "de-by", "kol" to "de-nw",
        "prg" to "cz", "bts" to "sk", "brn" to "cz", "ost" to "cz", "ams" to "nl", "haa" to "nl", "osl" to "no", "brg" to "no",
    )
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Set<Day>>()

    private fun easter(y: Int): Day {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        return dayOf(y, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1)
    }

    private fun of(cc: String, y: Int): Set<Day> = cache.getOrPut("$cc$y") {
        val out = HashSet<Day>()
        fun fx(vararg md: Int) = md.forEach { out.add(dayOf(y, it / 100, it % 100)) }
        fun ez(vararg n: Int) = n.forEach { out.add(easter(y) + it) }
        when {
            cc == "cz" -> { fx(101, 501, 508, 705, 706, 928, 1028, 1117, 1224, 1225, 1226); ez(-2, 1) }
            cc == "sk" -> { fx(101, 106, 501, 705, 829, 1101, 1224, 1225, 1226); if (y != 2026) fx(508, 915); ez(-2, 1) }
            cc == "nl" -> { fx(101, 1225, 1226); ez(1, 39, 50); val k = dayOf(y, 4, 27); out.add(if (k.dow == 0) k - 1 else k); if (y % 5 == 0) fx(505) }
            cc == "no" -> { fx(101, 501, 517, 1225, 1226); ez(-3, -2, 1, 39, 50) }
            cc.startsWith("de") -> {
                fx(101, 501, 1003, 1225, 1226); ez(-2, 1, 39, 50)
                if (cc == "de-be") fx(308)
                if (cc == "de-hh" || cc == "de-sh" || cc == "de-bb") fx(1031)
                if (cc == "de-bb") ez(0, 49)
                if (cc == "de-by") fx(106, 815, 1101)
                if (cc == "de-nw") fx(1101)
                if (cc == "de-by" || cc == "de-nw" || cc == "de-he") ez(60)
            }
            else -> { fx(101, 106, 501, 503, 815, 1101, 1111, 1224, 1225, 1226); ez(0, 1, 49, 60) }
        }
        out
    }

    fun isHoliday(d: Day, city: String) = d in of(COUNTRY[city] ?: "pl", d.date.year)

    /** typ dnia z samego kalendarza: w – roboczy, s – sobota, h – niedziela i święto */
    fun plain(d: Day, city: String): Char = if (d.dow == 0 || isHoliday(d, city)) 'h' else if (d.dow == 6) 's' else 'w'

    /** święto poza niedzielą, 24.12, 31.12, 1.01 – dzień porównywany ze zwykłymi */
    fun special(d: Day, city: String) = (plain(d, city) == 'h' && d.dow != 0) || d.mmdd in SPEC
    private val SPEC = setOf("1224", "1231", "0101")

    /** dni powszednie wolne od szkoły w Małopolsce (linie z rozkładem „f”) – te same daty co SCH_OFF w index.html i build.py */
    private val SCH_OFF = listOf("20261223" to "20261231", "20270215" to "20270228", "20270325" to "20270330", "20270626" to "20270831").map { (a, b) -> dayOf(a)..dayOf(b) }
    fun schoolOff(d: Day) = SCH_OFF.any { d in it }
}
