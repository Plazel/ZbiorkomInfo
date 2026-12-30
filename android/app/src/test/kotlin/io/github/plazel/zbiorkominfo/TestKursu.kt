package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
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
import java.time.ZoneId

/** Kurs na mapie, gdy mija północ, i kurs z rozkładu brygad, który teraz nie jedzie. Serwer i parametry jak w TestPowloki. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestKursu {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    /* zegar jest wspólny dla klas testów z tego samego procesu */ private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }

    @Test fun polnocIBrygada() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers("w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        var od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(23, 58, 30).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); val st0 = System.currentTimeMillis(); ZEGAR = { Clock(ms = { od + System.currentTimeMillis() - st0 }) }
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit()
        val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        val t0 = System.currentTimeMillis(); while (s.miasto == null && System.currentTimeMillis() - t0 < 30000) czekaj(100); val m = s.miasto!!; val dzis = m.clock.today()
        // kurs, który o północy jest w trasie
        val b = m.bo.around(StopSel("Brama Wyżynna", "gda"), m.clock.nowM() - 5, m.clock.nowM() + 30).first { val r = it.run; r != null && r.t0 < 1438 && r.t0 + r.off.last() > 1450 }; val r0 = b.run!!
        s.otworzKurs(b); czekaj(1500); val e = s.nav.kurs!!; val q = e.stan(); /* obok innych testów pierwsze liczenie trwa dłużej */ val t1 = System.currentTimeMillis(); while (q.t == null && System.currentTimeMillis() - t1 < 15000) czekaj(100); assertEquals(r0.t0, q.run!!.t0); val n0 = q.t!!.next; val zost0 = r0.t0 + r0.off.last() - m.clock.nowM()
        od += 150_000; czekaj(6500); assertEquals("minuty od nowego dnia", r0.t0 - 1440, q.run!!.t0); val zost1 = q.run!!.t0 + q.run!!.off.last() - m.clock.nowM(); assertTrue("do końca kursu $zost0 $zost1", zost0 - zost1 in 2.3..3.0); assertTrue("następny przystanek $n0 ${q.t!!.next}", q.t!!.next in n0..n0 + 4); assertTrue("dzień +1", m.clock.today() == dzis + 1)
        // kurs brygady z jutrzejszego dnia: bez pojazdu, wszystkie przystanki, w nagłówku brygada i data
        val jutro = m.clock.today() + 1; val l = m.z.line(m.poNumerze("6")!!); val p = l.dirs[0].planOn(jutro); val i = (0 until p.size).first { p.t0(it) > 600 }; val rj = Run(m.poNumerze("6")!!, l, 0, p.prof(i), p.t0(i))
        s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(rj, null, dzien = jutro, brygada = "6/3")); czekaj(6500); val ej = s.nav.kurs!!; assertTrue("bez pojazdu", ej.bezPojazdu(m) && ej.stan().t == null); assertEquals("minuty od dziś", rj.t0 + 1440, ej.stan().run!!.t0)
        c.onNode(hasText("brygada 6/3 · " + java.time.LocalDate.ofEpochDay(jutro.toLong()).let { "%d.%02d".format(it.dayOfMonth, it.monthValue) })).assertExists(); assertEquals("bez mSIP", 0, c.onAllNodesWithContentDescription("Otwórz w mSIP").fetchSemanticsNodes().size); assertEquals("bez śledzenia", 0, c.onAllNodesWithContentDescription("Śledź pojazd").fetchSemanticsNodes().size)
        c.onNode(hasText(m.tt.name(rj.d, rj.ps[0]))).assertExists(); c.onNode(hasText(BoardTime.clock(rj.t0.toDouble() + rj.off[0]))).assertExists(); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "kursbryg.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        // ta sama brygada w czasie jazdy: z pojazdem
        val nowM = m.clock.nowM(); val teraz = m.bo.around(StopSel("Brama Wyżynna", "gda"), nowM - 5, nowM + 30).mapNotNull { it.run }.first { it.t0 < nowM - 2 && it.t0 + it.off.last() > nowM + 5 }; val dz = m.clock.today()
        s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(teraz, null, dzien = dz, brygada = "N1/1")); czekaj(1500); assertTrue("w trasie – z pojazdem", !s.nav.kurs!!.bezPojazdu(m) && s.nav.kurs!!.stan().t != null)
        println("TestKursu: wszystko dobrze")
    }
}
