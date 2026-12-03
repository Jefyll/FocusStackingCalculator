package focusstack.data

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Ensemble sauvegardé : bibliothèque de profils + projets. C'est l'unité d'import/export. */
@Serializable
data class Workspace(
    val formatVersion: Int = DataFormat.VERSION,
    val library: ProfileLibrary = DefaultLibrary.create(),
    val projects: List<ProjectDto> = emptyList(),
) {
    fun upsertSensor(sensor: SensorDto) = copy(library = library.upsertSensor(sensor))
    fun upsertLens(lens: LensDto) = copy(library = library.upsertLens(lens))

    /** @throws IllegalStateException si un projet utilise encore ce capteur. */
    fun removeSensor(id: String): Workspace {
        check(projects.none { it.sensorId == id }) { "Ce capteur est utilisé par un projet" }
        return copy(library = library.removeSensor(id))
    }

    fun removeLens(id: String): Workspace {
        check(projects.none { it.lensId == id }) { "Cet objectif est utilisé par un projet" }
        return copy(library = library.removeLens(id))
    }

    /** Ajoute ou remplace un projet (validation complète : profils existants, valeurs valides). */
    fun upsertProject(project: ProjectDto): Workspace {
        project.toStackInput(library)
        require(project.name.isNotBlank()) { "Le nom du projet est vide" }
        val exists = projects.any { it.id == project.id }
        return copy(projects = if (exists) projects.map { if (it.id == project.id) project else it } else projects + project)
    }

    fun removeProject(id: String) = copy(projects = projects.filterNot { it.id == id })

    internal fun validate() {
        library.validate()
        require(projects.map { it.id }.toSet().size == projects.size) { "Identifiants de projets en double" }
        projects.forEach { it.toStackInput(library) }
    }
}

object WorkspaceCodec {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(workspace: Workspace): String = json.encodeToString(Workspace.serializer(), workspace)

    /** @throws DataFormatException si le texte est illisible, d'une version future ou incohérent. */
    fun decode(text: String): Workspace {
        val workspace = try {
            json.decodeFromString(Workspace.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw DataFormatException("Fichier illisible : ${e.message}", e)
        }
        if (workspace.formatVersion > DataFormat.VERSION) {
            throw DataFormatException(
                "Fichier de version ${workspace.formatVersion}, cette application gère jusqu'à la version ${DataFormat.VERSION}.",
            )
        }
        try {
            workspace.validate()
        } catch (e: RuntimeException) {
            throw DataFormatException("Données incohérentes : ${e.message}", e)
        }
        return workspace
    }

    /** Écriture atomique : fichier temporaire puis renommage. */
    fun write(path: Path, workspace: Workspace) {
        val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
        Files.writeString(tmp, encode(workspace), Charsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING)
    }

    fun read(path: Path): Workspace = decode(Files.readString(path, Charsets.UTF_8))
}
