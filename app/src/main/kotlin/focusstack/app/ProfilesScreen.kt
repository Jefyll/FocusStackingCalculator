package focusstack.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import focusstack.data.DefaultLibrary
import focusstack.data.Workspace

@Composable
fun ProfilesScreen(workspace: Workspace, onChange: (Workspace) -> Unit, onClose: () -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Appareils et objectifs", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Button(onClick = onClose) { Text("Retour au calculateur") }
    }
    Text(
        "Vos profils sont enregistrés automatiquement dans : ${WorkspaceStore.location}",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = {
        onChange(workspace.copy(library = DefaultLibrary.addMissing(workspace.library)))
        message = null
    }) { Text("Ajouter les appareils et objectifs Canon manquants") }
    message?.let { MessageCard(it, error = true) }
    SensorsPanel(workspace, onChange) { message = it }
    LensesPanel(workspace, onChange) { message = it }
}

@Composable
private fun SensorsPanel(ws: Workspace, onChange: (Workspace) -> Unit, onMessage: (String?) -> Unit) {
    var form by remember { mutableStateOf(SensorForm()) }
    Panel("Appareils photo") {
        if (ws.library.sensors.isEmpty()) Text("Aucun appareil. Ajoutez-en un ci-dessous.")
        ws.library.sensors.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${fmt(s.widthMm, 1)} × ${fmt(s.heightMm, 1)} mm · ${s.widthPx} × ${s.heightPx} px · c = ${fmt(s.circleOfConfusionMm, 4)} mm",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { form = SensorForm.from(s); onMessage(null) }) { Text("Modifier") }
                TextButton(onClick = {
                    try {
                        onChange(ws.removeSensor(s.id)); onMessage(null)
                    } catch (e: IllegalStateException) {
                        onMessage(e.message)
                    }
                }) { Text("Supprimer") }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (form.id == null) "Ajouter un appareil" else "Modifier : ${form.name}",
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        Text("Pré-remplir les dimensions avec un format courant :", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            SENSOR_FORMATS.forEach { f ->
                TextButton(onClick = { form = form.copy(widthMm = plain(f.widthMm), heightMm = plain(f.heightMm)) }) { Text(f.label, fontSize = 12.sp) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = form.name, onValueChange = { form = form.copy(name = it) },
                label = { Text("Nom de l'appareil") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Largeur capteur (mm)", form.widthMm, Modifier.weight(1f)) { form = form.copy(widthMm = it) }
                NumberField("Hauteur capteur (mm)", form.heightMm, Modifier.weight(1f)) { form = form.copy(heightMm = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Pixels en largeur", form.widthPx, Modifier.weight(1f)) { form = form.copy(widthPx = it) }
                NumberField("Pixels en hauteur", form.heightPx, Modifier.weight(1f)) { form = form.copy(heightPx = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NumberField("Cercle de confusion (mm)", form.coc, Modifier.weight(1f)) { form = form.copy(coc = it) }
                TextButton(onClick = { form.suggestedCoc()?.let { c -> form = form.copy(coc = plain(c)) } }) {
                    Text("Suggérer (diagonale ÷ 1400)", fontSize = 12.sp)
                }
            }
            val w = FormParser.parseNumber(form.widthMm)
            val px = form.widthPx.trim().toIntOrNull()
            if (w != null && px != null && px > 0) {
                Text("Pas de pixel ≈ ${fmt(w / px * 1000, 2)} µm", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    try {
                        onChange(ws.upsertSensor(form.toDto())); form = SensorForm(); onMessage(null)
                    } catch (e: IllegalArgumentException) {
                        onMessage(e.message)
                    }
                }) { Text(if (form.id == null) "Ajouter" else "Enregistrer") }
                if (form.id != null || form != SensorForm()) {
                    TextButton(onClick = { form = SensorForm(); onMessage(null) }) { Text("Annuler") }
                }
            }
        }
    }
}

@Composable
private fun LensesPanel(ws: Workspace, onChange: (Workspace) -> Unit, onMessage: (String?) -> Unit) {
    var form by remember { mutableStateOf(LensForm()) }
    Panel("Objectifs") {
        if (ws.library.lenses.isEmpty()) Text("Aucun objectif. Ajoutez-en un ci-dessous.")
        ws.library.lenses.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        "f = ${fmt(l.focalLengthMm, 0)} mm · f/${plain(l.maxAperture, 1)} à f/${plain(l.minAperture, 1)}" +
                            (l.maxMagnification?.let { " · jusqu'à ${plain(it, 2)}×" } ?: "") +
                            " · P = ${plain(l.pupilRatio, 2)}",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { form = LensForm.from(l); onMessage(null) }) { Text("Modifier") }
                TextButton(onClick = {
                    try {
                        onChange(ws.removeLens(l.id)); onMessage(null)
                    } catch (e: IllegalStateException) {
                        onMessage(e.message)
                    }
                }) { Text("Supprimer") }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (form.id == null) "Ajouter un objectif" else "Modifier : ${form.name}",
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = form.name, onValueChange = { form = form.copy(name = it) },
                label = { Text("Nom de l'objectif") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Focale (mm)", form.focalMm, Modifier.weight(1f)) { form = form.copy(focalMm = it) }
                NumberField("Ouverture max. (f/)", form.maxAperture, Modifier.weight(1f)) { form = form.copy(maxAperture = it) }
                NumberField("Ouverture min. (f/)", form.minAperture, Modifier.weight(1f)) { form = form.copy(minAperture = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Grossissement max. (×, optionnel)", form.maxMagnification, Modifier.weight(1f)) { form = form.copy(maxMagnification = it) }
                NumberField("Grandissement pupillaire P (1 par défaut)", form.pupilRatio, Modifier.weight(1f)) { form = form.copy(pupilRatio = it) }
            }
            Text(
                "Le grossissement réel se règle dans le calculateur, pour chaque configuration.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    try {
                        onChange(ws.upsertLens(form.toDto())); form = LensForm(); onMessage(null)
                    } catch (e: IllegalArgumentException) {
                        onMessage(e.message)
                    }
                }) { Text(if (form.id == null) "Ajouter" else "Enregistrer") }
                if (form.id != null || form != LensForm()) {
                    TextButton(onClick = { form = LensForm(); onMessage(null) }) { Text("Annuler") }
                }
            }
        }
    }
}
