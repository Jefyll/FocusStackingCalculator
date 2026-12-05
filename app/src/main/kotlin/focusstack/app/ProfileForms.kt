package focusstack.app

import focusstack.data.LensDto
import focusstack.data.SensorDto
import java.util.UUID
import kotlin.math.hypot

private fun number(label: String, text: String): Double =
    FormParser.parseNumber(text) ?: throw IllegalArgumentException("« $label » : une valeur numérique est attendue.")

private fun integer(label: String, text: String): Int =
    text.trim().toIntOrNull() ?: throw IllegalArgumentException("« $label » : un nombre entier est attendu.")

private fun newId() = "u-" + UUID.randomUUID()

/** Formats de capteur courants, pour pré-remplir les dimensions (les pixels restent à saisir). */
data class SensorFormat(val label: String, val widthMm: Double, val heightMm: Double)

val SENSOR_FORMATS = listOf(
    SensorFormat("Plein format 36 × 24", 36.0, 24.0),
    SensorFormat("APS-C Canon 22,3 × 14,8", 22.3, 14.8),
    SensorFormat("APS-C Sony/Nikon/Fuji 23,5 × 15,6", 23.5, 15.6),
    SensorFormat("Micro 4/3 17,3 × 13", 17.3, 13.0),
    SensorFormat("1 pouce 13,2 × 8,8", 13.2, 8.8),
)

data class SensorForm(
    val id: String? = null,
    val name: String = "",
    val widthMm: String = "",
    val heightMm: String = "",
    val widthPx: String = "",
    val heightPx: String = "",
    val coc: String = "",
) {
    /** @throws IllegalArgumentException avec un message lisible. */
    fun toDto(): SensorDto {
        require(name.isNotBlank()) { "Le nom de l'appareil est vide." }
        return SensorDto(
            id = id ?: newId(),
            name = name.trim(),
            widthMm = number("Largeur du capteur", widthMm),
            heightMm = number("Hauteur du capteur", heightMm),
            widthPx = integer("Pixels en largeur", widthPx),
            heightPx = integer("Pixels en hauteur", heightPx),
            circleOfConfusionMm = number("Cercle de confusion", coc),
        )
    }

    /** Suggestion indicative : diagonale / 1400 (donne 0,019 mm pour un capteur APS-C Canon). */
    fun suggestedCoc(): Double? {
        val w = FormParser.parseNumber(widthMm)
        val h = FormParser.parseNumber(heightMm)
        if (w == null || h == null || w <= 0 || h <= 0) return null
        return hypot(w, h) / 1400.0
    }

    companion object {
        fun from(s: SensorDto) = SensorForm(
            id = s.id, name = s.name,
            widthMm = plain(s.widthMm), heightMm = plain(s.heightMm),
            widthPx = s.widthPx.toString(), heightPx = s.heightPx.toString(),
            coc = plain(s.circleOfConfusionMm),
        )
    }
}

data class LensForm(
    val id: String? = null,
    val name: String = "",
    val focalMm: String = "",
    val maxAperture: String = "",
    val minAperture: String = "32",
    val maxMagnification: String = "",
    val pupilRatio: String = "1",
) {
    fun toDto(): LensDto {
        require(name.isNotBlank()) { "Le nom de l'objectif est vide." }
        return LensDto(
            id = id ?: newId(),
            name = name.trim(),
            focalLengthMm = number("Focale", focalMm),
            maxAperture = number("Ouverture maximale", maxAperture),
            minAperture = number("Ouverture minimale", minAperture),
            maxMagnification = if (maxMagnification.isBlank()) null else number("Grossissement maximal", maxMagnification),
            pupilRatio = number("Grandissement pupillaire", pupilRatio),
        )
    }

    companion object {
        fun from(l: LensDto) = LensForm(
            id = l.id, name = l.name,
            focalMm = plain(l.focalLengthMm), maxAperture = plain(l.maxAperture),
            minAperture = plain(l.minAperture),
            maxMagnification = l.maxMagnification?.let { plain(it) } ?: "",
            pupilRatio = plain(l.pupilRatio),
        )
    }
}
