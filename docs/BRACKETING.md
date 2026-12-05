# Systèmes de focus bracketing et calibrations

## Principe
Un système propriétaire (ex. « Canon Focus Bracketing », réglages 1 à 10) n'exprime pas un déplacement physique fixe : celui-ci dépend du boîtier, de l'objectif, de l'ouverture et de la distance de mise au point. Il n'existe donc pas de table de conversion universelle, et l'application **n'en invente aucune**.

## Calibration
Une calibration lie UN système, UN boîtier, UN objectif, UNE ouverture, UN grossissement et UN réglage au **déplacement mesuré** (mm, espace objet). Elle conserve sa **source** (obligatoire) et sa **fiabilité** (constructeur, étude publiée, mesure personnelle, non vérifiée).

## Correspondance
Une calibration n'est utilisée que si le système, le boîtier et l'objectif sont identiques (casse ignorée), l'ouverture à ±0,05 et le grossissement à ±10 % (relatif). Rien n'est transposé d'un matériel à un autre.

## Choix du réglage
Parmi les calibrations correspondantes, on retient le réglage dont le déplacement est le **plus grand tout en restant ≤ au pas maximal** (donc recouvrement demandé respecté). Nombre d'images : `ceil((zone − DOF) / pas) + 1`. Si tous les réglages calibrés dépassent le pas maximal, l'application le signale (recouvrement insuffisant, éventuellement des trous) et retient le plus petit.

## Sans calibration
Seule l'estimation théorique est donnée (pas en mm dans l'espace objet, nombre d'images), avec l'indication qu'elle ne désigne aucun réglage du boîtier.

## Données fournies
Un seul système prédéfini (Canon Focus Bracketing, 1 à 10) et **aucune calibration** : aucune donnée documentée et vérifiée n'a été intégrée. Les mesures se saisissent dans Gérer les profils → Calibrations.
