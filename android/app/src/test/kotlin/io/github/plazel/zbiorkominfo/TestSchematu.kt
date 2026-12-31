package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Schemat sieci w miejscu podkładu mapy: wczytanie, gesty, dotknięcie przystanku i linii, wybór zestawu, „Pokaż całość”, linia i przystanek z innych sekcji, powrót do mapy. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestSchematu {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun schemat() {
        val kat = System.getProperty("zi.zrzuty") ?: return; val okno = System.getProperty("zi.okno")?.ifEmpty { null } ?: "w390dp-h844dp-xhdpi"; val ciemny = System.getProperty("zi.motyw") == "ciemny"; val miasto = System.getProperty("zi.miasto")?.ifEmpty { null } ?: "gda"; RuntimeEnvironment.setQualifiers(okno); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", miasto).putString("podklad", "schemat").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(ciemny) { Powloka(s) } }; c.mainClock.autoAdvance = false; val st = s.mapa.schemat; val zn = okno.take(6) + (if (ciemny) "c" else "") + "_" + miasto
        fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(15) } }
        fun az(co: String, ms: Long = 30000, f: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!f()) { assertTrue("za długo: $co", System.currentTimeMillis() < k); czekaj(60) } }
        fun zrzut(n: String) { czekaj(900); val l = c.onAllNodes(isRoot()); l[l.fetchSemanticsNodes().size - 1].captureRoboImage(File(kat, "sch_${zn}_$n.png").path) }
        val przelacz = { c.onNode(hasContentDescription("Schemat") and hasClickAction()) }; val pole = { c.onNode(hasContentDescription("Schemat sieci")) }; fun w() = st.widok!!
        az("miasto") { s.miasto != null }; val m = s.miasto!!; s.nav.wybierz(Sekcja.MAPA); az("schemat") { c.onAllNodes(hasContentDescription("Schemat sieci")).fetchSemanticsNodes().isNotEmpty() && st.widok != null }; czekaj(1500); zrzut("start")
        assertEquals("pierwszy zestaw miasta", m.spisSchematow!!.zestawy(miasto).first(), st.klucz!!.removePrefix("${miasto}_").removeSuffix("-o")); c.onAllNodes(hasContentDescription("Moje położenie")).assertCountEquals(0)
        val sch = m.schematy[st.klucz!!]!!; println("  ok wczytany ${st.klucz}, linii ${sch.linie.size}, przystanków ${sch.przystanki.size}, skala ${"%.2f".format(w().k)}")

        // znaki linii przy krańcach: w kolejności sekcji Rozkłady; linia z wieloma kursami skróconymi ma przy ich krańcu znak odwrócony
        sch.przystanki.filter { it.znaki.size > 1 }.forEach { q -> val l = q.znaki.sortedWith(compareBy({ it.y }, { it.x })).mapNotNull { m.ix.byId[sch.linie[it.li].id] }; assertEquals("kolejność znaków: ${q.n}", l.sortedWith(m.kolejnosc).map { it.n }, l.map { it.n }) }
        val odwr = sch.przystanki.flatMap { q -> q.znaki.filter { it.czesc }.map { q.n to m.ix.byId.getValue(sch.linie[it.li].id).n } }; println("  ok znaki przy krańcach, odwrócone: $odwr")
        if (miasto == "gda") { assertTrue("12 kończy część kursów na Strzyży", odwr.any { it.first.startsWith("Strzyża PKM") && it.second == "12" }); val q = sch.przystanki.first { it.n.startsWith("Strzyża PKM") }; val w0 = w(); st.widok = WidokSch(q.cx, q.cy, .6); zrzut("krance"); st.widok = w0; czekaj(300) }

        // przesunięcie: punkt pod palcem jedzie razem z nim; po puszczeniu bez rozpędu widok stoi
        val a = w(); pole().performTouchInput { down(center); moveBy(Offset(-40f, -40f)); repeat(6) { advanceEventTime(40); moveBy(Offset(-20f, -30f)) }; advanceEventTime(400); moveBy(Offset(0.1f, 0f)); up() }; czekaj(300); val b = w(); assertTrue("przesunięcie", b.x > a.x && b.y > a.y); assertEquals("skala bez zmian", a.k, b.k, 1e-9)
        // dwa palce: przybliżenie wokół środka
        pole().performTouchInput { val p = center; down(0, p - Offset(60f, 0f)); down(1, p + Offset(60f, 0f)); repeat(12) { advanceEventTime(16); updatePointerBy(0, Offset(-10f, 0f)); updatePointerBy(1, Offset(10f, 0f)); move() }; up(0); up(1) }; czekaj(300); val z = w(); assertTrue("przybliżenie ${b.k} → ${z.k}", z.k < b.k / 2); assertEquals("środek zostaje", b.x, z.x, 12 * b.k); assertTrue("koniec ruchu", !st.ruch); zrzut("blisko")
        // podwójne dotknięcie: dwa razy bliżej
        pole().performTouchInput { doubleClick(center) }; czekaj(900); assertEquals("podwójne dotknięcie", maxOf(.3, z.k / 2), w().k, 1e-6); assertEquals("bez wyboru", null, s.mapa.przystanek)
        // „Pokaż całość”
        c.onNode(hasContentDescription("Pokaż całość")).performClick(); czekaj(900); assertTrue("całość", w().k >= minOf(a.k, 3.0) * .7); println("  ok gesty")

        // przełącznik mapa/schemat nad przyciskiem pojazdów: to samo miejsce na mapie, a po powrocie ten sam widok schematu
        run { val w0 = w(); if (m.live.vehiclesAny) assertTrue("nad pojazdami", przelacz().fetchSemanticsNode().boundsInRoot.bottom <= c.onNode(hasContentDescription("Pojazdy")).fetchSemanticsNode().boundsInRoot.top + 1); przelacz().performClick(); czekaj(700); assertEquals("mapa", s.podklad); c.onAllNodes(hasContentDescription("Schemat sieci")).assertCountEquals(0); assertTrue("okolica do pokazania", s.mapa.okolica != null); zrzut("mapa"); s.mapa.okolica = null; przelacz().performClick(); czekaj(900); assertEquals("schemat", s.podklad); pole().assertExists(); assertEquals("to samo miejsce", w0, w())
            // „Pokaż na mapie” linii spoza schematów pokazuje mapę, ale przycisk i tak otwiera schemat
            m.ix.routes.firstOrNull { inCity(it, miasto) && m.spisSchematow!!.zestawDla(miasto, listOf(it)) == null }?.let { r -> s.mapaLinii(listOf(r.id)); az("mapa dla ${r.n}") { s.podklad == "mapa" }; czekaj(300); przelacz().performClick(); czekaj(1200); assertEquals("schemat mimo linii ${r.n}", "schemat", s.podklad); s.mapa.linie = emptyList(); czekaj(900); println("  ok linia spoza schematu ${r.n}") }
            st.zestaw = null; czekaj(900); st.widok = w0; println("  ok przełącznik") }

        // przycisk pojazdów: mapa z pojazdami w miejscu schematu, po wyłączeniu – ten sam schemat w tym samym miejscu; ustawienie podkładu bez zmian
        if (m.live.vehiclesAny) { val q = { c.onNode(hasContentDescription("Pojazdy")) }; q().assertIsEnabled(); val zm = sch.wazne.first { it.id != null && !it.dalej }; st.widok = WidokSch(zm.cx, zm.cy, 1.0); czekaj(500); val w0 = w(); val ok = st.okolica(sch, m, 390f, 800f, 56f, 24f)!!; val x0 = m.ix.stops[zm.id!!]!!; assertTrue("okolica na mapie obejmuje środek schematu", ok.size > 1 && ok.minOf { it.latitude } <= x0.lat + 1e-6 && ok.maxOf { it.latitude } >= x0.lat - 1e-6)
            q().performClick(); czekaj(700); assertTrue("pojazdy", s.widacPojazdy); assertEquals("schemat", s.podklad); c.onAllNodes(hasContentDescription("Schemat sieci")).assertCountEquals(0); c.onNode(hasContentDescription("Moje położenie")).assertExists(); assertTrue("okolica do pokazania", s.mapa.okolica != null); zrzut("pojazdy")
            q().performClick(); czekaj(900); assertTrue("bez pojazdów", !s.widacPojazdy && !s.pojazdy); pole().assertExists(); assertEquals("to samo miejsce", w0, w()); zrzut("poPojazdach")
            // przycisk „Schemat” zawsze pokazuje schemat; pojazdy na zwykłej mapie to osobne ustawienie
            q().performClick(); czekaj(300); przelacz().performClick(); czekaj(900); pole().assertExists(); s.podklad = "mapa"; czekaj(300); assertTrue(!s.widacPojazdy); q().performClick(); czekaj(200); assertTrue(s.pojazdy && s.widacPojazdy); s.podklad = "schemat"; czekaj(900); assertTrue(!s.widacPojazdy || c.onAllNodes(hasContentDescription("Schemat sieci")).fetchSemanticsNodes().isNotEmpty()); pole().assertExists(); s.pojazdy = false; s.mapa.okolica = null; println("  ok pojazdy przy schemacie") }

        // dotknięcie przystanku: okienko, zaznaczone jego linie
        val p = sch.wazne.first { it.id != null && !it.dalej }; st.widok = WidokSch(p.cx, p.cy, 1.0); czekaj(400); pole().performTouchInput { click(center) }; czekaj(700); assertNotNull("przystanek: linie ${s.mapa.linie}, klucz ${st.klucz}, widok ${w().x},${w().y},${w().k} a ma być ${p.cx},${p.cy}, sekcja ${s.nav.sekcja} ${s.nav.ekran} ${s.nav.okno}", s.mapa.przystanek); val nazwa = m.ix.stops[p.id!!]!!.name; assertEquals(nazwa, s.mapa.przystanek!!.name); zrzut("przystanek"); val zest = st.zestaw
        c.activity.onBackPressedDispatcher.onBackPressed(); czekaj(500); assertEquals("cofnięcie zamyka przystanek", null, s.mapa.przystanek); assertEquals("ten sam zestaw", zest, st.zestaw)
        // węzeł przesiadkowy (Brętowo PKM i Gdańsk Brętowo): jeden znak, w okienku odjazdy wszystkich przystanków albo jednego z nich
        sch.przystanki.firstOrNull { q -> q.wezel.mapNotNull { m.ix.stops[it]?.name }.distinct().size > 1 && q.n.startsWith(System.getProperty("zi.nazwa")?.ifEmpty { null } ?: if (miasto == "gda") "Śródmieście SKM" else "") }?.let { q -> val nazwy = q.wezel.mapNotNull { m.ix.stops[it]?.name }.distinct(); st.widok = WidokSch(q.cx, q.cy, 1.0); czekaj(400); pole().performTouchInput { click(center) }; czekaj(1500); assertTrue("węzeł: ${s.mapa.przystanek?.name}", s.mapa.przystanek?.name in nazwy)
            // przełącznik: „Wszystkie” (na początku) i każdy przystanek; odjazdy, nazwa, przejście i zaznaczone linie za wyborem
            val pole2 = { n: String -> c.onNode(hasContentDescription(n) and isSelectable()) }; val godziny = { c.onAllNodes(hasContentDescription("Przejdź do przystanku: ", true)).fetchSemanticsNodes().size }
            pole2("Wszystkie").assertIsSelected(); nazwy.forEach { n -> pole2(n).assertIsNotSelected() }; assertEquals("wszystkie: bez przejścia do jednego przystanku", 0, godziny()); assertEquals(null, s.mapa.zWezla); zrzut("wezel")
            nazwy.forEachIndexed { i, n -> pole2(n).performClick(); czekaj(700); pole2(n).assertIsSelected(); pole2("Wszystkie").assertIsNotSelected(); assertEquals(n, s.mapa.zWezla); assertEquals("jedno przejście", 1, godziny()); c.onNode(hasContentDescription("Przejdź do przystanku: $n")).assertExists(); zrzut("wezel${i + 1}") }
            // strona przystanku i powrót: ten sam przystanek węzła; „Wszystkie” – znów razem; cofnięcie zamyka okienko i zapomina wybór
            c.onNode(hasContentDescription("Przejdź do przystanku: ${nazwy.last()}")).performClick(); czekaj(1200); zrzut("wezelPrzystanek"); c.activity.onBackPressedDispatcher.onBackPressed(); czekaj(900); pole2(nazwy.last()).assertIsSelected()
            pole2("Wszystkie").performClick(); czekaj(400); assertEquals(null, s.mapa.zWezla); assertEquals(0, godziny()); pole2(nazwy.first()).performClick(); czekaj(300); c.activity.onBackPressedDispatcher.onBackPressed(); czekaj(500); assertEquals(null, s.mapa.przystanek); assertEquals("wybór tylko dla otwartego okienka", null, s.mapa.zWezla); println("  ok węzeł ${nazwy.joinToString()}") }
        // „Scalaj kierunki”: układ, w którym linie jednego koloru mają wspólny pas; po wyłączeniu znów każda osobno
        if (st.klucz!!.endsWith("-o")) { val w1 = w(); val k0 = st.klucz!!; s.scalaj = true; az("układ scalony") { st.klucz == k0.removeSuffix("-o") }; czekaj(900); zrzut("scalone"); println("  scalone: ${st.klucz}, wczytane ${m.schematy.keys}, to samo miasto ${s.miasto === m}"); val s1 = s.miasto!!.schematy[st.klucz!!]!!; assertEquals("te same linie", sch.linie.map { it.id }.toSet(), s1.linie.map { it.id }.toSet()); s.scalaj = false; az("układ osobny") { st.klucz == k0 }; st.widok = w1; czekaj(500); println("  ok scalanie linii") }
        // dotknięcie linii poza przystankami
        val l = sch.linie.first { x -> x.k.isNotEmpty() && m.ix.byId.containsKey(x.id) && x.k.any { q -> q.r == 0.0 && Math.hypot(q.x2 - q.x, q.y2 - q.y) > 600 } }; val q = l.k.filter { it.r == 0.0 }.maxBy { Math.hypot(it.x2 - it.x, it.y2 - it.y) }; val sr = doubleArrayOf((q.x + q.x2) / 20, (q.y + q.y2) / 20)
        val wolne = (1..19).map { t -> doubleArrayOf((q.x + (q.x2 - q.x) * t / 20) / 10, (q.y + (q.y2 - q.y) * t / 20) / 10) }.maxByOrNull { x -> sch.przystanki.minOf { Math.hypot(it.cx - x[0], it.cy - x[1]) } } ?: sr; st.widok = WidokSch(wolne[0], wolne[1], .5); czekaj(700); pole().performTouchInput { click(center) }; czekaj(700); assertTrue("linia ${l.id}: ${s.mapa.linie}", l.id in s.mapa.linie); zrzut("linia"); println("  ok przystanek $nazwa, linia ${m.ix.byId[l.id]!!.n}")

        // linia z innego zestawu: schemat sam zmienia zestaw i ją pokazuje; „Pokaż na mapie” – cała linia na ekranie
        val sp = m.spisSchematow!!; val inna = m.ix.routes.firstOrNull { inCity(it, miasto) && sp.zestawDla(miasto, listOf(it)).let { z0 -> z0 != null && z0 != sch.zestaw } && m.schemat(sp.klucz(miasto, sp.zestawDla(miasto, listOf(it))!!), sp.zestawDla(miasto, listOf(it))!!)?.poLinii?.containsKey(it.id) == true }
        if (inna != null) { s.mapaLinii(listOf(inna.id)); val z1 = sp.zestawDla(miasto, listOf(inna))!!; az("zestaw $z1") { st.klucz == sp.klucz(miasto, z1) }; czekaj(1200); val s2 = m.schematy[st.klucz!!]!!; val r = s2.ramkaLinii(listOf(inna.id))!!; val v = w(); assertTrue("cała linia ${inna.n}", v.x in r[0]..r[2] || r[2] - r[0] < 400); zrzut("zestaw"); println("  ok zestaw $z1 dla linii ${inna.n}") }
        // przystanek z wyszukiwarki; coś, czego nie ma na schematach – zwykła mapa
        val ost = sch.przystanki.first { it.id != null && !it.dalej && it !== p && m.ix.stops[it.id!!] != null }; s.mapaPrzystanku(StopSel(m.ix.stops[ost.id!!]!!.name, miasto)); az("przystanek na środku") { s.mapa.pokazane == s.mapa.pokaz }; czekaj(900); assertEquals("schemat", s.podklad); val s3 = m.schematy[st.klucz!!]!!; val px = s3.przystanek(m.ix.stops[ost.id!!]!!.name)!!; assertTrue("szukany przystanek na ekranie", kotlin.math.abs(px.cx - w().x) < 200 * w().k && kotlin.math.abs(px.cy - w().y) < 420 * w().k); zrzut("szukany")
        s.mapaMiejsca(m.srodek[0], m.srodek[1]); czekaj(500); assertEquals("miejsce z mapki Home – na mapie", "mapa", s.podklad); c.onAllNodes(hasContentDescription("Schemat sieci")).assertCountEquals(0)
        s.nav.ustawienia(Dzial.MAPA); czekaj(400); zrzut("ustawienia"); c.onAllNodes(hasText("Podkład")).assertCountEquals(0); s.nav.okno = null; s.nav.wybierz(Sekcja.MAPA); czekaj(900); przelacz().performClick(); czekaj(1200); assertEquals("schemat", s.podklad); c.onNode(hasContentDescription("Schemat sieci")).assertExists(); println("  ok wyszukiwarka, ustawienia; wszystko dobrze")
    }
}
