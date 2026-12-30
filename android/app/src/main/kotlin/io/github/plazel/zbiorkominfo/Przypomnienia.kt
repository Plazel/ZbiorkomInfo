package io.github.plazel.zbiorkominfo

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime

/** Zgoda na powiadomienia: przy pierwszym włączeniu prośba systemu; odrzucona na stałe – ustawienia telefonu. */
@Composable
fun zgodaNaPowiadomienia(f: (Boolean) -> Unit): () -> Unit { val c = LocalContext.current; val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) runCatching { c.startActivity(Powiadomienia.ustawienia(c)) }; f(ok) }
    return { if (Powiadomienia.zgoda(c)) f(true) else if (Build.VERSION.SDK_INT >= 33) l.launch(Manifest.permission.POST_NOTIFICATIONS) } }

/** Liczba minut wpisywana albo zmieniana przyciskami (przytrzymanie – szybciej). [zmien] dostaje null, gdy wpisana wartość jest spoza 1–[max]. */
@Composable
fun PoleMinut(v: Int, max: Int, zmien: (Int?) -> Unit) { val k = Zi.k; val c = LocalContext.current; val fm = LocalFocusManager.current; var t by remember { mutableStateOf(TextFieldValue("$v")) }; var f by remember { mutableStateOf(false) }; val n = t.text.toIntOrNull(); val dobra = n != null && n in 1..max
    LaunchedEffect(n, max) { zmien(n?.takeIf { it in 1..max }) }
    fun krok(o: Int): Boolean { val x = ((t.text.toIntOrNull() ?: 0) + o).coerceIn(1, max); if ("$x" == t.text) return false; t = TextFieldValue("$x", TextRange("$x".length)); return true }
    @Composable fun guzik(ik: String, opis: String, o: Int, on: Boolean) { val s = remember { MutableInteractionSource() }; val nac by s.collectIsPressedAsState(); var dlugo by remember { mutableStateOf(false) }; val rob by rememberUpdatedState { krok(o) }
        LaunchedEffect(nac) { if (nac) { dlugo = false; delay(450); while (rob()) { dlugo = true; tik(c); delay(90) } } }
        Box(Modifier.size(64.dp, 68.dp).semantics { contentDescription = opis }.background(if (nac) k.fg.copy(alpha = .08f) else Color.Transparent).clickable(s, null, on || nac, role = Role.Button) { if (!dlugo) { rob(); tik(c) }; dlugo = false }, Alignment.Center) { Ikona(ik, 24.dp, if (on) k.fg else k.fg.copy(alpha = .3f)) } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Row(Modifier.fillMaxWidth().rog().background(k.panel).ramka(if (!dobra) k.alert else if (f) k.fg else k.line), verticalAlignment = Alignment.CenterVertically) { guzik("minus", "Mniej minut", -1, (n ?: 0) > 1)
            BasicTextField(t, { x -> val z = x.text.filter { it.isDigit() }.take(3); t = if (z == x.text) x else TextFieldValue(z, TextRange(z.length)) }, Modifier.weight(1f).onFocusChanged { if (it.isFocused && !f) t = t.copy(selection = TextRange(0, t.text.length)); f = it.isFocused }.semantics { contentDescription = "Minut przed odjazdem" }, textStyle = TextStyle(k.fg, 30.sp, FontWeight.Bold, fontFamily = Roboto, textAlign = TextAlign.End), singleLine = true, cursorBrush = SolidColor(k.fg),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { fm.clearFocus() }, decorationBox = { i -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Box(Modifier.width(IntrinsicSize.Min).widthIn(min = 20.dp)) { i() }; T("min", size = 18.sp, color = k.muted) } })
            guzik("dodaj", "Więcej minut", 1, (n ?: 0) < max) }
        if (!dobra) T("Podaj liczbę minut od 1 do $max.", color = k.alert) } }

/** najwięcej minut przed odjazdem */ private const val NAJWIECEJ = 180

/** „Przypomnij o odjeździe”: ile minut wcześniej; ustawione przypomnienie można tu wyłączyć. */
@Composable
fun OknoPrzypomnienia(s: Stan, m: Miasto, b: Board, town: String?, zamknij: () -> Unit) { val jest = s.przypomnienia.dla(b, m.kod); var za by remember { mutableDoubleStateOf(b.t - m.clock.nowM()) }; CoCzas(5000, b) { za = b.t - m.clock.nowM() }; /* najpóźniej za pół minuty od teraz */ val max = (Math.ceil(za - .5).toInt() - 1).coerceAtMost(NAJWIECEJ); var przed by remember { mutableStateOf<Int?>((jest?.przed ?: s.przedMin).coerceIn(1, maxOf(1, max))) }
    val dodaj = zgodaNaPowiadomienia { val n = przed; if (it && n != null) { s.przedMin = n; s.przypomnienia.dodaj(m, b, town, n) }; zamknij() }; val k = Zi.k
    Okno(zamknij) { Row(verticalAlignment = Alignment.CenterVertically) { T("Przypomnij o odjeździe", Modifier.weight(1f), 17.sp, FontWeight.Bold); Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp, onClick = zamknij) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Znak(b.r, m.pal, 36.dp); Column(Modifier.weight(1f)) { T(b.head, size = 15.5.sp, w = FontWeight.Medium, max = 2); T(b.stop + if (b.pole.isNotEmpty()) " ${b.pole}" else "", size = 14.sp, color = k.muted, max = 2) }; T(BoardTime.clock(b.t), size = 17.sp, w = FontWeight.Medium) }
        if (max < 1) T("Do odjazdu zostało za mało czasu.") else { Podtytul("Minut przed odjazdem", Modifier.padding(top = 4.dp)); PoleMinut(przed ?: 1, max) { przed = it }; przed?.let { T("Powiadomienie o ${BoardTime.clock(b.t - it)}") } }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { if (jest != null) PrzyciskT("Wyłącz", glowny = false) { s.przypomnienia.usun(listOf(jest)); zamknij() }; if (max >= 1) PrzyciskT(if (jest != null) "Zapisz" else "Przypomnij", enabled = przed != null) { dodaj() } } } }

/** Ustawienia → Powiadomienia: rodzaje i lista przypomnień. */
@Composable
fun UstawieniaPowiadomien(s: Stan) { val k = Zi.k; val c = LocalContext.current; var on by remember { mutableStateOf(Powiadomienia.wlaczone(c)) }; CoCzas(2000) { on = Powiadomienia.wlaczone(c) }
    val jazda = zgodaNaPowiadomienia { if (it) { s.powJazda = true; JazdaWTle.sprawdz(s) } }; val utr = zgodaNaPowiadomienia { if (it) { s.powUtrudnienia = true; Utrudnienia.ustaw(c, true) } }
    Column {
        if (!on) Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) { T("Powiadomienia aplikacji są wyłączone w telefonie."); PrzyciskT("Włącz powiadomienia") { runCatching { c.startActivity(Powiadomienia.ustawienia(c)) } } }
        if (s.jest(Sekcja.MSIP)) { Przelacznik("Przebieg jazdy na ekranie blokady (mSIP)", s.powJazda && on) { if (it) jazda() else { s.powJazda = false; JazdaWTle.sprawdz(s) } }; Kreska() }
        Przelacznik("Utrudnienia na ulubionych liniach (sprawdzane co godzinę, od 5:00 do 23:00)", s.powUtrudnienia && on) { if (it) utr() else { s.powUtrudnienia = false; Utrudnienia.ustaw(c, false) } }; Kreska()
        Row(Modifier.fillMaxWidth().dotyk { runCatching { c.startActivity(Powiadomienia.ustawienia(c)) } }.padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Dźwięki i wibracje", Modifier.weight(1f)); Ikona("prawo", 14.dp, k.muted) }
        T("Przypomnienie: ile minut przed odjazdem", Modifier.padding(top = 22.dp, bottom = 8.dp), 15.5.sp, FontWeight.Medium); PoleMinut(s.przedMin, NAJWIECEJ) { if (it != null) s.przedMin = it }
        val l = s.przypomnienia.l; if (l.isEmpty()) T("Brak przypomnień", Modifier.padding(top = 16.dp), color = k.muted) else Column(Modifier.padding(top = 10.dp)) { l.forEach { p -> val r = s.miasto?.takeIf { it.kod == p.kod }?.let { m -> m.ix.byId[p.r]?.let { it to m.pal } }; val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(p.kiedy), ZEGAR().zone)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(40.dp), Alignment.Center) { if (r != null) Znak(r.first, r.second, 32.dp, stale = p.n.length <= 4) else T(p.n, w = FontWeight.Bold) }; Column(Modifier.weight(1f)) { T(p.kier, size = 15.5.sp, w = FontWeight.Medium, max = 2); T(p.st + (if (p.slup.isNotEmpty()) " ${p.slup}" else "") + (if (p.kod != s.kod) ", ${Cities.name(p.kod)}" else ""), size = 13.5.sp, color = k.muted, max = 1) }
                Column(horizontalAlignment = Alignment.End) { T("%02d:%02d".format(t.hour, t.minute), size = 15.5.sp, w = FontWeight.Medium); T("${p.przed} min wcześniej", size = 12.5.sp, color = k.muted) }; Przycisk("usun", "Usuń przypomnienie", size = 40.dp, ic = 18.dp) { s.przypomnienia.usun(listOf(p)) } }; Kreska() } }
        if (!s.przypomnienia.mozna()) T("Telefon nie pozwala na dokładne budziki – przypomnienie może przyjść kilka minut później.", Modifier.padding(top = 12.dp)) } }
