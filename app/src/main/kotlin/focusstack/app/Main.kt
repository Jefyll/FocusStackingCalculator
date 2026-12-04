package focusstack.app

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Focus Stacking Calculator",
        // Fenêtre maximisée : s'adapte à tout écran (le contenu défile si besoin).
        state = rememberWindowState(placement = WindowPlacement.Maximized),
    ) {
        App()
    }
}
