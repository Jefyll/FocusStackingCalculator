package focusstack.data

import focusstack.engine.LensProfile
import focusstack.engine.SensorProfile
import focusstack.engine.SharpnessCriterion
import focusstack.engine.StackInput
import kotlinx.serialization.Serializable

/** Version du format de fichier (voir docs/FORMAT_DONNEES.md). */
object DataFormat {
    const val VERSION = 1
}

class DataFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
data class SensorDto(
    val id: String,
    val name: String,
    val widthMm: Double,
    val heightMm: Double,
    val widthPx: Int,
    val heightPx: Int,
    val circleOfConfusionMm: Double,
) {
    fun toEngine() = SensorProfile(name, widthMm, heightMm, widthPx, heightPx, circleOfConfusionMm)
}

@Serializable
data class LensDto(
    val id: String,
    val name: String,
    val focalLengthMm: Double,
    val maxAperture: Double,
    val minAperture: Double = 32.0,
    val maxMagnification: Double? = null,
    val pupilRatio: Double = 1.0,
) {
    fun toEngine() = LensProfile(name, focalLengthMm, maxAperture, minAperture, maxMagnification, pupilRatio)
}

/**
 * Configuration enregistrée. Le grossissement est TOUJOURS propre à la configuration.
 * En mode simple, longueur d'onde, rigueur du flou et temps par prise sont ignorés (valeurs par défaut).
 */
@Serializable
data class ProjectDto(
    val id: String,
    val name: String,
    val sensorId: String,
    val lensId: String,
    val aperture: Double,
    val magnification: Double,
    val subjectDepthMm: Double,
    val overlap: Double,
    val safetyMarginMm: Double = 0.0,
    val advancedMode: Boolean = false,
    val wavelengthNm: Double = 550.0,
    val blurBudgetFactor: Double = 1.0,
    val secondsPerShot: Double? = null,
    /** Critère de netteté : "PIXEL" (défaut) ou "PRINT". Champ optionnel ajouté sans changer formatVersion. */
    val criterion: String = "PIXEL",
    /** Nombre de pixels de flou toléré (critère PIXEL). */
    val pixelCriterion: Double = 2.0,
    /** Plus petit pas du rail (mm) ; null = rail continu. */
    val railStepMm: Double? = null,
) {
    /** @throws NoSuchElementException si un profil référencé n'existe pas, IllegalArgumentException si une valeur est invalide. */
    fun toStackInput(library: ProfileLibrary): StackInput {
        val sensor = library.sensors.firstOrNull { it.id == sensorId }
            ?: throw NoSuchElementException("Capteur introuvable : $sensorId")
        val lens = library.lenses.firstOrNull { it.id == lensId }
            ?: throw NoSuchElementException("Objectif introuvable : $lensId")
        return StackInput(
            sensor = sensor.toEngine(),
            lens = lens.toEngine(),
            aperture = aperture,
            magnification = magnification,
            subjectDepthMm = subjectDepthMm,
            overlap = overlap,
            safetyMarginMm = safetyMarginMm,
            wavelengthNm = if (advancedMode) wavelengthNm else 550.0,
            blurBudgetFactor = if (advancedMode) blurBudgetFactor else 1.0,
            secondsPerShot = if (advancedMode) secondsPerShot else null,
            criterion = runCatching { SharpnessCriterion.valueOf(criterion) }
                .getOrElse { throw IllegalArgumentException("Critère de netteté inconnu : $criterion") },
            pixelCriterion = pixelCriterion,
            railStepMm = railStepMm,
        )
    }
}
