# Vérification de séries réalisées (étude de faisabilité, non implémentée)

Objectif : comparer la couverture réelle d'une série de focus bracketing aux prévisions.

## Pistes réalisables progressivement
1. **Comptage** : importer un dossier et comparer le nombre d'images à la prévision (aucune dépendance externe).
2. **Métadonnées EXIF** : lire, quand le boîtier les écrit, la distance de mise au point par image, puis en déduire les pas réels. Cette donnée est de précision et de disponibilité variables selon les marques et objectifs : à vérifier boîtier par boîtier avant tout calcul.
3. **Mesure de netteté par analyse d'image** : estimer, image par image, la position du plan net (gradient local) pour détecter les trous de couverture. Plus lourd, et dépendant du sujet.

## Précautions
Les résultats ne seront jamais présentés comme des mesures physiques exactes ; une calibration issue d'une série analysée portera la fiabilité « mesure personnelle ». Cette fonctionnalité n'est pas nécessaire au planificateur et peut être ajoutée plus tard.
