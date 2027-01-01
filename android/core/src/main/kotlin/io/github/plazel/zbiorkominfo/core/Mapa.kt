package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken

/** Przebieg na mapie: kolejne szerokości i długości geograficzne. */
class Shape(val p: DoubleArray) { val size get() = p.size / 2; fun lat(i: Int) = p[i * 2]; fun lon(i: Int) = p[i * 2 + 1] }

/** Wariant linii: kierunek, czy trasa podstawowa, przystanki, przebieg. */
class MapVariant(val d: Int, val main: Boolean, val stops: List<String>, val n: Int, val note: Int, val shape: Shape, val depot: Boolean)

class MapLine(val id: String, val shapes: List<Shape>, val variants: List<Shape>, val dirs: List<List<String>>, val vr: List<MapVariant>, val notes: List<String>, /** przystanki tylko na wariantach */ val vs: List<String> = emptyList(), /** krańce wariantów */ val ve: List<String> = emptyList(), /** przystanki zjazdów do zajezdni */ val dp: List<String> = emptyList()) {
    /** słupki trasy podstawowej i wariantów */
    val stopIds: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { LinkedHashSet<String>().apply { dirs.forEach { addAll(it) }; vr.forEach { addAll(it.stops) } } }
}

/** Trasa linii wybrana na mapie: przebiegi, przystanki i to, co widać bladym kolorem pod nią. */
class MapRoute(val shapes: List<Shape>, val stops: List<String>, val pale: List<Shape>, val trasy: List<MapVariant> = emptyList())

/**
 * Wybór trasy linii na mapie: kierunek ([d], null – oba) i wariant ([v]: MAIN – trasa podstawowa, ALL – wszystkie, 0… – wariant z listy uwag).
 * Linie zbiorcze (Gdynia 7xx) zamiast wariantów mają przystanki początkowe ([poczatki]); wtedy [v] to numer początku, a ALL – wszystkie trasy.
 */
class MapChoice(val l: MapLine, private val name: (String) -> String, private val bezZajezdni: Boolean, private val techniczne: Boolean) {
    private val vr = l.vr.filter { it.shape.size > 1 && it.stops.size > 1 }
    private val glowne = vr.filter { it.main }
    /** kierunki trasy podstawowej */ val kierunki: List<Int> = glowne.map { it.d }.distinct().sorted()
    val poczatki: List<FanGroup> = if (!Timetable.fan.matches(l.id) || vr.map { it.d }.distinct().size != 1) emptyList() else fanGroups(vr.mapIndexed { i, v -> Triple(i, v.stops.map(name), if (v.main) 1 else 0) })
    /** numery wariantów do wyboru; przejazdy techniczne (tylko pierwszy i ostatni przystanek) – z „Dla nerdów” */
    val warianty: List<Int> = if (poczatki.isNotEmpty()) emptyList() else vr.filter { it.note >= 0 && !(bezZajezdni && it.depot) && (techniczne || it.main || it.stops.size > 2) }.map { it.note }.distinct().sorted()
    /** jest w czym wybierać */ val jest get() = kierunki.size > 1 || warianty.isNotEmpty() || poczatki.isNotEmpty()
    fun krance(d: Int?): Pair<String, String>? = (glowne.firstOrNull { it.d == (d ?: kierunki.firstOrNull()) })?.let { name(it.stops.first()) to name(it.stops.last()) }
    /** kierunek, w którym wariant jeździ: wybrany, a gdy tam nie jeździ – jego własny */
    fun kierunekWariantu(v: Int, d: Int?): Int? = if (d == null || v < 0 || poczatki.isNotEmpty()) d else vr.filter { it.note == v }.map { it.d }.let { if (d in it) d else it.firstOrNull() ?: d }
    fun opis(v: Int): String = l.notes.getOrElse(v) { "" }
    fun trasa(v: Int, d: Int?): MapRoute { val q = if (poczatki.isNotEmpty()) (if (v in poczatki.indices) poczatki[v].pats.map { vr[it] } else vr) else if (v == ALL) vr.filter { !(bezZajezdni && it.depot) && (techniczne || it.main || it.stops.size > 2) && (d == null || it.d == d) } else if (v >= 0) vr.filter { it.note == v && !(bezZajezdni && it.depot) }.let { x -> x.filter { d == null || it.d == d }.ifEmpty { x } } else glowne.filter { d == null || it.d == d }
        val s = LinkedHashSet<String>().apply { q.forEach { addAll(it.stops) } }.toList(); val cala = v == MAIN && d == null && poczatki.isEmpty()
        return MapRoute(if (cala || q.isEmpty()) l.shapes else q.map { it.shape }, if (q.isEmpty()) l.dirs.flatten() else s, if (cala) l.variants else if (v == ALL || v in poczatki.indices) emptyList() else l.shapes, if (cala) emptyList() else q) }
    companion object { const val MAIN = -1; const val ALL = -2 }
}

/** Linie narysowane na mapie miasta (data/map*.json). */
class MapData(val lines: Map<String, MapLine>) {
    companion object {
        fun path(area: String) = if (area in setOf("tri", "km", "ns", "byd")) "map.json" else "map_$area.json"
        private val COS = Math.cos(54.45 * Math.PI / 180)
        private fun shape(j: JsonReader): Shape { val b = IntBuf(256); j.beginArray(); while (j.hasNext()) b.add(j.nextInt()); j.endArray(); val g = b.out(); val o = DoubleArray(g.size); var x = 0; var y = 0
            for (i in 0 until g.size / 2) { x += g[i * 2]; y += g[i * 2 + 1]; o[i * 2] = -y / 100000.0; o[i * 2 + 1] = x / (COS * 100000) }; return Shape(o) }
        private inline fun JsonReader.arr(f: () -> Unit) { beginArray(); while (hasNext()) f(); endArray() }
        private inline fun JsonReader.obj(f: (String) -> Unit) { beginObject(); while (hasNext()) f(nextName()); endObject() }
        private fun JsonReader.strs(): List<String> { val l = ArrayList<String>(); arr { l.add(nextString()) }; return l }

        fun read(b: ByteArray, want: (String) -> Boolean = { true }): MapData { val j = JsonReader(b.inputStream().reader()); val m = LinkedHashMap<String, MapLine>()
            j.obj { k -> if (k != "routes") j.skipValue() else j.obj { id -> if (!want(id)) j.skipValue() else m[id] = line(j, id) } }; return MapData(m) }
        /** punkty przystanków na liniach (tylko do rysowania objazdów, [RysunekObjazdu]): linia → słupek → miejsce w jednostkach mapy strony */
        fun punkty(b: ByteArray, want: (String) -> Boolean = { true }): Map<String, Map<String, DoubleArray>> { val j = JsonReader(b.inputStream().reader()); val m = HashMap<String, Map<String, DoubleArray>>()
            j.obj { k -> if (k != "routes") j.skipValue() else j.obj { id -> if (!want(id)) j.skipValue() else j.obj { x -> if (x != "sn") j.skipValue() else { val o = HashMap<String, DoubleArray>(); j.obj { sid -> var n = 0; val q = DoubleArray(2); j.arr { val v = j.nextDouble(); if (n < 2) q[n] = v; n++ }; o[sid] = q }; m[id] = o } } } }; return m }
        private fun line(j: JsonReader, id: String): MapLine { val g = ArrayList<Shape>(); val v = ArrayList<Shape>(); val d = ArrayList<List<String>>(); val vr = ArrayList<MapVariant>(); var lt = emptyList<String>(); var dp = emptyList<String>(); var vs = emptyList<String>(); var ve = emptyList<String>()
            j.obj { k -> when (k) { "lt" -> lt = j.strs(); "vs" -> vs = j.strs(); "ve" -> ve = j.strs(); "g" -> j.arr { g.add(shape(j)) }; "v" -> j.arr { v.add(shape(j)) }; "d" -> j.arr { d.add(j.strs()) }; "dp" -> if (j.peek() == JsonToken.BEGIN_ARRAY) dp = j.strs() else j.skipValue()
                "vr" -> j.arr { var di = 0; var main = false; var s = emptyList<String>(); var n = 0; var l = -1; var q: Shape? = null
                    j.obj { x -> when (x) { "d" -> di = j.nextInt(); "m" -> main = j.nextInt() != 0; "s" -> s = j.strs(); "n" -> n = j.nextInt(); "l" -> l = if (j.peek() == JsonToken.NUMBER) j.nextInt() else { j.skipValue(); -1 }; "g" -> q = shape(j); else -> j.skipValue() } }
                    if (q != null && q!!.size > 1) vr.add(MapVariant(di, main, s, n, l, q!!, false)) }
                else -> j.skipValue() } }
            val ds = dp.toHashSet(); return MapLine(id, g.filter { it.size > 1 }, v.filter { it.size > 1 }, d, vr.map { if (!it.main && it.stops.any { s -> s in ds }) MapVariant(it.d, it.main, it.stops, it.n, it.note, it.shape, true) else it }, lt, vs, ve, dp) }
    }
}
