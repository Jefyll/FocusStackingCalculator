# Focus Stacking Calculator

Calculateur de séquences de focus stacking (Windows et Android).
**Phases 1-4** : moteur de calcul (`engine`), profils/projets et format JSON (`data`), interface Windows Compose (`app`) avec visualisations et tableau des prises, tests, CI GitHub.

- `engine/` : moteur optique sans aucune dépendance UI, réutilisable par FocusForge.
- `data/` : bibliothèque de profils (créer/modifier/supprimer), projets, import/export JSON versionné.
- `app/` : interface Windows (Compose Desktop) : calculateur, graphiques de séquence, tableau des prises.
- Les profils d'appareils et d'objectifs se gèrent dans l'application (bouton « Gérer les appareils et objectifs ») et sont enregistrés dans `~/.focusstack/workspace.json`.
- `docs/UTILISATION.md` : **mode d'emploi** (macro sur rail, produit, paysage ; où mesurer les distances).
- `docs/FORMAT_DONNEES.md` : format de fichier.
- `docs/FORMULES.md` : formules, hypothèses et limites.
- `.github/workflows/ci.yml` : exécute les tests à chaque push.

Deux modes : **macro sur rail** (grossissement + profondeur du sujet → pas du rail) et **produit / paysage**
(distances depuis le capteur → distances de mise au point à la bague). Chaque résultat est accompagné d'un mode d'emploi pas à pas.

Exemple d'usage :

```kotlin
val r = StackCalculator.compute(
    StackInput(Presets.canonEosR7, Presets.canonRf100Macro,
        aperture = 4.0, magnification = 1.0, subjectDepthMm = 5.0, overlap = 0.3)
)
println("${r.numberOfShots} prises, pas ${r.effectiveStepMm} mm")

// Paysage : de 3 m (depuis le capteur) à l'infini
val p = DistanceCalculator.compute(
    DistanceInput(Presets.canonEosR7, Presets.canonRf100Macro,
        aperture = 8.0, nearMm = 3000.0, farMm = Double.POSITIVE_INFINITY, overlap = 0.3)
)
p.shots.forEach { println("${it.index} : mise au point à ${it.focusDistanceMm / 1000} m") }
```

## Obtenir l'application Windows
Onglet **Actions** > dernier run « CI » > section *Artifacts* > `FocusStackingCalculator-windows`. Décompressez, lancez `FocusStackingCalculator.exe` (Windows peut afficher un avertissement SmartScreen : l'exécutable n'est pas signé).
