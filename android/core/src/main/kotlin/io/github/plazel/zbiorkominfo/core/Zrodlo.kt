package io.github.plazel.zbiorkominfo.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Skąd biorą się dane: pliki strony (aplikacja – z sieci i pamięci urządzenia, testy – z katalogu data/) i serwery na żywo. */
interface Source {
    /** plik strony, np. "ix/tri.json"; null – brak pliku */
    fun file(path: String): ByteArray?
    /** odpowiedź serwera na żywo; null – brak połączenia albo błąd */
    fun fetch(url: String, timeoutMs: Int = 9000): ByteArray?
    fun index(area: String): Index
    fun line(r: Route): Line
}

/** Zegar w strefie miasta. */
class Clock(val zone: ZoneId = ZoneId.of("Europe/Warsaw"), val ms: () -> Long = System::currentTimeMillis) {
    fun now(): LocalDateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms()), zone)
    fun today(): Day = dayOf(now().toLocalDate())
    /** minuty od początku dnia – z godziny na zegarze (dzień zmiany czasu nie przesuwa rozkładu) */
    fun nowM(): Double { val n = now(); return n.hour * 60 + n.minute + n.second / 60.0 + n.nano / 6e10 }
    /** chwila (ms) → minuty od początku dzisiejszego dnia */
    fun minutes(at: Long): Double { val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(at), zone); val d = t.toLocalDate().toEpochDay() - now().toLocalDate().toEpochDay(); return d * 1440 + t.hour * 60 + t.minute + t.second / 60.0 + t.nano / 6e10 }
}
