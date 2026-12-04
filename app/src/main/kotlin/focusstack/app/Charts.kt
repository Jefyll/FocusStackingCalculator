package focusstack.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import focusstack.engine.StackResult
import focusstack.engine.UncoveredZone
import kotlin.math.ceil
import kotlin.math.max

/**
 * Séquence de mise au point. Présentation simple : sujet, densité de couverture, axe.
 * Présentation avancée : ajoute les zones nettes de chaque image (deux voies) et les zones non couvertes
 * [gaps] (en rouge) d'un scénario de profondeur de champ réduite. Se redessine à chaque changement.
 */
@Composable
fun SequenceChart(
    result: StackResult,
    detailed: Boolean,
    gaps: List<UncoveredZone>,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val subjectColor = MaterialTheme.colorScheme.primary
    val marginColor = MaterialTheme.colorScheme.tertiary
    val laneA = MaterialTheme.colorScheme.secondary
    val laneB = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outline
    val gapColor = MaterialTheme.colorScheme.error

    Canvas(modifier.fillMaxWidth().height(if (detailed) 236.dp else 150.dp)) {
        val shots = result.shots
        if (shots.isEmpty()) return@Canvas
        val u = 1.dp.toPx()
        val depth = result.input.subjectDepthMm
        val margin = result.input.safetyMarginMm
        val zMin = minOf(-margin, shots.first().sharpStartMm)
        val zMax = maxOf(depth + margin, shots.last().sharpEndMm)
        val span = if (zMax - zMin > 0) zMax - zMin else 1.0
        val padX = 28 * u
        val w = size.width - 2 * padX
        fun x(z: Double): Float = padX + ((z - zMin) / span * w).toFloat()

        val small = TextStyle(fontSize = 11.sp, color = textColor)
        val barH = 18 * u
        val radius = CornerRadius(4 * u)
        fun caption(text: String, y: Float) = drawText(measurer, text, Offset(padX, y), small)

        val densityCaptionY = if (detailed) 118 * u else 48 * u
        val densityY = densityCaptionY + 16 * u
        val densityH = 30 * u
        val yAxis = densityY + densityH + 12 * u

        // Repères verticaux : début et fin du sujet
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        for (z in listOf(0.0, depth)) {
            drawLine(gridColor, Offset(x(z), 14 * u), Offset(x(z), yAxis), strokeWidth = 1f, pathEffect = dash)
        }

        // Sujet et marges
        caption("Sujet (premier plan → dernier plan)", 0f)
        val ySubject = 18 * u
        if (margin > 0) {
            drawRoundRect(marginColor.copy(alpha = 0.35f), Offset(x(-margin), ySubject), Size(x(0.0) - x(-margin), barH), radius)
            drawRoundRect(marginColor.copy(alpha = 0.35f), Offset(x(depth), ySubject), Size(x(depth + margin) - x(depth), barH), radius)
        }
        drawRoundRect(subjectColor.copy(alpha = 0.55f), Offset(x(0.0), ySubject), Size(max(2f, x(depth) - x(0.0)), barH), radius)

        // Zones nettes (présentation avancée)
        if (detailed) {
            caption("Zones nettes (prises impaires / paires)", 50 * u)
            val yLane = floatArrayOf(66 * u, 90 * u)
            shots.forEachIndexed { i, s ->
                val lane = i % 2
                val x0 = x(s.sharpStartMm)
                val x1 = x(s.sharpEndMm)
                drawRoundRect((if (lane == 0) laneA else laneB).copy(alpha = 0.8f), Offset(x0, yLane[lane]), Size(max(1.5f, x1 - x0), barH), radius)
                if (shots.size <= 60) {
                    val xc = x(s.focusPositionMm)
                    drawLine(textColor, Offset(xc, yLane[lane]), Offset(xc, yLane[lane] + barH), strokeWidth = 1.5f)
                }
            }
        }

        // Densité de couverture (+ zones non couvertes d'un scénario)
        caption(
            "Densité de couverture (plus foncé = recouvrement)" + if (gaps.isNotEmpty()) " · rouge = non couvert" else "",
            densityCaptionY,
        )
        drawRect(gridColor.copy(alpha = 0.25f), Offset(padX, densityY), Size(w, densityH))
        shots.forEach { s ->
            val x0 = x(s.sharpStartMm)
            val x1 = x(s.sharpEndMm)
            drawRect(subjectColor.copy(alpha = 0.22f), Offset(x0, densityY), Size(max(1f, x1 - x0), densityH))
        }
        gaps.forEach { g ->
            drawRect(gapColor.copy(alpha = 0.9f), Offset(x(g.startMm), densityY), Size(max(2f, x(g.endMm) - x(g.startMm)), densityH))
        }

        // Axe
        drawLine(gridColor, Offset(padX, yAxis), Offset(padX + w, yAxis), strokeWidth = 1.5f)
        val step = niceStep(span / 6.0)
        val dec = tickDecimals(step)
        var t = ceil(zMin / step) * step
        var guard = 0
        while (t <= zMax + step * 1e-9 && guard < 50) {
            val tx = x(t)
            drawLine(gridColor, Offset(tx, yAxis), Offset(tx, yAxis + 5 * u), strokeWidth = 1.5f)
            val label = fmt(t, dec)
            val tw = measurer.measure(label, small).size.width
            drawText(measurer, label, Offset(tx - tw / 2f, yAxis + 7 * u), small)
            t += step
            guard++
        }
        val unit = "mm"
        val uw = measurer.measure(unit, small).size.width
        drawText(measurer, unit, Offset(size.width - uw - 2f, yAxis + 21 * u), small)
    }
}

/** Progression schématique : déplacement cumulé en fonction du numéro de prise. */
@Composable
fun ProgressChart(result: StackResult, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val lineColor = MaterialTheme.colorScheme.secondary
    val pointColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outline

    Canvas(modifier.fillMaxWidth().height(150.dp)) {
        val shots = result.shots
        if (shots.isEmpty()) return@Canvas
        val n = shots.size
        val small = TextStyle(fontSize = 11.sp, color = textColor)
        val padX = 28.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val w = size.width - 2 * padX
        val maxTravel = if (result.totalTravelMm > 0) result.totalTravelMm else 1.0
        fun px(i: Int): Float = if (n == 1) padX + w / 2f else padX + w * i / (n - 1)
        fun py(travel: Double): Float = (bottom - (travel / maxTravel).toFloat() * (bottom - top))

        drawLine(gridColor, Offset(padX, bottom), Offset(padX + w, bottom), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(padX, top), Offset(padX, bottom), strokeWidth = 1.5f)

        val path = Path()
        shots.forEachIndexed { i, s ->
            val p = Offset(px(i), py(s.cumulativeTravelMm))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx()))
        if (n <= 120) {
            shots.forEachIndexed { i, s -> drawCircle(pointColor, 3.dp.toPx(), Offset(px(i), py(s.cumulativeTravelMm))) }
        } else {
            drawCircle(pointColor, 4.dp.toPx(), Offset(px(0), py(0.0)))
            drawCircle(pointColor, 4.dp.toPx(), Offset(px(n - 1), py(shots.last().cumulativeTravelMm)))
        }

        drawText(measurer, "Prise 1", Offset(padX, bottom + 6.dp.toPx()), small)
        val endLabel = "Prise $n"
        val ew = measurer.measure(endLabel, small).size.width
        drawText(measurer, endLabel, Offset(padX + w - ew, bottom + 6.dp.toPx()), small)
        drawText(measurer, "Course totale ${fmt(result.totalTravelMm, 3)} mm", Offset(padX + 6.dp.toPx(), top), small)
    }
}
