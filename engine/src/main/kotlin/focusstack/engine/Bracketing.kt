package focusstack.engine

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Fiabilité d'une calibration. Aucune valeur n'est jamais déduite d'un autre matériel. */
enum class Reliability { MANUFACTURER, PUBLISHED_STUDY, USER_MEASURED, UNVERIFIED }

/** Système propriétaire de focus bracketing (ex. incréments 1 à 10). Les réglages ne sont PAS des distances fixes. */
data class BracketingSystem(
    val id: String,
    val brand: String,
    val name: String,
    val minSetting: Int = 1,
    val maxSetting: Int = 10,
    val notes: String = "",
) {
    init {
        require(name.isNotBlank()) { "Nom du système vide" }
        require(minSetting <= maxSetting) { "Plage de réglages invalide" }
    }
}

/**
 * Déplacement mesuré (dans l'espace objet, en mm) pour UN réglage, UN boîtier, UN objectif,
 * UNE ouverture et UN grossissement. Ne s'applique jamais à une autre combinaison.
 */
data class StepCalibration(
    val id: String,
    val systemId: String,
    val cameraName: String,
    val lensName: String,
    val aperture: Double,
    val magnification: Double,
    val setting: Int,
    val measuredStepMm: Double,
    val source: String,
    val reliability: Reliability,
    val notes: String = "",
) {
    init {
        require(aperture > 0) { "Ouverture invalide" }
        require(magnification > 0) { "Grossissement invalide" }
        require(measuredStepMm > 0) { "Le déplacement mesuré doit être > 0" }
        require(source.isNotBlank()) { "La source de la mesure est obligatoire" }
    }
}

sealed interface BracketingPlan {
    /** Plan fondé sur une calibration documentée. */
    data class Calibrated(
        val calibration: StepCalibration,
        val setting: Int,
        val stepMm: Double,
        val shots: Int,
        /** Recouvrement réellement obtenu avec ce réglage (peut être négatif = trous). */
        val overlap: Double,
        val meetsRequestedOverlap: Boolean,
        val matchingCalibrations: Int,
    ) : BracketingPlan

    /** Aucune donnée fiable : seule l'estimation théorique est donnée, sans correspondance avec les réglages du boîtier. */
    data class NotCalibrated(
        val reason: String,
        val theoreticalStepMm: Double,
        val theoreticalShots: Int,
    ) : BracketingPlan
}

object BracketingPlanner {
    /** Tolérances de correspondance : ouverture (valeur absolue) et grossissement (relative). */
    const val APERTURE_TOLERANCE = 0.05
    const val MAGNIFICATION_TOLERANCE = 0.10
    private const val EPS = 1e-9

    fun plan(
        result: StackResult,
        system: BracketingSystem,
        calibrations: List<StepCalibration>,
        cameraName: String,
        lensName: String,
    ): BracketingPlan {
        if (result.status != StackStatus.OK) {
            return BracketingPlan.NotCalibrated("Séquence non calculable avec ces paramètres.", 0.0, 0)
        }
        val input = result.input
        val matches = calibrations.filter {
            it.systemId == system.id &&
                it.setting in system.minSetting..system.maxSetting &&
                it.cameraName.trim().equals(cameraName.trim(), ignoreCase = true) &&
                it.lensName.trim().equals(lensName.trim(), ignoreCase = true) &&
                abs(it.aperture - input.aperture) <= APERTURE_TOLERANCE &&
                abs(it.magnification - input.magnification) <= MAGNIFICATION_TOLERANCE * input.magnification
        }
        if (matches.isEmpty()) {
            return BracketingPlan.NotCalibrated(
                "Aucune calibration documentée pour « ${system.name} » avec $cameraName + $lensName à f/${input.aperture} et ${input.magnification}×. " +
                    "Aucune correspondance n'est supposée.",
                result.effectiveStepMm,
                result.numberOfShots,
            )
        }
        val byStepDesc = matches.sortedByDescending { it.measuredStepMm }
        val chosen = byStepDesc.firstOrNull { it.measuredStepMm <= result.requestedStepMm + EPS }
        val meets = chosen != null
        val cal = chosen ?: byStepDesc.last()
        return BracketingPlan.Calibrated(
            calibration = cal,
            setting = cal.setting,
            stepMm = cal.measuredStepMm,
            shots = shotsForStep(result, cal.measuredStepMm),
            overlap = 1.0 - cal.measuredStepMm / result.usableDofMm,
            meetsRequestedOverlap = meets,
            matchingCalibrations = matches.size,
        )
    }

    /** Nombre d'images pour couvrir la zone avec un pas fixe donné (première image au début de la zone). */
    fun shotsForStep(result: StackResult, stepMm: Double): Int {
        require(stepMm > 0)
        val cover = result.totalCoverageMm
        val dof = result.usableDofMm
        if (cover <= dof + EPS) return 1
        return max(1.0, ceil((cover - dof) / stepMm - EPS)).toInt() + 1
    }
}
