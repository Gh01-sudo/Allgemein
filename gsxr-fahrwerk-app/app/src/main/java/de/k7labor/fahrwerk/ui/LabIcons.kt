package de.k7labor.fahrwerk.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Eigene Linien-Symbole (24 × 24), ohne Abhängigkeit von material-icons: der Bau läuft auch offline.
 * Farbe kommt vom Icon-Aufruf (tint).
 */
object LabIcons {
    private fun icon(name: String, fill: Boolean = false, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = if (fill) null else SolidColor(Color.Black),
                strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
        close()
    }

    /** Tacho (Cockpit). */
    val Gauge = icon("Gauge") {
        moveTo(3.5f, 17f); arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 17f)
        moveTo(12f, 15f); lineTo(16f, 10f)
        moveTo(6.5f, 12.5f); lineTo(7.5f, 13f)
        moveTo(9f, 9f); lineTo(9.6f, 9.9f)
        moveTo(12f, 8f); lineTo(12f, 9f)
        circle(12f, 15.5f, 1.2f)
    }

    /** Schieberegler (Einstellen). */
    val Sliders = icon("Sliders") {
        moveTo(4f, 6f); lineTo(20f, 6f)
        moveTo(4f, 12f); lineTo(20f, 12f)
        moveTo(4f, 18f); lineTo(20f, 18f)
        circle(9f, 6f, 2f); circle(15f, 12f, 2f); circle(8f, 18f, 2f)
    }

    /** Diagramm (Prüfstand). */
    val Chart = icon("Chart") {
        moveTo(4f, 4f); lineTo(4f, 20f); lineTo(20f, 20f)
        moveTo(7f, 16f); lineTo(11f, 11f); lineTo(14f, 13.5f); lineTo(19f, 7f)
    }

    /** Schraubenschlüssel (Werkstatt). */
    val Wrench = icon("Wrench") {
        moveTo(14.5f, 4.5f)
        arcTo(4.2f, 4.2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 19.5f, 9.5f)
        lineTo(17.5f, 9.8f); lineTo(14.2f, 6.5f); lineTo(14.5f, 4.5f)
        moveTo(14.8f, 9.2f); lineTo(5.5f, 18.5f)
        arcTo(1.4f, 1.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 7.5f, 20.5f)
        lineTo(16.8f, 11.2f)
    }

    /** Ordner (Mehr). */
    val Folder = icon("Folder") {
        moveTo(3.5f, 7f); lineTo(3.5f, 18.5f); lineTo(20.5f, 18.5f); lineTo(20.5f, 8.5f); lineTo(11.5f, 8.5f)
        lineTo(9.5f, 5.5f); lineTo(3.5f, 5.5f); close()
    }

    /** Fragezeichen im Kreis (Glossar). */
    val Help = icon("Help") {
        circle(12f, 12f, 9.5f)
        moveTo(9.3f, 9.5f)
        arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12.8f, 12.2f)
        lineTo(12f, 12.8f); lineTo(12f, 14.2f)
        moveTo(12f, 17.2f); lineTo(12f, 17.3f)
    }

    /** i im Kreis (Erklärung). */
    val Info = icon("Info") {
        circle(12f, 12f, 9.5f)
        moveTo(12f, 11f); lineTo(12f, 17f)
        moveTo(12f, 7.4f); lineTo(12f, 7.5f)
    }

    /** Halb gefüllter Kreis (Farbschema „Wie Handy“). */
    val ThemeAuto = icon("ThemeAuto") {
        circle(12f, 12f, 9.5f)
        moveTo(12f, 2.5f); lineTo(12f, 21.5f)
        moveTo(12f, 6f); lineTo(19.5f, 6f)
        moveTo(12f, 9f); lineTo(21f, 9f)
        moveTo(12f, 12f); lineTo(21.5f, 12f)
        moveTo(12f, 15f); lineTo(21f, 15f)
        moveTo(12f, 18f); lineTo(19.5f, 18f)
    }

    /** Mond (Dunkel). */
    val Moon = icon("Moon") {
        moveTo(20f, 14.5f)
        arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.5f, 4f)
        arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 20f, 14.5f)
        close()
    }

    /** Sonne (Hell). */
    val Sun = icon("Sun") {
        circle(12f, 12f, 4f)
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            val c = kotlin.math.cos(a).toFloat(); val s = kotlin.math.sin(a).toFloat()
            moveTo(12f + 7f * c, 12f + 7f * s); lineTo(12f + 9.5f * c, 12f + 9.5f * s)
        }
    }

    /** Pfeil zurück (Rückgängig). */
    val Undo = icon("Undo") {
        moveTo(9f, 5f); lineTo(4.5f, 9.5f); lineTo(9f, 14f)
        moveTo(4.5f, 9.5f); lineTo(14.5f, 9.5f)
        arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 14.5f, 19.5f)
        lineTo(11f, 19.5f)
    }

    /** Lupe (Suche). */
    val Search = icon("Search") {
        circle(10.5f, 10.5f, 6f)
        moveTo(15f, 15f); lineTo(20f, 20f)
    }

    /** Glühbirne (Tipp). */
    val Bulb = icon("Bulb") {
        moveTo(9f, 17f); lineTo(15f, 17f)
        moveTo(10f, 20f); lineTo(14f, 20f)
        moveTo(9.5f, 15f)
        arcTo(6f, 6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.5f, 15f)
        close()
    }
}
