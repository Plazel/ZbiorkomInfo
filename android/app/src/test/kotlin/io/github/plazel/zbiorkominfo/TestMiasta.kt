package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Telefon w innym mieście niż wybrane: pytanie, odmowa na dobę, „Zawsze…”, ustawienie, wybór ręczny. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestMiasta {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun inneMiasto() {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false; val q = s.inneMiasto
        fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        fun az(co: String, ms: Long = 30000, f: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!f()) { assertTrue("za długo: $co", System.currentTimeMillis() < k); czekaj(60) } }
        fun tu(la: Double, lo: Double) { var g = false; s.zakres.launch { q.jest(Polozenie(la, lo, 20f, System.currentTimeMillis())); g = true }; az("położenie") { g }; czekaj(200) }
        val gda = 54.3520 to 18.6466; val krk = 50.0614 to 19.9366; val waw = 52.2297 to 21.0122; val sop = 54.4418 to 18.5601
        az("miasto") { s.miasto != null }; czekaj()

        tu(gda.first, gda.second); assertEquals("w wybranym mieście bez pytania", null, q.pytanie)
        tu(54.0, 23.0); assertEquals("daleko od każdego miasta – bez pytania", null, q.pytanie)
        s.nav.wybierz(Sekcja.ROZKLADY); czekaj(); tu(krk.first, krk.second); assertEquals("krk", q.pytanie); c.onNode(hasText("Zmienić miasto?")).assertExists(); c.onNode(hasText("Kraków")).assertExists(); c.onNode(hasText("Gdańsk")).assertExists()
        c.onNode(hasText("Nie zmieniaj") and hasClickAction()).performClick(); czekaj(); assertEquals(null, q.pytanie); assertEquals("gda", s.kod); tu(krk.first, krk.second); assertEquals("po odmowie bez ponownego pytania", null, q.pytanie)
        tu(waw.first, waw.second); assertEquals("inne miasto – nowe pytanie", "waw", q.pytanie); c.onNode(hasText("Zmień miasto") and hasClickAction()).performClick(); az("Warszawa") { s.miasto?.kod == "waw" }; czekaj(); assertEquals("zostaje ta sama sekcja", Sekcja.ROZKLADY, s.nav.sekcja); assertEquals("samo „Zmień” nie zmienia ustawienia", InneMiasto.PYTAJ, s.miastoAuto)
        println("  ok pytanie, odmowa, zmiana")

        tu(gda.first, gda.second); assertEquals("gda", q.pytanie); c.onNode(hasText("Zawsze zmieniaj automatycznie")).performClick(); czekaj(200); c.onNode(hasText("Zmień miasto") and hasClickAction()).performClick(); az("Gdańsk") { s.miasto?.kod == "gda" }; assertEquals(InneMiasto.ZAWSZE, s.miastoAuto); czekaj()
        tu(sop.first, sop.second); az("Sopot od razu") { s.kod == "sop" }; assertEquals(null, q.pytanie); az("Sopot") { s.miasto?.kod == "sop" }; czekaj(); println("  ok zawsze")
        // miasto wybrane ręcznie: telefon jest nadal gdzie indziej, ale wybór użytkownika zostaje
        s.nav.ustawienia(Dzial.MIASTO); czekaj(); c.onNode(hasText("Zmieniaj zawsze")).assertExists(); przewinDo(c, hasText("Kraków"), ::czekaj); c.onNode(hasText("Kraków") and hasClickAction()).performClick(); az("Kraków") { s.miasto?.kod == "krk" }; tu(sop.first, sop.second); czekaj(); assertEquals("ręczny wybór zostaje", "krk", s.kod)
        tu(krk.first, krk.second); tu(waw.first, waw.second); az("Warszawa sama") { s.kod == "waw" }; az("dane") { s.miasto?.kod == "waw" }; println("  ok wybór ręczny")

        s.nav.ustawienia(Dzial.MIASTO); czekaj(); c.onNode(hasText("Nie zmieniaj")).performClick(); czekaj(200); assertEquals(InneMiasto.NIE, s.miastoAuto); tu(krk.first, krk.second); assertEquals("waw", s.kod); assertEquals(null, q.pytanie)
        s.miastoAuto = InneMiasto.PYTAJ; val m = s.miasto!!; val t = m.clock.nowM(); val kurs = m.bo.around(StopSel("Centrum", "waw"), t, t + 300).firstOrNull { it.run != null }?.run; if (kurs != null) { s.msip(m, kurs); czekaj(); tu(krk.first, krk.second); assertEquals("w trakcie jazdy bez pytania", null, q.pytanie); s.jazda.koniec() }; println("  ok ustawienie, jazda: ${kurs != null}")
        assertTrue("zapisane", Stan(app, s.baza, konta0 = { kontaTestowe(it) }).miastoAuto == InneMiasto.PYTAJ)
    }
}
