package focusstack.app

import focusstack.data.LensDto
import focusstack.engine.STANDARD_APERTURES
import focusstack.engine.standardAperturesFor
import kotlin.math.abs

/** Ouvertures proposées : uniquement celles qui existent sur l'objectif sélectionné. */
fun apertureChoices(lens: LensDto?): List<Double> =
    lens?.let { standardAperturesFor(it.toEngine()) } ?: STANDARD_APERTURES

/** Ramène une saisie à l'ouverture disponible la plus proche (ou à f/5,6 si possible quand la saisie est illisible). */
fun snapAperture(text: String, choices: List<Double>): String {
    if (choices.isEmpty()) return text
    val v = FormParser.parseNumber(text)
    val best = if (v == null) {
        choices.minByOrNull { abs(it - 5.6) }!!
    } else {
        choices.minByOrNull { abs(it - v) }!!
    }
    return plain(best, 1)
}
