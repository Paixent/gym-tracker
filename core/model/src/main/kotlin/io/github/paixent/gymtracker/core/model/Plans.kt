package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Was an welchem Tag dran ist. Jede Änderung liefert einen neuen Plan.

/** [day] ist null bei Pause. [index] ist die Stelle in [Plan.cycle] oder, bei festen Wochentagen, in [Plan.week]. */
data class Due(val day: PlanDay?, val index: Int)

data class NextTraining(val date: LocalDate, val day: PlanDay) {
    /** „Morgen: Limbs“ oder „Freitag: Torso“ */
    fun whenText(today: LocalDate): String = (if (ChronoUnit.DAYS.between(today, date) == 1L) "Morgen" else date.weekdayName) + ": " + day.name
}

fun Plan.day(id: Long?): PlanDay? = days.find { it.id == id }

/** Stelle im Wechsel, die am Tag [date] dran ist, -1 bei leerem Wechsel. Liegt [date] in der Zukunft, siehe [dueOn]. */
fun Plan.cycleAt(date: LocalDate): Int {
    val size = cycle.size
    if (size == 0) return -1
    val gap = ChronoUnit.DAYS.between(anchorDate, date)
    if (missed == MissedRule.WEITER || gap <= 0) return Math.floorMod(anchorIndex + gap, size)
    var index = Math.floorMod(anchorIndex, size)
    // Pausen vergehen, Trainings warten.
    repeat(minOf(gap, size + 1L).toInt()) { if (cycle[index] == null) index = (index + 1) % size }
    return index
}

/**
 * Was am Tag [date] dran ist, oder null ohne Tage oder Rhythmus.
 *
 * Bis [today] zählt, was wirklich trainiert wurde. Danach geht die Vorschau davon aus, dass kein Training ausfällt.
 */
fun Plan.dueOn(date: LocalDate, today: LocalDate): Due? {
    if (days.isEmpty()) return null
    if (mode == PlanMode.WOCHE) {
        val index = date.dayOfWeek.value - 1
        return Due(day(week[index]), index)
    }
    if (cycle.isEmpty()) return null
    val ahead = ChronoUnit.DAYS.between(today, date).coerceAtLeast(0)
    val index = Math.floorMod(cycleAt(if (ahead > 0) today else date) + ahead, cycle.size)
    return Due(day(cycle[index]), index)
}

/** So weit wird nach dem nächsten Training gesucht. Danach kommt nur noch Pause. */
private const val LOOK_AHEAD_DAYS = 31L

/** Der nächste Trainingstag nach [date]. */
fun Plan.nextTraining(date: LocalDate, today: LocalDate): NextTraining? {
    for (offset in 1..LOOK_AHEAD_DAYS) {
        val next = date.plusDays(offset)
        dueOn(next, today)?.day?.let { return NextTraining(next, it) }
    }
    return null
}

/** Nach einem Training mit Tag [dayId] am Tag [date]: Der Wechsel geht hinter diesem Tag weiter. */
fun Plan.advance(dayId: Long, date: LocalDate): Plan {
    if (mode != PlanMode.WECHSEL || missed == MissedRule.WEITER) return this
    val from = cycleAt(date)
    val trained = cycle.indices.map { (from + it) % cycle.size }.find { cycle[it] == dayId } ?: return this
    return copy(anchorDate = date.plusDays(1), anchorIndex = (trained + 1) % cycle.size)
}

/** Heute ist Stelle [index] im Wechsel dran, der Rest rückt mit. */
fun Plan.shiftTo(index: Int, today: LocalDate): Plan = copy(anchorDate = today, anchorIndex = index)

/** Eine Stelle im Wechsel. [dayId] null ist Pause. Neue Stellen lassen [today] weg. */
data class CycleStep(val dayId: Long?, val today: Boolean = false)

/** Stellen entfernen, hinzufügen oder verschieben, ohne dass sich ändert, was heute dran ist. */
fun Plan.editCycle(today: LocalDate, change: (List<CycleStep>) -> List<CycleStep>): Plan {
    val now = cycleAt(today)
    val steps = change(cycle.mapIndexed { i, id -> CycleStep(id, today = i == now) })
    val kept = steps.indexOfFirst { it.today }
    val index = if (kept >= 0) kept else now.coerceAtMost(steps.lastIndex).coerceAtLeast(0)
    return copy(cycle = steps.map { it.dayId }, anchorDate = today, anchorIndex = index)
}

/** Löscht den Tag auch aus Wechsel und Woche. */
fun Plan.removeDay(id: Long, today: LocalDate): Plan =
    editCycle(today) { steps -> steps.filter { it.dayId != id } }
        .copy(week = week.map { if (it == id) null else it }, days = days.filter { it.id != id })

/** Vorlagen geben nur Tage und Rhythmus vor. Die Übungen trägt man selbst ein. */
enum class PlanTemplate(
    val nameDe: String,
    private val dayNames: List<String>,
    /** Nummern der Tage, null ist Pause. Je Vorlage ist nur eines von beiden vorgegeben. */
    private val cycle: List<Int?>? = null,
    private val week: List<Int?>? = null,
) {
    TORSO("Torso / Limbs", listOf("Torso", "Limbs"), cycle = listOf(0, 1, null)),
    UPPER("Upper / Lower", listOf("Upper", "Lower"), week = listOf(0, 1, null, 0, 1, null, null)),
    PPL("Push / Pull / Beine", listOf("Push", "Pull", "Beine"), cycle = listOf(0, 1, 2, null)),
    PPLUL("Push / Pull / Beine + Upper / Lower", listOf("Push", "Pull", "Beine", "Upper", "Lower"), week = listOf(0, 1, 2, null, 3, 4, null)),
    GANZ("Ganzkörper", listOf("Ganzkörper A", "Ganzkörper B"), week = listOf(0, null, 1, null, 0, null, null)),
    EINZELN("Eine Muskelgruppe pro Tag", listOf("Brust", "Rücken", "Beine", "Schultern", "Arme"), week = listOf(0, 1, 2, 3, 4, null, null)),
    EIGEN("Eigener Plan", listOf("Tag 1"), cycle = listOf(0, null)),
    ;

    /** Auch der Rhythmus, den die Vorlage nicht nutzt, ist gefüllt, damit sich gleich umstellen lässt. */
    fun create(today: LocalDate): Plan {
        val ids = dayNames.indices.map { -1L - it }
        fun List<Int?>.toIds() = map { number -> number?.let(ids::get) }
        return Plan(
            name = if (this == EIGEN) "Mein Plan" else nameDe,
            days = dayNames.mapIndexed { i, name -> PlanDay(ids[i], name) },
            mode = if (cycle != null) PlanMode.WECHSEL else PlanMode.WOCHE,
            cycle = cycle?.toIds() ?: (ids + null),
            week = week?.toIds() ?: List(7) { if (it % 2 == 0 && it <= 4) ids[it / 2 % ids.size] else null },
            anchorDate = today,
        )
    }
}

/** Der Rhythmus in einem Satz: „Torso, Limbs, Pause“ oder „4 feste Tage pro Woche“. */
fun Plan.rhythmText(): String {
    if (mode == PlanMode.WOCHE) {
        val count = week.count { it != null }
        return if (count == 1) "1 fester Tag pro Woche" else "$count feste Tage pro Woche"
    }
    return cycle.joinToString(", ") { day(it)?.name ?: "Pause" }.ifEmpty { "Noch kein Rhythmus" }
}

/** Kurz genug für eine Zelle im Wochenstreifen: „Oberk.“, „Ganz A“. */
fun shortDayName(name: String): String = when {
    name.length <= 6 -> name
    name[name.length - 2].isWhitespace() && !name.last().isWhitespace() -> "${name.take(4).trim()} ${name.last()}"
    // Ein Emoji besteht aus zwei Zeichen und darf nicht halbiert werden.
    else -> name.take(5).trimEnd { it.isWhitespace() || it.isHighSurrogate() }.trimStart() + "."
}
