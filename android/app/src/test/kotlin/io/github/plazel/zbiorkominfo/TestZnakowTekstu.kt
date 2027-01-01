package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Znaki linii w treści komunikatu: całe w ramach tekstu (pierwszy i ostatni wiersz nieucięty), kolejne rzędy nie zachodzą na siebie. Serwer jak w Zrzuty.kt; zapisuje zt_*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestZnakowTekstu {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class) @Test fun znaki() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        val t = "Z powodu zablokowania zatoki przystanku „Chmielna 03” tymczasowo zawiesza się jego obsługę dla linii 112, 138, 178, 186, 111, 127, 130, 2, 6, 12, 8, 3."
        val a = Alert("Objazd linii 112, 138, 178, 186, 111, 127, 130, 2, 6, 12, 8, 3", t, "", emptyList(), null, null, false)
        c.setContent { Styl(System.getProperty("zi.motyw") == "ciemny") { val m = s.miasto; if (m != null) Column(Modifier.width(350.dp).background(Zi.k.bg).padding(20.dp), Arrangement.spacedBy(14.dp)) { TrescKomunikatu(m, a) {}; PasekUtrudnien(s, m, listOf(a)) } } }
        val k = System.currentTimeMillis() + 30000; while (s.miasto == null && System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(30) }; c.waitForIdle()
        c.onRoot().captureRoboImage(File(kat, "zt_komunikat.png").path)
        var ile = 0; val bledy = ArrayList<String>()
        c.onAllNodes(SemanticsMatcher("tekst ze znakami") { n -> n.children.any { opis(it).startsWith("Linia ") } && n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) }, useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val g = n.positionInRoot.y; val d = g + n.size.height; val w = n.children.filter { opis(it).startsWith("Linia ") && it.boundsInRoot.height > 0 }.map { Triple(opis(it), it.positionInRoot.y, it.positionInRoot.y + it.size.height) }; ile += w.size
            w.forEach { (o, y0, y1) -> if (y0 < g - .5f || y1 > d + .5f) bledy += "ucięty $o: $y0–$y1, tekst $g–$d" }
            w.sortedBy { it.second }.zipWithNext().forEach { (x, y) -> if (y.second - x.second > 2 && y.second < x.third) bledy += "${x.first} zachodzi na ${y.first}" } }
        println("  znaków $ile, błędów ${bledy.size}"); bledy.forEach { println("  $it") }; assertTrue("znaków w tekście: $ile", ile >= 12); assertTrue(bledy.joinToString("\n"), bledy.isEmpty())
    }
    private fun opis(n: androidx.compose.ui.semantics.SemanticsNode) = n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.firstOrNull() ?: ""
}
