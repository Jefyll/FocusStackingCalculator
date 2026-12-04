package focusstack.app

import focusstack.data.Workspace
import focusstack.data.WorkspaceCodec
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

/** Enregistrement automatique des profils dans le dossier utilisateur : ~/.focusstack/workspace.json */
object WorkspaceStore {
    private val path: Path = Paths.get(System.getProperty("user.home"), ".focusstack", "workspace.json")

    val location: String get() = path.toString()

    /** Charge le fichier ; s'il est illisible, il est conservé en .bak et les profils par défaut sont utilisés. */
    fun load(): Workspace {
        if (!Files.exists(path)) return Workspace()
        return try {
            WorkspaceCodec.read(path)
        } catch (e: Exception) {
            try {
                Files.move(path, path.resolveSibling("workspace.json.bak"), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
            }
            Workspace()
        }
    }

    /** Retourne null si tout va bien, sinon un message d'erreur. */
    fun save(workspace: Workspace): String? = try {
        Files.createDirectories(path.parent)
        WorkspaceCodec.write(path, workspace)
        null
    } catch (e: Exception) {
        e.message ?: "Erreur d'écriture"
    }
}
