package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.MuscleGroup

/**
 * Suche über Namen, englische Namen, Muskeln und Geräte, die Tippfehler verzeiht. Sie arbeitet genauso wie in
 * der Simulation (catalog.js). Der Aufbau kostet einmal Zeit und gehört in den Hintergrund, danach ist
 * [find] schnell genug für jeden getippten Buchstaben.
 */
class ExerciseSearch(exercises: List<Exercise>) {
    private class Entry(val exercise: Exercise) {
        private val names = (listOf(exercise.nameDe, exercise.nameEn) + exercise.aliases).filter { it.isNotEmpty() }.map(::fold)

        val firstName = names.firstOrNull().orEmpty()
        val words = names.words()

        /** Ohne Leerzeichen, damit „facepull“ auch „Face Pull“ findet. */
        val joined = names.map { it.replace(" ", "") }

        val extraWords = (
            exercise.primary.map(Muscle::nameDe) +
                exercise.primary.map { it.group.nameDe } +
                exercise.equipment.nameDe
            ).map(::fold).words()
    }

    private val entries = exercises.map(::Entry)

    /**
     * Beste Treffer zuerst. Ohne Suchtext kommen alle Übungen, zuerst die mit den meisten [timesDone], danach die
     * gängigen.
     */
    fun find(
        text: String = "",
        group: MuscleGroup? = null,
        equipment: Equipment? = null,
        timesDone: (exerciseId: String) -> Int = { 0 },
    ): List<Exercise> {
        val tokens = fold(text).split(' ').filter { it.isNotEmpty() }
        return entries.mapNotNull { entry ->
            val exercise = entry.exercise
            val score = when {
                group != null && exercise.primary.none { it.group == group } -> 0
                equipment != null && exercise.equipment != equipment -> 0
                tokens.isEmpty() -> 1 + timesDone(exercise.id)
                else -> score(entry, tokens)
            }
            if (score > 0) entry to score else null
        }.sortedWith(
            compareByDescending<Pair<Entry, Int>> { it.second }
                .thenBy { it.first.exercise.popularity }
                .thenBy { if (tokens.isEmpty()) 0 else it.first.exercise.nameDe.length }
                .thenBy { it.first.firstName },
        ).map { it.first.exercise }
    }

    /** Jedes Wort muss passen, sonst 0. */
    private fun score(entry: Entry, tokens: List<String>): Int {
        var sum = 0
        for (token in tokens) {
            val score = score(entry, token)
            if (score == 0) return 0
            sum += score
        }
        return sum
    }

    private fun score(entry: Entry, token: String): Int {
        val typos = when (token.length) {
            in 0..3 -> 0
            in 4..7 -> 1
            else -> 2
        }
        return when {
            entry.firstName.startsWith(token) -> 9
            entry.words.any { it.startsWith(token) } -> 8
            token.length > 2 && entry.joined.any { token in it } -> 6
            entry.extraWords.any { it.startsWith(token) } -> 5
            typos > 0 && entry.words.any { nearPrefix(token, it, typos) } -> 3
            typos > 0 && entry.extraWords.any { nearPrefix(token, it, typos) } -> 2
            else -> 0
        }
    }
}

private fun List<String>.words(): List<String> = flatMap { it.split(' ') }.filter { it.isNotEmpty() }.distinct()

/** Macht ä, ae und a gleich, ebenso ö, ü und ß, und lässt nur Buchstaben, Ziffern und einzelne Leerzeichen übrig. */
private fun fold(text: String): String = text.lowercase()
    .replace("ä", "a").replace("ae", "a")
    .replace("ö", "o").replace("oe", "o")
    .replace("ü", "u").replace("ue", "u")
    .replace("ß", "ss")
    .replace(NOT_ALPHANUMERIC, " ")
    .trim()

private val NOT_ALPHANUMERIC = Regex("[^a-z0-9]+")

/** Ob [token] mit höchstens [max] Tippfehlern der Anfang von [word] ist. Vertauschte Nachbarn zählen als einer. */
private fun nearPrefix(token: String, word: String, max: Int): Boolean {
    val second = word.getOrNull(1)
    // Der Anfang stimmt fast immer; das spart die Rechnung für die allermeisten Wörter.
    if (token[0] != word[0] && token[1] != second && token[0] != second) return false
    val length = minOf(word.length, token.length + max)
    var beforeLast = IntArray(length + 1)
    var last = IntArray(length + 1)
    var current = IntArray(length + 1) { it }
    for (i in 1..token.length) {
        val reused = beforeLast
        beforeLast = last
        last = current
        current = reused
        current[0] = i
        for (j in 1..length) {
            val replace = last[j - 1] + if (token[i - 1] == word[j - 1]) 0 else 1
            current[j] = minOf(last[j] + 1, current[j - 1] + 1, replace)
            if (i > 1 && j > 1 && token[i - 1] == word[j - 2] && token[i - 2] == word[j - 1]) {
                current[j] = minOf(current[j], beforeLast[j - 2] + 1)
            }
        }
    }
    return current.min() <= max
}
