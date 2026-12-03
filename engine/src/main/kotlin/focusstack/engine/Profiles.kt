package focusstack.engine

/** Profil de capteur. Toutes les longueurs sont en millimètres. */
data class SensorProfile(
    val name: String,
    val widthMm: Double,
    val heightMm: Double,
    val widthPx: Int,
    val heightPx: Int,
    /** Cercle de confusion de référence (mm), critère de netteté conventionnel. */
    val circleOfConfusionMm: Double,
) {
    init {
        require(widthMm > 0 && heightMm > 0) { "Dimensions du capteur invalides" }
        require(widthPx > 0 && heightPx > 0) { "Résolution du capteur invalide" }
        require(circleOfConfusionMm > 0) { "Cercle de confusion invalide" }
    }

    /** Pas de pixel (mm), calculé sur la largeur. */
    val pixelPitchMm: Double get() = widthMm / widthPx
    val megapixels: Double get() = widthPx.toDouble() * heightPx / 1e6
}

/**
 * Profil d'objectif. Le grossissement n'est volontairement PAS fixé ici :
 * il est renseigné pour chaque configuration ([StackInput.magnification]).
 */
data class LensProfile(
    val name: String,
    val focalLengthMm: Double,
    val maxAperture: Double,
    val minAperture: Double = 32.0,
    val maxMagnification: Double? = null,
    /** Grandissement pupillaire P = diamètre pupille de sortie / pupille d'entrée. 1.0 par défaut (objectif symétrique). */
    val pupilRatio: Double = 1.0,
) {
    init {
        require(focalLengthMm > 0) { "Focale invalide" }
        require(maxAperture > 0 && minAperture >= maxAperture) { "Plage d'ouvertures invalide" }
        require(pupilRatio > 0) { "Grandissement pupillaire invalide" }
    }
}

/** Profils prédéfinis du cahier des charges (modifiables par l'utilisateur dans l'application). */
object Presets {
    val canonEosR7 = SensorProfile(
        name = "Canon EOS R7",
        widthMm = 22.3, heightMm = 14.8,
        widthPx = 6960, heightPx = 4640,
        circleOfConfusionMm = 0.019,
    )

    val canonRf100Macro = LensProfile(
        name = "Canon RF100mm F2.8 L Macro IS USM",
        focalLengthMm = 100.0,
        maxAperture = 2.8,
        minAperture = 32.0,
        maxMagnification = 1.4,
        pupilRatio = 1.0,
    )
}
