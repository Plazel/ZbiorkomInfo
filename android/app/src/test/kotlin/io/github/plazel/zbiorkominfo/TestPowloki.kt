package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** Szuflada (gest, uchwyt, cofanie) i droga cofania między sekcjami. Serwer jak w Zrzuty.kt; -Pzrzuty musi być podane (inaczej test nic nie robi). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPowloki {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun gestyICofanie() {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); val sz = s.szuflada
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        fun wstecz() { c.activity.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj() }
        val t0 = System.currentTimeMillis(); while (s.miasto == null && System.currentTimeMillis() - t0 < 30000) czekaj(100); val m = s.miasto!!; czekaj()
        fun ruch(x0: Float, x1: Float, y: Float = .3f) { c.onRoot().performTouchInput { swipe(Offset(width * x0, height * y), Offset(width * x1, height * y), 180) }; czekaj() }
        ruch(.3f, .9f); assertTrue("ruch w prawo wysuwa szufladę", sz.otwarta); assertEquals(1f, sz.x.value, .01f)
        ruch(.7f, .1f, .7f); assertTrue("ruch w lewo ją chowa", !sz.otwarta); assertEquals(0f, sz.x.value, .01f)
        c.onRoot().performTouchInput { swipe(Offset(width * .5f, height * .7f), Offset(width * .5f, height * .3f), 180) }; czekaj(); assertTrue("przewijanie listy jej nie rusza", !sz.otwarta && sz.x.value == 0f)
        c.onNodeWithContentDescriptionOrClick("Otwórz menu"); czekaj(); assertTrue("uchwyt", sz.otwarta); wstecz(); assertTrue("cofnięcie chowa", !sz.otwarta)
        sz.otwarta = true; czekaj(); c.onRoot().performTouchInput { click(Offset(width * .97f, height * .5f)) }; czekaj(); assertTrue("dotknięcie obok chowa", !sz.otwarta)
        s.nav.wybierz(Sekcja.MAPA); czekaj(); c.onRoot().performTouchInput { swipe(Offset(4f, height * .5f), Offset(width * .8f, height * .5f), 180) }; czekaj(); assertTrue("na mapie: od uchwytu przy krawędzi", sz.otwarta); wstecz()
        // droga cofania: linia → mapa linii → przystanek → z powrotem tą samą drogą
        val r = m.poNumerze("3")!!; val st = StopSel(r.sn[2], "gda"); s.nav.odNowa(); assertEquals("zaczyna się od Home", Sekcja.HOME, s.nav.sekcja); s.nav.wybierz(Sekcja.ROZKLADY); s.nav.idz(Ekran.Linia(r.id)); s.mapaLinii(listOf(r.id)); czekaj(); assertEquals(Sekcja.MAPA, s.nav.sekcja)
        s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(st)); czekaj(); assertEquals(Ekran.Przystanek(st), s.nav.ekran)
        wstecz(); assertEquals("z przystanku na mapę", Sekcja.MAPA, s.nav.sekcja); wstecz(); assertEquals("z mapy do linii", Ekran.Linia(r.id), s.nav.ekran); assertEquals(Sekcja.ROZKLADY, s.nav.sekcja); wstecz(); assertEquals(null, s.nav.ekran); assertEquals(Sekcja.ROZKLADY, s.nav.sekcja); wstecz(); assertEquals("z sekcji na ekran startowy", Sekcja.HOME, s.nav.sekcja); assertTrue("dalej wychodzi z aplikacji", !s.nav.mozeWstecz)
        // tablica przystanku na mapie: cofnięcie ją zamyka, mapa zostaje
        s.nav.wybierz(Sekcja.MAPA); s.mapa.przystanek = st; czekaj(); wstecz(); assertEquals(null, s.mapa.przystanek); assertEquals(Sekcja.MAPA, s.nav.sekcja); wstecz(); assertEquals(Sekcja.HOME, s.nav.sekcja)
        // Home: dotknięty zespół trafia na tablicę i mapka się do niego przybliża, dotknięty słupek – tylko jego odjazdy, puste miejsce nic nie robi; tablica ma zawsze tę samą wysokość
        s.okolica(m, "Brama Wyżynna"); czekaj(1500); val q = s.okolica; val mapka = c.onNodeWithContentDescription("Mapa okolicy"); val r0 = mapka.fetchSemanticsNode().boundsInRoot; val w = r0.width / 2; val h = r0.height / 2; fun wz(b: StopSel?) = q.warstwa(b, w, h, false) { it.length * 6f }!!
        val o = wz(null); println("  ok zespoły na mapce: " + o.znaki.joinToString { it.st.name + it.rodzaje }); assertTrue("wszystkie zespoły w promieniu 300 m, każdy raz", o.znaki.map { it.st } == q.l!!.filter { it.second <= PROMIEN }.map { it.first }); fun nachodza(l: WarstwaMapki) = l.znaki.indices.sumOf { a -> (0 until a).count { b -> val x = l.srodek(l.znaki[a]); val y = l.srodek(l.znaki[b]); Math.abs(x.x - y.x) < (l.znaki[a].w + l.znaki[b].w) / 2 && Math.abs(x.y - y.y) < 20 } }
        assertEquals("znaki się nie nakładają", 0, nachodza(o)); val inny = o.znaki.first { it.st != q.l!![0].first }; val pr = o.srodek(inny); val wolne = (2..18).flatMap { x -> (2..18).map { y -> Offset(w * x / 20, h * y / 20) } }.maxByOrNull { a -> o.znaki.minOf { (o.srodek(it) - a).getDistance() } }!!
        mapka.performTouchInput { click(wolne * density) }; czekaj(); assertEquals("puste miejsce", Sekcja.HOME, s.nav.sekcja); assertEquals(null, q.blisko); mapka.performTouchInput { click(pr * density) }; czekaj(1200); assertEquals("dotknięty zespół na tablicy", inny.st, q.wybrany); assertEquals("mapka przybliżona", inny.st, q.blisko); assertEquals("wysokość tablicy bez zmian", r0.top, mapka.fetchSemanticsNode().boundsInRoot.top, .5f)
        val b = wz(inny.st); assertEquals("słupki się nie nakładają", 0, nachodza(b)); assertTrue("bliżej", b.g.z > o.g.z); assertEquals("wszystkie słupki zespołu", q.slupki.count { it.st == inny.st }, b.znaki.count { it.st == inny.st }); val sl = b.znaki.first { it.st == inny.st && it.s!!.nr != null }; mapka.performTouchInput { click(b.srodek(sl) * density) }; czekaj(1200); assertEquals("dotknięty słupek", sl.s!!.nr, q.nr); assertEquals(r0.top, mapka.fetchSemanticsNode().boundsInRoot.top, .5f)
        wstecz(); assertEquals("cofnięcie oddala", null, q.blisko); assertEquals(inny.st, q.wybrany); c.onNodeWithContentDescription("Najbliższy przystanek").performClick(); czekaj(); assertEquals(null, q.wybrany)
        c.onNodeWithContentDescriptionOrClick("Wszystkie odjazdy z przystanku"); czekaj(); assertEquals(Ekran.Przystanek(q.l!![0].first), s.nav.ekran); wstecz(); assertEquals(null, s.nav.ekran)
        // „Więcej”: okno na środku ekranu, nie szuflada; Aktualności są tylko tam
        c.onNode(hasText("Więcej")).performClick(); czekaj(); assertTrue("Więcej", s.wiecej && !sz.otwarta); if (Sekcja.AKTUALNOSCI in s.sekcje) { c.onNode(hasText("Aktualności")).performClick(); czekaj(); assertTrue(!s.wiecej); assertEquals(Sekcja.AKTUALNOSCI, s.nav.sekcja); wstecz(); assertEquals(Sekcja.HOME, s.nav.sekcja) } else { s.wiecej = false; czekaj() }
        sz.otwarta = true; czekaj(); assertEquals(0, c.onAllNodes(hasText("Aktualności")).fetchSemanticsNodes().size); val dol = c.onNode(hasText("Wersja web")).fetchSemanticsNode().boundsInRoot; assertTrue("„Wersja web” na samym dole", dol.bottom > c.onRoot().fetchSemanticsNode().boundsInRoot.bottom - 60); assertEquals(0, c.onAllNodes(hasText("Aktualizacja aplikacji")).fetchSemanticsNodes().size)
        val kon = c.onNodeWithContentDescription("Zaloguj się").fetchSemanticsNode().boundsInRoot; val nazwa = c.onNode(hasText("ZbiorkomInfo")).fetchSemanticsNode().boundsInRoot; assertTrue("konto w wierszu logo, z prawej", kon.top < nazwa.center.y && kon.bottom > nazwa.center.y && kon.left > nazwa.left + 100); wstecz()
        // przeciągnięcie po dolnym pasku: kolejne sekcje, bez szuflady
        val pas = s.sekcje.filter { it.pasek }; fun pasek(od: Float, dokad: Float) { c.onRoot().performTouchInput { swipe(Offset(width * od, height - 30f), Offset(width * dokad, height - 30f), 250) }; czekaj() }
        pasek(.1f, .22f); assertTrue("bez szuflady", !sz.otwarta); assertEquals("następna sekcja", pas[1], s.nav.sekcja); pasek(.3f, .42f); assertEquals(pas[2], s.nav.sekcja); pasek(.5f, .38f); assertEquals("i z powrotem", pas[1], s.nav.sekcja); pasek(.05f, .95f); assertEquals("dalej niż ostatnia się nie da", pas.last(), s.nav.sekcja); s.nav.odNowa(); czekaj()
        s.start = Sekcja.ODJAZDY.name; s.nav.odNowa(); czekaj(); assertEquals(Sekcja.ODJAZDY, s.nav.sekcja); s.nav.wybierz(Sekcja.HOME); czekaj(); wstecz(); assertEquals(Sekcja.ODJAZDY, s.nav.sekcja); assertTrue(!s.nav.mozeWstecz); s.start = Sekcja.HOME.name
        println("TestPowloki: wszystko dobrze")
    }
    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithContentDescriptionOrClick(t: String) = onNode(SemanticsMatcher("onClick $t") { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == t }).performClick()
}
