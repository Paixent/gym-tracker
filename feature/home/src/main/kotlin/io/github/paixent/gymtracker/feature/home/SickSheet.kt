package io.github.paixent.gymtracker.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.formatDayWithWeekday
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.LocalServices
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.StepButton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Kranktage eintragen oder ändern. Ohne [id] ein neuer Zeitraum ab [epochDay]. */
@Composable
fun SickSheet(epochDay: Long, id: Long?, onClose: () -> Unit) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val today by services.today.collectAsStateWithLifecycle()
    var from by rememberSaveable { mutableLongStateOf(epochDay) }
    var to by rememberSaveable { mutableLongStateOf(epochDay) }
    var note by rememberSaveable { mutableStateOf("") }
    var loaded by rememberSaveable { mutableStateOf(id == null) }
    LaunchedEffect(id) {
        if (loaded) return@LaunchedEffect
        services.data.sick.observeAll().first().find { it.id == id }?.let {
            from = it.from.toEpochDay()
            to = it.to.toEpochDay()
            note = it.note
        }
        loaded = true
    }
    fun leave(text: String, action: suspend () -> Unit) {
        // Das Blatt verschwindet sofort, gespeichert wird trotzdem zu Ende.
        services.scope.launch { action() }
        onClose()
        navigator.toast(text)
    }
    GymSheet(
        onClose,
        "Krank",
        "Deine Serie pausiert, du verlierst nichts.",
        foot = {
            ButtonPair {
                if (id != null) GymButton("Löschen", { leave("Kranktage gelöscht") { services.data.sick.delete(id) } }, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton(
                    "Speichern",
                    {
                        val period = SickPeriod(id ?: 0, LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(to), note.trim())
                        leave("Eingetragen. Deine Serie pausiert.") { services.data.sick.save(period) }
                    },
                    Modifier.weight(1f), accent = true, size = ButtonSize.SMALL, enabled = loaded,
                )
            }
        },
    ) {
        RowList {
            DateRow("Von", from) { step ->
                val next = from + step
                if (next <= today.toEpochDay()) {
                    from = next
                    if (to < next) to = next
                }
            }
            DateRow("Bis", to) { step ->
                to += step
                if (from > to) from = to
            }
        }
        Muted(plural((to - from + 1).toInt(), "Tag", "Tage"), Modifier.padding(top = 10.dp))
        GymField(note, { note = it }, "Notiz, freiwillig", Modifier.padding(top = 16.dp), placeholder = "zum Beispiel Erkältung", onSheet = true)
    }
}

@Composable
private fun DateRow(label: String, epochDay: Long, onStep: (Int) -> Unit) {
    ListRow(label, formatDayWithWeekday(LocalDate.ofEpochDay(epochDay))) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StepButton(GymIcon.MINUS, "$label einen Tag früher", { onStep(-1) })
            StepButton(GymIcon.PLUS, "$label einen Tag später", { onStep(1) })
        }
    }
}
