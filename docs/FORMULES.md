# Formules du moteur optique (v0.4)

Toutes les longueurs sont en millimètres. **Tous les résultats sont des estimations théoriques**, jamais des mesures physiques exactes.

## Entrées
- `N` ouverture nominale, `m` grossissement, `P` grandissement pupillaire (1,0 par défaut, réglable dans le profil d'objectif), `f` focale.
- `c` cercle de confusion du capteur, `p` pas de pixel = largeur du capteur / nombre de pixels.
- `λ` longueur d'onde (550 nm par défaut), `D` profondeur du sujet, `M` marge de sécurité (de chaque côté), `o` chevauchement demandé (0 à 0,95).

## Critère de netteté et diffraction (v0.4)
1. Ouverture effective : `N_eff = N · (1 + m / P)`
2. Flou toléré par le critère : `B = k_px · p` (critère **pixel**, défaut, `k_px` = 2) ou `B = c` (critère **tirage**), multiplié par le facteur de rigueur.
3. Flou équivalent de diffraction : `B_d = 2 · λ · N_eff`. Il découle de la profondeur de foyer de diffraction `±2·λ·N_eff²` (critère de Rayleigh, quart d'onde) : une défocalisation plus faible n'est pas distinguable de la diffraction.
4. Flou retenu : `B_u = max(B, B_d)`. **La profondeur de champ croît donc toujours quand on ferme**, mais l'image devient plus douce.
   *Ancien modèle (v0.3)* : `√(B² − d_Airy²)`. Il faisait tomber la profondeur de champ à zéro (f/8 à 1:1 sur R7 → « aucune prise »), ce qui est physiquement faux : il a été abandonné.
5. Ouverture conseillée : la plus fermée des ouvertures de l'objectif telle que `λ · N_eff ≤ 2 · p` (flou de diffraction ≤ deux fois le critère pixel). Heuristique de compromis, pas une limite physique. R7 à 1:1 → f/5,6.
6. Disque d'Airy `d = 2,44 · λ · N_eff` et résolution conservée `100 · p / √(p² + d²)` % : indicateurs seulement.

## Mode macro (rail, grossissement connu)
7. DOF conventionnelle (affichage) : `2 · N_eff · c / m²` ; DOF exploitable : `DOF = 2 · N_eff · B_u / m²`.
8. Pas recommandé : `s = DOF · (1 − o)` ; zone à couvrir : `L = D + 2M`.
9. Nombre de prises : 1 si `L ≤ DOF`, sinon `n = max(1, ⌈(L − DOF)/s⌉) + 1` ; pas réel `s_eff = (L − DOF)/(n − 1)`.
10. Rail à pas fixe `q` (optionnel) : pas = plus grand multiple de `q` ≤ `s` pour trouver `n`, puis plus petit multiple de `q` couvrant la zone avec ces `n` prises. Si `q > s` : statut `RAIL_TOO_COARSE`.
11. Grossissement depuis le champ photographié : `m = largeur du capteur / largeur visible`.
12. Point de départ : 1er plan à `z₁ = −M + DOF/2` derrière le point le plus proche du sujet ; plans suivants `z_i = z₁ + (i−1)·s_eff`.

## Mode produit / paysage (distances, mise au point à la bague)
13. Distances **mesurées depuis le plan du capteur** (repère ⦵ du boîtier). Lentille mince : `D = u + v`, d'où `u = (D + √(D² − 4·D·f))/2` (exige `D ≥ 4f`) et `m = f/(u − f)`.
14. En variable `x = 1/u`, une mise au point à `u` donne un flou `b = (f/N)·v·|1/u' − 1/u|`. La zone nette est `[x − δ ; x + δ]` avec `δ = B_u · N · (u − f)/(f² · u)` (≈ `1/H` au loin, `H = f²/(N·B_u) + f` = hyperfocale).
15. Les plans sont donc **régulièrement espacés en 1/distance** : serrés devant, très espacés au loin. On prend `δ` au plan le plus proche (le plus petit) pour garantir la couverture, et `B_d` au plan le plus lointain (le plus petit). Même algorithme de répartition que (8)-(9) sur l'intervalle `[1/u_loin ; 1/u_proche]` (`1/∞ = 0`).
16. Ordre des prises : du plus proche au plus lointain (sens du bracketing de mise au point des boîtiers). Pour un paysage jusqu'à l'infini, la dernière mise au point tombe près de l'hyperfocale.
17. Cohérence : pour une même scène, ce modèle redonne la formule macro `2·N·B·(1+m)/m²` (testé à 1 % près).

## Garantie de couverture
Dans les deux modes, les zones nettes successives se recouvrent d'au moins `o` et couvrent toute la zone demandée. Vérifié par des tests sur des milliers de combinaisons (capteurs, ouvertures, rapports, chevauchements, profondeurs, marges, pas de rail, distances).

## Limites connues
- La DOF est supposée **symétrique** autour du plan de mise au point ; elle est asymétrique pour `m < 1` (≈ 1/3 devant, 2/3 derrière à l'infini).
- Le modèle de disque d'Airy suppose une pupille circulaire, une lumière monochromatique et des aberrations négligeables. La diffraction et la défocalisation sont additionnées en quadrature : c'est une approximation, pas une convolution exacte.
- `P` est rarement publié par les fabricants ; la valeur 1,0 est une approximation. Pour un objectif macro interne à mise au point par groupes flottants, `m` effectif peut différer de la valeur réglée.
- Le cercle de confusion est un critère conventionnel (visualisation en 8×10″ à 25 cm) et non une limite physique.
- Les distances sont celles du plan de netteté dans l'espace objet ; la conversion en course de rail ou de bague de mise au point dépend du matériel (hors périmètre).
- Mode distances : la mise au point par la bague déplace des groupes internes ; la focale réelle varie (« respiration ») et le modèle de lentille mince n'en tient pas compte. L'incrément du bracketing de mise au point des boîtiers n'est pas exprimé en mètres : une séquence d'essai reste indispensable.
- La mise au point peut « respirer » (variation du grossissement) selon l'objectif : à vérifier par une séquence de test.

## Validation
`ReferenceValidationTest` compare la formule du moteur au modèle exact de lentille mince (distance hyperfocale), calculé indépendamment : écart relatif < 0,5 % sur 126 combinaisons (N de f/2,8 à f/22, m de 0,1 à 2, trois cercles de confusion, f = 100 mm), avec des valeurs de référence figées dans les tests. L'écart observé est d'environ 0,2 % au maximum, et il croît pour les grandes valeurs de N·c/(m·f) (faible grossissement, petite ouverture). Les valeurs ci-dessus valident le modèle de calcul, pas le comportement d'un objectif réel : seule une séquence de test sur le matériel peut le faire.

## Références
Formule macro `DOF = 2Nc(1+m/P)/m²` et formule exacte via l'hyperfocale (Wikipedia « Depth of field », Cambridge in Colour, Allen & Triantaphillidou, *The Manual of Photography*) ; disque d'Airy (Hecht, *Optics*).
