package io.github.paixent.gymtracker.core.model

import java.time.LocalDate

/** Läuft der Plan der Reihe nach durch, egal welcher Wochentag ist, oder hat jeder Wochentag seinen festen Platz. */
enum class PlanMode { WECHSEL, WOCHE }

/** Was im Wechsel nach einem ausgelassenen Training gilt: Es bleibt dran, oder der Plan läuft nach Kalender weiter. */
enum class MissedRule { WARTEN, WEITER }

/** Ein Trainingsplan mit einem oder mehreren Tagen, zum Beispiel Torso und Limbs, und einem Rhythmus. */
data class Plan(
    val id: Long = 0,
    val name: String,
    /** Neue Tage haben eine negative Id, die nur in diesem Plan eindeutig ist. Beim Speichern bekommen sie eine echte. */
    val days: List<PlanDay> = emptyList(),
    /** Genau ein Plan ist aktiv; aus ihm kommt, was heute dran ist. */
    val active: Boolean = false,
    val mode: PlanMode = PlanMode.WECHSEL,
    val missed: MissedRule = MissedRule.WARTEN,
    /** Ids der Tage der Reihe nach, null ist Pause. */
    val cycle: List<Long?> = emptyList(),
    /** Montag bis Sonntag, immer sieben Einträge. */
    val week: List<Long?> = List(7) { null },
    /** Am Tag [anchorDate] ist Stelle [anchorIndex] in [cycle] dran. */
    val anchorDate: LocalDate,
    val anchorIndex: Int = 0,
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
    override val supersetGroup: Int? = null,
    val note: String = "",
    /** Geplante Dauer oder Strecke je Satz, statt der Wiederholungen bei Übungen, die danach zählen. */
    val seconds: Int? = null,
    val meters: Int? = null,
) : Groupable
