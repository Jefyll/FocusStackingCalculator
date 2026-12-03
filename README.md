# Focus Stacking Calculator

Calculateur de séquences de focus stacking (Windows et Android).
**Phase 1** : moteur de calcul pur Kotlin (`engine`), tests unitaires, CI GitHub.

- `engine/` : moteur optique sans aucune dépendance UI, réutilisable par FocusForge.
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
