package focusstack.app

import focusstack.engine.StackResult

/** Paramètres et formules réellement utilisés pour ce résultat (affichés tels quels à l'utilisateur). */
fun parameterLines(r: StackResult): List<Pair<String, String>> {
    val i = r.input
    val p = i.lens.pupilRatio
    return listOf(
        "Ouverture nominale N" to "f/${plain(i.aperture, 1)}",
        "Grossissement m" to "${plain(i.magnification, 3)}×",
        "Rapport pupillaire P" to plain(p, 3) + if (p == 1.0) " (valeur par défaut, non renseignée)" else "",
        "Ouverture effective  N_eff = N · (1 + m/P)" to "f/${fmt(r.effectiveAperture, 2)}",
        "Longueur d'onde λ" to "${plain(i.wavelengthNm, 0)} nm",
        "Disque d'Airy  d = 2,44 · λ · N_eff" to "${fmt(r.airyDiskMm * 1000, 2)} µm (${fmt(r.diffractionToPixelRatio, 2)} pixels)",
        "Pas de pixel" to "${fmt(i.sensor.pixelPitchMm * 1000, 2)} µm",
        "Cercle de confusion c" to "${fmt(i.sensor.circleOfConfusionMm, 4)} mm",
        "Flou total toléré  B = c × ${plain(i.blurBudgetFactor, 2)}" to "${fmt(r.blurBudgetMm, 4)} mm",
        "DOF conventionnelle  2 · N_eff · c / m²" to "${fmt(r.conventionalDofMm, 3)} mm",
        "DOF exploitable  2 · N_eff · √(B² − d²) / m²" to "${fmt(r.usableDofMm, 3)} mm",
        "Pas maximal  s = DOF × (1 − recouvrement)" to "${fmt(r.requestedStepMm, 3)} mm",
        "Pas réel (réparti uniformément)" to "${fmt(r.effectiveStepMm, 3)} mm",
        "Zone à couvrir  D + 2 × marge" to "${fmt(r.totalCoverageMm, 3)} mm",
    )
}

/** Hypothèses et limites du modèle, rappelées à l'utilisateur. */
fun assumptionNotes(r: StackResult): List<String> = buildList {
    add("Modèle optique théorique (lentille mince, approximation paraxiale) : les valeurs sont des estimations, pas des mesures.")
    add("La profondeur de champ est supposée symétrique autour du plan de mise au point (approximation correcte vers m ≈ P).")
    add("Diffraction et défocalisation sont combinées en quadrature (approximation), avec un disque d'Airy à λ = ${plain(r.input.wavelengthNm, 0)} nm.")
    if (r.input.lens.pupilRatio == 1.0) {
        add("Le rapport pupillaire P n'est pas renseigné pour cet objectif : 1,0 est utilisé. À forts grossissements, une valeur réelle différente décale l'ouverture effective.")
    }
    add("La respiration de mise au point (variation du grossissement) n'est pas modélisée.")
    add("Le cercle de confusion est un critère conventionnel, pas une limite physique ; il se personnalise (profil ou mode avancé).")
}
