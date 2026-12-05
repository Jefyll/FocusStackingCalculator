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

    /** Message à afficher si le fichier n'a pas pu être relu au démarrage (null sinon). */
    var loadWarning: String? = null
        private set

    /**
     * Charge le fichier. S'il est illisible, il est mis de côté sous un nom horodaté (jamais écrasé),
     * les profils par défaut sont utilisés et [loadWarning] indique où retrouver l'ancien fichier.
     */
    fun load(): Workspace {
        loadWarning = null
        if (!Files.exists(path)) return Workspace()
        return try {
            WorkspaceCodec.read(path)
        } catch (e: Exception) {
            val backup = path.resolveSibling("workspace-illisible-${System.currentTimeMillis()}.json")
            loadWarning = try {
                Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING)
                "Vos profils n'ont pas pu être relus (${e.message}). L'ancien fichier est conservé : $backup. Profils par défaut chargés."
            } catch (_: Exception) {
                "Vos profils n'ont pas pu être relus (${e.message}) ni mis de côté : $path. Profils par défaut chargés."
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
