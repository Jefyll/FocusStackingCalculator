package focusstack.app

import focusstack.data.ProfileLibrary
import focusstack.data.ProjectDto
import focusstack.engine.StackCalculator
import focusstack.engine.StackResult

/** Contenu brut du formulaire (texte saisi). Le séparateur décimal peut être « , » ou « . ». */
data class FormFields(
    val sensorId: String,
    val lensId: String,
    val aperture: String = "5,6",
    val magnification: String = "1",
    val depthMm: String = "5",
    val overlapPct: String = "30",
    val marginMm: String = "0",
    val advanced: Boolean = false,
    val wavelengthNm: String = "550",
    val blurFactor: String = "1",
    val secondsPerShot: String = "",
    /** Cercle de confusion personnalisé (mm), mode avancé uniquement ; vide = celui de l'appareil. */
    val cocOverride: String = "",
    /** Système de focus bracketing choisi (vide = calcul théorique seul). */
    val systemId: String = "",
)

sealed interface Computation {
    data class Success(val result: StackResult) : Computation
    data class Invalid(val message: String) : Computation
}

object FormParser {
    private class FieldError(message: String) : Exception(message)

    fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun need(label: String, text: String): Double =
        parseNumber(text) ?: throw FieldError("« $label » : une valeur numérique est attendue.")

    fun compute(f: FormFields, library: ProfileLibrary): Computation = try {
        val project = ProjectDto(
            id = "live", name = "live",
            sensorId = f.sensorId, lensId = f.lensId,
            aperture = need("Ouverture", f.aperture),
            magnification = need("Grossissement", f.magnification),
            subjectDepthMm = need("Profondeur du sujet", f.depthMm),
            overlap = need("Chevauchement", f.overlapPct) / 100.0,
            safetyMarginMm = need("Marge de sécurité", f.marginMm),
            advancedMode = f.advanced,
            wavelengthNm = if (f.advanced) need("Longueur d'onde", f.wavelengthNm) else 550.0,
            blurBudgetFactor = if (f.advanced) need("Rigueur du flou", f.blurFactor) else 1.0,
            secondsPerShot = if (f.advanced && f.secondsPerShot.isNotBlank()) need("Temps par prise", f.secondsPerShot) else null,
            cocOverrideMm = if (f.advanced && f.cocOverride.isNotBlank()) need("Cercle de confusion", f.cocOverride) else null,
        )
        Computation.Success(StackCalculator.compute(project.toStackInput(library)))
    } catch (e: FieldError) {
        Computation.Invalid(e.message ?: "Valeur invalide.")
    } catch (e: IllegalArgumentException) {
        Computation.Invalid(e.message ?: "Valeurs invalides.")
    } catch (e: NoSuchElementException) {
        Computation.Invalid("Profil introuvable : choisissez un appareil et un objectif.")
    }
}
