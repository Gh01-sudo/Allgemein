package de.k7labor.fahrwerk.physics

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lage der Bauteile in der Fahrzeugebene (aufrecht, ohne Lenkeinschlag), bezogen auf die Hinterachse:
 * x nach vorn entlang der Straße, z nach oben. Kommt aus dem ebenen Fahrwerksmodell und folgt damit
 * Einfedern und Nicken (Lenkkopfwinkel und Nachlauf ändern sich beim Bremsen).
 */
class PlaneGeo(
    val rr: Double, val rf: Double,          // wirksame Radien (Achshöhe über der Straße)
    val fx: Double, val fz: Double,          // Vorderachse
    val sx: Double, val sz: Double,          // ein Punkt auf der Lenkachse
    val ux: Double, val uz: Double,          // Richtung der Lenkachse (Einheitsvektor, nach oben)
    val c1x: Double, val c1z: Double,        // Schwerpunkt Rahmen (Maschine, Fahrer, Schwinge)
    val c2x: Double, val c2z: Double,        // Schwerpunkt Lenkung (Gabel, Lenker, Bremsen ohne Rad)
    val m1: Double, val m2: Double,
    val i1: DoubleArray                      // Trägheit Rahmen um den Schwerpunkt: Ixx, Iyy, Izz, Ixz
) {
    companion object {
        /** Aus dem ebenen Modell im aktuellen Zustand. */
        fun from(sim: Sim): PlaneGeo {
            val v = sim.veh
            val th = sim.q[2]; val c = cos(th); val s = sin(th)
            val ox = sim.prX; val oz = sim.prZ
            val rake = v.eps + th
            val ux = -sin(rake); val uz = cos(rake)
            // Lenkachse liegt um den Gabel-Versatz hinter den Gabelrohren
            val off = K7.offsetMm / 1000
            val sx = sim.pfX - cos(rake) * off; val sz = sim.pfZ - sin(rake) * off
            // Lenkung: obere Teile entlang der Gabelrohre, Gleitrohre/Sättel an der Achse
            val mUp = K7.M_STEER_UPPER
            val mLow = K7.M_UNSPRUNG_F - K7.M_WHEEL_F
            val upX = sim.pfX + ux * K7.STEER_UPPER_H; val upZ = sim.pfZ + uz * K7.STEER_UPPER_H
            val loX = sim.pfX + ux * 0.08; val loZ = sim.pfZ + uz * 0.08
            val m2 = mUp + mLow
            val c2x = (mUp * upX + mLow * loX) / m2; val c2z = (mUp * upZ + mLow * loZ) / m2
            // Rahmen = gefederte Masse ohne obere Lenkung + Schwinge
            val gx = sim.q[0] + c * v.cgX - s * v.cgZ; val gz = sim.q[1] + s * v.cgX + c * v.cgZ
            val sax = (sim.q[0] + sim.prX) / 2; val saz = (sim.q[1] + sim.prZ) / 2
            val m1 = v.mS - mUp + v.mSa
            val c1x = (v.mS * gx - mUp * upX + v.mSa * sax) / m1
            val c1z = (v.mS * gz - mUp * upZ + v.mSa * saz) / m1
            // Rollen und Gieren: Trägheitsradien (Annahme); Nicken aus dem ebenen Modell
            val ixx = m1 * K7.K_ROLL * K7.K_ROLL
            val izz = m1 * K7.K_YAW * K7.K_YAW
            val iyy = v.iS + v.iSa
            val ixz = m1 * K7.K_XZ * K7.K_XZ   // Tensor-Element −∫xz dm > 0: Fahrer hinten oben, Motor vorn unten
            return PlaneGeo(
                sim.prZ - sim.roadR, sim.pfZ - sim.roadF,
                sim.pfX - ox, sim.pfZ - oz, sx - ox, sz - oz, ux, uz,
                c1x - ox, c1z - oz, c2x - ox, c2z - oz, m1, m2, doubleArrayOf(ixx, iyy, izz, ixz)
            )
        }
    }
}

/** Seitenkraft-Reifen (Magic Formula für Motorradreifen, Schräglauf + Sturz). */
object LatTyre {
    /** Seitenkraft je Normalkraft (stationär). alpha > 0 drückt nach links, gamma > 0 = nach rechts geneigt. */
    fun fy(front: Boolean, alpha: Double, gamma: Double, d: Double): Double {
        val b = if (front) K7.LAT_B_F else K7.LAT_B_R
        val bg = if (front) K7.CAMB_B_F else K7.CAMB_B_R
        val x = K7.LAT_C * atan(b * alpha) - K7.CAMB_C * atan(bg * gamma)
        return d * sin(x.coerceIn(-Math.PI / 2, Math.PI / 2))
    }

    /** Rückstellmoment (Nm) um die Hochachse aus dem Schräglaufanteil. */
    fun mz(front: Boolean, alpha: Double, n: Double): Double {
        val t = K7.PNEU_TRAIL * (if (front) 1.0 else 1.2)
        val ca = (if (front) K7.LAT_B_F else K7.LAT_B_R) * K7.LAT_C
        return -t * n * ca * alpha / (1 + (alpha / 0.08) * (alpha / 0.08))
    }
}

/**
 * Räumliches Modell für Kurvenfahrt, Pendeln und Lenkerschlagen.
 *
 * Koordinaten q: 0 = X, 1 = Y (Aufstandspunkt hinten, m), 2 = Gieren ψ, 3 = Rollen φ (+ = nach rechts),
 * 4 = Lenkwinkel δ (+ = nach links, um die Lenkachse), 5/6 = Drehwinkel Hinter-/Vorderrad (vorgegeben).
 * Vier Körper: Rahmen mit Fahrer, Lenkung, Hinterrad, Vorderrad, jeweils mit voller Trägheit;
 * Kreiselkräfte der Räder ergeben sich daraus. Die Reifen sind Tori (Kronenradius), das Vorderrad
 * berührt die Straße immer: Dafür nickt der Rahmen um einen kleinen Zusatzwinkel μ.
 * Die Bewegungsgleichungen entstehen numerisch aus der Kinematik (virtuelle Leistung):
 * M(q) q̈ = Q − Σ (Jᵀ m a_bias + Jwᵀ (I ω̇_bias + ω × I ω)).
 */
class Lateral(geo0: PlaneGeo, var damperC: Double = K7.STEER_DAMP) {
    var geo: PlaneGeo = geo0
        private set
    val q = DoubleArray(7)
    val qd = DoubleArray(7)
    var fyF = 0.0
    var fyR = 0.0
    var mu = 0.0        // Zusatz-Nickwinkel aus dem Kontakt vorn

    // Eingänge
    var nF = 0.0; var nR = 0.0           // Normalkräfte senkrecht (N)
    var fxF = 0.0; var fxR = 0.0         // Längskräfte aus dem ebenen Modell
    var muRoad = 1.0
    var gripF = 1.0; var gripR = 1.0
    var uRef = 0.0                        // Fahrgeschwindigkeit (m/s)
    var torque = 0.0                      // Lenkmoment des Fahrers (Nm, + = nach links)

    // Ausgänge
    var alphaF = 0.0; var alphaR = 0.0
    var gammaF = 0.0; var gammaR = 0.0
    var useF = 0.0; var useR = 0.0        // Ausnutzung der Haftung (0–1)
    var latAcc = 0.0
    var yawRate = 0.0

    // ---- Kinematik ----
    private class Kin {
        val p = Array(4) { DoubleArray(3) }
        val r = Array(4) { DoubleArray(9) }
        val cF = DoubleArray(3)
        var mu = 0.0
    }

    private val k0 = Kin(); private val kp = Kin(); private val km = Kin()
    private val kA = Kin(); private val kB = Kin()
    private val tq = DoubleArray(7)

    private fun rotZX(psi: Double, phi: Double, out: DoubleArray) {
        val cp = cos(psi); val sp = sin(psi); val cf = cos(phi); val sf = sin(phi)
        // Rz(ψ)·Rx(φ)
        out[0] = cp; out[1] = -sp * cf; out[2] = sp * sf
        out[3] = sp; out[4] = cp * cf; out[5] = -cp * sf
        out[6] = 0.0; out[7] = sf; out[8] = cf
    }

    private fun mul(a: DoubleArray, b: DoubleArray, out: DoubleArray) {
        for (i in 0 until 3) for (j in 0 until 3) out[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
    }

    private fun rotY(b: Double, out: DoubleArray) {
        val c = cos(b); val s = sin(b)
        out[0] = c; out[1] = 0.0; out[2] = s
        out[3] = 0.0; out[4] = 1.0; out[5] = 0.0
        out[6] = -s; out[7] = 0.0; out[8] = c
    }

    /** Drehung um die Achse (ux, 0, uz) um den Winkel d (Rodrigues). */
    private fun rotAxis(ux: Double, uz: Double, d: Double, out: DoubleArray) {
        val c = cos(d); val s = sin(d); val t = 1 - c
        out[0] = t * ux * ux + c; out[1] = -s * uz; out[2] = t * ux * uz
        out[3] = s * uz; out[4] = c; out[5] = -s * ux
        out[6] = t * ux * uz; out[7] = s * ux; out[8] = t * uz * uz + c
    }

    private fun apply(r: DoubleArray, x: Double, y: Double, z: Double, out: DoubleArray, add: DoubleArray? = null) {
        val a0 = add?.get(0) ?: 0.0; val a1 = add?.get(1) ?: 0.0; val a2 = add?.get(2) ?: 0.0
        out[0] = a0 + r[0] * x + r[1] * y + r[2] * z
        out[1] = a1 + r[3] * x + r[4] * y + r[5] * z
        out[2] = a2 + r[6] * x + r[7] * y + r[8] * z
    }

    private val rl = DoubleArray(9); private val ry = DoubleArray(9); private val rfr = DoubleArray(9)
    private val rs = DoubleArray(9); private val r2 = DoubleArray(9); private val tmp = DoubleArray(9)
    private val axle = DoubleArray(3); private val v3 = DoubleArray(3)

    /** Vorderachse und Aufstandspunkt vorn für Zusatznicken mu; gibt die Höhe des Aufstandspunkts zurück. */
    private fun frontContact(q: DoubleArray, mu: Double, out: Kin): Double {
        val g = geo
        rotZX(q[2], q[3], rl)
        rotY(mu, ry)
        mul(rl, ry, rfr)
        rotAxis(g.ux, g.uz, q[4], rs)
        mul(rfr, rs, r2)
        // Hinterachse
        apply(rl, 0.0, 0.0, g.rr - K7.CROWN_R, axle)
        axle[0] += q[0]; axle[1] += q[1]; axle[2] += K7.CROWN_R
        // Vorderachse: Sp + Rs (F0 − Sp) in Ebenen-Koordinaten, dann in die Welt
        val dx = g.fx - g.sx; val dz = g.fz - g.sz
        val ex = rs[0] * dx + rs[2] * dz; val ey = rs[3] * dx + rs[5] * dz; val ez = rs[6] * dx + rs[8] * dz
        apply(rfr, g.sx + ex, ey, g.sz + ez, out.p[3], axle)
        // Radachse und tiefster Punkt des Torus
        val ax = r2[1]; val ay = r2[4]; val az = r2[7]
        var dx2 = az * ax; var dy2 = az * ay; var dz2 = -1 + az * az
        val n = sqrt(dx2 * dx2 + dy2 * dy2 + dz2 * dz2)
        dx2 /= n; dy2 /= n; dz2 /= n
        val rc = g.rf - K7.CROWN_F
        out.cF[0] = out.p[3][0] + rc * dx2
        out.cF[1] = out.p[3][1] + rc * dy2
        out.cF[2] = out.p[3][2] + rc * dz2 - K7.CROWN_F
        return out.cF[2]
    }

    private fun kin(q: DoubleArray, out: Kin, muGuess: Double) {
        // Zusatznicken so, dass das Vorderrad die Straße berührt (Newton, numerische Ableitung)
        var m = muGuess
        for (it in 0 until 8) {
            val z0 = frontContact(q, m, out)
            if (abs(z0) < 1e-14) break
            val z1 = frontContact(q, m + 1e-7, out)
            val d = (z1 - z0) / 1e-7
            if (abs(d) < 1e-9) break
            m -= z0 / d
        }
        frontContact(q, m, out)
        out.mu = m
        val g = geo
        // Rahmen
        apply(rfr, g.c1x, 0.0, g.c1z, out.p[0], axle)
        rfr.copyInto(out.r[0])
        // Lenkung
        val dx = g.c2x - g.sx; val dz = g.c2z - g.sz
        val ex = rs[0] * dx + rs[2] * dz; val ey = rs[3] * dx + rs[5] * dz; val ez = rs[6] * dx + rs[8] * dz
        apply(rfr, g.sx + ex, ey, g.sz + ez, out.p[1], axle)
        r2.copyInto(out.r[1])
        // Hinterrad
        axle.copyInto(out.p[2])
        rotY(q[5], ry); mul(rfr, ry, out.r[2])
        // Vorderrad (Lage schon in frontContact)
        rotY(q[6], ry); mul(r2, ry, out.r[3])
    }

    // ---- Dynamik ----
    private val nB = 4
    private val mass = DoubleArray(4)
    private val iBody = Array(4) { DoubleArray(9) }   // Trägheit in Körperachsen
    private val jv = Array(4) { Array(3) { DoubleArray(7) } }
    private val jw = Array(4) { Array(3) { DoubleArray(7) } }
    private val av = Array(4) { DoubleArray(3) }
    private val aw = Array(4) { DoubleArray(3) }
    private val om = Array(4) { DoubleArray(3) }
    private val iw = Array(4) { DoubleArray(9) }      // Trägheit in Weltachsen
    val mm = Array(5) { DoubleArray(5) }
    val rhs = DoubleArray(5)
    val qdd = DoubleArray(5)

    private fun setupBodies() {
        val g = geo
        mass[0] = g.m1; mass[1] = g.m2; mass[2] = K7.M_WHEEL_R; mass[3] = K7.M_WHEEL_F
        // Rahmen: Ixx, Iyy, Izz, Ixz in Ebenen-Achsen
        iBody[0].fill(0.0)
        iBody[0][0] = g.i1[0]; iBody[0][4] = g.i1[1]; iBody[0][8] = g.i1[2]; iBody[0][2] = g.i1[3]; iBody[0][6] = g.i1[3]
        // Lenkung: um die Lenkachse klein, quer groß
        val ia = K7.I_STEER_AXIS; val it = K7.I_STEER_TRANS
        val b = iBody[1]
        b[0] = it + (ia - it) * g.ux * g.ux; b[1] = 0.0; b[2] = (ia - it) * g.ux * g.uz
        b[3] = 0.0; b[4] = it; b[5] = 0.0
        b[6] = (ia - it) * g.ux * g.uz; b[7] = 0.0; b[8] = it + (ia - it) * g.uz * g.uz
        for ((k, spin) in listOf(2 to K7.I_WHEEL_R, 3 to K7.I_WHEEL_F)) {
            iBody[k].fill(0.0); iBody[k][0] = spin * 0.55; iBody[k][4] = spin; iBody[k][8] = spin * 0.55
        }
    }

    init { setupBodies() }

    fun updateGeo(g: PlaneGeo) { geo = g; setupBodies() }

    private fun vee(dr: DoubleArray, r: DoubleArray, out: DoubleArray) {
        // W = dR · Rᵀ (schiefsymmetrisch), ω = (W32, W13, W21)
        fun w(i: Int, j: Int) = dr[i * 3] * r[j * 3] + dr[i * 3 + 1] * r[j * 3 + 1] + dr[i * 3 + 2] * r[j * 3 + 2]
        out[0] = 0.5 * (w(2, 1) - w(1, 2))
        out[1] = 0.5 * (w(0, 2) - w(2, 0))
        out[2] = 0.5 * (w(1, 0) - w(0, 1))
    }

    private val dr = DoubleArray(9)
    private val wTmp = DoubleArray(3)
    private val wA = Array(4) { DoubleArray(3) }

    /** Winkelgeschwindigkeiten auf der Bahn q + t·q̇ bei t = tau. */
    private fun omegaAt(tau: Double, out: Array<DoubleArray>) {
        val e = 1e-6
        for (i in 0 until 7) tq[i] = q[i] + (tau + e) * qd[i]
        kin(tq, kA, k0.mu)
        for (i in 0 until 7) tq[i] = q[i] + (tau - e) * qd[i]
        kin(tq, kB, k0.mu)
        for (b in 0 until nB) {
            for (j in 0 until 9) dr[j] = (kA.r[b][j] - kB.r[b][j]) / (2 * e)
            // R in der Mitte: Mittelwert reicht für die Projektion (Fehler O(e²))
            for (j in 0 until 9) tmp[j] = 0.5 * (kA.r[b][j] + kB.r[b][j])
            vee(dr, tmp, out[b])
        }
    }

    /** Baut Massenmatrix und rechte Seite für die freien Koordinaten 0–4 und löst nach q̈. */
    fun accelerations() {
        kin(q, k0, mu)
        mu = k0.mu
        val h = 1e-6
        // Jacobi-Matrizen (Spalten 0–4 numerisch, Raddrehung analytisch)
        for (i in 0 until 5) {
            q.copyInto(tq); tq[i] += h; kin(tq, kp, mu)
            q.copyInto(tq); tq[i] -= h; kin(tq, km, mu)
            for (b in 0 until nB) {
                for (c in 0 until 3) jv[b][c][i] = (kp.p[b][c] - km.p[b][c]) / (2 * h)
                for (j in 0 until 9) dr[j] = (kp.r[b][j] - km.r[b][j]) / (2 * h)
                vee(dr, k0.r[b], wTmp)
                for (c in 0 until 3) jw[b][c][i] = wTmp[c]
            }
        }
        for (b in 0 until nB) for (c in 0 until 3) { jv[b][c][5] = 0.0; jv[b][c][6] = 0.0; jw[b][c][5] = 0.0; jw[b][c][6] = 0.0 }
        // Raddrehung um die eigene Achse (zweite Spalte der Lagematrix)
        for (c in 0 until 3) { jw[2][c][5] = k0.r[2][c * 3 + 1]; jw[3][c][6] = k0.r[3][c * 3 + 1] }

        // Beschleunigungsanteil bei q̈ = 0 (Zentripetal-, Coriolis- und Kreiselterme)
        val tau = 1e-3
        for (i in 0 until 7) tq[i] = q[i] + tau * qd[i]
        kin(tq, kp, mu)
        for (i in 0 until 7) tq[i] = q[i] - tau * qd[i]
        kin(tq, km, mu)
        for (b in 0 until nB) for (c in 0 until 3) av[b][c] = (kp.p[b][c] - 2 * k0.p[b][c] + km.p[b][c]) / (tau * tau)
        omegaAt(tau, wA)
        val wB = Array(4) { DoubleArray(3) }
        omegaAt(-tau, wB)
        for (b in 0 until nB) for (c in 0 until 3) aw[b][c] = (wA[b][c] - wB[b][c]) / (2 * tau)
        for (b in 0 until nB) {
            for (c in 0 until 3) { var s = 0.0; for (i in 0 until 7) s += jw[b][c][i] * qd[i]; om[b][c] = s }
            // I_welt = R I Rᵀ
            val r = k0.r[b]; val ib = iBody[b]
            for (i in 0 until 3) for (j in 0 until 3) {
                var s = 0.0
                for (k in 0 until 3) for (l in 0 until 3) s += r[i * 3 + k] * ib[k * 3 + l] * r[j * 3 + l]
                iw[b][i * 3 + j] = s
            }
        }

        for (r in mm) r.fill(0.0)
        rhs.fill(0.0)
        for (b in 0 until nB) {
            val m = mass[b]; val iwb = iw[b]
            val ia = DoubleArray(3); val iom = DoubleArray(3)
            for (i in 0 until 3) {
                ia[i] = iwb[i * 3] * aw[b][0] + iwb[i * 3 + 1] * aw[b][1] + iwb[i * 3 + 2] * aw[b][2]
                iom[i] = iwb[i * 3] * om[b][0] + iwb[i * 3 + 1] * om[b][1] + iwb[i * 3 + 2] * om[b][2]
            }
            val gyro = doubleArrayOf(
                om[b][1] * iom[2] - om[b][2] * iom[1],
                om[b][2] * iom[0] - om[b][0] * iom[2],
                om[b][0] * iom[1] - om[b][1] * iom[0]
            )
            for (i in 0 until 5) {
                for (j in 0 until 5) {
                    var s = 0.0
                    for (c in 0 until 3) s += m * jv[b][c][i] * jv[b][c][j]
                    for (c in 0 until 3) for (d in 0 until 3) s += jw[b][c][i] * iwb[c * 3 + d] * jw[b][d][j]
                    mm[i][j] += s
                }
                var f = 0.0
                for (c in 0 until 3) f -= jv[b][c][i] * m * av[b][c]
                for (c in 0 until 3) f -= jw[b][c][i] * (ia[c] + gyro[c])
                f -= jv[b][2][i] * m * G   // Schwerkraft
                rhs[i] += f
            }
        }
        tyreForces()
        // Lenkungsdämpfer und Fahrer
        rhs[4] += torque - damperC * qd[4]
        // Lenkanschlag: steifer, gedämpfter Gummipuffer ab ±STEER_LOCK
        val over = abs(q[4]) - K7.STEER_LOCK
        if (over > 0) rhs[4] -= kotlin.math.sign(q[4]) * (K7.LOCK_K * over) + K7.LOCK_C * qd[4]
        Sim.solveSmall(mm, rhs, qdd)
    }

    private val cpt = DoubleArray(3)

    /** Kraft und Moment am Aufstandspunkt eines Rades (Punkt fest mit dem Rad-Träger verbunden). */
    private fun addContact(b: Int, px: Double, py: Double, pz: Double, fx: Double, fy: Double, fz: Double, mz: Double) {
        val rx = px - k0.p[b][0]; val ry = py - k0.p[b][1]; val rz = pz - k0.p[b][2]
        for (i in 0 until 5) {
            // Punkt-Jacobi: Jv − [r]× Jw
            val wx = jw[b][0][i]; val wy = jw[b][1][i]; val wz = jw[b][2][i]
            val jx = jv[b][0][i] + (wy * rz - wz * ry)
            val jy = jv[b][1][i] + (wz * rx - wx * rz)
            val jz = jv[b][2][i] + (wx * ry - wy * rx)
            rhs[i] += jx * fx + jy * fy + jz * fz + wz * mz
        }
    }

    /** Geschwindigkeit des Aufstandspunkts ohne Raddrehung (Rahmen bzw. Lenkung). */
    private fun contactVel(b: Int, px: Double, py: Double, pz: Double, out: DoubleArray) {
        val rx = px - k0.p[b][0]; val ry = py - k0.p[b][1]; val rz = pz - k0.p[b][2]
        for (c in 0 until 3) out[c] = 0.0
        for (i in 0 until 5) {
            val wx = jw[b][0][i]; val wy = jw[b][1][i]; val wz = jw[b][2][i]
            out[0] += (jv[b][0][i] + (wy * rz - wz * ry)) * qd[i]
            out[1] += (jv[b][1][i] + (wz * rx - wx * rz)) * qd[i]
            out[2] += (jv[b][2][i] + (wx * ry - wy * rx)) * qd[i]
        }
    }

    private val ssF = DoubleArray(2); private val ssR = DoubleArray(2)

    private fun tyreForces() {
        // Hinten: Aufstandspunkt (X, Y, 0)
        val rR = k0.r[2]; val rF = k0.r[3]
        for ((front, rot) in listOf(false to rR, true to rF)) {
            val b = if (front) 3 else 2
            val ax = rot[1]; val ay = rot[4]; val az = rot[7]
            // Fahrtrichtung des Reifens = Radachse × Hochachse, waagrecht normiert
            var tx = ay; var ty = -ax
            val tn = hypot(tx, ty); tx /= tn; ty /= tn
            val lx = -ty; val ly = tx
            val px = if (front) k0.cF[0] else q[0]
            val py = if (front) k0.cF[1] else q[1]
            contactVel(b, px, py, 0.0, cpt)
            val vl = cpt[0] * tx + cpt[1] * ty
            val vq = cpt[0] * lx + cpt[1] * ly
            val alpha = atan2(-vq, max(abs(vl), 0.5))
            val gamma = asin(az.coerceIn(-1.0, 1.0))
            val n = max(if (front) nF else nR, 0.0)
            val fx = if (front) fxF else fxR
            val dMax = muRoad * (if (front) gripF else gripR)
            // Reibungsellipse: was die Längskraft braucht, fehlt seitlich
            val dLat = sqrt(max(dMax * dMax - (fx / max(n, 1.0)).let { it * it }, (0.15 * dMax) * (0.15 * dMax)))
            val ss = LatTyre.fy(front, alpha, gamma, dLat) * n
            val mz = LatTyre.mz(front, alpha, n)
            val fy = if (front) fyF else fyR
            // Ausnutzung der Haftung; ein entlastetes Rad (über eine Welle) gilt als rutschend, höchstens 1
            val use = (hypot(fy, fx) / max(dMax * n, 1.0)).coerceAtMost(1.0)
            if (front) { ssF[0] = ss; alphaF = alpha; gammaF = gamma; useF = use }
            else { ssR[0] = ss; alphaR = alpha; gammaR = gamma; useR = use }
            // Längskraft aus dem ebenen Modell, dazu ein Regler, der das Tempo mit dem ebenen Modell abgleicht
            var fl = fx
            if (!front) fl += K7.LAT_SPEED_K * (geo.m1 + geo.m2 + K7.M_WHEEL_F + K7.M_WHEEL_R) * (uRef - vl)
            addContact(b, px, py, 0.0, fl * tx + fy * lx, fl * ty + fy * ly, n, mz)
        }
    }

    /** Ein Zeitschritt (semi-implizites Euler-Verfahren) inklusive Einlaufverhalten der Seitenkräfte. */
    fun step(dt: Double) {
        qd[5] = uRef / geo.rr
        qd[6] = uRef / geo.rf
        accelerations()
        for (i in 0 until 5) { qd[i] += qdd[i] * dt; q[i] += qd[i] * dt }
        val u = max(abs(uRef), 1.0)
        fyF += dt * u / K7.RELAX_LAT_F * (ssF[0] - fyF)
        fyR += dt * u / K7.RELAX_LAT_R * (ssR[0] - fyR)
        yawRate = qd[2]
        latAcc = uRef * qd[2]
    }

    /** Geradeausfahrt mit Tempo u, aufrecht. */
    fun start(u: Double) {
        q.fill(0.0); qd.fill(0.0)
        qd[0] = u; uRef = u
        fyF = 0.0; fyR = 0.0; mu = 0.0
    }

    // ---- Linearisierung für Eigenformen ----

    /** Zustandsableitung für z = [q0..4, q̇0..4, FyF, FyR]. */
    fun derivative(z: DoubleArray, out: DoubleArray) {
        for (i in 0 until 5) { q[i] = z[i]; qd[i] = z[5 + i] }
        q[5] = 0.0; q[6] = 0.0
        qd[5] = uRef / geo.rr; qd[6] = uRef / geo.rf
        fyF = z[10]; fyR = z[11]
        accelerations()
        for (i in 0 until 5) { out[i] = z[5 + i]; out[5 + i] = qdd[i] }
        val u = max(abs(uRef), 1.0)
        out[10] = u / K7.RELAX_LAT_F * (ssF[0] - fyF)
        out[11] = u / K7.RELAX_LAT_R * (ssR[0] - fyR)
    }
}

/** Eigenform Pendeln oder Lenkerschlagen bei einem Tempo. */
data class Mode(val freqHz: Double, val damping: Double, val re: Double)

data class Stability(val speeds: DoubleArray, val weave: List<Mode?>, val wobble: List<Mode?>, val capsize: List<Double?>)

object StabilityAnalysis {
    val SPEEDS_KMH = DoubleArray(28) { 20.0 + it * 10.0 }   // 20–290 km/h

    /** Lineare Stabilität bei Geradeausfahrt (frei, ohne Fahrerhände, mit oder ohne Lenkungsdämpfer). */
    fun run(st: Setup, withDamper: Boolean = true, cal: Calibration = Physics.calibration, cancelled: () -> Boolean = { false }): Stability {
        val sim = Physics.staticState(st, cal)
        val geo = PlaneGeo.from(sim)
        val nF = sim.fzF; val nR = sim.fzR
        val weave = ArrayList<Mode?>(); val wobble = ArrayList<Mode?>(); val capsize = ArrayList<Double?>()
        for (vk in SPEEDS_KMH) {
            if (cancelled()) break
            val u = vk / 3.6
            val lat = Lateral(geo, if (withDamper) K7.steerDamping(u) else 0.0)
            lat.nF = nF; lat.nR = nR; lat.muRoad = st.profile.mu; lat.uRef = u
            val modes = modes(lat)
            weave += modes.first; wobble += modes.second; capsize += modes.third
        }
        return Stability(SPEEDS_KMH.copyOf(weave.size), weave, wobble, capsize)
    }

    /** Eigenwerte der linearisierten Gleichungen; Zuordnung über Frequenzband und Dämpfung (Eigenvektoren werden nicht ausgewertet). */
    fun modes(lat: Lateral): Triple<Mode?, Mode?, Double?> {
        val n = 12
        val z0 = DoubleArray(n)
        z0[5] = lat.uRef
        // stationäre Seitenkräfte = 0 bei Geradeausfahrt
        val a = Array(n) { DoubleArray(n) }
        val fp = DoubleArray(n); val fm = DoubleArray(n)
        for (j in 0 until n) {
            val h = if (j < 5) 1e-6 else if (j < 10) 1e-5 else 1e-2
            val zp = z0.copyOf(); zp[j] += h
            val zm = z0.copyOf(); zm[j] -= h
            lat.derivative(zp, fp); lat.derivative(zm, fm)
            for (i in 0 until n) a[i][j] = (fp[i] - fm[i]) / (2 * h)
        }
        // X und Y kommen in den Gleichungen nicht vor (ohne Bedeutung für die Stabilität): herausnehmen
        val keep = intArrayOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
        val red = Array(keep.size) { i -> DoubleArray(keep.size) { j -> a[keep[i]][keep[j]] } }
        val ev = Eigen.eigenvalues(red) ?: return Triple(null, null, null)
        var weave: Mode? = null; var wobble: Mode? = null; var cap: Double? = null
        val complex = ev.filter { it.second > 1e-6 }.map { (re, im) -> Mode(im / (2 * Math.PI), -re / hypot(re, im), re) }
        // Lenkerschlagen: schwingende Form 4–20 Hz mit der höchsten Frequenz unter den Fahrwerksformen
        wobble = complex.filter { it.freqHz in 4.0..20.0 }.maxByOrNull { it.freqHz }
        // Pendeln: am schwächsten gedämpfte Form 0,2–4,5 Hz. Nicht die schnellste: kurz bevor sie in zwei reelle Formen
        // zerfällt, liegt bei manchen Tempi eine stark gedämpfte Lenk-/Reifenform (Dämpfung ≈ 90 %) im selben Band.
        weave = complex.filter { it.freqHz in 0.2..4.5 && it != wobble }.minByOrNull { it.damping }
        // Kentern: langsamste reelle Form nahe null (positiv = fällt langsam um)
        cap = ev.filter { abs(it.second) < 1e-6 && abs(it.first) < 3.0 && abs(it.first) > 1e-4 }.maxByOrNull { it.first }?.first
        return Triple(weave, wobble, cap)
    }
}

/** Eigenwerte reeller Matrizen: Hessenberg-Form und verschobenes QR-Verfahren (nach EISPACK hqr). */
object Eigen {
    fun eigenvalues(a0: Array<DoubleArray>): List<Pair<Double, Double>>? {
        val n = a0.size
        val a = Array(n) { a0[it].copyOf() }
        balance(a)
        hessenberg(a)
        return hqr(a)
    }

    private fun balance(a: Array<DoubleArray>) {
        val n = a.size
        val radix = 2.0
        var done = false
        while (!done) {
            done = true
            for (i in 0 until n) {
                var r = 0.0; var c = 0.0
                for (j in 0 until n) if (j != i) { c += abs(a[j][i]); r += abs(a[i][j]) }
                if (c != 0.0 && r != 0.0) {
                    var g = r / radix; var f = 1.0; val s = c + r
                    while (c < g) { f *= radix; c *= radix * radix }
                    g = r * radix
                    while (c > g) { f /= radix; c /= radix * radix }
                    if ((c + r) / f < 0.95 * s) {
                        done = false
                        g = 1.0 / f
                        for (j in 0 until n) a[i][j] *= g
                        for (j in 0 until n) a[j][i] *= f
                    }
                }
            }
        }
    }

    private fun hessenberg(a: Array<DoubleArray>) {
        val n = a.size
        for (m in 1 until n - 1) {
            var x = 0.0; var i = m
            for (j in m until n) if (abs(a[j][m - 1]) > abs(x)) { x = a[j][m - 1]; i = j }
            if (i != m) {
                for (j in m - 1 until n) { val t = a[i][j]; a[i][j] = a[m][j]; a[m][j] = t }
                for (j in 0 until n) { val t = a[j][i]; a[j][i] = a[j][m]; a[j][m] = t }
            }
            if (x != 0.0) {
                for (k in m + 1 until n) {
                    var y = a[k][m - 1]
                    if (y != 0.0) {
                        y /= x; a[k][m - 1] = y
                        for (j in m until n) a[k][j] -= y * a[m][j]
                        for (j in 0 until n) a[j][m] += y * a[j][k]
                    }
                }
            }
        }
        for (i in 2 until n) for (j in 0 until i - 1) a[i][j] = 0.0
    }

    private fun hqr(a: Array<DoubleArray>): List<Pair<Double, Double>>? {
        val n = a.size
        val wr = DoubleArray(n); val wi = DoubleArray(n)
        var anorm = 0.0
        for (i in 0 until n) for (j in max(i - 1, 0) until n) anorm += abs(a[i][j])
        var nn = n - 1
        var t = 0.0
        var p = 0.0; var q = 0.0; var r = 0.0; var s: Double; var w: Double; var x: Double; var y: Double; var z: Double
        while (nn >= 0) {
            var its = 0
            var l: Int
            do {
                l = nn
                while (l >= 1) {
                    s = abs(a[l - 1][l - 1]) + abs(a[l][l])
                    if (s == 0.0) s = anorm
                    if (abs(a[l][l - 1]) + s == s) { a[l][l - 1] = 0.0; break }
                    l--
                }
                x = a[nn][nn]
                if (l == nn) {
                    wr[nn] = x + t; wi[nn] = 0.0; nn--
                } else {
                    y = a[nn - 1][nn - 1]
                    w = a[nn][nn - 1] * a[nn - 1][nn]
                    if (l == nn - 1) {
                        p = 0.5 * (y - x)
                        q = p * p + w
                        z = sqrt(abs(q))
                        x += t
                        if (q >= 0.0) {
                            z = p + (if (p >= 0) abs(z) else -abs(z))
                            wr[nn - 1] = x + z; wr[nn] = wr[nn - 1]
                            if (z != 0.0) wr[nn] = x - w / z
                            wi[nn - 1] = 0.0; wi[nn] = 0.0
                        } else {
                            wr[nn - 1] = x + p; wr[nn] = x + p
                            wi[nn - 1] = -z; wi[nn] = z
                        }
                        nn -= 2
                    } else {
                        if (its == 60) return null
                        if (its == 10 || its == 20) {
                            t += x
                            for (i in 0..nn) a[i][i] -= x
                            s = abs(a[nn][nn - 1]) + abs(a[nn - 1][nn - 2])
                            x = 0.75 * s; y = x; w = -0.4375 * s * s
                        }
                        its++
                        var m = nn - 2
                        while (m >= l) {
                            z = a[m][m]
                            r = x - z; s = y - z
                            p = (r * s - w) / a[m + 1][m] + a[m][m + 1]
                            q = a[m + 1][m + 1] - z - r - s
                            r = a[m + 2][m + 1]
                            s = abs(p) + abs(q) + abs(r)
                            p /= s; q /= s; r /= s
                            if (m == l) break
                            val u = abs(a[m][m - 1]) * (abs(q) + abs(r))
                            val v = abs(p) * (abs(a[m - 1][m - 1]) + abs(z) + abs(a[m + 1][m + 1]))
                            if (u + v == v) break
                            m--
                        }
                        for (i in m + 2..nn) {
                            a[i][i - 2] = 0.0
                            if (i != m + 2) a[i][i - 3] = 0.0
                        }
                        var k = m
                        while (k <= nn - 1) {
                            if (k != m) {
                                p = a[k][k - 1]; q = a[k + 1][k - 1]; r = 0.0
                                if (k != nn - 1) r = a[k + 2][k - 1]
                                x = abs(p) + abs(q) + abs(r)
                                if (x != 0.0) { p /= x; q /= x; r /= x }
                            }
                            val sq = sqrt(p * p + q * q + r * r)
                            s = if (p >= 0) sq else -sq
                            if (s != 0.0) {
                                if (k == m) {
                                    if (l != m) a[k][k - 1] = -a[k][k - 1]
                                } else a[k][k - 1] = -s * x
                                p += s
                                x = p / s; y = q / s; z = r / s
                                q /= p; r /= p
                                for (j in k..nn) {
                                    p = a[k][j] + q * a[k + 1][j]
                                    if (k != nn - 1) { p += r * a[k + 2][j]; a[k + 2][j] -= p * z }
                                    a[k + 1][j] -= p * y
                                    a[k][j] -= p * x
                                }
                                val mmin = if (nn < k + 3) nn else k + 3
                                for (i in l..mmin) {
                                    p = x * a[i][k] + y * a[i][k + 1]
                                    if (k != nn - 1) { p += z * a[i][k + 2]; a[i][k + 2] -= p * r }
                                    a[i][k + 1] -= p * q
                                    a[i][k] -= p
                                }
                            }
                            k++
                        }
                    }
                }
            } while (l < nn - 1)
        }
        return (0 until n).map { wr[it] to wi[it] }
    }
}

/**
 * Fahrer als Regler: hält eine Soll-Schräglage über das Lenkmoment (mit Gegenlenken, wie ein echter Fahrer).
 * Ausgelegt als optimaler Zustandsregler (LQR) auf das linearisierte Modell beim jeweiligen Tempo,
 * mit Integralanteil, damit die Schräglage auch in der Kurve ohne bleibende Abweichung erreicht wird.
 * Rückgeführt werden nur Größen, die der Fahrer spürt: Schräglage, Lenkwinkel, Quer- und Drehgeschwindigkeiten.
 */
class LeanController(lat: Lateral, u: Double, sPhi: Double = 0.05, sRate: Double = 0.5, sInt: Double = 0.05, sTq: Double = 40.0) {
    // Zustand w = [φ, δ, v_quer, ψ̇, φ̇, δ̇, FyF, FyR, ∫(φ − φ_soll)]
    val k = DoubleArray(9)
    private var integ = 0.0

    init {
        val n = 8
        val a = Array(n + 1) { DoubleArray(n + 1) }
        val b = DoubleArray(n + 1)
        val z0 = DoubleArray(12); z0[5] = u
        fun toZ(w: DoubleArray): DoubleArray {
            val z = z0.copyOf()
            z[3] = w[0]; z[4] = w[1]; z[6] = w[2]; z[7] = w[3]; z[8] = w[4]; z[9] = w[5]; z[10] = w[6]; z[11] = w[7]
            return z
        }
        fun wDot(w: DoubleArray, tq: Double, out: DoubleArray) {
            val f = DoubleArray(12)
            lat.torque = tq
            lat.derivative(toZ(w), f)
            out[0] = f[3]; out[1] = f[4]
            out[2] = f[6] - u * f[2]          // v_quer = Ẏ − u ψ (bei ψ = 0)
            out[3] = f[7]; out[4] = f[8]; out[5] = f[9]; out[6] = f[10]; out[7] = f[11]
        }
        val fp = DoubleArray(n); val fm = DoubleArray(n)
        for (j in 0 until n) {
            val h = if (j < 2) 1e-6 else if (j < 6) 1e-5 else 1e-2
            val wp = DoubleArray(n); wp[j] = h
            val wm = DoubleArray(n); wm[j] = -h
            wDot(wp, 0.0, fp); wDot(wm, 0.0, fm)
            for (i in 0 until n) a[i][j] = (fp[i] - fm[i]) / (2 * h)
        }
        wDot(DoubleArray(n), 1.0, fp); wDot(DoubleArray(n), -1.0, fm)
        for (i in 0 until n) b[i] = (fp[i] - fm[i]) / 2
        lat.torque = 0.0
        a[n][0] = 1.0     // Integral der Schräglagen-Abweichung
        // Gewichte: Schräglage ±0,05 rad, Integral ±0,05 rad·s, Lenkmoment ±40 Nm
        val q = DoubleArray(n + 1)
        q[0] = 1 / sPhi / sPhi; q[4] = 1 / sRate / sRate; q[1] = 1 / 0.2 / 0.2; q[5] = 1 / 5.0 / 5.0; q[n] = 1 / sInt / sInt
        val r = 1 / sTq / sTq
        val kk = Lqr.discrete(a, b, q, r, 0.005)
        kk.copyInto(k)
    }

    /** Lenkmoment (Nm) für die Soll-Schräglage; Eingriffe des Fahrers sind auf ±100 Nm begrenzt. */
    fun torque(lat: Lateral, phiRef: Double, phiRefDot: Double, dt: Double): Double {
        val psi = lat.q[2]
        val vq = -lat.qd[0] * sin(psi) + lat.qd[1] * cos(psi)
        val e = lat.q[3] - phiRef
        // Sollwerte der stationären Kurvenfahrt: Gierrate und Seitenkräfte passend zur Soll-Schräglage
        val tn = kotlin.math.tan(phiRef)
        val u = max(abs(lat.uRef), 1.0)
        val w = doubleArrayOf(
            e, lat.q[4], vq, lat.qd[2] + G * tn / u, lat.qd[3] - phiRefDot, lat.qd[4],
            lat.fyF + lat.nF * tn, lat.fyR + lat.nR * tn, integ
        )
        var t = 0.0
        for (i in 0 until 9) t -= k[i] * w[i]
        // Integral nur nachführen, solange der Sollwert steht und der Fahrer nicht am Anschlag lenkt (kein Aufwickeln)
        val saturated = abs(t) >= 100.0
        if (abs(phiRefDot) < 1e-3 && !saturated) integ = (integ + e * dt).coerceIn(-0.5, 0.5)
        return t.coerceIn(-100.0, 100.0)
    }
}

/** Zeitdiskreter LQR über die Riccati-Iteration; Diskretisierung exakt über die Matrix-Exponentialfunktion. */
object Lqr {
    fun discrete(a: Array<DoubleArray>, b: DoubleArray, q: DoubleArray, r: Double, t: Double): DoubleArray {
        val n = a.size
        // [[A, B], [0, 0]]·T → exp liefert A_d und B_d
        val m = Array(n + 1) { i -> DoubleArray(n + 1) { j -> if (i < n && j < n) a[i][j] * t else if (i < n && j == n) b[i] * t else 0.0 } }
        val e = expm(m)
        val ad = Array(n) { i -> DoubleArray(n) { j -> e[i][j] } }
        val bd = DoubleArray(n) { e[it][n] }
        var p = Array(n) { i -> DoubleArray(n) { j -> if (i == j) q[i] else 0.0 } }
        val kOut = DoubleArray(n)
        for (it in 0 until 20000) {
            // K = (R + BᵀPB)⁻¹ BᵀPA
            val pb = DoubleArray(n) { i -> (0 until n).sumOf { j -> p[i][j] * bd[j] } }
            val s = r + (0 until n).sumOf { bd[it] * pb[it] }
            val pa = mul(p, ad)
            val bpa = DoubleArray(n) { j -> (0 until n).sumOf { i -> bd[i] * pa[i][j] } }
            val kNew = DoubleArray(n) { bpa[it] / s }
            // P = Q + Aᵀ P A − Aᵀ P B K
            val apa = mul(transpose(ad), pa)
            val pn = Array(n) { i -> DoubleArray(n) { j -> (if (i == j) q[i] else 0.0) + apa[i][j] - (0 until n).sumOf { l -> ad[l][i] * pb[l] } * kNew[j] } }
            var diff = 0.0; var norm = 1e-12
            for (i in 0 until n) for (j in 0 until n) { diff = max(diff, abs(pn[i][j] - p[i][j])); norm = max(norm, abs(pn[i][j])) }
            p = pn
            kNew.copyInto(kOut)
            if (diff / norm < 1e-10) break
        }
        return kOut
    }

    private fun mul(x: Array<DoubleArray>, y: Array<DoubleArray>): Array<DoubleArray> {
        val n = x.size; val m = y[0].size; val k = y.size
        return Array(n) { i -> DoubleArray(m) { j -> var s = 0.0; for (l in 0 until k) s += x[i][l] * y[l][j]; s } }
    }

    private fun transpose(x: Array<DoubleArray>) = Array(x[0].size) { i -> DoubleArray(x.size) { j -> x[j][i] } }

    /** Matrix-Exponentialfunktion (Skalieren und Quadrieren, Taylor-Reihe 14. Ordnung). */
    fun expm(m0: Array<DoubleArray>): Array<DoubleArray> {
        val n = m0.size
        var norm = 0.0
        for (i in 0 until n) norm = max(norm, m0[i].sumOf { abs(it) })
        var sq = 0
        while (norm > 0.5) { norm /= 2; sq++ }
        val sc = Math.pow(2.0, -sq.toDouble())
        val m = Array(n) { i -> DoubleArray(n) { j -> m0[i][j] * sc } }
        var res = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        var term = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        for (k in 1..14) {
            term = mul(term, m)
            for (i in 0 until n) for (j in 0 until n) term[i][j] /= k.toDouble()
            for (i in 0 until n) for (j in 0 until n) res[i][j] += term[i][j]
        }
        repeat(sq) { res = mul(res, res) }
        return res
    }
}
