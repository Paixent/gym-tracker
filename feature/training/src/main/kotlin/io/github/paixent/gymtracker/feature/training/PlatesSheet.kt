package io.github.paixent.gymtracker.feature.training

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.PLATE_SIZES_KG
import io.github.paixent.gymtracker.core.model.PlateLoad
import io.github.paixent.gymtracker.core.model.formatWeight
import io.github.paixent.gymtracker.core.model.plateLoad
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Stepper
import io.github.paixent.gymtracker.core.ui.Text

/** Welche Scheiben auf jede Seite der Stange kommen. */
@Composable
internal fun PlatesSheet(totalKg: Double, barKg: Double, onTotal: (Int) -> Unit, onBar: (Int) -> Unit, onClose: () -> Unit) {
    val load = plateLoad(totalKg, barKg)
    GymSheet(onClose, "Scheiben", "Für jede Seite der Stange") {
        PlateDrawing(load, Modifier.padding(vertical = 8.dp))
        Text(load?.textDe ?: "Weniger als die leere Stange", Modifier.padding(top = 4.dp), Gym.type.section)
        if (load != null && load.missingKg > 0) Muted("${formatWeight(load.missingKg)} kg gehen mit den üblichen Scheiben nicht auf.", Modifier.padding(top = 4.dp))
        RowList(Modifier.padding(top = 16.dp)) {
            ListRow("Gewicht", "Mit Stange") { Stepper("${formatWeight(totalKg)} kg", "Gewicht", onTotal, wide = true) }
            ListRow("Leere Stange", "Merkt sich die App") { Stepper("${formatWeight(barKg)} kg", "Stange", onBar, wide = true) }
        }
    }
}

/** „Je Seite 2 × 20 + 5“ */
internal fun plateText(totalKg: Double, barKg: Double): String = when (val load = plateLoad(totalKg, barKg)) {
    null -> "Weniger als die leere Stange"
    else -> if (load.perSide.isEmpty()) "Nur die Stange" else "Je Seite ${load.textDe}" + if (load.missingKg > 0) ", geht nicht ganz auf" else ""
}

/** Das Ende der Stange von der Seite, schwere Scheiben sind höher und dicker. */
@Composable
private fun PlateDrawing(load: PlateLoad?, modifier: Modifier) {
    val colors = Gym.colors
    Spacer(
        modifier.fillMaxWidth().height(104.dp).drawBehind {
            val middle = size.height / 2
            val bar = 8.dp.toPx()
            drawRoundRect(colors.steel, Offset(0f, middle - bar / 2), Size(size.width, bar), CornerRadius(bar / 2))
            drawRoundRect(colors.muted, Offset(28.dp.toPx(), middle - 11.dp.toPx()), Size(8.dp.toPx(), 22.dp.toPx()), CornerRadius(2.dp.toPx()))
            val plates = load?.perSide.orEmpty()
            val gap = 3.dp.toPx()
            val start = 40.dp.toPx()
            val widths = plates.map { (9 + 13 * (it / PLATE_SIZES_KG.first()).toFloat()).dp.toPx() }
            // Sehr viele Scheiben rücken zusammen, damit alle zu sehen sind.
            val shrink = ((size.width - start - 12.dp.toPx()) / (widths.sum() + gap * plates.size).coerceAtLeast(1f)).coerceAtMost(1f)
            var x = start
            plates.forEachIndexed { i, plate ->
                val height = (34 + 66 * kotlin.math.sqrt(plate / PLATE_SIZES_KG.first()).toFloat()).dp.toPx().coerceAtMost(size.height)
                drawRoundRect(if (plate >= 15) colors.level3 else if (plate >= 5) colors.level2 else colors.level1, Offset(x, middle - height / 2), Size(widths[i] * shrink, height), CornerRadius(3.dp.toPx()))
                x += (widths[i] + gap) * shrink
            }
        },
    )
}
