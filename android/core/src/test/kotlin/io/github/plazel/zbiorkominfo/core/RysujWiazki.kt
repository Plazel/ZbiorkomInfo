package io.github.plazel.zbiorkominfo.core

import java.awt.*
import java.awt.image.BufferedImage
import java.io.File

/** Rysunek linii jadących jedną ulicą (podgląd układu obok siebie). ./uruchom.sh RysujWiazki obszar "6,2,3" lat lon metry plik.png */
fun main(a: Array<String>) {
    val ix = Dane(File("../data")).index(a[0]); val pal = Palette(ix); val md = MapData.read(File("../data/" + MapData.path(a[0])).readBytes())
    val rs = a[1].split(',').map { n -> ix.routes.first { it.n == n } }; val t0 = System.nanoTime(); val s = Bundles.of(rs.map { r -> pal.of(r) to md.lines.getValue(r.id).shapes }); println("${s.size} odcinków, ${(System.nanoTime() - t0) / 1000000} ms")
    val w = 1000; val la = a[2].toDouble(); val lo = a[3].toDouble(); val k = w / a[4].toDouble(); val im = BufferedImage(w, w, BufferedImage.TYPE_INT_RGB); val g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.color = Color.WHITE; g.fillRect(0, 0, w, w); val th = 6f
    s.forEach { q -> val n = q.shape.size; val x = DoubleArray(n) { w / 2 + (q.shape.lon(it) - lo) * Math.cos(la * Math.PI / 180) * 111320 * k }; val y = DoubleArray(n) { w / 2 - (q.shape.lat(it) - la) * 110540 * k }; val p = java.awt.geom.Path2D.Double()
        for (i in 0 until n) { var nx = 0.0; var ny = 0.0; var c = 0; for (e in listOf(i - 1, i)) if (e >= 0 && e < n - 1) { val d = Math.hypot(x[e + 1] - x[e], y[e + 1] - y[e]); if (d > 0) { nx += -(y[e + 1] - y[e]) / d; ny += (x[e + 1] - x[e]) / d; c++ } }; val d = Math.hypot(nx, ny).let { if (it < .3) 1.0 else it }; val f = q.off * th / d * (if (c == 2) minOf(1.6, 2 / d) else 1.0); val px = x[i] + nx * f; val py = y[i] + ny * f; if (i == 0) p.moveTo(px, py) else p.lineTo(px, py) }
        g.color = Color.decode(q.key.let { if (it.length == 4) "#" + it.drop(1).map { c -> "$c$c" }.joinToString("") else it }); g.stroke = BasicStroke(th, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(p) }
    javax.imageio.ImageIO.write(im, "png", File(a[5]))
}
