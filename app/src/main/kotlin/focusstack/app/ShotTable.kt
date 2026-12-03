package focusstack.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import focusstack.engine.ShotRow

private val weights = listOf(0.6f, 1.1f, 1.2f, 2.0f, 2.0f, 1.6f)
private val headers = listOf("N°", "Position (mm)", "Distance cumulée (mm)", "Zone de netteté (mm)", "Zone de couverture (mm)", "Chevauchement")

@Composable
private fun RowScope.Cell(text: String, weight: Float, bold: Boolean = false) {
    Text(
        text = text,
        modifier = Modifier.weight(weight).padding(horizontal = 8.dp, vertical = 6.dp),
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
fun ShotTable(shots: List<ShotRow>, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
                headers.forEachIndexed { i, h -> Cell(h, weights[i], bold = true) }
            }
        }
        itemsIndexed(shots) { i, s ->
            val bg = if (i % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background
            Row(Modifier.fillMaxWidth().background(bg)) {
                Cell("${s.index}", weights[0])
                Cell(fmt(s.focusPositionMm, 3), weights[1])
                Cell(fmt(s.cumulativeTravelMm, 3), weights[2])
                Cell("${fmt(s.sharpStartMm, 3)} → ${fmt(s.sharpEndMm, 3)}", weights[3])
                Cell("${fmt(s.coverageStartMm, 3)} → ${fmt(s.coverageEndMm, 3)}", weights[4])
                Cell(
                    s.overlapWithPreviousMm?.let { "${fmt(it, 3)} mm (${fmt(s.overlapWithPreviousPct ?: 0.0, 1)} %)" } ?: "—",
                    weights[5],
                )
            }
        }
    }
}
