package io.github.plazel.zbiorkominfo.core

/** Odczyt protobuf (GTFS-Realtime) – tylko pola potrzebne aplikacji. */
internal class Pb(val b: ByteArray, var i: Int, val end: Int) {
    constructor(b: ByteArray) : this(b, 0, b.size)
    var f = 0; var w = 0; var v = 0L; var a = 0; var c = 0
    private fun varint(): Long { var r = 0L; var s = 0; while (i < end) { val x = b[i++].toInt(); if (s < 64) r = r or ((x and 127).toLong() shl s); s += 7; if (x and 128 == 0) break }; return r }
    fun next(): Boolean {
        if (i >= end) return false
        val k = varint(); f = (k ushr 3).toInt(); w = (k and 7).toInt(); a = i
        when (w) {
            0 -> v = varint()
            1 -> { i += 8; c = i }
            2 -> { val n = varint().toInt(); a = i; if (n < 0 || n > end - i) { i = end; return false }; i += n; c = i }
            5 -> { i += 4; c = i }
            else -> { i = end; return false }
        }
        return i <= end
    }
    fun sub() = Pb(b, a, c)
    fun str() = String(b, a, c - a, Charsets.UTF_8)
    fun float(): Float { var r = 0; for (q in 3 downTo 0) r = (r shl 8) or (b[a + q].toInt() and 255); return Float.fromBits(r) }
}

class StuUpd(val seq: Int?, val sid: String?, val delay: Int?, val time: Long?)
class TripUpd(val tid: String, val rid: String, val start: String, val date: String, val delay: Int?, val upd: List<StuUpd>)
class VehPos(val vid: String, val label: String, val tid: String, val lat: Double?, val lon: Double?, val brg: Double?, val seq: Int?, val stopped: Boolean, val ts: Long?)
class RtAlert(val title: String, val text: String, val url: String, val from: Long?, val to: Long?, val routes: List<String>, val trips: List<String>, val stops: List<String>)

object GtfsRt {
    fun trips(buf: ByteArray): List<TripUpd> {
        val out = ArrayList<TripUpd>(); val m = Pb(buf)
        while (m.next()) { if (m.f != 2 || m.w != 2) continue; val e = m.sub()
            while (e.next()) if (e.f == 3 && e.w == 2) { val t = e.sub(); var tid = ""; var rid = ""; var st = ""; var sd = ""; var dl: Int? = null; val up = ArrayList<StuUpd>()
                while (t.next()) when {
                    t.f == 1 && t.w == 2 -> { val d = t.sub(); while (d.next()) if (d.w == 2) when (d.f) { 1 -> tid = d.str(); 2 -> st = d.str(); 3 -> sd = d.str(); 5 -> rid = d.str() } }
                    t.f == 2 && t.w == 2 -> { val u = t.sub(); var seq: Int? = null; var sid: String? = null; var d: Int? = null; var tm: Long? = null
                        while (u.next()) when { u.f == 1 && u.w == 0 -> seq = u.v.toInt(); u.f == 4 && u.w == 2 -> sid = u.str()
                            (u.f == 2 || u.f == 3) && u.w == 2 -> { val dep = u.f == 3; val q = u.sub(); while (q.next()) if (q.w == 0) { if (q.f == 1 && (dep || d == null)) d = q.v.toInt(); if (q.f == 2 && q.v != 0L && (dep || tm == null)) tm = q.v } } }
                        up.add(StuUpd(seq, sid, d, tm)) }
                    t.f == 5 && t.w == 0 -> dl = t.v.toInt()
                }
                out.add(TripUpd(tid, rid, st, sd, dl, up)) }
        }
        return out
    }
    fun vehicles(buf: ByteArray): List<VehPos> {
        val out = ArrayList<VehPos>(); val m = Pb(buf)
        while (m.next()) { if (m.f != 2 || m.w != 2) continue; val e = m.sub(); var eid = ""; var vp: Pb? = null
            while (e.next()) if (e.w == 2) { if (e.f == 1) eid = e.str() else if (e.f == 4) vp = e.sub() }
            val v = vp ?: continue; var tid = ""; var vid = ""; var lab = ""; var la: Double? = null; var lo: Double? = null; var br: Double? = null; var seq: Int? = null; var st = 2; var ts: Long? = null
            while (v.next()) when {
                v.f == 1 && v.w == 2 -> { val q = v.sub(); while (q.next()) if (q.f == 1 && q.w == 2) tid = q.str() }
                v.f == 2 && v.w == 2 -> { val q = v.sub(); while (q.next()) if (q.w == 5) when (q.f) { 1 -> la = q.float().toDouble(); 2 -> lo = q.float().toDouble(); 3 -> br = q.float().toDouble() } }
                v.f == 3 && v.w == 0 -> seq = v.v.toInt(); v.f == 4 && v.w == 0 -> st = v.v.toInt(); v.f == 5 && v.w == 0 -> ts = v.v
                v.f == 8 && v.w == 2 -> { val q = v.sub(); while (q.next()) if (q.w == 2) { if (q.f == 1) vid = q.str() else if (q.f == 2) lab = q.str() } }
            }
            if (vid.isEmpty()) vid = eid.ifEmpty { if (lab.isNotEmpty()) "L$lab|$tid" else tid }
            out.add(VehPos(vid, lab, tid, la, lo, br, seq, st == 1, ts))
        }
        return out
    }
    private fun text(p: Pb): String { var t = ""; var pl = ""; while (p.next()) if (p.f == 1 && p.w == 2) { val q = p.sub(); var x = ""; var l = ""; while (q.next()) if (q.w == 2) { if (q.f == 1) x = q.str() else if (q.f == 2) l = q.str() }; if (t.isEmpty() || l == "pl") { if (l == "pl") pl = x; t = x } }; return pl.ifEmpty { t } }
    private val STRIKE = Regex("~~[\\s\\S]*?~~"); private val MD = Regex("\\*\\*|__|(^|\\s)_(?=\\S)|(?<=\\S)_(?=\\s|$)"); private val NL = Regex("\n{3,}"); private val GEN = Regex("^Ogólny tekst|^Komunikat$", RegexOption.IGNORE_CASE)
    fun plain(t: String) = t.replace(STRIKE, "").replace(MD) { it.groupValues[1] }.replace(NL, "\n\n").trim()
    fun alerts(buf: ByteArray, now: Long): List<RtAlert> {
        val out = ArrayList<RtAlert>(); val m = Pb(buf); val s = now / 1000
        while (m.next()) { if (m.f != 2 || m.w != 2) continue; val e = m.sub()
            while (e.next()) if (e.f == 5 && e.w == 2) { val a = e.sub(); val per = ArrayList<LongArray>(); val ro = LinkedHashSet<String>(); val tr = ArrayList<String>(); val st = ArrayList<String>(); var ti = ""; var tx = ""; var url = ""
                while (a.next()) if (a.w == 2) when (a.f) {
                    1 -> { val p = longArrayOf(0, 0); val q = a.sub(); while (q.next()) if (q.w == 0 && q.f in 1..2) p[q.f - 1] = q.v; per.add(p) }
                    5 -> { val q = a.sub(); while (q.next()) if (q.w == 2) when (q.f) { 2 -> ro.add(q.str().uppercase()); 5 -> st.add(q.str()); 4 -> { val z = q.sub(); while (z.next()) if (z.f == 1 && z.w == 2) tr.add(z.str()) } } }
                    8 -> url = text(a.sub()); 10 -> ti = text(a.sub()); 11 -> tx = plain(text(a.sub()))
                }
                fun on(p: LongArray) = (p[0] == 0L || p[0] <= s) && (p[1] == 0L || p[1] >= s)
                if (per.isNotEmpty() && per.none(::on)) continue
                if (ti.isEmpty() || GEN.containsMatchIn(ti)) { val t = tx.substringBefore('\n'); ti = if (t.length > 140) t.take(137) + "…" else t; if (ti == tx) tx = "" }
                if (ti.isEmpty()) continue
                val p = per.firstOrNull(::on) ?: per.firstOrNull()
                out.add(RtAlert(ti, tx, url, p?.get(0)?.takeIf { it > 0 }?.times(1000), p?.get(1)?.takeIf { it > 0 }?.times(1000), ro.toList(), tr, st)) }
        }
        return out
    }
}
