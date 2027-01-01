package io.github.plazel.zbiorkominfo

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Konto w aplikacji na prawdziwym kodzie serwera (node t/android/konta.mjs): ulubione, ustawienia, role, praca bez połączenia. -Pzrzuty musi być podane (inaczej test nic nie robi). */
@RunWith(RobolectricTestRunner::class)
class TestKontaApki { private var zle = 0
    private fun ok(n: String, v: Boolean, x: Any? = "") { if (!v) zle++; println((if (v) "  ok  " else "ŹLE   ") + n + if (v) "" else " – $x") }
    private fun czekaj(ms: Long) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); Thread.sleep(20) } }
    private fun <V> rob(f: suspend () -> V): V { var w: Result<V>? = null; MainScope().launch { w = runCatching { f() } }; while (w == null) czekaj(20); return w!!.getOrThrow() }

    @Test fun konto() { System.getProperty("zi.zrzuty") ?: return; Feeds.RELAY = false; val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val q = proba(); val srv = SerwerKont(SERWER_KONT)
        fun stan(adres: String = SERWER_KONT) = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://127.0.0.1:9/"), konta0 = { kontaTestowe(it, adres) }).also { s -> val t0 = System.currentTimeMillis(); while (s.miasto == null && System.currentTimeMillis() - t0 < 30000) czekaj(50) }
        fun json(t: String) = JsonParser.parseString(t).asJsonObject
        val u1 = Ulubiony("gd3", 0, 4, "Chodowieckiego"); val u2 = Ulubiony("gd6", 1, 2, "Oliwa"); val p1 = StopSel("Oliwa", "gda"); val p2 = StopSel("Opera Bałtycka", "gda")
        // bez konta
        var s = stan(); ok("zaczyna się od Home", s.nav.sekcja == Sekcja.HOME, s.nav.sekcja); s.przelacz(u1); s.przelacz(p1); s.bezWariantow = true; s.motyw = "ciemny"; ok("ulubione bez konta", s.lubi(u1) && s.lubi(p1) && !s.lubi(p2)); s = stan(); ok("ulubione zostają po ponownym uruchomieniu", s.lubi(u1) && s.lubi(p1) && s.bezWariantow)
        // logowanie
        ok("złe hasło", !rob { s.konta.zaloguj(q("login"), "zle") } && s.konta.blad == "Nieprawidłowy login lub hasło.", s.konta.blad); ok("zły kod", !rob { s.konta.zaloguj(null, "zlykod") } && s.konta.blad == "Nieprawidłowy kod.", s.konta.blad)
        ok("logowanie hasłem jednorazowym", rob { s.konta.zaloguj(q("login"), q("tymczasowe")) } && s.konta.konto!!.tymczasowe); val (bl, _) = rob { s.konta.noweHaslo("ab") }; ok("za słabe hasło", bl == "Hasło nie spełnia wymagań.", bl); ok("własne hasło", rob { s.konta.noweHaslo("Dobre-haslo-7") }.first == null && !s.konta.konto!!.tymczasowe)
        czekaj(1500); val ses = srv.zaloguj(q("login"), "Dobre-haslo-7").o!!["session"].asString; var d = srv.dane(ses).o!!
        ok("ulubione z telefonu są na koncie", DaneKonta.rozklady(d, "gda").map { it.id } == listOf("gd3") && DaneKonta.przystanki(d, "gda").map { it.n } == listOf("Oliwa"), d); ok("ustawienia telefonu są na koncie", d["st"].asJsonObject.let { it["ztm.hideVar"].asBoolean && it["ztm.theme"].asString == "dark" }, d)
        // zmiana na stronie
        d = d.deepCopy(); DaneKonta.rozklad(d, "gda", u1, false); DaneKonta.rozklad(d, "gda", u2, true); d["st"].asJsonObject.addProperty("ztm.theme", "light"); d["st"].asJsonObject.addProperty("ztm.nieznane", "x"); d.addProperty("t", System.currentTimeMillis()); srv.zapisz(ses, d); rob { s.konta.odswiez(true) }
        ok("zmiany ze strony widać w aplikacji", !s.lubi(u1) && s.lubi(u2) && s.motyw == "jasny", s.konta.dane); s.przelacz(p2); s.bezZajezdni = true; czekaj(1500); d = srv.dane(ses).o!!; ok("zmiany z aplikacji są na koncie, a nieznane ustawienia zostają", DaneKonta.przystanki(d, "gda").size == 2 && d["st"].asJsonObject.let { it["ztm.hideDepot"].asBoolean && it["ztm.nieznane"].asString == "x" }, d)
        // ponowne uruchomienie, brak połączenia
        s = stan("http://127.0.0.1:9/"); ok("bez połączenia konto działa z pamięci", s.konta.konto != null && s.lubi(u2) && s.lubi(p2)); rob { s.konta.odswiez(true) }; ok("brak połączenia nie wylogowuje", s.konta.konto != null); s.przelacz(p2); czekaj(1500); s = stan("http://127.0.0.1:9/"); ok("zmiana bez połączenia czeka po ponownym uruchomieniu", !s.lubi(p2))
        s = stan(); rob { s.konta.odswiez(true) }; czekaj(800); ok("i trafia na konto po powrocie sieci", DaneKonta.przystanki(srv.dane(ses).o!!, "gda").map { it.n } == listOf("Oliwa"), srv.dane(ses).o)
        // wylogowanie i ponowne logowanie
        s.konta.wyloguj(); czekaj(300); ok("po wylogowaniu – ulubione z telefonu", s.lubi(u1) && !s.lubi(u2) && s.konta.konto == null); s = stan(); ok("wylogowanie zostaje", s.konta.konto == null); rob { s.konta.zaloguj(q("login"), "Dobre-haslo-7") }; czekaj(1200); ok("usunięte na koncie nie wraca", !s.lubi(u1) && s.lubi(u2)); s.konta.wyloguj()
        // role
        ok("administrator", rob { s.konta.zaloguj(q("szef"), q("szefH")) } && s.konta.rola == Rola.ADMIN); s.konta.zmienRole(Rola.KIEROWCA); s.motyw = "ciemny"; s.konta.zmienRole(Rola.UZYTKOWNIK); val m1 = s.motyw; s.konta.zmienRole(Rola.KIEROWCA); ok("ustawienia osobno dla roli", m1 != "ciemny" && s.motyw == "ciemny", m1 + " " + s.motyw); s = stan(); ok("rola zostaje", s.konta.rola == Rola.KIEROWCA && s.konta.akcent != null)
        // komponenty: sekcja wyłączona dla gości i kierowców
        val a = srv.pytaj("PUT", "admin/ustawienia", q("adm"), json("""{"comp":{"guest":["jp"],"driver":["jp","dep"]}}""")); s.nav.wybierz(Sekcja.POLACZENIA); s.start = Sekcja.ODJAZDY.name; rob { s.konta.odswiez(true) }; ok("wyłączone sekcje znikają, a wyłączony widok domyślny zastępuje pierwsza sekcja paska", a.ok && Sekcja.POLACZENIA !in s.sekcje && Sekcja.ODJAZDY !in s.sekcje && s.nav.sekcja == s.uklad.tylko(s::jest).pasek.first() && s.nav.sekcja == Sekcja.HOME && Sekcja.MKOMPUTER !in s.sekcje && Sekcja.MSIP in s.sekcje, "${a.st} ${s.sekcje} ${s.nav.sekcja}"); s.konta.zmienRole(Rola.ADMIN); ok("administrator widzi wszystko", Sekcja.POLACZENIA in s.sekcje); srv.pytaj("PUT", "admin/ustawienia", q("adm"), json("""{"comp":{}}""")); s.start = Sekcja.HOME.name; s.konta.wyloguj()
        // wiadomości administratora: wyłączone w aplikacji, po przywróceniu działają
        val wy = srv.pytaj("POST", "admin/komunikat", q("adm"), json("""{"text":"Próba","to":["${q("idk")}"]}""")); rob { s.konta.zaloguj(q("kier"), q("kierH")) }; rob { s.konta.odswiez(true) }; czekaj(1000); ok("bez wiadomości", wy.ok && s.konta.wiadomosci.isEmpty() && s.konta.nowe == 0 && dodatkowe(s).none { it.ikona == "wiadomosci" }, "${wy.st} ${s.konta.wiadomosci.size}")
        try { WIADOMOSCI_SA = true; rob { s.konta.odswiez(true) }; czekaj(1000); ok("przywrócone wiadomości", s.konta.nowe > 0 && dodatkowe(s).any { it.ikona == "wiadomosci" }, s.konta.wiadomosci.size) } finally { WIADOMOSCI_SA = false }; s.konta.wyloguj()
        // zawieszenie
        rob { s.konta.zaloguj(q("kier"), q("kierH")) }; srv.pytaj("PUT", "admin/konta/" + q("idk"), q("adm"), JsonObject().apply { addProperty("susp", true) }); rob { s.konta.odswiez(true) }; ok("zawieszone konto – wylogowanie z wyjaśnieniem", s.konta.konto == null && s.konta.okno && s.konta.blad == Konta.ZAWIESZONE, s.konta.blad)
        val pl = app.getSharedPreferences("konto", 0).all.keys; ok("po wylogowaniu nie zostaje sesja ani dane konta", pl.none { it in setOf("sesja", "konto", "dane", "czeka") }, pl); println("niezaliczone: $zle"); assertTrue("$zle", zle == 0) }
}
