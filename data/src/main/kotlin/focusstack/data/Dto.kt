package focusstack.data

import focusstack.engine.BracketingSystem
import focusstack.engine.LensProfile
import focusstack.engine.Reliability
import focusstack.engine.StepCalibration
import focusstack.engine.SensorProfile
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
    /** Marque (regroupement dans les listes) ; vide = « Autres ». */
    val brand: String = "",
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
    val brand: String = "",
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
    /** Cercle de confusion personnalisé pour ce projet (mode avancé uniquement) ; sinon celui du profil. */
    val cocOverrideMm: Double? = null,
) {
    /** @throws NoSuchElementException si un profil référencé n'existe pas, IllegalArgumentException si une valeur est invalide. */
    fun toStackInput(library: ProfileLibrary): StackInput {
        val sensor = library.sensors.firstOrNull { it.id == sensorId }
            ?: throw NoSuchElementException("Capteur introuvable : $sensorId")
        val lens = library.lenses.firstOrNull { it.id == lensId }
            ?: throw NoSuchElementException("Objectif introuvable : $lensId")
        val sensorProfile = sensor.toEngine().let {
            if (advancedMode && cocOverrideMm != null) it.copy(circleOfConfusionMm = cocOverrideMm) else it
        }
        return StackInput(
            sensor = sensorProfile,
            lens = lens.toEngine(),
            aperture = aperture,
            magnification = magnification,
            subjectDepthMm = subjectDepthMm,
            overlap = overlap,
            safetyMarginMm = safetyMarginMm,
            wavelengthNm = if (advancedMode) wavelengthNm else 550.0,
            blurBudgetFactor = if (advancedMode) blurBudgetFactor else 1.0,
            secondsPerShot = if (advancedMode) secondsPerShot else null,
        )
    }
}

/** Système de focus bracketing (ex. « Canon Focus Bracketing », réglages 1 à 10). */
@Serializable
data class BracketingSystemDto(
    val id: String,
    val brand: String,
    val name: String,
    val minSetting: Int = 1,
    val maxSetting: Int = 10,
    val notes: String = "",
) {
    fun toEngine() = BracketingSystem(id, brand, name, minSetting, maxSetting, notes)
}

/** Déplacement mesuré pour un réglage, valable uniquement pour la combinaison boîtier/objectif/ouverture/grossissement indiquée. */
@Serializable
data class CalibrationDto(
    val id: String,
    val systemId: String,
    val cameraName: String,
    val lensName: String,
    val aperture: Double,
    val magnification: Double,
    val setting: Int,
    val measuredStepMm: Double,
    val source: String,
    /** Nom de [Reliability] : MANUFACTURER, PUBLISHED_STUDY, USER_MEASURED ou UNVERIFIED. */
    val reliability: String = "USER_MEASURED",
    val notes: String = "",
) {
    fun toEngine(): StepCalibration {
        val rel = Reliability.entries.firstOrNull { it.name == reliability }
            ?: throw IllegalArgumentException("Fiabilité inconnue : $reliability")
        return StepCalibration(id, systemId, cameraName, lensName, aperture, magnification, setting, measuredStepMm, source, rel, notes)
    }
}
