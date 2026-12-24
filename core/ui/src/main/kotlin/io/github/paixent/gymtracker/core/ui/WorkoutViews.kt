package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.text

/** Ein beendetes Training als Liste: je Übung die geschafften Sätze. */
@Composable
fun WorkoutList(workout: Workout, exercises: Map<String, Exercise>, modifier: Modifier = Modifier) {
    val line = Gym.colors.line
    Column(modifier.fillMaxWidth()) {
        for (entry in workout.entries) {
            val done = entry.sets.filter { it.done }
            if (done.isEmpty()) continue
            val exercise = exercises[entry.exerciseId]
            Column(Modifier.fillMaxWidth().lineAbove(line).padding(vertical = 9.dp).semantics(mergeDescendants = true) {}) {
                Text(exercise.name, style = Gym.type.item)
                Muted(done.joinToString(", ") { it.text(exercise?.tracking) })
                if (entry.note.isNotEmpty()) Text(entry.note, style = Gym.type.small)
            }
        }
    }
}

/** Name der Übung, auch wenn sie inzwischen gelöscht ist. */
val Exercise?.name: String get() = this?.nameDe ?: "Gelöschte Übung"

/** Große Zahl mit Erklärung darunter. */
data class Figure(val value: String, val label: String)

/** Zahlen nebeneinander, [big] für die Zusammenfassung nach dem Training. */
@Composable
fun Figures(figures: List<Figure>, modifier: Modifier = Modifier, big: Boolean = false) {
    Row(modifier.fillMaxWidth(), if (big) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp)) {
        for (figure in figures) Column((if (big) Modifier else Modifier.weight(1f)).semantics(mergeDescendants = true) {}) {
            Text(figure.value, style = if (big) Gym.type.number(38, 44) else Gym.type.number(26, 32), maxLines = 1)
            Muted(figure.label, style = Gym.type.smallStrong)
        }
    }
}
