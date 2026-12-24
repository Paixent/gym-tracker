package io.github.paixent.gymtracker.core.gymengine.compare

import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import org.junit.Assert.fail

/**
 * Vergleichswerte aus der Simulation, erzeugt von src/test/js/reference.mjs. Zeigt die Umgebungsvariable GYM_REFERENZ auf einen Ordner,
 * kommen sie von dort, sonst aus dem kleinen Satz im Repo.
 */
internal class Reference private constructor(val cases: Map<String, List<String>>) {
    /** Größte Abweichung aller Vergleiche bisher. */
    var worst = 0.0
        private set
    var compared = 0
        private set

    private val problems = ArrayList<String>()
    private val checked = HashSet<String>()

    /** Vergleicht ein aufgezeichnetes Bild mit dem Fall [title]. */
    fun check(title: String, recorder: Recorder) {
        val expected = cases[title]
        if (expected == null) {
            problems += "$title: steht nicht in der Vergleichsdatei"
            return
        }
        compared++
        checked += title
        if (expected.size == 1 && expected[0].startsWith("d ")) checkDigest(title, expected[0], recorder.digest()) else checkOps(title, expected, recorder.ops)
    }

    /** Vergleicht Zahlen und Wörter mit dem einzeiligen Fall [title]. */
    fun checkValues(title: String, actual: List<Any>, tolerance: Double = 0.002) {
        val expected = cases[title]?.singleOrNull()?.split(' ')
        compared++
        checked += title
        val isSame = expected != null && expected.size == actual.size && expected.zip(actual).all { (e, a) ->
            if (a is Double) e.toDoubleOrNull()?.let { abs(it - a) <= tolerance } == true else e == a.toString()
        }
        if (!isSame) problems += "$title: $actual statt $expected"
    }

    private fun checkDigest(title: String, line: String, actual: DoubleArray) {
        val expected = line.split(' ').drop(1).map { it.toDouble() }
        var largest = 0.0
        for (i in expected.indices) {
            val n = maxOf(1.0, expected[0])
            // die Vergleichswerte haben drei Stellen nach dem Komma
            val d = (abs(expected[i] - actual[i]) - 0.0006).coerceAtLeast(0.0) / n
            if (d > DIGEST_TOLERANCE[i]) {
                problems += "$title: ${DIGEST_NAMES[i]} ist ${actual[i]} statt ${expected[i]}"
                return
            }
            largest = maxOf(largest, d)
        }
        worst = maxOf(worst, largest)
    }

    private fun checkOps(title: String, lines: List<String>, ops: List<Recorder.Op>) {
        for (i in 0 until minOf(lines.size, ops.size)) {
            val message = difference(lines[i], ops[i])
            if (message != null) {
                problems += "$title: Fläche $i von ${lines.size}: $message, erwartet ${lines[i]}, gemalt ${describe(ops[i])}"
                return
            }
        }
        if (lines.size != ops.size) problems += "$title: ${ops.size} Flächen statt ${lines.size}"
    }

    private fun difference(line: String, op: Recorder.Op): String? {
        val words = line.split(' ')
        if (words[0][0] != op.kind) return "andere Art"
        var at = 1
        if (op.kind == 'f' || op.kind == 's') {
            if (words[at++].toInt(16) != op.color) return "andere Farbe"
        }
        val values = words.drop(at).flatMap(::numbers)
        if (values.size > op.numbers.size) return "${op.numbers.size} Werte statt ${values.size}"
        // Kreise haben in jeder Fassung andere Ecken, die Vergleichsdatei nennt dort 0 Punkte
        val pointsAt = if (op.kind == 'f') 2 else if (op.kind == 's') 3 else if (op.kind == 'c') 1 else -1
        val isCircle = pointsAt >= 0 && values[pointsAt] == 0.0
        for (i in values.indices) {
            if (isCircle && i == pointsAt) continue
            val isArea = op.kind == 'f' && i == 5 || op.kind == 'c' && i == 4
            val d = abs(values[i] - op.numbers[i])
            val limit = when {
                isArea && isCircle -> 0.02 * values[i] + 1
                isArea -> 0.1 + 1e-4 * values[i]
                isCircle -> 0.3
                else -> 0.02
            }
            if (d > limit) return "Wert $i weicht um $d ab"
            if (!isArea && !isCircle) worst = maxOf(worst, d)
        }
        return null
    }

    /** Eine Zahl oder eine Farbstufe wie 0.4/rgba(220,222,140,.17). */
    private fun numbers(word: String): List<Double> =
        if ('/' in word) word.replace("/rgba(", ",").removeSuffix(")").split(',').map { it.toDouble() } else listOf(word.toDouble())

    private fun describe(op: Recorder.Op) = "${op.kind} ${op.color.toString(16).padStart(6, '0')} ${op.numbers.joinToString(" ") { "%.3f".format(it) }}"

    /** [ties] Bilder dürfen abweichen, weil dort zwei Teile genau gleich weit vorne liegen und die letzte Stelle über die Reihenfolge entscheidet. */
    fun finish(name: String, ties: Int = 0) {
        (cases.keys - checked).forEach { problems += "$it: nicht verglichen" }
        println("$name: $compared Vergleiche, ${problems.size} anders, größte Abweichung der übrigen ${"%.4f".format(worst)}")
        if (problems.size > ties) fail("${problems.size} von $compared Bildern anders:\n" + problems.take(12).joinToString("\n"))
    }

    companion object {
        // je Fläche gemittelt: Anzahl, Punkte, x, y, Fläche, Farbe, Deckkraft, Reihenfolge der Lagen, Reihenfolge der Farben
        private val DIGEST_TOLERANCE = doubleArrayOf(0.0, 0.0, 1e-3, 1e-3, 1e-2, 0.0, 1e-4, 2e-3, 1e-4)
        private val DIGEST_NAMES =
            listOf("Anzahl", "Punkte", "Mitte x", "Mitte y", "Fläche", "Farbe", "Deckkraft", "Reihenfolge der Lage", "Reihenfolge der Farben")

        fun load(name: String): Reference {
            val folder = System.getenv("GYM_REFERENZ")?.let { File(it, "$name.txt.gz") }?.takeIf { it.exists() }
            val stream = folder?.inputStream() ?: checkNotNull(Reference::class.java.getResourceAsStream("/reference/$name.txt.gz"))
            val cases = LinkedHashMap<String, MutableList<String>>()
            GZIPInputStream(stream).bufferedReader().useLines { lines ->
                var current = ArrayList<String>()
                for (line in lines) {
                    if (line.startsWith("# ")) current = ArrayList<String>().also { cases[line.drop(2)] = it } else current += line
                }
            }
            return Reference(cases)
        }
    }
}
