package io.github.plazel.zbiorkominfo.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** Dane na urządzeniu: pierwsze pobranie, uzupełnienie, bez zmian, nowsze budowanie, budowanie w trakcie, brak sieci, uszkodzony plik. ./uruchom.sh TestMagazynu [obszar] */
fun main(a: Array<String>) {
        val area = a.firstOrNull() ?: "tri"; val data = File("../data"); val tmp = File.createTempFile("mag", "").also { it.delete(); it.mkdirs() }; val over = java.util.concurrent.ConcurrentHashMap<String, ByteArray>(); var down = false; val hits = java.util.Collections.synchronizedList(ArrayList<String>()); var hook: ((String) -> Unit)? = null
        val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); srv.executor = Executors.newFixedThreadPool(8)
        srv.createContext("/") { x -> val p = x.requestURI.path.drop(1); hook?.invoke(p); val b = if (down) null else over[p] ?: File(data, p).takeIf { it.isFile }?.readBytes(); val tag = b?.let { "\"" + it.contentHashCode() + "\"" }
            if (b == null) x.sendResponseHeaders(if (down) 503 else 404, -1) else if (x.requestHeaders.getFirst("If-None-Match") == tag) { hits.add("304 $p"); x.sendResponseHeaders(304, -1) } else { hits.add("200 $p"); x.responseHeaders.add("ETag", tag); x.responseHeaders.add("Content-Encoding", "gzip"); x.sendResponseHeaders(200, 0); java.util.zip.GZIPOutputStream(x.responseBody).use { it.write(b) } }; x.close() }
        srv.start(); var bad = 0; fun ok(t: String, v: Boolean) { println((if (v) "OK   " else "BŁĄD ") + t); if (!v) bad++ }
        val base = "http://127.0.0.1:${srv.address.port}/"; var db = Baza(File(tmp, "d"), base)
        ok("na początku nic nie ma", db.local(area) == null)
        val z = db.first(area)!!; ok("pierwsze pobranie – tylko spis", hits.size == 1); val ref = Dane(data); val r = z.index(area).routes.first(); val l = z.line(r); ok("linia na żądanie", l.dirs.size == ref.line(r).dirs.size && hits.size == 2)
        ok("uzupełnienie", db.sync(area) == Baza.Wynik.TE_SAME); val n = hits.size; val ix = z.index(area)
        var diff = 0; ix.routes.forEach { q -> val x = z.line(q); val y = ref.line(q); if (x.d0 != y.d0 || x.dirs.size != y.dirs.size || x.dirs.indices.any { i -> val u = x.dirs[i]; val v = y.dirs[i]; !u.dt.contentEquals(v.dt) || u.plans.size != v.plans.size || u.plans.indices.any { !u.plans[it].a.contentEquals(v.plans[it].a) } || u.stops.map { it.id } != v.stops.map { it.id } }) diff++ }
        ok("wszystkie linie z miejsc w pliku (${ix.routes.size})", diff == 0 && hits.size == n); hits.clear()
        ok("bez zmian", db.sync(area) == Baza.Wynik.TE_SAME && hits == listOf("304 ix/$area.json")); hits.clear()
        down = true; db = Baza(File(tmp, "d"), base); ok("bez sieci – zapisane dane", db.local(area)!!.line(r).dirs.size == l.dirs.size && db.sync(area) == Baza.Wynik.BRAK_SIECI); down = false
        val t0 = File(data, "ix/$area.json").readText();
        fun gen(s: String) = t0.replace(Regex("\"generated\":\\s*\"[^\"]*\""), "\"generated\":\"$s\"").toByteArray()
        over["ix/$area.json"] = gen("nowsze"); val before = db.local(area)!!; hits.clear()
        ok("nowsze dane", db.sync(area) == Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "nowsze" && hits.count { it.startsWith("200") } == 1); ok("poprzedni komplet jeszcze czytelny", before.line(ix.routes.last()).dirs.isNotEmpty() && before.dir.exists())
        over["ix/$area.json"] = gen("a"); var once = false; hook = { if (it.startsWith("rp/") && !once) { once = true; over["ix/$area.json"] = gen("b") } }; ok("budowanie w trakcie pobierania", db.sync(area) == Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "b"); hook = null
        ok("najwyżej dwa komplety", File(tmp, "d/$area").listFiles()!!.count { it.isDirectory } == 2)
        over["ix/$area.json"] = gen("c"); over["rp/${r.rp}.json"] = "{\"10\":{".toByteArray(); ok("uszkodzony plik – zostają poprzednie dane", runCatching { db.sync(area) }.getOrNull() != Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "b" && db.local(area)!!.line(r).dirs.isNotEmpty()); over.remove("rp/${r.rp}.json")
        over["ix/$area.json"] = "<html>".toByteArray(); ok("strona błędu zamiast spisu", runCatching { db.sync(area) }.getOrNull() != Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "b"); over.remove("ix/$area.json")
        z.file("map.json"); println("miejsce: ${db.size() / 1024} KB"); db.keepOnly(emptySet()); ok("usunięcie danych", db.local(area) == null)
        println("niezaliczone: $bad"); srv.stop(0); (srv.executor as java.util.concurrent.ExecutorService).shutdownNow(); tmp.deleteRecursively(); System.exit(if (bad > 0) 1 else 0)
    }
