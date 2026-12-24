package io.github.paixent.gymtracker.core.model

/** Ein Trainingsplan mit einem oder mehreren Tagen, zum Beispiel Tag A und Tag B. */
data class Plan(
    val id: Long = 0,
    val name: String,
    val days: List<PlanDay> = emptyList(),
    /** Genau ein Plan ist aktiv; aus ihm schlägt die Startseite den nächsten Tag vor. */
    val active: Boolean = false,
)

data class PlanDay(
    val id: Long = 0,
    val name: String,
    val exercises: List<PlanExercise> = emptyList(),
)

data class PlanExercise(
    val id: Long = 0,
    val exerciseId: String,
    val sets: Int = 3,
    val repsMin: Int = 8,
    val repsMax: Int = 12,
    val restSeconds: Int = 120,
    /** Übungen mit derselben Zahl bilden einen Supersatz. */
    val supersetGroup: Int? = null,
    val note: String = "",
    /** Geplante Dauer oder Strecke je Satz, statt der Wiederholungen bei Übungen, die danach zählen. */
    val seconds: Int? = null,
    val meters: Int? = null,
)
