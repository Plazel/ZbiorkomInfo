package io.github.plazel.zbiorkominfo

import android.location.Location
import android.location.LocationManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId

/** mKomputer: zmiana kierowcy od zalogowania do wylogowania – wybór kursu, przystanki, GPS, komunikaty, zmiany tras, meldunki, północ, ponowne uruchomienie. Serwery jak w TestKontaApki. -Pokno=… zmienia ekran, -Pmotyw=ciemny motyw. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestKomputera {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private var zle = 0; private fun ok(n: String, v: Boolean, x: Any? = "") { if (!v) zle++; println((if (v) "  ok  " else "ŹLE   ") + n + if (v) "" else " – $x") }

    /* zegar jest wspólny dla klas testów z tego samego procesu */ private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0; MKOMPUTER_JEST = false; MK_ADM = false; WIADOMOSCI_SA = false }
    /* mKomputer jest wyłączony w aplikacji; tu – jak po przywróceniu, razem z ustawieniami administratora */ @org.junit.Before fun wlacz() { MKOMPUTER_JEST = true; MK_ADM = true; WIADOMOSCI_SA = true }

    @Test fun zmiana() {
        val kat = System.getProperty("zi.zrzuty") ?: return; val okno = System.getProperty("zi.okno")?.ifEmpty { null } ?: "w390dp-h844dp-xhdpi"; RuntimeEnvironment.setQualifiers(okno); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:8770"; Feeds.RELAY = false; val poziom = okno.substringAfter("w").substringBefore("dp").toInt() > 640
        var od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }   // zegar aplikacji idzie razem z zegarami ekranu i systemu – szybciej niż prawdziwy
        val app = RuntimeEnvironment.getApplication()!!; val pr = app.getSharedPreferences("zi", 0); pr.edit().putString("miasto", "gda").putString("motyw", System.getProperty("zi.motyw")?.ifEmpty { null } ?: "jasny").commit(); shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.POST_NOTIFICATIONS); val lm = app.getSystemService(LocationManager::class.java)!!; listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { shadowOf(lm).setProviderEnabled(it, it == LocationManager.GPS_PROVIDER) }
        fun stan() = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        val st = androidx.compose.runtime.mutableStateOf(stan()); var s = st.value; fun ciemny(x: Stan) = (x.motyw == "ciemny").let { if (x.widacMk) x.motywMk(it) else it }
        c.setContent { val x = st.value; androidx.compose.runtime.key(x) { Styl(ciemny(x), if (x.widacMk) x.akcentMk() else x.konta.akcent) { Skala { Powloka(x) } } } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { repeat((ms / 50).toInt().coerceAtLeast(1)) { od += 50; org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
        fun az(ms: Long = 15000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(50); return f() }
        fun zdj(n: String) { czekaj(900); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "mk_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        fun jest(t: String, sub: Boolean = false) = c.onAllNodes(hasText(t, sub) or hasContentDescription(t, sub)).fetchSemanticsNodes().isNotEmpty()
        fun dotknij(t: String, sub: Boolean = false, nr: Int = 0, poMs: Long = 500, ost: Boolean = false) { val l = c.onAllNodes((hasText(t, sub) or hasContentDescription(t, sub)) and hasClickAction() and !hasSetTextAction()); val n = l.fetchSemanticsNodes().size; if (n <= nr) { ok("jest do dotknięcia: $t", false, n); return }; l[if (ost) n - 1 else nr].performClick(); czekaj(poMs) }
        fun wstecz() { c.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj(500) }
        fun miejsce(la: Double, lo: Double, dokl: Float = 8f, kier: Float? = null) { shadowOf(lm).simulateLocation(Location(LocationManager.GPS_PROVIDER).apply { latitude = la; longitude = lo; accuracy = dokl; time = od; elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos(); if (kier != null) { bearing = kier; speed = 8f } }); czekaj(1050) }
        az(30000) { s.miasto != null }; val m = s.miasto!!; ok("gość nie ma mKomputera", !s.jest(Sekcja.MKOMPUTER) && Sekcja.MSIP in s.uklad.tylko(s::jest).pasek + s.uklad.tylko(s::jest).wiecej)

        // zalogowanie kierowcy
        val q = proba(); val srv = SerwerKont(SERWER_KONT)
        fun adm(o: String) = srv.pytaj("PUT", "admin/ustawienia", q("adm"), JsonParser.parseString(o).asJsonObject)
        fun status(): JsonObject? = srv.pytaj("GET", "admin/statusy", q("adm"), null).o?.get(q("idk"))?.takeIf { it.isJsonObject }?.asJsonObject
        adm("""{"perm":{"ann":true,"spec":true,"mic":true,"free":true,"voice":true,"city":true,"cityId":null},"awr":[],"msgs":null}"""); s.nav.wybierz(Sekcja.ODJAZDY); var w: Boolean? = null; s.zakres.launch { w = s.konta.zaloguj(q("kier"), q("kierH")) }; az { w != null }; czekaj(1500)
        ok("kierowca zaczyna od mKomputera", w == true && s.nav.sekcja == Sekcja.MKOMPUTER, "$w ${s.nav.sekcja}"); val pas = s.uklad.tylko(s::jest); ok("mKomputer pierwszy na pasku, bez Odjazdów, Połączeń i mSIP", pas.pasek.first() == Sekcja.MKOMPUTER && (pas.pasek + pas.wiecej + pas.ukryte).none { it == Sekcja.ODJAZDY || it == Sekcja.POLACZENIA || it == Sekcja.MSIP }, pas.zapis()); zdj("1start")

        // wybór linii i brygady
        dotknij("6"); az { jest("Brygada", true) || s.komputer.wpis == "6" && c.onAllNodes(hasText(" – ", true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; czekaj(500); zdj("2linie"); dotknij("ABC"); zdj("3litery"); dotknij("123")
        val r = m.poNumerze("6")!!; dotknij(r.ends.distinct().joinToString(" – ")); ok("po linii – brygady", az { jest("Wybierz brygadę") && jest("6/01") }); zdj("4brygady"); val br = m.brygady(r, m.clock.today())!!.linii("6"); ok("wszystkie brygady linii", br.isNotEmpty(), br.size)
        wstecz(); ok("wstecz – klawiatura z numerem", s.komputer.linia == null && s.komputer.wpis == "6" && jest("Wyczyść")); dotknij("Wyczyść"); listOf("6", "/", "3").forEach { dotknij(it, poMs = 150) }; ok("brygada wpisana wprost", az { jest("Brygada 6/03") }); zdj("5brygadawpisana"); dotknij("Brygada 6/03"); ok("kursy brygady", az { jest("Brygada 6/03") && c.onAllNodes(hasText(" – ", true) and hasClickAction()).fetchSemanticsNodes().size > 3 }); czekaj(500); zdj("6kursy")
        dotknij(if (poziom) "Wyczyść" else "Numer linii lub brygady", !poziom); if (!poziom) dotknij("Wyczyść"); listOf("9", "9", "9").forEach { dotknij(it, poMs = 150, ost = true) }; ok("nieznana linia", az { jest("Nie ma takiej linii.") }); zdj("7brak"); dotknij("Wyczyść")

        // kurs bez brygady
        dotknij("6"); az { c.onAllNodes(hasText(r.ends[0], true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; dotknij(r.ends.distinct().joinToString(" – ")); az { jest("Wybierz brygadę") }; przewinDo(c, hasText("Kursy bez brygady"), ::czekaj); czekaj(200); dotknij("Kursy bez brygady"); ok("kursy linii z najbliższym na ekranie", az { jest("Wybierz kurs") && jest("14:2", true) }); zdj("8kursylinii"); wstecz(); ok("wstecz z kursów – brygady", jest("Wybierz brygadę")); wstecz()
        // kurs brygady w trasie
        val b0 = br.first { x -> x.kursy.any { it.od < 860 && it.przyj > 880 } }; val kb = b0.kursy.first { it.od < 860 && it.przyj > 880 }; s.komputer.linia = r; s.komputer.brygada = b0; ok("lista kursów brygady", az { jest("${kb.z} – ${kb.dokad}") }); czekaj(400); val run = m.kursBrygady(kb, m.clock.today())!!; dotknij(BoardTime.clock(kb.od.toDouble()), true); ok("kurs rozpoczęty", az { s.komputer.b != null } && s.komputer.b!!.brygada == b0.nazwa && s.komputer.b!!.p == 0, s.komputer.b?.brygada)
        val k = s.komputer; fun b() = k.b!!
        val teraz = m.clock.nowM(); val j = (1 until b().last).first { b().t(it) > teraz }; k.dotknij(j); czekaj(1200); ok("dotknięty przystanek jest następny", b().j == j && !b().stoi, b().p); zdj("9jazda"); val sz = c.onAllNodes(hasText(BoardTime.clock(b().t(j)))).fetchSemanticsNodes(); ok("przystanek na liście", sz.isNotEmpty())
        dotknij("${BoardTime.clock(b().t(j))} ${b().st[j].name}, następny przystanek"); ok("drugie dotknięcie – pojazd stoi", b().j == j && b().stoi); dotknij("${BoardTime.clock(b().t(j + 2))} ${b().st[j + 2].name}"); ok("dotknięcie dalszego", b().j == j + 2 && !b().stoi); k.dotknij(j)
        ok("meldunek u administratora", az(9000) { status()?.get("s")?.asString == "run" }, status()); status()!!.let { x -> ok("linia, brygada, kierunek, przystanki", x["l"].asString == "6" && x["duty"].asString == b0.nazwa && x["dest"].asString == b().head && x["st"].asJsonArray.any { it.asJsonArray[2].asInt == 1 } && x["trips"].asJsonArray.size() == b0.kursy.size, x) }

        // GPS: dojazd do przystanku i odjazd
        val kurs = b().przebieg(m.ix, m.mapa); val sj = kurs.stops!!; (400 downTo 0 step 40).forEach { d -> kurs.atS(sj[j] - d).let { miejsce(it[0], it[1], kier = it[2].toFloat()) };  }; ok("GPS działa", k.gpsOk()); println("      po dojeździe p=${b().p} (stoi przy $j = ${2 * j})"); zdj("10gps"); czekaj(20000); kurs.atS(sj[j]).let { miejsce(it[0], it[1]) }; czekaj(500); (0..240 step 30).forEach { d -> kurs.atS(sj[j] + d).let { miejsce(it[0], it[1], kier = it[2].toFloat()) };  }; ok("po odjeździe – następny przystanek z GPS", b().j == j + 1 && !b().stoi, "p=${b().p}"); zdj("11gps2")

        // zgaszony ekran albo inna aplikacja: kurs prowadzony dalej, powiadomienie z przebiegiem; bez usługi miejsce stoi
        stanTestow = s; ok("usługa zamówiona przy rozpoczęciu kursu", generateSequence { shadowOf(app).nextStartedService }.any { it.component?.className == KomputerWTle::class.java.name })
        fun jedz(z: Int, d: Int) { var x = sj[z]; while (x < sj[d]) { kurs.atS(x).let { miejsce(it[0], it[1], kier = it[2].toFloat()) }; x += 45 }; kurs.atS(sj[d]).let { miejsce(it[0], it[1]) } }
        czekaj(20000); s.widac.value = false; czekaj(1200); val p1 = b().p; val j1 = b().j; jedz(j1, j1 + 1); ok("bez usługi poza ekranem nic się nie dzieje", b().p == p1, "$p1 ${b().p}"); s.widac.value = true; czekaj(1200); k.dotknij(j1); czekaj(20000)
        val us = org.robolectric.Robolectric.buildService(KomputerWTle::class.java).create().startCommand(0, 1); ok("usługa działa", KomputerWTle.dziala); s.widac.value = false; czekaj(1200); val p2 = b().p; jedz(j1, j1 + 2); ok("miejsce zmienia się przy zgaszonym ekranie", b().p >= p2 + 2, "$p2 ${b().p}"); ok("mikrofon wyłączony", !k.mikrofon)
        val nm = app.getSystemService(android.app.NotificationManager::class.java)!!; czekaj(300); val po = shadowOf(nm).getNotification(Powiadomienia.NR_KURSU); val ty = po?.extras?.getCharSequence("android.title")?.toString() ?: ""; ok("powiadomienie z aktualnym przystankiem", b().st[b().j].name in ty, ty); ok("kierunek i godzina", po?.extras?.getCharSequence("android.text").toString().let { b().head in it && BoardTime.clock(b().t(b().j)) in it }, po?.extras?.getCharSequence("android.text")); powiadomienieNaObraz(po!!, app, 0x10, File(kat, "mk_powiadomienie.png")); ok("przycisk „Zakończ kurs”", po.actions.map { it.title.toString() } == listOf("Zakończ kurs"))
        od += 0; s.widac.value = true; us.destroy(); ok("usługa zatrzymana", !KomputerWTle.dziala); czekaj(1200); k.dotknij(j)

        // menu, komunikaty, wygląd
        dotknij("Menu"); ok("menu", jest("Wymelduj") && jest("Zmiana trasy") && jest("Mikrofon")); zdj("12menu"); dotknij("Ustawienia", ost = true); zdj("13ustawienia"); dotknij("Zapowiedzi", ost = true); zdj("14zapowiedzi"); dotknij("Męski"); ok("własny głos", k.zap("voice") == "m"); wstecz(); ok("wstecz – ustawienia", k.panel == PanelMk.USTAWIENIA); dotknij("Wygląd"); zdj("15wyglad"); dotknij("Ciemny"); ok("motyw samego mKomputera", s.motywMk(false) && s.motyw != "ciemny" || System.getProperty("zi.motyw") == "ciemny"); dotknij("Niebieski", poMs = 1800); zdj("16ciemny"); ok("wygląd na koncie", s.konta.dane?.get("st")?.asJsonObject?.get("ztm.mkLook")?.asJsonObject?.get("ac")?.asString == "#1565c0", s.konta.dane)
        dotknij("Jak aplikacja"); wstecz(); wstecz(); wstecz(); ok("wstecz zamyka panele", k.panel == null && s.nav.sekcja == Sekcja.MKOMPUTER); dotknij("Komunikaty specjalne"); zdj("17komunikaty"); wstecz(); dotknij("Menu"); dotknij("Pełny ekran"); ok("pełny ekran bez paska sekcji", k.pelny && !jest("Rozkłady")); zdj("18pelny"); wstecz(); ok("wstecz – koniec pełnego ekranu", !k.pelny && jest("Rozkłady"))
        // wiadomość od administratora
        val ow = srv.pytaj("POST", "admin/komunikat", q("adm"), JsonParser.parseString("""{"text":"Objazd ulicą Kartuską od godziny 15:00.","ack":true,"to":["${q("idk")}"]}""").asJsonObject); ok("wiadomość wysłana", ow.ok, "${ow.st} ${ow.o}"); var g = false; s.zakres.launch { s.konta.odswiez(true); g = true }; az { g }; az(5000) { s.konta.nowe > 0 }; ok("nowa wiadomość na przycisku", jest("Wiadomości od administratora, nowe: 1"), s.konta.nowe); zdj("19nowa"); dotknij("Wiadomości od administratora", true); zdj("20wiadomosc"); dotknij("Potwierdź", poMs = 1500); ok("potwierdzona", s.konta.nowe == 0 && s.konta.wiadomosci.first().potwierdzony); wstecz()

        // zmiany trasy
        dotknij("Menu"); dotknij("Zmiana trasy"); zdj("21trasa"); dotknij("Zmiana trasy ze zmianą krańca"); czekaj(500); zdj("22kraniec"); c.onNode(hasSetTextAction()).performTextInput("Chełm W"); czekaj(500); dotknij("Chełm Witosa"); ok("nowy kraniec", k.zmiana?.k == 2 && k.cel(b()) == "Chełm Witosa"); zdj("23nowykraniec"); wstecz(); wstecz(); ok("kierunek na tablicy", jest("Kierunek: Chełm Witosa")); dotknij("Menu"); dotknij("Zmiana trasy"); dotknij("Zmiana trasy ze zmianą krańca"); ok("wyłączona", k.zmiana == null)
        dotknij("Zmiana trasy ze zmianą krańca i obsługą wszystkich przystanków"); ok("sieć połączeń", az(20000) { jest("Nowy kraniec") }); dotknij("Nowy kraniec", true); az { c.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }; czekaj(500); zdj("24osiagalne"); c.onNode(hasSetTextAction()).performTextInput("Oliwa"); czekaj(500); dotknij("Oliwa"); zdj("25objazd"); val p0 = b().j; val id0 = b().ids[p0]; dotknij("Zastosuj", poMs = 1500); ok("objazd do nowego krańca", k.zmiana?.k == 4 && b().orig != null && b().head == "Oliwa" && b().ids[b().j] == id0, "${k.zmiana?.k} ${b().head} ${b().ids[b().j]} $id0"); val t = b().off; ok("minuty rosną", (1 until t.size).all { t[it] >= t[it - 1] }); wstecz(); wstecz(); czekaj(1500); zdj("26poobjezdzie")
        val dl = b().przebieg(m.ix, m.mapa); val prosto = (1 until dl.lat.size).maxOf { distM(dl.lat[it - 1], dl.lon[it - 1], dl.lat[it], dl.lon[it]) }; ok("trasa objazdu po ulicach", prosto < 700, prosto); ok("meldunek z nowym kierunkiem", az(30000) { status()?.get("dest")?.asString == "Oliwa" }, status()?.get("dest"))

        // ponowne uruchomienie w trakcie kursu
        val przed = b(); s = stan(); st.value = s; az(30000) { s.miasto != null }; ok("kurs wraca po ponownym uruchomieniu", az { s.komputer.b != null && s.komputer.zmiana?.k == 4 } && s.nav.sekcja == Sekcja.MKOMPUTER && s.komputer.b!!.let { it.ids == przed.ids && it.brygada == przed.brygada && Math.abs(it.p - przed.p) <= 2 }, "${s.nav.sekcja} ${s.komputer.b?.p} ${przed.p}"); zdj("27powrot")
        // trasa od administratora
        val k2 = s.komputer; k2.zmienTrase(null); val o = k2.b!!; val ps = o.ids.toMutableList().apply { removeAt(o.last - 3) }; adm("""{"awr":[{"id":"zmiana01","c":"gda","r":"${r.id}","d":${o.run?.di ?: 0},"h":"${o.head}","ps":${ps.map { "\"$it\"" }},"on":true}]}"""); ok("zmiana administratora w ciągu 15 s", az(17000) { k2.trasaAdm != null }, s.konta.konto?.mk); dotknij("Menu"); dotknij("Zmiana trasy"); zdj("28admin"); dotknij("Zmiana trasy ze zmianą zapowiedzi"); ok("trasa administratora", k2.zmiana?.k == 3 && k2.b!!.ids.size == ps.size); wstecz(); wstecz(); k2.zmienTrase(null)
        // miasto przypisane przez administratora
        adm("""{"perm":{"city":false,"cityId":"gdy","spec":false,"voice":false,"mic":false}}"""); ok("miasto przypisane kierowcy", az(20000) { s.kod == "gdy" } && k2.b == null, s.kod); s.wybierz("gda"); ok("i bez zmiany", s.kod == "gdy"); az(30000) { s.miasto?.kod == "gdy" }; adm("""{"perm":{"city":true,"cityId":null,"spec":true,"voice":true,"mic":true},"awr":[]}"""); az(17000) { s.miastoStale == null }; s.wybierz("gda"); az(30000) { s.miasto?.kod == "gda" }
        // północ
        val m2 = s.miasto!!; od += ((1438.5 - m2.clock.nowM()) * 60000).toLong(); czekaj(300); val dz = m2.clock.today(); val rn = Bieg.kursyDnia(m2.bo, m2.poNumerze("6")!!).last { it.t0 < 1436 && it.t0 + it.off.last() > 1445 }; k2.zacznij(m2, rn, null); val js = (1 until rn.off.size).first { rn.t0 + rn.off[it] > 1439 }; k2.dotknij(js); czekaj(800); val op0 = m2.clock.nowM() - k2.b!!.t(js); od += 120_000; czekaj(2500); ok("po północy te same przystanki, godziny z nowego dnia", m2.clock.today() == dz + 1 && k2.b!!.t0 == rn.t0 - 1440 && Math.abs(m2.clock.nowM() - k2.b!!.t(js) - op0 - 2) < .2, "${k2.b!!.t0} ${rn.t0}"); zdj("29polnoc")
        // „Zakończ kurs” z powiadomienia; kurs dawno skończony nie trzyma usługi
        val us2 = org.robolectric.Robolectric.buildService(KomputerWTle::class.java, android.content.Intent(app, KomputerWTle::class.java).setAction(WTle.KONIEC)); stanTestow = s; ok("kurs trwa przed zakończeniem", k2.b != null && KomputerWTle.potrzebna(s)); us2.create().startCommand(0, 1); ok("zakończony z powiadomienia, linia zostaje", k2.b == null && !KomputerWTle.dziala && !KomputerWTle.potrzebna(s)); us2.destroy(); czekaj(500)
        k2.zacznij(m2, Bieg.kursyDnia(m2.bo, m2.poNumerze("6")!!).first { it.t0 + it.off.last() + 100 < m2.clock.nowM() + 1440 }, null); czekaj(300); val sk = k2.b!!; ok("kurs zapomniany", (m2.clock.nowM() > sk.t(sk.last) + 90) == k2.zapomniany); 
        // wymeldowanie
        dotknij("Menu"); dotknij("Wymelduj"); ok("wymeldowanie", k2.b == null && k2.wpis.isEmpty()); ok("znika u administratora", az(9000) { status() == null }, status()); s.konta.wyloguj(); czekaj(500); ok("po wylogowaniu – zwykła aplikacja", !s.jest(Sekcja.MKOMPUTER) && s.jest(Sekcja.ODJAZDY) && s.nav.sekcja != Sekcja.MKOMPUTER, s.nav.sekcja)
        println("niezaliczone: $zle"); assertTrue("$zle", zle == 0) }
}
