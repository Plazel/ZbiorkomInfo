package io.github.plazel.zbiorkominfo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import io.github.plazel.zbiorkominfo.core.Jezyk

/** wybór „Język telefonu” (zapis ustawienia) */ const val TELEFONU = "tel"

/** Słownik wybranego języka (null – polski). Zmiana odświeża wszystkie teksty na ekranie. */
object Slowa {
    var jezyk by mutableStateOf<Jezyk?>(null); private set
    /** nazwy przystanków otwartego miasta – nie są tłumaczone, choć niektóre są zwykłymi słowami („Zamek”, „Biała”, „Polska”) */ var nazwy: Set<String> = emptySet()
    /** tylko testy: teksty, które zostały po polsku */ var brak: MutableSet<String>? = null
    /** tylko testy: język telefonu */ var telefon: String? = null
    /** pierwszy język z listy języków telefonu, w którym jest aplikacja; żaden – angielski */
    fun telefonu(l: android.os.LocaleList): String = telefon ?: (0 until l.size()).firstNotNullOfOrNull { i -> l[i].language.let { if (it == "nb" || it == "nn") "no" else it }.takeIf { it in Jezyk.NAZWY } } ?: "en"
    fun wczytaj(c: Context, kod: String) { jezyk = if (kod == "pl") null else runCatching { Jezyk(kod, c.assets.open("jezyki/$kod.json").use { it.readBytes().decodeToString() }) }.getOrNull() }
}

/** Tekst w wybranym języku. Teksty pokazywane przez [T], podpisy przycisków i opisy dla czytnika ekranu tłumaczą się same – wołać tylko tam, gdzie tekst idzie poza nimi (powiadomienia, systemowe okienka). */
fun tr(t: String): String { val j = Slowa.jezyk ?: return t; if (t in Slowa.nazwy) return t; return j.tr(t).also { r -> if (r == t) Slowa.brak?.add(t) } }

/** Słowo interfejsu, które bywa też nazwą przystanku („Biała”, „Polska”). */ fun slowo(t: String): String = Slowa.jezyk?.tr(t) ?: t

/** Opisy dla czytnika ekranu – zamiast tych samych nazw z biblioteki Compose (nie importować tamtych: byłyby po polsku). */
var SemanticsPropertyReceiver.contentDescription: String
    get() = throw UnsupportedOperationException(); set(v) { set(SemanticsProperties.ContentDescription, listOf(tr(v))) }
var SemanticsPropertyReceiver.stateDescription: String
    get() = throw UnsupportedOperationException(); set(v) { set(SemanticsProperties.StateDescription, tr(v)) }
