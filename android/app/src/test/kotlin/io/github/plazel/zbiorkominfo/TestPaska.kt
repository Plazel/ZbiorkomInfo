package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ustawienia → Dolny pasek: sekcje przeciągane uchwytem, wiele razy pod rząd (każde następne przeciągnięcie musi działać tak samo jak pierwsze). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPaska {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private lateinit var s: Stan
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun start(okno: String, bok: Boolean = false) { RuntimeEnvironment.setQualifiers(okno); Slowa.telefon = "pl"; BEZ_MAPY = true; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { UstawieniaPaska(s, bok) {} } }; c.mainClock.autoAdvance = false; czekaj(800) }
    private fun uchwyt(x: Sekcja) = c.onNodeWithContentDescription("Przenieś: ${x.tytul}", useUnmergedTree = true)
    private fun gora(x: Sekcja) = uchwyt(x).fetchSemanticsNode().boundsInRoot.top
    /** palec na ekranie, niezależnie od tego, gdzie jest wiersz */
    private fun ciagnij(x: Sekcja, dp: Float, krokow: Int = 12, trzymaj: Long = 0, w: () -> Unit = {}) { val g = c.activity.resources.displayMetrics.density; val p = uchwyt(x).fetchSemanticsNode().boundsInRoot.center; c.onRoot().performTouchInput { down(p) }
        repeat(krokow) { i -> c.onRoot().performTouchInput { moveTo(p + Offset(0f, dp * g * (i + 1) / krokow)) }; czekaj(40) }; if (trzymaj > 0) czekaj(trzymaj); w(); c.onRoot().performTouchInput { up() }; czekaj() }
    private fun widok() = s.uklad.tylko(s::jest)

    @Test fun wielePrzeciagniec() { start("w390dp-h1400dp-xhdpi"); val g = c.activity.resources.displayMetrics.density
        val (a, b, d) = widok().pasek; assertEquals(3, widok().pasek.size)
        ciagnij(a, 100f); assertEquals("pierwsze: o dwa w dół", listOf(b, d, a), widok().pasek)
        ciagnij(a, -100f); assertEquals("drugie tym samym uchwytem: z powrotem", listOf(a, b, d), widok().pasek)
        ciagnij(b, 50f); assertEquals("trzecie", listOf(a, d, b), widok().pasek)
        ciagnij(b, -100f, trzymaj = 700) { val y = gora(b); assertTrue("wiersz jest pod palcem i nad $a: $y ${gora(a)}", Math.abs(gora(a) - 50 * g + android.view.ViewConfiguration.get(c.activity).scaledTouchSlop - y) < 2) }; assertEquals("czwarte", listOf(b, a, d), widok().pasek)
        // z „Więcej” na pełny pasek: przeniesiona sekcja zostaje na końcu paska, a schodzi z niego poprzednia ostatnia
        val w = widok().wiecej[0]; ciagnij(w, -44f); assertEquals("na pełny pasek", listOf(b, a, w), widok().pasek); assertEquals(d, widok().wiecej[0])
        // z paska do „Więcej”, potem dalej w dół i do ukrytych
        ciagnij(b, 50f * 2 + 44); assertEquals(listOf(a, w), widok().pasek); assertEquals(b, widok().wiecej[0])
        val o = widok().wiecej.last(); ciagnij(o, 44f); assertEquals("do ukrytych", listOf(o), widok().ukryte); ciagnij(o, -44f); assertEquals("i z powrotem", o, widok().wiecej.last())
        // następne przeciągnięcie zaraz po puszczeniu, zanim wiersz dojedzie na miejsce
        ciagnij(a, 50f); assertEquals(listOf(w, a), widok().pasek); val zap = s.uklad.zapis(); assertEquals("zapisane", UkladPaska.z(RuntimeEnvironment.getApplication()!!.getSharedPreferences("zi", 0).getString("pasek", "")!!).zapis(), zap); assertEquals(Sekcja.entries.toSet(), s.uklad.grupy.flatten().toSet()) }

    @Test fun przewijanie() { start("w390dp-h420dp-xhdpi"); val a = widok().pasek[0]
        ciagnij(a, 250f, trzymaj = 4000); assertEquals("przytrzymanie przy dolnej krawędzi dowozi do ukrytych", listOf(a), widok().ukryte)
        ciagnij(a, -340f, trzymaj = 4000); assertEquals("i z powrotem na początek paska", a, widok().pasek[0]) }

    @Test fun pasekZBoku() { start("w1280dp-h1200dp-mdpi", true); val l = widok().pasek + widok().wiecej
        ciagnij(l[0], 100f); assertEquals(listOf(l[1], l[2], l[0]), (widok().pasek + widok().wiecej).take(3)); ciagnij(l[3], -150f); assertEquals(listOf(l[3], l[1], l[2], l[0]), (widok().pasek + widok().wiecej).take(4)) }
}
