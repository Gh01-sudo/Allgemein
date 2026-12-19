package de.k7labor.fahrwerk.ui.bike

import androidx.compose.ui.graphics.toArgb
import de.k7labor.fahrwerk.physics.DEG
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Kleine 3D-Grafik ohne OpenGL: Das Motorrad wird aus Dreiecken aufgebaut, beleuchtet (Umgebungslicht,
 * Sonne, Glanzlicht), von hinten nach vorn sortiert gezeichnet und wirft einen Schatten auf die Straße.
 * Welt: x nach vorn, y nach links, z nach oben (Meter). Die Lage kommt aus derselben Rechnung wie die
 * Seitenansicht (BikeFrame); dazu Schräglage und Lenkeinschlag aus dem räumlichen Kurvenmodell.
 */

/** Oberfläche: Grundfarbe (ARGB), Glanz 0–1, Glanzschärfe. */
class Mat(val argb: Int, val spec: Double = 0.15, val shine: Double = 18.0) {
    val r get() = ((argb shr 16) and 0xFF) / 255.0
    val g get() = ((argb shr 8) and 0xFF) / 255.0
    val b get() = (argb and 0xFF) / 255.0
    val a get() = ((argb ushr 24) and 0xFF) / 255.0
    fun withAlpha(alpha: Double) = Mat(((alpha.coerceIn(0.0, 1.0) * 255).toInt() shl 24) or (argb and 0xFFFFFF), spec, shine)
}

/** Dreiecksnetz in flachen Feldern (9 Koordinaten je Dreieck), damit pro Bild kaum Objekte entstehen. */
class Mesh(cap: Int = 4096) {
    var p = DoubleArray(cap * 9); private set
    var mat = arrayOfNulls<Mat>(cap); private set
    var part = IntArray(cap); private set
    /** 0 = Fahrbahn (kein Schatten, nicht wählbar), 1 = Motorrad, 2 = Markierung auf der Fahrbahn (wie 0, aber danach gezeichnet),
     *  3 = Kulisse am Straßenrand (wird mit dem Motorrad nach Tiefe sortiert, ohne Schatten, nicht wählbar). */
    var kind = IntArray(cap); private set
    /** Gruppe (≥ 0): alle Dreiecke einer Gruppe bekommen eine gemeinsame Tiefe, sonst sortieren große Flächen falsch. */
    var group = IntArray(cap); private set
    var curGroup = -1
    var groups = 0; private set
    /** Neue Gruppe für ein Kulissen-Objekt beginnen. */
    fun newGroup() { curGroup = groups++ }
    /** Eckennormalen für weiche Schattierung (9 Werte je Dreieck); gilt nur, wo [smooth] gesetzt ist. */
    var nrm = DoubleArray(cap * 9); private set
    var smooth = BooleanArray(cap); private set
    var n = 0; private set
    var curPart = -1
    var curKind = 1

    fun tri(ax: Double, ay: Double, az: Double, bx: Double, by: Double, bz: Double, cx: Double, cy: Double, cz: Double, m: Mat) {
        if (n == mat.size) grow()
        val o = n * 9
        p[o] = ax; p[o + 1] = ay; p[o + 2] = az
        p[o + 3] = bx; p[o + 4] = by; p[o + 5] = bz
        p[o + 6] = cx; p[o + 7] = cy; p[o + 8] = cz
        mat[n] = m; part[n] = curPart; kind[n] = curKind; smooth[n] = false; group[n] = curGroup
        n++
    }

    /** Dreieck mit Eckennormalen (weiche Schattierung). */
    fun triN(a: V3, b: V3, c: V3, na: V3, nb: V3, nc: V3, m: Mat) {
        tri(a, b, c, m)
        setNormals(n - 1, na, nb, nc)
    }

    fun setNormals(t: Int, na: V3, nb: V3, nc: V3) {
        val o = t * 9
        nrm[o] = na.x; nrm[o + 1] = na.y; nrm[o + 2] = na.z
        nrm[o + 3] = nb.x; nrm[o + 4] = nb.y; nrm[o + 5] = nb.z
        nrm[o + 6] = nc.x; nrm[o + 7] = nc.y; nrm[o + 8] = nc.z
        smooth[t] = true
    }

    fun quadN(a: V3, b: V3, c: V3, d: V3, na: V3, nb: V3, nc: V3, nd: V3, m: Mat) { triN(a, b, c, na, nb, nc, m); triN(a, c, d, na, nc, nd, m) }
    fun tri(a: V3, b: V3, c: V3, m: Mat) = tri(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z, m)
    fun quad(a: V3, b: V3, c: V3, d: V3, m: Mat) { tri(a, b, c, m); tri(a, c, d, m) }

    private fun grow() {
        p = p.copyOf(p.size * 2); mat = mat.copyOf(mat.size * 2); part = part.copyOf(part.size * 2); kind = kind.copyOf(kind.size * 2)
        nrm = nrm.copyOf(nrm.size * 2); smooth = smooth.copyOf(smooth.size * 2); group = group.copyOf(group.size * 2)
    }

    /** Wendet eine Abbildung auf die Dreiecke [from, until) an. */
    inline fun transform(from: Int, until: Int, f: (DoubleArray, Int) -> Unit) {
        for (t in from until until) for (k in 0 until 3) f(p, t * 9 + k * 3)
    }
}

data class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(f: Double) = V3(x * f, y * f, z * f)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val len get() = sqrt(x * x + y * y + z * z)
    fun norm(): V3 { val l = len; return if (l < 1e-12) V3(0.0, 0.0, 1.0) else V3(x / l, y / l, z / l) }
}

fun V2.at(y: Double) = V3(x, y, z)

/** Bausteine: Rohre, Kugeln, Ringe, aufgeblasene Seitenumrisse. */
object Shapes {
    /** Senkrechte Einheitsvektoren zu einer Richtung. */
    fun basis(d: V3): Pair<V3, V3> {
        val ref = if (abs(d.z) < 0.9) V3(0.0, 0.0, 1.0) else V3(1.0, 0.0, 0.0)
        val u = d.cross(ref).norm()
        return u to d.cross(u).norm()
    }

    fun tube(m: Mesh, a: V3, b: V3, r: Double, mat: Mat, seg: Int = 10, caps: Boolean = true, r2: Double = r) {
        val d = (b - a)
        if (d.len < 1e-6) return
        val (u, v) = basis(d.norm())
        val ra = ArrayList<V3>(seg); val rb = ArrayList<V3>(seg); val nn = ArrayList<V3>(seg)
        for (i in 0 until seg) {
            val t = 2 * PI * i / seg
            val off = u * cos(t) + v * sin(t)
            ra += a + off * r; rb += b + off * r2; nn += off
        }
        for (i in 0 until seg) {
            val j = (i + 1) % seg
            m.quadN(ra[i], ra[j], rb[j], rb[i], nn[i], nn[j], nn[j], nn[i], mat)
            if (caps) { m.tri(a, ra[j], ra[i], mat); m.tri(b, rb[i], rb[j], mat) }
        }
    }

    /** Rohr entlang einer Punktfolge (Gelenke mit Kugeln geschlossen). */
    fun path(m: Mesh, pts: List<V3>, r: Double, mat: Mat, seg: Int = 8) {
        for (i in 0 until pts.size - 1) tube(m, pts[i], pts[i + 1], r, mat, seg, caps = i == 0 || i == pts.size - 2)
        for (i in 1 until pts.size - 1) sphere(m, pts[i], r, mat, 8, 5)
    }

    fun sphere(m: Mesh, c: V3, r: Double, mat: Mat, nu: Int = 14, nv: Int = 9, sx: Double = 1.0, sy: Double = 1.0, sz: Double = 1.0) {
        fun pt(i: Int, j: Int): V3 {
            val th = 2 * PI * i / nu; val ph = PI * j / nv - PI / 2
            return V3(c.x + r * sx * cos(ph) * cos(th), c.y + r * sy * cos(ph) * sin(th), c.z + r * sz * sin(ph))
        }
        // Normale eines Ellipsoids: Gradient von (x/sx)² + (y/sy)² + (z/sz)²
        fun nm(q: V3) = V3((q.x - c.x) / (sx * sx), (q.y - c.y) / (sy * sy), (q.z - c.z) / (sz * sz)).norm()
        for (i in 0 until nu) for (j in 0 until nv) {
            val a = pt(i, j); val b = pt(i + 1, j); val cc = pt(i + 1, j + 1); val d = pt(i, j + 1)
            if (j == 0) m.triN(a, cc, d, nm(a), nm(cc), nm(d), mat)
            else if (j == nv - 1) m.triN(a, b, cc, nm(a), nm(b), nm(cc), mat)
            else m.quadN(a, b, cc, d, nm(a), nm(b), nm(cc), nm(d), mat)
        }
    }

    /** Ring (Reifen, Felgenbett) um eine Achse in y-Richtung: großer Radius rr, Rohrradius rt, Breite bw (≥ 1 = rund). */
    fun torus(m: Mesh, c: V3, rr: Double, rt: Double, mat: Mat, nu: Int = 32, nv: Int = 10, flatY: Double = 1.0) {
        fun pt(i: Int, j: Int): V3 {
            val a = 2 * PI * i / nu; val b = 2 * PI * j / nv
            val rad = rr + rt * cos(b)
            return V3(c.x + rad * cos(a), c.y + rt * flatY * sin(b), c.z + rad * sin(a))
        }
        fun nm(i: Int, j: Int): V3 {
            val a = 2 * PI * i / nu; val b = 2 * PI * j / nv
            return V3(cos(b) * cos(a), sin(b) / flatY, cos(b) * sin(a)).norm()
        }
        for (i in 0 until nu) for (j in 0 until nv) m.quadN(pt(i, j), pt(i, j + 1), pt(i + 1, j + 1), pt(i + 1, j), nm(i, j), nm(i, j + 1), nm(i + 1, j + 1), nm(i + 1, j), mat)
    }

    /** Scheibe um eine Achse in y-Richtung (Bremsscheibe, Nabe). */
    fun disc(m: Mesh, c: V3, r: Double, half: Double, mat: Mat, seg: Int = 24) =
        tube(m, c + V3(0.0, -half, 0.0), c + V3(0.0, half, 0.0), r, mat, seg)

    /**
     * Seitenumriss (Bezugslage → Welt über [map]) zu einem gerundeten Körper aufgeblasen (Umriss wird gegen den Uhrzeigersinn geordnet):
     * äußerer Rand bei ±w·0,62, Deckflächen bei ±w auf den um 12 % eingezogenen Umriss. [yc] verschiebt seitlich.
     */
    fun puff(m: Mesh, outline: List<V2>, map: (V2) -> V2, w: (Double) -> Double, mat: Mat, yc: Double = 0.0, sides: Int = 0) {
        val start = m.n
        puffRaw(m, outline, map, w, mat, yc, sides)
        autoSmooth(m, start, m.n, 70.0)
    }

    /**
     * Weiche Eckennormalen für [from, until): Ecken an derselben Stelle mitteln die Flächennormalen,
     * solange die Flächen weniger als [creaseDeg] gegeneinander geknickt sind (schärfere Kanten bleiben hart).
     */
    fun autoSmooth(m: Mesh, from: Int, until: Int, creaseDeg: Double) {
        val cnt = until - from
        if (cnt <= 0) return
        val fn = DoubleArray(cnt * 3)
        val p = m.p
        for (t in 0 until cnt) {
            val o = (from + t) * 9
            val ux = p[o + 3] - p[o]; val uy = p[o + 4] - p[o + 1]; val uz = p[o + 5] - p[o + 2]
            val vx = p[o + 6] - p[o]; val vy = p[o + 7] - p[o + 1]; val vz = p[o + 8] - p[o + 2]
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-14)
            fn[t * 3] = nx / l; fn[t * 3 + 1] = ny / l; fn[t * 3 + 2] = nz / l
        }
        // Ecken nach Lage gruppieren (auf 1 mm gerundet, je Achse 21 Bit: ±1 km, eindeutig ohne Hash-Kollisionen)
        val groups = HashMap<Long, MutableList<Int>>()
        val off = 1L shl 20; val mask = (1L shl 21) - 1
        fun key(o: Int): Long {
            val qx = (Math.round(p[o] * 1e3) + off) and mask; val qy = (Math.round(p[o + 1] * 1e3) + off) and mask; val qz = (Math.round(p[o + 2] * 1e3) + off) and mask
            return (qx shl 42) or (qy shl 21) or qz
        }
        for (t in 0 until cnt) for (k in 0 until 3) groups.getOrPut(key((from + t) * 9 + k * 3)) { ArrayList(6) } += t
        val cosC = cos(creaseDeg * PI / 180)
        for (t in 0 until cnt) {
            val o = (from + t) * 9
            for (k in 0 until 3) {
                var sx = 0.0; var sy = 0.0; var sz = 0.0
                for (u in groups[key(o + k * 3)]!!) {
                    val d = fn[t * 3] * fn[u * 3] + fn[t * 3 + 1] * fn[u * 3 + 1] + fn[t * 3 + 2] * fn[u * 3 + 2]
                    if (d >= cosC) { sx += fn[u * 3]; sy += fn[u * 3 + 1]; sz += fn[u * 3 + 2] }
                }
                val l = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-14)
                m.nrm[o + k * 3] = sx / l; m.nrm[o + k * 3 + 1] = sy / l; m.nrm[o + k * 3 + 2] = sz / l
            }
            m.smooth[from + t] = true
        }
    }

    private fun puffRaw(m: Mesh, outline: List<V2>, map: (V2) -> V2, w: (Double) -> Double, mat: Mat, yc: Double, sides: Int) {
        val n = outline.size
        if (n < 3) return
        // gegen den Uhrzeigersinn ordnen (für einheitliche Außennormalen)
        var area = 0.0
        for (i in 0 until n) { val a = outline[i]; val b = outline[(i + 1) % n]; area += a.x * b.z - b.x * a.z }
        val pts = if (area > 0) outline else outline.reversed()
        val cx = pts.sumOf { it.x } / n; val cz = pts.sumOf { it.z } / n
        val inner = pts.map { V2(cx + (it.x - cx) * 0.88, cz + (it.z - cz) * 0.88) }
        val tris = earClip(inner)
        for (s in intArrayOf(1, -1)) {
            if (sides != 0 && s != sides) continue
            val ys = { p: V2 -> yc + s * w(p.x) }
            for (i in 0 until n) {
                val j = (i + 1) % n
                val a0 = map(pts[i]).at(yc + s * w(pts[i].x) * 0.62); val b0 = map(pts[j]).at(yc + s * w(pts[j].x) * 0.62)
                val a1 = map(inner[i]).at(ys(inner[i])); val b1 = map(inner[j]).at(ys(inner[j]))
                if (s > 0) m.quad(a0, a1, b1, b0, mat) else m.quad(a0, b0, b1, a1, mat)
            }
            for (t in tris) {
                val a = map(inner[t[0]]).at(ys(inner[t[0]])); val b = map(inner[t[1]]).at(ys(inner[t[1]])); val c = map(inner[t[2]]).at(ys(inner[t[2]]))
                if (s > 0) m.tri(a, c, b, mat) else m.tri(a, b, c, mat)
            }
        }
        if (sides == 0) for (i in 0 until n) {
            // Band in der Mitte schließt den Körper zwischen beiden Seiten
            val j = (i + 1) % n
            val a = map(pts[i]); val b = map(pts[j])
            m.quad(a.at(yc + w(pts[i].x) * 0.62), b.at(yc + w(pts[j].x) * 0.62), b.at(yc - w(pts[j].x) * 0.62), a.at(yc - w(pts[i].x) * 0.62), mat)
        }
    }

    /** Ohrenschneiden für einfache Polygone (Reihenfolge egal). */
    fun earClip(poly: List<V2>): List<IntArray> {
        val n = poly.size
        val idx = (0 until n).toMutableList()
        var area = 0.0
        for (i in 0 until n) { val a = poly[i]; val b = poly[(i + 1) % n]; area += a.x * b.z - b.x * a.z }
        val ccw = area > 0
        fun cross(o: V2, a: V2, b: V2) = (a.x - o.x) * (b.z - o.z) - (a.z - o.z) * (b.x - o.x)
        fun inTri(p: V2, a: V2, b: V2, c: V2): Boolean {
            val d1 = cross(a, b, p); val d2 = cross(b, c, p); val d3 = cross(c, a, p)
            return if (ccw) d1 >= 0 && d2 >= 0 && d3 >= 0 else d1 <= 0 && d2 <= 0 && d3 <= 0
        }
        val out = ArrayList<IntArray>()
        var guard = 0
        while (idx.size > 3 && guard++ < n * n) {
            var cut = false
            for (k in idx.indices) {
                val i0 = idx[(k + idx.size - 1) % idx.size]; val i1 = idx[k]; val i2 = idx[(k + 1) % idx.size]
                val c = cross(poly[i0], poly[i1], poly[i2])
                if (if (ccw) c <= 0 else c >= 0) continue
                if (idx.any { it != i0 && it != i1 && it != i2 && inTri(poly[it], poly[i0], poly[i1], poly[i2]) }) continue
                out += intArrayOf(i0, i1, i2); idx.removeAt(k); cut = true; break
            }
            if (!cut) break
        }
        // Rest als Fächer (entartete Umrisse)
        for (k in 1 until idx.size - 1) out += intArrayOf(idx[0], idx[k], idx[k + 1])
        return out
    }
}

/** Kamera auf einer Kugel um den Schwerpunkt: Drehung um die Hochachse, Höhenwinkel, Abstand. */
data class Orbit(val yawDeg: Double = 215.0, val elevDeg: Double = 16.0, val dist: Double = 3.6) {
    fun clamped() = copy(elevDeg = elevDeg.coerceIn(-2.0, 80.0), dist = dist.coerceIn(1.6, 9.0), yawDeg = ((yawDeg % 360) + 360) % 360)
}

class Camera(target: V3, o: Orbit, val width: Float, val height: Float) {
    val eye: V3
    private val fx: V3; private val rt: V3; private val up: V3
    val focal = 0.95 * max(width.toDouble(), height * 1.25)
    val cx = width / 2.0; val cy = height * 0.52

    init {
        val y = o.yawDeg * DEG; val e = o.elevDeg * DEG
        eye = target + V3(cos(e) * cos(y), cos(e) * sin(y), sin(e)) * o.dist
        fx = (target - eye).norm()
        rt = fx.cross(V3(0.0, 0.0, 1.0)).norm()
        up = rt.cross(fx)
    }

    /** Tiefe (Abstand entlang der Blickrichtung). */
    fun depth(x: Double, y: Double, z: Double) = (x - eye.x) * fx.x + (y - eye.y) * fx.y + (z - eye.z) * fx.z
    fun sx(x: Double, y: Double, z: Double, d: Double) = (cx + focal * ((x - eye.x) * rt.x + (y - eye.y) * rt.y + (z - eye.z) * rt.z) / d).toFloat()
    fun sy(x: Double, y: Double, z: Double, d: Double) = (cy - focal * ((x - eye.x) * up.x + (y - eye.y) * up.y + (z - eye.z) * up.z) / d).toFloat()

    /** Bildhöhe des Horizonts (Fluchtpunkt der waagrechten Blickrichtung). */
    fun horizonY(): Float {
        val h = sqrt(fx.x * fx.x + fx.y * fx.y).coerceAtLeast(1e-6)
        val dx = fx.x / h; val dy = fx.y / h
        val du = dx * up.x + dy * up.y; val df = dx * fx.x + dy * fx.y
        return (cy - focal * du / df.coerceAtLeast(1e-6)).toFloat()
    }
}

/** Ergebnis für die Zeichenfläche: sortierte Dreiecke als Bildschirmkoordinaten plus Farben. */
class Frame3D(
    val verts: FloatArray, val colors: IntArray, val count: Int,
    val shadowVerts: FloatArray, val shadowCount: Int,
    val partOf: IntArray,
    /** Die ersten [roadCount] Dreiecke sind Fahrbahn (vor dem Schatten zu zeichnen). */
    val roadCount: Int
) {
    /**
     * Oberstes Bauteil unter einem Bildpunkt (oder null). Durchscheinende Flächen (Technik-Ansicht: Verkleidung,
     * Fahrer) zählen nur, wenn darunter kein festes Teil liegt; sonst ließe sich die sichtbare Gabel nicht antippen.
     */
    fun hit(x: Float, y: Float): BikePart? {
        var seeThrough: BikePart? = null
        for (t in count - 1 downTo 0) {
            if (partOf[t] < 0) continue
            val o = t * 6
            if (!inside(x, y, verts[o], verts[o + 1], verts[o + 2], verts[o + 3], verts[o + 4], verts[o + 5])) continue
            val part = BikePart.entries[partOf[t]]
            if ((colors[t * 3] ushr 24) >= 128) return part
            if (seeThrough == null) seeThrough = part
        }
        return seeThrough
    }

    private fun inside(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Boolean {
        val d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by)
        val d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy)
        val d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay)
        val neg = d1 < 0 || d2 < 0 || d3 < 0
        val pos = d1 > 0 || d2 > 0 || d3 > 0
        return !(neg && pos)
    }
}

/** Baut das Motorrad für einen Zustand und rechnet Licht, Schatten und Bildschirmlage. */
object Bike3D {
    /** Richtung zur Sonne (von vorn links oben). */
    val SUN = V3(0.55, 0.45, 1.0).norm()
    const val CROWN_H = 0.07   // Drehachse der Schräglage: Mitte der Reifenkrone über dem Boden

    class Options(
        val technical: Boolean, val selected: BikePart?, val riderKg: Double, val passengerKg: Double,
        val roadAsphalt: Int, val roadLine: Int, val highlight: Int, val accent: Int
    )

    /**
     * @param curvature Bahnkrümmung 1/m (+ = Linkskurve) aus Giergeschwindigkeit / Tempo: Die Fahrbahn biegt sich
     * als Kreisbogen um das Motorrad, das selbst tangential zur Bahn steht.
     */
    fun build(f: BikeFrame, leanDeg: Double, steerDeg: Double, road: (Double) -> Double, o: Options, curvature: Double = 0.0, scene: Scene = Scene.COUNTRY, night: Boolean = false): Mesh {
        val m = Mesh()
        val veh = f.veh
        val c = BikeColors(accent = androidx.compose.ui.graphics.Color(o.accent), front = androidx.compose.ui.graphics.Color.Blue, rear = androidx.compose.ui.graphics.Color.Red, highlight = androidx.compose.ui.graphics.Color.Yellow, text = androidx.compose.ui.graphics.Color.Black)
        fun mat(col: androidx.compose.ui.graphics.Color, spec: Double = 0.15, shine: Double = 18.0) = Mat(col.toArgb(), spec, shine)
        val shell = if (o.technical) 0.22 else 1.0
        val paint = mat(c.paint, 0.55, 40.0).withAlpha(shell)
        val panel = mat(c.panel, 0.5, 40.0).withAlpha(shell)
        val dark = mat(c.dark, 0.2, 12.0)
        val metal = mat(c.metal, 0.7, 50.0)
        val metalDark = mat(c.metalDark, 0.4, 25.0)
        val alu = mat(c.alu, 0.6, 30.0)
        val gold = mat(c.gold, 0.8, 45.0)
        val tyre = mat(c.tyre, 0.05, 6.0)
        val rim = mat(c.rim, 0.5, 30.0)
        val disc = mat(c.disc, 0.25, 30.0)
        val leather = mat(c.leather, 0.25, 14.0).withAlpha(if (o.technical) 0.25 else 1.0)
        val helmet = mat(c.paint, 0.8, 60.0).withAlpha(if (o.technical) 0.25 else 1.0)
        val visor = mat(androidx.compose.ui.graphics.Color(0xFF15181D), 0.9, 80.0).withAlpha(if (o.technical) 0.25 else 1.0)
        val glass = Mat(0x883A4A5A.toInt(), 0.9, 80.0)
        val seatM = mat(c.seat, 0.1, 8.0).withAlpha(shell)
        val muffler = mat(c.muffler, 0.8, 60.0).withAlpha(if (o.technical) 0.5 else 1.0)
        val exhaust = mat(c.exhaust, 0.6, 30.0)
        val spring = Mat(0xFFE0A020.toInt(), 0.6, 30.0)
        val lamp = mat(c.lamp, 0.9, 60.0)
        val tail = mat(c.tail, 0.6, 40.0)
        val accent = Mat(o.accent, 0.5, 40.0).withAlpha(shell)
        fun B(x: Double, z: Double) = f.body(x, z)
        val bmap: (V2) -> V2 = { f.body(it) }
        val rotF = -f.st.x / veh.rf
        val rotR = -f.st.x / veh.rr

        // ---- Fahrbahn: Streifen mit Höhenprofil, Rechtsverkehr (y nach links): Randlinie rechts, Mittellinie links gestrichelt (wandert mit der Fahrt) ----
        m.curKind = 0; m.curPart = -1
        run {
            val x0 = f.pivot.x - 10.0; val x1 = f.pivot.x + 30.0   // weit genug voraus, damit man die Kurve kommen sieht
            val asphalt = Mat(o.roadAsphalt, 0.05, 6.0)
            val line = Mat(o.roadLine, 0.1, 8.0)
            val shoulder = Mat(when (scene) {
                Scene.TOWN, Scene.WORKS -> if (night) 0xFF3A3F46.toInt() else 0xFFB4B8BD.toInt()
                Scene.TRACK -> if (night) 0xFF2E3A2C.toInt() else 0xFF6E9A5A.toInt()
                else -> if (night) 0xFF24361F.toInt() else 0xFF7A9C62.toInt()
            }, 0.02, 4.0)
            val step = 0.25
            val xs = Math.floor(x0 / step) * step
            fun strip(x: Double, za: Double, zb: Double, ya: Double, yb: Double, mat: Mat) =
                m.quad(V3(x, ya, za), V3(x + step, ya, zb), V3(x + step, yb, zb), V3(x, yb, za), mat)
            var x = xs
            while (x < x1) {
                val za = road(x); val zb = road(x + step)
                strip(x, za, zb, -2.6, 2.0, asphalt)
                strip(x, za, zb, 2.0, 5.0, shoulder)
                strip(x, za, zb, -5.0, -2.6, shoulder)
                x += step
            }
            // Markierungen als eigene Ebene nach der Fläche: in der Tiefensortierung lägen sie sonst unter dem großen Asphalt-Dreieck
            m.curKind = 2
            x = xs
            while (x < x1) {
                val za = road(x) + 0.002; val zb = road(x + step) + 0.002
                // Randlinie durchgehend, Leitlinie 3 m Strich / 3 m Lücke (verkleinert: 1 m / 1 m)
                strip(x, za, zb, -2.55, -2.45, line)
                if (scene == Scene.TRACK) {
                    // rot-weiße Curbs an beiden Rändern
                    val kerb = if (Math.floorMod(Math.floor(x).toLong(), 2L) == 0L) Mat(0xFFD32F2F.toInt(), 0.1, 8.0) else line
                    strip(x, za, zb, -3.1, -2.6, kerb); strip(x, za, zb, 2.0, 2.5, kerb)
                } else if (scene == Scene.WORKS) strip(x, za, zb, 1.85, 1.95, Mat(0xFFFFC107.toInt(), 0.1, 8.0))
                else if (Math.floorMod(Math.floor(x).toLong(), 2L) == 0L) strip(x, za, zb, 1.85, 1.95, line)
                x += step
            }
            roadside(m, scene, night, x0, x1, road)
        }
        bendRoad(m, 0, m.n, (f.frontAxle.x + f.rearAxle.x) / 2, curvature)
        m.curKind = 1
        val bikeStart = m.n

        // ---- Vorderbau (dreht mit dem Lenker) ----
        val frontStart = m.n
        val up = V3(f.forkUp.x, 0.0, f.forkUp.z)
        val fa = f.frontAxle.at(0.0)
        m.curPart = BikePart.FRONT_WHEEL.ordinal
        wheel(m, fa, veh.rf, 0.060, 0.0, rotF, tyre, rim, metal)
        for (s in intArrayOf(1, -1)) Shapes.disc(m, fa + V3(0.0, s * 0.085, 0.0), 0.155, 0.0028, disc, 26)
        // Kotflügel
        run {
            val base = Math.atan2(f.forkUp.z, f.forkUp.x)
            val pts = (0..10).map { j -> val a = base - 0.95 + 1.6 * j / 10; V3(fa.x + (veh.rf + 0.02) * cos(a), 0.0, fa.z + (veh.rf + 0.02) * sin(a)) }
            for (s in intArrayOf(1, -1)) Shapes.path(m, pts.map { it + V3(0.0, s * 0.045, 0.0) }, 0.012, paint, 6)
            for (i in 0 until pts.size - 1) {
                val a = pts[i] + V3(0.0, 0.05, 0.0); val b = pts[i + 1] + V3(0.0, 0.05, 0.0)
                val cc = pts[i + 1] + V3(0.0, -0.05, 0.0); val dd = pts[i] + V3(0.0, -0.05, 0.0)
                m.quad(a, b, cc, dd, paint); m.quad(a, dd, cc, b, paint)   // dünne Schale: beide Seiten
            }
        }
        m.curPart = BikePart.FORK.ordinal
        val outerLen = 0.42
        val cap = f.forkCap.at(0.0)
        val outerBot = cap - up * (0.035 + outerLen)
        for (s in intArrayOf(1, -1)) {
            val y = V3(0.0, s * 0.105, 0.0)
            Shapes.tube(m, fa + y - up * 0.03, fa + y + up * 0.09, 0.03, dark, 10)                 // Achsfuß
            Shapes.tube(m, fa + y + up * 0.03, outerBot + y + up * 0.02, 0.0215, gold, 12)          // Standrohr (gleitet)
            Shapes.tube(m, outerBot + y, cap + y - up * 0.035, 0.029, if (o.technical) Mat(0x33FFFFFF, 0.9, 60.0) else Mat(0xFF2E3238.toInt(), 0.6, 40.0), 12)
            Shapes.tube(m, cap + y - up * 0.035, cap + y, 0.023, gold, 10)                          // Deckel
            // radialer Bremssattel hinter dem Holm
            val aUp = Math.atan2(f.forkUp.z, f.forkUp.x) + 0.47
            val cp = fa + V3(0.135 * cos(aUp), s * 0.085, 0.135 * sin(aUp))
            Shapes.tube(m, cp - up * 0.05, cp + up * 0.05, 0.022, gold, 8)
            if (o.technical) {
                val rodTop = fa + up * 0.33
                Shapes.tube(m, fa + y + up * 0.09, rodTop + y, 0.006, metal, 6)
                Shapes.tube(m, rodTop + y + up * 0.012, cap + y - up * 0.035, 0.017, Mat(0xFF1565C0.toInt(), 0.5, 30.0), 8)
            }
        }
        // Gabelbrücken, Lenkkopf, Lenkerstummel
        val clamp = f.clamp.at(0.0); val head = f.steeringHead.at(0.0)
        val lower = clamp - up * 0.16
        m.curPart = BikePart.CHASSIS.ordinal
        Shapes.tube(m, clamp + V3(0.0, 0.13, 0.0), clamp + V3(0.0, -0.13, 0.0), 0.018, alu, 8)
        Shapes.tube(m, lower + V3(0.0, 0.13, 0.0), lower + V3(0.0, -0.13, 0.0), 0.024, alu, 8)
        val gripIn = f.clamp - f.forkUp * 0.03
        val grips = ArrayList<V3>()
        for (s in intArrayOf(1, -1)) {
            val a = gripIn.at(s * 0.105)
            val g = (gripIn + f.dir(-0.10, -0.035)).at(s * 0.33)
            Shapes.tube(m, a, g, 0.012, dark, 8)
            Shapes.tube(m, g - (g - a).norm() * 0.11, g, 0.017, Mat(0xFF101010.toInt(), 0.1, 8.0), 8)
            grips += g
        }
        val frontEnd = m.n
        // Lenkeinschlag: Drehung um die Lenkachse (durch den Lenkkopf, parallel zur Gabel), + = nach links
        val d = steerDeg * DEG
        rotateAbout(m, frontStart, frontEnd, head, up.norm(), d)
        val gripsRot = grips.map { rot(it, head, up.norm(), d) }

        // ---- Hinterrad, Schwinge, Federbein ----
        val ra = f.rearAxle.at(0.0); val pv = f.pivot.at(0.0)
        m.curPart = BikePart.REAR_WHEEL.ordinal
        wheel(m, ra, veh.rr, 0.095, 0.0, rotR, tyre, rim, metal)
        Shapes.disc(m, ra + V3(0.0, -0.075, 0.0), 0.11, 0.0025, disc, 22)                         // Bremsscheibe rechts
        Shapes.disc(m, ra + V3(0.0, 0.085, 0.0), veh.rSprR, 0.004, metalDark, 24)                 // Kettenrad links
        m.curPart = BikePart.SWINGARM.ordinal
        for (s in intArrayOf(1, -1)) {
            val y = V3(0.0, s * 0.125, 0.0)
            val mid = pv + (ra - pv) * 0.45 + V3(0.0, 0.0, 0.03)
            Shapes.path(m, listOf(pv + y * 0.9, mid + y, ra + y + (ra - pv).norm() * 0.03), 0.034, alu, 8)
        }
        Shapes.tube(m, pv + (ra - pv) * 0.2 + V3(0.0, 0.12, 0.0), pv + (ra - pv) * 0.2 + V3(0.0, -0.12, 0.0), 0.025, alu, 8)
        Shapes.tube(m, ra + V3(0.0, 0.14, 0.0), ra + V3(0.0, -0.14, 0.0), 0.012, metal, 8)              // Achse
        // Kette (oben und unten, linke Seite)
        run {
            val (t1, t2) = BikeFrame.chainUpper(f.countershaft, veh.rSprF, f.rearAxle, veh.rSprR)
            val lo = BikeFrame.chainUpper(f.countershaft, -veh.rSprF, f.rearAxle, -veh.rSprR)
            Shapes.tube(m, t1.at(0.085), t2.at(0.085), 0.006, metalDark, 5)
            Shapes.tube(m, lo.first.at(0.085), lo.second.at(0.085), 0.006, metalDark, 5)
        }
        m.curPart = BikePart.SHOCK.ordinal
        run {
            val st0 = f.shockTop.at(0.0); val sb = f.shockBottom.at(0.0)
            val dd = (sb - st0).norm()
            Shapes.tube(m, st0, st0 + dd * 0.17, 0.024, dark, 10)                                    // Dämpferkörper
            Shapes.tube(m, st0 + dd * 0.17, sb, 0.008, metal, 6)                                     // Kolbenstange
            Shapes.tube(m, st0 + dd * 0.05, sb - dd * 0.035, 0.031, spring, 12, caps = false)       // Feder
            Shapes.tube(m, st0 + dd * 0.045, st0 + dd * 0.06, 0.038, gold, 12)                       // Vorspannmutter
            val res0 = st0 + dd * 0.02 + V3(f.dir(0.055, 0.0).x, -0.05, f.dir(0.055, 0.0).z)
            Shapes.tube(m, res0, res0 + dd * 0.13, 0.018, metalDark, 8)                              // Ausgleichsbehälter
            Shapes.tube(m, sb, f.linkPoint.at(0.0), 0.011, metalDark, 6)
        }

        // ---- Rahmen, Motor, Auspuff ----
        m.curPart = BikePart.CHASSIS.ordinal
        val spar = listOf(B(1.12, 0.86), B(0.86, 0.79), B(0.66, 0.62), B(0.60, 0.44))
        for (s in intArrayOf(1, -1)) {
            val pts = spar.mapIndexed { i, p -> p.at(s * (0.06 + 0.10 * min(1.0, i / 1.5))) }
            Shapes.path(m, pts, 0.034, alu, 8)
        }
        Shapes.tube(m, pv + V3(0.0, 0.17, 0.0), pv + V3(0.0, -0.17, 0.0), 0.016, metalDark, 8)        // Schwingenachse
        Shapes.tube(m, head + up * 0.02, head - up * 0.16, 0.03, metalDark, 10)                        // Lenkkopf
        Shapes.puff(m, listOf(V2(0.98, 0.66), V2(0.78, 0.72), V2(0.60, 0.60), V2(0.56, 0.36), V2(0.70, 0.27), V2(0.98, 0.30), V2(1.08, 0.45)), bmap, { 0.15 }, Mat(0xFF3A3E45.toInt(), 0.4, 25.0))
        Shapes.disc(m, B(0.70, 0.40).at(0.16), 0.07, 0.01, metal, 18)                                 // Lichtmaschinendeckel
        for (s in intArrayOf(1, -1)) { val peg = B(0.42, 0.43); Shapes.tube(m, peg.at(s * 0.16), peg.at(s * 0.26), 0.012, metalDark, 6) }
        run {
            val hdr = listOf(B(1.18, 0.62), B(1.17, 0.40), B(1.07, 0.25), B(0.72, 0.22), B(0.53, 0.28), B(0.44, 0.45), B(0.34, 0.60))
            Shapes.path(m, hdr.map { it.at(0.0) }, 0.026, exhaust, 8)
            for (s in intArrayOf(1, -1)) Shapes.puff(m, listOf(V2(0.34, 0.63), V2(0.31, 0.70), V2(0.04, 0.765), V2(-0.03, 0.725), V2(-0.01, 0.66), V2(0.29, 0.585)), bmap, { 0.055 }, muffler, yc = s * 0.15)
        }

        // ---- Verkleidung, Tank, Sitz, Heck ----
        Shapes.puff(m, listOf(V2(1.51, 0.79), V2(1.48, 0.92), V2(1.37, 1.00), V2(1.22, 0.985), V2(1.08, 0.925), V2(0.98, 0.84), V2(0.90, 0.70), V2(0.86, 0.52), V2(0.89, 0.36), V2(1.00, 0.29), V2(1.16, 0.33), V2(1.28, 0.52), V2(1.42, 0.68)),
            bmap, { x -> 0.11 + 0.11 * ((1.5 - x) / 0.5).coerceIn(0.0, 1.0) }, paint)
        Shapes.puff(m, listOf(V2(1.20, 0.42), V2(1.03, 0.33), V2(0.93, 0.39), V2(0.91, 0.56), V2(1.00, 0.66), V2(1.14, 0.60)), bmap, { 0.225 }, panel)
        Shapes.puff(m, listOf(V2(1.11, 0.93), V2(0.97, 1.005), V2(0.78, 0.99), V2(0.63, 0.89), V2(0.66, 0.82), V2(0.86, 0.80), V2(1.06, 0.81)), bmap, { x -> 0.10 + 0.08 * ((x - 0.63) / 0.35).coerceIn(0.0, 1.0) }, paint)
        Shapes.puff(m, listOf(V2(0.94, 0.28), V2(0.62, 0.255), V2(0.56, 0.31), V2(0.86, 0.40)), bmap, { 0.15 }, paint)
        Shapes.puff(m, listOf(V2(0.62, 0.80), V2(0.40, 0.80), V2(0.12, 0.88), V2(-0.13, 0.955), V2(-0.115, 0.895), V2(0.10, 0.80), V2(0.32, 0.72), V2(0.52, 0.70)), bmap, { x -> 0.05 + 0.08 * ((x + 0.13) / 0.75).coerceIn(0.0, 1.0) }, paint)
        Shapes.puff(m, listOf(V2(0.63, 0.885), V2(0.44, 0.835), V2(0.30, 0.845), V2(0.30, 0.805), V2(0.48, 0.80), V2(0.63, 0.83)), bmap, { 0.12 }, seatM)
        Shapes.puff(m, listOf(V2(1.47, 0.74), V2(1.30, 0.665), V2(1.12, 0.70), V2(1.12, 0.72), V2(1.30, 0.685), V2(1.47, 0.76)), bmap, { x -> 0.115 + 0.11 * ((1.5 - x) / 0.5).coerceIn(0.0, 1.0) + 0.006 }, accent)
        Shapes.puff(m, listOf(V2(1.40, 0.845), V2(1.475, 0.80), V2(1.47, 0.865), V2(1.415, 0.885)), bmap, { 0.10 }, lamp)
        Shapes.puff(m, listOf(V2(1.37, 1.00), V2(1.215, 1.135), V2(1.13, 1.10), V2(1.25, 0.985)), bmap, { 0.13 }, glass)
        Shapes.puff(m, listOf(V2(-0.125, 0.945), V2(-0.112, 0.905), V2(-0.10, 0.905), V2(-0.11, 0.945)), bmap, { 0.06 }, tail)
        for (s in intArrayOf(1, -1)) Shapes.sphere(m, B(1.25, 1.07).at(s * 0.26), 0.035, paint, 8, 5, 1.2, 0.6, 0.5)  // Spiegel

        // ---- Fahrer und Sozius ----
        m.curPart = BikePart.RIDER.ordinal
        if (o.riderKg > 0) rider(m, f, gripsRot, leather, helmet, visor, false)
        if (o.passengerKg > 0) rider(m, f, emptyList(), leather, helmet, visor, true)

        // ---- Schräglage: alles Motorrad um die Linie der Reifenkronen kippen (+ = nach rechts) ----
        val zg = road((f.frontAxle.x + f.rearAxle.x) / 2) + CROWN_H
        rotateAbout(m, bikeStart, m.n, V3(0.0, 0.0, zg), V3(1.0, 0.0, 0.0), leanDeg * DEG)
        return m
    }

    private fun wheel(m: Mesh, c: V3, r: Double, half: Double, y0: Double, rot: Double, tyre: Mat, rim: Mat, metal: Mat) {
        val rimR = 0.2159
        val rt = (r - rimR) * 0.55
        Shapes.torus(m, c, r - rt, rt, tyre, 36, 10, flatY = half / rt)
        Shapes.torus(m, c, rimR - 0.008, 0.012, rim, 32, 8, flatY = half * 0.9 / 0.012)
        Shapes.tube(m, c + V3(0.0, -half * 0.9, 0.0), c + V3(0.0, half * 0.9, 0.0), 0.045, rim, 12)          // Nabe
        for (k in 0 until 3) for (sp in intArrayOf(-1, 1)) {
            // Dreispeichen-Felge, doppelt (wie Serie), dreht mit
            val a = rot + 2 * PI * k / 3 + sp * 0.13
            val tip = c + V3((rimR - 0.012) * cos(a), sp * half * 0.3, (rimR - 0.012) * sin(a))
            Shapes.tube(m, c + V3(0.04 * cos(a), 0.0, 0.04 * sin(a)), tip, 0.011, rim, 6)
        }
        Shapes.tube(m, c + V3(0.0, -half - 0.01, 0.0), c + V3(0.0, half + 0.01, 0.0), 0.014, metal, 8)       // Achsmutter
    }

    private fun rider(m: Mesh, f: BikeFrame, grips: List<V3>, suit: Mat, helmet: Mat, visor: Mat, passenger: Boolean) {
        fun B(x: Double, z: Double) = f.body(x, z)
        val hip = if (passenger) B(0.17, 0.92) else B(0.47, 0.87)
        val knee = if (passenger) B(0.34, 0.74) else B(0.70, 0.70)
        val ankle = if (passenger) B(0.20, 0.58) else B(0.44, 0.47)
        val toe = if (passenger) B(0.27, 0.55) else B(0.51, 0.42)
        val shoulder = if (passenger) B(0.32, 1.22) else B(0.82, 1.11)
        val head = if (passenger) B(0.38, 1.35) else B(0.955, 1.205)
        val elbow = if (passenger) B(0.44, 1.05) else B(0.94, 0.99)
        val hand = if (passenger) B(0.52, 0.98) else B(1.065, 0.925)
        val boot = Mat(0xFF0E0E0E.toInt(), 0.3, 20.0).let { if (suit.a < 1) it.withAlpha(suit.a) else it }
        for (s in intArrayOf(1, -1)) {
            Shapes.tube(m, hip.at(s * 0.10), knee.at(s * 0.19), 0.068, suit, 10)
            Shapes.sphere(m, knee.at(s * 0.19), 0.06, suit, 8, 5)
            Shapes.tube(m, knee.at(s * 0.19), ankle.at(s * 0.17), 0.05, suit, 10)
            Shapes.tube(m, ankle.at(s * 0.17), toe.at(s * 0.17), 0.04, boot, 8)
            val g = grips.getOrNull(if (s > 0) 0 else 1) ?: hand.at(s * 0.20)
            val el = elbow.at(s * 0.24)
            Shapes.tube(m, shoulder.at(s * 0.17), el, 0.045, suit, 8)
            Shapes.sphere(m, el, 0.042, suit, 8, 5)
            Shapes.tube(m, el, g, 0.038, suit, 8)
        }
        // Rumpf: zwei Rohre mit Kugelenden, Helm mit Visier
        Shapes.tube(m, hip.at(0.0), shoulder.at(0.0), 0.15, suit, 14, caps = false, r2 = 0.16)
        Shapes.sphere(m, hip.at(0.0), 0.15, suit, 12, 7)
        Shapes.sphere(m, shoulder.at(0.0), 0.16, suit, 12, 7, 0.8, 1.15, 0.7)
        Shapes.sphere(m, head.at(0.0), 0.13, helmet, 16, 10, 1.1, 1.0, 1.0)
        val fwd = (B(1.0, 0.0) - B(0.0, 0.0)).norm()
        Shapes.sphere(m, head.at(0.0) + V3(fwd.x, 0.0, fwd.z) * 0.07 + V3(0.0, 0.0, 0.01), 0.075, visor, 12, 6, 0.9, 1.4, 0.65)
    }

    /** Quader mit nach außen zeigenden Flächen (Rückseiten fallen beim Zeichnen weg). */
    fun box(m: Mesh, x0: Double, y0: Double, z0: Double, x1: Double, y1: Double, z1: Double, mat: Mat, top: Mat = mat) {
        val c = V3((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
        fun q(a: V3, b: V3, cc: V3, d: V3, mt: Mat) {
            val nrm = (b - a).cross(cc - a)
            if (nrm.dot(a - c) >= 0) m.quad(a, b, cc, d, mt) else m.quad(d, cc, b, a, mt)
        }
        val p000 = V3(x0, y0, z0); val p100 = V3(x1, y0, z0); val p110 = V3(x1, y1, z0); val p010 = V3(x0, y1, z0)
        val p001 = V3(x0, y0, z1); val p101 = V3(x1, y0, z1); val p111 = V3(x1, y1, z1); val p011 = V3(x0, y1, z1)
        q(p001, p101, p111, p011, top)
        q(p000, p100, p101, p001, mat); q(p010, p110, p111, p011, mat)
        q(p000, p010, p011, p001, mat); q(p100, p110, p111, p101, mat)
    }

    /** Pyramide/Kegel mit quadratischem Fuß (Nadelbaum, Pylone). */
    private fun pyramid(m: Mesh, cx: Double, cy: Double, z0: Double, r: Double, h: Double, mat: Mat) {
        val tip = V3(cx, cy, z0 + h)
        val c = V3(cx, cy, z0 + h / 3)
        val pts = List(6) { i -> val a = i * PI / 3; V3(cx + r * cos(a), cy + r * sin(a), z0) }
        for (i in 0 until 6) {
            val a = pts[i]; val b = pts[(i + 1) % 6]
            if ((b - a).cross(tip - a).dot(a - c) >= 0) m.tri(a, b, tip, mat) else m.tri(tip, b, a, mat)
        }
    }

    /** Kulisse am Straßenrand (1.8) als eigene Gruppen, nur im Bereich x0..x1. Rechts ist y < 0. */
    fun roadside(m: Mesh, scene: Scene, dark: Boolean, x0: Double, x1: Double, road: (Double) -> Double) {
        val keepKind = m.curKind; val keepPart = m.curPart
        m.curKind = 3; m.curPart = -1
        fun mt(light: Long, night: Long, spec: Double = 0.1) = Mat((if (dark) night else light).toInt(), spec, 10.0)
        val post = mt(0xFF8C939B, 0xFF4A515B, 0.3); val rail = mt(0xFFC9CED4, 0xFF6B7480, 0.5)
        val trunk = mt(0xFF6B4A2E, 0xFF2A2018); val leaf = mt(0xFF3E8A3E, 0xFF15301D); val leaf2 = mt(0xFF2F7A3A, 0xFF10241A)
        val red = Mat(0xFFD32F2F.toInt(), 0.2, 10.0); val white = Mat(0xFFF2F2F2.toInt(), 0.2, 10.0)
        fun z(x: Double) = road(x)
        when (scene) {
            Scene.COUNTRY, Scene.RAIL -> {
                // Leitplanke rechts: Pfosten alle 4 m, Band als Stücke
                var x = Math.floor(x0 / 4.0) * 4.0
                while (x < x1) {
                    m.newGroup(); box(m, x - 0.05, -3.45, z(x), x + 0.05, -3.35, z(x) + 0.75, post)
                    m.newGroup(); box(m, x, -3.32, z(x) + 0.45, x + 4.0, -3.28, z(x) + 0.75, rail)
                    x += 4.0
                }
                // Bäume beidseitig
                var i = Math.floor(x0 / 6.0).toInt()
                while (i * 6.0 < x1) {
                    for (side in listOf(1.0, -1.0)) {
                        val hs = sh(i * 17 + if (side > 0) 3 else 7)
                        if (hs < 0.35) continue
                        val tx = i * 6.0 + sh(i * 31) * 3.0
                        val ty = side * (8.0 + 7.0 * sh(i * 13 + if (side > 0) 1 else 2))
                        val h = 3.5 + 3.0 * sh(i * 19)
                        m.newGroup()
                        box(m, tx - 0.15, ty - 0.15, z(tx), tx + 0.15, ty + 0.15, z(tx) + h * 0.45, trunk)
                        if (hs > 0.65) pyramid(m, tx, ty, z(tx) + h * 0.3, h * 0.32, h * 0.75, leaf2)
                        else box(m, tx - h * 0.28, ty - h * 0.28, z(tx) + h * 0.4, tx + h * 0.28, ty + h * 0.28, z(tx) + h, leaf, leaf)
                    }
                    i++
                }
                if (scene == Scene.RAIL) {
                    // Andreaskreuze und Schrankenpfosten alle 60 m
                    var cx = Math.floor(x0 / 60.0) * 60.0 - 2.0
                    while (cx < x1) {
                        if (cx > x0) for (y in listOf(-3.0, 2.7)) {
                            m.newGroup()
                            box(m, cx - 0.06, y - 0.06, z(cx), cx + 0.06, y + 0.06, z(cx) + 2.4, white)
                            box(m, cx - 0.04, y - 0.5, z(cx) + 1.95, cx + 0.04, y + 0.5, z(cx) + 2.05, red)
                            box(m, cx - 0.04, y - 0.06, z(cx) + 1.5, cx + 0.04, y + 0.06, z(cx) + 2.5, red)
                        }
                        cx += 60.0
                    }
                }
            }
            Scene.TOWN, Scene.WORKS -> {
                val wallA = mt(0xFFE3CFA9, 0xFF3A3530); val wallB = mt(0xFFD9D4C8, 0xFF34383F); val roof = mt(0xFFC0533A, 0xFF4A2620)
                var i = Math.floor(x0 / 10.0).toInt()
                while (i * 10.0 < x1) {
                    for (side in listOf(1.0, -1.0)) {
                        val hx = i * 10.0 + 1.0; val w = 8.0
                        val h = 6.0 + 5.0 * sh(i * 7 + if (side > 0) 1 else 2)
                        val y0 = side * 7.0; val y1 = side * 13.0
                        m.newGroup()
                        box(m, hx, min(y0, y1), z(hx), hx + w, max(y0, y1), z(hx) + h, if (sh(i * 5 + side.toInt()) > 0.5) wallA else wallB, roof)
                    }
                    i++
                }
                // Laternen
                var lx = Math.floor(x0 / 25.0) * 25.0 + 7.0
                while (lx < x1) { m.newGroup(); box(m, lx - 0.06, -5.2, z(lx), lx + 0.06, -5.08, z(lx) + 4.5, post); box(m, lx - 0.15, -5.2, z(lx) + 4.4, lx + 0.15, -4.5, z(lx) + 4.55, if (dark) Mat(0xFFFFE9B5.toInt(), 0.2, 10.0) else post); lx += 25.0 }
                if (scene == Scene.WORKS) {
                    val orange = Mat(0xFFF57C00.toInt(), 0.2, 10.0)
                    var cx = Math.floor(x0 / 3.0) * 3.0
                    while (cx < x1) { m.newGroup(); pyramid(m, cx, 2.25, z(cx), 0.16, 0.5, orange); cx += 3.0 }
                    var bx = Math.floor(x0 / 12.0) * 12.0
                    while (bx < x1) {
                        m.newGroup()
                        for (k in 0 until 5) box(m, bx - 0.05, -2.95, z(bx) + k * 0.2, bx + 0.05, -2.75, z(bx) + (k + 1) * 0.2, if (k % 2 == 0) red else white)
                        bx += 12.0
                    }
                }
            }
            Scene.TRACK -> {
                val tyre = Mat(0xFF1E1E1E.toInt(), 0.05, 6.0)
                var x = Math.floor(x0 / 3.0) * 3.0
                while (x < x1) {
                    m.newGroup()
                    box(m, x, -7.0, z(x), x + 3.0, -6.4, z(x) + 0.75, tyre)
                    box(m, x, -6.42, z(x) + 0.3, x + 3.0, -6.38, z(x) + 0.5, if (Math.floorMod(Math.floor(x / 3.0).toLong(), 2L) == 0L) red else white)
                    x += 3.0
                }
                val stand = mt(0xFF9AA1AA, 0xFF2B3038); val crowd = mt(0xFF3C5A8A, 0xFF1E2A40)
                var sx = Math.floor(x0 / 30.0) * 30.0
                while (sx < x1) {
                    m.newGroup()
                    box(m, sx, 10.0, z(sx), sx + 24.0, 16.0, z(sx) + 2.0, stand)
                    box(m, sx, 12.0, z(sx) + 2.0, sx + 24.0, 16.0, z(sx) + 4.0, crowd, stand)
                    box(m, sx + 26.0, 9.0, z(sx), sx + 26.3, 9.3, z(sx) + 12.0, post)
                    box(m, sx + 25.6, 8.6, z(sx) + 11.6, sx + 26.7, 9.7, z(sx) + 12.3, if (dark) Mat(0xFFFFF3C4.toInt(), 0.2, 10.0) else post)
                    sx += 30.0
                }
            }
            Scene.GARAGE -> {}
        }
        m.curGroup = -1; m.curKind = keepKind; m.curPart = keepPart
    }

    /** Gerade Fahrbahn (x = Weg, y = quer) auf einen Kreisbogen der Krümmung k legen, Tangente bei x = x0 entlang +x. */
    fun bendRoad(m: Mesh, from: Int, until: Int, x0: Double, k: Double) {
        if (abs(k) < 1e-5) return
        m.transform(from, until) { p, i ->
            val th = k * (p[i] - x0); val y = p[i + 1]
            p[i] = x0 + sin(th) / k - y * sin(th)
            p[i + 1] = (1 - cos(th)) / k + y * cos(th)
        }
    }

    fun rot(p: V3, o: V3, axis: V3, a: Double): V3 {
        val v = p - o
        val c = cos(a); val s = sin(a)
        val r = v * c + axis.cross(v) * s + axis * (axis.dot(v) * (1 - c))
        return o + r
    }

    fun rotateAbout(m: Mesh, from: Int, until: Int, o: V3, axis: V3, a: Double) {
        if (abs(a) < 1e-9) return
        val c = cos(a); val s = sin(a); val k = axis.norm()
        m.transform(from, until) { p, i ->
            val vx = p[i] - o.x; val vy = p[i + 1] - o.y; val vz = p[i + 2] - o.z
            val cx = k.y * vz - k.z * vy; val cy = k.z * vx - k.x * vz; val cz = k.x * vy - k.y * vx
            val dt = (k.x * vx + k.y * vy + k.z * vz) * (1 - c)
            p[i] = o.x + vx * c + cx * s + k.x * dt
            p[i + 1] = o.y + vy * c + cy * s + k.y * dt
            p[i + 2] = o.z + vz * c + cz * s + k.z * dt
        }
        // Eckennormalen mitdrehen (ohne Verschiebung)
        val nr = m.nrm
        for (t in from until until) if (m.smooth[t]) for (j in 0 until 3) {
            val i = t * 9 + j * 3
            val vx = nr[i]; val vy = nr[i + 1]; val vz = nr[i + 2]
            val cx = k.y * vz - k.z * vy; val cy = k.z * vx - k.x * vz; val cz = k.x * vy - k.y * vx
            val dt = (k.x * vx + k.y * vy + k.z * vz) * (1 - c)
            nr[i] = vx * c + cx * s + k.x * dt; nr[i + 1] = vy * c + cy * s + k.y * dt; nr[i + 2] = vz * c + cz * s + k.z * dt
        }
    }

    /** Farbe für eine Normale: Himmel (oben heller), Sonne, Glanzlicht, leichter Randlichtsaum. */
    private fun shade(nx: Double, ny: Double, nz: Double, wx: Double, wy: Double, wz: Double, r: Double, g: Double, b: Double, mat: Mat, road: Boolean): Int {
        val dif = max(0.0, nx * SUN.x + ny * SUN.y + nz * SUN.z)
        val amb = 0.38 + 0.17 * nz
        var hx = SUN.x + wx; var hy = SUN.y + wy; var hz = SUN.z + wz
        val hl = sqrt(hx * hx + hy * hy + hz * hz); hx /= hl; hy /= hl; hz /= hl
        val spec = if (dif > 0 && !road) mat.spec * max(0.0, nx * hx + ny * hy + nz * hz).pow(mat.shine) else 0.0
        val facing = (nx * wx + ny * wy + nz * wz).coerceIn(0.0, 1.0)
        val rim = if (road) 0.0 else 0.12 * (1 - facing).pow(3.0)   // nicht auf der Fahrbahn: sonst Streifen
        val k = amb + 0.78 * dif
        val cr = (r * k + spec + rim).coerceIn(0.0, 1.0)
        val cg = (g * k + spec + rim).coerceIn(0.0, 1.0)
        val cb = (b * k + spec + rim).coerceIn(0.0, 1.0)
        return ((mat.a * 255).toInt() shl 24) or ((cr * 255).toInt() shl 16) or ((cg * 255).toInt() shl 8) or (cb * 255).toInt()
    }

    /** Vordere Schnittebene: Abstand vor der Kamera (m). */
    private const val NEAR = 0.15

    /**
     * Licht, Sichtbarkeit, Tiefensortierung und Schatten. Rückseiten geschlossener Körper fallen weg;
     * durchsichtige Teile (Technik-Ansicht) werden beidseitig gezeichnet. Motorrad-Dreiecke, die die vordere
     * Schnittebene berühren, fallen weg; Fahrbahn-Dreiecke (bis 4,6 m breit, die Kamera steht oft darüber)
     * werden an ihr abgeschnitten, sonst fehlte beim Heranzoomen die ganze Fahrbahn.
     */
    fun render(m: Mesh, cam: Camera, groundZ: Double, selected: BikePart?, highlight: Int): Frame3D {
        val n = m.n
        // Sortierschlüssel ohne Boxing: Tiefe als Float-Bits (für positive Werte monoton) oben, Index unten
        val keys = LongArray(n)
        var cnt = 0
        val col = IntArray(n * 3)
        val clip = BooleanArray(n)
        var nClip = 0
        val p = m.p
        val ex = cam.eye.x; val ey = cam.eye.y; val ez = cam.eye.z
        // gemeinsame Tiefe je Gruppe (Mittel der Dreiecksmitten)
        val gDepth = DoubleArray(m.groups); val gCnt = IntArray(m.groups)
        for (t in 0 until n) {
            val g = m.group[t]; if (g < 0) continue
            val o = t * 9
            gDepth[g] += cam.depth((p[o] + p[o + 3] + p[o + 6]) / 3, (p[o + 1] + p[o + 4] + p[o + 7]) / 3, (p[o + 2] + p[o + 5] + p[o + 8]) / 3); gCnt[g]++
        }
        val hr = ((highlight shr 16) and 0xFF) / 255.0; val hg = ((highlight shr 8) and 0xFF) / 255.0; val hb = (highlight and 0xFF) / 255.0
        for (t in 0 until n) {
            val o = t * 9
            val ax = p[o]; val ay = p[o + 1]; val az = p[o + 2]
            val ux = p[o + 3] - ax; val uy = p[o + 4] - ay; val uz = p[o + 5] - az
            val vx = p[o + 6] - ax; val vy = p[o + 7] - ay; val vz = p[o + 8] - az
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            if (nl < 1e-14) continue
            nx /= nl; ny /= nl; nz /= nl
            val kd = m.kind[t]
            val road = kd == 0 || kd == 2
            val gx = (ax + p[o + 3] + p[o + 6]) / 3; val gy = (ay + p[o + 4] + p[o + 7]) / 3; val gz = (az + p[o + 5] + p[o + 8]) / 3
            var wx = ex - gx; var wy = ey - gy; var wz = ez - gz
            val wl = sqrt(wx * wx + wy * wy + wz * wz); wx /= wl; wy /= wl; wz /= wl
            val mat = m.mat[t]!!
            var facing = nx * wx + ny * wy + nz * wz
            if (facing < 0) {
                if (mat.a > 0.99 && !road) continue
                nx = -nx; ny = -ny; nz = -nz; facing = -facing
            }
            val d0 = cam.depth(ax, ay, az); val d1 = cam.depth(p[o + 3], p[o + 4], p[o + 5]); val d2 = cam.depth(p[o + 6], p[o + 7], p[o + 8])
            if (d0 < NEAR || d1 < NEAR || d2 < NEAR) {
                if (!road || (d0 < NEAR && d1 < NEAR && d2 < NEAR)) continue
                clip[t] = true; nClip++
            }
            // Ebenen: Fahrbahn zuerst, dann ihre Markierungen, dann das Motorrad (innerhalb jeder Ebene von hinten nach vorn)
            val grp = m.group[t]
            val depth = (if (grp >= 0 && gCnt[grp] > 0) gDepth[grp] / gCnt[grp] else (d0 + d1 + d2) / 3) + when (kd) { 0 -> 2000.0; 2 -> 1000.0; else -> 0.0 }
            keys[cnt++] = (java.lang.Float.floatToRawIntBits(depth.toFloat().coerceAtLeast(0f)).toLong() shl 32) or (n - 1 - t).toLong()
            var r = mat.r; var g = mat.g; var b = mat.b
            if (selected != null && m.part[t] == selected.ordinal) { r = r * 0.45 + hr * 0.55; g = g * 0.45 + hg * 0.55; b = b * 0.45 + hb * 0.55 }
            if (m.smooth[t]) {
                // weiche Schattierung: Licht je Ecke mit der Eckennormale (bei Rückseiten durchsichtiger Teile gespiegelt)
                val sg = if (nx * m.nrm[o] + ny * m.nrm[o + 1] + nz * m.nrm[o + 2] + nx * m.nrm[o + 3] + ny * m.nrm[o + 4] + nz * m.nrm[o + 5] + nx * m.nrm[o + 6] + ny * m.nrm[o + 7] + nz * m.nrm[o + 8] < 0) -1.0 else 1.0
                for (v in 0 until 3) {
                    val vnx = m.nrm[o + v * 3] * sg; val vny = m.nrm[o + v * 3 + 1] * sg; val vnz = m.nrm[o + v * 3 + 2] * sg
                    col[t * 3 + v] = shade(vnx, vny, vnz, wx, wy, wz, r, g, b, mat, road)
                }
            } else {
                val c0 = shade(nx, ny, nz, wx, wy, wz, r, g, b, mat, road)
                col[t * 3] = c0; col[t * 3 + 1] = c0; col[t * 3 + 2] = c0
            }
        }
        java.util.Arrays.sort(keys, 0, cnt)
        // ein abgeschnittenes Dreieck wird zu höchstens zwei
        val cap = cnt + nClip
        val verts = FloatArray(cap * 6)
        val colors = IntArray(cap * 3)
        val parts = IntArray(cap)
        var w = 0
        var roadCount = 0
        val q = DoubleArray(12)   // abgeschnittenes Vieleck, bis 4 Ecken
        fun emit(x: Double, y: Double, z: Double, v: Int, c: Int) {
            val dd = cam.depth(x, y, z)
            verts[w * 6 + v * 2] = cam.sx(x, y, z, dd)
            verts[w * 6 + v * 2 + 1] = cam.sy(x, y, z, dd)
            colors[w * 3 + v] = c
        }
        for (s in cnt - 1 downTo 0) {   // größte Tiefe zuerst
            val t = n - 1 - (keys[s] and 0xFFFFFFFFL).toInt()
            val o = t * 9
            val c = col[t * 3]
            val part = if (m.kind[t] == 1) m.part[t] else -1
            if (!clip[t]) {
                for (v in 0 until 3) emit(p[o + v * 3], p[o + v * 3 + 1], p[o + v * 3 + 2], v, col[t * 3 + v])
                parts[w++] = part
            } else {
                // Sutherland-Hodgman an der Ebene Tiefe = NEAR, danach als Fächer
                var qn = 0
                for (e in 0 until 3) {
                    val a = o + e * 3; val b = o + (e + 1) % 3 * 3
                    val da = cam.depth(p[a], p[a + 1], p[a + 2]); val db = cam.depth(p[b], p[b + 1], p[b + 2])
                    if (da >= NEAR) { q[qn * 3] = p[a]; q[qn * 3 + 1] = p[a + 1]; q[qn * 3 + 2] = p[a + 2]; qn++ }
                    if ((da >= NEAR) != (db >= NEAR)) {
                        val f = (NEAR - da) / (db - da)
                        q[qn * 3] = p[a] + (p[b] - p[a]) * f; q[qn * 3 + 1] = p[a + 1] + (p[b + 1] - p[a + 1]) * f; q[qn * 3 + 2] = p[a + 2] + (p[b + 2] - p[a + 2]) * f
                        qn++
                    }
                }
                for (j in 1 until qn - 1) {
                    emit(q[0], q[1], q[2], 0, c)
                    emit(q[j * 3], q[j * 3 + 1], q[j * 3 + 2], 1, c)
                    emit(q[j * 3 + 3], q[j * 3 + 4], q[j * 3 + 5], 2, c)
                    parts[w++] = part
                }
            }
            if (m.kind[t] == 0 || m.kind[t] == 2) roadCount = w
        }
        // Schatten: jedes undurchsichtige Motorrad-Dreieck entlang des Sonnenstrahls auf die Fahrbahn. Bewusst alle, nicht nur
        // die zur Sonne gewandten: offene Rohre (Rumpf, Feder) ließen sonst Lücken im Schatten.
        val sh = FloatArray(n * 6)
        var sc = 0
        for (t in 0 until n) {
            if (m.kind[t] != 1 || m.mat[t]!!.a < 0.5) continue
            val o = t * 9
            var ok = true
            for (v in 0 until 3) {
                val x = p[o + v * 3]; val y = p[o + v * 3 + 1]; val z = p[o + v * 3 + 2]
                val k = (z - groundZ) / SUN.z
                val px = x - SUN.x * k; val py = y - SUN.y * k; val pz = groundZ + 0.003
                val dd = cam.depth(px, py, pz)
                if (dd < NEAR) { ok = false; break }
                sh[sc * 6 + v * 2] = cam.sx(px, py, pz, dd); sh[sc * 6 + v * 2 + 1] = cam.sy(px, py, pz, dd)
            }
            if (ok) sc++
        }
        return Frame3D(verts, colors, w, sh, sc, parts, roadCount)
    }
}
