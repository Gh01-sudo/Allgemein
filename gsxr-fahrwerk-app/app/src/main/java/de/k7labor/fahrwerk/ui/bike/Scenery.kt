package de.k7labor.fahrwerk.ui.bike

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import de.k7labor.fahrwerk.physics.ScenarioId
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Kulisse je Fahrsituation (1.8): Landstraße, Rennstrecke, Stadt, Baustelle, Bahnübergang und Werkstatt,
 * jeweils hell (Tag) und dunkel (Nacht). Die Ebenen laufen unterschiedlich schnell mit (Tiefenwirkung).
 */
enum class Scene { COUNTRY, TRACK, TOWN, WORKS, RAIL, GARAGE }

/** Passende Kulisse zur Situation: Schlagloch und Rippen in der Stadt, Vollbremsung, Wheelie und Runde auf der Rennstrecke … */
fun sceneFor(id: ScenarioId): Scene = when (id) {
    ScenarioId.POTHOLE, ScenarioId.RIPPLES -> Scene.TOWN
    ScenarioId.FULLBRAKE, ScenarioId.WHEELIE, ScenarioId.LAP -> Scene.TRACK
    ScenarioId.RAILS -> Scene.RAIL
    ScenarioId.EDGE -> Scene.WORKS
    else -> Scene.COUNTRY
}

/** Fester Pseudo-Zufall 0..1 je ganzer Zahl (gleiche Kulisse bei jedem Bild). */
internal fun sh(i: Int): Double {
    var x = i * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0x7FFFFFFF) / 2147483647.0
}

private class Pal(dark: Boolean) {
    val skyTop = if (dark) Color(0xFF0A1222) else Color(0xFF4F8FD3)
    val skyMid = if (dark) Color(0xFF14203A) else Color(0xFF97C1E8)
    val skyLow = if (dark) Color(0xFF26324C) else Color(0xFFE4EFF6)
    val mountain = if (dark) Color(0xFF1C2735) else Color(0xFF8EA4BC)
    val mountainSnow = if (dark) Color(0xFF39475A) else Color(0xFFE9EFF5)
    val hill = if (dark) Color(0xFF17281C) else Color(0xFF86B46E)
    val grass = if (dark) Color(0xFF1A2B1C) else Color(0xFF74AC5B)
    val treeDark = if (dark) Color(0xFF0F2015) else Color(0xFF2F7A3A)
    val treeLight = if (dark) Color(0xFF15301D) else Color(0xFF4C9A48)
    val trunk = if (dark) Color(0xFF2A2018) else Color(0xFF6B4A2E)
    val rail = if (dark) Color(0xFF5B6470) else Color(0xFFC9CED4)
    val post = if (dark) Color(0xFF3B424B) else Color(0xFF8C939B)
    val wall = if (dark) Color(0xFF3A3530) else Color(0xFFE3CFA9)
    val wall2 = if (dark) Color(0xFF34383F) else Color(0xFFD9D4C8)
    val roof = if (dark) Color(0xFF4A2620) else Color(0xFFC0533A)
    val window = if (dark) Color(0xFFFFD27A) else Color(0xFF7FA3C6)
    val windowOff = if (dark) Color(0xFF1E232B) else Color(0xFF6E8DAE)
    val walk = if (dark) Color(0xFF3A3F46) else Color(0xFFBFC3C8)
    val stand = if (dark) Color(0xFF2B3038) else Color(0xFF9AA1AA)
    val dark = dark
}

/** Hintergrund bis zur hinteren Fahrbahnkante (yBack). t: Zeit in s für ziehende Wolken und funkelnde Sterne. */
fun DrawScope.drawBackdrop(m: Mapper, scene: Scene, dark: Boolean, size: Size, yBack: Float, t: Double) {
    val p = Pal(dark)
    if (scene == Scene.GARAGE) { drawGarage(dark, size, yBack); return }
    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyMid, p.skyLow), 0f, yBack), size = Size(size.width, yBack + 1f))
    drawSkyObjects(p, size.width, yBack, t, m.camX)
    // Ebenen: x = Bildmitte + (Welt-x − Kamera·Faktor) · Maßstab
    fun lx(wx: Double, par: Double, s: Double) = (size.width / 2 + (wx - m.camX * par) * m.sc * s).toFloat()
    val sc = m.sc
    when (scene) {
        Scene.COUNTRY, Scene.RAIL -> {
            drawRidge(m, size.width, yBack, 0.02, 0.62, p.mountain, 31, snow = p.mountainSnow)
            drawRidge(m, size.width, yBack, 0.06, 0.34, p.hill, 57)
            // Baumreihe (Faktor 0,3, Maßstab 0,45)
            val s = 0.45; val par = 0.3; val cell = 4.0
            val xa = (m.camX * par) + (-size.width / 2) / (sc * s); val xb = (m.camX * par) + (size.width / 2) / (sc * s)
            var i = floor(xa / cell).toInt() - 1
            while (i * cell < xb + cell) {
                if (sh(i * 3) > 0.25) {
                    val x = lx(i * cell + sh(i * 7) * 2.5, par, s)
                    val h = ((2.8 + 2.2 * sh(i * 11)) * sc * s).toFloat()
                    val base = yBack - (0.9 * sc * 0.5).toFloat()
                    if (sh(i * 13) > 0.45) {
                        drawRect(p.trunk, Offset(x - h * 0.05f, base - h * 0.45f), Size(h * 0.1f, h * 0.45f))
                        drawCircle(p.treeDark, h * 0.32f, Offset(x, base - h * 0.65f))
                        drawCircle(p.treeLight, h * 0.22f, Offset(x - h * 0.08f, base - h * 0.75f))
                    } else {
                        val tri = Path().apply { moveTo(x, base - h); lineTo(x + h * 0.28f, base - h * 0.15f); lineTo(x - h * 0.28f, base - h * 0.15f); close() }
                        drawRect(p.trunk, Offset(x - h * 0.04f, base - h * 0.18f), Size(h * 0.08f, h * 0.18f))
                        drawPath(tri, p.treeDark)
                    }
                }
                i++
            }
            // Wiese bis zur Fahrbahn
            val gTop = yBack - (0.9 * sc * 0.5).toFloat()
            drawRect(Brush.verticalGradient(listOf(p.grass, p.grass.copy(red = p.grass.red * 0.85f, green = p.grass.green * 0.85f)), gTop, yBack), Offset(0f, gTop), Size(size.width, yBack - gTop))
            if (scene == Scene.RAIL) drawCrossings(m, p, size.width, yBack)
            drawGuardRail(m, p, size.width, yBack)
        }
        Scene.TOWN, Scene.WORKS -> {
            drawRidge(m, size.width, yBack, 0.02, 0.4, p.mountain, 31)
            drawHouses(m, p, size.width, yBack)
            val wTop = yBack - (0.55 * sc).toFloat()
            drawRect(p.walk, Offset(0f, wTop), Size(size.width, yBack - wTop))
            // Gehwegplatten
            var f = floor((m.camX - size.width / 2 / sc) / 1.5) * 1.5
            while (lx(f, 1.0, 1.0) < size.width) { val x = lx(f, 1.0, 1.0); drawLine(Color(0x22000000), Offset(x, wTop), Offset(x - (0.2 * sc).toFloat(), yBack), 1.2f); f += 1.5 }
            drawLine(if (dark) Color(0xFF59606A) else Color(0xFFE9ECEF), Offset(0f, yBack - 2f), Offset(size.width, yBack - 2f), 4f)
            drawLamps(m, p, size.width, wTop)
            if (scene == Scene.WORKS) drawWorks(m, p, size.width, yBack)
        }
        Scene.TRACK -> {
            drawRidge(m, size.width, yBack, 0.02, 0.36, p.mountain, 77)
            drawStands(m, p, size.width, yBack)
            val rTop = yBack - (0.45 * sc).toFloat()
            drawRect(if (dark) Color(0xFF2E2B27) else Color(0xFF8D877E), Offset(0f, rTop), Size(size.width, yBack - rTop))
            drawTyreWall(m, p, size.width, rTop)
        }
        Scene.GARAGE -> {}
    }
}

private fun DrawScope.drawSkyObjects(p: Pal, w: Float, h: Float, t: Double, camX: Double) {
    if (p.dark) {
        for (i in 0 until 70) {
            val a = ((0.75 + 0.25 * sin(t * 2 + i)) * (0.35 + 0.65 * sh(i * 11))).toFloat().coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = a), (0.8 + 1.4 * sh(i * 13)).toFloat(), Offset((sh(i * 3) * w).toFloat(), (sh(i * 7 + 1) * h * 0.85).toFloat()))
        }
        val c = Offset(w * 0.8f, h * 0.28f); val r = h * 0.07f
        drawCircle(Brush.radialGradient(listOf(Color(0x55BFD4FF), Color.Transparent), c, h * 0.35f), h * 0.35f, c)
        drawCircle(Color(0xFFF2EEE0), r, c)
        drawCircle(Color(0xFF14203A), r * 0.88f, Offset(c.x + r * 0.45f, c.y - r * 0.2f))
    } else {
        val c = Offset(w * 0.82f, h * 0.25f)
        drawCircle(Brush.radialGradient(listOf(Color(0x88FFF6D8), Color.Transparent), c, h * 0.5f), h * 0.5f, c)
        drawCircle(Color(0xFFFFF8E8), h * 0.06f, c)
        for (i in 0 until 6) {
            // Wolken ziehen langsam und kaum mit der Fahrt
            val span = 1.6
            val u = ((sh(i * 5 + 3) * span - 0.3 + (sh(i) + 0.5) * 0.004 * t - 0.0015 * camX) % span + span) % span - 0.3
            drawCloud(Offset((u * w).toFloat(), ((0.12 + 0.45 * sh(i * 9 + 2)) * h).toFloat()), ((0.07 + 0.06 * sh(i * 17)) * h).toFloat())
        }
    }
}

private fun DrawScope.drawCloud(c: Offset, r: Float) {
    val col = Color(0xF2FFFFFF)
    drawCircle(col, r, c)
    drawCircle(col, r * 0.75f, Offset(c.x - r * 1.0f, c.y + r * 0.25f))
    drawCircle(col, r * 0.8f, Offset(c.x + r * 1.05f, c.y + r * 0.2f))
    drawRoundRect(col, Offset(c.x - r * 1.6f, c.y + r * 0.2f), Size(r * 3.3f, r * 0.8f), CornerRadius(r * 0.4f))
}

/** Bergkette als glatte Silhouette; Faktor par steuert, wie schnell sie mitläuft. */
private fun DrawScope.drawRidge(m: Mapper, w: Float, yBack: Float, par: Double, amp: Double, col: Color, seed: Int, snow: Color? = null) {
    val path = Path()
    val base = yBack - (0.9 * m.sc * 0.5).toFloat()
    path.moveTo(0f, base)
    val steps = 64
    val hpx = yBack * amp
    val ph = seed * 0.37
    fun hAt(sx: Float): Double {
        val wx = m.camX * par + (sx - w / 2) / m.sc * 0.6
        return 0.55 + 0.25 * sin(wx * 0.35 + ph) + 0.14 * sin(wx * 0.9 + 1.3 + ph) + 0.06 * sin(wx * 2.1 + ph * 2)
    }
    for (j in 0..steps) { val sx = w * j / steps; path.lineTo(sx, (base - hAt(sx) * hpx).toFloat()) }
    path.lineTo(w, base); path.close()
    drawPath(path, col)
    if (snow != null) {
        for (j in 0 until steps) {
            val sx = w * j / steps; val hv = hAt(sx)
            if (hv > 0.82) {
                val y = (base - hv * hpx).toFloat()
                drawLine(snow.copy(alpha = 0.75f), Offset(sx, y + 2f), Offset(sx + w / steps, (base - hAt(sx + w / steps) * hpx).toFloat() + 2f), 4f)
            }
        }
    }
}

private fun DrawScope.drawGuardRail(m: Mapper, p: Pal, w: Float, yBack: Float) {
    val sc = m.sc
    val top = yBack - (0.75 * sc).toFloat(); val bh = (0.32 * sc).toFloat()
    var x = floor((m.camX - w / 2 / sc) / 4.0) * 4.0
    while (true) {
        val px = (w / 2 + (x - m.camX) * sc).toFloat()
        if (px > w + 20) break
        drawRect(p.post, Offset(px - (0.05 * sc).toFloat(), top + bh * 0.4f), Size((0.1 * sc).toFloat(), yBack - top - bh * 0.4f))
        x += 4.0
    }
    drawRect(Brush.verticalGradient(listOf(p.rail, p.post, p.rail), top, top + bh), Offset(0f, top), Size(w, bh))
    drawLine(Color(0x33000000), Offset(0f, top + bh * 0.5f), Offset(w, top + bh * 0.5f), 1.5f)
}

private fun DrawScope.drawHouses(m: Mapper, p: Pal, w: Float, yBack: Float) {
    val par = 0.35; val s = 0.55; val sc = m.sc * s
    val base = yBack - (0.55 * m.sc).toFloat()
    val cell = 9.0
    val xa = m.camX * par - w / 2 / sc; val xb = m.camX * par + w / 2 / sc
    var i = floor(xa / cell).toInt() - 1
    while (i * cell < xb + cell) {
        val wx = i * cell
        val bw = ((6.5 + 1.5 * sh(i * 3)) * sc).toFloat()
        val bh = ((5.0 + 4.0 * sh(i * 7)) * sc).toFloat()
        val x = (w / 2 + (wx - m.camX * par) * sc).toFloat()
        val wallC = if (sh(i * 5) > 0.5) p.wall else p.wall2
        drawRect(wallC, Offset(x, base - bh), Size(bw, bh))
        val roof = Path().apply { moveTo(x - bw * 0.06f, base - bh); lineTo(x + bw / 2, base - bh - bw * 0.22f); lineTo(x + bw * 1.06f, base - bh); close() }
        drawPath(roof, p.roof)
        val cols = 4; val rows = max(2, (bh / (bw / cols * 1.1f)).toInt())
        val ww = bw / cols * 0.45f; val wh = bh / rows * 0.42f
        for (r in 0 until rows) for (c in 0 until cols) {
            if (r == rows - 1 && c == 1) continue
            val lit = sh(i * 101 + r * 7 + c) > 0.45
            drawRect(if (lit) p.window else p.windowOff, Offset(x + bw / cols * (c + 0.27f), base - bh + bh / rows * (r + 0.28f)), Size(ww, wh))
        }
        drawRect(Color(0xFF6B5446), Offset(x + bw / cols * 1.2f, base - bh / rows * 0.75f), Size(bw / cols * 0.6f, bh / rows * 0.75f))
        i++
    }
}

private fun DrawScope.drawLamps(m: Mapper, p: Pal, w: Float, base: Float) {
    val sc = m.sc
    var x = floor((m.camX - w / 2 / sc) / 25.0) * 25.0 + 7.0
    while (true) {
        val px = (w / 2 + (x - m.camX) * sc).toFloat()
        if (px > w + 40) break
        val h = (4.2 * sc * 0.6).toFloat()
        drawLine(p.post, Offset(px, base), Offset(px, base - h), (0.08 * sc).toFloat())
        drawLine(p.post, Offset(px, base - h), Offset(px + h * 0.18f, base - h), (0.06 * sc).toFloat())
        val lampC = Offset(px + h * 0.18f, base - h + 4f)
        if (p.dark) drawCircle(Brush.radialGradient(listOf(Color(0x66FFE3A0), Color.Transparent), lampC, h * 0.45f), h * 0.45f, lampC)
        drawCircle(if (p.dark) Color(0xFFFFE9B5) else Color(0xFFE0E4E8), (0.12 * sc).toFloat(), lampC)
        x += 25.0
    }
}

/** Baustelle: Leitbaken (rot-weiß) und Pylonen am Fahrbahnrand. */
private fun DrawScope.drawWorks(m: Mapper, p: Pal, w: Float, yBack: Float) {
    val sc = m.sc
    var x = floor((m.camX - w / 2 / sc) / 3.0) * 3.0
    var k = 0
    while (true) {
        val px = (w / 2 + (x - m.camX) * sc).toFloat()
        if (px > w + 20) break
        val i = floor(x / 3.0).toInt()
        if (i % 4 == 0) {
            // Bake
            val bw = (0.25 * sc).toFloat(); val bh = (1.0 * sc).toFloat()
            for (s in 0 until 5) drawRect(if (s % 2 == 0) Color(0xFFD32F2F) else Color(0xFFF5F5F5), Offset(px - bw / 2, yBack - bh + bh * s / 5f), Size(bw, bh / 5f))
            drawRect(Color(0xFF222222), Offset(px - bw * 0.7f, yBack - 4f), Size(bw * 1.4f, 4f))
            if (p.dark) drawCircle(Color(0xFFFFC107), bw * 0.3f, Offset(px, yBack - bh - bw * 0.3f))
        } else {
            // Pylone
            val ch = (0.5 * sc).toFloat()
            val cone = Path().apply { moveTo(px, yBack - ch); lineTo(px + ch * 0.28f, yBack - 3f); lineTo(px - ch * 0.28f, yBack - 3f); close() }
            drawPath(cone, Color(0xFFF57C00))
            drawRect(Color(0xFFF5F5F5), Offset(px - ch * 0.15f, yBack - ch * 0.6f), Size(ch * 0.3f, ch * 0.12f))
            drawRect(Color(0xFF333333), Offset(px - ch * 0.34f, yBack - 4f), Size(ch * 0.68f, 4f))
        }
        x += 3.0; k++
    }
}

/** Bahnübergang: Andreaskreuz und Schranke alle 60 m (auch über die Schienen der Situation). */
private fun DrawScope.drawCrossings(m: Mapper, p: Pal, w: Float, yBack: Float) {
    val sc = m.sc
    var x = floor((m.camX - w / 2 / sc) / 60.0) * 60.0 - 2.0
    while (true) {
        val px = (w / 2 + (x - m.camX) * sc).toFloat()
        if (px > w + 200) break
        val h = (2.4 * sc).toFloat()
        drawRect(Color(0xFFF5F5F5), Offset(px - 3f, yBack - h), Size(6f, h))
        for (s in 0 until 6) if (s % 2 == 0) drawRect(Color(0xFFD32F2F), Offset(px - 3f, yBack - h + h * s / 6f * 0.5f), Size(6f, h / 12f))
        val c = Offset(px, yBack - h * 0.85f); val a = (0.45 * sc).toFloat()
        for (d in listOf(1f, -1f)) {
            drawLine(Color(0xFFD32F2F), Offset(c.x - a, c.y - a * d * 0.55f), Offset(c.x + a, c.y + a * d * 0.55f), 9f)
            drawLine(Color.White, Offset(c.x - a, c.y - a * d * 0.55f), Offset(c.x + a, c.y + a * d * 0.55f), 3f)
        }
        // Schranke (offen, schräg nach oben)
        val pivot = Offset(px + 10f, yBack - h * 0.35f)
        val len = (3.2 * sc).toFloat()
        val ang = -PI * 0.36
        val end = Offset(pivot.x + (len * kotlin.math.cos(ang)).toFloat(), pivot.y + (len * sin(ang)).toFloat())
        for (s in 0 until 8) {
            val a0 = s / 8f; val a1 = (s + 1) / 8f
            drawLine(if (s % 2 == 0) Color(0xFFD32F2F) else Color.White, Offset(pivot.x + (end.x - pivot.x) * a0, pivot.y + (end.y - pivot.y) * a0), Offset(pivot.x + (end.x - pivot.x) * a1, pivot.y + (end.y - pivot.y) * a1), 7f)
        }
        x += 60.0
    }
}

/** Tribüne mit Zuschauern und Flutlicht (Faktor 0,2). */
private fun DrawScope.drawStands(m: Mapper, p: Pal, w: Float, yBack: Float) {
    val par = 0.2; val s = 0.5; val sc = m.sc * s
    val base = yBack - (0.45 * m.sc).toFloat()
    val cell = 30.0
    val xa = m.camX * par - w / 2 / sc; val xb = m.camX * par + w / 2 / sc
    var i = floor(xa / cell).toInt() - 1
    val crowd = listOf(Color(0xFF1565C0), Color(0xFFFFC107), Color(0xFF2E7D32), Color(0xFFD32F2F), Color(0xFF455A64))
    while (i * cell < xb + cell) {
        val x = (w / 2 + (i * cell - m.camX * par) * sc).toFloat()
        val sw = (22 * sc).toFloat(); val shh = (4.5 * sc).toFloat()
        val stand = Path().apply { moveTo(x, base); lineTo(x, base - shh * 0.45f); lineTo(x + sw, base - shh); lineTo(x + sw, base); close() }
        drawPath(stand, p.stand)
        drawRect(if (p.dark) Color(0xFF3A404A) else Color(0xFFB7BDC4), Offset(x - 4f, base - shh * 1.25f), Size(sw + 8f, shh * 0.12f))
        for (r in 0 until 4) for (c in 0 until 28) {
            val fx = (c + 0.5f) / 28f
            val yRow = base - shh * (0.45f + 0.55f * fx) * (0.3f + r * 0.18f)
            drawCircle(crowd[Math.floorMod(c * 3 + r + i, crowd.size)].copy(alpha = if (p.dark) 0.7f else 0.9f), 2.2f, Offset(x + sw * fx, yRow + shh * 0.2f))
        }
        // Flutlicht
        val mx = x + sw + (3 * sc).toFloat(); val mh = (9 * sc).toFloat()
        drawLine(p.post, Offset(mx, base), Offset(mx, base - mh), 3f)
        drawRect(if (p.dark) Color(0xFFFFF3C4) else Color(0xFFE0E0E0), Offset(mx - 8f, base - mh - 6f), Size(16f, 8f))
        if (p.dark) drawCircle(Brush.radialGradient(listOf(Color(0x55FFF3C4), Color.Transparent), Offset(mx, base - mh), mh * 0.35f), mh * 0.35f, Offset(mx, base - mh))
        i++
    }
}

/** Reifenstapel mit rot-weißem Band vor der Tribüne (läuft mit der Straße). */
private fun DrawScope.drawTyreWall(m: Mapper, p: Pal, w: Float, top: Float) {
    val sc = m.sc
    val r = (0.3 * sc).toFloat()
    val y = top - r * 0.9f
    drawRect(Color(0xFF151515), Offset(0f, y - r * 0.6f), Size(w, r * 1.5f))
    var x = floor((m.camX - w / 2 / sc) / 0.6) * 0.6
    while (true) {
        val px = (w / 2 + (x - m.camX) * sc).toFloat()
        if (px > w + r) break
        val i = floor(x / 0.6).toInt()
        drawOval(Color(0xFF222222), Offset(px - r, y - r * 0.55f), Size(r * 2, r * 0.5f))
        drawRect(if (floor(x / 3.0).toInt() % 2 == 0) Color(0xFFD32F2F) else Color(0xFFF5F5F5), Offset(px - r, y - r * 0.05f), Size(r * 2f, r * 0.25f))
        drawLine(Color(0x55000000), Offset(px - r, y - r * 0.6f), Offset(px - r, y + r * 0.9f), 1f)
        x += 0.6
        if (i > 100000) break
    }
}

/** Werkstatt (Einstellen): Wand mit Lochblech, Werkzeug, Regal mit Kisten, Fliesenboden. */
private fun DrawScope.drawGarage(dark: Boolean, size: Size, floorY: Float) {
    val w = size.width
    drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF2B3139) else Color(0xFFE6E9ED), if (dark) Color(0xFF232830) else Color(0xFFD5DAE0)), 0f, floorY), size = Size(w, floorY))
    var x = 0f
    val panel = w / 6f
    while (x < w) { drawLine(Color(0x22000000), Offset(x, 0f), Offset(x, floorY), 2f); x += panel }
    // Lochblech mit Werkzeug
    val bx = w * 0.06f; val by = floorY * 0.18f; val bw = w * 0.42f; val bh = floorY * 0.42f
    drawRoundRect(if (dark) Color(0xFF4A515C) else Color(0xFFADB5BF), Offset(bx, by), Size(bw, bh), CornerRadius(6f))
    for (i in 0 until 14) for (j in 0 until 7) drawCircle(Color(0x33000000), 2.2f, Offset(bx + (i + 0.5f) * bw / 14f, by + (j + 0.5f) * bh / 7f))
    val tool = if (dark) Color(0xFFC8CDD3) else Color(0xFF3C434D)
    for (i in 0 until 5) {
        val tx = bx + (0.12f + 0.17f * i) * bw
        drawLine(tool, Offset(tx, by + bh * 0.15f), Offset(tx, by + bh * (0.55f + 0.08f * i)), 6f)
        drawCircle(tool, 9f, Offset(tx, by + bh * 0.15f), style = Stroke(4f))
    }
    drawRoundRect(Color(0xFFD32F2F), Offset(bx + bw * 0.1f, by + bh * 0.72f), Size(bw * 0.5f, bh * 0.16f), CornerRadius(4f))
    // Regal mit Kisten
    val sx = w * 0.62f; val sw = w * 0.33f
    val boxes = listOf(Color(0xFF1565C0), Color(0xFFFFC107), Color(0xFF2E7D32), Color(0xFFD84315), Color(0xFF37474F))
    for (r in 0 until 3) {
        val shelfY = floorY * (0.25f + 0.2f * r)
        for (b in 0 until 5) if (r != 2 || b < 3) {
            val c = boxes[(b + r * 2) % boxes.size]
            drawRoundRect(c, Offset(sx + b * sw / 5f + 4f, shelfY - floorY * 0.12f), Size(sw / 5f - 10f, floorY * 0.12f), CornerRadius(3f))
        }
        drawRect(if (dark) Color(0xFF6B737E) else Color(0xFF8C949E), Offset(sx - 6f, shelfY), Size(sw + 12f, 4f))
    }
    // Fliesenboden mit Fluchtlinien
    drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF3A4048) else Color(0xFFB7BEC6), if (dark) Color(0xFF2A2F36) else Color(0xFF969EA8)), floorY, size.height), Offset(0f, floorY), Size(w, size.height - floorY))
    val tile = w / 8f
    var tx = 0f
    while (tx < w + tile) { drawLine(Color(0x33000000), Offset(tx, floorY), Offset(tx + (tx - w / 2) * 0.25f, size.height), 1.5f); tx += tile }
    drawLine(Color(0x33000000), Offset(0f, floorY + (size.height - floorY) * 0.45f), Offset(w, floorY + (size.height - floorY) * 0.45f), 1.5f)
    drawLine(Color(0x44000000), Offset(0f, floorY), Offset(w, floorY), 1.5f)
}

/**
 * Fahrbahnstreifen mit Markierung je Kulisse (1.8): Landstraße 6 m Strich / 12 m Lücke, Stadt 3/6 m,
 * Baustelle gelb, Rennstrecke weiße Randlinie und rot-weiße Curbs. Werkstatt: kein Belag.
 */
fun DrawScope.drawRoadScene(m: Mapper, road: (Double) -> Double, k: Double, scene: Scene, size: Size) {
    if (scene == Scene.GARAGE) return
    val strip = m.len(0.22)
    val x0 = m.inv(Offset(0f, 0f)).x - 0.1
    val x1 = m.inv(Offset(size.width, 0f)).x + 0.1
    val n = 160
    fun surf(wx: Double) = road(wx) * k
    val top = Path(); val face = Path()
    for (j in 0..n) {
        val wx = x0 + (x1 - x0) * j / n
        val p = m.p(wx, surf(wx))
        if (j == 0) { top.moveTo(p.x, p.y - strip); face.moveTo(p.x, p.y) } else { top.lineTo(p.x, p.y - strip); face.lineTo(p.x, p.y) }
    }
    for (j in n downTo 0) { val wx = x0 + (x1 - x0) * j / n; val p = m.p(wx, surf(wx)); top.lineTo(p.x, p.y) }
    top.close()
    face.lineTo(size.width, size.height); face.lineTo(0f, size.height); face.close()
    val track = scene == Scene.TRACK
    drawPath(top, Brush.verticalGradient(if (track) listOf(Color(0xFF4A4C50), Color(0xFF58595D)) else listOf(Color(0xFF55585C), Color(0xFF66696D)), m.groundY - strip, m.groundY))
    drawPath(face, Brush.verticalGradient(listOf(Color(0xFF3B3D40), Color(0xFF2A2B2D), Color(0xFF3A3530)), m.groundY, size.height))
    // Gesteinskörnung
    val cell = 0.03
    var ci = floor(x0 / cell).toInt()
    while (ci * cell < x1) {
        for (row in 0 until 5) {
            val hs = sh(ci * 7 + row * 1013)
            val wx = (ci + sh(ci * 13 + row * 31)) * cell
            val base = m.p(wx, surf(wx))
            val dy = if (row < 3) -((0.06 + 0.88 * sh(ci * 17 + row * 57)) * strip).toFloat() else (4.0 + 34.0 * sh(ci * 19 + row)).toFloat()
            drawCircle(if (hs > 0.5) Color(0x30FFFFFF) else Color(0x38000000), (0.9 + 1.7 * hs).toFloat(), Offset(base.x, base.y + dy))
        }
        ci++
    }
    if (!track) {
        // Flickstellen alle 7 m (zufällig)
        var pi = floor(x0 / 7.0).toInt()
        while (pi * 7.0 < x1) {
            if (sh(pi * 29) > 0.5) {
                val a = pi * 7.0 + sh(pi * 31) * 2.0; val b = a + 0.6 + 1.2 * sh(pi * 37)
                val pa = m.p(a, surf(a)); val pb = m.p(b, surf(b))
                drawRect(Color(0x22000000), Offset(pa.x, pa.y - strip * 0.9f), Size(pb.x - pa.x, strip * 0.5f))
            }
            pi++
        }
    }
    if (track) {
        // weiße Randlinie hinten, rot-weiße Curbs vorn
        val edge = Path()
        for (j in 0..n) { val wx = x0 + (x1 - x0) * j / n; val p = m.p(wx, surf(wx)); if (j == 0) edge.moveTo(p.x, p.y - strip * 0.9f) else edge.lineTo(p.x, p.y - strip * 0.9f) }
        drawPath(edge, Color(0xEEF4F4F4), style = Stroke(strip * 0.08f))
        var d = floor(x0)
        while (d < x1) {
            val pa = m.p(d, surf(d)); val pb = m.p(d + 1, surf(d + 1))
            drawLine(if (floor(d).toInt() % 2 == 0) Color(0xFFD32F2F) else Color(0xFFF5F5F5), Offset(pa.x, pa.y - strip * 0.06f), Offset(pb.x, pb.y - strip * 0.06f), strip * 0.12f)
            d += 1.0
        }
    } else {
        val dash = if (scene == Scene.TOWN || scene == Scene.WORKS) 3.0 else 6.0
        val gap = if (scene == Scene.TOWN || scene == Scene.WORKS) 6.0 else 12.0
        val col = if (scene == Scene.WORKS) Color(0xEEFFC107) else Color(0xCCDADADA)
        val per = dash + gap
        var d = floor(x0 / per) * per
        while (d < x1) {
            val a = max(d, x0); val b = min(d + if (scene == Scene.WORKS) per else dash, x1)
            if (b > a) {
                val pa = m.p(a, surf(a)); val pb = m.p(b, surf(b))
                drawLine(col, Offset(pa.x, pa.y - strip * 0.55f), Offset(pb.x, pb.y - strip * 0.55f), strip * 0.11f)
            }
            d += per
        }
        var f = floor(x0 / 4.5) * 4.5
        while (f < x1) { val p = m.p(f, surf(f)); drawLine(Color(0x55000000), Offset(p.x + strip * 0.35f, p.y - strip), p, 1.5f); f += 4.5 }
    }
    val edge = Path()
    for (j in 0..n) { val wx = x0 + (x1 - x0) * j / n; val p = m.p(wx, surf(wx)); if (j == 0) edge.moveTo(p.x, p.y) else edge.lineTo(p.x, p.y) }
    drawPath(edge, Color(0xFF8A8D91), style = Stroke(width = 2.5f))
}

/**
 * Hintergrund der 3D-Ansicht: Himmel, Sonne oder Mond und eine Bergkette, die sich mit dem Blickwinkel dreht.
 * horizonY: Bildhöhe des Horizonts aus der Kamera.
 */
fun DrawScope.drawPanorama(scene: Scene, dark: Boolean, yawDeg: Double, horizonY: Float, size: Size) {
    val p = Pal(dark)
    val horizon = horizonY.coerceIn(size.height * 0.02f, size.height)
    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyMid, p.skyLow), 0f, horizon), size = Size(size.width, horizon + 2f))
    val shift = (yawDeg / 360.0)
    if (dark) {
        for (i in 0 until 50) {
            val u = ((sh(i * 3) - shift) % 1.0 + 1.0) % 1.0
            drawCircle(Color.White.copy(alpha = (0.35 + 0.6 * sh(i * 11)).toFloat()), (0.8 + 1.2 * sh(i * 13)).toFloat(), Offset((u * size.width * 2 - size.width * 0.5).toFloat(), (sh(i * 7 + 1) * horizon * 0.85).toFloat()))
        }
    }
    val bodyU = ((0.75 - shift) % 1.0 + 1.0) % 1.0
    val bc = Offset((bodyU * size.width * 2 - size.width * 0.5).toFloat(), horizon * 0.3f)
    if (dark) {
        drawCircle(Color(0xFFF2EEE0), horizon * 0.07f, bc)
        drawCircle(Color(0xFF14203A), horizon * 0.062f, Offset(bc.x + horizon * 0.03f, bc.y - horizon * 0.015f))
    } else {
        drawCircle(Brush.radialGradient(listOf(Color(0x88FFF6D8), Color.Transparent), bc, horizon * 0.4f), horizon * 0.4f, bc)
        drawCircle(Color(0xFFFFF8E8), horizon * 0.06f, bc)
    }
    if (scene == Scene.GARAGE) return
    val path = Path(); path.moveTo(0f, horizon)
    val steps = 64
    for (j in 0..steps) {
        val sx = size.width * j / steps
        val a = (sx / size.width - 0.5) * 1.2 + yawDeg * PI / 180
        val h = 0.55 + 0.25 * sin(a * 3.0) + 0.14 * sin(a * 7.0 + 1.3) + 0.06 * sin(a * 13.0)
        path.lineTo(sx, (horizon - h * size.height * (if (scene == Scene.TOWN || scene == Scene.WORKS || scene == Scene.TRACK) 0.06 else 0.1)).toFloat())
    }
    path.lineTo(size.width, horizon); path.close()
    drawPath(path, if (scene == Scene.COUNTRY || scene == Scene.RAIL) p.mountain else p.mountain.copy(alpha = 0.8f))
    // Boden bis zum Horizont (die Fahrbahn liegt darüber)
    val ground = when (scene) {
        Scene.TOWN, Scene.WORKS -> p.walk
        Scene.TRACK -> if (dark) Color(0xFF1F2A20) else Color(0xFF6E9A5A)
        else -> p.grass
    }
    drawRect(ground, Offset(0f, horizon), Size(size.width, size.height - horizon))
}
