package io.github.plazel.zbiorkominfo

import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale
import io.github.plazel.zbiorkominfo.core.*

/** Język telefonu: pierwszy obsługiwany z listy telefonu, zmiana w trakcie działania, wybór w ustawieniach, zgodność z ustawieniami konta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestJezyka {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    @After fun po() { Slowa.telefon = "pl"; Slowa.wczytaj(RuntimeEnvironment.getApplication()!!, "pl") }

    @Test fun jezyk() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false; Slowa.telefon = null
        fun l(vararg q: String) = LocaleList(*q.map { Locale.forLanguageTag(it) }.toTypedArray())
        for ((t, o) in listOf(l("pl-PL") to "pl", l("de-AT") to "de", l("nb-NO") to "no", l("nn-NO") to "no", l("sk-SK") to "sk", l("cs-CZ") to "cs", l("nl-BE") to "nl", l("en-GB") to "en", l("uk-UA") to "en", l("fr-FR", "it-IT") to "en", l("uk-UA", "de-DE", "pl-PL") to "de", l("fr-FR", "pl-PL", "en-US") to "pl")) assertEquals(t.toLanguageTags(), o, Slowa.telefonu(t)); println("  ok lista języków telefonu")
        val app = RuntimeEnvironment.getApplication()!!; val p = app.getSharedPreferences("zi", 0); p.edit().putString("miasto", "gda").commit();
        fun nowy() = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        Slowa.telefon = "de"; val s = nowy()
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(15) } }
        fun az(co: String, ms: Long = 30000, f: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!f()) { assertTrue("za długo: $co", System.currentTimeMillis() < k); czekaj(60) } }
        fun zrzut(n: String) { czekaj(700); val x = c.onAllNodes(isRoot()); x[x.fetchSemanticsNodes().size - 1].captureRoboImage(File(kat, "jez_$n.png").path) }
        az("miasto") { s.miasto != null }; czekaj(); assertEquals("de", s.jezyk); assertEquals(TELEFONU, s.wyborJezyka); assertEquals("nic nie zapisane", null, p.getString("jezyk", null)); c.onNode(hasText("Fahrpläne")).assertExists(); assertTrue("konto nie dostaje języka telefonu", "ztm.lang" !in s.ustawieniaKonta())
        s.nav.ustawienia(Dzial.OGOLNE); czekaj(); c.onNode(hasContentDescription("Sprache: Sprache des Telefons")).assertExists(); zrzut("telefon")
        // język telefonu zmieniony w trakcie działania
        Slowa.telefon = "sk"; s.jezykTelefonu(LocaleList.getDefault()); czekaj(); assertEquals("sk", s.jezyk); c.onNode(hasContentDescription("Jazyk: Jazyk telefónu")).assertExists(); println("  ok start w języku telefonu, zmiana w trakcie")
        // własny wybór: zapisany, wspólny z kontem, język telefonu już go nie zmienia
        c.onNode(hasContentDescription("Jazyk: Jazyk telefónu")).performClick(); czekaj(); zrzut("lista"); c.onNode(hasText("English") and hasClickAction() or hasText("English") and hasAnyAncestor(isPopup())).performClick(); czekaj(); assertEquals("en", s.jezyk); assertEquals("en", s.wyborJezyka); assertEquals("en", s.ustawieniaKonta()["ztm.lang"]); s.jezykTelefonu(LocaleList.getDefault()); assertEquals("en", s.jezyk); assertEquals("po ponownym uruchomieniu", "en", nowy().jezyk)
        // z powrotem język telefonu: konto z innym językiem go nie nadpisuje
        c.onNode(hasContentDescription("Language: English")).performClick(); czekaj(); c.onNode(hasText("Phone language")).performClick(); czekaj(); assertEquals(TELEFONU, s.wyborJezyka); assertEquals("sk", s.jezyk); s.zKonta({ null }, { if (it == "ztm.lang") "nl" else null }, false); assertEquals("wybrany język telefonu zostaje", "sk", s.jezyk); assertEquals("sk", nowy().jezyk)
        // nic nie wybrano, a konto ma język – język konta
        p.edit().remove("jezyk").commit(); val s2 = nowy(); assertEquals("sk", s2.jezyk); s2.zKonta({ null }, { if (it == "ztm.lang") "nl" else null }, false); assertEquals("język konta", "nl", s2.jezyk); assertEquals("nl", nowy().jezyk); println("  ok wybór, konto, ponowne uruchomienie; wszystko dobrze")
    }
}
