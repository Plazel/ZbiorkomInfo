package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Zrzuty ekranów na prawdziwych danych strony. Uruchamianie: serwer w katalogu repozytorium (python3 -m http.server 8765), potem
 *  gradle :app:testDebugUnitTest --tests '*Zrzuty*' -Pzrzuty=KATALOG [-Pekrany=lista,linia] [-Pmotyw=ciemny] [-Pmiasto=gda] [-Pokno=w390dp-h844dp-xhdpi]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Zrzuty {
    @get:Rule val c = createComposeRule()
    private fun p(k: String, d: String) = System.getProperty("zi.$k")?.ifEmpty { null } ?: d

    @Test fun ekrany() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers(p("okno", "w390dp-h844dp-xhdpi")); BEZ_MAPY = true; Feeds.RELAY = false
        val app = androidx.compose.ui.platform.LocalContext.let { org.robolectric.RuntimeEnvironment.getApplication()!! }; val kod = p("miasto", "gda"); app.getSharedPreferences("zi", 0).edit().putString("miasto", kod).putString("motyw", p("motyw", "jasny")).commit()
        val s = Stan(app, Baza(File(p("dane", "/tmp/zi-dane")), "http://localhost:8765/data/")); val m0 = System.currentTimeMillis(); val ek = p("ekrany", "lista,linia,przystanek,stop,odjazdy,polaczenia,aktualnosci,mapa,miasta,ustawienia,szukaj").split(',')
        c.setContent { Styl(s.motyw == "ciemny") { Box(Modifier.fillMaxSize().background(Zi.k.bg)) { Powloka(s) } } }
        fun czekaj(ms: Long = 1500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(25) } }
        c.mainClock.autoAdvance = false; while (s.miasto == null && System.currentTimeMillis() - m0 < 30000) czekaj(100); val m = s.miasto ?: error("miasto nie wczytane"); czekaj(1000)
        fun zdj(n: String) { czekaj(); c.onRoot().captureRoboImage(File(kat, "$n.png").path) }
        val r = m.poNumerze(p("linia", "3")) ?: m.ix.routes.first(); val pn = p("nazwa", r.sn[r.sn.size / 2]); val st = StopSel(pn, kod)
        ek.forEach { e -> s.nav.odNowa(); s.nav.okno = null; when (e) {
            "lista" -> {}
            "linia" -> s.nav.idz(Ekran.Linia(r.id))
            "przystanek" -> s.nav.idz(Ekran.Rozklad(r.id, 0, m.tt.let { val d = m.z.line(r)!!.dirs[0]; d.pats[0][d.pats[0].size / 2] }))
            "stop" -> s.nav.idz(Ekran.Przystanek(st))
            "odjazdy" -> { s.wybranyDoOdjazdow = st; s.nav.wybierz(Sekcja.ODJAZDY) }
            "polaczenia" -> { s.nav.wybierz(Sekcja.POLACZENIA); czekaj(300); s.pol.miejsce(0, m.miejscePrzystanku(r.sn[1])); s.pol.miejsce(1, m.miejscePrzystanku(r.sn[r.sn.size - 2])); s.szukajPolaczen(m); val t0 = System.currentTimeMillis(); do czekaj(200) while (s.pol.trwa && System.currentTimeMillis() - t0 < 40000) }
            "aktualnosci" -> s.nav.wybierz(Sekcja.AKTUALNOSCI)
            "mapa" -> s.nav.wybierz(Sekcja.MAPA)
            "mapalinia" -> s.mapaLinii(listOf(r.id))
            "mapastop" -> s.mapaPrzystanku(st)
            "kurs" -> m.bo.around(st, m.clock.nowM(), m.clock.nowM() + 600).firstOrNull()?.let { s.otworzKurs(it) }
            "miasta" -> s.nav.okno = Ekran.Miasta
            "ustawienia" -> s.nav.okno = Ekran.Ustawienia
            "szukaj" -> { s.szuflada.szukaj(); s.szuflada.q = androidx.compose.ui.text.input.TextFieldValue("dw") }
            "menu" -> s.szuflada.otwarta = true
            "menumiasta" -> { s.szuflada.otwarta = true; s.szuflada.miasta = true }
        }; zdj(e) }
    }
}
