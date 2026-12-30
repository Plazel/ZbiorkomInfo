package io.github.plazel.zbiorkominfo

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Zgoda na powiadomienia: przy pierwszym włączeniu prośba systemu; odrzucona na stałe – ustawienia telefonu. */
@Composable
fun zgodaNaPowiadomienia(f: (Boolean) -> Unit): () -> Unit { val c = LocalContext.current; val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) runCatching { c.startActivity(Powiadomienia.ustawienia(c)) }; f(ok) }
    return { if (Powiadomienia.zgoda(c)) f(true) else if (Build.VERSION.SDK_INT >= 33) l.launch(Manifest.permission.POST_NOTIFICATIONS) } }

private val ILE = listOf(3, 5, 10, 15, 20)

/** „Przypomnij o odjeździe”: ile minut wcześniej; ustawione przypomnienie można tu wyłączyć. */
@Composable
fun OknoPrzypomnienia(s: Stan, m: Miasto, b: Board, town: String?, zamknij: () -> Unit) { val jest = s.przypomnienia.dla(b, m.kod); val za = b.t - m.clock.nowM(); val ile = ILE.filter { it < za - .5 }; var przed by remember { mutableIntStateOf(jest?.przed ?: s.przedMin.let { p -> if (p in ile) p else ile.lastOrNull() ?: 0 }) }
    val dodaj = zgodaNaPowiadomienia { if (it) { s.przedMin = przed; s.przypomnienia.dodaj(m, b, town, przed) }; zamknij() }; val k = Zi.k
    Okno(zamknij) { Row(verticalAlignment = Alignment.CenterVertically) { T("Przypomnij o odjeździe", Modifier.weight(1f), 17.sp, FontWeight.Bold); Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp, onClick = zamknij) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Znak(b.r, m.pal, 36.dp); Column(Modifier.weight(1f)) { T(b.head, size = 15.5.sp, w = FontWeight.Medium, max = 2); T(b.stop + if (b.pole.isNotEmpty()) " ${b.pole}" else "", size = 14.sp, color = k.muted, max = 2) }; T(BoardTime.clock(b.t), size = 17.sp, w = FontWeight.Medium) }
        if (ile.isEmpty()) T("Do odjazdu zostało za mało czasu.", color = k.muted) else { Podtytul("Minut przed odjazdem"); Wybor(ile.map { it to "$it" }, przed) { przed = it } }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { if (jest != null) PrzyciskT("Wyłącz", glowny = false) { s.przypomnienia.usun(listOf(jest)); zamknij() }; if (ile.isNotEmpty()) PrzyciskT(if (jest != null) "Zapisz" else "Przypomnij") { dodaj() } } } }

/** Ustawienia → Powiadomienia: rodzaje i lista przypomnień. */
@Composable
fun PowiadomieniaEkran(s: Stan) { val k = Zi.k; val c = LocalContext.current; var on by remember { mutableStateOf(Powiadomienia.wlaczone(c)) }; CoCzas(2000) { on = Powiadomienia.wlaczone(c) }
    val jazda = zgodaNaPowiadomienia { if (it) { s.powJazda = true; JazdaWTle.sprawdz(s) } }; val utr = zgodaNaPowiadomienia { if (it) { s.powUtrudnienia = true; Utrudnienia.ustaw(c, true) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).widthIn(max = 640.dp)) { Tytul("Powiadomienia", Modifier.padding(vertical = 16.dp))
        if (!on) Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) { T("Powiadomienia aplikacji są wyłączone w telefonie."); PrzyciskT("Włącz powiadomienia") { runCatching { c.startActivity(Powiadomienia.ustawienia(c)) } } }
        if (s.jest(Sekcja.MSIP)) { Przelacznik("Przebieg jazdy na ekranie blokady (mSIP)", s.powJazda && on) { if (it) jazda() else { s.powJazda = false; JazdaWTle.sprawdz(s) } }; Kreska() }
        Przelacznik("Utrudnienia na ulubionych liniach", s.powUtrudnienia && on) { if (it) utr() else { s.powUtrudnienia = false; Utrudnienia.ustaw(c, false) } }; if (s.powUtrudnienia && on) T("Komunikaty są sprawdzane raz na godzinę, od 5:00 do 23:00.", Modifier.padding(bottom = 10.dp), 14.sp, color = k.muted); Kreska()
        Row(Modifier.fillMaxWidth().dotyk { runCatching { c.startActivity(Powiadomienia.ustawienia(c)) } }.padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Dźwięki i wibracje", Modifier.weight(1f)); Ikona("prawo", 14.dp, k.muted) }
        Podtytul("Przypomnienia o odjazdach", Modifier.padding(top = 22.dp, bottom = 8.dp)); T("Minut przed odjazdem", Modifier.padding(bottom = 6.dp), 14.5.sp); Wybor(ILE.map { it to "$it" }, s.przedMin) { s.przedMin = it }
        val l = s.przypomnienia.l; if (l.isEmpty()) T("Brak przypomnień", Modifier.padding(top = 16.dp), color = k.muted) else Column(Modifier.padding(top = 10.dp)) { l.forEach { p -> val r = s.miasto?.takeIf { it.kod == p.kod }?.let { m -> m.ix.byId[p.r]?.let { it to m.pal } }; val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(p.kiedy), ZoneId.systemDefault())
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(40.dp), Alignment.Center) { if (r != null) Znak(r.first, r.second, 32.dp, stale = p.n.length <= 4) else T(p.n, w = FontWeight.Bold) }; Column(Modifier.weight(1f)) { T(p.kier, size = 15.5.sp, w = FontWeight.Medium, max = 1); T(p.st + (if (p.slup.isNotEmpty()) " ${p.slup}" else "") + (if (p.kod != s.kod) ", ${Cities.name(p.kod)}" else ""), size = 13.5.sp, color = k.muted, max = 1) }
                Column(horizontalAlignment = Alignment.End) { T("%d:%02d".format(t.hour, t.minute), size = 15.5.sp, w = FontWeight.Medium); T("${p.przed} min wcześniej", size = 12.5.sp, color = k.muted) }; Przycisk("usun", "Usuń przypomnienie", size = 40.dp, ic = 18.dp) { s.przypomnienia.usun(listOf(p)) } }; Kreska() } }
        if (!s.przypomnienia.mozna()) T("Telefon nie pozwala na dokładne budziki – przypomnienie może przyjść kilka minut później.", Modifier.padding(top = 12.dp), 14.sp, color = k.muted); Spacer(Modifier.height(32.dp)) } }
