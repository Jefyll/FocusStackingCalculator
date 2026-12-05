# Format de données (version 1)

Fichier JSON UTF-8, unité d'import/export et de sauvegarde. Réutilisable tel quel par FocusForge.

```json
{
  "formatVersion": 1,
  "library": {
    "sensors": [{"id": "...", "name": "...", "widthMm": 22.3, "heightMm": 14.8,
                 "widthPx": 6960, "heightPx": 4640, "circleOfConfusionMm": 0.019}],
    "lenses":  [{"id": "...", "name": "...", "focalLengthMm": 100.0, "maxAperture": 2.8,
                 "minAperture": 32.0, "maxMagnification": 1.4, "pupilRatio": 1.0}]
  },
  "projects": [{"id": "...", "name": "...", "sensorId": "...", "lensId": "...",
                "aperture": 5.6, "magnification": 1.0, "subjectDepthMm": 5.0,
                "overlap": 0.3, "safetyMarginMm": 0.0, "advancedMode": false,
                "wavelengthNm": 550.0, "blurBudgetFactor": 1.0, "secondsPerShot": null,
                "criterion": "PIXEL", "pixelCriterion": 2.0, "railStepMm": null}]
}
```

Règles : longueurs en mm, chevauchement en fraction (0,3 = 30 %), le grossissement est propre à chaque projet.
Les clés inconnues sont ignorées (compatibilité ascendante). Un fichier de version supérieure à celle de l'application est refusé.
Les références (`sensorId`, `lensId`) doivent exister ; sinon le fichier est rejeté. Les évolutions du format incrémentent `formatVersion`.

Champs optionnels ajoutés en v0.4 sans changer `formatVersion` (valeurs par défaut si absents, ignorés par les anciennes versions) :
`criterion` (`"PIXEL"` ou `"PRINT"`), `pixelCriterion` (flou toléré en pixels), `railStepMm` (plus petit pas du rail, `null` = continu).
Les projets du mode produit / paysage (distances) ne sont pas encore enregistrables.
