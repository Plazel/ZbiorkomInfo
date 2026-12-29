package io.github.plazel.zbiorkominfo.core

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
    @Synchronized fun first(a: String): Zestaw? { local(a)?.let { return it }; val r = Http.get(base + "ix/$a.json") ?: return null; if (!r.ok) return null; return activate(stage(a, r)) }

    private fun stage(a: String, r: Http.Resp): Zestaw { val d = File(area(a), "nowy"); d.deleteRecursively(); File(d, "rp").mkdirs(); File(d, "rt").mkdirs(); val z = Zestaw(this, a, d); z.put("ix.json", r.body, r.etag); z.index(a); return z }

    private fun activate(z: Zestaw): Zestaw { val old = local(z.area); val key = "z" + java.lang.Long.toString(System.currentTimeMillis(), 36); val d = File(area(z.area), key)
        if (!z.dir.renameTo(d)) throw IOException("zapis danych"); val n = Zestaw(this, z.area, d); val f = File(area(z.area), "biezacy"); val t = File(area(z.area), "biezacy.tmp"); t.writeText(key); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }; cur[z.area] = n
        area(z.area).listFiles()?.forEach { if (it.isDirectory && it.name != key && it.name != old?.dir?.name) it.deleteRecursively() }; return n }

    /** Nowsze dane obszaru w całości (albo uzupełnienie brakujących plików); po „NOWE” – local(a) to nowy komplet. */
    @Synchronized fun sync(a: String, onStep: (Postep) -> Unit = {}): Wynik {
        repeat(3) {
            val o = local(a); val r = Http.get(base + "ix/$a.json", etag = o?.etag("ix.json")) ?: return Wynik.BRAK_SIECI
            if (r.same && o != null) return if (complete(o, null, onStep)) Wynik.TE_SAME else Wynik.BRAK_SIECI
            if (!r.ok) return Wynik.BRAK_SIECI
            val z = stage(a, r); if (!complete(z, o, onStep)) { z.dir.deleteRecursively(); return Wynik.BRAK_SIECI }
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
    /** dodatkowe pliki kompletu (mapa, ulice, kursy na żywo), które były już potrzebne */
    fun extra(): List<String> = ((dir.listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".json") && it.name != "ix.json" }.map { it.name } + (File(dir, "rt").listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.map { "rt/" + it.name })

    fun put(p: String, b: ByteArray, etag: String?) { val f = File(dir, p); f.parentFile!!.mkdirs(); val t = File(dir, "$p.tmp"); t.writeBytes(b); if (p.startsWith("rp/")) File(dir, "$p.poz").writeText(split(b).entries.joinToString("\n") { "${it.key}\t${it.value[0]}\t${it.value[1]}" })
        if (!t.renameTo(f)) throw IOException("zapis $p"); tags.mkdirs(); val e = File(tags, p.replace('/', '_')); if (etag != null) e.writeText(etag) else e.delete() }
    fun take(p: String, o: Zestaw) { for (x in listOf(p, "$p.poz")) File(o.dir, x).takeIf { it.exists() }?.copyTo(File(dir, x).also { it.parentFile!!.mkdirs() }, true); o.etag(p)?.let { tags.mkdirs(); File(tags, p.replace('/', '_')).writeText(it) } }

    private fun need(p: String): File? = synchronized(locks.getOrPut(p) { Any() }) { val f = File(dir, p); if (has(p)) f else { val r = Http.get(baza.base + p, 30000); if (r != null && r.ok) { put(p, r.body, r.etag); f } else null } }
    override fun file(path: String): ByteArray? = if (path.startsWith("alerts_")) baza.fresh(path, 5 * 60000L) else if (path == "miasta.json") baza.fresh(path, 7 * 86400000L) else need(path)?.readBytes()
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
