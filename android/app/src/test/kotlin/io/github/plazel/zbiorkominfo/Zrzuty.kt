package io.github.plazel.zbiorkominfo

import androidx.compose.ui.test.*
import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.launch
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
 *  gradle :app:testDebugUnitTest --tests '*Zrzuty*' -Pzrzuty=KATALOG [-Pekrany=lista,linia] [-Pmotyw=ciemny] [-Pjezyk=de] [-Pmiasto=gda] [-Pokno=w390dp-h844dp-xhdpi]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Zrzuty {
    @get:Rule val c = createComposeRule()
    private fun p(k: String, d: String) = System.getProperty("zi.$k")?.ifEmpty { null } ?: d

    @Test fun ekrany() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers(p("okno", "w390dp-h844dp-xhdpi")); BEZ_MAPY = true; Slowa.telefon = "pl"; Feeds.RELAY = false; ADRES_KAFELKOW = "http://127.0.0.1:8770"   // t/android/serwer.py
        val app = androidx.compose.ui.platform.LocalContext.let { org.robolectric.RuntimeEnvironment.getApplication()!! }; val kod = p("miasto", "gda"); app.getSharedPreferences("zi", 0).edit().putString("miasto", kod).putString("motyw", p("motyw", "jasny")).putString("jezyk", p("jezyk", "pl")).commit()
        System.getProperty("zi.teraz")?.let { g -> val st0 = System.currentTimeMillis(); val od = java.time.LocalDateTime.parse(g).atZone(java.time.ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od + System.currentTimeMillis() - st0 }) } }
        val s = Stan(app, Baza(File(p("dane", "/tmp/zi-dane")), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); val m0 = System.currentTimeMillis(); val ek = p("ekrany", "home,lista,linia,przystanek,stop,odjazdy,polaczenia,aktualnosci,mapa,miasta,ustawienia,szukaj").split(',')
        if (p("jezyk", "pl") != "pl") Slowa.brak = java.util.Collections.synchronizedSet(HashSet())
        c.setContent { Styl(s.motyw == "ciemny", s.konta.akcent) { Box(Modifier.fillMaxSize().background(Zi.k.bg)) { Skala { Powloka(s) } } } }
        fun czekaj(ms: Long = 1500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(25) } }
        c.mainClock.autoAdvance = false; while (s.miasto == null && System.currentTimeMillis() - m0 < 30000) czekaj(100); val m = s.miasto ?: error("miasto nie wczytane"); czekaj(1000)
        // otwarte okno (Dialog) ma własny korzeń – wtedy na zdjęciu jest samo okno
        fun zdj(n: String) { czekaj(); val l = c.onAllNodes(androidx.compose.ui.test.isRoot()); l[l.fetchSemanticsNodes().size - 1].captureRoboImage(File(kat, "$n.png").path) }
        fun nerd() { if (s.konta.konto == null) { val q = proba(); s.zakres.launch { s.konta.zaloguj(q("kier"), q("kierH")) }; czekaj(2500) }; s.nerdy = true; czekaj(200) }
        val r = m.poNumerze(p("linia", "3")) ?: m.ix.routes.first(); val pn = p("nazwa", r.sn[r.sn.size / 2]); val st = StopSel(pn, kod)
        ek.forEach { e -> s.nav.odNowa(); s.nav.okno = null; val blad = runCatching { when (e) {
            "lista" -> s.nav.wybierz(Sekcja.ROZKLADY)
            "home" -> s.okolica(m, pn)
            "homeblisko" -> { s.okolica(m, pn); czekaj(800); s.okolica.przybliz(s.okolica.l!![0].first); czekaj(800) }
            "homeslupek" -> { s.okolica(m, pn); czekaj(500); s.okolica.przybliz(s.okolica.l!![0].first); s.okolica.nr = s.okolica.slupki.first { it.st == s.okolica.l!![0].first }.nr; czekaj(800) }
            "homebrak" -> { s.okolica.l = null; s.okolica.p = null; s.okolica.blad = "Nie udało się ustalić położenia" }
            "homeszuka" -> { s.okolica.l = null; s.okolica.p = null; s.okolica.blad = null }
            "homeulub" -> { s.okolica(m, pn); val d = m.z.line(r).dirs[0]; listOf(0, d.pats[0].size / 2).forEach { i -> val u = Ulubiony(r.id, 0, d.pats[0][i], m.tt.name(d, d.pats[0][i])); if (!s.lubi(u)) s.przelacz(u) }; if (!s.lubi(st)) s.przelacz(st) }
            "logowanie" -> s.konta.okno = true
            "haslo" -> kotlinx.coroutines.runBlocking { val q = proba(); s.konta.zaloguj(q("login"), q("tymczasowe")) }.also { czekaj(300) }
            "ustnerdywl" -> { nerd(); s.nav.ustawienia(Dzial.NERDY) }
            "ustnerdywyl" -> { nerd(); s.nerdy = false; s.nav.ustawienia(Dzial.NERDY) }
            "konto" -> { if ((s.konta.konto?.role?.size ?: 0) < 3) { val q = proba(); s.konta.wyloguj(); s.zakres.launch { s.konta.zaloguj(q("szef"), q("szefH")) }; czekaj(2500) }; s.nav.ustawienia(Dzial.KONTO) }
            "linia" -> s.nav.idz(Ekran.Linia(r.id))
            "przystanek" -> s.nav.idz(Ekran.Rozklad(r.id, 0, m.tt.let { val d = m.z.line(r)!!.dirs[0]; val n = p("nazwa", ""); d.pats[0].firstOrNull { i -> m.tt.name(d, i) == n } ?: d.pats[0][d.pats[0].size / 2] }))
            "godzinykursu" -> { s.nav.idz(Ekran.Rozklad(r.id, 0, m.z.line(r).dirs[0].let { d -> d.pats[0].firstOrNull { i -> m.tt.name(d, i) == pn } ?: d.pats[0][d.pats[0].size / 2] })); czekaj(1500); c.onAllNodes(hasContentDescription("14:", substring = true))[0].performClick(); czekaj(800) }
            "brygady" -> { s.nav.idz(Ekran.Linia(r.id)); s.nav.idz(Ekran.Brygady(r.id)); czekaj(4500); c.onAllNodes(hasText("kurs", substring = true)).let { q -> if (q.fetchSemanticsNodes().isNotEmpty()) q[1].performClick() } }
            "mapawariant" -> { m.mapa; s.mapaLinii(listOf(r.id)); czekaj(3000); c.onNode(hasContentDescription(tr("Wybierz trasę"), substring = true)).performClick(); czekaj(600); c.onAllNodes(hasText(tr("Kurs"), substring = true) and hasClickAction())[0].performClick() }
            "stop" -> s.nav.idz(Ekran.Przystanek(st))
            "odjazdy" -> { s.wybranyDoOdjazdow = st; s.nav.wybierz(Sekcja.ODJAZDY) }
            "polaczenia" -> { s.nav.wybierz(Sekcja.POLACZENIA); czekaj(300); s.pol.miejsce(0, m.miejscePrzystanku(r.sn[1])); s.pol.miejsce(1, m.miejscePrzystanku(r.sn[r.sn.size - 2])); s.szukajPolaczen(m); val t0 = System.currentTimeMillis(); do czekaj(200) while (s.pol.trwa && System.currentTimeMillis() - t0 < 40000) }
            "polzwin" -> { s.nav.wybierz(Sekcja.POLACZENIA); s.pol.panel.ustaw(0) }
            "pamiec" -> { s.nav.ustawienia(Dzial.PAMIEC); s.wPamieci("ns", true); czekaj(4000) }
            "wiecej" -> { nerd(); s.wiecej = true }
            "takty" -> { nerd(); s.prefs.edit().putString("takty_$kod", """{"l":["6","12"],"t":"l","p":[],"h":true,"w":"gt","x":8,"z":false}""").commit(); s.nav.wybierz(Sekcja.TAKTY); czekaj(2500) }
            "taktyp" -> { nerd(); s.prefs.edit().putString("takty_$kod", """{"l":[],"t":"s","s":"$pn","p":[],"h":true,"w":"lt","x":3,"z":true}""").commit(); s.nav.wybierz(Sekcja.TAKTY); czekaj(2500) }
            "tablica", "tabwyglad", "tabzapisane", "tabplansze", "tabpelna" -> { nerd(); if (s.konta.dane?.let { DaneKonta.tablice(it) }.isNullOrEmpty()) listOf(Tablica(line = "171", mode = "flap", top = "Rumia", bottom = "Partyzantów"), Tablica(line = "127", mode = "amber", top = "Chełm Witosa", bottom = "przez Wrzeszcz PKP"), Tablica(line = "2", mode = "white", top = "JELITKOWO", bottom = "przez Traugutta", picto = "train"), Tablica(line = "6", mode = "color", color = "#d2001a", top = "Jelitkowo", bottom = "przez Wrzeszcz", case = "mixed")).forEach { s.konta.zmien(DaneKonta.zmianaTablicy(DaneKonta.nowaTablica(), it)); czekaj(50) }; s.nav.wybierz(Sekcja.TABLICA); czekaj(1500)
                fun dotknij(t: String) { c.onAllNodes(hasText(tr(t)).or(hasContentDescription(tr(t))) and hasClickAction())[0].performClick(); czekaj(900) }
                when (e) { "tabwyglad" -> dotknij("Wygląd"); "tabzapisane" -> { if (c.onAllNodes(hasText(tr("Zapisane")) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) dotknij("Zapisane"); dotknij("6 → JELITKOWO / PRZEZ WRZESZCZ") }; "tabplansze" -> { dotknij("Tekst"); dotknij("Dodaj planszę") }; "tabpelna" -> dotknij("Pełny ekran") } }
            "aktualnosci" -> s.nav.wybierz(Sekcja.AKTUALNOSCI)
            "mapa" -> s.nav.wybierz(Sekcja.MAPA)
            "mapalinia" -> s.mapaLinii(listOf(r.id))
            "mapastop" -> s.mapaPrzystanku(st)
            "kurs" -> m.bo.around(st, m.clock.nowM(), m.clock.nowM() + 600).firstOrNull()?.let { s.otworzKurs(it) }
            "miasta" -> s.nav.okno = Ekran.Miasta
            "ustawienia" -> s.nav.ustawienia()
            "ustpasek" -> { nerd(); s.ustawUklad(UkladPaska.z("HOME,ROZKLADY,ODJAZDY,MSIP|MAPA,POLACZENIA,AKTUALNOSCI,TAKTY|TABLICA")); s.nav.ustawienia(Dzial.PASEK) }
            "ustmiasto", "ustkonto", "ustwyglad", "ustrozklady", "ustmapa", "ustmsip", "ustogolne", "ustnerdy" -> s.nav.ustawienia(Dzial.valueOf(e.drop(3).uppercase()))
            "nowawersja" -> s.aktualizator.s = Aktualizator.S.Jest(Wydanie(99, "1.6", "", "", 8_600_000, listOf("x")))
            "bladinstalacji" -> s.aktualizator.s = Aktualizator.S.Blad("Instalację zablokowały zabezpieczenia systemu (np. Play Protect).", Wydanie(99, "1.6", "x.apk", "", 8_600_000, listOf("x")), "INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed for file:///data/app/vmdl1234.tmp", true)
            "powiadomienia" -> { m.bo.around(st, m.clock.nowM() + 30, m.clock.nowM() + 600).take(2).forEach { s.przypomnienia.dodaj(m, it, null, 10) }; s.nav.ustawienia(Dzial.POWIADOMIENIA) }
            "przypomnij" -> { s.wybranyDoOdjazdow = st; s.nav.wybierz(Sekcja.ODJAZDY); czekaj(1500); s.przypomnij = m.bo.around(st, m.clock.nowM() + 25, m.clock.nowM() + 600).first() to null }
            "msipwybor" -> { s.jazda.koniec(); s.msipPrzystanek = st; s.nav.wybierz(Sekcja.MSIP); czekaj(2500) }
            "msip", "msipkoniec", "msipcel" -> { val t = m.clock.nowM(); val x = m.bo.around(st, t - 1, t + 600).first { it.r.id == r.id && it.run != null }.run!!; val i = if (e == "msipkoniec") x.off.size - 3 else x.off.size / 2; s.msip(m, m.bo.around(st, t - 200, t + 200).filter { it.r.id == r.id && it.run != null }.map { it.run!! }.distinctBy { it.key }.minBy { Math.abs(it.t0 + it.off[minOf(i, it.off.size - 2)] - t) }); czekaj(3500); if (e == "msipcel") s.jazda.wysiadam(s.jazda.hd + 2); czekaj(1500) }
            "powjazda" -> { val t = m.clock.nowM(); val x = m.bo.around(st, t - 1, t + 600).first { it.r.id == r.id && it.run != null }.run!!; val i = x.off.size / 2; s.msip(m, m.bo.around(st, t - 200, t + 200).filter { it.r.id == r.id && it.run != null }.map { it.run!! }.distinctBy { it.key }.minBy { Math.abs(it.t0 + it.off[minOf(i, it.off.size - 2)] - t) }); czekaj(2500); listOf("jasne" to 0x10, "ciemne" to 0x20).forEach { (n, noc) -> powiadomienieNaObraz(Powiadomienia.jazda(app, s), app, noc, File(kat, "pow_$n.png")) }; s.jazda.k?.let { s.jazda.wysiadam(it.last) } ; czekaj(300); powiadomienieNaObraz(Powiadomienia.jazda(app, s), app, 0x10, File(kat, "pow_cel.png")) }
            "przesuw" -> { s.nav.wybierz(Sekcja.HOME); s.okolica(m, pn); czekaj(1500); s.nav.wybierz(Sekcja.ROZKLADY); repeat(3) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeByFrame() }; org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(96); c.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureRoboImage(File(kat, "przesuw1.png").path) }
            "wiecej0" -> s.wiecej = true
            "m32" -> s.nav.idz(Ekran.Rozklad(m.poNumerze("M32")!!.id, 0, m.z.line(m.poNumerze("M32")!!).dirs[0].pats[0][2]))
            "laczenia" -> { s.nav.wybierz(Sekcja.ROZKLADY); czekaj(4000); przewinDo(c, hasText(tr("Opcje łączeń")), ::czekaj); c.onAllNodes(hasScrollToIndexAction())[0].performTouchInput { swipeUp() } }
            "laczenie" -> s.nav.idz(Ekran.Lacznie(p("razem", "3,8").split(',').map { m.poNumerze(it)!!.id }))
            "rozkladlaczenia", "kurslaczenia" -> { s.nav.idz(Ekran.RozkladLacznie(p("razem", "3,8").split(',').map { m.poNumerze(it)!!.id }, 0, 3)); if (e == "kurslaczenia") { czekaj(1500); c.onAllNodes(hasClickActionLabel("Wyróżnij kursy linii", true))[0].performClick(); c.onAllNodes(hasContentDescription("15:", substring = true))[1].performClick() } }
            "opcjelaczen" -> { s.laczenie(m.laczenia.nowe(listOf("6", "12")), true); s.laczenie(m.laczenia.nowe(listOf("2", "6")), true); s.nav.idz(Ekran.OpcjeLaczen) }
            "szukane" -> { listOf(Ostatnie.Wpis(r.id), Ostatnie.Wpis(null, pn), Ostatnie.Wpis(null, "Brama Wyżynna", "01")).forEach { s.ostatnie.dodaj(kod, it) }; s.szukanie.otworz() }
            "szukajrazem" -> { s.szukanie.otworz(); s.szukanie.q = androidx.compose.ui.text.input.TextFieldValue("3+8") }
            "szukaj" -> { s.szukanie.otworz(); s.szukanie.q = androidx.compose.ui.text.input.TextFieldValue("dw") }
        } }.exceptionOrNull(); if (blad != null) { if (p("jezyk", "pl") == "pl") throw blad; println("BŁĄD $e: ${blad.message?.take(160)}") }; zdj(e); s.szukanie.zamknij(); s.wiecej = false; s.konta.okno = false; s.przypomnij = null; s.aktualizator.s = Aktualizator.S.Nic; if (e == "ustpasek") s.ustawUklad(UkladPaska.DOMYSLNY); if (e == "haslo") s.konta.wyloguj() }
        // inny język (-Pjezyk=de): teksty, które zostały po polsku, bez nazw przystanków i numerów
        Slowa.brak?.let { b -> val nazwy = m.bo.stopNames; File(kat, "brak_${p("jezyk", "pl")}.txt").writeText(b.filter { x -> x !in nazwy && x.any { it.isLetter() } && !x.matches(Regex("[A-Z]{0,3}\\d+[A-Z]?|[A-Z]{1,4}")) }.sorted().joinToString("\n") { it.replace("\n", "⏎") } + "\n") }
    }
}

/** własna treść powiadomienia (zwinięta i rozwinięta) narysowana na tle w kolorze panelu powiadomień */
fun powiadomienieNaObraz(n: android.app.Notification, c: android.content.Context, noc: Int, f: File) { val cf = android.content.res.Configuration(c.resources.configuration).apply { uiMode = noc }; val cx = android.view.ContextThemeWrapper(c.createConfigurationContext(cf), if (noc == 0x20) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light); val g = c.resources.displayMetrics.density; val w = (300 * g).toInt()
    @Suppress("DEPRECATION") val v = listOf(n.contentView, n.bigContentView).map { it.apply(cx, android.widget.FrameLayout(cx)).apply { measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)); layout(0, 0, measuredWidth, measuredHeight) } }; val o = (16 * g).toInt()
    val b = android.graphics.Bitmap.createBitmap(w + 2 * o, v.sumOf { it.height } + 3 * o, android.graphics.Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(b); k.drawColor(if (noc == 0x20) 0xFF2B2F36.toInt() else 0xFFC2C7CE.toInt()); var y = o; v.forEach { k.save(); k.translate(o.toFloat(), y.toFloat()); it.draw(k); k.restore(); y += it.height + o; println("  ok powiadomienie: wysokość ${(it.height / g).toInt()} dp") }; f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }

/** przewija pierwszą listę po jednym elemencie, aż widać [co] – performScrollToNode przy ręcznie sterowanym zegarze nigdy się nie kończy */
fun przewinDo(c: androidx.compose.ui.test.junit4.ComposeTestRule, co: androidx.compose.ui.test.SemanticsMatcher, czekaj: (Long) -> Unit) { for (i in 0..400) { if (c.onAllNodes(co).fetchSemanticsNodes().isNotEmpty()) return; if (runCatching { c.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(i) }.isFailure) break; czekaj(30) }; error("nie ma na liście: ${co.description}") }

/** element z podanym opisem dotknięcia („dotyk(\"…\")” ustawia go zamiast nazwy) */
fun hasClickActionLabel(t: String, poczatek: Boolean = false) = SemanticsMatcher("dotknięcie: $t") { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label?.let { if (poczatek) it.startsWith(t) else it == t } == true }

/** konta tylko z lokalnego serwera (node t/android/konta.mjs), nigdy z prawdziwego */
val SERWER_KONT = System.getProperty("zi.konta") ?: "http://127.0.0.1:8771/"
fun kontaTestowe(s: Stan, adres: String = SERWER_KONT) = Konta(s, SerwerKont(adres), object : Sejf { override fun zamknij(t: String) = t.reversed(); override fun otworz(t: String) = t.reversed() })
fun proba(): (String) -> String = com.google.gson.JsonParser.parseString(java.net.URL(SERWER_KONT + "_proba").readText()).asJsonObject.let { o -> { k -> o[k].asString } }
/** położenie 90 m od przystanku */
fun Stan.okolica(m: Miasto, n: String) { org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION); val x = m.bo.stopsNamed(n).first { it.lat != 0.0 }; okolica.dla(m.kod); kotlinx.coroutines.runBlocking { okolica.ustaw(m, Polozenie(x.lat + .0007, x.lon + .0006, 18f, System.currentTimeMillis())) } }
