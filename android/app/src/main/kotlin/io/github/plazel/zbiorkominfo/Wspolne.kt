package io.github.plazel.zbiorkominfo

import androidx.compose.ui.layout.layout
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.VibrationEffect
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** Działanie powtarzane co jakiś czas – tylko, gdy aplikacja jest na ekranie. */
@Composable
fun CoCzas(ms: Long, vararg klucze: Any?, f: suspend () -> Unit) { val o = LocalLifecycleOwner.current; LaunchedEffect(*klucze) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { f(); delay(ms) } } } }

/** Ponawia wczytanie, gdy telefon odzyska połączenie z internetem (tylko dopóki na ekranie jest komunikat o jego braku). */
@Composable
fun PoPowrocieSieci(ponow: () -> Unit) { val c = LocalContext.current; val f by rememberUpdatedState(ponow); val z = rememberCoroutineScope()
    DisposableEffect(c) { val cm = c.getSystemService(ConnectivityManager::class.java); var jest = cm.activeNetwork != null
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) { if (!jest) { jest = true; z.launch { delay(700); f() } } }
            override fun onLost(n: Network) { jest = false } }
        val ok = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess; onDispose { if (ok) cm.unregisterNetworkCallback(cb) } } }

/** Okno na środku ekranu: tło przyciemnione, bez zaokrągleń. */
@Composable
fun Okno(onEnd: () -> Unit, zamykane: Boolean = true, tresc: @Composable ColumnScope.() -> Unit) = Dialog(onEnd, DialogProperties(dismissOnBackPress = zamykane, dismissOnClickOutside = zamykane, usePlatformDefaultWidth = false)) {
    Column(Modifier.padding(16.dp).widthIn(max = 460.dp).fillMaxWidth().rog(Rog.okno).background(Zi.k.bg).ramka(Zi.k.line, r = Rog.okno).padding(20.dp), Arrangement.spacedBy(12.dp), content = tresc) }

/** Lista rozwijana: wybrana wartość ze strzałką, po dotknięciu lista. */
@Composable
fun Lista(opcje: List<String>, on: String, modifier: Modifier = Modifier, opis: String = "", wybierz: (String) -> Unit) { val k = Zi.k; var open by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) { val w = maxWidth
        Row(Modifier.fillMaxWidth().rog().ramka(k.line).dotyk { open = true }.semantics { contentDescription = "$opis $on" }.padding(12.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { T(on, Modifier.weight(1f), max = 1); Ikona("dol", 15.dp) }
        if (open) Popup(Alignment.TopStart, androidx.compose.ui.unit.IntOffset.Zero, { open = false }, PopupProperties(focusable = true)) { LazyColumn(Modifier.width(w).heightIn(max = 380.dp).rog().background(k.bg).ramka(k.line).padding(1.dp)) { items(opcje) { o -> Row(Modifier.fillMaxWidth().background(if (o == on) k.panel else k.bg).dotyk { open = false; wybierz(o) }.padding(12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { T(o, Modifier.weight(1f), w = if (o == on) FontWeight.Medium else FontWeight.Normal); if (o == on) Ikona("zaznacz", 15.dp) } } } } } }

@Composable
fun Gwiazda(on: Boolean, size: androidx.compose.ui.unit.Dp = 44.dp, f: () -> Unit) = Przycisk(if (on) "gwiazda1" else "gwiazda", if (on) "Usuń z ulubionych" else "Dodaj do ulubionych", size = size, onClick = f)

/** Pole tekstowe z ramką. */
@Composable
fun Pole(v: TextFieldValue, zmien: (TextFieldValue) -> Unit, podpis: String, modifier: Modifier = Modifier, fokus: FocusRequester? = null, przod: (@Composable () -> Unit)? = null, tyl: (@Composable () -> Unit)? = null, onFokus: (Boolean) -> Unit = {}, akcja: () -> Unit = {}) { val k = Zi.k; var f by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().heightIn(min = 46.dp).rog().background(k.bg).ramka(if (f) k.fg else k.line).padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { przod?.invoke()
        BasicTextField(v, zmien, Modifier.weight(1f).padding(vertical = 10.dp).then(if (fokus != null) Modifier.focusRequester(fokus) else Modifier).onFocusChanged { f = it.isFocused; onFokus(it.isFocused) }.semantics { contentDescription = podpis }, textStyle = TextStyle(k.fg, 15.sp, fontFamily = Roboto), singleLine = true, cursorBrush = SolidColor(k.fg), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { akcja() }),
            decorationBox = { i -> Box(contentAlignment = Alignment.CenterStart) { if (v.text.isEmpty()) T(podpis, color = k.muted, max = 1); i() } })
        if (v.text.isNotEmpty()) Przycisk("zamknij", "Wyczyść", size = 38.dp, ic = 15.dp) { zmien(TextFieldValue("")) }; tyl?.invoke() } }

/** Małe pole bez podpowiedzi: numer linii, liczba minut. */
@Composable
fun PoleT(v: TextFieldValue, zmien: (TextFieldValue) -> Unit, opis: String, modifier: Modifier = Modifier, klawiatura: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text, align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start, podpowiedz: String = "", enabled: Boolean = true, onFokus: (Boolean) -> Unit = {}) { val k = Zi.k; var f by remember { mutableStateOf(false) }
    BasicTextField(v, zmien, modifier.heightIn(min = 44.dp).rog().background(k.bg).ramka(if (f) k.fg else k.line).onFocusChanged { f = it.isFocused; onFokus(it.isFocused) }.semantics { contentDescription = opis }.padding(12.dp, 11.dp), enabled, textStyle = TextStyle(if (enabled) k.fg else k.muted, 15.5.sp, fontFamily = Roboto, textAlign = align), singleLine = true, cursorBrush = SolidColor(k.fg), keyboardOptions = KeyboardOptions(keyboardType = klawiatura, imeAction = ImeAction.Done), decorationBox = { i -> Box(contentAlignment = Alignment.CenterStart) { if (v.text.isEmpty() && podpowiedz.isNotEmpty()) T(podpowiedz, color = k.muted, max = 1); i() } }) }

// ---- utrudnienia

/** Element na całą szerokość ekranu mimo bocznych marginesów [margines] treści, w której stoi. */
fun Modifier.pelnaSzerokosc(margines: androidx.compose.ui.unit.Dp = 16.dp) = layout { m, c -> val x = margines.roundToPx(); val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * x, maxWidth = c.maxWidth + 2 * x)); layout(c.maxWidth, p.height) { p.place(-x, 0) } }

/** Pasek utrudnień przez całą szerokość ekranu: same nagłówki ze znakami linii; dotknięcie pokazuje treść. */
@Composable
fun PasekUtrudnien(s: Stan, m: Miasto, l: List<Alert>, linia: Boolean = false, modifier: Modifier = Modifier) { if (l.isEmpty()) return; val k = Zi.k; var open by remember(m.kod) { mutableStateOf(false) }; var okno by remember { mutableStateOf<Alert?>(null) }; val pokaz = if (open || linia && l.size <= 3) l else l.take(1)
    Row(modifier.fillMaxWidth().padding(top = if (linia) 14.dp else 0.dp, bottom = if (linia) 2.dp else 0.dp).background(k.alertBg).drawBehind { drawRect(k.alert, Offset.Zero, Size(4.dp.toPx(), size.height)) }.padding(start = 16.dp)) { Box(Modifier.padding(top = 11.dp)) { Ikona("uwaga", 20.dp, k.alert, opis = "Utrudnienia") }
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) { pokaz.forEach { a -> val (t, inl) = zeZnakami(if (linia || open) Alerts.title(a).ifEmpty { a.title } else a.title, m, a.lines, true); Box(Modifier.fillMaxWidth().dotyk { okno = a }.padding(12.dp, 6.dp)) { T(t, size = 14.8.sp, max = if (open) 4 else 1, inline = inl, lh = 1.55f) } } }
        if (l.size > pokaz.size || open && l.size > 1) Przycisk(if (open) "gora" else "dol", if (open) "Zwiń" else "Pokaż wszystkie utrudnienia (${l.size})", size = 42.dp, ic = 16.dp) { open = !open } }
    okno?.let { a -> Okno({ okno = null }) { TrescKomunikatu(m, a, Modifier.weight(1f, false)) { r -> okno = null; s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) }; PrzyciskT("Zamknij", Modifier.align(Alignment.End), false) { okno = null } } } }

@Composable
fun TrescKomunikatu(m: Miasto, a: Alert, modifier: Modifier = Modifier, linia: (Route) -> Unit) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { val uri = androidx.compose.ui.platform.LocalUriHandler.current; val rs = a.lines.mapNotNull { m.poNumerze(it) }
    val strona: @Composable () -> Unit = { if (a.url.startsWith("http")) Przycisk("okno", "Szczegóły na stronie przewoźnika", size = 36.dp, ic = 18.dp) { runCatching { uri.openUri(a.url) } } }
    val tyt: @Composable (Modifier) -> Unit = { mo -> val (t, i) = zeZnakami(if (rs.isEmpty()) a.title else Alerts.title(a), m, a.lines, true); T(t, mo, 16.5.sp, inline = i, lh = 1.5f) }
    if (rs.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { tyt(Modifier.weight(1f)); strona() }
    else { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { rs.forEach { r -> Znak(r, m.pal, 30.dp) { linia(r) } } }; strona() }; tyt(Modifier) }
    if (a.from != null || a.to != null) T(okres(a), size = 13.5.sp, color = Zi.k.muted)
    Alerts.paragraphs(a).forEach { (p, h) -> zeZnakami(p, m, a.lines, h).let { (t, i) -> T(t, size = 15.sp, inline = i, lh = 1.5f) } } }
private fun okres(a: Alert): String { fun f(t: Long) = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(t), java.time.ZoneId.of("Europe/Warsaw")).let { "${it.dayOfMonth}.${"%02d".format(it.monthValue)}${if (it.year != java.time.LocalDate.now().year) "." + it.year else ""}, ${it.hour}:${"%02d".format(it.minute)}" }
    return ((a.from?.let { "od " + f(it) + " " } ?: "") + (a.to?.let { "do " + f(it) } ?: "do odwołania")) }

// ---- położenie

class Polozenie(val lat: Double, val lon: Double, val dokl: Float, val kiedy: Long, /** kierunek jazdy – tylko w ruchu */ val kier: Float? = null)
fun maZgode(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Położenie telefonu: od razu ostatnie znane (do 10 minut), potem kolejne odczyty – sieć i GPS. */
@SuppressLint("MissingPermission")
fun polozenia(c: Context, co: Long = 2000, /** najmniejsza zmiana w metrach; 0 – także w miejscu */ metry: Float = 3f) = callbackFlow<Polozenie> {
    val lm = c.getSystemService(LocationManager::class.java); if (lm == null || !maZgode(c)) { close(); return@callbackFlow }; var ost: Location? = null
    fun daj(l: Location) { val o = ost; if (o != null && l.accuracy > o.accuracy * 1.6f && l.time - o.time < 15000) return; ost = l; trySend(Polozenie(l.latitude, l.longitude, l.accuracy, l.time, if (l.hasBearing() && l.hasSpeed() && l.speed > 1) l.bearing else null)) }
    val dost = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
    dost.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.filter { System.currentTimeMillis() - it.time < 600000 }.minByOrNull { it.accuracy + (System.currentTimeMillis() - it.time) / 1000f }?.let { daj(it) }
    val f = android.location.LocationListener { daj(it) }; dost.forEach { p -> runCatching { lm.requestLocationUpdates(p, co, metry, f, Looper.getMainLooper()) } }
    awaitClose { lm.removeUpdates(f) } }.conflate()
fun wlaczoneGps(c: Context) = c.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } == true

/** delikatne stuknięcie przy przesuwaniu palcem (dolny pasek); wprost przez wibrator telefonu – `SegmentTick` systemu jest dopiero od Androida 14, a na części telefonów nic nie robi */
@SuppressLint("MissingPermission")
fun tik(c: Context) { runCatching { val v = (if (Build.VERSION.SDK_INT >= 31) c.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") c.getSystemService(android.os.Vibrator::class.java))?.takeIf { it.hasVibrator() } ?: return
        val e = if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK) else VibrationEffect.createOneShot(14, if (v.hasAmplitudeControl()) 70 else VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(e, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH)) else v.vibrate(e) } }

/** Prośba o zgodę na położenie; po zgodzie – f(true). */
@Composable
fun zgodaNaPolozenie(f: (Boolean) -> Unit): () -> Unit { val c = LocalContext.current; val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { f(it.values.any { x -> x }) }
    return { if (maZgode(c)) f(true) else l.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) } }

/** od tej szerokości treści (tablet, telefon w poziomie) ekrany mają dwie kolumny, a panele mapy stoją z boku */
val SZEROKO = 700.dp
val LocalBok = staticCompositionLocalOf { false }

/** Treść powiększana razem z miejscem: tablica odjazdów na tablecie jest czytelna z daleka. */
@Composable
fun Powieksz(modifier: Modifier, tresc: @Composable () -> Unit) = BoxWithConstraints(modifier) { val d = LocalDensity.current; val f = (maxWidth.value / 760f).coerceIn(1f, 1.55f); CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density * f, d.fontScale), content = tresc) }
