package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/** Pobieranie plików (HTTPS, gzip, warunkowe po ETag). */
object Http {
    class Resp(val code: Int, val body: ByteArray, val etag: String?) { val ok get() = code in 200..299; val same get() = code == 304 }

    /** null – brak połączenia */
    fun get(url: String, timeoutMs: Int = 15000, etag: String? = null, max: Int = 64 shl 20): Resp? {
        var c: HttpURLConnection? = null
        return try {
            c = open(url, timeoutMs); if (etag != null) c.setRequestProperty("If-None-Match", etag); c.setRequestProperty("Accept-Encoding", "gzip")
            val code = c.responseCode; val s = if (code in 200..299) c.inputStream else null
            val b = s?.use { i -> all(if (c.getHeaderField("Content-Encoding").equals("gzip", true)) GZIPInputStream(i, 32768) else i, max) } ?: ByteArray(0)
            Resp(code, b, c.getHeaderField("ETag"))
        } catch (e: IOException) { null } finally { c?.disconnect() }
    }

    fun open(url: String, timeoutMs: Int): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = minOf(timeoutMs, 10000); readTimeout = timeoutMs; instanceFollowRedirects = true; setRequestProperty("User-Agent", "ZbiorkomInfo-Android") }

    fun all(i: InputStream, max: Int): ByteArray { val o = ByteArrayOutputStream(65536); val b = ByteArray(32768); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > max) throw IOException("za duży plik") }; return o.toByteArray() }
}

/** Dane strony zapisane na urządzeniu: dla każdego obszaru komplet plików z jednego budowania. */
class Baza(val dir: File, val base: String) {
    class Postep(val done: Int, val total: Int)
    enum class Wynik { NOWE, TE_SAME, BRAK_SIECI }

    private fun area(a: String) = File(dir, a)
    private val cur = ConcurrentHashMap<String, Zestaw>()

    /** zapisany komplet obszaru; null – nic jeszcze nie pobrano */
    fun local(a: String): Zestaw? = cur[a] ?: runCatching { File(area(a), "biezacy").readText().trim() }.getOrNull()?.let { File(area(a), it) }?.takeIf { File(it, "ix.json").length() > 0 }?.let { Zestaw(this, a, it) }?.also { cur[a] = it }

    /** pierwsze pobranie obszaru: sam spis linii i przystanków – rozkłady linii dochodzą, gdy są potrzebne */
    @Synchronized fun first(a: String): Zestaw? { local(a)?.let { return it }; val r = Http.get(base + "ix/$a.json") ?: return null; if (!r.ok) return null; return activate(stage(a) { put("ix.json", r.body, r.etag) }) }

    private fun stage(a: String, ix: Zestaw.() -> Unit): Zestaw { val d = File(area(a), "nowy"); d.deleteRecursively(); File(d, "rp").mkdirs(); File(d, "rt").mkdirs(); val z = Zestaw(this, a, d); z.ix(); z.index(a); return z }

    // Spis odcisków (data/pliki.json): po każdym wdrożeniu GitHub Pages zmienia ETag wszystkich plików, więc bez spisu niezmienione rozkłady byłyby pobierane od nowa.
    class Plik(val h: String, val b: Long)
    class Spis(val pliki: Map<String, Plik>)
    @Volatile var spis: Spis? = null; private set
    /** null – brak połączenia; pusty – serwer nie ma spisu (wtedy po ETag) */
    fun nowySpis(): Spis? { val r = Http.get(base + "pliki.json?t=" + System.currentTimeMillis() / 60000) ?: return null; if (!r.ok) return Spis(emptyMap())
        return runCatching { val p = HashMap<String, Plik>(); val j = JsonReader(ByteArrayInputStream(r.body).reader()); j.beginObject(); while (j.hasNext()) if (j.nextName() == "pliki") { j.beginObject(); while (j.hasNext()) { val n = j.nextName(); j.beginArray(); p[n] = Plik(j.nextString(), j.nextLong()); j.endArray() }; j.endObject() } else j.skipValue(); Spis(p) }.getOrDefault(Spis(emptyMap())).also { spis = it } }

    /** sieć dróg i chodników obszaru (trasy piesze w Połączeniach) */ private fun piesze(a: String, k: String) = k == "walk/$a.json" || k.startsWith("walk/${a}_")
    /** schematy miast obszaru – w układzie, w którym każda linia ma własny pas, jeśli taki jest */
    private fun schemat(a: String, k: String, m: Map<String, Plik>) = k.startsWith("schemat/") && k != "schemat/spis.json" && (if (a == "tri") TRI else listOf(a)).any { k.startsWith("schemat/${it}_") } && (k.endsWith("-o.json") || k.removeSuffix(".json") + "-o.json" !in m)
    /** pliki potrzebne do pracy bez internetu: rozkłady wszystkich linii, mapa, trasy piesze, kursy na żywo; [pelny] = false – tylko te, które już są w telefonie */
    private fun lista(a: String, ix: Index, o: Zestaw?, m: Spis, pelny: Boolean): List<String> { val rp = ix.routes.mapNotNull { it.rp }.distinct().map { "rp/$it.json" }; val e = o?.extra().orEmpty()
        return if (!pelny) (rp.filter { o != null && o.has(it) } + e).filter { it in m.pliki } else (rp + (listOf(MapData.path(a), "rt/$a.json") + (if (a == "byd") listOf("byd_live.json") else emptyList()) + e).filter { it in m.pliki } + m.pliki.keys.filter { piesze(a, it) || schemat(a, it, m.pliki) }.sorted()).distinct() }
    /** czy obszar jest w telefonie w całości */
    fun pelny(a: String): Boolean = local(a)?.let { z -> z.index(a).routes.all { it.rp == null || z.has("rp/${it.rp}.json") } && z.has(MapData.path(a)) } ?: false
    /** miejsce zajęte przez obszar, w bajtach */
    fun rozmiar(a: String): Long = local(a)?.dir?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0
    /** ile miejsca zajmie obszar pobrany w całości (rozkłady wg spisu; bez spisu 0) */
    fun wielkosc(a: String): Long = spis?.pliki?.let { m -> val rp = (if (a == "tri") TRI else listOf(a)).map { "rp/${it}_" }; m.entries.filter { (k, _) -> k == "ix/$a.json" || k == MapData.path(a) || k == "rt/$a.json" || piesze(a, k) || schemat(a, k, m) || rp.any { k.startsWith(it) } }.sumOf { it.value.b } } ?: 0

    private fun activate(z: Zestaw): Zestaw { val old = local(z.area); val key = "z" + java.lang.Long.toString(System.currentTimeMillis(), 36); val d = File(area(z.area), key)
        if (!z.dir.renameTo(d)) throw IOException("zapis danych"); val n = Zestaw(this, z.area, d); val f = File(area(z.area), "biezacy"); val t = File(area(z.area), "biezacy.tmp"); t.writeText(key); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }; cur[z.area] = n
        area(z.area).listFiles()?.forEach { if (it.isDirectory && it.name != key && it.name != old?.dir?.name) it.deleteRecursively() }; return n }

    /** Nowsze dane obszaru w całości (albo uzupełnienie brakujących plików); po „NOWE” – local(a) to nowy komplet. */
    @Synchronized fun sync(a: String, pelny: Boolean = true, spis0: Spis? = null, onStep: (Postep) -> Unit = {}): Wynik {
        for (i in 0 until 3) {
            val m = (if (i == 0) spis0 else null) ?: nowySpis() ?: return Wynik.BRAK_SIECI; val h = m.pliki["ix/$a.json"] ?: break; val o = local(a); var zle = false; val ta = o != null && o.odcisk("ix.json") == h.h
            /* pobranie z odciskiem w adresie (omija stare kopie na serwerach pośrednich); inna treść niż w spisie – spis i całość jeszcze raz, a za trzecim razem przyjmowana, jeśli daje się odczytać */
            fun pobierz(p: String, na: String, z: Zestaw): Boolean { val q = m.pliki[p]; val r = Http.get(base + p + (if (q != null) "?h=" + q.h else ""), 30000) ?: return false; if (!r.ok) return false; if (q != null && sha(r.body) != q.h) { zle = true; if (i < 2) return false }; z.put(na, r.body, null); return true }
            fun reszta(z: Zestaw, l: List<String>): Boolean { val lock = Any(); var n = 0; if (l.isNotEmpty()) onStep(Postep(0, l.size)); return Live.par(l) { p -> val ok = pobierz(p, p, z); synchronized(lock) { n++; onStep(Postep(n, l.size)) }; ok }.all { it == true } }
            if (ta) { val l = lista(a, o!!.index(a), o, m, pelny); if (l.none { o.has(it) && o.odcisk(it) != m.pliki[it]?.h && it in m.pliki }) { if (reszta(o, l.filter { !o.has(it) })) return Wynik.TE_SAME; if (zle) { Thread.sleep(PAUZA); continue }; return Wynik.BRAK_SIECI } }
            var ok = true; val z = runCatching { stage(a) { if (ta) take("ix.json", o!!) else if (!pobierz("ix/$a.json", "ix.json", this)) { ok = false; throw IOException("spis") } } }.getOrNull()
            if (z != null) { val l = lista(a, z.index(a), o, m, pelny); val (te, inne) = l.partition { p -> o != null && o.has(p) && (p !in m.pliki || o.odcisk(p) == m.pliki[p]!!.h) }; te.forEach { z.take(it, o!!) }; if (runCatching { reszta(z, inne) }.getOrDefault(false)) { activate(z); return Wynik.NOWE } }
            File(area(a), "nowy").deleteRecursively(); if (!zle) return Wynik.BRAK_SIECI; Thread.sleep(PAUZA)
        }
        return poEtag(a, pelny, onStep)
    }

    /** dawny sposób – gdy serwer nie ma spisu odcisków */
    private fun poEtag(a: String, pelny: Boolean, onStep: (Postep) -> Unit): Wynik {
        repeat(3) {
            val o = local(a); val r = Http.get(base + "ix/$a.json", etag = o?.etag("ix.json")) ?: return Wynik.BRAK_SIECI
            if (r.same && o != null) return if (!pelny || complete(o, null, onStep)) Wynik.TE_SAME else Wynik.BRAK_SIECI
            if (!r.ok) return Wynik.BRAK_SIECI
            val z = stage(a) { put("ix.json", r.body, r.etag) }; if (!complete(z, o, onStep)) { z.dir.deleteRecursively(); return Wynik.BRAK_SIECI }
            val q = Http.get(base + "ix/$a.json", etag = r.etag) ?: return Wynik.BRAK_SIECI   // (budowanie wgrane w trakcie pobierania – jeszcze raz)
            if (q.same || q.ok && q.body.contentEquals(r.body)) { activate(z); return Wynik.NOWE }
        }
        return Wynik.BRAK_SIECI
    }

    private fun complete(z: Zestaw, o: Zestaw?, onStep: (Postep) -> Unit): Boolean {
        val want = z.index(z.area).routes.mapNotNull { it.rp }.distinct().map { "rp/$it.json" } + (o?.extra() ?: emptyList()); val todo = want.filter { !z.has(it) }; val lock = Any(); var n = 0; onStep(Postep(0, todo.size))
        return Live.par(todo) { p -> val old = o?.takeIf { it.has(p) }; val r = Http.get(base + p, 30000, old?.etag(p)); val ok = when { r == null -> false; r.same && old != null -> { z.take(p, old); true }; r.ok -> { z.put(p, r.body, r.etag); true }; else -> r.code == 404 && !p.startsWith("rp/") }
            synchronized(lock) { n++; onStep(Postep(n, todo.size)) }; ok }.all { it == true }
    }

    /** plik wspólny dla wszystkich miast albo często odświeżany (utrudnienia): z sieci, bez sieci – ostatni zapisany */
    fun fresh(p: String, ttl: Long): ByteArray? { val f = File(dir, "wspolne/$p"); val e = File(dir, "wspolne/$p.etag"); val now = System.currentTimeMillis()
        synchronized(p.intern()) { if (f.exists() && now - f.lastModified() in 0 until ttl) return f.readBytes(); val r = Http.get(base + p, etag = if (f.exists() && e.exists()) e.readText() else null)
            if (r != null && r.ok) { f.parentFile!!.mkdirs(); f.writeBytes(r.body); if (r.etag != null) e.writeText(r.etag) else e.delete(); return r.body }; if (r != null && r.same) f.setLastModified(now); return if (f.exists()) f.readBytes() else null } }

    companion object { /** przerwa przed ponowieniem, gdy na serwerze akurat zmieniają się dane */ var PAUZA = 4000L; private val TRI = listOf("gda", "gdy", "sop", "tri", "all")
        fun sha(b: ByteArray): String = java.security.MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }.take(12) }
    /** miejsce zajęte przez dane, w bajtach */
    fun size(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    /** usuwa zapisane dane pozostałych miast */
    @Synchronized fun keepOnly(areas: Set<String>) { dir.listFiles()?.forEach { if (it.isDirectory && it.name != "wspolne" && it.name !in areas) { cur.remove(it.name); it.deleteRecursively() } } }
}

/** Komplet danych jednego obszaru. */
class Zestaw(private val baza: Baza, val area: String, val dir: File) : Source {
    private val locks = ConcurrentHashMap<String, Any>(); private val tags = File(dir, "etag"); private var ix: Index? = null
    private val pos = ConcurrentHashMap<String, Map<String, LongArray>>()
    private val lines = object : LinkedHashMap<String, Line>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Line>?) = size > 260 }

    fun has(p: String) = File(dir, p).let { it.exists() && it.length() > 0 } && (!p.startsWith("rp/") || File(dir, "$p.poz").exists())
    fun etag(p: String): String? = File(tags, p.replace('/', '_')).takeIf { it.exists() }?.readText()
    /** odcisk pliku jak w data/pliki.json (dla plików z wersji 1.0 liczony przy pierwszym pytaniu) */
    fun odcisk(p: String): String? { val h = File(tags, p.replace('/', '_') + ".h"); if (h.exists()) return h.readText(); val f = File(dir, p); if (!f.exists()) return null; return Baza.sha(f.readBytes()).also { tags.mkdirs(); h.writeText(it) } }
    /** dodatkowe pliki kompletu (mapa, ulice, kursy na żywo), które były już potrzebne */
    fun extra(): List<String> = ((dir.listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".json") && it.name != "ix.json" }.map { it.name } + (File(dir, "rt").listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.map { "rt/" + it.name } + (File(dir, "walk").listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.map { "walk/" + it.name } + (File(dir, "schemat").listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.map { "schemat/" + it.name })

    fun put(p: String, b: ByteArray, etag: String?) { val f = File(dir, p); f.parentFile!!.mkdirs(); val t = File(dir, "$p.tmp"); t.writeBytes(b); if (p.startsWith("rp/")) File(dir, "$p.poz").writeText(split(b).entries.joinToString("\n") { "${it.key}\t${it.value[0]}\t${it.value[1]}" })
        if (!t.renameTo(f)) throw IOException("zapis $p"); tags.mkdirs(); val e = File(tags, p.replace('/', '_')); if (etag != null) e.writeText(etag) else e.delete(); File(tags, p.replace('/', '_') + ".h").writeText(Baza.sha(b)) }
    fun take(p: String, o: Zestaw) { for (x in listOf(p, "$p.poz")) File(o.dir, x).takeIf { it.exists() }?.copyTo(File(dir, x).also { it.parentFile!!.mkdirs() }, true); o.etag(p)?.let { tags.mkdirs(); File(tags, p.replace('/', '_')).writeText(it) }; o.odcisk(p)?.let { tags.mkdirs(); File(tags, p.replace('/', '_') + ".h").writeText(it) } }

    private fun need(p: String): File? = synchronized(locks.getOrPut(p) { Any() }) { val f = File(dir, p); if (has(p)) f else { val r = Http.get(baza.base + p, 30000); if (r != null && r.ok) { put(p, r.body, r.etag); f } else null } }
    override fun file(path: String): ByteArray? = if (path.startsWith("alerts_")) baza.fresh(path, 5 * 60000L) else if (path == "miasta.json") baza.fresh(path, 7 * 86400000L) else if (path == "schemat/spis.json") baza.fresh(path, 6 * 3600000L) else need(path)?.readBytes()
    override fun fetch(url: String, timeoutMs: Int): ByteArray? = Http.get(url, timeoutMs)?.takeIf { it.ok && it.body.isNotEmpty() }?.body
    @Synchronized override fun index(area: String): Index = ix ?: File(dir, "ix.json").inputStream().bufferedReader().use { Reader_.index(it) }.also { require(it.routes.isNotEmpty()) { "pusty spis linii" }; ix = it }

    override fun line(r: Route): Line {
        synchronized(lines) { lines[r.id] }?.let { return it }
        val p = "rp/${r.rp}.json"; val f = need(p) ?: throw IOException("Brak połączenia")
        val at = pos.getOrPut(p) { File(dir, "$p.poz").readLines().associate { l -> val q = l.split('\t'); q[0] to longArrayOf(q[1].toLong(), q[2].toLong()) } }[r.id] ?: throw IOException("Brak rozkładu linii ${r.n}")
        val b = ByteArray(at[1].toInt()); RandomAccessFile(f, "r").use { it.seek(at[0]); it.readFully(b) }
        val l = Reader_.one(ByteArrayInputStream(b).reader(), r.id); return synchronized(lines) { lines.getOrPut(r.id) { l } }
    }

    companion object {
        /** miejsca linii w pliku {"10":{…},"100":{…}} – żeby czytać tylko potrzebną */
        fun split(b: ByteArray): Map<String, LongArray> { val out = LinkedHashMap<String, LongArray>(); var i = 0; var depth = 0; var key = ""; var start = 0; var ks = 0
            while (i < b.size) { when (b[i].toInt().toChar()) {
                '"' -> { val s = i + 1; i++; while (b[i] != '"'.code.toByte()) { if (b[i] == '\\'.code.toByte()) i++; i++ }; if (depth == 1) { ks = s; key = String(b, ks, i - ks, Charsets.UTF_8) } }
                '{', '[' -> { depth++; if (depth == 2) start = i }
                '}', ']' -> { if (depth == 2) out[key] = longArrayOf(start.toLong(), (i + 1 - start).toLong()); depth-- } }; i++ }
            if (depth != 0) throw IOException("uszkodzony plik rozkładu"); return out }
    }
}
