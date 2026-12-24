package io.github.paixent.gymtracker.core.gymengine.exercise

/** Alle Übungen, die das Männchen zeigen kann. */
internal object Exercises {
    /** Die Reihenfolge entscheidet mit, was als Nächstes gewählt wird. */
    val all: List<Exercise> = listOf(
        MACHINE_EXERCISES,
        RACK_EXERCISES,
        BENCH_EXERCISES,
        BARBELL_EXERCISES,
        DUMBBELL_EXERCISES,
        BOX_AND_KETTLEBELL_EXERCISES,
        CABLE_EXERCISES,
        MAT_EXERCISES,
        RING_EXERCISES,
        WARM_UP_EXERCISES,
    ).flatten()

    private val byId = all.associateBy { it.id }

    fun byId(id: String): Exercise = checkNotNull(byId[id]) { "Übung $id fehlt" }
}
