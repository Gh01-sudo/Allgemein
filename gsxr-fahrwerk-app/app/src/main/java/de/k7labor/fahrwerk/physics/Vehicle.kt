package de.k7labor.fahrwerk.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Grundvorspannung aus der Kalibrierung: Gabel je Feder (mm), Federbein (mm). */
data class Calibration(val p0F: Double, val p0R: Double)

/**
 * Eine Richtung eines Dämpferventils (Druck- oder Zugstufe), als Prüfstandskennlinie.
 * Öl strömt durch zwei parallele Wege: den Bypass (einstellbare Nadel, Kraft = cl·v + ct·v²) und das
 * Shim-Paket, das ab der Öffnungskraft fc aufgeht. Dessen Durchfluss wächst mit der Durchbiegung
 * (∝ Kraft über fc) mal Spaltgeschwindigkeit (∝ √Kraft): v_shim = g · (F − fc) · √(F / fc).
 * Daraus entsteht v(F); die Kraft zu einer Geschwindigkeit liest eine vorab gerechnete Tabelle ab.
 * fCav begrenzt die Kraft weich (Kavitation: die Ölsäule reißt ab, wenn der Gasdruck nicht reicht).
 */
class Valve(val cl: Double, val ct: Double, val fc: Double, val g: Double, val fCav: Double = Double.POSITIVE_INFINITY) {
    private val vTab: DoubleArray
    private val fTab: DoubleArray

    /** Geschwindigkeit (m/s) bei Kraft f (N), ohne Kavitation. */
    fun velocity(f: Double): Double {
        if (f <= 0) return 0.0
        val bleed = if (ct < 1e-9) f / cl else (-cl + sqrt(cl * cl + 4 * ct * f)) / (2 * ct)
        val shim = if (f > fc) g * (f - fc) * sqrt(f / fc) else 0.0
        return bleed + shim
    }

    init {
        var fMax = max(fc, 1.0)
        while (velocity(fMax) < V_TAB_MAX) fMax *= 1.5
        vTab = DoubleArray(N_TAB + 1)
        fTab = DoubleArray(N_TAB + 1)
        // zwei Abschnitte, getrennt an der Öffnungskraft: so liegt der Knick genau auf einem Stützpunkt
        val fKnee = min(fc, fMax)
        for (i in 0..N_LOW) {
            val r = i.toDouble() / N_LOW
            fTab[i] = fKnee * r * (2 - r)       // dichter am Knie, dort krümmt sich der Bypass
        }
        for (i in 1..(N_TAB - N_LOW)) {
            val r = i.toDouble() / (N_TAB - N_LOW)
            fTab[N_LOW + i] = fKnee + (fMax - fKnee) * r * r   // dicht kurz nach dem Öffnen der Shims
        }
        for (i in 0..N_TAB) vTab[i] = velocity(fTab[i])
    }

    /** Kraft (N, ≥ 0) bei Geschwindigkeit v ≥ 0 (m/s). */
    fun force(v: Double): Double {
        if (v <= 0) return 0.0
        val raw: Double
        if (v >= vTab[N_TAB]) {
            val slope = (fTab[N_TAB] - fTab[N_TAB - 1]) / (vTab[N_TAB] - vTab[N_TAB - 1])
            raw = fTab[N_TAB] + slope * (v - vTab[N_TAB])
        } else {
            var lo = 0; var hi = N_TAB
            while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (vTab[m] <= v) lo = m else hi = m }
            val r = (v - vTab[lo]) / (vTab[hi] - vTab[lo])
            raw = fTab[lo] + r * (fTab[hi] - fTab[lo])
        }
        return cavitate(raw)
    }

    private fun cavitate(f: Double): Double {
        if (!fCav.isFinite()) return f
        val k = CAV_KNEE * fCav
        return if (f <= k) f else k + (fCav - k) * tanh((f - k) / (fCav - k))
    }

    /** Kniegeschwindigkeit: hier öffnen die Shims (m/s). */
    val kneeV: Double get() = velocity(fc)

    /** Wird die Kraft bei v schon durch Kavitation begrenzt? */
    fun cavitating(v: Double): Boolean = fCav.isFinite() && force(v) > CAV_KNEE * fCav + 1

    companion object {
        const val N_TAB = 240
        const val N_LOW = 60
        const val V_TAB_MAX = 8.0
        const val CAV_KNEE = 0.7

        /**
         * Ventil so auslegen, dass es die frühere Knie-Kennlinie (Steigung cLs bis vk, darüber cHs) im
         * Serienzustand nachbildet: bei vk öffnen die Shims, kurz darüber ist die Steigung cHs.
         */
        fun fromKnee(cLs: Double, vk: Double, cHs: Double, fCav: Double = Double.POSITIVE_INFINITY): Valve {
            val cl = K7.BLEED_LIN * cLs
            val ct = (1 - K7.BLEED_LIN) * cLs / vk
            val fc = cLs * vk
            val bleedSlope = cl + 2 * ct * vk           // dF/dv des Bypasses bei vk
            val g = max(1 / cHs - 1 / bleedSlope, 1e-9 / cLs)
            return Valve(cl, ct, fc, g, fCav)
        }
    }
}

/** Dämpfer: Druckstufe (v > 0 = Einfedern) und Zugstufe. Rückgabe: Kraft gegen die Bewegung. */
class Damper(val comp: Valve, val reb: Valve) {
    fun force(v: Double): Double = if (v >= 0) comp.force(v) else -reb.force(-v)
}

/**
 * Masse, Schwerpunkt und Bauteil-Lagen eines konkreten Setups.
 * Körperfestes Koordinatensystem: Ursprung im Schwingendrehpunkt, x nach vorn, z nach oben,
 * in der Bezugslage (Werksgeometrie) achsparallel zum Boden.
 */
class Vehicle(val st: Setup, val cal: Calibration) {
    val wb = K7.WHEELBASE_MM / 1000
    val rf = K7.RF_MM / 1000
    val rr = K7.RR_MM / 1000
    val ls = K7.SWINGARM_MM / 1000
    val phiRef = K7.SWINGARM_DEG * DEG
    val eps = K7.rake
    val u0x = -sin(eps)
    val u0z = cos(eps)

    /** Schwingendrehpunkt in Weltkoordinaten der Bezugslage. */
    val pivotX = ls * cos(phiRef)
    val pivotZ = rr + ls * sin(phiRef)

    /** Vorderachse körperfest bei Gabelweg s = Bezugslage, inkl. Durchstecken. */
    val afX: Double
    val afZ: Double

    // Massen
    val mUf = K7.M_UNSPRUNG_F
    val mWr = K7.M_WHEEL_R
    val mSa = K7.M_SWINGARM
    val mS: Double        // gefederte Masse inkl. Fahrer, Sozius, Gepäck, Kraftstoff
    val cgX: Double       // Schwerpunkt der gefederten Masse, körperfest
    val cgZ: Double
    val iS: Double        // Nickträgheit um den eigenen Schwerpunkt
    val iSa = K7.M_SWINGARM * ls * ls / 12
    val mTotal: Double

    // Weitere körperfeste Punkte
    val seatX = K7.SEAT_PT_MM[0] / 1000 - pivotX
    val seatZ = K7.SEAT_PT_MM[1] / 1000 - pivotZ
    val csX = K7.COUNTERSHAFT_REL[0]
    val csZ = K7.COUNTERSHAFT_REL[1]
    val aeroX = K7.AERO_CP[0] - pivotX
    val aeroZ = K7.AERO_CP[1] - pivotZ
    val rSprF = K7.sprocketRadius(K7.SPROCKET_F)
    val rSprR = K7.sprocketRadius(K7.SPROCKET_R)

    // Federn, Dämpfer, Reifen
    val preF = cal.p0F + (K7.RINGS_STOCK - st.fPre) * K7.RING_MM   // mm je Feder
    val preR = cal.p0R + st.rPre                                  // mm Federbein
    val ktF = tyreStiffness(true, st.pF, st.tT)
    val ktR = tyreStiffness(false, st.pR, st.tT)
    val damperF: Damper
    val damperR: Damper   // auf die Kolbenstange bezogen

    init {
        val prot = st.fProt / 1000
        afX = (wb - pivotX) + u0x * prot
        afZ = (rf - pivotZ) + u0z * prot

        // Schwerpunkt der gefederten Maschine (vollgetankt) aus Gesamtschwerpunkt minus ungefederte Teile
        val saWx = pivotX / 2
        val saWz = (pivotZ + rr) / 2
        val mSprBike = K7.BIKE_WET - mUf - mWr - mSa
        var sx = (K7.BIKE_WET * K7.FRONT_SHARE * wb - mUf * wb - mWr * 0.0 - mSa * saWx) / mSprBike
        var sz = (K7.BIKE_WET * K7.H_BIKE - mUf * rf - mWr * rr - mSa * saWz) / mSprBike
        val fuelMiss = (1 - st.fuel / 100) * K7.FUEL_FULL

        data class Part(val m: Double, val x: Double, val z: Double, val k: Double)
        val parts = mutableListOf<Part>()
        parts += Part(mSprBike, sx, sz, K7.K_GYR_BIKE)
        if (fuelMiss > 0) parts += Part(-fuelMiss, K7.TANK_POS[0], K7.TANK_POS[1], 0.0)
        if (st.rider > 0) parts += Part(st.rider, K7.RIDER_X_SHARE * wb, K7.RIDER_H, K7.K_GYR_RIDER)
        if (st.passenger > 0) parts += Part(st.passenger, K7.PASS_X_SHARE * wb, K7.PASS_H, K7.K_GYR_RIDER)
        if (st.luggage > 0) parts += Part(st.luggage, K7.LUGGAGE_X, K7.LUGGAGE_H, 0.1)
        val m = parts.sumOf { it.m }
        sx = parts.sumOf { it.m * it.x } / m
        sz = parts.sumOf { it.m * it.z } / m
        var inertia = 0.0
        for (p in parts) {
            val d2 = (p.x - sx) * (p.x - sx) + (p.z - sz) * (p.z - sz)
            inertia += p.m * (p.k * p.k + d2)
        }
        mS = m
        cgX = sx - pivotX
        cgZ = sz - pivotZ
        iS = inertia
        mTotal = mS + mUf + mWr + mSa

        // Dämpfer: Dämpfungsmaße beziehen sich auf eine feste Referenz (Serie, 80 kg),
        // denn der Dämpfer weiß nichts vom Fahrergewicht.
        val ref = REF_LOADS
        val cos2 = cos(eps) * cos(eps)
        val kvF = 2 * K7.K_F_STOCK * 1000 / cos2
        val ccF = 2 * sqrt(kvF * ref.first) * cos2              // axial
        val ratioRef = shockRatio(K7.REF_SAG_RIDER_R)
        val kwR = K7.K_R_STOCK * 1000 * ratioRef * ratioRef
        val ccR = 2 * sqrt(kwR * ref.second) / (ratioRef * ratioRef) // an der Kolbenstange
        damperF = buildDamper(ccF, K7.VK_F, K7.ZETA_F_COMP, K7.ZETA_F_REB, K7.VK_REB, Double.POSITIVE_INFINITY,
            st.fLS - Setup.STOCK.fLS, st.fHS - Setup.STOCK.fHS, st.fReb - Setup.STOCK.fReb)
        damperR = buildDamper(ccR, K7.VK_R * ratioRef, K7.ZETA_R_COMP, K7.ZETA_R_REB, K7.VK_REB * ratioRef, K7.CAV_F_R,
            st.rLS - Setup.STOCK.rLS, st.rHS - Setup.STOCK.rHS, st.rReb - Setup.STOCK.rReb)
    }

    /**
     * Serienventil aus den Dämpfungsmaßen, dann die Einsteller (Δ = Klicks bzw. Umdrehungen offener als Serie):
     * LS-Klicks öffnen den Bypass, HS-Umdrehungen senken die Öffnungskraft und machen die Shims weicher,
     * Zugstufen-Klicks wirken nur auf den Bypass (das Shim-Paket der Zugstufe ist fest).
     */
    private fun buildDamper(cc: Double, vk: Double, zComp: Double, zReb: Double, vkReb: Double, fCav: Double, dLS: Double, dHS: Double, dReb: Double): Damper {
        val a = K7.CLICK_ALPHA
        val b = K7.HS_BETA
        val c0 = Valve.fromKnee(zComp * cc, vk, K7.HS_RATIO * zComp * cc)
        val ls = exp(-a * dLS)
        val comp = Valve(c0.cl * ls, c0.ct * ls, c0.fc * exp(-K7.SHIM_HS_SHARE * b * dHS), c0.g * exp(b * dHS), fCav)
        val r0 = Valve.fromKnee(zReb * cc, vkReb, K7.REB_HS_RATIO * zReb * cc)
        val rb = exp(-a * dReb)
        val reb = Valve(r0.cl * rb, r0.ct * rb, r0.fc, r0.g)
        return Damper(comp, reb)
    }

    /** Axiale Gabelkraft beider Holme (N) bei Einfederung s (mm) und Geschwindigkeit sDot (m/s). */
    fun forkSpring(sMm: Double): Double {
        val k = 2 * st.kF
        if (sMm < 0) return k * preF + K7.TOPOUT_K * sMm
        var f = k * (preF + sMm) + forkAirForce(sMm, st.fOil)
        val b = K7.TRAVEL_F_MM - K7.BUMP_ZONE_MM
        if (sMm > b) f += K7.BUMP_PROG * (sMm - b) * (sMm - b)
        if (sMm > K7.TRAVEL_F_MM) f += K7.HARD_STOP * (sMm - K7.TRAVEL_F_MM)
        return f
    }

    /**
     * Reibkraft der Gabel (N, gegen die Bewegung). Die Gleitbuchsen tragen die Querkraft an der Achse und
     * das Bremsmoment des Bremssattels; je größer die Buchsenlast, desto stärker klemmt die Gabel.
     * nPerp = Kraft der Straße auf die Achse quer zur Gabel (N), brakeTorque = Bremsmoment (Nm).
     */
    fun forkFriction(sMm: Double, sDot: Double, nPerp: Double, brakeTorque: Double): Double {
        val overlap = K7.FORK_OVERLAP + max(0.0, sMm) / 1000
        val bushing = abs(nPerp) * (1 + 2 * K7.FORK_ARM / overlap) + 2 * abs(brakeTorque) / overlap
        return stribeck(K7.FORK_F0 + K7.FORK_MU * bushing, sDot)
    }

    /** Axiale Gabelkraft; oil = Dämpfungsfaktor der Öltemperatur ([oilDampingFactor]). */
    fun forkForce(sMm: Double, sDot: Double, nPerp: Double = 0.0, brakeTorque: Double = 0.0, oil: Double = 1.0): Double {
        var f = damperF.force(sDot) * oil + forkSpring(sMm) + forkFriction(sMm, sDot, nPerp, brakeTorque)
        if (sMm < 0) f += K7.TOPOUT_C * sDot
        return f
    }

    /** Federkraft hinten mit Gasdruck, auf das Rad bezogen (N) bei innerem Radweg x (mm) und Öltemperatur (°C). */
    fun rearSpring(xMm: Double, oilC: Double = K7.T_OIL_STOCK): Double {
        if (xMm < 0) return (shockGasForce(0.0, oilC) + st.kR * preR) / K7.LR0 + K7.TOPOUT_K * xMm
        val y = shockStroke(xMm)
        var f = (shockGasForce(y, oilC) + (preR + y) * st.kR) * shockRatio(xMm)
        val b = K7.TRAVEL_R_MM - K7.BUMP_ZONE_MM
        if (xMm > b) f += K7.BUMP_PROG * (xMm - b) * (xMm - b)
        if (xMm > K7.TRAVEL_R_MM) f += K7.HARD_STOP * (xMm - K7.TRAVEL_R_MM)
        return f
    }

    /** Federbeinkraft am Rad; oil = Dämpfungsfaktor, oilC = Öltemperatur (Gasdruck). */
    fun rearForce(xMm: Double, xDot: Double, oil: Double = 1.0, oilC: Double = K7.T_OIL_STOCK): Double {
        val r = shockRatio(xMm)
        val shaft = xDot * r
        var f = (stribeck(K7.SHOCK_F0, shaft) + damperR.force(shaft) * oil) * r + rearSpring(xMm, oilC)
        if (xMm < 0) f += K7.TOPOUT_C * xDot
        return f
    }

    /** Geometrischer Radweg hinten (mm) aus Schwingenwinkel phi. */
    fun rearGeo(phi: Double) = K7.REF_SAG_R_MM + ls * (sin(phiRef) - sin(phi)) * 1000

    /** Innerer Radweg des Federbeins (mm): ein längeres Federbein (rShim > 0) federt weniger ein. */
    fun rearInternal(phi: Double) = rearGeo(phi) - st.rShim * K7.LR0

    companion object {
        /** Gefederte Achslasten (kg) der Referenz Serie 80 kg, nur für die Dämpferauslegung. */
        val REF_LOADS: Pair<Double, Double> by lazy {
            val wb = K7.WHEELBASE_MM / 1000
            val m = K7.BIKE_WET + K7.REF_RIDER
            val x = (K7.BIKE_WET * K7.FRONT_SHARE * wb + K7.REF_RIDER * K7.RIDER_X_SHARE * wb) / m
            val front = m * x / wb - K7.M_UNSPRUNG_F
            val rear = m * (1 - x / wb) - K7.M_WHEEL_R - K7.M_SWINGARM / 2
            max(front, 50.0) to max(rear, 50.0)
        }
    }
}
