package io.github.plazel.zbiorkominfo

import android.content.Context
import android.content.pm.PackageInstaller
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

/** Nowsza wersja zgłasza się sama: po uruchomieniu i po powrocie, „Później” odkłada ją na dobę, następna wersja pokazuje się od razu. Własny serwer z wersja.json. */
@RunWith(RobolectricTestRunner::class)
class TestAktualizacji { private var zle = 0
    private fun ok(n: String, v: Boolean, x: Any? = "") { if (!v) zle++; println((if (v) "  ok  " else "ŹLE   ") + n + if (v) "" else " – $x") }
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(10) } }

    @Test fun samaSieZglasza() { val app = RuntimeEnvironment.getApplication()!!; var kod = BuildConfig.VERSION_CODE + 1; var pytan = 0; var stoi = false
        val srv = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1")); Thread { while (!srv.isClosed) runCatching { srv.accept().use { g -> val r = g.getInputStream().bufferedReader(); while (!r.readLine().isNullOrEmpty()) Unit; pytan++
            val b = if (stoi) "" else """{"kod":$kod,"nazwa":"9.$kod","plik":"x.apk","sha256":"00","rozmiar":8000000,"zmiany":["a"]}"""; g.getOutputStream().write("HTTP/1.1 ${if (stoi) "503 Zajete" else "200 OK"}\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b".toByteArray()) } } }.apply { isDaemon = true }.start()
        val pr = app.getSharedPreferences("aktualizacja", Context.MODE_PRIVATE); fun nowy(wolno: () -> Boolean = { true }) = Aktualizator(app, MainScope(), "http://127.0.0.1:${srv.localPort}/", wolno)
        fun cofnij(k: String, h: Int) = pr.edit().putLong(k, System.currentTimeMillis() - h * 3600000L).commit()
        var a = nowy(); a.sprawdzSamo(); czekaj(); ok("po uruchomieniu okno otwiera się samo", (a.s as? Aktualizator.S.Jest)?.w?.kod == kod, a.s); a.pozniej((a.s as Aktualizator.S.Jest).w); ok("„Później” zamyka, kropka zostaje", a.s == Aktualizator.S.Nic && a.nowa != null)
        val p0 = pytan; a.sprawdzSamo(); czekaj(200); ok("powrót przed upływem godziny – bez pytania serwera", pytan == p0, pytan); cofnij("kiedy", 2); a.sprawdzSamo(); czekaj(); ok("po godzinie pyta, ale odłożonej nie pokazuje", pytan == p0 + 1 && a.s == Aktualizator.S.Nic, "$pytan ${a.s}")
        a = nowy(); a.sprawdzSamo(); czekaj(); ok("po ponownym uruchomieniu tego samego dnia też nie", a.s == Aktualizator.S.Nic); cofnij("odlozoneO", 25); a = nowy(); a.sprawdzSamo(); czekaj(); ok("po dobie znów się zgłasza", a.s is Aktualizator.S.Jest, a.s); a.pozniej((a.s as Aktualizator.S.Jest).w)
        kod++; a = nowy(); a.sprawdzSamo(); czekaj(); ok("następna wersja – od razu", (a.s as? Aktualizator.S.Jest)?.w?.kod == kod, a.s); kod++; a = nowy { false }; a.sprawdzSamo(); czekaj(); ok("w trakcie prowadzonego przejazdu – bez okna", a.s == Aktualizator.S.Nic && a.nowa != null, a.s)
        kod = BuildConfig.VERSION_CODE; a = nowy(); a.sprawdzSamo(); czekaj(); ok("ta sama wersja – bez okna i bez kropki", a.s == Aktualizator.S.Nic && a.nowa == null, a.s); stoi = true; a = nowy(); a.sprawdzSamo(); czekaj(); ok("serwer nie odpowiada – cisza", a.s == Aktualizator.S.Nic, a.s)
        srv.close(); println("niezaliczone: $zle"); assertTrue("$zle", zle == 0) }

    /** Instalacja trwająca dłużej niż zamknięcie okna systemu (wolniejszy tablet) nie jest porzucana, każda odmowa systemu jest widoczna, a wynik dawnej sesji nie dotyczy nowej. */
    @Test fun instalacja() { val app = RuntimeEnvironment.getApplication()!!; val pi = app.packageManager.packageInstaller; val w = Wydanie(BuildConfig.VERSION_CODE + 1, "9.9", "x.apk", "00", 8, emptyList()); val a = Aktualizator(app, MainScope(), "http://127.0.0.1:1/")
        fun sesja(id: Int) = Aktualizator::class.java.getDeclaredField("sesja").apply { isAccessible = true }.setInt(a, id)
        fun zegar(s: Long) = repeat(s.toInt()) { ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS) }
        fun nowa() = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        fun start(id: Int) { sesja(id); a.s = Aktualizator.S.Instaluje(w); a.oknoSystemu = true; a.poOknie() }
        val blad = { a.s as? Aktualizator.S.Blad }
        var id = nowa(); start(id); zegar(10); ok("po 10 s od zamknięcia okna systemu instalacja trwa dalej", a.s is Aktualizator.S.Instaluje && pi.getSessionInfo(id) != null && !a.mozna, a.s); zegar(15); ok("po dłuższym czasie można ją przerwać", a.s is Aktualizator.S.Instaluje && a.mozna, a.s)
        a.wynik(id - 1, PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: Session was abandoned"); ok("wynik porzuconej sesji nie przerywa nowej", a.s is Aktualizator.S.Instaluje, a.s)
        a.wynik(id, PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_VERIFICATION_FAILURE: x"); ok("blokada zabezpieczeń – powód na ekranie", blad()?.t?.contains("zabezpieczenia") == true && blad()?.reczna == true && blad()?.kod != null, a.s)
        id = nowa(); start(id); a.wynik(id, PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: User rejected permissions"); ok("przerwana – komunikat zamiast ciszy", blad()?.t == "Instalacja została przerwana.", a.s)
        id = nowa(); start(id); a.anulujInstalacje(); ok("„Anuluj” kończy sesję i wraca do nowej wersji", a.s is Aktualizator.S.Jest && pi.getSessionInfo(id) == null, a.s); a.wynik(id, PackageInstaller.STATUS_FAILURE_ABORTED, "x"); ok("spóźniony wynik anulowanej pominięty", a.s is Aktualizator.S.Jest, a.s)
        id = nowa(); start(id); pi.abandonSession(id); zegar(8); ok("sesja zniknęła bez wyniku – błąd zamiast wiecznego czekania", blad()?.reczna == true, a.s)
        sesja(-1); a.wynik(id, PackageInstaller.STATUS_FAILURE, "x"); ok("po ponownym uruchomieniu aplikacji wynik jest przyjmowany", blad()?.kod == "x", a.s); ok("adres pliku do przeglądarki", a.wPrzegladarce(w).dataString == "http://127.0.0.1:1/x.apk")
        println("niezaliczone: $zle"); assertTrue("$zle", zle == 0) }
}
