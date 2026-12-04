# Focus Stacking Calculator

Calculateur de séquences de focus stacking (Windows et Android).
**Phases 1-3** : moteur de calcul (`engine`), profils/projets et format JSON (`data`), interface Windows Compose (`app`) avec visualisations et tableau des prises, tests, CI GitHub.

- `engine/` : moteur optique sans aucune dépendance UI, réutilisable par FocusForge.
- `data/` : bibliothèque de profils (créer/modifier/supprimer), projets, import/export JSON versionné.
- `app/` : interface Windows (Compose Desktop) : calculateur, graphiques de séquence, tableau des prises.
- Les profils d'appareils et d'objectifs se gèrent dans l'application (bouton « Gérer les appareils et objectifs ») et sont enregistrés dans `~/.focusstack/workspace.json`.
- `docs/BRACKETING.md` : systèmes de focus bracketing et calibrations ; `docs/VERIFICATION_SERIES.md` : étude de faisabilité.
- `docs/FORMAT_DONNEES.md` : format de fichier.
- `docs/FORMULES.md` : formules, hypothèses et limites.
- `.github/workflows/ci.yml` : exécute les tests à chaque push.

Exemple d'usage :

```kotlin
val r = StackCalculator.compute(
    StackInput(Presets.canonEosR7, Presets.canonRf100Macro,
        aperture = 4.0, magnification = 1.0, subjectDepthMm = 5.0, overlap = 0.3)
)
println("${r.numberOfShots} prises, pas ${r.effectiveStepMm} mm")
```

## Obtenir l'application Windows
Onglet **Actions** > dernier run « CI » > section *Artifacts* > `FocusStackingCalculator-windows`. Décompressez, lancez `FocusStackingCalculator.exe` (Windows peut afficher un avertissement SmartScreen : l'exécutable n'est pas signé).
