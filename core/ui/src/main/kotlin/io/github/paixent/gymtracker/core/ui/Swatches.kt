package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Runde Farbfelder in einer Reihe, Farben als 0xRRGGBB mit Namen. */
@Composable
fun Swatches(colors: List<Pair<String, Int>>, value: Int, onChoose: (Int) -> Unit) {
    val line = Gym.colors
    Row(Modifier.fillMaxWidth()) {
        for ((name, color) in colors) {
            val chosen = color == value
            Box(
                Modifier.weight(1f).height(48.dp).selectable(chosen, null, null, role = Role.RadioButton) { onChoose(color) }.semantics { contentDescription = name }
                    .then(if (chosen) Modifier.frame(Color.Transparent, line.accentLine, width = 2.dp) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Spacer(Modifier.size(32.dp).frame(Color(color or 0xFF000000.toInt()), line.lineStrong, 16.dp)) }
        }
    }
}
