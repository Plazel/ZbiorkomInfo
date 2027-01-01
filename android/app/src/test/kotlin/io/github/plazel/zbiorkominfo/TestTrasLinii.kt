package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Panel „Linie” na mapie: numer linii w nagłówku pokazuje i chowa jej ustawienia trasy, a panel zostaje taki, jaki był. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestTrasLinii {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private lateinit var s: Stan
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun az(ms: Long = 30000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(100); return f() }
    private fun zdj(n: String) { val kat = System.getProperty("zi.zrzuty") ?: return; czekaj(300); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "trasy_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun jest(t: String) = c.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun numer(t: String) = c.onNode(hasContentDescription("Wybierz trasę: $t", substring = true) and hasClickAction())
    private fun gora() = c.onNodeWithContentDescription("Odznacz linie").fetchSemanticsNode().boundsInRoot.top

    private fun proba(o: String, nazwa: String) { RuntimeEnvironment.setQualifiers(o); BEZ_MAPY = true; Slowa.telefon = "pl"; Feeds.RELAY = false; val bok = o.startsWith("w1280")
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(true) { Powloka(s) } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); val m = s.miasto!!; m.mapa
        fun id(n: String) = m.ix.routes.first { it.n == n && inCity(it, "gda") }.id
        val a = id("108"); val b = id("6")
        s.mapaLinii(listOf(a)); czekaj(2000); zdj("${nazwa}_0"); assertTrue("nagłówek", az { c.onAllNodes(hasContentDescription("Wybierz trasę", substring = true)).fetchSemanticsNodes().isNotEmpty() }); czekaj(); assertFalse("na początku schowane", jest("Oba kierunki")); val dol = gora()
        // jedna linia: pierwsze dotknięcie podnosi zwinięty panel i pokazuje ustawienia, następne chowa same ustawienia
        numer("").performClick(); czekaj(900); assertTrue(jest("Oba kierunki")); assertTrue(jest("Wariant")); val wysoko = gora(); if (!bok) assertTrue("$wysoko $dol", wysoko < dol - 100); zdj("${nazwa}_1")
        c.onNodeWithText("Kurs do: Dworzec Główny").performClick(); czekaj(); assertEquals(0, s.mapa.trasa(a).wariant)
        numer("").performClick(); czekaj(900); assertFalse("schowane", jest("Oba kierunki")); assertEquals("panel bez zmian", wysoko, gora(), .5f); assertEquals("wybór zostaje", 0, s.mapa.trasa(a).wariant); zdj("${nazwa}_2")
        // kilka linii: każda ma własny wybór
        s.mapa.linie = listOf(a, b); czekaj(); assertFalse(jest("Oba kierunki")); numer("6").performClick(); czekaj(900); assertEquals(b, s.mapa.otwarta); assertTrue(jest("Oba kierunki")); zdj("${nazwa}_3"); val kier = m.ix.byId[b]!!.ends.first()
        c.onAllNodes(hasText(kier) and hasClickAction()).onFirst().performClick(); czekaj(); assertNotNull(s.mapa.trasa(b).kierunek); assertEquals("druga linia bez zmian", WybranaTrasa(0, null), s.mapa.trasa(a))
        numer("108").performClick(); czekaj(900); assertEquals(a, s.mapa.otwarta); assertTrue(jest("Kurs do: Dworzec Główny")); numer("108").performClick(); czekaj(900); assertNull(s.mapa.otwarta); assertFalse(jest("Oba kierunki")); assertEquals(wysoko, gora(), 6f)
        // odznaczona linia traci wybór
        s.mapa.otwarta = b; s.mapa.linie = listOf(a); czekaj(); assertNull(s.mapa.otwarta); assertEquals(setOf(a), s.mapa.trasy.keys)
        s.mapa.linie = m.ix.routes.filter { it.t == "tram" && inCity(it, "gda") }.map { it.id }; czekaj(900); zdj("${nazwa}_4") }

    @Test fun telefon() = proba("w360dp-h760dp-xhdpi", "tel")
    @Test fun tablet() = proba("w1280dp-h800dp-mdpi", "tablet")
}
