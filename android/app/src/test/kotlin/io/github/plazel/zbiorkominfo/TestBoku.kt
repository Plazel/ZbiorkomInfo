package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tablet: pasek z boku nigdy się nie przewija (nadmiar pod „Więcej”), tablice odjazdów tej samej wielkości co reszta aplikacji; konto kierowcy bez mKomputera. Serwery jak w TestKontaApki, zrzuty z -Pzrzuty. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestBoku {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private lateinit var s: Stan
    private fun czekaj(ms: Long = 600) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun az(ms: Long = 30000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(100); return f() }
    private fun zdj(n: String) { val kat = System.getProperty("zi.zrzuty") ?: return; czekaj(600); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "bok_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun przyciski(t: String) = c.onAllNodes(hasText(t) and hasClickAction()).fetchSemanticsNodes()

    private fun proba(o: String, nazwa: String, wiecej: Boolean) { RuntimeEnvironment.setQualifiers(o); BEZ_MAPY = true; Slowa.telefon = "pl"; Feeds.RELAY = false; ADRES_KAFELKOW = "http://127.0.0.1:8770"
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Skala { Powloka(s) } } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); czekaj()
        // konto kierowcy: mKomputera nie ma, za to są zwykłe sekcje
        val q = proba(); var w: Boolean? = null; s.zakres.launch { w = s.konta.zaloguj(q("kier"), q("kierH")) }; assertTrue("zalogowany", az { w != null } && w == true); s.nerdy = true; czekaj(1000)
        assertFalse("bez mKomputera", s.jest(Sekcja.MKOMPUTER)); assertTrue(listOf(Sekcja.MSIP, Sekcja.ODJAZDY, Sekcja.POLACZENIA).all(s::jest)); assertNull(s.miastoStale)
        val l = naBoku(s).map { it.tytul }; val rama = c.onRoot().fetchSemanticsNode().boundsInRoot
        fun naPasku() = l.filter { przyciski(it).isNotEmpty() }
        val p = naPasku(); println("BOK $o: na pasku $p, reszta ${l - p.toSet()}"); zdj(nazwa)
        fun calosc(t: List<String>) { val r = t.map { przyciski(it).single().boundsInRoot }.sortedBy { it.top }; r.forEach { assertTrue("$it w $rama", it.top >= 0 && it.bottom <= rama.bottom + .5f) }; r.zipWithNext { a, b -> assertTrue("nie nachodzą", b.top >= a.bottom - .5f) } }
        assertEquals("Więcej", wiecej, przyciski("Więcej").isNotEmpty()); calosc(p + if (wiecej) listOf("Więcej") else emptyList()); assertTrue("pasek się nie przewija", c.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("Rozkłady") and hasClickAction())).fetchSemanticsNodes().isEmpty())
        if (wiecej) { fun klik(t: String) { c.onNode(hasText(t) and hasClickAction()).performClick(); czekaj() }
            val reszta = l - p.toSet(); assertTrue("ustawienia w Więcej", "Ustawienia" in reszta && reszta.size >= 2)
            klik("Więcej"); assertTrue(s.wiecej); assertEquals("wszystko dostępne", l, naPasku()); zdj("${nazwa}_wiecej"); val pasek = przyciski("Rozkłady").single().boundsInRoot; reszta.forEach { val b = przyciski(it).single().boundsInRoot; assertTrue("obok paska, na ekranie", b.left >= pasek.right - 3 && b.bottom <= rama.bottom && b.top >= 0) }
            klik("Więcej"); assertFalse("drugie dotknięcie chowa", s.wiecej); assertEquals(p, naPasku()); klik("Więcej"); c.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj(); assertFalse("cofnięcie chowa", s.wiecej)
            klik("Więcej"); c.onRoot().performTouchInput { click(Offset(width * .8f, height * .1f)) }; czekaj(); assertFalse("dotknięcie obok chowa", s.wiecej); assertEquals(Sekcja.HOME, s.nav.sekcja)
            val x = s.sekcje.first { it.tytul in reszta }; klik("Więcej"); klik(x.tytul); assertEquals("sekcja z panelu", x, s.nav.sekcja); assertFalse(s.wiecej); klik("Więcej"); klik("Mapa"); assertEquals(Sekcja.MAPA, s.nav.sekcja); assertFalse("wybór z paska chowa panel", s.wiecej)
            klik("Więcej"); klik("Ustawienia"); assertEquals(Ekran.Ustawienia(), s.nav.okno); s.nav.okno = null; czekaj() }
        // tablice: wiersz tej samej wielkości co na telefonie – bez powiększania samej listy
        s.wybranyDoOdjazdow = StopSel("Chałubińskiego", "gda"); s.nav.wybierz(Sekcja.ODJAZDY); assertTrue("dwie tablice", az { c.onAllNodesWithText("Chałubińskiego 01, 03").fetchSemanticsNodes().isNotEmpty() }); czekaj(1200); zdj("${nazwa}_odjazdy")
        s.msipPrzystanek = StopSel("Chałubińskiego", "gda"); s.nav.wybierz(Sekcja.MSIP); czekaj(4000); zdj("${nazwa}_msip"); s.konta.wyloguj(); czekaj(300) }

    @Test fun tablet() = proba("w1102dp-h689dp-hdpi", "tablet", true)
    @Test fun duzy() = proba("w1280dp-h1000dp-mdpi", "duzy", false)
    @Test fun telefonWPoziomie() = proba("w800dp-h360dp-xhdpi", "poziom", true)

    /** mKomputer po wyłączeniu ustawień w Zarządzaniu: dawne zakazy i wartości administratora nie ograniczają kierowcy */
    @Test fun odblokowany() { val o = com.google.gson.JsonParser.parseString("""{"voice":"m","en":false,"l2":"de","awr":[{"id":"a","c":"gda","r":"x","ps":["1"],"on":true}],"perm":{"ann":false,"spec":false,"mic":false,"free":false,"voice":false,"city":false,"cityId":"gdy"}}""").asJsonObject
        val w = com.google.gson.JsonParser.parseString("""{"voice":{"v":"f","base":null},"en":{"v":"true"},"l2":{"v":"cs"}}""").asJsonObject; val u = MkUstawienia(o, w)
        assertTrue(u.ann && u.spec && u.mic && u.free && u.voice && u.city); assertNull(u.cityId); assertTrue(u.trasy.isEmpty()); assertEquals("f", u.wybor("voice", w, "f")); assertTrue(u.en); assertEquals("cs", u.l2)
        MK_ADM = true; try { val a = MkUstawienia(o, w); assertFalse(a.ann || a.spec || a.mic || a.free || a.voice || a.city || a.en); assertEquals("gdy", a.cityId); assertEquals(1, a.trasy.size); assertEquals("m", a.wybor("voice", w, "f")); assertEquals("de", a.l2) } finally { MK_ADM = false } }
}
