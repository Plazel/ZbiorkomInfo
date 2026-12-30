package io.github.plazel.zbiorkominfo

import android.content.Context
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
        srv.close(); println("niezaliczone: $zle"); assertTrue("$zle", zle == 0) } }
