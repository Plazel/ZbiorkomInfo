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

/** Łączenia linii (lista, wspólny rozkład, własne łączenia w telefonie i na koncie) i ostatnio wyszukiwane. Serwery jak w Zrzuty.kt; -Pzrzuty musi być podane. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestLaczen {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun laczeniaIOstatnie() {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        fun czekajNa(ms: Long = 20000, co: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!co() && System.currentTimeMillis() < k) czekaj(100) }
        fun wstecz() { c.activity.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj() }
        fun ile(x: SemanticsMatcher) = c.onAllNodes(x).fetchSemanticsNodes().size
        czekajNa(30000) { s.miasto != null }; val m = s.miasto!!; fun id(n: String) = m.poNumerze(n)!!.id
        s.nav.wybierz(Sekcja.ROZKLADY); czekaj(); val zap = app.getSharedPreferences("zi", 0); czekajNa { zap.contains("laczenia_gda") }; czekaj(); assertTrue("sprawdzone łączenia zapamiętane dla tego wydania rozkładów", zap.getString("laczenia_gda", "")!!.startsWith(m.ix.generated))
        // które łączenia są na liście, zależy od dzisiejszych rozkładów – pierwsze z dwóch linii, wspólne w obu kierunkach
        val zle = zap.getString("laczenia_gda", "")!!.split(';'); val (A, B) = m.laczenia.lista(emptyList()).first { g -> g.size == 2 && g.joinToString("+") !in zle && g.all { m.poNumerze(it)?.t == "tram" } && m.laczenie.polacz(g.map { m.poNumerze(it)!! }).let { x -> x.kierunki.let { k -> k.size == 2 && k.all { it.przystanki.size > 4 } } && /* obie linie jeżdżą w pokazywanym dniu (1 stycznia część nie kursuje) */ m.views.wspolny(x, 0, 1, 0).dni.let { d -> d.firstOrNull { it.today || d.none { q -> q.today } } }.let { kol -> (0..1).all { li -> kol?.rows?.any { h -> h.cells.any { it.dep.li == li } } == true } } } }; println("  ok łączenie $A + $B")
        przewinDo(c, hasClickActionLabel("Łączenie linii $A + $B"), ::czekaj); czekaj(300); c.onNode(hasClickActionLabel("Łączenie linii $A + $B")).performClick(); czekaj(1500); assertEquals(Ekran.Lacznie(listOf(id(A), id(B))), s.nav.ekran)
        // wspólne przystanki → wspólny rozkład → wyróżnienie jednej linii → trasa kursu → cofnięcie
        val p = m.laczenie.polacz(listOf(A, B).map { m.poNumerze(it)!! }); val k0 = p.kierunki[0]; c.onAllNodes(hasText(k0.przystanki[1]) and hasClickAction())[0].performClick(); czekaj(2000); assertEquals(Ekran.RozkladLacznie(listOf(id(A), id(B)), 0, 1), s.nav.ekran)
        val w = m.views.wspolny(p, 0, 1, 0); val kol = w.dni.first { it.today || w.dni.none { d -> d.today } }; val kom = kol.rows.flatMap { h -> h.cells.map { h.h to it } }; val pierwszy = kom.first { it.second.dep.li == 1 }
        fun opis(x: Pair<Int, Cell>) = "${x.first % 24}:%02d, linia ${p.rs[x.second.dep.li].n}".format(x.second.min)
        assertTrue("na ekranie odjazdy obu linii", kom.map { opis(it) }.distinct().all { ile(hasContentDescription(it, true)) > 0 })
        c.onNode(hasClickActionLabel("Wyróżnij kursy linii $B")).performClick(); czekaj(300); c.onAllNodes(hasContentDescription(opis(pierwszy), true))[0].performClick(); czekaj(); assertEquals("trasa kursu", 1, ile(hasText("Trasa kursu"))); val d = p.ls[1].dirs[k0.linie[1].di]; val pr = d.prof[pierwszy.second.dep.pi]; assertTrue("z godzinami", ile(hasText(BoardTime.clock((pierwszy.second.dep.t0 + pr.off.last()).toDouble()))) > 0)
        wstecz(); assertEquals(1, ile(hasText("Wspólne przystanki"))); c.onNode(hasContentDescription("Przeciwny kierunek")).performClick(); czekaj(1500); (s.nav.ekran as Ekran.RozkladLacznie).let { assertEquals(1, it.ki); assertEquals("ten sam przystanek", k0.przystanki[1], p.kierunki[1].przystanki[it.i]) }
        wstecz(); assertEquals(Ekran.Lacznie(listOf(id(A), id(B))), s.nav.ekran); c.onNode(hasContentDescription("Pokaż linie na mapie")).performClick(); czekaj(); assertEquals(Sekcja.MAPA, s.nav.sekcja); wstecz(); wstecz(); assertEquals(null, s.nav.ekran); println("  ok wspólny rozkład")
        // własne łączenie: z linii i między przystankami
        s.nav.idz(Ekran.OpcjeLaczen); czekaj(); assertEquals("Dodaj – dopiero przy dwóch liniach", 1, ile(hasText("Dodaj łączenie") and isNotEnabled())); val pole = hasSetTextAction(); c.onAllNodes(pole)[0].performTextInput("6"); czekaj(300); c.onAllNodes(hasContentDescription("Linia 6:", true) and !hasContentDescription(", Linia", true))[0].performClick(); czekaj(300); c.onAllNodes(pole)[0].performTextInput("2"); czekaj(300); c.onAllNodes(hasContentDescription("Linia 2:", true) and !hasContentDescription(", Linia", true))[0].performClick(); czekaj(300); c.onNode(hasText("Dodaj łączenie") and isEnabled()).performClick(); czekaj()
        assertEquals("2+6 dodane ręcznie mimo wyłączenia z gotowych", listOf(Laczenia.Wlasne("tri", listOf("6", "2"), true)), s.laczenia); assertEquals(1, ile(hasText("Twoje łączenia")))
        val (a, b) = m.z.line(m.poNumerze("127")!!).dirs[0].let { d -> d.pats[0].let { x -> m.tt.name(d, x[3]) to m.tt.name(d, x[6]) } }; c.onAllNodes(pole)[1].performTextInput(a); czekaj(600); c.onAllNodes(hasText(a) and hasClickAction() and !pole)[0].performClick(); czekaj(300); c.onAllNodes(pole)[2].performTextInput(b); czekaj(600); c.onAllNodes(hasText(b) and hasClickAction() and !pole)[0].performClick(); czekaj(300)
        val znal = m.laczenia.miedzy(a, b, m.tt) { m.z.line(it) }; assertTrue("127 jedzie z $a do $b", znal.any { it.n == "127" }); println("  ok $a – $b: ${znal.map { it.n }}"); czekajNa { ile(hasText("Dodaj łączenie") and isEnabled()) > 0 || znal.size < 2 }; if (znal.size > 1) { c.onNode(hasText("Dodaj łączenie") and isEnabled()).performClick(); czekaj(); assertEquals(2, s.laczenia.size); assertEquals("drugi raz się nie da", 1, ile(hasText("To łączenie już jest na liście"))) }
        // po zalogowaniu łączenia trafiają na konto, a dodane i usunięte na koncie zmieniają zapis konta
        val q = proba(); val n0 = s.laczenia.size; s.zakres.launch { s.konta.zaloguj(q("szef"), q("szefH")) }; czekajNa { s.konta.konto != null }; czekaj(1500); assertTrue("przeniesione na konto", s.laczenia.map { it.l.sorted() }.containsAll(listOf(listOf("2", "6")))); val n1 = s.laczenia.size; assertTrue(n1 >= n0); s.laczenie(m.laczenia.nowe(listOf("9", "11")), true); assertEquals(n1 + 1, s.laczenia.size); s.laczenie(m.laczenia.nowe(listOf("11", "9")), false); assertEquals("usunięte", n1, s.laczenia.size); s.laczenia.forEach { s.laczenie(it, false) }; czekaj(1500); s.konta.wyloguj(); czekaj(); assertEquals("bez konta zostają łączenia z telefonu", n0, s.laczenia.size)
        s.nav.odNowa(); czekaj(); println("  ok własne łączenia")
        // wyszukiwarka: „8+9” i ostatnio wyszukiwane
        val lupa = hasText("Szukaj") and hasClickAction(); c.onNode(lupa).performClick(); czekaj(); assertEquals("jeszcze nic nie szukano", 0, ile(hasText("Ostatnio wyszukiwane"))); c.onNode(pole).performTextInput("$A+$B"); czekaj(1200); c.onNode(hasClickActionLabel("Łączenie linii $A + $B")).performClick(); czekaj(); assertEquals(Ekran.Lacznie(listOf(id(A), id(B))), s.nav.ekran); s.nav.odNowa(); czekaj()
        fun szukaj(t: String, x: SemanticsMatcher) { c.onNode(lupa).performClick(); czekaj(); c.onNode(pole).performTextInput(t); czekaj(1200); c.onAllNodes(x and hasClickAction() and !pole)[0].performClick(); czekaj(); s.nav.odNowa(); czekaj() }
        szukaj("127", hasContentDescription("Linia 127:", true)); szukaj("brama wyz", hasText("Brama Wyżynna")); assertEquals(listOf(Ostatnie.Wpis(null, "Brama Wyżynna"), Ostatnie.Wpis(id("127"))), s.ostatnie.lista("gda")); szukaj("127", hasContentDescription("Linia 127:", true)); assertEquals("bez powtórzeń, najnowsze pierwsze", listOf(id("127"), null), s.ostatnie.lista("gda").map { it.linia })
        c.onNode(lupa).performClick(); czekaj(); assertEquals(1, ile(hasText("Ostatnio wyszukiwane"))); val g = c.onNode(hasContentDescription("Linia 127:", true) and hasClickAction()).fetchSemanticsNode().boundsInRoot; val h = c.onNode(hasText("Brama Wyżynna") and hasClickAction()).fetchSemanticsNode().boundsInRoot; assertTrue("najnowsze najbliżej pola", g.top > h.top); c.onAllNodes(hasContentDescription("Usuń z ostatnio wyszukiwanych"))[0].performClick(); czekaj(300); assertEquals(1, s.ostatnie.lista("gda").size); s.szukanie.zamknij(); czekaj()
        s.nav.wybierz(Sekcja.ODJAZDY); czekaj(); c.onNode(lupa).performClick(); czekaj(); assertEquals("w Odjazdach bez linii", 0, ile(hasContentDescription("Linia 127:", true) and hasClickAction())); println("TestLaczen: wszystko dobrze")
    }
}
