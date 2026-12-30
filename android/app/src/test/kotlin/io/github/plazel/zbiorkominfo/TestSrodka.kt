package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Wyszukiwanie przystanku i komunikaty zamiast treści stoją na środku ekranu (Odjazdy, Home, mSIP); panel „Linie” na mapie: nagłówek kategorii zaznacza i odznacza jej linie. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestSrodka {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun srodek() {
        val kat = System.getProperty("zi.zrzuty") ?: return; val okno = System.getProperty("zi.okno")?.ifEmpty { null } ?: "w390dp-h844dp-xhdpi"; val ciemny = System.getProperty("zi.motyw") == "ciemny"; RuntimeEnvironment.setQualifiers(okno); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "km").commit(); org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        org.robolectric.Shadows.shadowOf(app.getSystemService(android.location.LocationManager::class.java)).apply { setProviderEnabled("gps", true); setProviderEnabled("network", true) }
        val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); c.setContent { Styl(ciemny) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(15) } }
        fun az(co: String, ms: Long = 30000, f: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!f()) { assertTrue("za długo: $co", System.currentTimeMillis() < k); czekaj(60) } }
        fun zrzut(n: String) { val x = c.onAllNodes(isRoot()); x[x.fetchSemanticsNodes().size - 1].captureRoboImage(File(kat, "sr_${okno.take(6)}${if (ciemny) "c" else ""}_$n.png").path) }
        val g = app.resources.displayMetrics.density; fun wys() = c.onAllNodes(isRoot())[0].fetchSemanticsNode().size.height / g
        /** środek napisu względem środka wolnego miejsca (ekran bez paska sekcji); kółko jest ~62 dp nad napisem, więc cała grupa ma środek ok. 31 dp wyżej niż napis */
        fun odchylenie(t: String, nad: Float, gora: Float = 0f, dol: Float = if (okno.startsWith("w390")) 64f else 0f): Float { val b = c.onNode(hasText(t)).fetchSemanticsNode().boundsInRoot; val y = (b.top + b.bottom) / 2 / g - nad; return y - (gora + wys() - dol) / 2 }
        az("miasto") { s.miasto != null }; val m = s.miasto!!; val szuka = "Trwa wyszukiwanie najbliższego przystanku"
        az("Home szuka") { c.onAllNodes(hasText(szuka)).fetchSemanticsNodes().isNotEmpty() }; czekaj(300); zrzut("home"); var o = odchylenie(szuka, 31f); println("  Home: odchylenie od środka ${"%.0f".format(o)} dp"); assertTrue("Home: $o", kotlin.math.abs(o) < 14)
        s.nav.wybierz(Sekcja.ODJAZDY); az("Odjazdy szukają") { c.onAllNodes(hasText(szuka)).fetchSemanticsNodes().isNotEmpty() && s.nav.sekcja == Sekcja.ODJAZDY }; czekaj(700); zrzut("odjazdy"); o = odchylenie(szuka, 31f); println("  Odjazdy: odchylenie ${"%.0f".format(o)} dp"); assertTrue("Odjazdy: $o", kotlin.math.abs(o) < 14)
        s.nav.wybierz(Sekcja.MSIP); az("mSIP") { c.onAllNodes(hasText("Trwa ustalanie położenia")).fetchSemanticsNodes().isNotEmpty() }; czekaj(700); zrzut("msip"); o = odchylenie("Trwa ustalanie położenia", 31f, 56f); println("  mSIP: odchylenie ${"%.0f".format(o)} dp"); assertTrue("mSIP: $o", kotlin.math.abs(o) < 14)
        s.nav.wybierz(Sekcja.ROZKLADY); s.nav.idz(Ekran.Linia("nie_ma")); czekaj(900); zrzut("brak"); c.onNode(hasText("Nie znaleziono linii")).assertExists(); s.nav.odNowa()

        // panel „Linie”: bez przycisków kosza i ✓; cały wiersz nagłówka włącza i wyłącza kategorię
        s.nav.wybierz(Sekcja.MAPA); val sek = m.sekcje.first { it.lines.size > 2 }; val ids = sek.lines.map { it.id }; az("panel linii") { c.onAllNodes(hasText(sek.name)).fetchSemanticsNodes().isNotEmpty() }; czekaj(600); if (okno.startsWith("w390")) { c.onNode(hasText("Linie")).performTouchInput { swipeUp(startY = centerY, endY = centerY - 800f, durationMillis = 300) }; czekaj(900) }
        c.onAllNodes(hasContentDescription("Zaznacz wszystkie")).assertCountEquals(0); zrzut("linie0"); val n = { c.onNode(hasText(sek.name) and hasClickAction()) }; assertTrue("wysokość dotyku", n().fetchSemanticsNode().size.height / g >= 44f)
        n().performTouchInput { click(centerRight - androidx.compose.ui.geometry.Offset(12f, 0f)) }; czekaj(); assertEquals("zaznaczone", ids.toSet(), s.mapa.linie.toSet()); assertEquals(true, n().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected)); zrzut("linie1")
        // jedna linia odznaczona – nagłówek najpierw dopełnia kategorię
        s.mapa.linie = s.mapa.linie - ids[0]; czekaj(200); n().performClick(); czekaj(200); assertEquals("dopełnione", ids.toSet(), s.mapa.linie.toSet()); n().performClick(); czekaj(200); assertEquals("odznaczone", emptyList<String>(), s.mapa.linie); println("  ok nagłówek kategorii „${sek.name}”, linii ${ids.size}; wszystko dobrze")
    }
}
