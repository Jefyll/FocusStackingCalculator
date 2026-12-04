package focusstack.data

import kotlinx.serialization.Serializable

object DefaultBracketing {
    const val CANON_ID = "preset-canon-focus-bracketing"

    /**
     * Seul système prédéfini : Canon Focus Bracketing (incréments 1 à 10). AUCUNE calibration n'est fournie :
     * les incréments ne correspondent pas à un déplacement fixe (il dépend de l'objectif, de l'ouverture et de la distance).
     */
    fun systems() = listOf(
        BracketingSystemDto(
            CANON_ID, "Canon", "Canon Focus Bracketing", 1, 10,
            "Incréments 1 à 10 : pas de déplacement physique fixe. Ajoutez vos propres mesures dans Calibrations.",
        ),
    )
}

object DefaultLibrary {
    const val R7_ID = "preset-canon-eos-r7"
    const val RF100_ID = "preset-canon-rf100-macro"

    const val BRAND = "Canon"
    private const val FF_COC = 0.030
    private const val APSC_COC = 0.019

    private fun ff(id: String, name: String, wpx: Int, hpx: Int) =
        SensorDto("preset-canon-$id", name, 36.0, 24.0, wpx, hpx, FF_COC, BRAND)

    private fun apsc(id: String, name: String, h: Double, wpx: Int, hpx: Int) =
        SensorDto("preset-canon-$id", name, 22.3, h, wpx, hpx, APSC_COC, BRAND)

    private fun lens(id: String, name: String, focal: Double, max: Double, min: Double, mag: Double? = null) =
        LensDto("preset-canon-$id", name, focal, max, min, mag, 1.0, BRAND)

    /**
     * Boîtiers Canon EOS R (capteurs 36 × 24 mm et 22,3 × 14,8/14,9 mm) et objectifs RF à focale fixe.
     * Cercles de confusion conventionnels : 0,030 mm (plein format) et 0,019 mm (APS-C).
     * Les zooms ne sont pas inclus (ouverture variable) : à ajouter via l'écran des profils.
     */
    private val presetSensors = listOf(
        SensorDto(R7_ID, "Canon EOS R7", 22.3, 14.8, 6960, 4640, APSC_COC, BRAND),
        apsc("eos-r10", "Canon EOS R10", 14.9, 6000, 4000),
        apsc("eos-r50", "Canon EOS R50", 14.9, 6000, 4000),
        apsc("eos-r50-v", "Canon EOS R50 V", 14.9, 6000, 4000),
        apsc("eos-r100", "Canon EOS R100", 14.9, 6000, 4000),
        ff("eos-r6-mark-iii", "Canon EOS R6 Mark III", 6960, 4640),
        ff("eos-r6-mark-ii", "Canon EOS R6 Mark II", 6000, 4000),
        ff("eos-r8", "Canon EOS R8", 6000, 4000),
        ff("eos-rp", "Canon EOS RP", 6240, 4160),
        ff("eos-r", "Canon EOS R", 6720, 4480),
        ff("eos-r5", "Canon EOS R5", 8192, 5464),
        ff("eos-r5-mark-ii", "Canon EOS R5 Mark II", 8192, 5464),
        ff("eos-r3", "Canon EOS R3", 6000, 4000),
        ff("eos-r1", "Canon EOS R1", 6000, 4000),
    )

    private val presetLenses = listOf(
        LensDto(RF100_ID, "Canon RF100mm F2.8 L Macro IS USM", 100.0, 2.8, 32.0, 1.4, 1.0, BRAND),
        lens("rf24-f18-macro", "Canon RF24mm F1.8 Macro IS STM", 24.0, 1.8, 22.0, 0.5),
        lens("rf35-f18-macro", "Canon RF35mm F1.8 Macro IS STM", 35.0, 1.8, 22.0, 0.5),
        lens("rf85-f2-macro", "Canon RF85mm F2 Macro IS STM", 85.0, 2.0, 22.0, 0.5),
        lens("rf16-f28", "Canon RF16mm F2.8 STM", 16.0, 2.8, 22.0),
        lens("rf28-f28", "Canon RF28mm F2.8 STM", 28.0, 2.8, 22.0),
        lens("rf35-f14-vcm", "Canon RF35mm F1.4 L VCM", 35.0, 1.4, 16.0),
        lens("rf50-f12", "Canon RF50mm F1.2 L USM", 50.0, 1.2, 16.0),
        lens("rf50-f14-vcm", "Canon RF50mm F1.4 L VCM", 50.0, 1.4, 16.0),
        lens("rf50-f18", "Canon RF50mm F1.8 STM", 50.0, 1.8, 22.0, 0.25),
        lens("rf85-f12", "Canon RF85mm F1.2 L USM", 85.0, 1.2, 16.0, 0.12),
        lens("rf135-f18", "Canon RF135mm F1.8 L IS USM", 135.0, 1.8, 16.0),
    )

    fun create() = ProfileLibrary(sensors = presetSensors, lenses = presetLenses)

    /** Profils créés avant l'ajout des marques : les profils Canon prédéfinis reçoivent la marque « Canon ». */
    fun migrate(library: ProfileLibrary): ProfileLibrary = library.copy(
        sensors = library.sensors.map { if (it.id.startsWith("preset-canon-") && it.brand.isBlank()) it.copy(brand = BRAND) else it },
        lenses = library.lenses.map { if (it.id.startsWith("preset-canon-") && it.brand.isBlank()) it.copy(brand = BRAND) else it },
    )

    /** Ajoute les profils Canon absents (même id ou même nom = déjà présent). Ne modifie ni ne supprime rien. */
    fun addMissing(library: ProfileLibrary): ProfileLibrary {
        val sensors = presetSensors.filter { p -> library.sensors.none { it.id == p.id || it.name.equals(p.name, ignoreCase = true) } }
        val lenses = presetLenses.filter { p -> library.lenses.none { it.id == p.id || it.name.equals(p.name, ignoreCase = true) } }
        return library.copy(sensors = library.sensors + sensors, lenses = library.lenses + lenses)
    }
}

/** Bibliothèque immuable de profils : créer / modifier / supprimer renvoient une nouvelle bibliothèque. */
@Serializable
data class ProfileLibrary(
    val sensors: List<SensorDto> = emptyList(),
    val lenses: List<LensDto> = emptyList(),
) {
    /** Ajoute le capteur, ou remplace celui de même id. @throws IllegalArgumentException si invalide ou nom déjà pris. */
    fun upsertSensor(sensor: SensorDto): ProfileLibrary {
        sensor.toEngine()
        checkName(sensor.name, sensors.filter { it.id != sensor.id }.map { it.name })
        return copy(sensors = upsert(sensors, sensor) { it.id })
    }

    fun upsertLens(lens: LensDto): ProfileLibrary {
        lens.toEngine()
        checkName(lens.name, lenses.filter { it.id != lens.id }.map { it.name })
        return copy(lenses = upsert(lenses, lens) { it.id })
    }

    fun removeSensor(id: String) = copy(sensors = sensors.filterNot { it.id == id })
    fun removeLens(id: String) = copy(lenses = lenses.filterNot { it.id == id })

    internal fun validate() {
        require(sensors.map { it.id }.toSet().size == sensors.size) { "Identifiants de capteurs en double" }
        require(lenses.map { it.id }.toSet().size == lenses.size) { "Identifiants d'objectifs en double" }
        sensors.forEach { it.toEngine() }
        lenses.forEach { it.toEngine() }
    }

    private fun checkName(name: String, others: List<String>) {
        require(name.isNotBlank()) { "Le nom du profil est vide" }
        require(others.none { it.equals(name.trim(), ignoreCase = true) }) { "Un profil nommé « $name » existe déjà" }
    }

    private fun <T> upsert(list: List<T>, item: T, id: (T) -> String): List<T> =
        if (list.any { id(it) == id(item) }) list.map { if (id(it) == id(item)) item else it } else list + item
}
