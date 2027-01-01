package io.github.plazel.zbiorkominfo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import io.github.plazel.zbiorkominfo.core.DaneKonta.tekst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Włączona zmiana trasy. [k]: 1 – sam komunikat, 2 – inny kraniec, 3 – trasa administratora, 4 – objazd do nowego krańca, 5 – objazd z powrotem na trasę. */
class ZmianaTrasy(val k: Int, val kraniec: String? = null, val ps: List<String>? = null, val ulice: List<String> = emptyList()) {
    fun json() = JsonObject().apply { addProperty("k", k); addProperty("end", kraniec); ps?.let { l -> add("ps", JsonArray().apply { l.forEach { add(it) } }) }; add("st", JsonArray().apply { ulice.forEach { add(it) } }) }
    companion object { private fun JsonObject.lista(n: String) = get(n)?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString }; fun z(o: JsonObject) = ZmianaTrasy(o["k"].asInt, o.tekst("end"), o.lista("ps"), o.lista("st").orEmpty()) } }

/** Wygląd mKomputera – na koncie, wspólny ze stroną (ztm.mkLook): motyw, kolor akcentu, wielkość tekstu. */
class WygladMk(val o: JsonObject = JsonObject()) { val motyw = o.tekst("th") ?: "page"; val akcent = o.tekst("ac") ?: "mode"; val tekst = o.tekst("sz") ?: "m"; val skala get() = when (tekst) { "s" -> .88f; "l" -> 1.14f; else -> 1f }
    fun z(k: String, v: String) = WygladMk(o.deepCopy().apply { addProperty(k, v) }) }

/**
 * mKomputer – komputer pokładowy kierowcy: wybrany kurs, miejsce na trasie (GPS albo dotknięcie), zapowiedzi, zmiany trasy i meldunki dla administratora.
 * Jeden na całą aplikację: kurs trwa także przy otwartej innej sekcji, w innej aplikacji i przy zgaszonym ekranie ([KomputerWTle], powiadomienie z przebiegiem kursu) –
 * od wybrania kursu do jego zakończenia. Gdy usługa nie działa, poza ekranem się zatrzymuje i po powrocie szuka miejsca od nowa. Mikrofon poza ekranem zawsze się wyłącza.
 */
class Komputer(private val s: Stan) {
    var m: Miasto? = null; private set
    var b by mutableStateOf<Bieg?>(null); private set
    var zmiana by mutableStateOf<ZmianaTrasy?>(null); private set
    /** ostatnie położenie z GPS */ var fix by mutableStateOf<Polozenie?>(null); private set
    var mikrofon by mutableStateOf(false); private set
    /** telefon nie ma głosu do zapowiedzi w tym języku */ var bezGlosu by mutableStateOf<String?>(null)
    /** wybór kursu: wpisany numer, linia, brygada – wraca po „Zmień kurs” */ var wpis by mutableStateOf(""); var linia by mutableStateOf<Route?>(null); var brygada by mutableStateOf<PlanBrygad.Brygada?>(null)
    var pelny by mutableStateOf(false); /** otwarty panel zamiast mapki i przystanków */ var panel by mutableStateOf<PanelMk?>(null)
    val mowa = Glos(s.app); private val mik = Mikrofon(s.app)

    private fun chwila() = ZEGAR().ms()

    // ustawienia
    private var glosZ by s.ZapisB("mkVoice", "ztm.mkVoice", true); private var wygladZ by mutableStateOf(WygladMk(json(s.prefs.getString("mkLook", null)) ?: JsonObject())); private var wlasne by mutableStateOf(json(s.prefs.getString("mkSet", null)) ?: JsonObject()); private var pojazdZ by s.Zapis("mkVeh", "")
    val ust: MkUstawienia get() = MkUstawienia(s.konta.konto?.mk?.takeIf { s.kierowca || s.konta.rola == Rola.ADMIN }, wlasne)
    val glos: Boolean get() = glosZ || !ust.voice
    var wyglad: WygladMk get() = wygladZ; set(x) { wygladZ = x; s.prefs.edit().putString("mkLook", x.o.toString()).apply(); s.konta.ustawiono("ztm.mkLook", x.o) }
    var pojazd: String get() = pojazdZ; set(x) { pojazdZ = x.trim().take(12); melduj(1500) }
    /** ustawienie zapowiedzi (voice, lang, gong): kierowcy, o ile wolno mu je zmieniać, inaczej administratora */ fun zap(k: String) = ust.wybor(k, wlasne, DOMYSLNE.getValue(k))
    fun ustawZap(k: String, v: String) { wlasne = wlasne.deepCopy().apply { add(k, JsonObject().apply { addProperty("v", v); addProperty("base", ust.od(k)) }) }; s.prefs.edit().putString("mkSet", wlasne.toString()).apply(); if (k == "voice") mowa.odNowa(); if (k == "gong") mowa.przygotuj(jezyk()) { mowa.gong(v) }; if (k == "lang" && b != null) sprawdzGlos() }
    fun naKonto(): Map<String, Any> = mapOf("ztm.mkVoice" to glosZ, "ztm.mkLook" to wygladZ.o)
    fun zKonta(g: Boolean?, w: JsonObject?, domyslne: Boolean) { (g ?: true.takeIf { domyslne })?.let { glosZ = it }; (w ?: JsonObject().takeIf { domyslne })?.let { wygladZ = WygladMk(it); s.prefs.edit().putString("mkLook", it.toString()).apply() } }

    private val gps = MkGps(); private var praca: Job? = null; private var sluchacz: Job? = null; private var recznie = 0L; private var dzien = 0; private var mw: MkMowa? = null; private var mwKlucz: Any? = null; private var ostKomunikat = 0L; private var sprawdzone: Miasto? = null
    private val kiedy = Meldunek.Kiedy(); private var meld: Job? = null; private var prz: Pair<Miasto, Przewodnik>? = null; private var awr: String? = null

    /** GPS działa: świeży odczyt o dobrej dokładności */ fun gpsOk(ms: Long = chwila()) = fix.let { it != null && ms - it.kiedy < 15000 && it.dokl <= 100 }
    /** kierunek na tablicy – przy zmianie samego krańca jest nim nowy kraniec */ fun cel(x: Bieg) = zmiana?.takeIf { it.k == 2 }?.kraniec ?: x.head
    val zmienione: Boolean get() = zmiana != null

    fun zacznij(m: Miasto, run: Run, br: String?) { mik(false); this.m = m; zmiana = null; b = Bieg.z(run, m.tt, br); dzien = m.clock.today(); recznie = 0; gps.odNowa(); fix = null; zapisz(); petla(); KomputerWTle.sprawdz(s); if (glos) mowa.przygotuj(jezyk()) { ok -> if (b == null) return@przygotuj; if (!ok) { bezGlosu = jezyk(); return@przygotuj }; mow() }; melduj() }
    /** koniec kursu i wybór następnego na tej samej linii albo brygadzie */ fun zmienKurs() { stop(); melduj(0) }
    fun wymelduj() { stop(); wpis = ""; linia = null; brygada = null; melduj(0) }
    fun koniec(meldunek: Boolean = true) { if (b == null && linia == null) return; if (meldunek) wymelduj() else { stop(); wpis = ""; linia = null; brygada = null } }
    private fun stop() { praca?.cancel(); sluchacz?.cancel(); sluchacz = null; mik(false); mowa.zwolnij(); b = null; zmiana = null; fix = null; pelny = false; panel = null; zapisz(); KomputerWTle.sprawdz(s) }
    /** kurs dawno się skończył, a nikt go nie zakończył – poza ekranem już go nie prowadzić */ val zapomniany: Boolean get() = b.let { x -> x == null || (m ?: return true).clock.nowM() > x.t(x.last) + 90 }

    /** po otwarciu sekcji: kurs sprzed zamknięcia aplikacji, jeśli jeszcze trwa */
    suspend fun wroc(m: Miasto) { if (b != null || sprawdzone === m) return; sprawdzone = m; val o = json(s.prefs.getString("mkRun", null))?.takeIf { it.tekst("c") == m.kod } ?: return
        val x = withContext(Dispatchers.IO) { runCatching { val d = o["dz"].asInt - m.clock.today(); if (d != 0) o.addProperty("t0", o["t0"].asInt + d * 1440); Bieg.z(o, m.bo) }.getOrNull() } ?: return; if (b != null || m.clock.nowM() > x.t(x.last) + 90) return
        this.m = m; b = x; linia = x.r; dzien = m.clock.today(); gps.odNowa(); petla(); KomputerWTle.sprawdz(s); json(s.prefs.getString("mkRc", null))?.let { runCatching { zmienTrase(ZmianaTrasy.z(it), true) } }; if (glos) sprawdzGlos(); melduj() }
    private fun zapisz() { val x = b; val k = m; s.prefs.edit().putString("mkRun", if (x == null || k == null) null else Bieg.json(x, k.kod).apply { addProperty("dz", dzien) }.toString()).putString("mkRc", zmiana?.json()?.toString()).apply() }

    // ---- miejsce na trasie
    fun dotknij(q: Int) { val x = b ?: return; recznie = chwila(); val n = x.dotkniety(q); if (n !== x) na(n) else mow() }
    private fun na(n: Bieg) { b = n; zapisz(); mow(); melduj(); KomputerWTle.odswiez(s) }
    private fun petla() { praca?.cancel(); var ukryte = 0L; var pokazane = 0L; praca = s.zakres.launch { while (b != null) { val k = m ?: break; val ms = chwila(); val d = dzien - k.clock.today(); if (d != 0) { dzien -= d; b = b?.przesun(d); zapisz() }
        if (!s.widac.value) { mik(false); if (KomputerWTle.dziala && zapomniany) KomputerWTle.sprawdz(s) }; if (KomputerWTle.dziala && ms - pokazane >= 15000) { pokazane = ms; KomputerWTle.odswiez(s) }
        if (!s.widac.value && !KomputerWTle.dziala) { if (ukryte == 0L) { ukryte = ms; sluchacz?.cancel(); sluchacz = null } } else { if (ukryte > 0) { if (ms - ukryte > 60000) gps.odNowa(); ukryte = 0 }; sluchaj(); if (zmiana != null && ms - ostKomunikat >= 120000) komunikatTrasy(); if (ms - ostMeld >= 30000) melduj() }
        delay(1000) } } }
    private fun sluchaj() { if (sluchacz?.isActive == true || !maZgode(s.app)) return; sluchacz = s.zakres.launch { polozenia(s.app, 1000, 0f).collect { p -> val ms = chwila(); if (ms - p.kiedy > 20000) return@collect; fix = if (p.kier == null) Polozenie(p.lat, p.lon, p.dokl, p.kiedy, fix?.kier) else p; val x = b ?: return@collect; gps.krok(x, p.lat, p.lon, p.dokl, ms - recznie < 20000)?.let { na(x.na(it)) } } } }

    // ---- zapowiedzi
    /** język zapowiedzi – wybrany albo język miasta */ fun jezyk() = mowa()?.lang ?: "pl"
    private fun przewodnik(k: Miasto) = (prz?.takeIf { it.first === k } ?: (k to Przewodnik(k.live)).also { prz = it }).second
    /** spisy nazw do zapowiedzi – wcześniej, poza wątkiem ekranu */ fun rozgrzej(k: Miasto) { runCatching { przewodnik(k).mowa.said("Dworzec") } }
    private fun mowa(): MkMowa? { val k = m ?: s.miasto ?: return null; val kl = listOf(k, s.konta.konto?.mk, zap("lang")); if (mwKlucz != kl) { mwKlucz = kl; mw = null }; return mw ?: MkMowa(przewodnik(k).mowa, ust, zap("lang")).also { mw = it } }
    private fun sprawdzGlos() = mowa.przygotuj(jezyk()) { ok -> if (!ok && b != null) bezGlosu = jezyk() }
    private fun powiedz(l: List<Czesc>, gong: String?, zawsze: Boolean = false) { if (!glos && !zawsze || mikrofon) return; mowa.przygotuj(jezyk()) { mowa.powiedz(l, gong, zap("voice") == "m") } }
    private fun mow() { val x = b ?: return; val k = m ?: return; if (!glos || mikrofon) return; val next = !x.stoi; val g = zap("gong")
        s.zakres.launch { val l = withContext(Dispatchers.Default) { runCatching { mowa()!!.przystanek(x, next, x.j, g == "word", next && przewodnik(k).zmianaStrefy(x.ids, x.j)) }.getOrNull() }; if (l != null && b === x) powiedz(l, g.takeIf { !next && it in Glos.GONGI }) } }
    fun zapowiedzLinie() { val x = b ?: return; mowa()?.let { powiedz(it.linia(x), null, true) } }
    private fun nazwy(x: Bieg) = (x.orig?.st.orEmpty() + x.st).map { it.name } + listOfNotNull(zmiana?.kraniec)
    fun komunikat(t: List<String>) { val x = b ?: return; mowa()?.let { powiedz(it.komunikat(t, nazwy(x)), null) } }
    /** treść komunikatu do pokazania na liście: w języku miasta, a bez niego – pierwsza wpisana */ fun tresc(t: List<String>) = t.getOrNull(MkUstawienia.JEZYKI.indexOf(mowa()?.miasta ?: "pl"))?.takeIf { it.isNotEmpty() } ?: t.firstOrNull { it.isNotEmpty() } ?: ""
    fun przelaczGlos() { if (!ust.voice) return; if (glosZ) { glosZ = false; mowa.cisza() } else mowa.przygotuj(jezyk()) { ok -> if (ok) glosZ = true else bezGlosu = jezyk() } }

    // ---- zmiany trasy
    /** trasa administratora dla tego kursu */ val trasaAdm: ZmianaAdm? get() { val x = b ?: return null; return Bieg.zmianaAdm(x.orig ?: x, m?.kod ?: return null, ust.trasy) }
    fun zmienTrase(z: ZmianaTrasy?, cicho: Boolean = false) { val k = m ?: return; val x = (b ?: return).zwykly(); val n = when (z?.k) { 3 -> Bieg.zmianaAdm(x, k.kod, ust.trasy)?.let { x.zmieniony(it.ps, k.ix) }; 4, 5 -> z.ps?.let { x.zmieniony(it, k.ix) }; else -> x }; zmiana = z.takeIf { n != null }; b = n ?: x; gps.odNowa(); zapisz(); melduj(); if (zmiana != null) if (cicho) ostKomunikat = chwila() else komunikatTrasy() }
    private fun komunikatTrasy() { ostKomunikat = chwila(); val z = zmiana ?: return; komunikat(if ((z.k == 2 || z.k == 4) && z.kraniec != null) MkUstawienia.kraniec(z.kraniec) else MkUstawienia.OBJAZD) }
    /** administrator zmienił trasy w trakcie kursu */ fun trasyZmienione() { val t = ust.o?.get("awr")?.toString(); if (t == awr) return; awr = t; if (zmiana?.k == 3) zmienTrase(zmiana, true) }

    fun mik(on: Boolean) { if (on == mikrofon) return; if (on) { mowa.cisza(); mikrofon = mik.start() } else { mik.stop(); mikrofon = false } }

    // ---- meldunki
    private var ostMeld = 0L
    private fun meldunek(): JsonObject { val x = b; val k = m ?: s.miasto; val kod = k?.kod ?: ""; val br = x?.brygada ?: brygada?.nazwa; val l = if (br != null) brygada?.kursy?.map { "${BoardTime.clock(it.od.toDouble())} ${it.linia} ${it.z} → ${it.dokad}" } else null
        if (x == null || k == null) return if (br != null) Meldunek.przerwa(br, linia?.n, kod, pojazd, l) else Meldunek.koniec()
        val p = fix; val t = k.clock.nowM(); return Meldunek.kurs(x, x.head, kolorNaMapie(x.r, k.pal), kod, pojazd, p?.lat ?: x.st[x.k].lat, p?.lon ?: x.st[x.k].lon, p != null, Meldunek.spoznienie(t - x.t(x.j)), l) }
    /** po zmianie (chwilę później – kilka zmian naraz to jeden meldunek) i co pół minuty; częstość pilnuje [Meldunek.Kiedy] */
    private fun melduj(zaMs: Long = 1500) { ostMeld = chwila(); if (s.konta.konto == null || !s.jest(Sekcja.MKOMPUTER)) return; meld?.cancel(); meld = s.zakres.launch { delay(zaMs); repeat(6) { val o = meldunek(); if (kiedy.teraz(o, chwila())) { if (!s.konta.melduj(o)) kiedy.odNowa(); return@launch }; if (kiedy.taSama(o)) return@launch; delay(5000) } } }

    companion object { private val DOMYSLNE = mapOf("voice" to "f", "lang" to "auto", "gong" to "poz"); private fun json(t: String?): JsonObject? = t?.let { runCatching { JsonParser.parseString(it).asJsonObject }.getOrNull() } }
}

/** Mikrofon kierowcy na żywo przez głośnik urządzenia (do pasażerów): małe opóźnienie, tłumienie echa i szumu. */
class Mikrofon(private val app: Context) { private var w: Thread? = null; @Volatile private var dziala = false
    @SuppressLint("MissingPermission")
    fun start(): Boolean { if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false; stop(); val hz = 48000
        val n = AudioRecord.getMinBufferSize(hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); val g = AudioTrack.getMinBufferSize(hz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT); if (n <= 0 || g <= 0) return false
        val r = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, n * 2) }.getOrNull() ?: return false; if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        val t = runCatching { AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(hz).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(g).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).setTransferMode(AudioTrack.MODE_STREAM).build() }.getOrNull() ?: run { r.release(); return false }
        val ef = listOfNotNull(runCatching { AcousticEchoCanceler.create(r.audioSessionId) }.getOrNull(), runCatching { NoiseSuppressor.create(r.audioSessionId) }.getOrNull()).onEach { runCatching { it.enabled = true } }
        dziala = true; w = Thread({ val b = ShortArray(480); try { r.startRecording(); t.play(); while (dziala) { val k = r.read(b, 0, b.size); if (k < 0) break; for (i in 0 until k) b[i] = (b[i] * 1.4f).toInt().coerceIn(-32768, 32767).toShort(); t.write(b, 0, k) } } catch (_: IllegalStateException) {} finally { ef.forEach { it.release() }; runCatching { r.stop() }; r.release(); runCatching { t.stop() }; t.release() } }, "mikrofon").apply { priority = Thread.MAX_PRIORITY; start() }; return true }
    fun stop() { dziala = false; w?.join(500); w = null } }
