package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Paint
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.DaneKonta
import io.github.plazel.zbiorkominfo.core.Diody
import io.github.plazel.zbiorkominfo.core.Tablica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---- rysowanie

/** Punkty jednego koloru do narysowania naraz. */
private fun DrawScope.punkty(p: FloatArray, kolor: Int, srednica: Float) = drawIntoCanvas { it.nativeCanvas.drawPoints(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kolor; strokeWidth = srednica; strokeCap = Paint.Cap.ROUND }) }
private inline fun srodki(kol: Int, wys: Int, p: Float, czy: (Int) -> Boolean): FloatArray { val o = FloatArray(kol * wys * 2); var n = 0; for (y in 0 until wys) for (x in 0 until kol) if (czy(y * kol + x)) { o[n++] = (x + .5f) * p; o[n++] = (y + .5f) * p }; return o.copyOf(n) }

/** Poświata: rozmyty obraz diod w rozmiarze siatki, rozciągany na tablicę (rozmycie 0,9 diody, jak na stronie). */
private fun poswiata(g: IntArray, kol: Int, wys: Int): Bitmap { val k = FloatArray(7) { Math.exp(-(it - 3) * (it - 3) / (2 * .81)).toFloat() }.let { a -> val s = a.sum(); FloatArray(7) { a[it] / s } }; val n = kol * wys; val c = Array(4) { FloatArray(n) }
    for (i in 0 until n) if (g[i] != 0) { c[0][i] = 1f; c[1][i] = (g[i] shr 16 and 255) / 255f; c[2][i] = (g[i] shr 8 and 255) / 255f; c[3][i] = (g[i] and 255) / 255f }
    for (a in c) { val t = FloatArray(n); for (y in 0 until wys) for (x in 0 until kol) { var s = 0f; for (d in -3..3) if (x + d in 0 until kol) s += a[y * kol + x + d] * k[d + 3]; t[y * kol + x] = s }; for (y in 0 until wys) for (x in 0 until kol) { var s = 0f; for (d in -3..3) if (y + d in 0 until wys) s += t[(y + d) * kol + x] * k[d + 3]; a[y * kol + x] = s } }
    val px = IntArray(n) { i -> val a = c[0][i]; val q = { j: Int -> (c[j][i] / a * 255).toInt().coerceIn(0, 255) }; if (a < .004f) 0 else ((a * .32f * 255).toInt().coerceIn(0, 255) shl 24) or (q(1) shl 16) or (q(2) shl 8) or q(3) }; return Bitmap.createBitmap(px, kol, wys, Bitmap.Config.ARGB_8888) }

/** Rysunek tablicy z diod w rozmiarze [size]: zgaszone ledwo widoczne, zapalone z lekką poświatą. Ten sam na ekranie i w pliku JPG. */
private fun diodowa(g: IntArray?, kol: Int, wys: Int, swiatlo: ImageBitmap?, size: Size): DrawScope.() -> Unit { val p = size.width / kol; val zgaszone = srodki(kol, wys, p) { true }
    val warstwy = if (g == null) emptyList() else g.toHashSet().filter { it != 0 }.map { c -> (if (c == -1) 0xFFF3F6FF.toInt() else c) to srodki(kol, wys, p) { g[it] == c } }; val blask = if (g == null) FloatArray(0) else srodki(kol, wys, p) { g[it] != 0 }
    return { drawRect(Color(0xFF060707)); punkty(zgaszone, 0x0FFFFFFF, p * .68f); if (swiatlo != null) drawImage(swiatlo, IntOffset.Zero, IntSize(kol, wys), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low); warstwy.forEach { (c, a) -> punkty(a, c, p * .86f) }; if (p > 3f) punkty(blask, 0x52FFFFFF, p * .34f) } }

/** Tablica z diod. */
@Composable
fun Diodowa(g: IntArray?, kol: Int, wys: Int, opis: String, modifier: Modifier = Modifier, swieci: Boolean = true) { val swiatlo = remember(g) { if (swieci && g != null) poswiata(g, kol, wys).asImageBitmap() else null }
    Spacer(modifier.aspectRatio(kol.toFloat() / wys).semantics { contentDescription = opis }.drawWithCache { val rys = diodowa(g, kol, wys, swiatlo, size); onDrawBehind { rys() } }) }

/** FlipDot: obracane krążki; [faza] – ms od zmiany tekstu, krążki przewracają się falą od lewej. */
@Composable
fun Krazkowa(on: BooleanArray?, przed: BooleanArray?, faza: () -> Float, opis: String, modifier: Modifier = Modifier) { val kol = Diody.W; val wys = Diody.H
    Spacer(modifier.aspectRatio(kol.toFloat() / wys).semantics { contentDescription = opis }.drawWithCache { val p = size.width / kol; val r = p * .44f; val rusza = on != null && przed != null; val stale = { i: Int -> !rusza || on!![i] == przed!![i] }
        val zolte = if (on == null) FloatArray(0) else srodki(kol, wys, p) { on[it] && stale(it) }; val czarne = srodki(kol, wys, p) { on == null || !on[it] && stale(it) }; val swiatla = FloatArray(zolte.size) { zolte[it] - r * .3f }
        onDrawBehind { drawRect(Color(0xFF121413)); punkty(czarne, 0xFF24272A.toInt(), 2 * r); punkty(zolte, 0xFFF2E22A.toInt(), 2 * r); if (p > 3f) punkty(swiatla, 0x38FFFFFF, r * .56f)
            if (rusza) { val e = faza(); for (i in 0 until kol * wys) if (!stale(i)) { val x = i % kol; val t = ((e - FALA * x / kol) / OBROT).coerceIn(0f, 1f); val st = if (t < .5f) przed!![i] else on!![i]; val rx = maxOf(.01f, r * (if (t < 1f) Math.abs(Math.cos(t * Math.PI)).toFloat() else 1f)); drawOval(if (st) Color(0xFFF2E22A) else Color(0xFF24272A), Offset((x + .5f) * p - rx, (i / kol + .5f) * p - r), Size(2 * rx, 2 * r)) } } } }) }
private const val OBROT = 260f; private const val FALA = 520f

/** Tablica w działaniu: kolejne plansze co 6 s (albo tylko [jedna]), za długi wiersz przewijany. */
@Composable
fun TablicaNaZywo(t: Tablica, modifier: Modifier = Modifier, jedna: Int? = null, pokazana: (Int) -> Unit = {}, pominiete: (List<String>) -> Unit = {}) { val w = t.wersje; var i by remember(w.size) { mutableIntStateOf(0) }; if (jedna != null) i = jedna; var sx by remember(t) { mutableIntStateOf(0) }; var plynie by remember { mutableStateOf(false) }; val cur = w[i % w.size]; val flap = t.mode == "flap"
    if (w.size > 1 && jedna == null) CoCzas(1000L * Tablica.CO_ILE_S, w.size) { delay(1000L * Tablica.CO_ILE_S); i = (i + 1) % w.size }
    LaunchedEffect(i, w.size) { pokazana(i % w.size) }
    if (plynie) CoCzas(40, t) { sx++ }
    if (!flap) { var o by remember { mutableStateOf<Diody.Obraz?>(null) }; LaunchedEffect(cur, sx) { withContext(Dispatchers.Default) { Diody.obraz(cur, sx) }.let { o = it; plynie = it.plynie; pominiete(it.pominiete) } }; Diodowa(o?.siatka, Diody.W, Diody.H, cur.tytul, modifier) }
    else { var on by remember { mutableStateOf<BooleanArray?>(null) }; var przed by remember { mutableStateOf<BooleanArray?>(null) }; val faza = remember { mutableFloatStateOf(0f) }; var nr by remember { mutableIntStateOf(0) }
        LaunchedEffect(cur, sx) { val (n, pl) = withContext(Dispatchers.Default) { Diody.krazki(cur, sx) }; plynie = pl; pominiete(emptyList()); val obrot = nr != i && !pl && on != null; nr = i; faza.floatValue = 0f; przed = if (obrot) on else null; on = n
            if (obrot) { val t0 = withFrameNanos { it }; while (faza.floatValue < FALA + OBROT) faza.floatValue = withFrameNanos { it - t0 } / 1e6f; przed = null } }
        Krazkowa(on, przed, { faza.floatValue }, cur.tytul, modifier) } }

// ---- plik JPG

private fun krazkowa(on: BooleanArray, kol: Int, wys: Int, p: Float): DrawScope.() -> Unit { val r = p * .44f; val zolte = srodki(kol, wys, p) { on[it] }; val czarne = srodki(kol, wys, p) { !on[it] }; val swiatla = FloatArray(zolte.size) { zolte[it] - r * .3f }
    return { drawRect(Color(0xFF121413)); punkty(czarne, 0xFF24272A.toInt(), 2 * r); punkty(zolte, 0xFFF2E22A.toInt(), 2 * r); punkty(swiatla, 0x38FFFFFF, r * .56f) } }

/** Plansza [i] jako obraz (jak na stronie: 1600 px i wąska ramka obudowy); każda dioda ma pełną liczbę pikseli. */
internal fun obrazTablicy(t: Tablica, i: Int): Bitmap { val w = t.wersje; val x = w[i.coerceIn(0, w.size - 1)]; val flap = t.mode == "flap"; /* na nieruchomym obrazie przewijany tekst byłby ucięty – zmieszczony jak przy „Zmniejszany” */ val cur = if (if (flap) Diody.krazki(x, 0).second else Diody.obraz(x, 0).plynie) x.copy(long = "fit") else x; val kol = Diody.W; val wys = Diody.H; val p = 8; val ramka = 3 * p; val rozm = Size(kol * p.toFloat(), wys * p.toFloat())
    val rys = if (flap) krazkowa(Diody.krazki(cur, 0).first, kol, wys, p.toFloat())
    else { val g = Diody.obraz(cur, 0).siatka; diodowa(g, kol, wys, poswiata(g, kol, wys).asImageBitmap(), rozm) }
    val b = Bitmap.createBitmap(kol * p + 2 * ramka, wys * p + 2 * ramka, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(0xFF121417.toInt()); c.translate(ramka.toFloat(), ramka.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(c), rozm, rys); return b }

/** nazwa pliku z numeru linii i tekstów, bez znaków diakrytycznych */
internal fun nazwaTablicy(t: Tablica, i: Int): String { val cur = t.wersje.let { it[i.coerceIn(0, it.size - 1)] }; val x = listOf("tablica", cur.line, cur.top, cur.bottom).joinToString(" ").replace('ł', 'l').replace('Ł', 'L')
    return java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').lowercase().take(80).trim('-') + ".jpg" }

/** Zapis widocznej planszy do pliku: miejsce i nazwę wybiera się w systemowym oknie zapisu (bez zgody na dostęp do plików). */
@Composable
private fun PrzyciskJpg(t: Tablica, nr: Int) { val c = LocalContext.current; val z = rememberCoroutineScope(); var ok by remember { mutableStateOf(false) }; var ktora by rememberSaveable { mutableIntStateOf(0) }; var trwa by remember { mutableStateOf(false) }; val akt by rememberUpdatedState(t)
    fun blad() = Toast.makeText(c, tr("Nie udało się zapisać pliku."), Toast.LENGTH_LONG).show()
    val okno = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { u -> if (u != null) z.launch { trwa = true; val x = akt
        val dobrze = withContext(Dispatchers.IO) { runCatching { val b = obrazTablicy(x, ktora); c.contentResolver.openOutputStream(u)!!.use { o -> check(b.compress(Bitmap.CompressFormat.JPEG, 92, o)) } }.isSuccess.also { if (!it) runCatching { DocumentsContract.deleteDocument(c.contentResolver, u) } } }
        trwa = false; if (dobrze) { ok = true; delay(1800); ok = false } else blad() } }
    Przycisk(if (ok) "zaznacz" else "pobierz", if (ok) "Zapisano" else "Pobierz jako JPG", enabled = !t.pusta && !trwa) { ktora = nr; runCatching { okno.launch(nazwaTablicy(t, nr)) }.onFailure { blad() } } }

// ---- edytor

/** Edytowana tablica: zapamiętana w telefonie, zapisane – na koncie, wspólne ze stroną. */
class StanTablicyK(private val s: Stan) {
    var t by mutableStateOf(s.prefs.getString("tablica", null)?.let { x -> runCatching { Tablica.z(JsonParser.parseString(x).asJsonObject) }.getOrNull() } ?: Tablica.START); private set
    val pola = mutableStateMapOf<String, TextFieldValue>()
    val zapisane: List<Pair<String, Tablica>> get() = s.konta.dane?.let { DaneKonta.tablice(it) }.orEmpty()
    val zapisana: Tablica? get() = zapisane.firstOrNull { it.first == t.id }?.second
    val zmieniona: Boolean get() = zapisana.let { it == null || it.json() != t.json() }
    fun pole(k: String, v: String) = pola[k]?.takeIf { it.text == v } ?: TextFieldValue(v, TextRange(v.length))
    fun zmien(n: Tablica) { t = n; s.prefs.edit().putString("tablica", n.json().apply { n.id?.let { addProperty("id", it) } }.toString()).apply() }
    val ile: Int get() = 1 + maxOf(t.xt.size, t.xb.size)
    private fun dalsze(l: List<String>) = l + List(ile - 1 - l.size) { "" }
    /** wiersz planszy tak, jak go wpisano (pusty na dalszej planszy = taki jak na pierwszej) */
    fun tekst(i: Int, gora: Boolean): String = if (i == 0) (if (gora) t.top else t.bottom) else (if (gora) t.xt else t.xb).getOrNull(i - 1) ?: ""
    fun wpisz(i: Int, gora: Boolean, v: String) = zmien(when { i == 0 && gora -> t.copy(top = v); i == 0 -> t.copy(bottom = v); gora -> t.copy(xt = dalsze(t.xt).toMutableList().also { it[i - 1] = v }); else -> t.copy(xb = dalsze(t.xb).toMutableList().also { it[i - 1] = v }) })
    fun dodajPlansze() = zmien(t.copy(xt = dalsze(t.xt) + "", xb = dalsze(t.xb) + ""))
    fun usunPlansze(i: Int) { val g = dalsze(t.xt); val d = dalsze(t.xb); pola.clear(); zmien(if (i == 0) t.copy(top = g[0].ifBlank { t.top }, bottom = d[0].ifBlank { t.bottom }, xt = g.drop(1), xb = d.drop(1)) else t.copy(xt = g.filterIndexed { n, _ -> n != i - 1 }, xb = d.filterIndexed { n, _ -> n != i - 1 })) }
    fun otworz(id: String, x: Tablica) { pola.clear(); zmien(x.copy(id = id)) }
    fun zapisz(nowa: Boolean = false) { val id = t.id?.takeIf { !nowa && zapisana != null } ?: DaneKonta.nowaTablica(); s.konta.zmien(DaneKonta.zmianaTablicy(id, t)); zmien(t.copy(id = id)) }
    /** nowa tablica zaczyna z tą samą treścią (np. ta sama linia w drugą stronę), a bieżąca jest najpierw zapisana */
    fun nowa() { if (!t.pusta && zmieniona) zapisz(); pola.clear(); zmien(t.copy(id = null)) }
    fun usun(id: String) { s.konta.zmien(DaneKonta.zmianaBezTablicy(id)); if (t.id == id) zmien(t.copy(id = null)) }
    fun ustaw(ids: List<String>) = s.konta.zmien(DaneKonta.zmianaKolejnosci(ids))
}

private enum class Zakladka(val t: String) { TEKST("Tekst"), WYGLAD("Wygląd"), ZAPISANE("Zapisane") }
private const val PLANSZE = 8

/** Tablica stoi u góry cały czas, a pod nią są trzy zakładki; na szerokim ekranie zapisane tablice są zawsze widoczne z prawej. */
@Composable
fun TablicaKierunkowa(s: Stan) { val e = remember { StanTablicyK(s) }; val t = e.t; val k = Zi.k; var brak by remember { mutableStateOf(emptyList<String>()) }; var zak by rememberSaveable { mutableStateOf(Zakladka.TEKST) }; var pl by rememberSaveable { mutableIntStateOf(0) }; val nr = pl.coerceAtMost(e.ile - 1); var widac by remember { mutableIntStateOf(0) }; var pelna by rememberSaveable { mutableStateOf(false) }
    if (s.tablicaAuto && t.id != null && e.zapisana != null) LaunchedEffect(t) { delay(900); if (e.zmieniona) e.zapisz() }
    BoxWithConstraints(Modifier.fillMaxSize()) { val szer = maxWidth; val dwie = szer >= SZEROKO; val niski = maxHeight < 420.dp; val z = if (dwie && zak == Zakladka.ZAPISANE) Zakladka.TEKST else zak
        val ikony: @Composable () -> Unit = { Przycisk("zapisz", if (e.zapisana != null) "Zapisz zmiany" else "Zapisz", enabled = !t.pusta && e.zmieniona) { e.zapisz() }; PrzyciskJpg(t, widac); Przycisk("pelny", "Pełny ekran", enabled = !t.pusta) { pelna = true } }
        Column(Modifier.fillMaxSize()) { if (!niski) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) { Tytul("Tablica Kierunkowa", Modifier.weight(1f)); ikony() }
            Box(Modifier.fillMaxWidth().padding(horizontal = if (szer < 600.dp) 0.dp else 16.dp), Alignment.Center) { Box(Modifier.widthIn(max = 1200.dp).then(if (szer < 600.dp) Modifier else Modifier.rog()).background(Color(0xFF121417)).padding(6.dp)) { TablicaNaZywo(t, Modifier.fillMaxWidth(), if (z == Zakladka.TEKST && e.ile > 1) nr else null, { widac = it }) { brak = it } } }
            Row(Modifier.fillMaxWidth().then(if (szer < 600.dp) Modifier else Modifier.padding(horizontal = 16.dp)), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(if (dwie) 1.5f else 1f).drawBehind { drawRect(k.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }) { Zakladka.entries.filter { !dwie || it != Zakladka.ZAPISANE }.forEach { x -> val on = x == z; Box(Modifier.weight(1f).semantics { selected = on }.drawBehind { if (on) drawRect(k.fg, Offset(0f, size.height - 2.5.dp.toPx()), Size(size.width, 2.5.dp.toPx())) }.dotyk(role = Role.Tab) { zak = x }.heightIn(min = 46.dp), Alignment.Center) { T(x.t, size = 15.sp, w = FontWeight.Medium, color = if (on) k.fg else k.muted) } } }
                if (dwie) { Spacer(Modifier.width(28.dp)); T("Zapisane", Modifier.weight(1f).semantics { heading() }, 15.sp, FontWeight.Medium) }; if (niski) ikony() }
            if (brak.isNotEmpty()) T("Pominięto nieobsługiwane znaki: " + brak.joinToString(" "), Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), 14.5.sp)
            val tresc: @Composable (Modifier) -> Unit = { m -> key(z) { when (z) { Zakladka.ZAPISANE -> Zapisane(e, m) { pl = 0; if (it) zak = Zakladka.TEKST }
                else -> Column(m.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp).widthIn(max = 640.dp), Arrangement.spacedBy(14.dp)) { if (z == Zakladka.TEKST) Teksty(e, nr) { pl = it } else Wyglad(e) } } } }
            if (dwie) Row(Modifier.weight(1f)) { tresc(Modifier.weight(1.5f).fillMaxHeight()); Spacer(Modifier.width(12.dp)); Zapisane(e, Modifier.weight(1f).fillMaxHeight()) { pl = 0; if (it) zak = Zakladka.TEKST } } else tresc(Modifier.weight(1f).fillMaxWidth()) } }
    if (pelna) PelnaTablica(t) { pelna = false } }

/** sama tablica na czarnym ekranie; w pionie obrócona, żeby zajęła całą długość telefonu. Dotknięcie albo cofnięcie zamyka. */
@Composable
private fun PelnaTablica(t: Tablica, koniec: () -> Unit) = Dialog(koniec, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { val v = LocalView.current
    LaunchedEffect(v) { v.keepScreenOn = true; (v.parent as? DialogWindowProvider)?.window?.let { w -> w.setLayout(-1, -1); w.setDimAmount(1f); WindowCompat.getInsetsController(w, v).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) } } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).dotyk("Zamknij", role = null, tlo = Color.Transparent, onClick = koniec), Alignment.Center) { val pion = maxHeight > maxWidth; val d = minOf(maxOf(maxWidth, maxHeight) - 24.dp, minOf(maxWidth, maxHeight) * (Diody.W / Diody.H.toFloat())); TablicaNaZywo(t, Modifier.graphicsLayer { rotationZ = if (pion) 90f else 0f }.requiredWidth(d)) } }

/** podpis pola, a za nim – po prawej – mały przycisk */
@Composable
private fun Pozycja(t: String, tyl: (@Composable () -> Unit)? = null, tresc: @Composable () -> Unit) = Column { Row(Modifier.fillMaxWidth().heightIn(min = if (tyl != null) 34.dp else 0.dp).padding(bottom = if (tyl != null) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) { T(t, Modifier.weight(1f), 15.sp, FontWeight.Medium); tyl?.invoke() }; tresc() }

@Composable
private fun Teksty(e: StanTablicyK, nr: Int, idz: (Int) -> Unit) { val t = e.t; val k = Zi.k; var klaw by remember { mutableStateOf(false) }; var shift by remember { mutableStateOf(false) }; var gora by remember { mutableStateOf(true) }; var kolor by remember { mutableStateOf(false) }; val n = e.ile
    fun limit(g: Boolean) = if (g) 48 else 60
    fun klucz(g: Boolean) = (if (g) "g" else "d") + nr
    fun wpisz(g: Boolean, x: TextFieldValue) { val m = limit(g); val v = if (x.text.length > m) x.copy(text = x.text.take(m), selection = TextRange(minOf(x.selection.end, m))) else x; e.pola[klucz(g)] = v; if (v.text != e.tekst(nr, g)) e.wpisz(nr, g, v.text) }
    @Composable fun wiersz(tytul: String, g: Boolean, on: Boolean) = Pozycja(tytul, { Przycisk("klawiatura", "Znaki diakrytyczne", on = klaw && gora == g, enabled = on, size = 34.dp, ic = 18.dp) { val b = klaw && gora == g; klaw = !b; gora = g } }) { PoleT(e.pole(klucz(g), e.tekst(nr, g)), { wpisz(g, it) }, tytul, Modifier.fillMaxWidth(), podpowiedz = if (nr > 0) (if (g) t.top else t.bottom) else "", enabled = on) { if (it) gora = g } }
    val wl = t.color.lowercase() !in Tablica.KOLORY; val nazwy = Tablica.KOLORY.zip(NAZWY_KOLOROW)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(if (t.mode == "color") Modifier.width(104.dp) else Modifier.weight(1f)) { Pozycja("Numer linii") { PoleT(e.pole("line", t.line), { x -> val v = if (x.text.length > 4) x.copy(text = x.text.take(4), selection = TextRange(minOf(x.selection.end, 4))) else x; e.pola["line"] = v; if (v.text != t.line) e.zmien(t.copy(line = v.text)) }, "Numer linii", Modifier.fillMaxWidth()) } }
        if (t.mode == "color") Box(Modifier.weight(1f)) { Pozycja("Kolor") { ListaObrazkow("Kolor", nazwy, t.color.lowercase(), if (wl) "Własny kolor" else nazwy.first { it.first == t.color.lowercase() }.second, { Spacer(Modifier.size(24.dp).rog(Rog.maly).background(Color(Diody.kolor(it)))) }, "Własny kolor" to { kolor = true }) { e.zmien(t.copy(color = it)) } } } }
    Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).rog().ramka(k.line).height(44.dp)) { (0 until n).forEach { i -> val on = i == nr; Box(Modifier.weight(1f).semantics { selected = on; contentDescription = "Plansza ${i + 1}" }.background(if (on) k.fg else Color.Transparent).dotyk(role = Role.Tab) { idz(i) }.fillMaxHeight().padding(horizontal = 4.dp), Alignment.Center) { T(if (n < 4) "Plansza ${i + 1}" else "${i + 1}", size = 14.sp, w = FontWeight.Medium, color = if (on) k.bg else k.fg, max = 1) } }
            if (n < PLANSZE) Box(Modifier.width(48.dp).fillMaxHeight().semantics { contentDescription = "Dodaj planszę" }.dotyk { e.dodajPlansze(); idz(n) }, Alignment.Center) { Ikona("dodaj", 18.dp) } }
        if (n > 1) Przycisk("usun", "Usuń planszę ${nr + 1}", ic = 19.dp) { e.usunPlansze(nr); idz(minOf(nr, n - 2)) } }
    wiersz("Górny wiersz", true, true); wiersz("Dolny wiersz", false, t.top.isNotBlank())
    if (klaw) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { @Composable fun kl(t0: String?, opis: String, on: Boolean = false, f: () -> Unit) = Box(Modifier.size(40.dp, 42.dp).rog(Rog.maly).background(if (on) k.fg else k.panel).dotyk(opis, onClick = f), Alignment.Center) { if (t0 == null) Ikona("shift", 19.dp, if (on) k.bg else k.fg) else T(t0, size = 17.sp) }
        kl(null, "Wielkie litery", shift) { shift = !shift }; Tablica.znaki(shift).forEach { g -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { g.forEach { c -> kl(c, c) { val v = e.pole(klucz(gora), e.tekst(nr, gora)); val a = v.selection.min; val b = v.selection.max; if (v.text.length - (b - a) < limit(gora)) wpisz(gora, TextFieldValue(v.text.replaceRange(a, b, c), TextRange(a + c.length))) } } } } }
    Pozycja("Symbol przed tekstem") { ListaObrazkow("Symbol przed tekstem", Tablica.PIKTOGRAMY, t.picto, Tablica.PIKTOGRAMY.firstOrNull { it.first == t.picto }?.second ?: "Brak", { p -> if (p != "none") Diodowa(remember(p) { Diody.piktogram(p)?.let { b -> IntArray(b.size) { if (b[it]) -1 else 0 } } }, 27, 24, "", Modifier.width(30.dp).rog(3.dp), false) }) { e.zmien(t.copy(picto = it)) } }
    if (kolor) WlasnyKolor(t.color, { kolor = false }) { e.zmien(t.copy(color = it)) } }
private val NAZWY_KOLOROW = listOf("Czerwony", "Pomarańczowy", "Żółty", "Zielony", "Ciemnozielony", "Morski", "Niebieski", "Granatowy", "Fioletowy", "Purpurowy", "Brązowy", "Ciemnoszary", "Bordowy", "Ceglasty", "Bursztynowy", "Jasnozielony", "Turkusowy", "Błękitny", "Ciemnoniebieski", "Śliwkowy", "Różowy", "Jasnobrązowy", "Czarny", "Szary")

/** lista rozwijana z obrazkiem przed nazwą */
@Composable
private fun ListaObrazkow(opis: String, opcje: List<Pair<String, String>>, on: String, napis: String, obraz: @Composable (String) -> Unit, dodatek: Pair<String, () -> Unit>? = null, wybierz: (String) -> Unit) { val k = Zi.k; var open by remember { mutableStateOf(false) }
    BoxWithConstraints { val w = maxWidth; Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).rog().ramka(k.line).dotyk { open = true }.semantics { contentDescription = tr(opis) + ": " + tr(napis) }.padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { obraz(on); T(napis, Modifier.weight(1f), max = 1); Ikona("dol", 15.dp) }
        if (open) Popup(Alignment.TopStart, IntOffset.Zero, { open = false }, PopupProperties(focusable = true)) { val st = rememberLazyListState((opcje.indexOfFirst { it.first == on } - 2).coerceAtLeast(0)); LazyColumn(Modifier.width(w).heightIn(max = 380.dp).rog().background(k.bg).ramka(k.line).padding(1.dp), st) {
            items(opcje) { (v, t) -> val ten = v == on; Row(Modifier.fillMaxWidth().background(if (ten) k.panel else k.bg).dotyk { open = false; wybierz(v) }.heightIn(min = 44.dp).padding(12.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(30.dp), Alignment.Center) { obraz(v) }; T(t, Modifier.weight(1f), w = if (ten) FontWeight.Medium else FontWeight.Normal); if (ten) Ikona("zaznacz", 15.dp) } }
            dodatek?.let { (t, f) -> item { Row(Modifier.fillMaxWidth().dotyk { open = false; f() }.heightIn(min = 44.dp).padding(12.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(30.dp), Alignment.Center) { Ikona("dodaj", 17.dp) }; T(t, Modifier.weight(1f)) } } } } } } }

@Composable
private fun Wyglad(e: StanTablicyK) { val t = e.t; val k = Zi.k; val tryby = listOf("white" to "Biała", "amber" to "Bursztynowa", "color" to "Kolorowa", "flap" to "FlipDot")
    Pozycja("Rodzaj tablicy") { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { tryby.chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { (m, n0) -> val n = slowo(n0); val on = t.mode == m
        Column(Modifier.weight(1f).rog().background(if (on) k.fg else k.bg).ramka(if (on) k.fg else k.line).semantics(true) { selected = on; contentDescription = n }.dotyk(role = Role.RadioButton) { e.zmien(t.copy(mode = m, digits = if (m == "color" || t.digits != "contrast") "auto" else t.digits)) }.padding(5.dp, 5.dp, 5.dp, 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Miniatura(t.copy(mode = m), Modifier.fillMaxWidth().rog(Rog.maly)); T(n, size = 14.sp, w = FontWeight.Medium, color = if (on) k.bg else k.fg) } } } } } }
    if (t.mode == "flap") Pozycja("Wyświetlacz") { Wybor(listOf("std" to "Standardowy", "contrast" to "Kontrastowy"), t.flap) { e.zmien(t.copy(flap = it)) } } else if (t.mode != "color") Pozycja("Numer linii") { Wybor(listOf("auto" to "Zwykły", "contrast" to "Kontrastowy"), t.digits) { e.zmien(t.copy(digits = it)) } }
    Pozycja("Dolny wiersz") { Wybor(listOf("equal" to "Taki jak górny", "small" to "Mniejszy"), t.rows2) { e.zmien(t.copy(rows2 = it)) } }
    Pozycja("Wyrównanie") { Wybor(listOf("left" to "Do lewej", "center" to "Na środku"), t.align) { e.zmien(t.copy(align = it)) } }
    Pozycja("Za długi tekst") { Wybor(listOf("fit" to "Zmniejszany", "scroll" to "Przewijany"), t.long) { e.zmien(t.copy(long = it)) } }
    Pozycja("Litery") { Wybor(listOf("upper" to "WIELKIE", "mixed" to "Jak wpisano", "lower" to "małe"), t.case) { e.zmien(t.copy(case = it)) } } }

@Composable
private fun WlasnyKolor(c: String, koniec: () -> Unit, wez: (String) -> Unit) { var v by remember { mutableStateOf(TextFieldValue(c.removePrefix("#"))) }; val ok = v.text.length == 6
    Okno(koniec) { T("Własny kolor", size = 17.sp, w = FontWeight.Bold)
        // odcienie w kolumnach, jasność w wierszach
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { listOf(.92f, .75f, .55f, .38f, .22f).forEach { j -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { (0 until 12).forEach { h -> val x = Color.hsl(h * 30f, .85f, j * .62f + .06f); val hex = "%06x".format(x.toArgb() and 0xFFFFFF); Box(Modifier.weight(1f).height(34.dp).background(x).dotyk("#$hex") { v = TextFieldValue(hex) }) } } } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { T("#"); PoleT(v, { n -> v = n.copy(text = n.text.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }.take(6)) }, "Kod koloru", Modifier.width(120.dp)); Box(Modifier.weight(1f).height(44.dp).rog().background(if (ok) Color(Diody.kolor(v.text)) else Color.Transparent).ramka(Zi.k.line)) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Anuluj", glowny = false, onClick = koniec); PrzyciskT("Wybierz", enabled = ok) { wez("#" + v.text); koniec() } } } }

/** Zapisane tablice: podgląd, numer z tekstami i uchwyt do zmiany kolejności; otwarta ma przycisk usuwania. [koniec] – otwarto inną tablicę (true: nową, do wpisania). */
@Composable
private fun Zapisane(e: StanTablicyK, m: Modifier, koniec: (Boolean) -> Unit) { val k = Zi.k; val z = rememberCoroutineScope(); val st = rememberLazyListState(); val dr = LocalHapticFeedback.current; var usun by remember { mutableStateOf<Pair<String, Tablica>?>(null) }; val zap = e.zapisane; val ids = zap.map { it.first }; var kol by remember(ids) { mutableStateOf(ids) }; var niesie by remember { mutableStateOf<String?>(null) }; val dy = remember { Animatable(0f) }; val palec = remember { floatArrayOf(0f) }; val h = with(LocalDensity.current) { WIERSZ.toPx() }
    fun zamien(a: Int, b: Int) = kol.toMutableList().apply { add(b, removeAt(a)) }
    fun odloz() { z.launch { dy.animateTo(0f, tween(120)); niesie = null; if (kol != ids) e.ustaw(kol) } }
    fun przesun(d: Float) { val id = niesie ?: return; palec[0] += d; val i = kol.indexOf(id); if (palec[0] > h / 2 && i < kol.size - 1) { kol = zamien(i, i + 1); palec[0] -= h; dr.performHapticFeedback(HapticFeedbackType.SegmentTick) } else if (palec[0] < -h / 2 && i > 0) { kol = zamien(i, i - 1); palec[0] += h; dr.performHapticFeedback(HapticFeedbackType.SegmentTick) }; z.launch { dy.snapTo(palec[0]) } }
    // długa lista przewija się sama, gdy niesiony wiersz jest przy krawędzi
    if (niesie != null) LaunchedEffect(Unit) { while (true) { withFrameNanos { }; val w = st.layoutInfo; val ja = w.visibleItemsInfo.firstOrNull { it.key == niesie } ?: continue; val y = ja.offset + palec[0]; val v = when { y < w.viewportStartOffset -> -h / 9; y + h > w.viewportEndOffset -> h / 9; else -> 0f }; if (v != 0f) { val o = st.scrollBy(v); if (o != 0f) przesun(o) } } }
    LazyColumn(m, st, PaddingValues(bottom = 28.dp)) { val l = kol.mapNotNull { id -> zap.firstOrNull { it.first == id } }
        if (l.isEmpty()) item("brak") { T("Nie masz jeszcze zapisanych tablic.", Modifier.padding(16.dp, 20.dp, 16.dp, 4.dp)) }
        items(l, { it.first }) { (id, x) -> val on = id == e.t.id; val ten = niesie == id; val i = kol.indexOf(id)
            Column((if (ten) Modifier.zIndex(1f).graphicsLayer { translationY = dy.value } else Modifier.animateItem()).fillMaxWidth().height(WIERSZ).background(if (on || ten) k.panel else k.bg)) { Row(Modifier.weight(1f).fillMaxWidth().dotyk { e.otworz(id, x); koniec(false) }.semantics { contentDescription = x.tytul; selected = on; customActions = listOfNotNull(if (i > 0) CustomAccessibilityAction(tr("Przenieś wyżej")) { e.ustaw(zamien(i, i - 1)); true } else null, if (i < kol.size - 1) CustomAccessibilityAction(tr("Przenieś niżej")) { e.ustaw(zamien(i, i + 1)); true } else null) }.padding(start = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Miniatura(x, Modifier.width(128.dp).rog(3.dp)); Column(Modifier.weight(1f)) { T(listOf(x.line.trim(), x.top.trim()).filter { it.isNotEmpty() }.joinToString("  "), size = 15.sp, w = FontWeight.Medium, max = 1); if (x.bottom.isNotBlank()) T(x.bottom.trim(), size = 14.5.sp, max = 1) }
                Row(verticalAlignment = Alignment.CenterVertically) { if (on) Przycisk("usun", "Usuń tablicę", size = 40.dp, ic = 18.dp) { usun = id to x }
                    Box(Modifier.size(46.dp).pointerInput(id, ids) { detectDragGestures({ palec[0] = 0f; niesie = id; z.launch { dy.snapTo(0f) }; dr.performHapticFeedback(HapticFeedbackType.LongPress) }, { odloz() }, { odloz() }) { c, d -> c.consume(); przesun(d.y) } }.semantics(true) { contentDescription = "Przenieś: ${x.tytul}" }, Alignment.Center) { Ikona("uchwyt", 20.dp, k.muted) } } }; Kreska() } }
        item("nowa") { Column(Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp), Arrangement.spacedBy(10.dp)) { PrzyciskT("Nowa tablica", Modifier.fillMaxWidth(), glowny = false) { e.nowa(); koniec(true) }; if (e.zapisana != null && e.zmieniona) PrzyciskT("Zapisz jako nową", Modifier.fillMaxWidth(), glowny = false) { e.zapisz(true) } } } }
    usun?.let { (id, x) -> Okno({ usun = null }) { T("Usunąć tablicę?", size = 17.sp, w = FontWeight.Bold); T(x.tytul); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Anuluj", glowny = false) { usun = null }; PrzyciskT("Usuń") { usun = null; e.usun(id) } } } } }
private val WIERSZ = 64.dp

@Composable
private fun Miniatura(t: Tablica, modifier: Modifier) { val g by produceState<IntArray?>(null, t) { value = withContext(Dispatchers.Default) { if (t.mode == "flap") Diody.krazki(t).first.let { b -> IntArray(b.size) { if (b[it]) 0xFFF2E22A.toInt() else 0 } } else Diody.obraz(t).siatka } }; Diodowa(g, Diody.W, Diody.H, t.tytul, modifier, false) }
