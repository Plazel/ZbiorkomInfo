package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Symbole pojazdów z mapy na jednym obrazku (koło z numerem, strzałka, brygada): gradle :app:testDebugUnitTest --tests '*ZnakiMapy*' -Pzrzuty=KATALOG */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ZnakiMapy {
    @Test fun arkusz() { val kat = System.getProperty("zi.zrzuty") ?: return; val c = RuntimeEnvironment.getApplication()!!; val d = 3f; val o = Obrazki(c, d); val b = Bitmap.createBitmap(1170, 900, Bitmap.Config.ARGB_8888); val q = Canvas(b)
        val l = listOf("6" to 0xFFD71920, "12" to 0xFF1F6FB5, "127" to 0xFF5D6977, "210" to 0xFF5D6977, "N11" to 0xFF111111, "E-2" to 0xFFC0392B, "SKA1" to 0xFF2E9E44, "M105" to 0xFF5D6977, "L-29" to 0xFF5D6977, "RE31" to 0xFF2E9E44, "S13" to 0xFF2E9E44, "Beliansky" to 0xFF2E9E44, "Bardejov" to 0xFF1F6FB5)
        listOf(0xFFF2F2F0, 0xFF1D2126).forEachIndexed { tlo, k -> q.save(); q.clipRect(0f, tlo * 450f, 1170f, tlo * 450f + 450); q.drawColor(k.toInt()); q.restore()
            l.forEachIndexed { i, (n, kol) -> val x = 85f + (i % 7) * 165; val y = 75f + tlo * 450 + (i / 7) * 150 + 0f; val kat0 = i * 47f; fun put(m: Bitmap, a: Float = 0f) { q.save(); q.translate(x, y); q.rotate(a); q.drawBitmap(m, -m.width / 2f, -m.height / 2f, null); q.restore() }
                put(o.strzalka(kol.toInt()), kat0); if (i % 2 == 1) put(o.brygada("${i * 3}", kol.toInt(), Math.sin(Math.toRadians(kat0.toDouble())) < .3)); put(o.pojazd(n, kol.toInt(), -1)) } }
        File(kat, "znaki.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; println("  ok znaki zapisane") }
}
