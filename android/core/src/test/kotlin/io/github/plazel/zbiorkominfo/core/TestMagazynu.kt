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
            if (b == null) x.sendResponseHeaders(if (down) 503 else 404, -1) else if (x.requestHeaders.getFirst("If-None-Match") == tag) { if (p != "pliki.json") hits.add("304 $p"); x.sendResponseHeaders(304, -1) } else { if (p != "pliki.json") hits.add("200 $p"); x.responseHeaders.add("ETag", tag); x.responseHeaders.add("Content-Encoding", "gzip"); x.sendResponseHeaders(200, 0); java.util.zip.GZIPOutputStream(x.responseBody).use { it.write(b) } }; x.close() }
        srv.start(); var bad = 0; fun ok(t: String, v: Boolean) { println((if (v) "OK   " else "BŁĄD ") + t); if (!v) bad++ }
        over["pliki.json"] = "<html>".toByteArray()   // najpierw bez spisu odcisków (dawny sposób, po ETag)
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
        // ze spisem odcisków: jedno małe zapytanie, pobierane tylko zmienione pliki
        Baza.PAUZA = 50; over.clear(); val mapa = MapData.path(area); fun plik(p: String) = over[p] ?: File(data, p).readBytes()
        fun spis() { val l = (File(data, "ix").list()!!.map { "ix/$it" } + File(data, "rp").list()!!.map { "rp/$it" } + File(data, "rt").list()!!.map { "rt/$it" } + File(data, "walk").list()!!.filter { it.endsWith(".json") }.map { "walk/$it" } + data.list()!!.filter { it.startsWith("map") && it.endsWith(".json") } + "byd_live.json").sorted()
            over["pliki.json"] = ("{\"generated\":\"x\",\"pliki\":{" + l.joinToString(",") { val b = plik(it); "\"$it\":[\"${Baza.sha(b)}\",${b.size}]" } + "}}").toByteArray() }
        spis(); val rp0 = ix.routes.mapNotNull { it.rp }.distinct().map { "rp/$it.json" }; db = Baza(File(tmp, "e"), base); hits.clear(); db.first(area); ok("spis: pełne pobranie", db.sync(area) == Baza.Wynik.TE_SAME && db.pelny(area) && hits.map { it.drop(4) }.toSet().containsAll(rp0 + mapa)); println("   pobrano: ${hits.size} plików, w telefonie ${db.rozmiar(area) / 1024} KB, zapowiadane ${db.wielkosc(area) / 1024} KB")
        ok("spis: wielkość z odcisków zgodna z zajętym miejscem (±15 %)", area == "ns" || db.wielkosc(area).toDouble() / db.rozmiar(area) in .85..1.15); hits.clear(); ok("spis: bez zmian – żaden plik", db.sync(area) == Baza.Wynik.TE_SAME && hits.isEmpty()); db.local(area)!!.file("walk/$area.json"); hits.clear()
        over["ix/$area.json"] = gen("s1"); over[rp0.last()] = plik(rp0.last()) + " ".toByteArray(); spis(); ok("spis: tylko zmienione pliki", db.sync(area) == Baza.Wynik.NOWE && hits.map { it.drop(4) }.toSet() == setOf("ix/$area.json", rp0.last()) && db.local(area)!!.index(area).generated == "s1" && db.local(area)!!.has("walk/$area.json") && db.pelny(area)); hits.clear()
        over[mapa] = plik(mapa) + " ".toByteArray(); spis(); ok("spis: sama mapa zmieniona", db.sync(area) == Baza.Wynik.NOWE && hits == listOf("200 $mapa")); hits.clear()
        over["ix/$area.json"] = gen("s2"); ok("dane zmienione bez spisu – strona jeszcze wdraża, zostają poprzednie", db.sync(area) == Baza.Wynik.TE_SAME && db.local(area)!!.index(area).generated == "s1")
        over["ix/$area.json"] = gen("s3"); spis(); over["ix/$area.json"] = gen("s4"); hits.clear(); ok("spis nie pasuje do pliku – trzecia próba przyjmuje plik", db.sync(area) == Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "s4" && hits.size == 3)
        over["ix/$area.json"] = gen("s5"); spis(); var raz = false; hook = { if (it.startsWith("ix/") && !raz) { raz = true; over["ix/$area.json"] = gen("s6"); spis() } }; ok("budowanie wgrane w trakcie", db.sync(area) == Baza.Wynik.NOWE && db.local(area)!!.index(area).generated == "s6"); hook = null
        down = true; ok("spis: bez sieci", db.sync(area) == Baza.Wynik.BRAK_SIECI && db.pelny(area))
        // trasy piesze bez internetu: sieć dróg jest w telefonie razem z rozkładami
        val zl = db.local(area)!!; val pst = zl.index(area).stops.values.filter { it.lat != 0.0 && !it.rail }.let { l -> List(12) { i -> l[i * (l.size - 1) / 11] } }; val pie = Pieszo(zl, area); hits.clear()
        val tras = pst.count { st -> val p0 = Roads.proj(st.lat, st.lon); val q0 = Roads.proj(st.lat + .003, st.lon + .003); pie.siec(listOf(p0, q0), 5.0) != null }; ok("trasy piesze bez internetu ($tras z ${pst.size} miejsc)", tras == pst.size && hits.isEmpty()); down = false
        val wd = File(zl.dir, "walk"); val ile = wd.list()!!.size; val pietro = wd.listFiles()!!.filter { it.name != "$area.json" }.maxByOrNull { it.length() }!!; pietro.delete(); ok("brakująca część tras dopobrana ($ile plików)", db.sync(area) == Baza.Wynik.TE_SAME && hits == listOf("200 walk/${pietro.name}"))
        val cz = Baza(File(tmp, "f"), base); cz.first(area)!!.let { it.line(it.index(area).routes.first()) }; hits.clear(); ok("miasto niezapisywane – bez pobierania reszty", cz.sync(area, false) == Baza.Wynik.TE_SAME && hits.isEmpty() && !cz.pelny(area) && !cz.local(area)!!.has("walk/$area.json")); over["ix/$area.json"] = gen("s7"); spis(); ok("miasto niezapisywane – nowszy spis linii", cz.sync(area, false) == Baza.Wynik.NOWE && hits == listOf("200 ix/$area.json") && cz.local(area)!!.index(area).generated == "s7")
        File(tmp, "e/$area").walkTopDown().filter { it.name.endsWith(".h") }.toList().forEach { it.delete() }; hits.clear(); val e2 = Baza(File(tmp, "e"), base); ok("dane z wersji 1.0 (bez odcisków) – tylko zmienione", e2.sync(area) == Baza.Wynik.NOWE && hits == listOf("200 ix/$area.json"))
        println("niezaliczone: $bad"); srv.stop(0); (srv.executor as java.util.concurrent.ExecutorService).shutdownNow(); tmp.deleteRecursively(); System.exit(if (bad > 0) 1 else 0)
    }
