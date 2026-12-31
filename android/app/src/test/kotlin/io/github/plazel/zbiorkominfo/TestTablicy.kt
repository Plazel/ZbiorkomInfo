package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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

/** Tablica Kierunkowa: zakładki, plansze, zapis na koncie (atrapa t/android/konta.mjs), kolejność, usuwanie, pełny ekran. gradle … --tests '*TestTablicy*' -Pzrzuty=KATALOG */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestTablicy {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun edytor() {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        val t0 = System.currentTimeMillis(); while (s.miasto == null && System.currentTimeMillis() - t0 < 30000) czekaj(100)
        val q = proba(); s.zakres.launch { s.konta.zaloguj(q("kier"), q("kierH")) }; czekaj(2500); assertTrue("konto testowe", s.konta.dane != null)
        fun tablice() = DaneKonta.tablice(s.konta.dane!!)
        tablice().forEach { s.konta.zmien(DaneKonta.zmianaBezTablicy(it.first)) }; s.nerdy = true; s.sekcjeZmienione(); s.nav.wybierz(Sekcja.TABLICA); czekaj(1200); assertEquals(Sekcja.TABLICA, s.nav.sekcja)
        fun wezel(t: String) = c.onAllNodes(hasText(t).or(hasContentDescription(t)) and hasClickAction())[0]
        fun dotknij(t: String) { wezel(t).performClick(); czekaj() }; fun jest(t: String) = c.onAllNodes(hasText(t).or(hasContentDescription(t))).fetchSemanticsNodes().isNotEmpty()
        fun pole(o: String) = c.onNode(hasContentDescription(o) and hasSetTextAction())
        fun wpisz(o: String, t: String) { pole(o).performTextReplacement(t); czekaj(300) }; fun tresc(o: String) = pole(o).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
        fun zapis() = tablice().first().second
        // plansze: druga pusta pokazuje teksty pierwszej, każda ma swoje pola
        wpisz("Numer linii", "6"); wpisz("Górny wiersz", "Jelitkowo"); wpisz("Dolny wiersz", "przez Wrzeszcz"); dotknij("Dodaj planszę"); assertEquals("nowa plansza jest pusta", "", tresc("Górny wiersz")); wpisz("Górny wiersz", "Święta"); dotknij("Plansza 1"); assertEquals("Jelitkowo", tresc("Górny wiersz")); dotknij("Plansza 2"); assertEquals("Święta", tresc("Górny wiersz")); assertEquals("", tresc("Dolny wiersz"))
        dotknij("Zapisz"); assertEquals(listOf("Jelitkowo", "Święta"), zapis().wersje.map { it.top }); assertEquals("dolny wiersz z pierwszej planszy", listOf("przez Wrzeszcz", "przez Wrzeszcz"), zapis().wersje.map { it.bottom }); assertEquals(1, tablice().size)
        dotknij("Usuń planszę 2"); assertTrue(!jest("Plansza 2")); assertEquals("Jelitkowo", tresc("Górny wiersz")); dotknij("Dodaj planszę"); wpisz("Dolny wiersz", "wesołych"); dotknij("Plansza 1"); dotknij("Usuń planszę 1"); assertEquals("górny wiersz zostaje, dolny z drugiej", "Jelitkowo", tresc("Górny wiersz")); assertEquals("wesołych", tresc("Dolny wiersz")); assertTrue(!jest("Plansza 2"))
        repeat(7) { dotknij("Dodaj planszę") }; assertTrue("najwyżej 8 plansz", !jest("Dodaj planszę") && jest("Plansza 8")); repeat(7) { c.onNode(hasContentDescription("Usuń planszę", true)).performClick(); czekaj(200) }; assertTrue(!jest("Plansza 2"))
        // kolor i symbol z listy z obrazkami
        dotknij("Kolor: Czerwony"); dotknij("Żółty"); assertTrue(jest("Kolor: Żółty")); dotknij("Symbol przed tekstem: Brak"); dotknij("Samolot"); dotknij("Zapisz zmiany"); assertEquals("#ffd500", zapis().color); assertEquals("plane", zapis().picto)
        // wygląd; kolor jest tylko na tablicy kolorowej
        dotknij("Wygląd"); dotknij("Bursztynowa"); dotknij("Do lewej"); dotknij("Taki jak górny"); dotknij("Przewijany"); dotknij("małe"); dotknij("Zapisz zmiany"); zapis().let { assertEquals("amber left equal scroll lower", "${it.mode} ${it.align} ${it.rows2} ${it.long} ${it.case}") }; dotknij("Tekst"); assertTrue("bez pola koloru", !jest("Kolor: Żółty"))
        // nowa tablica, kolejność uchwytem, usuwanie
        dotknij("Zapisane"); dotknij("Nowa tablica"); assertTrue("od razu do wpisania", jest("Górny wiersz")); wpisz("Górny wiersz", "Oliwa"); dotknij("Zapisz"); wpisz("Górny wiersz", "Zaspa"); dotknij("Zapisane"); dotknij("Zapisz jako nową"); assertEquals(listOf("Zaspa", "Oliwa", "Jelitkowo"), tablice().map { it.second.top })
        val uch = c.onAllNodes(hasContentDescription("Przenieś: ", true))[0]; uch.performTouchInput { down(center) }; repeat(14) { uch.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 10f * density)) }; czekaj(60) }; uch.performTouchInput { up() }; czekaj(); assertEquals("dwa miejsca niżej", listOf("Oliwa", "Jelitkowo", "Zaspa"), tablice().map { it.second.top })
        dotknij(tablice()[1].second.tytul); dotknij("Usuń tablicę"); dotknij("Anuluj"); assertEquals(3, tablice().size); dotknij("Usuń tablicę"); dotknij("Usuń"); assertEquals(listOf("Oliwa", "Zaspa"), tablice().map { it.second.top })
        // plik JPG: systemowe okno zapisu, zawartość = widoczna plansza; anulowanie nic nie robi
        val akt = org.robolectric.Shadows.shadowOf(c.activity); fun okno() = akt.nextStartedActivityForResult
        while (akt.nextStartedActivityForResult != null) Unit
        dotknij("Tekst"); wpisz("Numer linii", "6"); wpisz("Górny wiersz", "Łostowice Świętokrzyska"); wpisz("Dolny wiersz", ""); val uri = android.net.Uri.parse("content://proba/a.jpg"); val plik = java.io.ByteArrayOutputStream(); org.robolectric.Shadows.shadowOf(c.activity.contentResolver).registerOutputStream(uri, plik)
        dotknij("Pobierz jako JPG"); okno().let { assertEquals("tablica-6-lostowice-swietokrzyska.jpg", it.intent.getStringExtra(android.content.Intent.EXTRA_TITLE)); assertEquals("image/jpeg", it.intent.type); akt.receiveResult(it.intent, android.app.Activity.RESULT_CANCELED, null) }; czekaj(); assertEquals(0, plik.size()); assertTrue(jest("Pobierz jako JPG"))
        dotknij("Pobierz jako JPG"); okno().let { akt.receiveResult(it.intent, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri)) }; val tj = System.currentTimeMillis(); while (!jest("Zapisano") && System.currentTimeMillis() - tj < 15000) czekaj(100); assertTrue("potwierdzenie na przycisku", jest("Zapisano"))
        plik.toByteArray().let { b -> assertTrue("JPEG", b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()); android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size).let { assertEquals(1648 to 240, it.width to it.height) }; File(System.getProperty("zi.zrzuty")!!, "tablica.jpg").writeBytes(b) }
        listOf("amber", "color", "flap").forEach { m -> obrazTablicy(tablice()[0].second.copy(mode = m, line = "11", top = "Chełm", bottom = "przez Śródmieście"), 0).compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, File(System.getProperty("zi.zrzuty")!!, "tablica_$m.jpg").outputStream()) }; czekaj(2500);
        fun zdj(n: String) { val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(System.getProperty("zi.zrzuty")!!, n).outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        dotknij("Zapisz"); zdj("tablica_gora.png"); dotknij("Więcej"); czekaj(1500); zdj("wiecej_dwa.png"); s.wiecej = false; czekaj()
        // pełny ekran: dotknięcie zamyka
        dotknij("Pełny ekran"); val zam = SemanticsMatcher("zamknij") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Zamknij" }; c.onNode(zam).performClick(); czekaj(); c.onAllNodes(zam).assertCountEquals(0); println("TestTablicy: wszystko dobrze")
    }
}
