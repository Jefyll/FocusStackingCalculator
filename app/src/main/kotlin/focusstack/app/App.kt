package focusstack.app

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import focusstack.data.ProfileLibrary
import focusstack.data.Workspace
import focusstack.engine.StackResult
import focusstack.engine.StackStatus

private enum class Screen { CALCULATOR, PROFILES }

@Composable
private fun scrollbarStyle() = LocalScrollbarStyle.current.copy(
    thickness = 10.dp,
    unhoverColor = Color(0xFF6B7C8C),
    hoverColor = MaterialTheme.colorScheme.primary,
)

@Composable
fun App() {
    var workspace by remember { mutableStateOf(WorkspaceStore.load()) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var screen by remember { mutableStateOf(Screen.CALCULATOR) }
    var fields by remember {
        mutableStateOf(
            FormFields(
                sensorId = workspace.library.sensors.firstOrNull()?.id ?: "",
                lensId = workspace.library.lenses.firstOrNull()?.id ?: "",
            ),
        )
    }
    val library = workspace.library
    // Si un profil sélectionné a été supprimé, on retombe sur le premier disponible.
    val sensorId = if (library.sensors.any { it.id == fields.sensorId }) fields.sensorId else library.sensors.firstOrNull()?.id ?: ""
    val lensId = if (library.lenses.any { it.id == fields.lensId }) fields.lensId else library.lenses.firstOrNull()?.id ?: ""
    // L'ouverture est toujours une valeur existante sur l'objectif choisi.
    val choices = apertureChoices(library.lenses.firstOrNull { it.id == lensId })
    val effective = fields.copy(sensorId = sensorId, lensId = lensId, aperture = snapAperture(fields.aperture, choices))
    val computation = remember(effective, library) { FormParser.compute(effective, library) }

    AppTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxSize()) {
                ConfigPanel(
                    library, effective, { fields = it },
                    onManageProfiles = { screen = Screen.PROFILES },
                    modifier = Modifier.width(340.dp).fillMaxHeight(),
                )
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 24.dp, top = 24.dp, bottom = 24.dp, end = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        saveError?.let { MessageCard("Sauvegarde des profils impossible : $it", error = true) }
                        when (screen) {
                            Screen.PROFILES -> ProfilesScreen(
                                workspace,
                                onChange = { workspace = it; saveError = WorkspaceStore.save(it) },
                                onClose = { screen = Screen.CALCULATOR },
                            )
                            Screen.CALCULATOR -> when (computation) {
                                is Computation.Invalid -> MessageCard(computation.message, error = true)
                                is Computation.Success -> ResultsView(computation.result)
                            }
                        }
                    }
                    VerticalScrollbar(
                        rememberScrollbarAdapter(scroll),
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp),
                        style = scrollbarStyle(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsView(r: StackResult) {
    if (r.status != StackStatus.OK) {
        MessageCard(explain(r), error = true)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
        HeroCard(r, Modifier.weight(1.3f))
        MetricCard("Pas recommandé", "${fmt(r.effectiveStepMm, 3)} mm", "pas maximal ${fmt(r.requestedStepMm, 3)} mm", Modifier.weight(1f))
        MetricCard("Profondeur de champ exploitable", "${fmt(r.usableDofMm, 3)} mm", "conventionnelle ${fmt(r.conventionalDofMm, 3)} mm", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
        MetricCard("Chevauchement effectif", "${fmt(r.effectiveOverlap * 100, 1)} %", "demandé ${fmt(r.input.overlap * 100, 0)} %", Modifier.weight(1f))
        MetricCard("Distance à couvrir", "${fmt(r.totalCoverageMm, 2)} mm", "course ${fmt(r.totalTravelMm, 3)} mm", Modifier.weight(1f))
        MetricCard("Diffraction (Airy)", "${fmt(r.airyDiskMm * 1000, 1)} µm", "${fmt(r.diffractionToPixelRatio, 1)} px · résolution conservée ${fmt(r.retainedResolutionPct, 0)} %", Modifier.weight(1f))
        r.estimatedSeconds?.let { MetricCard("Durée estimée", formatSeconds(it), "${r.numberOfShots} prises", Modifier.weight(1f)) }
    }

    Panel("Séquence de mise au point") {
        SequenceChart(r)
        Spacer(Modifier.height(8.dp))
        Text(explain(r), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Panel("Progression des prises") { ProgressChart(r) }
    Panel("Tableau des prises") {
        Box(Modifier.height(320.dp)) { ShotTable(r.shots) }
    }
    if (r.warnings.isNotEmpty()) {
        Panel("Avertissements") {
            r.warnings.forEach { Text("• $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(bottom = 4.dp)) }
        }
    }
    Text(StackResult.DISCLAIMER, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Panel(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
            content()
        }
    }
}

@Composable
private fun HeroCard(r: StackResult, modifier: Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text("Nombre de photographies", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimary)
            Text("${r.numberOfShots}", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            Text("estimation théorique", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, sub: String, modifier: Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun MessageCard(text: String, error: Boolean) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Text(
            text,
            Modifier.padding(18.dp),
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ConfigPanel(
    library: ProfileLibrary,
    fields: FormFields,
    onChange: (FormFields) -> Unit,
    onManageProfiles: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier.background(MaterialTheme.colorScheme.surface)) {
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 20.dp, top = 20.dp, bottom = 20.dp, end = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Focus Stacking", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Calculateur de séquence", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))

            val sensor = library.sensors.firstOrNull { it.id == fields.sensorId }
            val lens = library.lenses.firstOrNull { it.id == fields.lensId }

            Dropdown("Appareil photo", library.sensors, sensor, { it.name }) { onChange(fields.copy(sensorId = it.id)) }
            sensor?.let {
                Text(
                    "Pixel ${fmt(it.toEngine().pixelPitchMm * 1000, 2)} µm · cercle de confusion ${fmt(it.circleOfConfusionMm, 3)} mm",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Dropdown("Objectif", library.lenses, lens, { it.name }) { onChange(fields.copy(lensId = it.id)) }
            lens?.let {
                Text(
                    "f = ${fmt(it.focalLengthMm, 0)} mm · f/${fmt(it.maxAperture, 1)} à f/${fmt(it.minAperture, 0)}" +
                        (it.maxMagnification?.let { m -> " · jusqu'à ${fmt(m, 1)}×" } ?: ""),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onManageProfiles, modifier = Modifier.fillMaxWidth()) {
                Text("Gérer les appareils et objectifs")
            }

            val choices = apertureChoices(lens)
            val ap = FormParser.parseNumber(fields.aperture)
            Dropdown(
                "Ouverture (valeurs disponibles sur l'objectif)",
                choices,
                choices.firstOrNull { ap != null && kotlin.math.abs(it - ap) < 1e-9 },
                { "f/${plain(it, 1)}" },
            ) { onChange(fields.copy(aperture = plain(it, 1))) }
            NumberField("Grossissement (×)", fields.magnification) { onChange(fields.copy(magnification = it)) }
            NumberField("Profondeur totale du sujet (mm)", fields.depthMm) { onChange(fields.copy(depthMm = it)) }
            NumberField("Chevauchement souhaité (%)", fields.overlapPct) { onChange(fields.copy(overlapPct = it)) }
            NumberField("Marge de sécurité (mm, de chaque côté)", fields.marginMm) { onChange(fields.copy(marginMm = it)) }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Switch(checked = fields.advanced, onCheckedChange = { onChange(fields.copy(advanced = it)) })
                Text("Mode avancé")
            }
            if (fields.advanced) {
                NumberField("Longueur d'onde (nm)", fields.wavelengthNm) { onChange(fields.copy(wavelengthNm = it)) }
                NumberField("Rigueur du flou (1 = cercle de confusion)", fields.blurFactor) { onChange(fields.copy(blurFactor = it)) }
                NumberField("Temps par prise (s, optionnel)", fields.secondsPerShot) { onChange(fields.copy(secondsPerShot = it)) }
            }
        }
        VerticalScrollbar(
            rememberScrollbarAdapter(scroll),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp),
            style = scrollbarStyle(),
        )
    }
}

@Composable
internal fun NumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) {
    val bad = value.isNotBlank() && FormParser.parseNumber(value) == null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = bad,
        modifier = modifier,
    )
}

@Composable
private fun <T> Dropdown(label: String, items: List<T>, selected: T?, text: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selected?.let(text) ?: "—", maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                items.forEach { item ->
                    DropdownMenuItem(text = { Text(text(item)) }, onClick = { onSelect(item); open = false })
                }
            }
        }
    }
}
