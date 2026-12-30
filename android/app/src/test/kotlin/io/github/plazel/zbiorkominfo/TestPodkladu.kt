package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.cos
import kotlin.math.sin

/** Podkład mapek (podgląd kursu w mSIP, Home, mKomputer) i pole minut przypomnienia. */
@RunWith(RobolectricTestRunner::class)
class TestPodkladu {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    /** nowy kadr zawsze mieści pojazd z zapasem – inaczej wyznacza się w kółko i podkład nigdy się nie wczyta */
    @Test fun kadr() { var dawniej = 0; for (h in listOf(70f, 110f, 190f)) for (w in listOf(320f, 440f)) for (r in listOf(.0005, .003, .01, .05)) for (kat in 0 until 360 step 5) { val a = Math.toRadians(kat.toDouble()); val la = 54.35; val lo = 18.6
            val l = (1..3).map { Stop("$it", "P$it", "", la + r * it * cos(a), lo + r * it * sin(a) / .58, "gda", false) }; val g = kadrKursu(la, lo, l, w, h, false)
            assertFalse("h=$h w=$w r=$r kąt=$kat", pozaKadrem(g, la, lo)); if (g.y(la) !in 26f..h - 26) dawniej++ }
        assertTrue("dawny zapas 26 dp zapętlał się – test to wykrywa", dawniej > 0) }

    /** osiem wątków naraz przy pustej pamięci; pierwsze zapytania serwer odrzuca */
    @Test fun kafelki() { val adresow = AtomicInteger(); val kaf = AtomicInteger(); val srv = ServerSocket(0); val u = "http://127.0.0.1:${srv.localPort}"; var zly = true
        kotlin.concurrent.thread(isDaemon = true) { while (true) { val g = runCatching { srv.accept() }.getOrNull() ?: break; kotlin.concurrent.thread { g.use { val we = it.getInputStream().bufferedReader(); val co = we.readLine() ?: return@use; while (!we.readLine().isNullOrEmpty()) Unit
            val (kod, b) = if ("/planet" in co) { adresow.incrementAndGet(); Thread.sleep(60); 200 to """{"tiles":["$u/k/{z}/{x}/{y}"]}""" } else { kaf.incrementAndGet(); Thread.sleep(40); (if (zly) 503 else 200) to "" }
            it.getOutputStream().write("HTTP/1.1 $kod OK\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b".toByteArray()) } } } }
        val dir = File.createTempFile("kaf", "").apply { delete() }; val p = Executors.newFixedThreadPool(8); fun runda() = (0 until 16).map { i -> p.submit<Kafelki.Kaf?> { Kafelki(dir, u).kafelek(14, 100 + i % 4, 200) } }.map { it.get() }
        try { assertTrue(runda().all { it == null }); zly = false; kaf.set(0); assertTrue("po powrocie serwera wszystkie", runda().all { it != null }); assertEquals("adres pobrany raz", 1, adresow.get()); assertEquals("każdy kafelek raz", 4, kaf.get()); assertTrue(dir.list()!!.none { it.startsWith("nowy") })
            File(dir, "adres").writeText(""); File(dir, "14-100-200").delete(); assertNotNull("pusty plik adresu nie blokuje mapy", Kafelki(dir, u).kafelek(14, 100, 200)) } finally { p.shutdown(); srv.close(); dir.deleteRecursively() } }

    @Test fun minuty() { Slowa.telefon = "pl"; var v: Int? = 0; c.setContent { Styl(false) { Column { PoleMinut(5, 22) { v = it } } } }; c.waitForIdle(); assertEquals(5, v); val pole = c.onNode(hasSetTextAction())
        c.onNodeWithContentDescription("Więcej minut").performClick(); c.waitForIdle(); assertEquals(6, v); c.onNodeWithContentDescription("Mniej minut").performClick(); c.waitForIdle(); assertEquals(5, v)
        pole.performTextReplacement("17"); c.waitForIdle(); assertEquals(17, v); pole.performTextReplacement("1a2"); c.waitForIdle(); assertEquals(12, v)
        for (x in listOf("23", "", "0")) { pole.performTextReplacement(x); c.waitForIdle(); assertNull(x, v); c.onNodeWithText("Podaj liczbę minut od 1 do 22.").assertExists() }
        c.onNodeWithContentDescription("Więcej minut").performClick(); c.waitForIdle(); assertEquals(1, v)
        // przytrzymanie zmienia dalej samo i zatrzymuje się na największej wartości
        c.mainClock.autoAdvance = false; c.onNodeWithContentDescription("Więcej minut").performTouchInput { down(center) }; c.mainClock.advanceTimeBy(1000); assertTrue("$v", v!! in 4..12); c.mainClock.advanceTimeBy(6000); c.onNodeWithContentDescription("Więcej minut").performTouchInput { up() }; c.mainClock.advanceTimeBy(500); assertEquals(22, v) }
}
