package de.k7labor.fahrwerk.ui.bike

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.k7labor.fahrwerk.physics.Vehicle
import de.k7labor.fahrwerk.physics.fmt
import de.k7labor.fahrwerk.ui.LocalLabColors
import kotlin.math.abs

/** Letztes gezeichnetes Bild, damit Antippen auf Bauteile zurückgerechnet werden kann. */
private class Hit3D { var frame: Frame3D? = null }

/** Kamerapositionen zum Antippen. */
enum class View3D(val label: String, val orbit: Orbit) {
    THREE_Q("Schräg vorn", Orbit(35.0, 16.0, 3.6)),
    LEFT("Links", Orbit(90.0, 6.0, 3.4)),
    RIGHT("Rechts", Orbit(270.0, 6.0, 3.4)),
    FRONT("Vorn", Orbit(0.0, 8.0, 3.4)),
    REAR("Hinten", Orbit(180.0, 10.0, 3.4)),
    TOP("Oben", Orbit(200.0, 70.0, 3.8)),
    CHASE("Verfolger", Orbit(195.0, 18.0, 4.2))
}

/**
 * Frei drehbare 3D-Ansicht mit Licht und Schatten.
 * - Ein Finger: drehen (waagrecht um die Hochachse, senkrecht Blickhöhe). Zwei Finger: Abstand.
 * - Antippen: Bauteil wählen. Doppeltippen: Ansicht zurücksetzen.
 */
@Composable
fun Bike3DScene(
    veh: Vehicle,
    state: SceneState,
    road: (Double) -> Double,
    orbit: Orbit,
    onOrbit: (Orbit) -> Unit,
    technical: Boolean,
    selected: BikePart?,
    onSelect: (BikePart?) -> Unit,
    /** Bewegung vergrößert gezeichnet (wie in der Seitenansicht vermerkt). */
    exaggerated: Boolean = false,
    /** Krümmung der gezeichneten Fahrbahn (1/m, + = Linkskurve); 0 = gerade Straße. */
    roadCurvature: Double = 0.0,
    modifier: Modifier = Modifier,
    height: Dp = 320.dp
) {
    val lab = LocalLabColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = (0.2126f * scheme.surface.red + 0.7152f * scheme.surface.green + 0.0722f * scheme.surface.blue) < 0.4f
    val sky = if (dark) Color(0xFF1B2430) else Color(0xFF9EC6E6)
    val skyLow = if (dark) Color(0xFF39434E) else Color(0xFFEAF2F6)
    val measurer = rememberTextMeasurer()
    val hit = remember { Hit3D() }
    val slop = LocalViewConfiguration.current.touchSlop
    val curOrbit by rememberUpdatedState(orbit)
    val curOnOrbit by rememberUpdatedState(onOrbit)
    val curSelected by rememberUpdatedState(selected)
    val curOnSelect by rememberUpdatedState(onSelect)
    val opts = Bike3D.Options(
        technical, selected, veh.st.rider, veh.st.passenger,
        roadAsphalt = if (dark) 0xFF3A3D42.toInt() else 0xFF5E6166.toInt(), roadLine = 0xFFEDEDED.toInt(),
        highlight = scheme.tertiary.toArgb(), accent = 0xFFE53935.toInt()
    )
    // Netz nur neu bauen, wenn sich Zustand, Straße oder Darstellung ändern: Drehen, Zoomen und Antippen rechnen nur Licht und Bild neu
    val built = remember(veh, state, road, technical, dark, roadCurvature) {
        val f = BikeFrame(veh, state)
        f to Bike3D.build(f, state.leanDeg, state.steerDeg, road, opts, roadCurvature)
    }
    val desc = "3D-Ansicht${if (technical) " Technik" else ""}: Blick ${fmt(orbit.yawDeg, 0)}°, Höhe ${fmt(orbit.elevDeg, 0)}°, Schräglage ${fmt(state.leanDeg, 0)}°, Lenkwinkel ${fmt(state.steerDeg, 1)}°" +
        (selected?.let { ", gewählt: ${it.title}" } ?: "")

    Box(modifier.fillMaxWidth().height(height).clipToBounds()) {
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = desc }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { pos ->
                            val p = hit.frame?.hit(pos.x, pos.y)
                            curOnSelect(if (p == curSelected) null else p)
                        },
                        onDoubleTap = { curOnOrbit(View3D.THREE_Q.orbit) }
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var moving = false
                        var acc = Offset.Zero
                        do {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.count { it.pressed }
                            if (pressed >= 2) {
                                val z = ev.calculateZoom()
                                if (ev.calculateCentroid().let { it.x.isFinite() } && z.isFinite() && z > 0f) curOnOrbit(curOrbit.copy(dist = curOrbit.dist / z).clamped())
                                ev.changes.forEach { it.consume() }
                                moving = true
                            } else {
                                val d = ev.changes.first().positionChange()
                                if (!moving) { acc += d; if (acc.getDistance() > slop) moving = true }
                                if (moving) {
                                    val k = 180.0 / size.width.coerceAtLeast(1)
                                    curOnOrbit(curOrbit.copy(yawDeg = curOrbit.yawDeg - d.x * k, elevDeg = curOrbit.elevDeg + d.y * k * 0.6).clamped())
                                    ev.changes.forEach { it.consume() }
                                }
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                }
        ) {
            drawRect(Brush.verticalGradient(listOf(sky, skyLow), 0f, size.height * 0.6f))
            val (f, mesh) = built
            val target = V3(f.cg.x, 0.0, 0.62)
            val cam = Camera(target, orbit, size.width, size.height)
            val groundZ = road(f.cg.x)
            val fr = Bike3D.render(mesh, cam, groundZ, selected, opts.highlight)
            hit.frame = fr
            drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                val paint = android.graphics.Paint().apply { isAntiAlias = true; color = android.graphics.Color.WHITE }
                // Fahrbahn zuerst (sie liegt in der Tiefe ganz hinten), dann der Schatten, dann das Motorrad
                val roadN = fr.roadCount
                drawTris(nc, fr.verts, fr.colors, 0, roadN, paint)
                if (fr.shadowCount > 0) {
                    val layer = nc.saveLayerAlpha(0f, 0f, size.width, size.height, 105)
                    val black = IntArray(fr.shadowCount * 3) { 0xFF0A0F14.toInt() }
                    nc.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, fr.shadowCount * 6, fr.shadowVerts, 0, null, 0, black, 0, null, 0, 0, paint)
                    nc.restoreToCount(layer)
                }
                drawTris(nc, fr.verts, fr.colors, roadN, fr.count, paint)
            }
            // Beschriftung mit echten Werten
            val txt = if (dark) Color(0xFFECECEC) else Color(0xFF202020)
            val bg = if (dark) Color(0xB3121212) else Color(0xCCFFFFFF)
            fun label(text: String, at: Offset, color: Color = txt) {
                val t = measurer.measure(text, TextStyle(fontSize = 10.sp, color = color, fontWeight = FontWeight.Normal))
                val tl = Offset(at.x.coerceIn(2f, (size.width - t.size.width - 2f).coerceAtLeast(2f)), at.y.coerceIn(2f, (size.height - t.size.height - 2f).coerceAtLeast(2f)))
                drawRoundRect(bg, topLeft = Offset(tl.x - 3, tl.y - 1), size = Size(t.size.width + 6f, t.size.height + 2f), cornerRadius = CornerRadius(6f))
                drawText(t, topLeft = tl)
            }
            var y = 4.dp.toPx()
            val lines = buildList {
                add((if (state.speedKmh > 0.5) "t ${fmt(state.t, 2)} s · ${fmt(state.speedKmh, 0)} km/h · " else "") +
                    "Schräglage ${fmt(abs(state.leanDeg), 0)}°${if (abs(state.leanDeg) > 0.5) (if (state.leanDeg > 0) " rechts" else " links") else ""}")
                add("Lenkwinkel ${fmt(abs(state.steerDeg), 1)}°${if (abs(state.steerDeg) > 0.05) (if (state.steerDeg > 0) " links" else " rechts") else ""} · Gabel ${fmt(state.sFmm, 0)} mm · Heck ${fmt(state.xRmm, 0)} mm")
            }
            for (l in lines) { label(l, Offset(6.dp.toPx(), y)); y += 15.dp.toPx() }
            label("${fmt(state.fzF / 1000, 2)} kN vorn · ${fmt(state.fzR / 1000, 2)} kN hinten", Offset(6.dp.toPx(), size.height - 20.dp.toPx()), lab.front)
            if (exaggerated) label("Bewegung ×3 gezeichnet, Zahlen echt", Offset(6.dp.toPx(), size.height - 36.dp.toPx()), lab.warn)
        }
        FilledTonalIconButton(
            onClick = { onOrbit(View3D.THREE_Q.orbit) },
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 36.dp).size(34.dp).semantics { contentDescription = "Ansicht zurücksetzen" }
        ) { Text("⟲") }
    }
}

private fun drawTris(nc: android.graphics.Canvas, verts: FloatArray, colors: IntArray, from: Int, until: Int, paint: android.graphics.Paint) {
    if (until <= from) return
    val n = until - from
    // ohne Versatz übergeben (manche Grafiktreiber werten den Versatz der Farben falsch aus)
    val v = if (from == 0 && verts.size == n * 6) verts else verts.copyOfRange(from * 6, until * 6)
    val c = if (from == 0 && colors.size == n * 3) colors else colors.copyOfRange(from * 3, until * 3)
    nc.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, n * 6, v, 0, null, 0, c, 0, null, 0, 0, paint)
}
