package focusstack.engine

import kotlin.math.sqrt

/**
 * Formules optiques élémentaires. Toutes les longueurs en millimètres.
 * Ce sont des MODÈLES THÉORIQUES : voir docs/FORMULES.md pour hypothèses et limites.
 */
object Optics {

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

    /**
     * Profondeur de champ exploitable pour un stacking de haute qualité.
     *
     * Le flou total toléré [blurBudgetMm] est partagé entre diffraction et défocalisation
     * géométrique, additionnées en quadrature : budget² = airy² + c_geo².
     * Retourne 0.0 si la diffraction consomme à elle seule tout le budget.
     */
    fun usableDofMm(
        effectiveAperture: Double,
        blurBudgetMm: Double,
        airyMm: Double,
        magnification: Double,
    ): Double {
        require(magnification > 0)
        if (airyMm >= blurBudgetMm) return 0.0
        val cGeo = sqrt(blurBudgetMm * blurBudgetMm - airyMm * airyMm)
        return 2.0 * effectiveAperture * cGeo / (magnification * magnification)
    }
}
