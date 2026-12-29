package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.DaneKonta.tak

/** Konta aplikacji na prawdziwym kodzie serwera: node t/android/konta.mjs, potem ./uruchom.sh TestKont http://127.0.0.1:8771/ */
fun main(a: Array<String>) { val s = SerwerKont(a.getOrElse(0) { "http://127.0.0.1:8771/" }); var zle = 0; fun ok(n: String, v: Boolean, x: Any? = "") { if (!v) zle++; println((if (v) "  ok  " else "ŹLE   ") + n + if (v) "" else " – $x") }
    val p = JsonParser.parseString(String(Http.get(s.base + "_proba")!!.body)).asJsonObject; fun t(k: String) = p.s(k)!!
    ok("złe hasło", s.zaloguj(t("login"), "nie-to").st == 401); val l = s.zaloguj(" " + t("login") + " ", t("tymczasowe")); val ses = l.o?.s("session") ?: ""; ok("hasło jednorazowe", ses.isNotEmpty(), l.st)
    ok("hasło jednorazowe działa raz", s.zaloguj(t("login"), t("tymczasowe")).st == 401); val k = Konto(s.konto(ses).o!!); ok("konto wymaga własnego hasła", k.tymczasowe && k.rola == Rola.UZYTKOWNIK, k.o)
    val z = ZasadyHasla(k.mk?.get("pw")?.takeIf { it.isJsonObject }?.asJsonObject); val sl = s.haslo(ses, null, "ab"); ok("za słabe hasło odrzucone", sl.blad == "weak", sl.j); val h = z.nowe(); ok("wygenerowane hasło spełnia zasady", z.dobre(h) && h.length >= 12); ok("zmiana hasła", s.haslo(ses, null, h).ok)
    val ses2 = s.zaloguj(t("login"), h).o?.s("session") ?: ""; ok("logowanie własnym hasłem", ses2.isNotEmpty()); ok("po zmianie bez przymusu", !Konto(s.konto(ses2).o!!).tymczasowe)
    ok("zmiana ze złym starym hasłem", s.haslo(ses2, "zle", "nowe-haslo-9").let { it.st == 403 && it.blad == "old" })
    // dwa urządzenia i strona: zmiany się nie kasują
    val a1 = KontoDane(s, ses, s.dane(ses).o); val a2 = KontoDane(s, ses2, s.dane(ses2).o); val strona = JsonParser.parseString("""{"t":5,"nav":{"o":["hub"]},"hubUI":{"notes":[{"k":"p","h":"notatka"}]},"hub":{"gda":{"stops":[{"n":"Oliwa","poles":["01"],"id":"x1"}],"mini":[{"id":"gd2","di":0,"si":3}]}},"st":{"ztm.theme":"dark"}}""").asJsonObject; s.zapisz(ses, strona)
    val u = Ulubiony("gd6", 1, 7, "Brama Wyżynna"); a1.zmien(DaneKonta.zmiana("gda", u, true)); ok("widać od razu, przed zapisem", DaneKonta.rozklady(a1.d, "gda") == listOf(u)); ok("zapis", a1.zapisz() && a1.doZapisu.isEmpty())
    a2.zmien(DaneKonta.zmiana("gda", UlubionyP("Opera Bałtycka"), true), DaneKonta.zmiana(k, Rola.UZYTKOWNIK, "ztm.hideVar", true)); ok("zapis z drugiego urządzenia", a2.zapisz())
    val d = s.dane(ses).o!!; ok("zmiany ze strony, z obu telefonów i nieznane pola zostają", DaneKonta.rozklady(d, "gda").map { it.id } == listOf("gd2", "gd6") && DaneKonta.przystanki(d, "gda").map { it.n } == listOf("Oliwa", "Opera Bałtycka") && "notatka" in d.toString() && d.has("nav") && DaneKonta.ustawienia(d, k, k.rola)!!.let { it.tak("ztm.hideVar") == true && it.s("ztm.theme") == "dark" }, d)
    ok("odświeżenie pokazuje cudze zmiany", a1.odswiez() && DaneKonta.przystanki(a1.d, "gda").size == 2); ok("drugie odświeżenie – bez zmian", !a1.odswiez()); a1.zmien(DaneKonta.zmiana("gda", Ulubiony("gd2", 0, 3), false), DaneKonta.zmiana("gda", UlubionyP("Oliwa"), false)); a1.zapisz(); a2.odswiez(); ok("usunięcie", DaneKonta.rozklady(a2.d, "gda") == listOf(u) && DaneKonta.przystanki(a2.d, "gda").size == 1, a2.d)
    // brak połączenia
    val br = SerwerKont("http://127.0.0.1:9/"); val b = KontoDane(br, ses, null); b.zmien(DaneKonta.zmiana("gda", Ulubiony("gd9", 0, 1), true)); ok("bez połączenia nic nie ginie i nic nie jest zapisywane", !b.zapisz() && b.doZapisu.size == 1 && !b.gotowe && br.konto(ses).st == 0)
    val po = KontoDane(s, ses, null, b.doZapisu.map { JsonParser.parseString(it.toString()).asJsonObject }); po.odswiez(); ok("zmiana zrobiona bez połączenia zapisuje się po ponownym uruchomieniu", DaneKonta.rozklady(po.d, "gda").size == 2 && po.zapisz() && DaneKonta.rozklady(s.dane(ses).o!!, "gda").map { it.id } == listOf("gd6", "gd9"), po.d)
    // kod dostępu, role, komponenty
    val kod = s.zalogujKodem(t("kod")); ok("kod dostępu", kod.o?.s("session") != null, kod.st); ok("zły kod", s.zalogujKodem("zlykod-1234").st == 401 && s.zalogujKodem("zły kod!").st == 401)
    val sz = s.zaloguj(t("szef"), t("szefH")).o!!.s("session")!!; val ks = Konto(s.konto(sz).o!!); ok("administrator ma cztery role", ks.role.size == 4); val x = JsonObject(); DaneKonta.zastosuj(x, DaneKonta.zmiana(ks, Rola.KIEROWCA, "ztm.theme", "dark")); DaneKonta.zastosuj(x, DaneKonta.zmiana(ks, Rola.KIEROWCA, "ztm.lang", "de")); ok("ustawienia osobno dla roli", DaneKonta.ustawienia(x, ks, Rola.KIEROWCA)!!.s("ztm.theme") == "dark" && DaneKonta.ustawienia(x, ks, Rola.UZYTKOWNIK)!!.let { it.s("ztm.theme") == null && it.s("ztm.lang") == "de" }, x)
    val c = Komponenty(JsonParser.parseString("""{"guest":["jp"],"driver":["mk"]}""").asJsonObject); ok("komponenty", c.wylaczone("jp", null, Rola.UZYTKOWNIK) && !c.wylaczone("map", null, Rola.GOSC) && c.wylaczone("mk", null, Rola.GOSC) && c.wylaczone("mk", Konto(JsonParser.parseString("""{"role":"driver"}""").asJsonObject), Rola.KIEROWCA) && !Komponenty(null).wylaczone("mk", Konto(JsonParser.parseString("""{"role":"driver"}""").asJsonObject), Rola.KIEROWCA) && !c.wylaczone("jp", ks, Rola.ADMIN) && c.wylaczone("jp", ks, Rola.GOSC))
    // zawieszenie i wylogowanie
    val ki = s.zaloguj(t("kier"), t("kierH")).o!!.s("session")!!; val zw = s.pytaj("PUT", "admin/konta/" + t("idk"), t("adm"), JsonObject().apply { addProperty("susp", true) }); ok("konto zawieszone", zw.ok && Konto(s.konto(ki).o!!).zawieszone && s.dane(ki).st == 423, zw.st); ok("wylogowanie", s.wyloguj(ses).ok && s.konto(ses).st == 401)
    ok("ustawienia dla wszystkich", s.konfig().o?.has("comp") == true); repeat(10) { s.zaloguj(t("szef"), "zle") }; ok("10 nieudanych prób – przerwa", s.zaloguj(t("szef"), t("szefH")).st == 429)
    println("niezaliczone: $zle") }
