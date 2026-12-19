package de.k7labor.fahrwerk.physics

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign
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
    val c1x: Double, val c1z: Double,        // Schwerpunkt Rahmen (Maschine, Beine und Becken des Fahrers, Schwinge)
    val c2x: Double, val c2z: Double,        // Schwerpunkt Lenkung (Gabel, Lenker, Bremsen ohne Rad)
    val m1: Double,
    val i1: DoubleArray,                     // Trägheit Rahmen um den Schwerpunkt: Ixx, Iyy, Izz, Ixz
    val twX: Double, val twZ: Double,        // Punkt auf der Achse der Rahmenverwindung (senkrecht zur Lenkachse)
    val hipX: Double, val hipZ: Double,      // Hüftgelenk des Fahrers
    val torsoX: Double, val torsoZ: Double,  // Oberkörper-Schwerpunkt relativ zur Hüfte
    val mTorso: Double,                      // Oberkörper (62 % der Fahrermasse)
    val mLower: Double,                      // Beine und Becken: rutschen beim Hanging-off mit dem Gesäß nach innen
    val kTorso: Double, val cTorso: Double   // Hüfte: Nm/rad und Nms/rad
) {
    /** Masse der Lenkung (obere Teile + Gleitrohre/Sättel ohne Rad). */
    val m2: Double get() = K7.M_STEER_UPPER + (K7.M_UNSPRUNG_F - K7.M_WHEEL_F)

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
            // Fahrer: Hüfte und Oberkörper-Schwerpunkt (körperfest, wie das ebene Modell sie trägt)
            val rider = max(v.st.rider, 0.0)
            val mT = rider * K7.TORSO_SHARE
            fun wx(px: Double, pz: Double) = sim.q[0] + (px - v.pivotX) * c - (pz - v.pivotZ) * s
            fun wz(px: Double, pz: Double) = sim.q[1] + (px - v.pivotX) * s + (pz - v.pivotZ) * c
            val hx = wx(K7.HIP_PT[0], K7.HIP_PT[1]); val hz = wz(K7.HIP_PT[0], K7.HIP_PT[1])
            val tx = wx(K7.TORSO_PT[0], K7.TORSO_PT[1]); val tz = wz(K7.TORSO_PT[0], K7.TORSO_PT[1])
            // Rahmen = gefederte Masse ohne obere Lenkung + Schwinge, dann ohne Oberkörper
            val gx = sim.q[0] + c * v.cgX - s * v.cgZ; val gz = sim.q[1] + s * v.cgX + c * v.cgZ
            val sax = (sim.q[0] + sim.prX) / 2; val saz = (sim.q[1] + sim.prZ) / 2
            val mAll = v.mS - mUp + v.mSa
            val cax = (v.mS * gx - mUp * upX + v.mSa * sax) / mAll
            val caz = (v.mS * gz - mUp * upZ + v.mSa * saz) / mAll
            val m1 = mAll - mT
            val c1x = (mAll * cax - mT * tx) / m1
            val c1z = (mAll * caz - mT * tz) / m1
            // Rollen und Gieren: Trägheitsradien gelten für alles zusammen; Oberkörper herausrechnen
            val kt2 = K7.TORSO_GYR * K7.TORSO_GYR
            val ixx = max(mAll * K7.K_ROLL * K7.K_ROLL - m1 * (c1z - caz) * (c1z - caz) - mT * ((tz - caz) * (tz - caz) + kt2),
                0.4 * m1 * K7.K_ROLL * K7.K_ROLL)
            val izz = max(mAll * K7.K_YAW * K7.K_YAW - m1 * (c1x - cax) * (c1x - cax) - mT * ((tx - cax) * (tx - cax) + kt2),
                0.4 * m1 * K7.K_YAW * K7.K_YAW)
            val iyy = v.iS + v.iSa
            val ixz = m1 * K7.K_XZ * K7.K_XZ   // Tensor-Element −∫xz dm > 0: Fahrer hinten oben, Motor vorn unten
            // Achse der Rahmenverwindung: senkrecht zur Lenkachse, schneidet sie in TWIST_H über der Straße
            val d = (sim.roadR + K7.TWIST_H - sz) / uz
            val twx = sx + ux * d; val twz = sz + uz * d
            val share = rider / K7.REF_RIDER
            return PlaneGeo(
                sim.prZ - sim.roadR, sim.pfZ - sim.roadF,
                sim.pfX - ox, sim.pfZ - oz, sx - ox, sz - oz, ux, uz,
                c1x - ox, c1z - oz, c2x - ox, c2z - oz, m1, doubleArrayOf(ixx, iyy, izz, ixz),
                twx - ox, twz - oz, hx - ox, hz - oz, tx - hx, tz - hz,
                mT, rider - mT, K7.TORSO_K * share, K7.TORSO_C * share
            )
        }
    }
}

/** Seitenkraft-Reifen (Magic Formula für Motorradreifen, Schräglauf + Sturz). */
object LatTyre {
    /**
     * Seitenkraft je Normalkraft (stationär). alpha > 0 drückt nach links, gamma > 0 = nach rechts geneigt.
     * corn = Schräglaufsteifigkeit relativ zum Bezug (Warmdruck).
     */
    fun fy(front: Boolean, alpha: Double, gamma: Double, d: Double, corn: Double = 1.0): Double {
        val b = (if (front) K7.LAT_B_F else K7.LAT_B_R) * corn
        val bg = if (front) K7.CAMB_B_F else K7.CAMB_B_R
        val x = K7.LAT_C * atan(b * alpha) - K7.CAMB_C * atan(bg * gamma)
        return d * sin(x.coerceIn(-Math.PI / 2, Math.PI / 2))
    }

    /** Rückstellmoment (Nm) um die Hochachse aus dem Schräglaufanteil; mehr Luftdruck verkürzt den Reifennachlauf. */
    fun mz(front: Boolean, alpha: Double, n: Double, corn: Double = 1.0): Double {
        val t = K7.PNEU_TRAIL * (if (front) 1.0 else 1.2) / corn
        val ca = (if (front) K7.LAT_B_F else K7.LAT_B_R) * K7.LAT_C * corn
        return -t * n * ca * alpha / (1 + (alpha / 0.08) * (alpha / 0.08))
    }
}

/**
 * Räumliches Modell für Kurvenfahrt, Pendeln und Lenkerschlagen.
 *
 * Koordinaten q: 0 = X, 1 = Y (Aufstandspunkt hinten, m), 2 = Gieren ψ, 3 = Rollen φ (+ = nach rechts),
 * 4 = Lenkwinkel δ (+ = nach links, um die Lenkachse), 5 = Rahmenverwindung (um eine Achse senkrecht zur
 * Lenkachse), 6 = Oberkörper des Fahrers gegenüber dem Rahmen (Rollen um die Hüfte),
 * 7/8 = Drehwinkel Hinter-/Vorderrad (vorgegeben).
 * Fünf Körper: Rahmen mit Beinen und Becken des Fahrers, Lenkung, Hinterrad, Vorderrad, Oberkörper,
 * jeweils mit voller Trägheit; Kreiselkräfte der Räder ergeben sich daraus. Die Reifen sind Tori
 * (Kronenradius), das Vorderrad berührt die Straße immer: Dafür nickt der Rahmen um einen kleinen Zusatzwinkel μ.
 * Rahmen und Fahrer nach Sharp, Evangelou, Limebeer 2004 (Modell einer GSX-R 1000).
 * Die Bewegungsgleichungen entstehen numerisch aus der Kinematik (virtuelle Leistung):
 * M(q) q̈ = Q − Σ (Jᵀ m a_bias + Jwᵀ (I ω̇_bias + ω × I ω)).
 */
class Lateral(geo0: PlaneGeo, var damperC: Double = K7.STEER_DAMP) {
    var geo: PlaneGeo = geo0
        private set
    val q = DoubleArray(NQ)
    val qd = DoubleArray(NQ)
    var fyF = 0.0
    var fyR = 0.0
    var mu = 0.0        // Zusatz-Nickwinkel aus dem Kontakt vorn

    // Eingänge
    var nF = 0.0; var nR = 0.0           // Normalkräfte senkrecht (N)
    var fxF = 0.0; var fxR = 0.0         // Längskräfte aus dem ebenen Modell
    var muRoad = 1.0
    var gripF = 1.0; var gripR = 1.0
    var cornF = 1.0; var cornR = 1.0     // Schräglaufsteifigkeit relativ zum Bezug (Luftdruck)
    var uRef = 0.0                        // Fahrgeschwindigkeit (m/s)
    var torque = 0.0                      // Lenkmoment des Fahrers (Nm, + = nach links)
    var hipShift = 0.0                    // Gesäß nach links (m, + = links) beim Hanging-off
    var torsoRef = 0.0                    // Soll-Neigung des Oberkörpers gegenüber dem Rahmen (rad)

    // Ausgänge
    var alphaF = 0.0; var alphaR = 0.0
    var gammaF = 0.0; var gammaR = 0.0
    var useF = 0.0; var useR = 0.0        // Ausnutzung der Haftung (0–1)
    var latUseF = 0.0; var latUseR = 0.0  // davon die Seitenkraft allein (für die Reibungsellipse im ebenen Modell)
    var latAcc = 0.0
    var yawRate = 0.0

    // ---- Kinematik ----
    private class Kin {
        val p = Array(NB) { DoubleArray(3) }
        val r = Array(NB) { DoubleArray(9) }
        val cF = DoubleArray(3)
        var mu = 0.0
    }

    private val k0 = Kin(); private val kp = Kin(); private val km = Kin()
    private val kA = Kin(); private val kB = Kin()
    private val tq = DoubleArray(NQ)

    private val rl = DoubleArray(9); private val ry = DoubleArray(9); private val rfr = DoubleArray(9)
    private val rs = DoubleArray(9); private val rt = DoubleArray(9); private val rts = DoubleArray(9)
    private val r2 = DoubleArray(9); private val rx = DoubleArray(9)
    private val axle = DoubleArray(3); private val v3 = DoubleArray(3)

    /** Punkt der Lenkung (Ebenen-Koordinaten) nach Lenkeinschlag und Rahmenverwindung, dann in die Welt. */
    private fun steerPoint(x: Double, z: Double, out: DoubleArray) {
        val g = geo
        // Lenkung um die Lenkachse durch S
        val dx = x - g.sx; val dz = z - g.sz
        val px = rs[0] * dx + rs[2] * dz + g.sx
        val py = rs[3] * dx + rs[5] * dz
        val pz = rs[6] * dx + rs[8] * dz + g.sz
        // Verwindung um die Achse durch den Punkt T
        val ex = px - g.twX; val ez = pz - g.twZ
        apply(rfr, rt[0] * ex + rt[1] * py + rt[2] * ez + g.twX, rt[3] * ex + rt[4] * py + rt[5] * ez,
            rt[6] * ex + rt[7] * py + rt[8] * ez + g.twZ, out, axle)
    }

    /** Vorderachse und Aufstandspunkt vorn für Zusatznicken mu; gibt die Höhe des Aufstandspunkts zurück. */
    private fun frontContact(q: DoubleArray, mu: Double, out: Kin): Double {
        val g = geo
        rotZX(q[2], q[3], rl)
        rotY(mu, ry)
        mul(rl, ry, rfr)
        rotAxis(g.ux, g.uz, q[4], rs)
        rotAxis(g.uz, -g.ux, q[5], rt)
        mul(rt, rs, rts)
        mul(rfr, rts, r2)
        // Hinterachse
        apply(rl, 0.0, 0.0, g.rr - K7.CROWN_R, axle)
        axle[0] += q[0]; axle[1] += q[1]; axle[2] += K7.CROWN_R
        steerPoint(g.fx, g.fz, out.p[3])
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
        // Rahmen: Beine und Becken rutschen mit dem Gesäß nach innen
        apply(rfr, g.c1x, g.mLower * hipShift / g.m1, g.c1z, out.p[0], axle)
        rfr.copyInto(out.r[0])
        // Lenkung
        steerPoint(g.c2x, g.c2z, out.p[1])
        r2.copyInto(out.r[1])
        // Hinterrad
        axle.copyInto(out.p[2])
        rotY(q[7], ry); mul(rfr, ry, out.r[2])
        // Vorderrad (Lage schon in frontContact)
        rotY(q[8], ry); mul(r2, ry, out.r[3])
        // Oberkörper: rollt um die Hüfte (Achse längs)
        val c = cos(q[6]); val s = sin(q[6])
        rx[0] = 1.0; rx[1] = 0.0; rx[2] = 0.0
        rx[3] = 0.0; rx[4] = c; rx[5] = -s
        rx[6] = 0.0; rx[7] = s; rx[8] = c
        mul(rfr, rx, out.r[4])
        apply(rx, g.torsoX, 0.0, g.torsoZ, v3)
        apply(rfr, g.hipX + v3[0], hipShift + v3[1], g.hipZ + v3[2], out.p[4], axle)
    }

    // ---- Dynamik ----
    private val mass = DoubleArray(NB)
    private val iBody = Array(NB) { DoubleArray(9) }   // Trägheit in Körperachsen
    private val jv = Array(NB) { Array(3) { DoubleArray(NQ) } }
    private val jw = Array(NB) { Array(3) { DoubleArray(NQ) } }
    private val av = Array(NB) { DoubleArray(3) }
    private val aw = Array(NB) { DoubleArray(3) }
    private val om = Array(NB) { DoubleArray(3) }
    private val iw = Array(NB) { DoubleArray(9) }      // Trägheit in Weltachsen
    val mm = Array(NF) { DoubleArray(NF) }
    val rhs = DoubleArray(NF)
    val qdd = DoubleArray(NF)

    private fun setupBodies() {
        val g = geo
        mass[0] = g.m1; mass[1] = g.m2; mass[2] = K7.M_WHEEL_R; mass[3] = K7.M_WHEEL_F; mass[4] = max(g.mTorso, 1e-3)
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
        // Oberkörper: Trägheitsradius 0,17 m, um die Hochachse schlanker
        val it4 = mass[4] * K7.TORSO_GYR * K7.TORSO_GYR
        iBody[4].fill(0.0); iBody[4][0] = it4; iBody[4][4] = it4; iBody[4][8] = it4 * 0.7
    }

    init { setupBodies() }

    fun updateGeo(g: PlaneGeo) { geo = g; setupBodies() }

    private val dr = DoubleArray(9)
    private val tmp = DoubleArray(9)
    private val wTmp = DoubleArray(3)
    private val wA = Array(NB) { DoubleArray(3) }
    private val wB = Array(NB) { DoubleArray(3) }

    /** Winkelgeschwindigkeiten auf der Bahn q + t·q̇ bei t = tau. */
    private fun omegaAt(tau: Double, out: Array<DoubleArray>) {
        val e = 1e-6
        for (i in 0 until NQ) tq[i] = q[i] + (tau + e) * qd[i]
        kin(tq, kA, k0.mu)
        for (i in 0 until NQ) tq[i] = q[i] + (tau - e) * qd[i]
        kin(tq, kB, k0.mu)
        for (b in 0 until NB) {
            for (j in 0 until 9) dr[j] = (kA.r[b][j] - kB.r[b][j]) / (2 * e)
            // R in der Mitte: Mittelwert reicht für die Projektion (Fehler O(e²))
            for (j in 0 until 9) tmp[j] = 0.5 * (kA.r[b][j] + kB.r[b][j])
            vee(dr, tmp, out[b])
        }
    }

    private val ia = DoubleArray(3); private val iom = DoubleArray(3); private val gyro = DoubleArray(3)
    private val cpt = DoubleArray(3)

    /** Baut Massenmatrix und rechte Seite für die freien Koordinaten 0–6 und löst nach q̈. */
    fun accelerations() {
        kin(q, k0, mu)
        mu = k0.mu
        val h = 1e-6
        // Jacobi-Matrizen (Spalten 0–6 numerisch, Raddrehung analytisch)
        for (i in 0 until NF) {
            q.copyInto(tq); tq[i] += h; kin(tq, kp, mu)
            q.copyInto(tq); tq[i] -= h; kin(tq, km, mu)
            for (b in 0 until NB) {
                for (c in 0 until 3) jv[b][c][i] = (kp.p[b][c] - km.p[b][c]) / (2 * h)
                for (j in 0 until 9) dr[j] = (kp.r[b][j] - km.r[b][j]) / (2 * h)
                vee(dr, k0.r[b], wTmp)
                for (c in 0 until 3) jw[b][c][i] = wTmp[c]
            }
        }
        for (b in 0 until NB) for (c in 0 until 3) { jv[b][c][7] = 0.0; jv[b][c][8] = 0.0; jw[b][c][7] = 0.0; jw[b][c][8] = 0.0 }
        // Raddrehung um die eigene Achse (zweite Spalte der Lagematrix)
        for (c in 0 until 3) { jw[2][c][7] = k0.r[2][c * 3 + 1]; jw[3][c][8] = k0.r[3][c * 3 + 1] }

        // Beschleunigungsanteil bei q̈ = 0 (Zentripetal-, Coriolis- und Kreiselterme)
        val tau = 1e-3
        for (i in 0 until NQ) tq[i] = q[i] + tau * qd[i]
        kin(tq, kp, mu)
        for (i in 0 until NQ) tq[i] = q[i] - tau * qd[i]
        kin(tq, km, mu)
        for (b in 0 until NB) for (c in 0 until 3) av[b][c] = (kp.p[b][c] - 2 * k0.p[b][c] + km.p[b][c]) / (tau * tau)
        omegaAt(tau, wA)
        omegaAt(-tau, wB)
        for (b in 0 until NB) for (c in 0 until 3) aw[b][c] = (wA[b][c] - wB[b][c]) / (2 * tau)
        for (b in 0 until NB) {
            for (c in 0 until 3) { var s = 0.0; for (i in 0 until NQ) s += jw[b][c][i] * qd[i]; om[b][c] = s }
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
        for (b in 0 until NB) {
            val m = mass[b]; val iwb = iw[b]
            for (i in 0 until 3) {
                ia[i] = iwb[i * 3] * aw[b][0] + iwb[i * 3 + 1] * aw[b][1] + iwb[i * 3 + 2] * aw[b][2]
                iom[i] = iwb[i * 3] * om[b][0] + iwb[i * 3 + 1] * om[b][1] + iwb[i * 3 + 2] * om[b][2]
            }
            gyro[0] = om[b][1] * iom[2] - om[b][2] * iom[1]
            gyro[1] = om[b][2] * iom[0] - om[b][0] * iom[2]
            gyro[2] = om[b][0] * iom[1] - om[b][1] * iom[0]
            for (i in 0 until NF) {
                for (j in 0 until NF) {
                    var s = 0.0
                    for (c in 0 until 3) s += m * jv[b][c][i] * jv[b][c][j]
                    for (c in 0 until 3) for (d in 0 until 3) s += jw[b][c][i] * iwb[c * 3 + d] * jw[b][d][j]
                    mm[i][j] += s
                }
                var f = 0.0
                for (c in 0 until 3) f -= jv[b][c][i] * m * av[b][c]
                for (c in 0 until 3) f -= (ia[c] + gyro[c]) * jw[b][c][i]
                rhs[i] += f - jv[b][2][i] * m * G   // Schwerkraft
            }
        }
        tyreForces()
        // Lenkungsdämpfer mit Überdruckventil und Fahrer
        val w = abs(qd[4])
        var damp = if (w <= K7.STEER_BLOWOFF) damperC * w else damperC * (K7.STEER_BLOWOFF + (w - K7.STEER_BLOWOFF) * K7.STEER_BLOWOFF_SLOPE)
        if (qd[4] < 0) damp = -damp
        rhs[4] += torque - damp
        // Lenkanschlag: steifer, gedämpfter Gummipuffer ab ±STEER_LOCK
        val over = abs(q[4]) - K7.STEER_LOCK
        if (over > 0) rhs[4] -= K7.LOCK_C * qd[4] + K7.LOCK_K * over * sign(q[4])
        // Rahmenverwindung: Drehfeder und Dämpfer
        rhs[5] -= K7.TWIST_C * qd[5] + K7.TWIST_K * q[5]
        // Oberkörper: Hüfte als Feder und Dämpfer zur Soll-Neigung
        rhs[6] -= geo.cTorso * qd[6] + geo.kTorso * (q[6] - torsoRef)
        Sim.solveSmall(mm, rhs, qdd)
    }

    /** Kraft und Moment am Aufstandspunkt eines Rades (Punkt fest mit dem Rad-Träger verbunden). */
    private fun addContact(b: Int, px: Double, py: Double, pz: Double, fx: Double, fy: Double, fz: Double, mz: Double) {
        val rx = px - k0.p[b][0]; val ry = py - k0.p[b][1]; val rz = pz - k0.p[b][2]
        for (i in 0 until NF) {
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
        for (i in 0 until NF) {
            val wx = jw[b][0][i]; val wy = jw[b][1][i]; val wz = jw[b][2][i]
            out[0] += (jv[b][0][i] + (wy * rz - wz * ry)) * qd[i]
            out[1] += (jv[b][1][i] + (wz * rx - wx * rz)) * qd[i]
            out[2] += (jv[b][2][i] + (wx * ry - wy * rx)) * qd[i]
        }
    }

    private val ssF = DoubleArray(2); private val ssR = DoubleArray(2)

    private fun tyreForces() {
        for (front in booleanArrayOf(false, true)) {
            val b = if (front) 3 else 2
            val rot = k0.r[b]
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
            val corn = if (front) cornF else cornR
            // Reibungsellipse: was die Längskraft braucht, fehlt seitlich
            val dLat = sqrt(max(dMax * dMax - (fx / max(n, 1.0)).let { it * it }, (0.15 * dMax) * (0.15 * dMax)))
            val ss = LatTyre.fy(front, alpha, gamma, dLat, corn) * n
            val mz = LatTyre.mz(front, alpha, n, corn)
            val fy = if (front) fyF else fyR
            // Ausnutzung der Haftung; ein entlastetes Rad (über eine Welle) gilt als rutschend, höchstens 1
            val cap = max(dMax * n, 1.0)
            val use = (hypot(fy, fx) / cap).coerceAtMost(1.0)
            val lat = (abs(fy) / cap).coerceAtMost(1.0)
            if (front) { ssF[0] = ss; alphaF = alpha; gammaF = gamma; useF = use; latUseF = lat }
            else { ssR[0] = ss; alphaR = alpha; gammaR = gamma; useR = use; latUseR = lat }
            // Längskraft aus dem ebenen Modell, dazu ein Regler, der das Tempo mit dem ebenen Modell abgleicht
            var fl = fx
            if (!front) fl += K7.LAT_SPEED_K * (geo.m1 + geo.m2 + K7.M_WHEEL_F + K7.M_WHEEL_R + geo.mTorso) * (uRef - vl)
            addContact(b, px, py, 0.0, fl * tx + fy * lx, fl * ty + fy * ly, n, mz)
        }
    }

    /** Ein Zeitschritt (semi-implizites Euler-Verfahren) inklusive Einlaufverhalten der Seitenkräfte. */
    fun step(dt: Double) {
        qd[7] = uRef / geo.rr
        qd[8] = uRef / geo.rf
        accelerations()
        for (i in 0 until NF) { qd[i] += qdd[i] * dt; q[i] += qd[i] * dt }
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

    // ---- Linearisierung für Eigenformen und Regler ----

    /** Zustandsableitung für z = [q0..6, q̇0..6, FyF, FyR]. */
    fun derivative(z: DoubleArray, out: DoubleArray) {
        for (i in 0 until NF) { q[i] = z[i]; qd[i] = z[NF + i] }
        q[7] = 0.0; q[8] = 0.0
        qd[7] = uRef / geo.rr; qd[8] = uRef / geo.rf
        fyF = z[2 * NF]; fyR = z[2 * NF + 1]
        accelerations()
        for (i in 0 until NF) { out[i] = z[NF + i]; out[NF + i] = qdd[i] }
        val u = max(abs(uRef), 1.0)
        out[2 * NF] = u / K7.RELAX_LAT_F * (ssF[0] - fyF)
        out[2 * NF + 1] = u / K7.RELAX_LAT_R * (ssR[0] - fyR)
    }

    companion object {
        const val NQ = 9      // Koordinaten inkl. Raddrehungen
        const val NF = 7      // frei
        const val NB = 5      // Körper
        const val NZ = 2 * NF + 2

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

        /** W = dR · Rᵀ (schiefsymmetrisch), ω = (W32, W13, W21). */
        private fun vee(dr: DoubleArray, r: DoubleArray, out: DoubleArray) {
            fun w(i: Int, j: Int) = dr[i * 3] * r[j * 3] + dr[i * 3 + 1] * r[j * 3 + 1] + dr[i * 3 + 2] * r[j * 3 + 2]
            out[0] = 0.5 * (w(2, 1) - w(1, 2))
            out[1] = 0.5 * (w(0, 2) - w(2, 0))
            out[2] = 0.5 * (w(1, 0) - w(0, 1))
        }
    }
}

/** Eigenform Pendeln oder Lenkerschlagen bei einem Tempo. */
data class Mode(val freqHz: Double, val damping: Double, val re: Double)

data class Stability(val speeds: DoubleArray, val weave: List<Mode?>, val wobble: List<Mode?>, val capsize: List<Double?>)

object StabilityAnalysis {
    val SPEEDS_KMH = DoubleArray(28) { 20.0 + it * 10.0 }   // 20–290 km/h

    /** Reduzierter Zustand: X und Y kommen in den Gleichungen nicht vor (ohne Bedeutung für die Stabilität). */
    private val KEEP: IntArray = ((2 until Lateral.NF) + (Lateral.NF until 2 * Lateral.NF) + listOf(2 * Lateral.NF, 2 * Lateral.NF + 1)).toIntArray()

    /** Eigenwert mit Form: Beträge von Lenkung, Rollen, Verwindung, Oberkörper, Gieren (normiert). */
    private class Cand(val m: Mode, val shape: DoubleArray)

    /** Verwindungsform: Rahmen verwindet sich stärker als die halbe Lenkbewegung, über 12 Hz. */
    private fun isTwist(c: Cand) = c.shape[2] > c.shape[0] * 0.5 && c.m.freqHz > 12.0

    /** Verhältnis Gieren + Lenken zu Oberkörper: klein = Form des Fahrer-Oberkörpers. */
    private fun riderRatio(c: Cand) = (c.shape[4] + c.shape[0]) / max(c.shape[3], 1e-12)

    /** Lineare Stabilität bei Geradeausfahrt (frei, ohne Fahrerhände, mit oder ohne Lenkungsdämpfer). */
    fun run(st: Setup, withDamper: Boolean = true, cal: Calibration = Physics.calibration, cancelled: () -> Boolean = { false }): Stability {
        val sim = Physics.staticState(st, cal)
        val geo = PlaneGeo.from(sim)
        val nF = sim.fzF; val nR = sim.fzR
        val speeds = ArrayList<Double>()
        val weave = ArrayList<Mode?>(); val wobble = ArrayList<Mode?>(); val capsize = ArrayList<Double?>()
        for (vk in SPEEDS_KMH) {
            if (cancelled()) break
            val u = vk / 3.6
            val lat = Lateral(geo, if (withDamper) K7.steerDamping(u) else 0.0)
            lat.nF = nF; lat.nR = nR; lat.muRoad = st.profile.mu; lat.uRef = u
            lat.cornF = corneringStiffnessFactor(true, st.pF, K7.T_STOCK)
            lat.cornR = corneringStiffnessFactor(false, st.pR, K7.T_STOCK)
            val modes = modes(lat)
            speeds += vk
            weave += modes.first; wobble += modes.second; capsize += modes.third
        }
        return Stability(speeds.toDoubleArray(), weave, wobble, capsize)
    }

    /** Eigenwerte und -formen der linearisierten Gleichungen; Zuordnung über Frequenzband, Dämpfung und Form. */
    fun modes(lat: Lateral): Triple<Mode?, Mode?, Double?> {
        val n = Lateral.NZ
        val z0 = DoubleArray(n)
        z0[Lateral.NF] = lat.uRef
        // stationäre Seitenkräfte = 0 bei Geradeausfahrt
        val a = Array(n) { DoubleArray(n) }
        val fp = DoubleArray(n); val fm = DoubleArray(n)
        for (j in 0 until n) {
            val h = if (j < Lateral.NF) 1e-6 else if (j < 2 * Lateral.NF) 1e-5 else 1e-2
            val zp = z0.copyOf(); zp[j] += h
            val zm = z0.copyOf(); zm[j] -= h
            lat.derivative(zp, fp); lat.derivative(zm, fm)
            for (i in 0 until n) a[i][j] = (fp[i] - fm[i]) / (2 * h)
        }
        val red = Array(KEEP.size) { i -> DoubleArray(KEEP.size) { j -> a[KEEP[i]][KEEP[j]] } }
        val ev = Eigen.eigenvalues(red) ?: return Triple(null, null, null)
        val cands = ev.filter { it.second > 1e-6 }.map { (re, im) ->
            val vec = Eigen.eigenvector(red, re, im)
            // Beträge in der Reihenfolge Lenkung, Rollen, Verwindung, Oberkörper, Gieren
            val shape = if (vec == null) DoubleArray(5) { 1.0 } else DoubleArray(5) { k ->
                val idx = intArrayOf(2, 1, 3, 4, 0)[k]
                hypot(vec.first[idx], vec.second[idx])
            }
            Cand(Mode(im / (2 * Math.PI), -re / hypot(re, im), re), shape)
        }
        // Pendeln-Kandidaten 0,2–4,5 Hz ohne Verwindungsformen; die Form des Oberkörpers wird ausgeschlossen
        val weaveBand = cands.filter { it.m.freqHz in 0.2..4.5 && !isTwist(it) }
        val rider = weaveBand.minByOrNull { riderRatio(it) }?.let { if (weaveBand.size > 1 || riderRatio(it) < 0.15) it else null }
        // Lenkerschlagen: schwingende Form 4–20 Hz mit der höchsten Frequenz (ohne Verwindungsform)
        val wobble = cands.filter { it.m.freqHz in 4.0..20.0 && !isTwist(it) }.maxByOrNull { it.m.freqHz }
        // Pendeln: am schwächsten gedämpfte der übrigen Formen
        val weave = weaveBand.filter { it !== wobble && it !== rider }.minByOrNull { it.m.damping }
        // Kentern: langsamste reelle Form nahe null (positiv = fällt langsam um)
        val cap = ev.filter { abs(it.second) < 1e-6 && abs(it.first) < 3.0 && abs(it.first) > 1e-4 }.maxByOrNull { it.first }?.first
        return Triple(weave?.m, wobble?.m, cap)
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

    /**
     * Eigenvektor zu λ = re + i·im per inverser Iteration (3 Schritte) im reellen Ersatzsystem doppelter Größe.
     * Rückgabe: Real- und Imaginärteil, normiert; null, wenn das System singulär ist.
     */
    fun eigenvector(a: Array<DoubleArray>, re: Double, im: Double): Pair<DoubleArray, DoubleArray>? {
        val n = a.size
        val sr = re * (1 + 1e-9) + 1e-9
        val si = im * (1 + 1e-9)
        var x = DoubleArray(n) { 1.0 / (it + 1) }
        var y = DoubleArray(n)
        repeat(3) {
            val n2 = 2 * n
            val m = Array(n2) { DoubleArray(n2 + 1) }
            for (r in 0 until n) for (c in 0 until n) {
                val v = a[r][c] - if (r == c) sr else 0.0
                val s = if (r == c) si else 0.0
                m[r][c] = v; m[r][n + c] = s
                m[n + r][c] = -s; m[n + r][n + c] = v
            }
            for (r in 0 until n) { m[r][n2] = x[r]; m[n + r][n2] = y[r] }
            for (col in 0 until n2) {
                var piv = col
                for (r in col + 1 until n2) if (abs(m[r][col]) > abs(m[piv][col])) piv = r
                val t = m[piv]; m[piv] = m[col]; m[col] = t
                val d = m[col][col]
                if (abs(d) < 1e-300) return null
                for (r in col + 1 until n2) {
                    val f = m[r][col] / d
                    if (f == 0.0) continue
                    for (cc in col..n2) m[r][cc] -= f * m[col][cc]
                }
            }
            val sol = DoubleArray(n2)
            for (r in n2 - 1 downTo 0) {
                var s = m[r][n2]
                for (cc in r + 1 until n2) s -= m[r][cc] * sol[cc]
                sol[r] = s / m[r][r]
            }
            val norm = sqrt(sol.sumOf { it * it })
            if (norm == 0.0 || !norm.isFinite()) return null
            x = DoubleArray(n) { sol[it] / norm }
            y = DoubleArray(n) { sol[n + it] / norm }
        }
        return x to y
    }
}

/**
 * Fahrer als Regler: hält eine Soll-Schräglage über das Lenkmoment (mit Gegenlenken, wie ein echter Fahrer).
 * Ausgelegt als optimaler Zustandsregler (LQR) auf das linearisierte Modell beim jeweiligen Tempo,
 * mit Integralanteil, damit die Schräglage auch in der Kurve ohne bleibende Abweichung erreicht wird.
 * Linearisiert wird immer bei den statischen Radlasten, ohne Längskräfte und ohne Hanging-off: Ein Regler,
 * der mitten in einem Wheelie ausgelegt würde, wäre instabil. Der Zustand des Modells bleibt unverändert.
 */
class LeanController(lat: Lateral, u: Double, staticLoads: Pair<Double, Double>) {
    // Zustand w = [φ, δ, Verwindung, Oberkörper, v_quer, ψ̇, φ̇, δ̇, Verwindung˙, Oberkörper˙, FyF, FyR, ∫(φ − φ_soll)]
    val k = DoubleArray(N + 1)
    var integ = 0.0

    init {
        // Zustand des Modells sichern
        val qS = lat.q.copyOf(); val qdS = lat.qd.copyOf()
        val sFxF = lat.fxF; val sFxR = lat.fxR; val sMu = lat.mu; val sTq = lat.torque; val sU = lat.uRef
        val sHip = lat.hipShift; val sTorso = lat.torsoRef
        val sNF = lat.nF; val sNR = lat.nR; val sFyF = lat.fyF; val sFyR = lat.fyR; val sDamp = lat.damperC
        lat.uRef = u; lat.hipShift = 0.0; lat.torsoRef = 0.0
        lat.nF = staticLoads.first; lat.nR = staticLoads.second
        lat.fyF = 0.0; lat.fyR = 0.0; lat.fxF = 0.0; lat.fxR = 0.0
        lat.damperC = K7.steerDamping(u)

        val a = Array(N + 1) { DoubleArray(N + 1) }
        val b = DoubleArray(N + 1)
        val z0 = DoubleArray(Lateral.NZ); z0[Lateral.NF] = u
        val f = DoubleArray(Lateral.NZ)
        fun wDot(w: DoubleArray, tq: Double, out: DoubleArray) {
            lat.torque = tq
            val z = z0.copyOf()
            for (i in 0 until 4) z[3 + i] = w[i]                 // φ, δ, Verwindung, Oberkörper
            z[Lateral.NF + 1] = w[4]                               // Ẏ
            for (i in 0 until 5) z[Lateral.NF + 2 + i] = w[5 + i]  // ψ̇, φ̇, δ̇, …
            z[2 * Lateral.NF] = w[10]; z[2 * Lateral.NF + 1] = w[11]
            lat.derivative(z, f)
            for (i in 0 until 4) out[i] = f[3 + i]
            out[4] = f[Lateral.NF + 1] - u * f[2]                  // v_quer = Ẏ − u ψ (bei ψ = 0)
            for (i in 0 until 5) out[5 + i] = f[Lateral.NF + 2 + i]
            out[10] = f[2 * Lateral.NF]; out[11] = f[2 * Lateral.NF + 1]
        }
        val fp = DoubleArray(N); val fm = DoubleArray(N)
        for (j in 0 until N) {
            val h = if (j < 4) 1e-6 else if (j < 10) 1e-5 else 1e-2
            val wp = DoubleArray(N); wp[j] = h
            val wm = DoubleArray(N); wm[j] = -h
            wDot(wp, 0.0, fp); wDot(wm, 0.0, fm)
            for (i in 0 until N) a[i][j] = (fp[i] - fm[i]) / (2 * h)
        }
        wDot(DoubleArray(N), 1.0, fp); wDot(DoubleArray(N), -1.0, fm)
        for (i in 0 until N) b[i] = (fp[i] - fm[i]) / 2

        // Zustand wiederherstellen
        qS.copyInto(lat.q); qdS.copyInto(lat.qd)
        lat.fxF = sFxF; lat.fxR = sFxR; lat.mu = sMu; lat.torque = sTq; lat.uRef = sU
        lat.hipShift = sHip; lat.torsoRef = sTorso
        lat.nF = sNF; lat.nR = sNR; lat.fyF = sFyF; lat.fyR = sFyR; lat.damperC = sDamp

        a[N][0] = 1.0     // Integral der Schräglagen-Abweichung
        // Gewichte: Schräglage ±0,05 rad, Lenkwinkel ±0,2 rad, Rollrate ±0,5 rad/s, Lenkrate ±5 rad/s, Integral ±0,05 rad·s, Lenkmoment ±40 Nm
        val q = DoubleArray(N + 1)
        q[0] = 1 / 0.05 / 0.05; q[1] = 1 / 0.2 / 0.2; q[6] = 1 / 0.5 / 0.5; q[7] = 1 / 5.0 / 5.0; q[N] = 1 / 0.05 / 0.05
        val r = 1 / 40.0 / 40.0
        Lqr.discrete(a, b, q, r, 0.005).copyInto(k)
    }

    /**
     * Lenkmoment (Nm) für die Soll-Schräglage; Eingriffe des Fahrers sind auf ±100 Nm begrenzt.
     * leanOffset: um so viel liegt der Gesamtschwerpunkt durch Hanging-off weiter innen (rad);
     * Gierrate und Seitenkräfte der stationären Kurve folgen der Schräglage plus diesem Versatz.
     */
    fun torque(lat: Lateral, phiRef: Double, phiRefDot: Double, leanOffset: Double, dt: Double): Double {
        val psi = lat.q[2]
        val vq = -lat.qd[0] * sin(psi) + lat.qd[1] * cos(psi)
        val e = lat.q[3] - phiRef
        val tn = kotlin.math.tan(phiRef + leanOffset)
        val u = max(abs(lat.uRef), 1.0)
        val w = doubleArrayOf(
            e, lat.q[4], lat.q[5], lat.q[6] - lat.torsoRef, vq,
            lat.qd[2] + G * tn / u, lat.qd[3] - phiRefDot, lat.qd[4], lat.qd[5], lat.qd[6],
            lat.fyF + lat.nF * tn, lat.fyR + lat.nR * tn, integ
        )
        var t = 0.0
        for (i in 0..N) t -= k[i] * w[i]
        // Integral nur nachführen, solange der Sollwert steht und der Fahrer nicht am Anschlag lenkt (kein Aufwickeln)
        val saturated = abs(t) >= 100.0
        if (abs(phiRefDot) < 1e-3 && !saturated) integ = (integ + e * dt).coerceIn(-0.5, 0.5)
        return t.coerceIn(-100.0, 100.0)
    }

    companion object {
        const val N = 12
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
