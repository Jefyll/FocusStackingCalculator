package focusstack.engine

import kotlin.math.max
import kotlin.math.sqrt

/** Critère de netteté : ce que l'on considère comme « net ». */
enum class SharpnessCriterion {
    /** Netteté au pixel (image regardée à 100 %) : flou toléré = k pixels. Recommandé pour le focus stacking. */
    PIXEL,
    /** Critère photographique classique (tirage 8×10″ vu à 25 cm) : flou toléré = cercle de confusion du capteur. */
    PRINT,
}

/**
 * Formules optiques élémentaires. Toutes les longueurs en millimètres.
 * Ce sont des MODÈLES THÉORIQUES : voir docs/FORMULES.md pour hypothèses et limites.
 */
object Optics {

    /** Nombre de pixels du critère « pixel » par défaut. */
    const val DEFAULT_PIXEL_CRITERION = 2.0

    /** Ouverture effective N_eff = N · (1 + m / P). */
    fun effectiveAperture(nominal: Double, magnification: Double, pupilRatio: Double = 1.0): Double {
        require(nominal > 0 && magnification >= 0 && pupilRatio > 0)
        return nominal * (1.0 + magnification / pupilRatio)
    }

    /**
     * Profondeur de champ totale conventionnelle : DOF = 2 · N_eff · c / m².
     * (équivalent à 2·N·c·(1 + m/P)/m²). Symétrique autour du plan de mise au point.
     */
    fun conventionalDofMm(effectiveAperture: Double, cocMm: Double, magnification: Double): Double {
        require(magnification > 0) { "Le grossissement doit être > 0" }
        return 2.0 * effectiveAperture * cocMm / (magnification * magnification)
    }

    /** Diamètre du disque d'Airy (mm) : d = 2,44 · λ · N_eff. */
    fun airyDiskDiameterMm(effectiveAperture: Double, wavelengthMm: Double): Double =
        2.44 * wavelengthMm * effectiveAperture

    /** Flou toléré (mm) selon le critère choisi, avant prise en compte de la diffraction. */
    fun criterionBlurMm(sensor: SensorProfile, criterion: SharpnessCriterion, pixels: Double, factor: Double = 1.0): Double =
        factor * when (criterion) {
            SharpnessCriterion.PIXEL -> pixels * sensor.pixelPitchMm
            SharpnessCriterion.PRINT -> sensor.circleOfConfusionMm
        }

    /**
     * Défocalisation équivalente imposée par la diffraction : 2 · λ · N_eff (mm).
     *
     * Issue de la profondeur de foyer de diffraction ±2·λ·N_eff² (critère de Rayleigh, quart d'onde) :
     * en dessous de ce flou, une défocalisation n'est plus distinguable de la diffraction.
     */
    fun diffractionBlurMm(effectiveAperture: Double, wavelengthMm: Double): Double =
        2.0 * wavelengthMm * effectiveAperture

    /**
     * Flou de défocalisation réellement toléré : le plus grand du critère et du flou de diffraction.
     * Fermer le diaphragme augmente donc toujours la profondeur de champ (jamais d'effondrement à zéro),
     * mais au prix d'une image globalement plus douce (voir [retainedResolutionPct]).
     */
    fun usableBlurMm(criterionMm: Double, diffractionMm: Double): Double = max(criterionMm, diffractionMm)

    /** Profondeur de champ exploitable (mm) en macro : 2 · N_eff · c_use / m². */
    fun usableDofMm(effectiveAperture: Double, usableBlurMm: Double, magnification: Double): Double =
        conventionalDofMm(effectiveAperture, usableBlurMm, magnification)

    /** Part de la résolution du capteur conservée malgré la diffraction (indicatif, %). */
    fun retainedResolutionPct(pixelPitchMm: Double, airyMm: Double): Double =
        100.0 * pixelPitchMm / sqrt(pixelPitchMm * pixelPitchMm + airyMm * airyMm)

    /**
     * Ouverture nominale la plus fermée « conseillée » : au-delà, le flou de diffraction (2·λ·N_eff)
     * dépasse deux fois le critère pixel par défaut (soit λ·N_eff > 2 pixels) et l'image s'adoucit nettement.
     * Heuristique de compromis netteté / nombre de prises, pas une limite physique.
     */
    fun recommendedMaxAperture(
        sensor: SensorProfile,
        lens: LensProfile,
        magnification: Double,
        wavelengthMm: Double,
    ): Double? {
        val limitEff = DEFAULT_PIXEL_CRITERION * sensor.pixelPitchMm / wavelengthMm
        return standardAperturesFor(lens)
            .filter { effectiveAperture(it, magnification, lens.pupilRatio) <= limitEff + 1e-9 }
            .maxOrNull()
    }

    /** Grossissement à partir de la largeur du champ photographié : m = largeur capteur / largeur du champ. */
    fun magnificationFromFieldWidth(sensorWidthMm: Double, fieldWidthMm: Double): Double {
        require(sensorWidthMm > 0 && fieldWidthMm > 0) { "Largeur du champ invalide" }
        return sensorWidthMm / fieldWidthMm
    }

    /**
     * Distance sujet → objectif (u, mm) à partir de la distance sujet → capteur (D, mm, repère ⦵ du boîtier),
     * modèle de lentille mince : D = u + v avec 1/u + 1/v = 1/f, d'où u = (D + √(D² − 4·D·f)) / 2.
     */
    fun objectDistanceFromSensorDistance(sensorDistanceMm: Double, focalMm: Double): Double {
        require(sensorDistanceMm >= 4 * focalMm) { "Distance inférieure à la distance minimale théorique (4 × focale)" }
        return (sensorDistanceMm + sqrt(sensorDistanceMm * sensorDistanceMm - 4 * sensorDistanceMm * focalMm)) / 2.0
    }

    /** Inverse de [objectDistanceFromSensorDistance] : D = u² / (u − f). Infini si u est infini. */
    fun sensorDistanceFromObjectDistance(objectDistanceMm: Double, focalMm: Double): Double {
        if (objectDistanceMm.isInfinite()) return Double.POSITIVE_INFINITY
        require(objectDistanceMm > focalMm)
        return objectDistanceMm * objectDistanceMm / (objectDistanceMm - focalMm)
    }

    /** Grossissement pour un sujet à la distance u de l'objectif : m = f / (u − f). */
    fun magnificationAtObjectDistance(objectDistanceMm: Double, focalMm: Double): Double =
        if (objectDistanceMm.isInfinite()) 0.0 else focalMm / (objectDistanceMm - focalMm)
}
