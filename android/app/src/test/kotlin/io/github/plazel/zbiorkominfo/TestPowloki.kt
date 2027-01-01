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

/** Wyszukiwarka (lupa na pasku), gesty i droga cofania między sekcjami. Serwer jak w Zrzuty.kt; -Pzrzuty musi być podane (inaczej test nic nie robi). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPowloki {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun gestyICofanie() {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); val sz = s.szukanie
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        fun wstecz() { c.activity.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj() }
        val t0 = System.currentTimeMillis(); while (s.miasto == null && System.currentTimeMillis() - t0 < 30000) czekaj(100); val m = s.miasto!!; czekaj()
        fun ruch(x0: Float, x1: Float, y: Float = .3f) { c.onRoot().performTouchInput { swipe(Offset(width * x0, height * y), Offset(width * x1, height * y), 180) }; czekaj() }
        // wyszukiwarka: lupa na środku paska, taka jak sekcje
        val lupa = hasText("Szukaj") and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button); val pole = hasSetTextAction(); val lb = c.onNode(lupa).fetchSemanticsNode().boundsInRoot
        assertEquals("lupa na środku ekranu", c.onRoot().fetchSemanticsNode().boundsInRoot.center.x, lb.center.x, 2f); assertEquals("wysokość jak u sekcji", c.onNode(hasText("Rozkłady") and hasClickAction()).fetchSemanticsNode().boundsInRoot.height, lb.height, .5f)
        c.onNode(lupa).performClick(); czekaj(); assertTrue("otwarta", sz.otwarte); c.onNode(pole).assertIsFocused(); wstecz(); assertTrue("cofnięcie zamyka", !sz.otwarte); c.onAllNodes(pole).assertCountEquals(0)
        c.onNode(lupa).performClick(); czekaj(); c.onRoot().performTouchInput { click(Offset(width * .5f, height * .2f)) }; czekaj(); assertTrue("dotknięcie obok zamyka", !sz.otwarte); assertEquals(null, s.nav.ekran)
        c.onNode(lupa).performClick(); czekaj(); c.onNode(pole).performTextInput("127"); czekaj(1200); val wyn = c.onNode(hasContentDescription("Linia 127:", true) and hasClickAction()); assertTrue("wynik nad polem", wyn.fetchSemanticsNode().boundsInRoot.bottom <= c.onNode(pole).fetchSemanticsNode().boundsInRoot.top + 1); wyn.performClick(); czekaj(); assertEquals("linia z wyszukiwarki", Ekran.Linia(m.poNumerze("127")!!.id), s.nav.ekran); assertEquals(Sekcja.ROZKLADY, s.nav.sekcja); wstecz(); assertEquals(Sekcja.HOME, s.nav.sekcja)
        s.nav.wybierz(Sekcja.ODJAZDY); czekaj(); c.onNode(lupa).performClick(); czekaj(); c.onNode(pole).performTextInput("brama wyz"); czekaj(1200); c.onNode(hasText("Brama Wyżynna") and hasClickAction()).performClick(); czekaj(1500); assertTrue("w Odjazdach – tablica przystanku", c.onAllNodes(hasText("Brama Wyżynna")).fetchSemanticsNodes().isNotEmpty() && c.onAllNodes(pole).fetchSemanticsNodes().isEmpty()); assertEquals(Sekcja.ODJAZDY, s.nav.sekcja); assertEquals(null, s.nav.ekran)
        s.nav.wybierz(Sekcja.POLACZENIA); czekaj(); c.onNode(lupa).assertIsNotEnabled(); c.onNode(lupa).performClick(); czekaj(); assertTrue("w Połączeniach nie działa", !sz.otwarte)
        // ruch palca w bok po wierszu listy nie jest jego dotknięciem
        s.nav.wybierz(Sekcja.ROZKLADY); czekaj(); ruch(.3f, .9f); assertEquals(null, s.nav.ekran); ruch(.9f, .2f); assertEquals(null, s.nav.ekran); s.nav.odNowa(); czekaj()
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
        // „Więcej”: panel nad paskiem z takimi samymi przyciskami, w tych samych pięciu kolumnach (lupa to jedna z nich); Aktualności i ustawienia są tylko tam
        fun ramka(t: String) = c.onNode(hasText(t) and hasClickAction()).fetchSemanticsNode().size
        assertEquals("na pasku trzy sekcje, lupa i Więcej", 3, s.uklad.tylko(s::jest).pasek.size); val p0 = ramka("Rozkłady"); c.onNode(hasText("Więcej")).performClick(); czekaj(); assertTrue("Więcej", s.wiecej); val p1 = ramka("Ustawienia"); assertEquals("wysokość jak na pasku", p0.height, p1.height)
        fun dol(t: String) = c.onNode(hasText(t) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val u = s.uklad.tylko(s::jest); val kol = listOf(dol(u.pasek[0].tytul), dol(u.pasek[1].tytul), c.onRoot().fetchSemanticsNode().boundsInRoot, dol(u.pasek[2].tytul), dol("Więcej")).map { it.center.x }; val wiec = u.wiecej.map { it.tytul } + "Ustawienia"
        wiec.forEachIndexed { i, t -> assertEquals("kolumna $t", kol[i % 5], dol(t).center.x, 2f) }; assertEquals("pięć w rzędzie", (wiec.size + 4) / 5, wiec.map { dol(it).top }.distinct().size); println("  ok Więcej: ${wiec.size} pozycji w kolumnach paska")
        assertTrue("panel tuż nad paskiem", dol("Rozkłady").top - dol("Ustawienia").bottom in 0f..30f); c.onNode(hasText("Więcej")).performClick(); czekaj(); assertTrue("drugie dotknięcie chowa", !s.wiecej && c.onAllNodes(hasText("Ustawienia")).fetchSemanticsNodes().isEmpty()); c.onNode(hasText("Więcej")).performClick(); czekaj(); wstecz(); assertTrue("cofnięcie chowa", !s.wiecej)
        c.onNode(hasText("Więcej")).performClick(); czekaj(); c.onNode(hasText("Ustawienia") and hasClickAction()).performTouchInput { swipeDown(centerY, centerY + 400f, 150) }; czekaj(); assertTrue("przeciągnięcie w dół chowa", !s.wiecej); assertEquals(null, s.nav.okno); c.onNode(hasText("Więcej")).performClick(); czekaj()
        if (Sekcja.AKTUALNOSCI in s.sekcje) { c.onNode(hasText("Aktualności")).performClick(); czekaj(); assertTrue(!s.wiecej); assertEquals(Sekcja.AKTUALNOSCI, s.nav.sekcja); wstecz(); assertEquals(Sekcja.HOME, s.nav.sekcja); c.onNode(hasText("Więcej")).performClick(); czekaj() }
        // ustawienia: bez dolnego paska, przycisk cofania przy nagłówku, dział → lista → sekcja
        c.onNode(hasText("Ustawienia") and hasClickAction()).performClick(); czekaj(); assertEquals(Ekran.Ustawienia(), s.nav.okno); assertEquals("dolny pasek znika", 0, c.onAllNodes(hasText("Więcej")).fetchSemanticsNodes().size)
        ruch(.3f, .9f); assertEquals("ruch w bok nic nie otwiera", Ekran.Ustawienia(), s.nav.okno); c.onNode(hasText("Miasto") and hasClickAction()).performClick(); czekaj(); assertEquals(Ekran.Ustawienia(Dzial.MIASTO), s.nav.okno); c.onNode(hasText("Miasto według położenia")).assertExists(); c.onNodeWithContentDescription("Wstecz").performClick(); czekaj(); assertEquals(Ekran.Ustawienia(), s.nav.okno)
        // podstrony: Dolny pasek w „Wygląd”, Rozkłady w telefonie w „Rozkłady”; cofanie wraca do działu
        for ((dz, pod) in listOf(Dzial.WYGLAD to Dzial.PASEK, Dzial.ROZKLADY to Dzial.PAMIEC)) { c.onAllNodes(hasText(pod.tytul)).assertCountEquals(0); c.onNode(hasText(dz.tytul) and hasClickAction()).performClick(); czekaj(); c.onNode(hasText(pod.tytul) and hasClickAction()).performClick(); czekaj(); assertEquals(Ekran.Ustawienia(pod), s.nav.okno); wstecz(); assertEquals(Ekran.Ustawienia(dz), s.nav.okno); wstecz(); assertEquals(Ekran.Ustawienia(), s.nav.okno) }
        c.onAllNodes(hasText("Dla nerdów")).assertCountEquals(0)   // bez konta nie ma tego działu
        c.onNodeWithContentDescription("Wstecz").performClick(); czekaj(); assertEquals(null, s.nav.okno); assertEquals(Sekcja.HOME, s.nav.sekcja); c.onNode(hasText("Więcej")).assertExists()
        // układ paska: przeciągnięcie uchwytem, granice, zapis
        s.nav.ustawienia(Dzial.PASEK); czekaj(1000); val uch = c.onNodeWithContentDescription("Przenieś: Home", useUnmergedTree = true); uch.performTouchInput { down(center) }; repeat(12) { uch.performTouchInput { moveBy(Offset(0f, 10f * density)) }; czekaj(60) }; uch.performTouchInput { up() }; czekaj(); assertEquals("Home o dwa miejsca niżej", listOf(Sekcja.ROZKLADY, Sekcja.MAPA, Sekcja.HOME), s.uklad.pasek)
        assertEquals(s.uklad.zapis(), UkladPaska.z(app.getSharedPreferences("zi", 0).getString("pasek", "")!!).zapis()); s.ustawUklad(UkladPaska(listOf(Sekcja.MAPA, Sekcja.ODJAZDY), Sekcja.entries - Sekcja.MAPA - Sekcja.ODJAZDY - Sekcja.HOME, listOf(Sekcja.HOME))); assertEquals("ukryta sekcja nie otwiera się na początku", Sekcja.MAPA, s.poczatek); s.nav.okno = null; czekaj(); assertEquals(0, c.onAllNodes(hasText("Połączenia") and hasClickAction()).fetchSemanticsNodes().size)
        val za = UkladPaska.DOMYSLNY.zmieniony(UkladPaska(Sekcja.entries.take(6), emptyList(), emptyList())); assertEquals("najwyżej 3 na pasku", 3, za.pasek.size); assertEquals("nic nie ginie", Sekcja.entries.toSet(), za.grupy.flatten().toSet()); assertEquals("nowa sekcja trafia do „Więcej”", Sekcja.entries.toSet(), UkladPaska.z("HOME|MAPA|").grupy.flatten().toSet()); s.ustawUklad(UkladPaska.DOMYSLNY); s.nav.odNowa(); czekaj()
        // przeciągnięcie po dolnym pasku: kolejne sekcje już w trakcie ruchu
        val pas = s.uklad.tylko(s::jest).pasek; fun pasek(od: Float, dokad: Float) { c.onRoot().performTouchInput { swipe(Offset(width * od, height - 30f), Offset(width * dokad, height - 30f), 250) }; czekaj() }
        pasek(.1f, .22f); assertEquals("następna sekcja", pas[1], s.nav.sekcja); pasek(.3f, .42f); assertEquals(pas[2], s.nav.sekcja); pasek(.68f, .55f); assertEquals("i z powrotem", pas[1], s.nav.sekcja); pasek(.05f, .95f); assertEquals("do końca paska: ostatnia sekcja", pas.last(), s.nav.sekcja); assertTrue("i „Więcej” nad nią", s.wiecej); wstecz(); assertTrue("cofnięcie chowa sam panel", !s.wiecej); assertEquals(pas.last(), s.nav.sekcja); s.nav.odNowa(); czekaj()
        c.onRoot().performTouchInput { down(Offset(width * .1f, height - 30f)); repeat(11) { moveBy(Offset(width * .05f, 0f)); advanceEventTime(30) } }; czekaj(300); assertEquals("sekcja zmienia się przed puszczeniem palca", pas[2], s.nav.sekcja); c.onRoot().performTouchInput { up() }; czekaj(); assertEquals(pas[2], s.nav.sekcja); s.nav.odNowa(); czekaj()
        // dalej jest „Więcej”: panel otwiera się pod palcem, powrót palca go chowa, puszczenie zostawia otwarty; z otwartego panelu palec wraca do sekcji
        fun palec(od: Float, o: Float) { c.onRoot().performTouchInput { down(Offset(width * od, height - 30f)); repeat(12) { moveBy(Offset(width * o / 12, 0f)); advanceEventTime(30) } }; czekaj(300) }; fun pusc() { c.onRoot().performTouchInput { up() }; czekaj() }
        repeat(2) { palec(.1f, .85f); assertTrue("Więcej pod palcem", s.wiecej); assertEquals("pod panelem ostatnia sekcja", pas[2], s.nav.sekcja); c.onRoot().performTouchInput { repeat(6) { moveBy(Offset(-width * .04f, 0f)); advanceEventTime(30) } }; czekaj(300); assertTrue("powrót palca chowa panel", !s.wiecej); assertEquals(pas[2], s.nav.sekcja)
            c.onRoot().performTouchInput { repeat(6) { moveBy(Offset(width * .04f, 0f)); advanceEventTime(30) } }; pusc(); assertTrue("zostaje po puszczeniu", s.wiecej); c.onNode(hasText("Ustawienia") and hasClickAction()).assertIsDisplayed()
            palec(.9f, -.45f); pusc(); assertTrue("z panelu do sekcji", !s.wiecej); assertEquals(pas[1], s.nav.sekcja); s.nav.odNowa(); czekaj() }
        s.nav.wybierz(pas[2]); czekaj(); palec(.7f, .12f); pusc(); assertTrue("krótkie machnięcie z ostatniej sekcji", s.wiecej); s.wiecej = false; s.nav.odNowa(); czekaj(); println("  ok przeciąganie do „Więcej”")
        s.start = Sekcja.ODJAZDY.name; s.nav.odNowa(); czekaj(); assertEquals(Sekcja.ODJAZDY, s.nav.sekcja); s.nav.wybierz(Sekcja.HOME); czekaj(); wstecz(); assertEquals(Sekcja.ODJAZDY, s.nav.sekcja); assertTrue(!s.nav.mozeWstecz); s.start = Sekcja.HOME.name
        println("TestPowloki: wszystko dobrze")
    }
    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithContentDescriptionOrClick(t: String) = onNode(SemanticsMatcher("onClick $t") { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == t }).performClick()
}
