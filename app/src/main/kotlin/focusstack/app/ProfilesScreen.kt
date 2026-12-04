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
import focusstack.engine.Reliability
import kotlin.math.abs

@Composable
fun ProfilesScreen(workspace: Workspace, onChange: (Workspace) -> Unit, onClose: () -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Profils et calibrations", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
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
    SystemsPanel(workspace, onChange) { message = it }
    CalibrationsPanel(workspace, onChange) { message = it }
}

@Composable
private fun BrandHeader(name: String) {
    Text(
        name.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun BrandField(value: String, suggestions: List<String>, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = value, onValueChange = onChange,
            label = { Text("Marque") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            suggestions.forEach { TextButton(onClick = { onChange(it) }) { Text(it, fontSize = 12.sp) } }
        }
    }
}

private fun allBrands(ws: Workspace): List<String> =
    suggestBrands(ws.library.sensors.map { it.brand } + ws.library.lenses.map { it.brand } + ws.bracketingSystems.map { it.brand })

@Composable
private fun ItemRow(title: String, detail: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onEdit) { Text("Modifier") }
        TextButton(onClick = onDelete) { Text("Supprimer") }
    }
}

@Composable
private fun SensorsPanel(ws: Workspace, onChange: (Workspace) -> Unit, onMessage: (String?) -> Unit) {
    var form by remember { mutableStateOf(SensorForm()) }
    Panel("Appareils photo") {
        if (ws.library.sensors.isEmpty()) Text("Aucun appareil. Ajoutez-en un ci-dessous.")
        groupByBrand(ws.library.sensors) { it.brand }.forEach { (brand, list) ->
            BrandHeader(brand)
            list.forEach { s ->
                ItemRow(
                    s.name,
                    "${fmt(s.widthMm, 1)} × ${fmt(s.heightMm, 1)} mm · ${s.widthPx} × ${s.heightPx} px · c = ${fmt(s.circleOfConfusionMm, 4)} mm",
                    onEdit = { form = SensorForm.from(s); onMessage(null) },
                    onDelete = {
                        try {
                            onChange(ws.removeSensor(s.id)); onMessage(null)
                        } catch (e: IllegalStateException) {
                            onMessage(e.message)
                        }
                    },
                )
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
            BrandField(form.brand, allBrands(ws)) { form = form.copy(brand = it) }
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
        groupByBrand(ws.library.lenses) { it.brand }.forEach { (brand, list) ->
            BrandHeader(brand)
            list.forEach { l ->
                ItemRow(
                    l.name,
                    "f = ${fmt(l.focalLengthMm, 0)} mm · f/${plain(l.maxAperture, 1)} à f/${plain(l.minAperture, 1)}" +
                        (l.maxMagnification?.let { " · jusqu'à ${plain(it, 2)}×" } ?: "") +
                        " · P = ${plain(l.pupilRatio, 2)}",
                    onEdit = { form = LensForm.from(l); onMessage(null) },
                    onDelete = {
                        try {
                            onChange(ws.removeLens(l.id)); onMessage(null)
                        } catch (e: IllegalStateException) {
                            onMessage(e.message)
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (form.id == null) "Ajouter un objectif" else "Modifier : ${form.name}",
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandField(form.brand, allBrands(ws)) { form = form.copy(brand = it) }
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
                "Le grossissement réel se règle dans le calculateur, pour chaque configuration. Objectifs macro ou non : même saisie.",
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

@Composable
private fun SystemsPanel(ws: Workspace, onChange: (Workspace) -> Unit, onMessage: (String?) -> Unit) {
    var form by remember { mutableStateOf(BracketingSystemForm()) }
    Panel("Systèmes de focus bracketing") {
        Text(
            "Les réglages d'un système (par exemple les incréments 1 à 10) ne sont pas des déplacements fixes : " +
                "ils dépendent du boîtier, de l'objectif, de l'ouverture et de la distance. Voir Calibrations.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        groupByBrand(ws.bracketingSystems) { it.brand }.forEach { (brand, list) ->
            BrandHeader(brand)
            list.forEach { s ->
                ItemRow(
                    s.name,
                    "réglages ${s.minSetting} à ${s.maxSetting}" + if (s.notes.isNotBlank()) " · ${s.notes}" else "",
                    onEdit = { form = BracketingSystemForm.from(s); onMessage(null) },
                    onDelete = {
                        try {
                            onChange(ws.removeSystem(s.id)); onMessage(null)
                        } catch (e: IllegalStateException) {
                            onMessage(e.message)
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (form.id == null) "Ajouter un système" else "Modifier : ${form.name}",
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandField(form.brand, allBrands(ws)) { form = form.copy(brand = it) }
            OutlinedTextField(
                value = form.name, onValueChange = { form = form.copy(name = it) },
                label = { Text("Nom du système (ex. Nikon : pas de décalage de mise au point)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Réglage minimal", form.minSetting, Modifier.weight(1f)) { form = form.copy(minSetting = it) }
                NumberField("Réglage maximal", form.maxSetting, Modifier.weight(1f)) { form = form.copy(maxSetting = it) }
            }
            OutlinedTextField(
                value = form.notes, onValueChange = { form = form.copy(notes = it) },
                label = { Text("Notes (optionnel)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    try {
                        onChange(ws.upsertSystem(form.toDto())); form = BracketingSystemForm(); onMessage(null)
                    } catch (e: RuntimeException) {
                        onMessage(e.message)
                    }
                }) { Text(if (form.id == null) "Ajouter" else "Enregistrer") }
                if (form.id != null || form != BracketingSystemForm()) {
                    TextButton(onClick = { form = BracketingSystemForm(); onMessage(null) }) { Text("Annuler") }
                }
            }
        }
    }
}

@Composable
private fun CalibrationsPanel(ws: Workspace, onChange: (Workspace) -> Unit, onMessage: (String?) -> Unit) {
    var form by remember { mutableStateOf(CalibrationForm()) }
    Panel("Calibrations de focus bracketing") {
        Text(
            "Une calibration est le déplacement mesuré (en mm, dans l'espace objet) pour UN réglage, UN boîtier, UN objectif, " +
                "UNE ouverture et UN grossissement. Elle n'est jamais transposée à un autre matériel : sans calibration, " +
                "l'application ne donne qu'une estimation théorique.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (ws.calibrations.isEmpty()) Text("Aucune calibration enregistrée.", modifier = Modifier.padding(top = 6.dp))
        ws.calibrations.forEach { c ->
            val systemName = ws.bracketingSystems.firstOrNull { it.id == c.systemId }?.name ?: c.systemId
            ItemRow(
                "$systemName · réglage ${c.setting} → ${plain(c.measuredStepMm, 4)} mm",
                "${c.cameraName} + ${c.lensName} · f/${plain(c.aperture, 1)} · ${plain(c.magnification, 3)}× · " +
                    "${reliabilityLabel(c.reliability)} · source : ${c.source}",
                onEdit = { form = CalibrationForm.from(c); onMessage(null) },
                onDelete = { onChange(ws.removeCalibration(c.id)); onMessage(null) },
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (form.id == null) "Ajouter une calibration" else "Modifier la calibration",
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        )
        if (ws.bracketingSystems.isEmpty()) {
            Text("Ajoutez d'abord un système de focus bracketing.")
        } else {
            val lensDto = ws.library.lenses.firstOrNull { it.name == form.lens }
            val choices = apertureChoices(lensDto)
            val ap = FormParser.parseNumber(form.aperture)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Dropdown(
                    "Système", ws.bracketingSystems,
                    ws.bracketingSystems.firstOrNull { it.id == form.systemId }, { it.name },
                ) { form = form.copy(systemId = it.id) }
                GroupedDropdown(
                    "Appareil", ws.library.sensors, { it.brand },
                    ws.library.sensors.firstOrNull { it.name == form.camera }, { it.name },
                ) { form = form.copy(camera = it.name) }
                GroupedDropdown(
                    "Objectif", ws.library.lenses, { it.brand }, lensDto, { it.name },
                ) { form = form.copy(lens = it.name) }
                Dropdown(
                    "Ouverture", choices,
                    choices.firstOrNull { ap != null && abs(it - ap) < 1e-9 }, { "f/${plain(it, 1)}" },
                ) { form = form.copy(aperture = plain(it, 1)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Grossissement (×)", form.magnification, Modifier.weight(1f)) { form = form.copy(magnification = it) }
                    NumberField("Réglage du système", form.setting, Modifier.weight(1f)) { form = form.copy(setting = it) }
                    NumberField("Déplacement mesuré (mm)", form.stepMm, Modifier.weight(1f)) { form = form.copy(stepMm = it) }
                }
                Dropdown(
                    "Fiabilité", Reliability.entries.map { it.name }, form.reliability, { reliabilityLabel(it) },
                ) { form = form.copy(reliability = it) }
                OutlinedTextField(
                    value = form.source, onValueChange = { form = form.copy(source = it) },
                    label = { Text("Source de la mesure (obligatoire)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = form.notes, onValueChange = { form = form.copy(notes = it) },
                    label = { Text("Notes (optionnel)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try {
                            onChange(ws.upsertCalibration(form.toDto())); form = CalibrationForm(); onMessage(null)
                        } catch (e: RuntimeException) {
                            onMessage(e.message)
                        }
                    }) { Text(if (form.id == null) "Ajouter" else "Enregistrer") }
                    if (form.id != null || form != CalibrationForm()) {
                        TextButton(onClick = { form = CalibrationForm(); onMessage(null) }) { Text("Annuler") }
                    }
                }
            }
        }
    }
}
