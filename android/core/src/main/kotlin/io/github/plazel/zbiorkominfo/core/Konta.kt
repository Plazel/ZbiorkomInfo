package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.security.SecureRandom

/** Konta – te same, co na stronie (proxy/worker.js): logowanie, dane konta i ustawienia wspólne dla wszystkich urządzeń. */
class SerwerKont(val base: String) {
    /** st 0 – brak połączenia */
    class Odp(val st: Int, val j: JsonElement?) { val ok get() = st in 200..299; val o: JsonObject? get() = j?.takeIf { it.isJsonObject }?.asJsonObject; val blad: String get() = o?.s("error") ?: "" }

    fun pytaj(metoda: String, p: String, ses: String?, tresc: JsonElement? = null): Odp { var c: HttpURLConnection? = null
        return try { c = Http.open(base + p, 15000); c.requestMethod = metoda; c.useCaches = false; if (ses != null) c.setRequestProperty("Authorization", "Bearer $ses")
            if (tresc != null || metoda == "POST") { val b = (tresc?.toString() ?: "").toByteArray(); c.doOutput = true; if (tresc != null) c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(b) } }
            val st = c.responseCode; val s = if (st in 200..299) c.inputStream else c.errorStream; Odp(st, s?.use { Http.all(it, 4 shl 20) }?.json())
        } catch (e: IOException) { Odp(0, null) } finally { c?.disconnect() } }

    fun zaloguj(login: String, haslo: String) = pytaj("POST", "konto/login", null, JsonObject().apply { addProperty("login", login.trim()); addProperty("password", haslo) })
    /** kod dostępu zamieniany na sesję – w telefonie nigdy nie zostaje sam kod ani hasło */
    fun zalogujKodem(kod: String) = kod.trim().let { if (KOD.matches(it)) pytaj("POST", "konto/login", it) else Odp(401, null) }
    fun wyloguj(ses: String) = pytaj("POST", "konto/logout", ses)
    fun konto(ses: String) = pytaj("GET", "konto", ses)
    fun dane(ses: String) = pytaj("GET", "konto/dane", ses)
    fun zapisz(ses: String, d: JsonObject) = pytaj("PUT", "konto/dane", ses, d)
    fun haslo(ses: String, stare: String?, nowe: String) = pytaj("POST", "konto/haslo", ses, JsonObject().apply { if (stare != null) addProperty("old", stare); addProperty("new", nowe) })
    fun komunikaty(ses: String) = pytaj("GET", "konto/komunikaty", ses)
    /** odczytany (c = false) albo potwierdzony (c = true) */
    fun odczytany(ses: String, id: String, c: Boolean) = pytaj("POST", "konto/komunikaty/$id", ses, JsonObject().apply { addProperty("c", c) })
    /** mKomputer: kurs, przerwa, wylogowanie ([Meldunek]) */
    fun status(ses: String, d: JsonObject) = pytaj("POST", "konto/status", ses, d)
    fun konfig() = pytaj("GET", "konto/konfig", null)
    private companion object { val KOD = Regex("[A-Za-z0-9_\\-+/=]{8,200}") }
}

enum class Rola(val kod: String, val nazwa: String) { GOSC("guest", "Gość"), UZYTKOWNIK("user", "Użytkownik"), KIEROWCA("driver", "Kierowca"), ADMIN("admin", "Administrator");
    companion object { fun z(k: String?) = entries.firstOrNull { it.kod == k } } }

class Konto(val o: JsonObject) {
    val id = o.s("id") ?: ""; val nazwa = o.s("name") ?: ""; val rola = Rola.z(o.s("role")) ?: Rola.UZYTKOWNIK; val zawieszone = o["susp"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true
    /** hasło jednorazowe: przed dalszą pracą trzeba ustawić własne */
    val tymczasowe = o["pwTmp"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true; val naHaslo = o.s("auth") == "pw"
    val nadane: Set<String> = o.arr("grant").mapNotNull { x -> x.takeIf { it.isJsonPrimitive }?.asString }.toSet()
    val mk: JsonObject? = o["mk"]?.takeIf { it.isJsonObject }?.asJsonObject
    val role: List<Rola> get() = if (rola == Rola.ADMIN) Rola.entries else listOf(rola)
}

/** Sekcje i opcje wyłączone przez administratora dla grup kont (COMP na stronie). */
class Komponenty(private val cfg: JsonObject?) {
    fun wylaczone(k: String, konto: Konto?, rola: Rola): Boolean { val r = if (konto == null) Rola.GOSC else rola; if (r == Rola.ADMIN || konto != null && k in konto.nadane) return false
        val l = (konto?.mk?.get("comp")?.takeIf { it.isJsonObject }?.asJsonObject ?: cfg)?.arr(r.kod)?.any { it.isJsonPrimitive && it.asString == k } == true
        return (DOMYSLNE[k]?.contains(r) ?: !k.startsWith("a.")) == l }
    private companion object { val DOMYSLNE = mapOf("mk" to setOf(Rola.KIEROWCA), "gd.test" to emptySet(), "a.tm" to emptySet()) }
}

/** Zasady haseł (pwPol na stronie i w workerze – zmieniać we wszystkich trzech miejscach). */
class ZasadyHasla(o: JsonObject?) {
    private fun b(o: JsonObject?, k: String) = o?.get(k)?.takeIf { it.isJsonPrimitive }?.asBoolean
    val sa = b(o, "on") != false; val min = o?.d("min")?.let { Math.round(it).toInt() }?.takeIf { it in 4..64 } ?: 8; private val mix = b(o, "mix") == true; private val cyfry = b(o, "dig") == true; private val znaki = b(o, "spec") == true
    /** wymagania: opis i sprawdzenie */
    val lista: List<Pair<String, (String) -> Boolean>> get() = if (!sa) emptyList() else buildList { add("Minimalna liczba znaków: $min" to { t: String -> t.length >= min }); if (mix) add("Wielkie i małe litery" to { t: String -> t.any(Char::isUpperCase) && t.any(Char::isLowerCase) }); if (cyfry) add("Cyfry" to { t: String -> t.any { it in '0'..'9' } }); if (znaki) add("Znaki specjalne" to { t: String -> t.any { !it.isLetterOrDigit() && !it.isWhitespace() } }) }
    fun dobre(t: String) = t.isNotEmpty() && lista.all { it.second(t) }
    /** co najmniej 12 znaków, bez znaków łatwych do pomylenia (0/O, 1/l/I) */
    fun nowe(r: SecureRandom = SecureRandom()): String { val s = listOf("ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnpqrstuvwxyz", "23456789") + if (sa && znaki) listOf("!@#$%&*?+-=") else emptyList(); val w = s.joinToString(""); val o = s.map { it[r.nextInt(it.length)] }.toMutableList(); while (o.size < maxOf(12, if (sa) min else 0)) o.add(w[r.nextInt(w.length)]); o.shuffle(r); return String(o.toCharArray()) }
}

/** Ulubiony rozkład: linia, kierunek i wiersz przystanku (jak na stronie); nazwa pilnuje, żeby po zmianie trasy nie wskazał sąsiedniego przystanku. */
data class Ulubiony(val id: String, val di: Int, val si: Int, val n: String = "")
data class UlubionyP(val n: String, val poles: List<String> = emptyList(), val town: String? = null)

/** Dane konta (jeden dokument JSON, wspólny ze stroną). Nieznane pola zostają nietknięte. */
object DaneKonta {
    private fun JsonObject.obj(k: String): JsonObject = get(k)?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject().also { add(k, it) }
    private fun JsonObject.lista(k: String): JsonArray = get(k)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray().also { add(k, it) }
    private fun miasto(d: JsonObject, m: String): JsonObject? = d["hub"]?.takeIf { it.isJsonObject }?.asJsonObject?.get(m)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun doZapisu(d: JsonObject, m: String): JsonObject = d.obj("hub").obj(m).also { it.lista("stops"); it.lista("mini") }
    private fun mini(o: JsonObject) = Ulubiony(o.s("id") ?: "", o.d("di")?.toInt() ?: 0, o.d("si")?.toInt() ?: 0, o.s("n") ?: "")
    private fun stop(o: JsonObject) = UlubionyP(o.s("n") ?: "", o.arr("poles").filter { it.isJsonPrimitive }.map { it.asString }, o.s("c")?.ifEmpty { null })

    fun rozklady(d: JsonObject, m: String): List<Ulubiony> = miasto(d, m)?.arr("mini")?.filter { it.isJsonObject }?.map { mini(it.asJsonObject) }?.filter { it.id.isNotEmpty() }.orEmpty()
    fun przystanki(d: JsonObject, m: String): List<UlubionyP> = miasto(d, m)?.arr("stops")?.filter { it.isJsonObject }?.map { stop(it.asJsonObject) }?.filter { it.n.isNotEmpty() }.orEmpty()
    fun rozklad(d: JsonObject, m: String, u: Ulubiony, jest: Boolean) { val l = doZapisu(d, m).lista("mini"); val i = l.indexOfFirst { it.isJsonObject && mini(it.asJsonObject).let { x -> x.id == u.id && x.di == u.di && x.si == u.si } }
        if (!jest) { if (i >= 0) l.remove(i) } else if (i < 0) l.add(JsonObject().apply { addProperty("id", u.id); addProperty("di", u.di); addProperty("si", u.si); if (u.n.isNotEmpty()) addProperty("n", u.n) }) }
    fun przystanek(d: JsonObject, m: String, u: UlubionyP, jest: Boolean) { val l = doZapisu(d, m).lista("stops"); val i = l.indexOfFirst { it.isJsonObject && stop(it.asJsonObject).let { x -> x.n == u.n && (x.town ?: u.town) == u.town } }
        if (!jest) { if (i >= 0) l.remove(i) } else if (i < 0) l.add(JsonObject().apply { addProperty("n", u.n); add("poles", JsonArray().apply { u.poles.forEach { add(it) } }); addProperty("id", (1..6).map { ZN.random() }.joinToString("")); if (u.town != null) addProperty("c", u.town) }) }
    private const val ZN = "abcdefghijklmnopqrstuvwxyz0123456789"

    /** zapisane tablice kierunkowe: identyfikator i tablica, w kolejności z konta */
    fun tablice(d: JsonObject): List<Pair<String, Tablica>> = d.arr("dboards").filter { it.isJsonObject }.mapNotNull { x -> x.asJsonObject.let { o -> o.s("id")?.let { it to Tablica.z(o) } } }
    fun nowaTablica(): String = "b" + System.currentTimeMillis().toString(36) + (1..3).map { ZN.random() }.joinToString("")
    private fun nrTablicy(l: JsonArray, id: String) = l.indexOfFirst { it.isJsonObject && it.asJsonObject.s("id") == id }
    /** zapis tablicy: istniejąca w swoim miejscu (pola, których aplikacja nie zna, zostają), nowa na początku */
    private fun tablica(d: JsonObject, o: JsonObject) { val l = d.lista("dboards"); val i = nrTablicy(l, o.s("id")!!); if (i >= 0) l[i].asJsonObject.let { x -> o.entrySet().forEach { x.add(it.key, it.value) } } else { val n = JsonArray(); n.add(o.deepCopy()); n.addAll(l); d.add("dboards", n) } }
    private fun usunTablice(d: JsonObject, id: String) { val l = d.lista("dboards"); val i = nrTablicy(l, id); if (i >= 0) l.remove(i) }
    /** nowa kolejność podanych tablic: zajmują te same miejsca listy, pozostałe się nie ruszają */
    private fun kolejnosc(d: JsonObject, ids: List<String>) { val l = d.lista("dboards"); val m = ids.map { nrTablicy(l, it) }.filter { it >= 0 }.sorted(); val o = ids.filter { nrTablicy(l, it) >= 0 }.map { l[nrTablicy(l, it)] }; m.forEachIndexed { i, k -> l.set(k, o[i]) } }
    fun zmianaTablicy(id: String, t: Tablica) = JsonObject().apply { addProperty("z", "t"); add("b", t.zapis(id, System.currentTimeMillis())) }
    fun zmianaBezTablicy(id: String) = JsonObject().apply { addProperty("z", "tx"); addProperty("id", id) }
    fun zmianaKolejnosci(ids: List<String>) = JsonObject().apply { addProperty("z", "to"); add("ids", JsonArray().apply { ids.forEach { add(it) } }) }

    /** własne łączenia linii (ztm.custom): {c: miasto, l: linie}, a w najstarszych zapisach sama lista linii (Trójmiasto) */
    fun laczenia(l: JsonArray?): List<Laczenia.Wlasne> = l.orEmpty().mapNotNull { x -> fun nr(a: JsonArray?) = a.orEmpty().filter { it.isJsonPrimitive }.map { it.asString }
        if (x.isJsonArray) Laczenia.Wlasne("tri", nr(x.asJsonArray)) else x.takeIf { it.isJsonObject }?.asJsonObject?.let { o -> Laczenia.Wlasne(o.s("c") ?: return@let null, nr(o["l"]?.takeIf { it.isJsonArray }?.asJsonArray), o.d("u") == 1.0) } }
    private fun JsonArray?.orEmpty(): Iterable<JsonElement> = this ?: emptyList()
    private fun laczenie(d: JsonObject, rola: String?, w: Laczenia.Wlasne, jest: Boolean) { val l = (if (rola != null) d.obj("stM").obj(rola) else d.obj("st")).lista("ztm.custom"); val i = (0 until l.size()).filter { k -> laczenia(JsonArray().apply { add(l[k]) }).firstOrNull()?.let { it.c == w.c && it.l.sorted() == w.l.sorted() } == true }
        if (!jest) i.reversed().forEach { l.remove(it) } else if (i.isEmpty() || w.u && laczenia(l).none { it == w }) l.add(JsonObject().apply { addProperty("c", w.c); add("l", JsonArray().apply { w.l.forEach { add(it) } }); if (w.u) addProperty("u", 1) }) }
    fun zmiana(k: Konto?, r: Rola, w: Laczenia.Wlasne, jest: Boolean) = JsonObject().apply { addProperty("z", "c"); if (k != null && k.role.size > 1) addProperty("rola", r.kod); addProperty("m", w.c); add("l", JsonArray().apply { w.l.forEach { add(it) } }); if (w.u) addProperty("u", 1); addProperty("on", jest) }

    // ustawienia: klucze strony (ztm.…); konto z kilkoma rolami ma je osobno dla każdej roli
    private fun wspolne(k: String) = k == "ztm.lang"
    fun ustawienia(d: JsonObject, k: Konto, r: Rola): JsonObject? { val st = d["st"]?.takeIf { it.isJsonObject }?.asJsonObject; if (k.role.size < 2) return st; val m = d["stM"]?.takeIf { it.isJsonObject }?.asJsonObject ?: return st
        return JsonObject().apply { st?.get("ztm.lang")?.let { add("ztm.lang", it) }; m[r.kod]?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()?.forEach { add(it.key, it.value) } } }
    /** rola – tylko dla konta z kilkoma rolami */
    private fun ustaw(d: JsonObject, rola: String?, klucz: String, v: JsonElement) { (if (rola != null) d.obj("stM").obj(rola) else d.obj("st")).add(klucz, v) }

    // zmiana jako mały zapis JSON: przetrwa zamknięcie aplikacji, a powtórzona drugi raz niczego nie psuje
    fun zmiana(m: String, u: Ulubiony, jest: Boolean) = JsonObject().apply { addProperty("z", "r"); addProperty("m", m); addProperty("id", u.id); addProperty("di", u.di); addProperty("si", u.si); addProperty("n", u.n); addProperty("on", jest) }
    fun zmiana(m: String, u: UlubionyP, jest: Boolean) = JsonObject().apply { addProperty("z", "p"); addProperty("m", m); addProperty("n", u.n); if (u.town != null) addProperty("c", u.town); addProperty("on", jest) }
    fun zmiana(k: Konto, r: Rola, klucz: String, v: Any) = JsonObject().apply { addProperty("z", "u"); if (k.role.size > 1 && !wspolne(klucz)) addProperty("rola", r.kod); addProperty("k", klucz); add("v", when (v) { is JsonElement -> v; is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) }) }
    fun zastosuj(d: JsonObject, z: JsonObject) { val on = z["on"]?.asBoolean == true; when (z.s("z")) { "r" -> rozklad(d, z.s("m")!!, mini(z), on); "p" -> przystanek(d, z.s("m")!!, stop(z), on); "u" -> ustaw(d, z.s("rola"), z.s("k")!!, z["v"]); "t" -> tablica(d, z["b"].asJsonObject); "tx" -> usunTablice(d, z.s("id")!!); "to" -> kolejnosc(d, z.arr("ids").map { it.asString }); "c" -> laczenie(d, z.s("rola"), Laczenia.Wlasne(z.s("m")!!, z.arr("l").map { it.asString }, z.d("u") == 1.0), on) } }
    fun JsonObject.tak(k: String): Boolean? = get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
    fun JsonObject.tekst(k: String): String? = s(k)
    fun JsonObject.obiekt(k: String): JsonObject? = get(k)?.takeIf { it.isJsonObject }?.asJsonObject
}

/** Komunikat od administratora dla konta. */
class KomunikatKonta(o: JsonObject) { val id = o.s("id") ?: ""; val t = isoMs(o.s("t")) ?: 0L; val text = o.s("text") ?: ""; val od = o.s("from") ?: ""; val potwierdzic = o["ack"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true; val odczytany = o.s("r") != null; val potwierdzony = o.s("c") != null }

/** Zmiany danych konta: robione od razu na kopii w telefonie i powtarzane na najnowszych danych z serwera tuż przed zapisem – zapis nie cofa tego, co w tym czasie zmieniono na stronie. */
class KontoDane(private val srv: SerwerKont, private val ses: String, start: JsonObject?, czekaja: List<JsonObject> = emptyList()) {
    @Volatile var d: JsonObject = start ?: JsonObject(); private set
    /** danych nie udało się pobrać: nic nie jest zapisywane, bo pusty zapis skasowałby wszystko na serwerze */
    @Volatile var gotowe = start != null; private set
    private val czeka = ArrayList(czekaja)
    val doZapisu: List<JsonObject> @Synchronized get() = czeka.toList()

    @Synchronized fun zmien(vararg z: JsonObject) { val n = d.deepCopy(); z.forEach { DaneKonta.zastosuj(n, it); czeka.add(it) }; d = n }
    /** pobranie najnowszych danych; true – zmieniły się */
    fun odswiez(): Boolean { val r = srv.dane(ses); val o = r.o?.takeIf { r.ok } ?: return false; synchronized(this) { if (gotowe && (o.d("t") ?: 0.0) < (d.d("t") ?: 0.0)) return false; val n = o.deepCopy(); czeka.forEach { DaneKonta.zastosuj(n, it) }; val inne = !gotowe || n != d; d = n; gotowe = true; return inne } }
    /** zapis oczekujących zmian; false – nie udało się (zostają do następnej próby) */
    fun zapisz(): Boolean { val moje = doZapisu; if (moje.isEmpty()) return true; val r = srv.dane(ses); val o = r.o?.takeIf { r.ok } ?: return false; val baza = synchronized(this) { if (gotowe && (o.d("t") ?: 0.0) < (d.d("t") ?: 0.0)) d else o }.deepCopy()
        moje.forEach { DaneKonta.zastosuj(baza, it) }; baza.addProperty("t", System.currentTimeMillis()); if (!srv.zapisz(ses, baza).ok) return false
        synchronized(this) { repeat(moje.size) { czeka.removeAt(0) }; val n = baza.deepCopy(); czeka.forEach { DaneKonta.zastosuj(n, it) }; d = n; gotowe = true }; return true }
}
