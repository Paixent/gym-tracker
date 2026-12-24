package io.github.paixent.gymtracker.core.gymengine.geometry

/** Zufallszahlen von 0 bis 1, die bei gleichem Startwert immer gleich ausfallen. Derselbe Generator wie in der Simulation. */
internal class SeededRandom(seed: Int) {
    private var state = seed.toLong()

    fun next(): Double {
        state = state * 16807 % 2147483647
        return state / 2147483647.0
    }

    /** Ganze Zahl von 0 bis unter [n]. */
    fun nextInt(n: Int): Int = (next() * n).toInt()
}
