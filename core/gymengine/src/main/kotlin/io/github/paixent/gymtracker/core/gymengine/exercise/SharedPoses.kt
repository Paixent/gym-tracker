package io.github.paixent.gymtracker.core.gymengine.exercise

// Haltungen, die sich mehrere Übungen teilen.

internal val STANDING: PosePair.() -> Unit = { hips(0.0, 0.965); foot(0.0, 0.17, 0.0) }

internal val BENT_OVER: PosePair.() -> Unit = {
    hips(-0.2, 0.88); lean = 62.0; head = 38.0; bend = -5.0; foot(0.0, 0.14, 0.0); knee(1.0, 0.05, 0.0)
}

internal val FRONT_RACKED: PosePair.() -> Unit = {
    STANDING(); foot(0.0, 0.21, 0.0); toes = 18.0; knee(1.0, 0.4, 0.0); hand(0.21, 0.3, -0.02); elbow(1.0, 0.25, -0.1)
    grip(0.0, 1.0, 0.0)
}

internal val SEATED: PosePair.() -> Unit = { hips(0.2, 0.775); lean = 1.0; foot(0.6, 0.2, 0.0); toes = 10.0; knee(1.0, 0.3, 1.0) }

internal val SITTING_DOWN: PosePair.() -> Unit = {
    hips(0.03, 0.8); lean = 36.0; head = 14.0; bend = 10.0; foot(0.3, 0.2, 0.0); knee(1.0, 0.15, 1.0); hand(0.42, 0.26, 0.8)
    elbow(-0.5, 0.6, -0.2)
}

internal val ON_THE_BENCH_EDGE: PosePair.() -> Unit = {
    hips(0.2, 0.775); lean = 8.0; head = 4.0; foot(0.52, 0.3, 0.0); knee(1.0, 0.5, 1.0); hand(0.42, 0.3, 0.98); elbow(-0.4, 0.8, -0.4)
    grip(0.0, 1.0, 0.0)
}

internal val DUCKING_UNDER: PosePair.() -> Unit = {
    hips(0.3, 0.66); lean = 58.0; head = 30.0; bend = 14.0; foot(0.28, 0.17, 0.0); knee(1.0, 0.3, 0.0); hand(0.62, 0.22, 0.74)
    elbow(-0.4, 0.6, -0.4)
}
