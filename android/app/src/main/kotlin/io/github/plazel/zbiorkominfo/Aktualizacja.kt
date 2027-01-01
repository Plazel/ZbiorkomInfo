package io.github.plazel.zbiorkominfo

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.plazel.zbiorkominfo.core.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Nowsza wersja aplikacji opisana w wersja.json obok pliku APK. */
class Wydanie(val kod: Int, val nazwa: String, val plik: String, val sha256: String, val rozmiar: Long, val zmiany: List<String>) {
    companion object { fun z(t: String): Wydanie { val j = JSONObject(t); val z = j.optJSONArray("zmiany"); return Wydanie(j.getInt("kod"), j.getString("nazwa"), j.getString("plik"), j.getString("sha256").lowercase(), j.optLong("rozmiar"), if (z == null) emptyList() else List(z.length()) { z.getString(it) }) } }
}

/**
 * Aktualizacja aplikacji z jej wnętrza: sprawdzenie wersja.json, pobranie APK, kontrola sumy SHA-256, nazwy pakietu, numeru i podpisu, instalacja przez systemowy instalator.
 * Android i tak odrzuci plik podpisany innym kluczem – kontrola tutaj daje zrozumiały komunikat, zanim pojawi się okno systemu.
 */
class Aktualizator(private val app: Application, private val zakres: CoroutineScope, private val adres: String = BuildConfig.AKTUALIZACJE, /** czy można teraz otworzyć okno (nie w trakcie prowadzenia przejazdu) */ private val wolnoPokazac: () -> Boolean = { true }) {
    sealed interface S { data object Nic : S; data object Sprawdzam : S; data object Aktualna : S; class Jest(val w: Wydanie) : S; class Pobieram(val w: Wydanie, val ile: Long, val z: Long) : S; class Zgoda(val w: Wydanie) : S; class Instaluje(val w: Wydanie) : S; class Blad(val t: String, val w: Wydanie? = null, /** odpowiedź systemu, dosłownie */ val kod: String? = null, /** zawiodła instalacja, nie pobieranie – plik można zainstalować samemu */ val reczna: Boolean = false) : S }

    private val prefs = app.getSharedPreferences("aktualizacja", Context.MODE_PRIVATE)
    var s by mutableStateOf<S>(S.Nic)
    /** jest nowsza wersja – kropka przy „Więcej” i ustawieniach */
    var nowa by mutableStateOf(prefs.getString("wydanie", null)?.let { runCatching { Wydanie.z(it) }.getOrNull() }?.takeIf { it.kod > BuildConfig.VERSION_CODE }); private set
    private var praca: Job? = null

    /** odpowiedź 404: nic jeszcze nie wydano */ private var brakWydan = false
    private suspend fun pobierzOpis(): Wydanie? = withContext(Dispatchers.IO) { Http.get(adres + "wersja.json?t=" + System.currentTimeMillis() / 60000, 12000)?.also { brakWydan = it.code == 404 }?.takeIf { it.ok }?.let { val t = String(it.body, Charsets.UTF_8); Wydanie.z(t).also { w -> prefs.edit().putString("wydanie", t).putLong("kiedy", System.currentTimeMillis()).apply(); require(w.kod > 0) } } }

    fun sprawdz() { if (zajety) return; s = S.Sprawdzam; brakWydan = false; praca = zakres.launch { val w = runCatching { pobierzOpis() }.getOrNull(); if (w == null && brakWydan) s = S.Aktualna else if (w == null) s = S.Blad("Nie udało się sprawdzić aktualizacji. Sprawdź połączenie z internetem.") else { nowa = w.takeIf { it.kod > BuildConfig.VERSION_CODE }; s = nowa?.let { S.Jest(it) } ?: S.Aktualna } } }
    private var pierwsze = true
    /** po uruchomieniu i po powrocie (najwyżej raz na godzinę): nowsza wersja od razu otwiera okno; po „Później” – najwcześniej po dobie albo przy następnej wersji */
    fun sprawdzSamo() { if (zajety || !pierwsze && System.currentTimeMillis() - prefs.getLong("kiedy", 0) < 3600000L) return; pierwsze = false
        zakres.launch { val w = runCatching { pobierzOpis() }.getOrNull() ?: return@launch; nowa = w.takeIf { it.kod > BuildConfig.VERSION_CODE }; zglos() } }
    /** okno z nową wersją, jeśli nikt go nie odłożył */
    fun zglos() { val w = nowa ?: return; if (s != S.Nic || !wolnoPokazac() || prefs.getInt("odlozone", 0) == w.kod && System.currentTimeMillis() - prefs.getLong("odlozoneO", 0) < 24 * 3600000L) return; s = S.Jest(w) }
    fun pozniej(w: Wydanie) { prefs.edit().putInt("odlozone", w.kod).putLong("odlozoneO", System.currentTimeMillis()).apply(); s = S.Nic }
    val zajety: Boolean get() = s is S.Sprawdzam || s is S.Pobieram || s is S.Instaluje

    /** Android 8+: zgoda użytkownika na instalowanie aplikacji z tego źródła */
    fun wolno() = app.packageManager.canRequestPackageInstalls()
    fun ustawieniaZgody() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun aktualizuj(w: Wydanie) { if (zajety) return; if (!wolno()) { s = S.Zgoda(w); return }; s = S.Pobieram(w, 0, w.rozmiar)
        praca = zakres.launch { try { val f = withContext(Dispatchers.IO) { pobierz(w) }; oknoSystemu = false; mozna = false; s = S.Instaluje(w); try { withContext(Dispatchers.IO) { instaluj(f, w) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { s = S.Blad(NIEUDANA, w, e.message, true) } } catch (e: kotlinx.coroutines.CancellationException) { s = S.Jest(w); throw e } catch (e: Zly) { s = S.Blad(e.message!!, w) } catch (e: Exception) { s = S.Blad("Nie udało się pobrać aktualizacji. Sprawdź połączenie z internetem.", w) } } }
    fun przerwij() { praca?.cancel() }
    /** okno systemowego instalatora zostało otwarte */
    var oknoSystemu = false
    /** bieżąca sesja instalatora; wynik innej (porzuconej przy ponownej próbie) nie dotyczy tego, co widać */
    private var sesja = -1
    /** długo nie ma wyniku – w oknie pojawia się „Anuluj” */
    var mozna by mutableStateOf(false); private set
    /**
     * Powrót z okna systemu. Po zgodzie okno znika, a instalacja trwa dalej w tle, nawet minutę i dłużej (słabsze urządzenie, sprawdzanie przez Play Protect) – nie wolno uznać jej za porzuconą po chwili,
     * bo następna próba skasowałaby trwającą. Po [ANULUJ_PO] można ją przerwać samemu (okno systemu porzucone bez odpowiedzi), a gdy sesji już nie ma i nie było wyniku – błąd.
     */
    fun poOknie() { val x = s; if (x !is S.Instaluje || !oknoSystemu) return; oknoSystemu = false; val id = sesja
        zakres.launch { var t = 0L; var brak = 0; while (s === x) { kotlinx.coroutines.delay(1000); t += 1000; if (s !== x) break; if (t >= ANULUJ_PO) mozna = true
            brak = if (runCatching { app.packageManager.packageInstaller.getSessionInfo(id) }.getOrNull() == null) brak + 1 else 0; if (brak >= 5) s = S.Blad("System nie dokończył instalacji.", x.w, null, true) } } }
    fun anulujInstalacje() { val x = s as? S.Instaluje ?: return; val id = sesja; sesja = BEZ; s = S.Jest(x.w); runCatching { app.packageManager.packageInstaller.abandonSession(id) } }
    /** plik APK w przeglądarce – gdy instalacja z wnętrza aplikacji jest na tym urządzeniu niemożliwa */
    fun wPrzegladarce(w: Wydanie) = Intent(Intent.ACTION_VIEW, Uri.parse(if (w.plik.startsWith("http")) w.plik else adres + w.plik)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun poZgodzie() { (s as? S.Zgoda)?.let { if (wolno()) { s = S.Jest(it.w); aktualizuj(it.w) } } }

    private class Zly(t: String) : Exception(t)
    private fun plik(w: Wydanie) = File(File(app.cacheDir, "aktualizacja").apply { mkdirs() }, "ZbiorkomInfo-${w.kod}.apk")
    private fun suma(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }

    private suspend fun pobierz(w: Wydanie): File {
        val f = plik(w); f.parentFile!!.listFiles()?.forEach { if (it.name != f.name) it.delete() }
        if (!(f.exists() && suma(f) == w.sha256)) {
            val c = Http.open(if (w.plik.startsWith("https://") || w.plik.startsWith("http://")) w.plik else adres + w.plik, 30000)
            try { if (c.responseCode !in 200..299) throw IOException("odpowiedź ${c.responseCode}"); val all = c.contentLengthLong.takeIf { it > 0 } ?: w.rozmiar; val t = File(f.path + ".tmp"); var n = 0L; var ost = 0L
                c.inputStream.use { i -> t.outputStream().use { o -> val b = ByteArray(65536); while (true) { kotlinx.coroutines.currentCoroutineContext().ensureActive(); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k; if (n - ost > 150000) { ost = n; val m = n; withContext(Dispatchers.Main) { s = S.Pobieram(w, m, all) } } } } }
                if (suma(t) != w.sha256) { t.delete(); throw Zly("Pobrany plik jest uszkodzony. Spróbuj ponownie.") }; if (!t.renameTo(f)) throw IOException("zapis") } finally { c.disconnect() } }
        sprawdzPakiet(f, w); return f
    }

    @Suppress("DEPRECATION") private fun podpisy(p: android.content.pm.PackageInfo?): Set<String> = (if (Build.VERSION.SDK_INT >= 28) p?.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else p?.signatures).orEmpty().map { it.toCharsString() }.toSet()
    @Suppress("DEPRECATION", "PackageManagerGetSignatures") private fun sprawdzPakiet(f: File, w: Wydanie) { val pm = app.packageManager; val fl = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val n = pm.getPackageArchiveInfo(f.path, fl) ?: throw Zly("Pobrany plik nie jest aplikacją."); if (n.packageName != app.packageName) throw Zly("Pobrany plik to inna aplikacja."); val kod = if (Build.VERSION.SDK_INT >= 28) n.longVersionCode.toInt() else n.versionCode
        if (kod != w.kod || kod <= BuildConfig.VERSION_CODE) throw Zly("Pobrany plik nie jest nowszą wersją aplikacji."); val a = podpisy(n); val b = podpisy(pm.getPackageInfo(app.packageName, fl)); if (a.isNotEmpty() && b.isNotEmpty() && a.intersect(b).isEmpty()) throw Zly("Pobrany plik ma inny podpis niż zainstalowana aplikacja.") }

    private fun instaluj(f: File, w: Wydanie) { sesja = BEZ; val pi = app.packageManager.packageInstaller; pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(app.packageName); setSize(f.length()); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
        val id = pi.createSession(p); sesja = id; pi.openSession(id).use { q -> q.openWrite("ZbiorkomInfo.apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o, 65536) }; q.fsync(o) }
            val i = Intent(app, Instalacja::class.java).setPackage(app.packageName).putExtra("kod", w.kod); q.commit(PendingIntent.getBroadcast(app, id, i, PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)).intentSender) } }

    /** czy odpowiedź dotyczy bieżącej instalacji (po ponownym uruchomieniu aplikacji nie wiadomo której – przyjmowana) */
    fun moja(id: Int) = sesja == -1 || sesja == id
    /** STATUS_FAILURE_ABORTED oznacza i anulowanie, i blokadę przez zabezpieczenia systemu (INSTALL_FAILED_VERIFICATION_…) – rozróżnia je tylko opis. Żadna odmowa nie może zniknąć bez słowa. */
    fun wynik(id: Int, st: Int, opis: String?) { if (!moja(id)) return; oknoSystemu = false; val w = (s as? S.Instaluje)?.w ?: nowa; fun blad(t: String) { s = S.Blad(t, w, opis, true) }; val blokada = opis?.contains("VERIFICATION") == true
        when (st) { PackageInstaller.STATUS_SUCCESS -> { s = S.Aktualna; nowa = null }; PackageInstaller.STATUS_FAILURE_ABORTED -> blad(if (blokada) ZABLOKOWANA else "Instalacja została przerwana.")
            PackageInstaller.STATUS_FAILURE_BLOCKED -> blad(ZABLOKOWANA); PackageInstaller.STATUS_FAILURE_STORAGE -> s = S.Blad("Brak miejsca w pamięci urządzenia.", w, opis); PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> blad("Tej wersji nie można zainstalować na tym urządzeniu."); else -> blad(NIEUDANA) } }
    companion object { /** żadna sesja: odpowiedzi poprzednich są pomijane */ private const val BEZ = -2; const val ANULUJ_PO = 20000L; private const val NIEUDANA = "Instalacja się nie udała."; private const val ZABLOKOWANA = "Instalację zablokowały zabezpieczenia systemu (np. Play Protect)." }
}

/** Odpowiedź systemowego instalatora: okno potwierdzenia albo wynik. */
class Instalacja : BroadcastReceiver() {
    @Suppress("DEPRECATION") override fun onReceive(c: Context, i: Intent) { val id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1); if (!c.stan.aktualizator.moja(id)) return; val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) { val q = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra(Intent.EXTRA_INTENT); if (q != null) { c.stan.aktualizator.oknoSystemu = true; c.startActivity(q.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        else c.stan.aktualizator.wynik(id, st, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)) }
}
