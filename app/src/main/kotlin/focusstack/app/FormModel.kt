package focusstack.app

import focusstack.data.ProfileLibrary
import focusstack.data.ProjectDto
import focusstack.engine.DistanceCalculator
import focusstack.engine.DistanceInput
import focusstack.engine.DistanceResult
import focusstack.engine.Optics
import focusstack.engine.SharpnessCriterion
import focusstack.engine.StackCalculator
import focusstack.engine.StackResult

/** Type de prise de vue : il détermine la façon de décrire la scène et de déplacer la mise au point. */
enum class ShootingMode {
    /** Macro sur rail : grossissement + profondeur du sujet en mm ; on déplace l'appareil. */
    MACRO,
    /** Produit / paysage : distances depuis le capteur ; on tourne la bague de mise au point. */
    DISTANCE,
}

/** Contenu brut du formulaire (texte saisi). Le séparateur décimal peut être « , » ou « . ». */
data class FormFields(
    val sensorId: String,
    val lensId: String,
    val mode: ShootingMode = ShootingMode.MACRO,
    val aperture: String = "5,6",
    val magnification: String = "1",
    /** Optionnel : largeur du champ photographié (mm). Si renseignée, elle remplace le grossissement. */
    val fieldWidthMm: String = "",
    val depthMm: String = "5",
    val overlapPct: String = "30",
    val marginMm: String = "0",
    /** Optionnel : plus petit pas du rail (mm), pour un rail motorisé ou gradué. */
    val railStepMm: String = "",
    /** Mode distances : plan le plus proche et le plus lointain, en mètres depuis le capteur. */
    val nearM: String = "0,6",
    val farM: String = "1",
    val toInfinity: Boolean = false,
    /** Critère « tirage » (cercle de confusion) au lieu du critère pixel. */
    val printCriterion: Boolean = false,
    val advanced: Boolean = false,
    val pixelCriterion: String = "2",
    val wavelengthNm: String = "550",
    val blurFactor: String = "1",
    val secondsPerShot: String = "",
)

sealed interface Computation {
    data class Success(val result: StackResult) : Computation
    data class DistanceSuccess(val result: DistanceResult) : Computation
    data class Invalid(val message: String) : Computation
}

object FormParser {
    private class FieldError(message: String) : Exception(message)

    fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun need(label: String, text: String): Double =
        parseNumber(text) ?: throw FieldError("« $label » : une valeur numérique est attendue.")

    private fun optional(label: String, text: String): Double? = if (text.isBlank()) null else need(label, text)

    /** Grossissement effectif : déduit de la largeur du champ si elle est renseignée, sinon saisi directement. */
    fun magnification(f: FormFields, library: ProfileLibrary): Double? {
        val field = parseNumber(f.fieldWidthMm)
        val sensor = library.sensors.firstOrNull { it.id == f.sensorId } ?: return null
        return if (field != null && field > 0) Optics.magnificationFromFieldWidth(sensor.widthMm, field) else parseNumber(f.magnification)
    }

    fun compute(f: FormFields, library: ProfileLibrary): Computation = try {
        when (f.mode) {
            ShootingMode.MACRO -> computeMacro(f, library)
            ShootingMode.DISTANCE -> computeDistance(f, library)
        }
    } catch (e: FieldError) {
        Computation.Invalid(e.message ?: "Valeur invalide.")
    } catch (e: IllegalArgumentException) {
        Computation.Invalid(e.message ?: "Valeurs invalides.")
    } catch (e: NoSuchElementException) {
        Computation.Invalid("Profil introuvable : choisissez un appareil et un objectif.")
    }

    private fun criterion(f: FormFields) = if (f.printCriterion) SharpnessCriterion.PRINT else SharpnessCriterion.PIXEL

    private fun computeMacro(f: FormFields, library: ProfileLibrary): Computation {
        val m = if (f.fieldWidthMm.isNotBlank()) {
            val sensor = library.sensors.firstOrNull { it.id == f.sensorId } ?: throw NoSuchElementException()
            Optics.magnificationFromFieldWidth(sensor.widthMm, need("Largeur du champ", f.fieldWidthMm))
        } else {
            need("Grossissement", f.magnification)
        }
        val project = ProjectDto(
            id = "live", name = "live",
            sensorId = f.sensorId, lensId = f.lensId,
            aperture = need("Ouverture", f.aperture),
            magnification = m,
            subjectDepthMm = need("Profondeur du sujet", f.depthMm),
            overlap = need("Chevauchement", f.overlapPct) / 100.0,
            safetyMarginMm = need("Marge de sécurité", f.marginMm),
            advancedMode = f.advanced,
            wavelengthNm = if (f.advanced) need("Longueur d'onde", f.wavelengthNm) else 550.0,
            blurBudgetFactor = if (f.advanced) need("Rigueur du flou", f.blurFactor) else 1.0,
            secondsPerShot = if (f.advanced) optional("Temps par prise", f.secondsPerShot) else null,
            criterion = criterion(f).name,
            pixelCriterion = if (f.advanced) need("Critère en pixels", f.pixelCriterion) else 2.0,
            railStepMm = optional("Pas minimal du rail", f.railStepMm),
        )
        return Computation.Success(StackCalculator.compute(project.toStackInput(library)))
    }

    private fun computeDistance(f: FormFields, library: ProfileLibrary): Computation {
        val sensor = library.sensors.firstOrNull { it.id == f.sensorId } ?: throw NoSuchElementException()
        val lens = library.lenses.firstOrNull { it.id == f.lensId } ?: throw NoSuchElementException()
        val input = DistanceInput(
            sensor = sensor.toEngine(),
            lens = lens.toEngine(),
            aperture = need("Ouverture", f.aperture),
            nearMm = need("Distance la plus proche", f.nearM) * 1000.0,
            farMm = if (f.toInfinity) Double.POSITIVE_INFINITY else need("Distance la plus éloignée", f.farM) * 1000.0,
            overlap = need("Chevauchement", f.overlapPct) / 100.0,
            wavelengthNm = if (f.advanced) need("Longueur d'onde", f.wavelengthNm) else 550.0,
            blurBudgetFactor = if (f.advanced) need("Rigueur du flou", f.blurFactor) else 1.0,
            secondsPerShot = if (f.advanced) optional("Temps par prise", f.secondsPerShot) else null,
            criterion = criterion(f),
            pixelCriterion = if (f.advanced) need("Critère en pixels", f.pixelCriterion) else 2.0,
        )
        return Computation.DistanceSuccess(DistanceCalculator.compute(input))
    }
}
