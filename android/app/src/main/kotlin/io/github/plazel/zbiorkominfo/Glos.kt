package io.github.plazel.zbiorkominfo

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import io.github.plazel.zbiorkominfo.core.Czesc
import io.github.plazel.zbiorkominfo.core.Mowa
import java.util.Locale

/** Zapowiedzi mSIP i mKomputera: mówi głos zapisany w telefonie, gong gra w tej samej kolejce. Muzyka z innej aplikacji cichnie na czas zapowiedzi. */
class Glos(private val app: Context) {
    private var tts: TextToSpeech? = null; private var gotowy = false; private val okno = Handler(Looper.getMainLooper()); private var nr = 0; private val glosy = HashMap<String, Voice?>()
    private val am = app.getSystemService(AudioManager::class.java); private var fokus: AudioFocusRequest? = null
    private val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    /** [f] dostaje false, gdy telefon nie ma głosu dla języka [l] */
    fun przygotuj(l: String, f: (Boolean) -> Unit) { if (tts != null && gotowy) { f(ma(l)); return }; tts?.shutdown()
        tts = TextToSpeech(app) { st -> okno.post { val t = tts ?: return@post; gotowy = st == TextToSpeech.SUCCESS; if (gotowy) { t.setAudioAttributes(attr); t.setSpeechRate(.95f); GONGI.forEach { (k, g) -> t.addEarcon("[$k]", app.packageName, g.second) }
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) {}; override fun onDone(id: String?) = koniec(id); @Deprecated("stare Androidy") override fun onError(id: String?) = koniec(id); override fun onError(id: String?, kod: Int) = koniec(id) }) }; f(gotowy && ma(l)) } } }
    private fun koniec(id: String?) { if (id == "$nr-k") oddaj() }
    private fun ma(l: String) = (tts?.isLanguageAvailable(lok(l)) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
    private fun lok(l: String) = Locale.forLanguageTag(JEZYK[l] ?: l)

    /** głos języka: najpierw o wybranej płci, z działających bez internetu – najlepszy */
    private fun glos(l: String, meski: Boolean): Voice? = glosy.getOrPut("$l$meski") { val loc = lok(l); val w = runCatching { tts?.voices }.getOrNull().orEmpty().filter { it.locale.language == loc.language && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        w.filter { plec(it.name) == meski }.ifEmpty { w }.sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }.thenBy { it.locale.country != loc.country }.thenByDescending { it.quality }.thenBy { it.name }).firstOrNull() }

    /** [gong] – klucz z [GONGI] albo null; część w języku, którego telefon nie zna, jest pomijana (obcy głos przekręcałby nazwy) */
    fun powiedz(l: List<Czesc>, gong: String?, meski: Boolean) { val t = tts?.takeIf { gotowy } ?: return; val n = ++nr; val a = l.filter { ma(it.l) }.flatMap { c -> c.t.split(" ‖ ").map { Czesc(it, c.l) } }; if (a.isEmpty() && gong == null) return; zajmij(); var q = TextToSpeech.QUEUE_FLUSH
        if (gong != null) { t.playEarcon("[$gong]", q, null, if (a.isEmpty()) "$n-k" else "$n-g"); q = TextToSpeech.QUEUE_ADD }
        a.forEachIndexed { i, c -> if (i > 0) t.playSilentUtterance(if (a[i - 1].l != c.l) 80 else 300, TextToSpeech.QUEUE_ADD, null); t.language = lok(c.l); glos(c.l, meski)?.let { t.voice = it }; t.speak(Mowa.sayAs(c.t), q, null, if (i == a.size - 1) "$n-k" else "$n-$i"); q = TextToSpeech.QUEUE_ADD } }
    fun gong(k: String) { if (GONGI[k]?.second != null) powiedz(emptyList(), k, false) }
    fun cisza() { nr++; tts?.stop(); oddaj() }
    /** ustawienie głosu zmienione albo doinstalowany głos */ fun odNowa() = glosy.clear()
    fun zwolnij() { cisza(); tts?.shutdown(); tts = null; gotowy = false; glosy.clear() }
    private fun zajmij() { if (fokus != null) return; val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr).build(); fokus = f; am?.requestAudioFocus(f) }
    private fun oddaj() { fokus?.let { am?.abandonAudioFocusRequest(it) }; fokus = null }

    companion object {
        /** gongi: klucz ustawienia strony (ztm.gdGong) → nazwa i dźwięk */
        val GONGI = linkedMapOf("ber" to ("Berlin" to R.raw.gong_ber2), "dus" to ("Düsseldorf" to R.raw.gong_dus), "muc" to ("Monachium" to R.raw.gong_muc), "nord" to ("Nordbahn" to R.raw.gong_nord), "poz" to ("Poznań" to R.raw.gong), "prg" to ("Praga" to R.raw.gong_prg), "rg" to ("R&G" to R.raw.gong_rg), "wien" to ("Wiedeń" to R.raw.gong_wien))
        private val JEZYK = mapOf("pl" to "pl-PL", "en" to "en-GB", "de" to "de-DE", "cs" to "cs-CZ", "sk" to "sk-SK", "nl" to "nl-NL", "no" to "nb-NO")
        fun instalacja() = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
        // Android nie podaje płci głosu: Google – druga litera kodu (…-x-jmk-…: m, …-x-zfg-…: f; wyjątki wypisane), Samsung – SMTf/SMTm
        private val KOD = Regex("-x-([a-z]{3})\\b"); private val SAM = Regex("SMT([fm])"); private val INNE = mapOf("oda" to false, "gba" to false, "gbc" to false, "gbg" to false, "gbb" to true, "gbd" to true, "rjs" to true, "deb" to true, "deg" to true, "dea" to false)
        /** true – męski, false – żeński, null – nie wiadomo */
        fun plec(n: String): Boolean? = SAM.find(n)?.let { it.groupValues[1] == "m" } ?: KOD.find(n)?.groupValues?.get(1)?.let { INNE[it] ?: when (it[1]) { 'm' -> true; 'f' -> false; else -> null } }
    }
}
