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
                "wavelengthNm": 550.0, "blurBudgetFactor": 1.0, "secondsPerShot": null}]
}
```

Règles : longueurs en mm, chevauchement en fraction (0,3 = 30 %), le grossissement est propre à chaque projet.
Les clés inconnues sont ignorées (compatibilité ascendante). Un fichier de version supérieure à celle de l'application est refusé.
Les références (`sensorId`, `lensId`) doivent exister ; sinon le fichier est rejeté. Les évolutions du format incrémentent `formatVersion`.

## Ajouts rétrocompatibles (format 1)
- `sensors[].brand` et `lenses[].brand` : marque (vide = « Autres ») ; sert au regroupement dans les listes. Les profils Canon prédéfinis d'un ancien fichier reçoivent « Canon » à l'ouverture.
- `projects[].cocOverrideMm` : cercle de confusion personnalisé (mode avancé).
- `bracketingSystems[]` : `{id, brand, name, minSetting, maxSetting, notes}`.
- `calibrations[]` : `{id, systemId, cameraName, lensName, aperture, magnification, setting, measuredStepMm, source, reliability, notes}` avec `reliability` ∈ `MANUFACTURER`, `PUBLISHED_STUDY`, `USER_MEASURED`, `UNVERIFIED`.

Les clés absentes prennent leur valeur par défaut : un fichier plus ancien reste lisible.
