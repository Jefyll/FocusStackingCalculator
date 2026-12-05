package focusstack.app

import focusstack.engine.DistanceResult
import focusstack.engine.StackResult
import focusstack.engine.StackStatus
import kotlin.math.abs

/** Distance lisible en mètres (∞ pour l'infini), précision adaptée à l'ordre de grandeur. */
fun fmtDistance(mm: Double): String = when {
    mm.isInfinite() -> "∞"
    mm < 1000.0 -> "${fmt(mm / 1000.0, 3)} m"
    mm < 10000.0 -> "${fmt(mm / 1000.0, 2)} m"
    else -> "${fmt(mm / 1000.0, 1)} m"
}

/** Explique en langage clair pourquoi le moteur recommande ce nombre de prises (mode macro). */
fun explain(r: StackResult): String {
    when (r.status) {
        StackStatus.TOO_MANY_SHOTS ->
            return "Le nombre de prises dépasse la limite de 100 000 prises. Fermez le diaphragme ou réduisez la profondeur du sujet."
        StackStatus.RAIL_TOO_COARSE -> return r.warnings.last()
        StackStatus.OK -> Unit
    }
    val dof = fmt(r.usableDofMm, 3)
    val cover = fmt(r.totalCoverageMm, 2)
    val head = if (r.numberOfShots == 1) {
        "La profondeur de champ exploitable ($dof mm) couvre à elle seule les $cover mm à couvrir : une seule prise suffit."
    } else {
        "Chaque prise est nette sur $dof mm. Pour couvrir $cover mm avec au moins ${fmt(r.input.overlap * 100, 0)} % de " +
            "recouvrement, on avance d'au plus ${fmt(r.requestedStepMm, 3)} mm entre deux prises : ${r.numberOfShots} prises " +
            "au pas réel de ${fmt(r.effectiveStepMm, 3)} mm (recouvrement effectif ${fmt(r.effectiveOverlap * 100, 1)} %)."
    }
    return head + " " + tradeoff(r.diffractionDominated, r.input.aperture, r.recommendedMaxAperture)
}

/** Explication du mode produit / paysage. */
fun explainDistance(r: DistanceResult): String {
    if (r.status == StackStatus.TOO_MANY_SHOTS) {
        return "Le nombre de prises dépasse la limite de 100 000 prises : fermez le diaphragme ou réduisez la plage de distances."
    }
    val range = "de ${fmtDistance(r.input.nearMm)} à ${fmtDistance(r.input.farMm)}"
    val head = if (r.numberOfShots == 1) {
        "À f/${plain(r.input.aperture, 1)}, une seule mise au point (${fmtDistance(r.shots[0].focusDistanceMm)}) rend net $range."
    } else {
        "La zone nette de chaque prise est courte de près et s'allonge avec la distance : les mises au point sont donc " +
            "serrées devant et espacées au loin. Il faut ${r.numberOfShots} prises pour couvrir $range avec au moins " +
            "${fmt(r.input.overlap * 100, 0)} % de recouvrement. Hyperfocale à f/${plain(r.input.aperture, 1)} : ${fmtDistance(r.hyperfocalMm)}."
    }
    return head + " " + tradeoff(r.diffractionDominated, r.input.aperture, r.recommendedMaxAperture)
}

private fun tradeoff(diffractionDominated: Boolean, aperture: Double, recommended: Double?): String {
    val rec = recommended?.let { " Ouverture conseillée : f/${plain(it, 1)} au plus fermé." } ?: ""
    return if (diffractionDominated) {
        "À f/${plain(aperture, 1)}, c'est la diffraction qui limite la netteté : fermer davantage réduit le nombre de prises " +
            "mais rend l'image plus douce.$rec"
    } else {
        "Fermer le diaphragme réduirait le nombre de prises, au prix d'un peu de diffraction.$rec"
    }
}

/** Mode d'emploi pas à pas pour une séquence macro sur rail. */
fun procedureMacro(r: StackResult): List<String> {
    if (r.status != StackStatus.OK) return emptyList()
    val i = r.input
    val steps = mutableListOf(
        "Préparation : appareil sur rail macro et trépied stable, objectif en mise au point manuelle (MF), stabilisation coupée, " +
            "mode M à f/${plain(i.aperture, 1)}, retardateur 2 s ou obturateur électronique. Réglez le grossissement à " +
            "${plain(i.magnification, 2)}× puis ne touchez plus à la bague : c'est le rail qui fait la mise au point.",
    )
    if (r.numberOfShots == 1) {
        steps += "Avec le rail, faites la mise au point au milieu du sujet (${fmt(i.subjectDepthMm / 2, 2)} mm derrière son point le plus proche) et déclenchez : une prise suffit."
        return steps
    }
    val offset = r.firstFocusOffsetMm
    val move = when {
        abs(offset) < 0.0005 -> "c'est la position de la prise n° 1"
        offset > 0 -> "puis avancez l'appareil de ${fmt(offset, 3)} mm vers le sujet : c'est la prise n° 1"
        else -> "puis reculez l'appareil de ${fmt(-offset, 3)} mm : c'est la prise n° 1"
    }
    steps += "Point de départ : avec le rail, rendez tout juste net le point le plus proche du sujet (loupe + focus peaking), $move."
    steps += "Rattrapage du jeu : avant la 1re prise, reculez d'environ 1 mm puis revenez au point de départ en avançant. " +
        "Ensuite, ne déplacez plus le rail que dans ce sens."
    val rail = r.railStepsPerMove?.let { " (soit $it pas du rail)" } ?: ""
    steps += "Séquence : déclenchez, avancez de ${fmt(r.effectiveStepMm, 3)} mm$rail, déclenchez… " +
        "${r.numberOfShots} prises au total, pour une course de ${fmt(r.totalTravelMm, 3)} mm."
    steps += "Vérification : sur la dernière prise, l'arrière du sujet doit être net. Sinon, ajoutez une ou deux prises au même pas."
    return steps
}

/** Mode d'emploi pas à pas pour une séquence produit / paysage (mise au point à la bague). */
fun procedureDistance(r: DistanceResult): List<String> {
    if (r.status != StackStatus.OK) return emptyList()
    val i = r.input
    val first = r.shots.first()
    val last = r.shots.last()
    val steps = mutableListOf(
        "Préparation : trépied stable, objectif en mise au point manuelle (MF), stabilisation coupée, mode M à " +
            "f/${plain(i.aperture, 1)}, ISO bas, retardateur 2 s. Gardez le même cadrage et la même exposition pour toutes les prises.",
        "Distances : elles se mesurent depuis le repère ⦵ gravé sur le dessus du boîtier (plan du capteur), au mètre ruban " +
            "ou au télémètre. Repérez dans la scène un élément situé à chaque distance du tableau pour y faire la mise au point.",
    )
    if (r.numberOfShots == 1) {
        steps += "Faites la mise au point à ${fmtDistance(first.focusDistanceMm)} et déclenchez : la zone nette va de " +
            "${fmtDistance(first.sharpNearMm)} à ${fmtDistance(first.sharpFarMm)}."
        return steps
    }
    steps += "Prises une par une : mettez au point successivement aux ${r.numberOfShots} distances du tableau, du plus proche " +
        "(${fmtDistance(first.focusDistanceMm)}) au plus lointain (${fmtDistance(last.focusDistanceMm)}), en vérifiant à la loupe."
    steps += "Avec le bracketing de mise au point du boîtier (disponible sur le R7) : faites la mise au point à " +
        "${fmtDistance(first.focusDistanceMm)}, réglez au moins ${r.numberOfShots + 2} vues. L'incrément du boîtier n'est pas " +
        "exprimé en mètres : faites un essai, vérifiez que les zones nettes se recouvrent et que la dernière vue atteint " +
        "${fmtDistance(i.farMm)} ; sinon, réduisez l'incrément ou augmentez le nombre de vues."
    steps += "Scène en extérieur : enchaînez vite (vent, nuages, lumière qui change)."
    return steps
}
