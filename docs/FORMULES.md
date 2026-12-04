# Formules du moteur optique (v0.1)

Toutes les longueurs sont en millimètres. **Tous les résultats sont des estimations théoriques**, jamais des mesures physiques exactes.

## Entrées
- `N` ouverture nominale, `m` grossissement (saisi à chaque configuration, jamais fixé), `P` grandissement pupillaire (1,0 par défaut, réglable dans le profil d'objectif).
- `c` cercle de confusion de référence du capteur, `p` pas de pixel = largeur du capteur / nombre de pixels.
- `λ` longueur d'onde (550 nm par défaut), `D` profondeur du sujet, `M` marge de sécurité (de chaque côté), `o` chevauchement demandé (0 à 0,95).

## Formules
1. Ouverture effective : `N_eff = N · (1 + m / P)`
2. DOF conventionnelle : `DOF_conv = 2 · N_eff · c / m²` (équivalent à `2·N·c·(1+m/P)/m²`)
3. Disque d'Airy : `d = 2,44 · λ · N_eff`
4. Budget de flou : `B = c · k` (`k` = facteur de rigueur, 1,0 par défaut)
5. DOF exploitable : `c_geo = √(B² − d²)`, puis `DOF_use = 2 · N_eff · c_geo / m²`. Si `d ≥ B` : statut `DIFFRACTION_LIMITED`, aucune prise calculée.
6. Pas recommandé : `s = DOF_use · (1 − o)`
7. Zone à couvrir : `L = D + 2M`
8. Nombre de prises : si `L ≤ DOF_use` alors 1, sinon `n = max(1, ⌈(L − DOF_use)/s⌉) + 1`
9. Pas réel : `s_eff = (L − DOF_use)/(n − 1)` (≤ `s`) ; le dernier plan atteint exactement la fin de la zone.
10. Chevauchement effectif : `1 − s_eff/DOF_use` (toujours ≥ `o`).
11. Résolution conservée (indicatif) : `100 · p / √(p² + d²)` %.

## Garantie de couverture
Premier centre `z₁ = −M + DOF_use/2`, centres suivants `z_i = z₁ + (i−1)·s_eff`. Les zones nettes `[z_i ± DOF_use/2]` se recouvrent toutes et couvrent `[−M ; D+M]`. Ceci est vérifié par des tests sur des milliers de combinaisons (capteurs, ouvertures, rapports, chevauchements, profondeurs, marges).

## Limites connues
- La DOF est supposée **symétrique** autour du plan de mise au point ; elle est asymétrique pour `m < 1` (≈ 1/3 devant, 2/3 derrière à l'infini).
- Le modèle de disque d'Airy suppose une pupille circulaire, une lumière monochromatique et des aberrations négligeables. La diffraction et la défocalisation sont additionnées en quadrature : c'est une approximation, pas une convolution exacte.
- `P` est rarement publié par les fabricants ; la valeur 1,0 est une approximation. Pour un objectif macro interne à mise au point par groupes flottants, `m` effectif peut différer de la valeur réglée.
- Le cercle de confusion est un critère conventionnel (visualisation en 8×10″ à 25 cm) et non une limite physique.
- Les distances sont celles du plan de netteté dans l'espace objet ; la conversion en course de rail ou de bague de mise au point dépend du matériel (hors périmètre).
- La mise au point peut « respirer » (variation du grossissement) selon l'objectif : à vérifier par une séquence de test.

## Risque de zones non couvertes
La couverture mathématique garantie suppose que la profondeur de champ réelle égale celle du calcul. Pour mesurer la sensibilité à une erreur, on simule une profondeur de champ réelle `a = DOF_use · (1 − e)` et on cherche les parties du SUJET `[0 ; D]` situées hors de toutes les zones `[z_i ± a/2]`.

- Tolérance : plus grande erreur `e` pour laquelle tout le sujet reste couvert. Elle est calculée par dichotomie sur la simulation (la couverture ne peut que diminuer quand `e` augmente), donc elle est exacte et cohérente avec le graphique.
- Conditions suffisantes en forme fermée : plusieurs images, `e ≤ min(recouvrement effectif ; 2·M / DOF_use)` ; une image, `e ≤ 1 − D / DOF_use`. La tolérance exacte est toujours au moins égale à ces valeurs (elle les dépasse quand le sujet est bien moins profond que les marges, car un trou peut alors apparaître dans la marge, hors du sujet).
- Niveau indicatif (seuils heuristiques, non issus de la physique) : élevé sous 10 % de tolérance, modéré sous 20 %.

## Limites aux forts grossissements
Les formules de lentille mince (approximation paraxiale) deviennent moins fiables quand l'ouverture effective est très grande (N_eff < 4 : l'application avertit). Le rapport pupillaire P, rarement publié, vaut 1,0 par défaut ; la respiration de mise au point (variation de m pendant la mise au point) n'est pas modélisée. La profondeur de champ est supposée symétrique ; elle ne l'est qu'approximativement vers m ≈ P.

## Validation (phase 2)
`ReferenceValidationTest` compare la formule du moteur au modèle exact de lentille mince (distance hyperfocale), calculé indépendamment : écart relatif < 0,5 % sur 126 combinaisons (N de f/2,8 à f/22, m de 0,1 à 2, trois cercles de confusion, f = 100 mm), avec des valeurs de référence figées dans les tests. L'écart observé est d'environ 0,2 % au maximum, et il croît pour les grandes valeurs de N·c/(m·f) (faible grossissement, petite ouverture). Les valeurs ci-dessus valident le modèle de calcul, pas le comportement d'un objectif réel : seule une séquence de test sur le matériel peut le faire.

## Références
Formule macro `DOF = 2Nc(1+m/P)/m²` et formule exacte via l'hyperfocale (Wikipedia « Depth of field », Cambridge in Colour, Allen & Triantaphillidou, *The Manual of Photography*) ; disque d'Airy (Hecht, *Optics*).
