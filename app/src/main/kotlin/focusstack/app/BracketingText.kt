package focusstack.app

import focusstack.engine.BracketingPlan
import focusstack.engine.BracketingSystem
import focusstack.engine.Reliability

/** Texte du plan de focus bracketing : n'affiche jamais de correspondance sans calibration documentée. */
fun describePlan(plan: BracketingPlan, system: BracketingSystem): List<String> = when (plan) {
    is BracketingPlan.Calibrated -> buildList {
        val c = plan.calibration
        add("Réglage recommandé : ${plan.setting} (échelle ${system.minSetting} à ${system.maxSetting}).")
        add("Déplacement mesuré pour ce réglage : ${fmt(plan.stepMm, 4)} mm — ${reliabilityLabel(c.reliability.name)}, source : ${c.source}.")
        add("Nombre d'images avec ce réglage : ${plan.shots} · recouvrement obtenu : ${fmt(plan.overlap * 100, 1)} %.")
        if (!plan.meetsRequestedOverlap) {
            add("Attention : tous les réglages calibrés dépassent le pas recommandé ; le recouvrement demandé n'est pas garanti" +
                if (plan.overlap < 0) " et des zones restent non couvertes." else ".")
        }
        if (c.reliability == Reliability.UNVERIFIED) add("Calibration non vérifiée : à confirmer par une séquence test.")
        add("Cette calibration ne vaut que pour ce boîtier, cet objectif, cette ouverture et ce grossissement (${plan.matchingCalibrations} calibration(s) correspondante(s)).")
    }
    is BracketingPlan.NotCalibrated -> buildList {
        add(plan.reason)
        if (plan.theoreticalShots > 0) {
            add("Estimation théorique seule : pas de ${fmt(plan.theoreticalStepMm, 3)} mm dans l'espace objet, soit ${plan.theoreticalShots} images. " +
                "Elle ne dit pas quel réglage du boîtier utiliser.")
        }
        add("Pour obtenir un réglage fiable, mesurez-le et ajoutez-le dans Gérer les profils → Calibrations.")
    }
}
