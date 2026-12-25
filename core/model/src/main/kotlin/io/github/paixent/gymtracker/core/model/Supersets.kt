package io.github.paixent.gymtracker.core.model

// Ein Supersatz sind mindestens zwei Übungen direkt nacheinander, deren [supersetGroup] dieselbe Zahl hat. Pläne und
// laufende Trainings halten sich an dieselben Regeln.

/** Was einen Platz in einer Reihe von Übungen hat und zu einem Supersatz gehören kann. */
interface Groupable {
    val supersetGroup: Int?
}

internal fun WorkoutEntry.inGroup(group: Int?) = if (supersetGroup == group) this else copy(supersetGroup = group)
internal fun PlanExercise.inGroup(group: Int?) = if (supersetGroup == group) this else copy(supersetGroup = group)

// ---------------------------------------------------------------- Training

/** Macht aus zwei Übungen einen Supersatz. Die zweite rückt dafür direkt hinter die erste oder deren Supersatz. Gehört nur die zweite schon zu einem, kommt die erste dort dazu. */
fun Workout.superset(first: Int, second: Int): Workout = copy(entries = entries.joined(first, second, WorkoutEntry::inGroup))

/** Löst die Übung aus ihrem Supersatz. */
fun Workout.unlink(entryIndex: Int): Workout = copy(entries = entries.unlinked(entryIndex, WorkoutEntry::inGroup))

/**
 * Welche Übung im Supersatz als Nächstes dran ist, nachdem bei [entryIndex] ein Satz fertig ist: die nächste, der in
 * dieser Runde noch ein Satz fehlt, sonst wieder die erste mit offenen Sätzen. Null ohne Supersatz oder am Ende.
 */
fun Workout.nextInSuperset(entryIndex: Int): Int? {
    val group = entries.getOrNull(entryIndex)?.supersetGroup ?: return null
    val open = entries.indices.filter { i -> entries[i].supersetGroup == group && entries[i].sets.any { !it.done } }
    if (open.none { it != entryIndex }) return null
    val round = entries[entryIndex].sets.count { it.done }
    return open.firstOrNull { it > entryIndex && entries[it].sets.count { set -> set.done } < round } ?: open.first()
}

// ---------------------------------------------------------------- Plan

fun PlanDay.superset(first: Int, second: Int): PlanDay = copy(exercises = exercises.joined(first, second, PlanExercise::inGroup))

fun PlanDay.unlink(index: Int): PlanDay = copy(exercises = exercises.unlinked(index, PlanExercise::inGroup))

fun PlanDay.moveExercise(from: Int, to: Int): PlanDay =
    if (from !in exercises.indices || to !in exercises.indices || from == to) this else copy(exercises = exercises.movedInGroups(from, to, PlanExercise::inGroup))

fun PlanDay.removeExercise(index: Int): PlanDay =
    copy(exercises = exercises.filterIndexed { i, _ -> i != index }.withCleanGroups(PlanExercise::inGroup))

// ---------------------------------------------------------------- Für beide

/** Stellen aller Übungen, die mit der an [index] einen Supersatz bilden, ohne sie selbst. */
fun List<Groupable>.partners(index: Int): List<Int> {
    val group = getOrNull(index)?.supersetGroup ?: return emptyList()
    return indices.filter { it != index && this[it].supersetGroup == group }
}

private fun <T : Groupable> List<T>.joined(first: Int, second: Int, inGroup: T.(Int?) -> T): List<T> {
    if (first !in indices || second !in indices || first == second) return this
    // Hat nur die zweite schon einen Supersatz, kommt die erste dort dazu.
    if (this[first].supersetGroup == null && this[second].supersetGroup != null) return joined(second, first, inGroup)
    val group = this[first].supersetGroup ?: freeGroup()
    if (this[second].supersetGroup == group) return this
    val moved = this[second].inGroup(group)
    val rest = mapIndexedNotNull { i, item -> if (i == second) null else if (i == first) item.inGroup(group) else item }
    val at = rest.indexOfLast { it.supersetGroup == group } + 1
    return (rest.take(at) + moved + rest.drop(at)).withCleanGroups(inGroup)
}

private fun <T : Groupable> List<T>.unlinked(index: Int, inGroup: T.(Int?) -> T): List<T> =
    mapIndexed { i, item -> if (i == index) item.inGroup(null) else item }.withCleanGroups(inGroup)

internal fun <T : Groupable> List<T>.movedInGroups(from: Int, to: Int, inGroup: T.(Int?) -> T): List<T> {
    val list = toMutableList()
    val item = list.removeAt(from)
    val before = list.getOrNull(to - 1)?.supersetGroup
    val after = list.getOrNull(to)?.supersetGroup
    val group = if (before != null && before == after) before else item.supersetGroup.takeIf { it == before || it == after }
    list.add(to, item.inGroup(group))
    return list.withCleanGroups(inGroup)
}

private fun List<Groupable>.freeGroup(): Int = (maxOfOrNull { it.supersetGroup ?: 0 } ?: 0) + 1

/** Zerfällt ein Supersatz, bekommt der hintere Teil eine neue Zahl. Einzelne Übungen gehören zu keinem. */
internal fun <T : Groupable> List<T>.withCleanGroups(inGroup: T.(Int?) -> T): List<T> {
    val result = ArrayList<T>(size)
    val used = HashSet<Int>()
    var free = freeGroup()
    var start = 0
    while (start < size) {
        val group = this[start].supersetGroup
        var end = start + 1
        while (group != null && end < size && this[end].supersetGroup == group) end++
        val kept = if (group == null || end - start < 2) null else if (used.add(group)) group else free++
        for (i in start until end) result += this[i].inGroup(kept)
        start = end
    }
    return result
}
