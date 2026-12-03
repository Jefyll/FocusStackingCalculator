package focusstack.data

import kotlinx.serialization.Serializable

object DefaultLibrary {
    const val R7_ID = "preset-canon-eos-r7"
    const val RF100_ID = "preset-canon-rf100-macro"

    fun create() = ProfileLibrary(
        sensors = listOf(
            SensorDto(R7_ID, "Canon EOS R7", 22.3, 14.8, 6960, 4640, 0.019),
        ),
        lenses = listOf(
            LensDto(RF100_ID, "Canon RF100mm F2.8 L Macro IS USM", 100.0, 2.8, 32.0, 1.4, 1.0),
        ),
    )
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
