package io.github.plazel.zbiorkominfo.core

import java.io.File

/** Dane strony z katalogu repozytorium (data/) – do testów. */
class Dane(val dir: File) {
    private val packs = HashMap<String, Map<String, Line>>()
    private val idx = HashMap<String, Index>()
    fun index(area: String) = idx.getOrPut(area) { File(dir, "ix/$area.json").bufferedReader().use { Reader_.index(it) } }
    fun line(r: Route): Line = packs.getOrPut(r.rp!!) { File(dir, "rp/${r.rp}.json").bufferedReader().use { Reader_.pack(it) } }.getValue(r.id)
}
