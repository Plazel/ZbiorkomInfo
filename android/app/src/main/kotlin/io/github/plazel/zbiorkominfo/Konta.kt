package io.github.plazel.zbiorkominfo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import io.github.plazel.zbiorkominfo.core.DaneKonta.obiekt
import io.github.plazel.zbiorkominfo.core.DaneKonta.tak
import io.github.plazel.zbiorkominfo.core.DaneKonta.tekst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Sesja konta zaszyfrowana kluczem, który nie wychodzi z telefonu (Android Keystore). */
interface Sejf { fun zamknij(t: String): String?; fun otworz(t: String): String? }
private object SejfTelefonu : Sejf { private const val N = "zi-konto"
    private fun klucz(): SecretKey { val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }; (ks.getKey(N, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder(N, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()) }.generateKey() }
    override fun zamknij(t: String): String? = runCatching { val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, klucz()); val b = c.doFinal(t.toByteArray()); Base64.encodeToString(c.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(b, Base64.NO_WRAP) }.getOrNull()
    override fun otworz(t: String): String? = runCatching { val (iv, b) = t.split('.').map { Base64.decode(it, Base64.NO_WRAP) }; val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, klucz(), GCMParameterSpec(128, iv)); String(c.doFinal(b)) }.getOrNull() }

/** Konto w aplikacji: logowanie, rola, ustawienia i ulubione wspólne ze stroną. Bez połączenia działa na ostatnio pobranych danych. */
class Konta(private val s: Stan, val srv: SerwerKont = SerwerKont(BuildConfig.KONTA.ifEmpty { Feeds.PROXY }), private val sejf: Sejf = SejfTelefonu) {
    /** osobny plik, poza kopią zapasową telefonu (res/xml/kopia*.xml) */
    private val p = s.app.getSharedPreferences("konto", Context.MODE_PRIVATE)
    var konto by mutableStateOf<Konto?>(null); private set
    var rola by mutableStateOf(Rola.UZYTKOWNIK); private set
    var dane by mutableStateOf<JsonObject?>(null); private set
    var komponenty by mutableStateOf(Komponenty(p.getString("comp", null)?.let(::json))); private set
    var wiadomosci by mutableStateOf<List<KomunikatKonta>>(emptyList()); private set
    val nowe: Int get() = wiadomosci.count { !it.odczytany || it.potwierdzic && !it.potwierdzony }
    var trwa by mutableStateOf(false); private set
    var blad by mutableStateOf<String?>(null)
    /** otwarte okno logowania */ var okno by mutableStateOf(false)
    private var ses: String? = null; private var kd: KontoDane? = null; private var zapis: Job? = null; private var ost = 0L
    /** ustawienia przychodzą z konta – nie odsyłać ich z powrotem */ private var zKonta = false

    private fun json(t: String): JsonObject? = runCatching { JsonParser.parseString(t).asJsonObject }.getOrNull()
    /** kolor strony zależny od roli */
    val akcent: Color? get() = if (konto == null) null else when (rola) { Rola.ADMIN -> Color(0xFF1565C0); Rola.KIEROWCA -> Color(0xFF2E7D32); else -> null }
    fun wylaczone(k: String) = komponenty.wylaczone(k, konto, rola)

    init { ses = p.getString("sesja", null)?.let(sejf::otworz); val k = p.getString("konto", null)?.let(::json)
        if (ses != null && k != null) { zaczep(Konto(k), KontoDane(srv, ses!!, p.getString("dane", null)?.let(::json), p.getString("czeka", null)?.let { t -> runCatching { JsonParser.parseString(t).asJsonArray.map { it.asJsonObject } }.getOrNull() }.orEmpty())) } }

    private fun zaczep(k: Konto, d: KontoDane) { konto = k; kd = d; dane = d.d; rola = Rola.z(p.getString("rola_${k.id}", null))?.takeIf { it in k.role } ?: k.rola }
    private fun zapamietaj() { val d = kd ?: return; dane = d.d; p.edit().putString("dane", if (d.gotowe) d.d.toString() else null).putString("czeka", d.doZapisu.toString()).apply() }

    private suspend fun <V> io(f: () -> V): V = withContext(Dispatchers.IO) { f() }

    /** logowanie loginem i hasłem albo (login = null) kodem dostępu; true – zalogowano */
    suspend fun zaloguj(login: String?, haslo: String): Boolean { if (trwa) return false; trwa = true; blad = null
        try { val r = io { if (login != null) srv.zaloguj(login, haslo) else srv.zalogujKodem(haslo) }; val t = r.o?.get("session")?.asString
            if (t == null) { blad = when (r.st) { 401 -> if (login != null) "Nieprawidłowy login lub hasło." else "Nieprawidłowy kod."; 429 -> "Zbyt wiele nieudanych prób. Spróbuj ponownie za 15 minut."; else -> SIEC }; return false }
            val (q, d) = io { srv.konto(t) to srv.dane(t) }; val k = q.o?.takeIf { q.ok }?.let { Konto(it) } ?: run { blad = SIEC; return false }
            if (k.zawieszone) { io { srv.wyloguj(t) }; blad = ZAWIESZONE; return false }
            ses = t; p.edit().putString("sesja", sejf.zamknij(t)).putString("konto", k.o.toString()).apply(); zaczep(k, KontoDane(srv, t, d.o?.takeIf { d.ok })); przeniesUlubione(k); zapamietaj(); ustawieniaZKonta(); przeniesLaczenia(k); okno = false; ost = System.currentTimeMillis(); zapiszWkrotce(0); poczta(); s.sekcjeZmienione(); if (s.kierowca) s.nav.odNowa(); return true
        } finally { trwa = false } }

    fun wyloguj(powod: String? = null) { val t = ses; val mk = s.komputer.b != null; s.komputer.koniec(false); if (t != null && powod == null) s.zakres.launch { io { if (mk) srv.status(t, Meldunek.koniec()); srv.wyloguj(t) } }; zapis?.cancel(); ses = null; kd = null; konto = null; dane = null; wiadomosci = emptyList(); rola = Rola.UZYTKOWNIK; blad = powod; okno = powod != null; s.sekcjeZmienione()
        p.edit().remove("sesja").remove("konto").remove("dane").remove("czeka").apply() }

    /** ulubione dodane w telefonie przed zalogowaniem trafiają na konto (raz – usunięte potem na koncie nie wracają) */
    private fun przeniesUlubione(k: Konto) { val d = kd ?: return; if (!d.gotowe) return; val byly = p.getStringSet("przeniesione_${k.id}", emptySet())!!; val nowe = byly.toMutableSet(); val z = ArrayList<JsonObject>(); val l = s.lokalne; val hub = l["hub"]?.takeIf { it.isJsonObject }?.asJsonObject ?: return
        hub.keySet().forEach { m -> DaneKonta.rozklady(l, m).forEach { if (nowe.add("r|$m|${it.id}|${it.di}|${it.si}")) z.add(DaneKonta.zmiana(m, it, true)) }; DaneKonta.przystanki(l, m).forEach { if (nowe.add("p|$m|${it.n}|${it.town}")) z.add(DaneKonta.zmiana(m, it, true)) } }
        if (z.isNotEmpty()) { d.zmien(*z.toTypedArray()); p.edit().putStringSet("przeniesione_${k.id}", nowe).apply() } }

    /** własne łączenia linii dodane przed zalogowaniem – tak samo jak ulubione */
    private fun przeniesLaczenia(k: Konto) { val d = kd?.takeIf { it.gotowe } ?: return; val byly = p.getStringSet("przeniesione_${k.id}", emptySet())!!; val nowe = byly.toMutableSet(); val z = DaneKonta.laczenia(s.lokalne["st"]?.takeIf { it.isJsonObject }?.asJsonObject?.get("ztm.custom")?.takeIf { it.isJsonArray }?.asJsonArray).filter { nowe.add("c|${it.c}|${it.l.sorted().joinToString("+")}") }.map { DaneKonta.zmiana(k, rola, it, true) }
        if (z.isNotEmpty()) { d.zmien(*z.toTypedArray()); zapamietaj(); p.edit().putStringSet("przeniesione_${k.id}", nowe).apply() } }

    fun zmien(vararg z: JsonObject) { val d = kd ?: return; d.zmien(*z); zapamietaj(); zapiszWkrotce() }
    private fun zapiszWkrotce(ms: Long = 800) { val d = kd ?: return; zapis?.cancel(); zapis = s.zakres.launch { delay(ms); if (io { d.zapisz() } && kd === d) zapamietaj() } }

    /** ustawienie zmienione w telefonie – także na konto */
    fun ustawiono(klucz: String, v: Any) { val k = konto ?: return; if (!zKonta) zmien(DaneKonta.zmiana(k, rola, klucz, v)) }
    private fun ustawieniaZKonta(domyslne: Boolean = false) { val k = konto ?: return; val d = kd?.takeIf { it.gotowe }?.d ?: return; val u = DaneKonta.ustawienia(d, k, rola)
        if (u == null) { zmien(*s.ustawieniaKonta().map { (n, v) -> DaneKonta.zmiana(k, rola, n, v) }.toTypedArray()); return }
        zKonta = true; try { s.zKonta({ u.tak(it) }, { u.tekst(it) }, domyslne) { u.obiekt(it) } } finally { zKonta = false } }

    fun zmienRole(r: Rola) { val k = konto ?: return; if (r == rola || r !in k.role) return; rola = r; p.edit().putString("rola_${k.id}", r.kod).apply(); ustawieniaZKonta(true); s.sekcjeZmienione(); if (r == Rola.KIEROWCA) s.nav.odNowa() }

    /** konto, dane i uprawnienia z serwera: przy powrocie do aplikacji i co minutę, gdy jest na ekranie */
    suspend fun odswiez(zaraz: Boolean = false) { if (!zaraz && System.currentTimeMillis() - ost < 50000) return; ost = System.currentTimeMillis()
        val c = io { srv.konfig() }; if (c.ok) { val o = c.o?.get("comp")?.takeIf { it.isJsonObject }?.asJsonObject; komponenty = Komponenty(o); p.edit().putString("comp", o?.toString()).apply() }
        val t = ses ?: return s.sekcjeZmienione(); val d = kd ?: return; val q = io { srv.konto(t) }; if (ses != t) return
        if (q.st == 401) { wyloguj("Sesja wygasła. Zaloguj się ponownie."); return }; val k = q.o?.takeIf { q.ok }?.let { Konto(it) }; if (k?.zawieszone == true || q.st == 423) { wyloguj(ZAWIESZONE); return }
        if (k != null && k.o != konto?.o) { konto = k; if (rola !in k.role) rola = k.rola; p.edit().putString("konto", k.o.toString()).apply() }
        if (d.doZapisu.isNotEmpty()) zapiszWkrotce(0) else if (io { d.odswiez() } && kd === d) { zapamietaj(); ustawieniaZKonta() }; s.sekcjeZmienione(); poczta() }

    /** mKomputer otwarty: ustawienia i zmiany tras od administratora co 15 s – samo konto, bez reszty danych */
    suspend fun odswiezMk() { val t = ses ?: return; val o = io { srv.konto(t) }.takeIf { it.ok }?.o ?: return; if (ses == t && o != konto?.o) { konto = Konto(o); p.edit().putString("konto", o.toString()).apply(); s.sekcjeZmienione() } }
    /** meldunek mKomputera; false – nie udało się wysłać */
    suspend fun melduj(o: JsonObject): Boolean { val t = ses ?: return true; return io { srv.status(t, o) }.let { it.ok || it.st in 400..499 } }

    private fun poczta() { val t = ses ?: return; s.zakres.launch { val r = io { srv.komunikaty(t) }; if (r.ok && ses == t) wiadomosci = r.j?.takeIf { it.isJsonArray }?.asJsonArray?.map { KomunikatKonta(it.asJsonObject) }.orEmpty() } }
    fun odczytano(w: KomunikatKonta, c: Boolean) { val t = ses ?: return; s.zakres.launch { val r = io { srv.odczytany(t, w.id, c) }; r.o?.takeIf { r.ok }?.let { o -> wiadomosci = wiadomosci.map { if (it.id == w.id) KomunikatKonta(o) else it } } } }

    /** null – zapisano, inaczej opis błędu (i ewentualnie nowsze zasady) */
    suspend fun noweHaslo(h: String): Pair<String?, ZasadyHasla?> { val t = ses ?: return SIEC to null; val r = io { srv.haslo(t, null, h) }; if (r.ok) { val q = io { srv.konto(t) }; q.o?.takeIf { q.ok }?.let { konto = Konto(it); p.edit().putString("konto", it.toString()).apply() } ?: run { konto = konto?.o?.deepCopy()?.apply { addProperty("pwTmp", false) }?.let { Konto(it) } }; return null to null }
        return if (r.blad == "weak" || r.blad == "format") "Hasło nie spełnia wymagań." to ZasadyHasla(r.o?.get("pw")?.takeIf { it.isJsonObject }?.asJsonObject) else (if (r.st == 0) SIEC else "Nie udało się zapisać.") to null }

    companion object { const val SIEC = "Brak połączenia z serwerem kont. Spróbuj ponownie."; const val ZAWIESZONE = "Dostęp do tego konta został zawieszony. Skontaktuj się z administratorem." }
}

/** Pole logowania: hasło zasłonięte, z podpowiedziami menedżera haseł. */
@Composable
private fun PoleHasla(v: String, zmien: (String) -> Unit, podpis: String, typ: ContentType?, tajne: Boolean, fr: FocusRequester? = null, dalej: Boolean = false, akcja: () -> Unit = {}) { val k = Zi.k; var f by remember { mutableStateOf(false) }; var widac by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).rog().ramka(if (f) k.fg else k.line).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(v, { if (it.length <= 200) zmien(it) }, Modifier.weight(1f).padding(vertical = 10.dp).then(if (fr != null) Modifier.focusRequester(fr) else Modifier).onFocusChanged { f = it.isFocused }.semantics { contentDescription = podpis; if (typ != null) contentType = typ }, textStyle = TextStyle(k.fg, 15.sp, fontFamily = Roboto), singleLine = true, cursorBrush = SolidColor(k.fg),
            visualTransformation = if (tajne && !widac) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, false, if (tajne) KeyboardType.Password else KeyboardType.Ascii, if (dalej) ImeAction.Next else ImeAction.Done), keyboardActions = if (dalej) KeyboardActions.Default else KeyboardActions { akcja() },
            decorationBox = { i -> Box(contentAlignment = Alignment.CenterStart) { if (v.isEmpty()) T(podpis, color = k.muted, max = 1); i() } })
        if (tajne) Przycisk("oko", if (widac) "Ukryj hasło" else "Pokaż hasło", on = widac, size = 36.dp, ic = 18.dp) { widac = !widac } } }

/** Okna konta: logowanie i własne hasło po zalogowaniu hasłem jednorazowym. */
@Composable
fun OknaKonta(s: Stan) { val q = s.konta; val z = rememberCoroutineScope(); val k = Zi.k
    if (q.konto?.tymczasowe == true) NoweHaslo(q) else if (q.okno && q.konto == null) Okno({ if (!q.trwa) { q.okno = false; q.blad = null } }) { var kod by remember { mutableStateOf(false) }; var l by remember { mutableStateOf("") }; var h by remember { mutableStateOf("") }; val fr = remember { FocusRequester() }
        LaunchedEffect(kod) { runCatching { fr.requestFocus() } }; val idz: () -> Unit = { if (h.isNotBlank() && (kod || l.isNotBlank())) z.launch { q.zaloguj(if (kod) null else l, h) } }
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) { T("Zaloguj się", size = 17.sp, w = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(64.dp).rog(Rog.okno).background(k.panel), Alignment.Center) { Ikona("konto", 38.dp, k.muted) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { if (kod) PoleHasla(h, { h = it; q.blad = null }, "Kod dostępu", null, true, fr, akcja = idz) else { PoleHasla(l, { l = it; q.blad = null }, "Nazwa użytkownika", ContentType.Username, false, fr, true); PoleHasla(h, { h = it; q.blad = null }, "Hasło", ContentType.Password, true, akcja = idz) } } }
            q.blad?.let { T(it, size = 14.sp, color = k.alert) } }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { if (q.trwa) Kolko(24.dp); PrzyciskT(if (kod) "Login i hasło" else "Użyj kodu dostępu", glowny = false, enabled = !q.trwa) { kod = !kod; h = ""; q.blad = null }; PrzyciskT("Zaloguj się", enabled = !q.trwa, onClick = idz) } } }

@Composable
private fun NoweHaslo(q: Konta) = Okno({}, false) { val k = Zi.k; val z = rememberCoroutineScope(); val c = LocalContext.current; var zas by remember { mutableStateOf(ZasadyHasla(q.konto?.mk?.get("pw")?.takeIf { it.isJsonObject }?.asJsonObject)) }; var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var gen by remember { mutableStateOf(false) }; var bl by remember { mutableStateOf<String?>(null) }; var trwa by remember { mutableStateOf(false) }
    val idz = { bl = if (a.isEmpty()) "Wpisz nowe hasło." else if (!zas.dobre(a)) "Hasło nie spełnia wymagań." else if (a != b) "Hasła nie są takie same." else null; if (bl == null && !trwa) { trwa = true; z.launch { val (x, n) = q.noweHaslo(a); trwa = false; if (n != null) zas = n; bl = x } } }
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { T("Zmień hasło", size = 17.sp, w = FontWeight.Bold); T("Twoje hasło jest tymczasowe. Ustaw nowe hasło.")
        key(gen) { PoleHasla(a, { a = it; bl = null; gen = false }, "Nowe hasło", ContentType.NewPassword, !gen, dalej = true); PoleHasla(b, { b = it; bl = null; gen = false }, "Powtórz hasło", ContentType.NewPassword, !gen, akcja = idz) }
        zas.lista.forEach { (t, f) -> val ok = f(a); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { if (ok) Ikona("zaznacz", 15.dp) else Spacer(Modifier.width(15.dp).height(2.dp).padding(horizontal = 4.dp).background(k.muted)); T(t, size = 14.sp, color = if (ok) k.fg else k.muted) } }
        bl?.let { T(it, size = 14.sp, color = k.alert) } }
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { if (trwa) Kolko(24.dp)
        if (gen) Przycisk("kopiuj", "Kopiuj hasło", size = 40.dp, ic = 18.dp) { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", a).apply { description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } }); bl = null }
        PrzyciskT("Wygeneruj hasło", glowny = false, enabled = !trwa) { a = zas.nowe(); b = a; gen = true; bl = null }; PrzyciskT("Zapisz", enabled = !trwa, onClick = idz) } }

/** Konto w ustawieniach: kto jest zalogowany, wybór roli, wylogowanie. */
@Composable
fun KontoUstawienia(s: Stan) { val q = s.konta; val o = q.konto; val k = Zi.k
    if (o == null) { T("Ulubione rozkłady i przystanki oraz ustawienia są po zalogowaniu wspólne z ZbiorkomInfo w przeglądarce."); PrzyciskT("Zaloguj się", Modifier.padding(top = 18.dp).fillMaxWidth()) { q.okno = true }; return }
    Dana("Nazwa", o.nazwa); Kreska(); if (o.role.size < 2) { Dana("Rola", q.rola.nazwa); Kreska() } else { T("Rola", Modifier.padding(top = 20.dp, bottom = 8.dp), 15.5.sp, FontWeight.Medium); Column(Modifier.rog().ramka(k.line).padding(1.dp)) { o.role.forEach { r -> WierszWyboru(r.nazwa, r == q.rola) { q.zmienRole(r) } } } }
    PrzyciskT("Wyloguj się", Modifier.padding(top = 22.dp).fillMaxWidth(), glowny = false) { q.wyloguj() } }

@Composable
fun Wiadomosci(s: Stan) = TrescWiadomosci(s, true)
/** ta sama lista na ekranie wiadomości i w mKomputerze */
@Composable
fun TrescWiadomosci(s: Stan, tytul: Boolean = false) { val q = s.konta; val k = Zi.k
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, if (tytul) 16.dp else 4.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { if (tytul) item { Tytul("Wiadomości") }; if (q.wiadomosci.isEmpty()) item { Pusto("Brak wiadomości", ikona = "wiadomosci") }
        items(q.wiadomosci, { it.id }) { w -> LaunchedEffect(w.id) { if (!w.odczytany) q.odczytano(w, false) }
            Column(Modifier.fillMaxWidth().rog().ramka(k.line).padding(16.dp, 14.dp), Arrangement.spacedBy(8.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(w.od, Modifier.weight(1f), 14.sp, FontWeight.Medium); T(kiedyWyslano(w.t), size = 13.sp, color = k.muted) }; T(w.text, lh = 1.5f); if (w.potwierdzic) { if (w.potwierdzony) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Ikona("zaznacz", 15.dp, k.muted); T("Potwierdzono", size = 13.5.sp, color = k.muted) } else PrzyciskT("Potwierdź") { q.odczytano(w, true) } } } } } }
private fun kiedyWyslano(t: Long): String { val d = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(t), java.time.ZoneId.systemDefault()); return "%d.%02d, %d:%02d".format(d.dayOfMonth, d.monthValue, d.hour, d.minute) }
