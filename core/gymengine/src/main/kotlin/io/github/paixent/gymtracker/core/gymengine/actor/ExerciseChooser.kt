package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.Training
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercise
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom

/** Entscheidet, was das Männchen als Nächstes zeigt. */
internal class ExerciseChooser(private val random: SeededRandom) {
    /**
     * Übungen zum Ausprobieren, die beste zuerst. [last] war gerade dran, [done] zählt die Übungen bisher.
     * Zuerst kommt ein Aufwärmen, außer die eingetragene Übung lässt sich gleich zeigen. Alle vier Übungen wird getrunken.
     */
    fun choose(plan: Floorplan, training: Training, last: Exercise?, done: Int): List<Exercise> {
        val all = Exercises.all.filter { isPossible(plan, it) }
        val work = all.filter { !it.isWarmUp && !it.isBreak }
        val wanted = wantedExercises(training).map(Exercises::byId).filter { it in all }
        val out = ArrayList<Exercise>()
        if (work.isEmpty() || (done == 0 && wanted.isEmpty())) {
            out += shuffled(all.filter { it.isWarmUp && it !== last }).take(if (work.isEmpty()) 9 else 1)
        }
        if (done > 0 && done % 4 == 0) out += all.filter { it.isBreak }
        val equipment = EQUIPMENT[training.equipment].orEmpty()
        val other = shuffled(work.filter { it !== last }).sortedBy { e -> if (e.item in equipment || e.needs.any { it in equipment }) 0 else 1 }
        if (wanted.isNotEmpty() && last !== wanted[0]) {
            out += wanted
        } else if (wanted.isNotEmpty()) {
            out += shuffled(work.filter { it !in wanted })
            out += wanted
        }
        return out + other + shuffled(all)
    }

    private fun isPossible(plan: Floorplan, e: Exercise): Boolean {
        fun has(item: Equipment) = plan.items.any { it.item == item }
        fun canUse(item: Equipment) = plan.items.any { it.item == item && plan.canUse(it) }
        return !(e.item?.let(::canUse) == false) && (!e.needsBar || has(Equipment.LANGHANTEL) || has(Equipment.POWER_RACK)) &&
            (e.needs.isEmpty() || e.needs.any(::canUse))
    }

    private fun shuffled(list: List<Exercise>): List<Exercise> {
        val out = list.toMutableList()
        for (i in out.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            out[i] = out[j].also { out[j] = out[i] }
        }
        return out
    }

    private companion object {
        /** Womit die Übungen eines Geräts aus dem Übungskatalog hier gezeigt werden. */
        val EQUIPMENT = mapOf(
            "LANGHANTEL" to listOf(Equipment.LANGHANTEL, Equipment.POWER_RACK),
            "SZ_STANGE" to listOf(Equipment.LANGHANTEL),
            "SMITH" to listOf(Equipment.POWER_RACK),
            "KURZHANTEL" to Exercise.DUMBBELL_SOURCES,
            "KABEL" to listOf(Equipment.KABELZUG, Equipment.LATZUG),
            "MASCHINE" to listOf(Equipment.BRUSTPRESSE, Equipment.LATZUG, Equipment.BEINPRESSE),
            "KETTLEBELL" to listOf(Equipment.KETTLEBELLS),
            "CARDIO" to listOf(Equipment.LAUFBAND, Equipment.SPINNING_RAD, Equipment.RUDERGERAET),
            "KOERPERGEWICHT" to listOf(Equipment.MATTE, Equipment.SPRUNGBOX, Equipment.POWER_RACK, Equipment.BOXRING),
            "BAND" to listOf(Equipment.MATTE),
        )
    }
}
