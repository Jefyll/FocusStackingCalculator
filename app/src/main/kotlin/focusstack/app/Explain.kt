package focusstack.app

import focusstack.engine.StackResult
import focusstack.engine.StackStatus

/** Explique en langage clair pourquoi le moteur recommande ce nombre de prises. */
fun explain(r: StackResult): String {
    if (r.status == StackStatus.DIFFRACTION_LIMITED) {
        return "À f/${fmt(r.input.aperture, 1)} et ${fmt(r.input.magnification, 2)}×, le disque d'Airy (${fmt(r.airyDiskMm * 1000, 1)} µm) " +
            "dépasse à lui seul le flou toléré (${fmt(r.blurBudgetMm * 1000, 1)} µm) : aucune profondeur de champ exploitable. Ouvrez le diaphragme."
    }
    if (r.status == StackStatus.TOO_MANY_SHOTS) {
        return "Le nombre de prises dépasse la limite de 100 000 prises. Ouvrez le diaphragme ou réduisez la profondeur du sujet."
    }
    val dof = fmt(r.usableDofMm, 3)
    val cover = fmt(r.totalCoverageMm, 2)
    val head = if (r.numberOfShots == 1) {
        "La profondeur de champ exploitable ($dof mm) couvre à elle seule les $cover mm à couvrir : une seule prise suffit."
    } else {
        "Chaque prise est nette sur $dof mm (diffraction incluse). Pour couvrir $cover mm avec au moins " +
            "${fmt(r.input.overlap * 100, 0)} % de recouvrement, on avance d'au plus ${fmt(r.requestedStepMm, 3)} mm entre deux prises. " +
            "Soit (${cover} − $dof) ÷ ${fmt(r.requestedStepMm, 3)}, arrondi au supérieur, plus la première prise : ${r.numberOfShots} prises, " +
            "réparties au pas réel de ${fmt(r.effectiveStepMm, 3)} mm (recouvrement effectif ${fmt(r.effectiveOverlap * 100, 1)} %)."
    }
    val tradeoff = " Compromis : fermer le diaphragme élargit la profondeur de champ (moins de prises) mais la diffraction " +
        "(Airy ${fmt(r.airyDiskMm * 1000, 1)} µm, soit ${fmt(r.diffractionToPixelRatio, 1)} pixels) réduit la netteté globale."
    return head + tradeoff
}

