package io.github.plazel.zbiorkominfo

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Powiadomienia: przebieg jazdy, wysiadanie, przypomnienia o odjazdach, utrudnienia. Każdy rodzaj to osobny kanał – dźwięk i wibracje zmienia się w ustawieniach telefonu. */
object Powiadomienia {
    const val JAZDA = "jazda"; const val WYSIADKA = "wysiadka"; const val ODJAZD = "odjazd"; const val UTRUDNIENIA = "utrudnienia"
    const val NR_JAZDY = 1; private const val NR_WYSIADKI = 2
    fun kanaly(c: Context) { val nm = c.getSystemService(NotificationManager::class.java) ?: return
        fun k(id: String, n: String, w: Int, f: NotificationChannel.() -> Unit = {}) = nm.createNotificationChannel(NotificationChannel(id, n, w).apply(f))
        k(JAZDA, "Przebieg jazdy (mSIP)", NotificationManager.IMPORTANCE_LOW) { setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC }
        k(WYSIADKA, "Przypomnienia o wysiadaniu", NotificationManager.IMPORTANCE_HIGH) { enableVibration(true); vibrationPattern = longArrayOf(0, 400, 200, 400); lockscreenVisibility = Notification.VISIBILITY_PUBLIC }
        k(ODJAZD, "Przypomnienia o odjazdach", NotificationManager.IMPORTANCE_HIGH) { enableVibration(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC }
        k(UTRUDNIENIA, "Utrudnienia na ulubionych liniach", NotificationManager.IMPORTANCE_DEFAULT) }
    fun zgoda(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun wlaczone(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun ustawienia(c: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)

    /** dotknięcie powiadomienia otwiera aplikację we właściwym miejscu ([Glowna.otworz]) */
    fun wejscie(c: Context, co: String, nr: Int, dane: Map<String, String> = emptyMap()): PendingIntent = PendingIntent.getActivity(c, nr, Intent(c, Glowna::class.java).setAction("zi.$co.$nr").putExtra("co", co).apply { dane.forEach { (k, v) -> putExtra(k, v) } }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun budowa(c: Context, kanal: String) = NotificationCompat.Builder(c, kanal).setSmallIcon(R.drawable.powiadomienie).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    fun pokaz(c: Context, nr: Int, n: Notification) { if (zgoda(c)) runCatching { @Suppress("MissingPermission") NotificationManagerCompat.from(c).notify(nr, n) } }

    /** znak linii jako obrazek powiadomienia */
    fun znak(c: Context, r: Route, pal: Palette): Bitmap { val w = 192; val b = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val f = w.toFloat(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kolorLinii(r, pal, JASNE).toArgb() }
        if (okragly(r)) cv.drawCircle(f / 2, f / 2, f / 2, p) else cv.drawRoundRect(0f, 0f, f, f, f * Rog.ZNAK, f * Rog.ZNAK, p); p.color = if (r.f || r.t == "rail") kolorHex(pal.text(r)).toArgb() else android.graphics.Color.WHITE; p.typeface = ResourcesCompat.getFont(c, R.font.roboto_condensed_600); p.textAlign = Paint.Align.CENTER; p.textSize = f * .6f
        val sz = p.measureText(r.n); val max = f * if (okragly(r)) .74f else .86f; if (sz > max) p.textSize *= max / sz; cv.drawText(r.n, f / 2, f / 2 - (p.ascent() + p.descent()) / 2, p); return b }

    fun wysiadka(c: Context, j: Jazda, cel: Int, teraz: Double) { val s = c.stan; val m = s.jazda.m ?: return; val t = j.t(cel) + s.jazda.spoznienie(j, teraz)
        pokaz(c, NR_WYSIADKI, budowa(c, WYSIADKA).setLargeIcon(znak(c, j.r, m.pal)).setContentTitle("Wysiądź na następnym przystanku").setContentText("${j.st[cel].name}, przyjazd o ${BoardTime.clock(t)}").setCategory(NotificationCompat.CATEGORY_NAVIGATION).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setTimeoutAfter(600000).setContentIntent(wejscie(c, "msip", NR_WYSIADKI)).build()) }

    /** powiadomienie o trwającej jeździe: następny przystanek, odliczanie, postęp trasy */
    fun jazda(c: Context, s: Stan): Notification { val q = s.jazda; val j = q.k; val m = q.m; val b = budowa(c, JAZDA).setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_NAVIGATION).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setContentIntent(wejscie(c, "msip", NR_JAZDY))
            .addAction(0, "Zakończ", PendingIntent.getService(c, 0, Intent(c, JazdaWTle::class.java).setAction(JazdaWTle.KONIEC), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)); if (j == null || m == null) return b.setContentTitle("mSIP").build()
        val teraz = m.clock.nowM(); val hd = q.hd; val x = q.miejsce; val sp = q.spoznienie(j, teraz); fun za(i: Int) = (j.t(i) + sp - teraz).let { if (it < 1) "< 1 min" else "${Math.round(it)} min" }
        val stoi = x?.cur == hd; val rail = j.r.t == "rail"
        b.setLargeIcon(znak(c, j.r, m.pal))
        val co = when { x == null -> "Trwa ustalanie położenia"; stoi && hd == j.last -> (if (rail) "Stacja końcowa: " else "Przystanek końcowy: ") + j.st[hd].name; stoi -> (if (rail) "Stacja: " else "Przystanek: ") + j.st[hd].name; else -> (if (rail) "Następna stacja: " else "Następny przystanek: ") + j.st[hd].name }; val opis = (if (x != null && !stoi) za(hd) + ", kierunek: " else "Kierunek: ") + j.head
        val cel = q.cel; b.setContentTitle(co).setContentText(opis); if (cel != null) b.setStyle(NotificationCompat.BigTextStyle().bigText(opis + "\nWysiadanie: ${j.st[cel].name}, ${za(cel)}")); b.setProgress(j.last, hd, false)
        if (Build.VERSION.SDK_INT >= 36) { b.setRequestPromotedOngoing(true); if (!stoi && x != null) b.setShortCriticalText(za(hd).replace("< ", "<")) }; return b.build() }
}

/** Działa tylko w czasie jazdy rozpoczętej przez użytkownika w mSIP: zapowiedzi i przypomnienie o wysiadaniu przy zgaszonym ekranie. */
class JazdaWTle : Service() {
    private var wl: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int { val s = stan
        val typ = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or gps(s) else if (Build.VERSION.SDK_INT >= 29) gps(s) else 0
        val ok = runCatching { ServiceCompat.startForeground(this, Powiadomienia.NR_JAZDY, Powiadomienia.jazda(this, s), typ) }.isSuccess
        if (i?.action == KONIEC) s.jazda.koniec(); if (!ok || s.jazda.k == null) { dziala = false; stopSelf(); return START_NOT_STICKY }; dziala = true
        if (wl == null) wl = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zi:jazda")?.apply { setReferenceCounted(false); acquire(3 * 3600000L) }; return START_NOT_STICKY }
    private fun gps(s: Stan) = if (Build.VERSION.SDK_INT >= 29 && s.msipTelefon && maZgode(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
    override fun onDestroy() { dziala = false; runCatching { wl?.release() }; wl = null; super.onDestroy() }
    companion object { const val KONIEC = "zi.koniec"; @Volatile var dziala = false; private set
        private fun potrzebna(s: Stan) = s.jazda.k != null && (s.jazda.glos || s.jazda.cel != null || s.powJazda && Powiadomienia.zgoda(s.app))
        /** po każdej zmianie: włączyć albo wyłączyć (włączyć można tylko, gdy aplikacja jest na ekranie) */
        fun sprawdz(s: Stan) { val i = Intent(s.app, JazdaWTle::class.java); if (potrzebna(s)) { if (s.widac.value) runCatching { ContextCompat.startForegroundService(s.app, i) } } else if (dziala) { dziala = false; s.app.stopService(i) } }
        fun odswiez(s: Stan) { if (dziala && s.jazda.k != null) Powiadomienia.pokaz(s.app, Powiadomienia.NR_JAZDY, Powiadomienia.jazda(s.app, s)) } }
}

/** Przypomnienie o odjeździe: [kiedy] – odjazd według ostatnio znanych danych, [plan] – z rozkładu (ms). */
class Przypomnienie(val id: Int, val kod: String, val r: String, val n: String, val kier: String, val st: String, val town: String?, val slup: String, val kiedy: Long, val plan: Long, val przed: Int) {
    fun json() = JsonObject().apply { addProperty("i", id); addProperty("m", kod); addProperty("r", r); addProperty("n", n); addProperty("h", kier); addProperty("s", st); if (town != null) addProperty("c", town); addProperty("p", slup); addProperty("t", kiedy); addProperty("t0", plan); addProperty("w", przed) }
    fun na(t: Long) = Przypomnienie(id, kod, r, n, kier, st, town, slup, t, plan, przed)
    companion object { fun z(o: JsonObject) = Przypomnienie(o["i"].asInt, o["m"].asString, o["r"].asString, o["n"].asString, o["h"].asString, o["s"].asString, o["c"]?.asString, o["p"].asString, o["t"].asLong, o["t0"].asLong, o["w"].asInt) }
}

/** Przypomnienia o odjazdach: budzik systemu, przed samym powiadomieniem sprawdzane jest opóźnienie. */
class Przypomnienia(private val s: Stan) {
    var l by mutableStateOf(runCatching { JsonParser.parseString(s.prefs.getString("przypomnienia", "[]")).asJsonArray.map { Przypomnienie.z(it.asJsonObject) } }.getOrDefault(emptyList())); private set
    private val am = s.app.getSystemService(AlarmManager::class.java)
    private fun zapisz(n: List<Przypomnienie>) { l = n.sortedBy { it.kiedy }; s.prefs.edit().putString("przypomnienia", JsonArray().apply { l.forEach { add(it.json()) } }.toString()).apply() }
    private fun budzik(p: Przypomnienie) = PendingIntent.getBroadcast(s.app, p.id, Intent(s.app, Budzik::class.java).setAction(Budzik.ODJAZD).putExtra("id", p.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun mozna() = Build.VERSION.SDK_INT < 31 || am?.canScheduleExactAlarms() == true
    private fun nastaw(p: Przypomnienie) { val t = maxOf(p.kiedy - p.przed * 60000L, System.currentTimeMillis() + 1000); runCatching { if (mozna()) am?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, budzik(p)) else am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, budzik(p)) } }
    fun dla(b: Board, kod: String): Przypomnienie? { val pl = czas(s.miasto ?: return null, b.sch); return l.firstOrNull { it.kod == kod && it.r == b.r.id && it.st == b.stop && it.slup == b.pole && it.plan == pl } }
    fun dodaj(m: Miasto, b: Board, town: String?, przed: Int) { val pl = czas(m, b.sch); usun(l.filter { it.kod == m.kod && it.r == b.r.id && it.st == b.stop && it.slup == b.pole && it.plan == pl }); val id = (l.maxOfOrNull { it.id } ?: 99) + 1
        val p = Przypomnienie(id, m.kod, b.r.id, b.r.n, b.head, b.stop, town, b.pole, pl + Math.round((b.t - b.sch) * 60000), pl, przed); zapisz(l + p); nastaw(p) }
    fun usun(x: List<Przypomnienie>) { if (x.isEmpty()) return; x.forEach { am?.cancel(budzik(it)) }; val id = x.map { it.id }.toSet(); zapisz(l.filter { it.id !in id }) }
    /** po uruchomieniu telefonu, aktualizacji aplikacji i zmianie godziny budziki trzeba nastawić od nowa */
    fun przywroc() { val ms = System.currentTimeMillis(); val (stare, akt) = l.partition { it.kiedy < ms - 60000 }; usun(stare); akt.forEach { nastaw(it) } }

    /** minuta dnia (z zegara) → chwila */
    private fun czas(m: Miasto, min: Double): Long = m.clock.now().toLocalDate().atStartOfDay().plusMinutes(Math.round(min)).atZone(m.clock.zone).toInstant().toEpochMilli()
    /** budzik zadzwonił: gdy pojazd jest opóźniony, przypomnienie przesuwa się razem z nim */
    suspend fun dzwoni(id: Int) { var p = l.firstOrNull { it.id == id } ?: return; val c = s.app
        val t = withTimeoutOrNull(8000) { withContext(Dispatchers.IO) { runCatching { naZywo(p) }.getOrNull() } }; if (t != null) p = p.na(t); val ms = System.currentTimeMillis()
        if (p.kiedy - p.przed * 60000L > ms + 75000) { zapisz(l.map { if (it.id == id) p else it }); nastaw(p); return }
        usun(listOf(p)); val min = Math.round((p.kiedy - ms) / 60000.0).toInt(); if (min < -1) return; val r = s.miasto?.takeIf { it.kod == p.kod }?.let { m -> m.ix.byId[p.r]?.let { it to m.pal } }; val op = Math.round((p.kiedy - p.plan) / 60000.0).toInt()
        val g = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(p.kiedy), ZEGAR().zone).let { "%02d:%02d".format(it.hour, it.minute) }
        val b = Powiadomienia.budowa(c, Powiadomienia.ODJAZD).setContentTitle((if (min < 1) "Odjazd teraz" else "Odjazd za $min min") + (if (r == null) ", linia ${p.n}" else "")).setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setTimeoutAfter(maxOf(60000, p.kiedy - ms + 60000)).setContentIntent(Powiadomienia.wejscie(c, "przystanek", p.id, mapOf("m" to p.kod, "s" to p.st, "c" to (p.town ?: ""))))
        val tekst = "Przystanek: ${p.st}" + (if (p.slup.isNotEmpty()) " ${p.slup}" else ""); b.setContentText("Kierunek: ${p.kier}").setStyle(NotificationCompat.BigTextStyle().bigText("Kierunek: ${p.kier}\n$tekst\nOdjazd: $g" + if (op > 0) ", opóźnienie $op min" else "")); r?.let { (x, pal) -> b.setLargeIcon(Powiadomienia.znak(c, x, pal)) }
        Powiadomienia.pokaz(c, p.id, b.build()) }
    private fun naZywo(p: Przypomnienie): Long? { val m = s.miasto?.takeIf { it.kod == p.kod } ?: s.baza.local(areaOfCity(p.kod))?.let { Miasto(p.kod, it) } ?: return null; val nowM = m.clock.nowM(); val st = StopSel(p.st, p.kod, town = p.town); val plan = m.clock.minutes(p.plan)
        return m.live.departures(st, m.bo.around(st, nowM - 30, nowM + 120))?.firstOrNull { it.live && it.r.n == p.n && (p.slup.isEmpty() || it.pole == p.slup) && Math.abs(it.sch - plan) <= 1.5 }?.let { p.plan + Math.round((it.t - it.sch) * 60000) } }
}

class Budzik : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val s = c.stan; if (i.action != ODJAZD) { s.przypomnienia.przywroc(); return }; val id = i.getIntExtra("id", 0); val w = goAsync(); s.zakres.launch { try { s.przypomnienia.dzwoni(id) } finally { w.finish() } } }
    companion object { const val ODJAZD = "zi.odjazd" }
}

/** Utrudnienia na ulubionych liniach: tylko po włączeniu w ustawieniach, raz na godzinę między 5 a 23. */
class Utrudnienia(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result { val s = applicationContext.stan; val h = LocalTime.now().hour; val kod = s.kod; if (!s.powUtrudnienia || kod == null || !Powiadomienia.zgoda(applicationContext)) { ustaw(applicationContext, false); return Result.success() }; if (h < 5 || h >= 23 || s.widac.value) return Result.success()
        val z = withContext(Dispatchers.IO) { s.baza.local(areaOfCity(kod)) } ?: return Result.success(); val l = withContext(Dispatchers.IO) { runCatching { Alerts(Feeds(z, Clock()), kod).load() }.getOrNull() } ?: return Result.success()
        val ix = withContext(Dispatchers.IO) { z.index(areaOfCity(kod)) }; val ul = s.ulubioneLinie(kod).mapNotNull { ix.byId[it] }.associateBy { it.n }; val znane = s.prefs.getStringSet("utrZnane", null)
        val nowe = Alerts.traffic(l).filter { a -> a.lines.any { it in ul } }; s.prefs.edit().putStringSet("utrZnane", nowe.map { "$kod|${it.key}" }.toSet()).apply(); if (znane == null) return Result.success()
        val pal = Palette(ix); nowe.filter { "$kod|${it.key}" !in znane }.take(3).forEach { a -> val nr = 1000 + Math.floorMod(a.key.hashCode(), 100000); val r = a.lines.firstNotNullOf { ul[it] }
            Powiadomienia.pokaz(applicationContext, nr, Powiadomienia.budowa(applicationContext, Powiadomienia.UTRUDNIENIA).setLargeIcon(Powiadomienia.znak(applicationContext, r, pal)).setContentTitle(a.title).setContentText(a.text).setStyle(NotificationCompat.BigTextStyle().bigText(a.text)).setAutoCancel(true).setContentIntent(Powiadomienia.wejscie(applicationContext, "linia", nr, mapOf("m" to kod, "l" to r.id))).build()) }
        return Result.success() }
    companion object { fun ustaw(c: Context, on: Boolean) { val w = WorkManager.getInstance(c); if (!on) w.cancelUniqueWork("utrudnienia") else { c.stan.prefs.edit().remove("utrZnane").apply(); w.enqueueUniquePeriodicWork("utrudnienia", ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<Utrudnienia>(1, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build()) } } }
}
