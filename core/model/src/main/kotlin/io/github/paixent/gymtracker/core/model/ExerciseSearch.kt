package io.github.paixent.gymtracker.core.model

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

private const val EXACT = 0
private const val PREFIX = 1
private const val WORD_PREFIX = 2
private const val INNER_WORD = 3
private const val TYPO = 4
private const val NO_MATCH = 5

/** Darunter stecken Buchstabenfolgen zu oft zufällig in anderen Wörtern. */
private const val MIN_INNER_LENGTH = 3

/** Wörter, die nichts über die Übung sagen. */
private val FILLER_WORDS = setOf("mit", "am", "an", "auf", "im", "in", "der", "die", "das", "den", "dem", "und", "zum", "zur", "with", "the", "on")

/**
 * Übungssuche. Der Index entsteht einmal beim Anlegen, danach ist jede Suche nur Lesen und darf aus mehreren
 * Threads kommen.
 *
 * Gesucht wird in deutschem und englischem Namen, Alternativnamen, Hauptmuskeln und Gerät. Groß- und Kleinschreibung,
 * Umlaute (ä = ae = a), Leerzeichen und Bindestriche sind egal.
 */
class ExerciseSearch(exercises: List<Exercise>) {
    private val items: Array<Item>

    init {
        val collator = Collator.getInstance(Locale.GERMAN)
        items = exercises
            .sortedWith(compareBy<Exercise> { it.popularity }.thenBy(collator) { it.nameDe }.thenBy { it.id })
            .map(::Item)
            .toTypedArray()
    }

    /**
     * Treffer nach Güte: genauer Name, Anfang des Namens, Anfang eines Wortes, Teil eines Wortes, Tippfehler. Bei
     * gleicher Güte entscheiden Häufigkeit und Name. Bei mehreren Wörtern muss jedes passen. Ohne Eingabe kommen alle.
     *
     * [group] meint die Hauptmuskeln. Mit [usage] stehen bei gleicher Güte die Übungen vorn, die man am häufigsten macht.
     */
    fun search(query: String, group: MuscleGroup? = null, equipment: Equipment? = null, usage: Map<String, Int> = emptyMap()): List<Exercise> {
        val whole = SearchText(query)
        val words = whole.words().let { all -> all.filter { it !in FILLER_WORDS }.ifEmpty { all } }
        val matcher = Matcher()
        val byQuality = Array(NO_MATCH) { ArrayList<Exercise>() }
        for (item in items) {
            if (equipment != null && item.exercise.equipment != equipment) continue
            if (group != null && !item.hasGroup(group)) continue
            val quality = if (words.isEmpty()) EXACT else matcher.quality(item, whole.text, words)
            if (quality < NO_MATCH) byQuality[quality] += item.exercise
        }
        return byQuality.flatMap { hits -> if (usage.isEmpty()) hits else hits.sortedByDescending { usage[it.id] ?: 0 } }
    }

    private class Item(val exercise: Exercise) {
        val names: Array<SearchText> = (listOf(exercise.nameDe, exercise.nameEn) + exercise.aliases).toSearchTexts()
        val keywords: Array<SearchText> =
            (exercise.primary.flatMap { it.searchWords + it.group.searchWords } + exercise.equipment.searchWords).toSearchTexts()

        fun hasGroup(group: MuscleGroup): Boolean = exercise.primary.any { it.group == group }

        private fun List<String>.toSearchTexts() = distinct().map(::SearchText).filter { it.text.isNotEmpty() }.toTypedArray()
    }

    /** Ein Text ohne Trennzeichen und Umlaute. [starts] sind die Stellen, an denen ein Wort beginnt. */
    private class SearchText(original: String) {
        val text: String
        val starts: IntArray

        init {
            val folded = StringBuilder(original.length)
            val wordStarts = ArrayList<Int>()
            var previous = ' '
            for (char in Normalizer.normalize(original, Normalizer.Form.NFD)) {
                val c = char.lowercaseChar()
                if (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) {
                    previous = c
                    continue
                }
                if (c.isLetterOrDigit()) {
                    if (!previous.isPartOfWord()) wordStarts += folded.length
                    // ae, oe und ue sind geschriebene Umlaute und werden wie ä, ö und ü zu a, o und u.
                    if (c != 'e' || previous != 'a' && previous != 'o' && previous != 'u') {
                        if (c == 'ß') folded.append("ss") else folded.append(c)
                    }
                }
                previous = c
            }
            text = folded.toString()
            starts = wordStarts.toIntArray()
        }

        private fun Char.isPartOfWord() = isLetterOrDigit() || Character.getType(this) == Character.NON_SPACING_MARK.toInt()

        fun words(): List<String> = starts.indices.map { text.substring(starts[it], if (it + 1 < starts.size) starts[it + 1] else text.length) }
    }

    /** Hält die Arbeitsspeicher für eine Suche, damit beim Vergleichen nichts angelegt wird. */
    private class Matcher {
        private var beforePrevious = IntArray(0)
        private var previous = IntArray(0)
        private var current = IntArray(0)

        fun quality(item: Item, whole: String, words: List<String>): Int {
            val asWhole = wholeQuality(item, whole)
            if (asWhole <= WORD_PREFIX || words.size == 1 && words[0].length == whole.length) return asWhole
            var worst = WORD_PREFIX
            for (i in words.indices) {
                worst = maxOf(worst, wordQuality(item, words[i]))
                if (worst >= asWhole) return asWhole
            }
            return worst
        }

        private fun wholeQuality(item: Item, query: String): Int {
            var best = NO_MATCH
            for (name in item.names) {
                if (name.text.startsWith(query)) {
                    if (name.text.length == query.length) return EXACT
                    best = PREFIX
                }
            }
            return if (best == PREFIX) PREFIX else wordQuality(item, query)
        }

        private fun wordQuality(item: Item, word: String): Int {
            val strict = minOf(strictQuality(item.names, word), strictQuality(item.keywords, word))
            if (strict < NO_MATCH) return strict
            val typos = if (word.length >= 8) 2 else if (word.length >= 4) 1 else return NO_MATCH
            return if (hasTypo(item.names, word, typos) || hasTypo(item.keywords, word, typos)) TYPO else NO_MATCH
        }

        private fun strictQuality(texts: Array<SearchText>, word: String): Int {
            var best = NO_MATCH
            for (text in texts) {
                for (start in text.starts) if (text.text.startsWith(word, start)) return WORD_PREFIX
                if (best == NO_MATCH && word.length >= MIN_INNER_LENGTH && isInside(text.text, word)) best = INNER_WORD
            }
            return best
        }

        /** Deutsche Namen sind oft zusammengesetzt: „heben“ soll Kreuzheben finden. */
        private fun isInside(text: String, word: String): Boolean {
            val at = text.indexOf(word)
            if (at < 0) return false
            // „Rücken“ steckt buchstäblich in jedem „Bankdrücken“, ist dort aber nicht gemeint.
            return !(at > 0 && text[at - 1] == 'd' && word.startsWith("ruck"))
        }

        private fun hasTypo(texts: Array<SearchText>, word: String, limit: Int): Boolean {
            for (text in texts) for (start in text.starts) if (isNear(word, text.text, start, limit)) return true
            return false
        }

        /**
         * Ob [word] mit höchstens [limit] Tippfehlern ein Anfang von [text] ab [start] ist. Ein Tippfehler ist ein
         * falscher, fehlender oder überzähliger Buchstabe oder zwei vertauschte Nachbarn.
         *
         * Gerechnet wird nur ein schmaler Streifen um die Diagonale, denn weiter außen sind es sicher mehr Fehler.
         */
        private fun isNear(word: String, text: String, start: Int, limit: Int): Boolean {
            val length = minOf(text.length - start, word.length + limit)
            if (length < word.length - limit) return false
            if (current.size < length + 1) {
                beforePrevious = IntArray(length + 1)
                previous = IntArray(length + 1)
                current = IntArray(length + 1)
            }
            for (j in 0..minOf(limit + 1, length)) previous[j] = j
            for (i in 1..word.length) {
                val from = maxOf(1, i - limit)
                val to = minOf(length, i + limit)
                // Ränder des Streifens: außerhalb gilt „zu viele Fehler“.
                current[from - 1] = if (from == 1) i else limit + 1
                var lowest = current[from - 1]
                for (j in from..to) {
                    val same = word[i - 1] == text[start + j - 1]
                    var errors = previous[j - 1] + if (same) 0 else 1
                    errors = minOf(errors, current[j - 1] + 1)
                    if (j < i + limit) errors = minOf(errors, previous[j] + 1)
                    if (i > 1 && j > 1 && word[i - 1] == text[start + j - 2] && word[i - 2] == text[start + j - 1]) {
                        errors = minOf(errors, beforePrevious[j - 2] + 1)
                    }
                    current[j] = errors
                    if (errors < lowest) lowest = errors
                }
                if (lowest > limit) return false
                val oldest = beforePrevious
                beforePrevious = previous
                previous = current
                current = oldest
            }
            for (j in maxOf(0, word.length - limit)..length) if (previous[j] <= limit) return true
            return false
        }
    }
}

private val MuscleGroup.searchWords: List<String>
    get() = when (this) {
        MuscleGroup.BRUST -> listOf("Brust", "chest")
        MuscleGroup.RUECKEN -> listOf("Rücken", "back")
        MuscleGroup.SCHULTERN -> listOf("Schultern", "shoulders")
        MuscleGroup.ARME -> listOf("Arme", "arms")
        MuscleGroup.BEINE -> listOf("Beine", "legs")
        MuscleGroup.RUMPF -> listOf("Rumpf", "core")
    }

private val Muscle.searchWords: List<String>
    get() = when (this) {
        Muscle.BRUST -> listOf("Brustmuskel", "pecs")
        Muscle.RUECKEN_LAT -> listOf("Latissimus", "breiter Rücken", "lats")
        Muscle.RUECKEN_OBERER -> listOf("oberer Rücken", "upper back")
        Muscle.RUECKEN_UNTERER -> listOf("unterer Rücken", "lower back")
        Muscle.TRAPEZ -> listOf("Trapez", "Nacken", "traps")
        Muscle.SCHULTER_VORNE -> listOf("vordere Schulter", "front delts")
        Muscle.SCHULTER_SEITE -> listOf("seitliche Schulter", "side delts")
        Muscle.SCHULTER_HINTEN -> listOf("hintere Schulter", "rear delts")
        Muscle.BIZEPS -> listOf("Bizeps", "biceps")
        Muscle.TRIZEPS -> listOf("Trizeps", "triceps")
        Muscle.UNTERARME -> listOf("Unterarme", "forearms")
        Muscle.BAUCH -> listOf("Bauchmuskeln", "abs")
        Muscle.SEITLICHE_BAUCHMUSKELN -> listOf("seitliche Bauchmuskeln", "obliques")
        Muscle.GESAESS -> listOf("Gesäß", "Po", "glutes")
        Muscle.BEINE_VORNE -> listOf("Oberschenkel vorne", "Quadrizeps", "quads")
        Muscle.BEINE_HINTEN -> listOf("Oberschenkel hinten", "Beinbeuger", "hamstrings")
        Muscle.ADDUKTOREN -> listOf("Adduktoren", "Innenschenkel", "adductors")
        Muscle.ABDUKTOREN -> listOf("Abduktoren", "abductors")
        Muscle.WADEN -> listOf("Waden", "calves")
    }

private val Equipment.searchWords: List<String>
    get() = when (this) {
        Equipment.LANGHANTEL -> listOf("Langhantel", "barbell")
        Equipment.KURZHANTEL -> listOf("Kurzhantel", "dumbbell")
        Equipment.SZ_STANGE -> listOf("SZ-Stange", "Curlstange", "ez bar")
        Equipment.KABEL -> listOf("Kabelzug", "cable")
        Equipment.MASCHINE -> listOf("Maschine", "Gerät", "machine")
        Equipment.KETTLEBELL -> listOf("Kettlebell", "Kugelhantel")
        Equipment.KOERPERGEWICHT -> listOf("Körpergewicht", "Eigengewicht", "bodyweight")
        Equipment.BAND -> listOf("Widerstandsband", "Theraband", "resistance band")
        Equipment.SMITH -> listOf("Multipresse", "smith machine")
        Equipment.CARDIO -> listOf("Cardio", "Ausdauer")
        Equipment.SONSTIGES -> listOf("Sonstiges")
    }
