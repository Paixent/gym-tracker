package io.github.paixent.gymtracker.core.model

import kotlinx.serialization.Serializable

enum class Equipment { LANGHANTEL, KURZHANTEL, SZ_STANGE, KABEL, MASCHINE, KETTLEBELL, KOERPERGEWICHT, BAND, SMITH, CARDIO, SONSTIGES }

/** Was bei einer Übung pro Satz eingetragen wird. */
enum class Tracking { GEWICHT_WDH, KOERPERGEWICHT_WDH, ZEIT, STRECKE }

/** Gruppen, wie sie in Suche und Statistik erscheinen. */
enum class MuscleGroup { BRUST, RUECKEN, SCHULTERN, ARME, BEINE, RUMPF }

enum class Muscle(val group: MuscleGroup) {
    BRUST(MuscleGroup.BRUST),
    RUECKEN_LAT(MuscleGroup.RUECKEN),
    RUECKEN_OBERER(MuscleGroup.RUECKEN),
    RUECKEN_UNTERER(MuscleGroup.RUECKEN),
    TRAPEZ(MuscleGroup.RUECKEN),
    SCHULTER_VORNE(MuscleGroup.SCHULTERN),
    SCHULTER_SEITE(MuscleGroup.SCHULTERN),
    SCHULTER_HINTEN(MuscleGroup.SCHULTERN),
    BIZEPS(MuscleGroup.ARME),
    TRIZEPS(MuscleGroup.ARME),
    UNTERARME(MuscleGroup.ARME),
    BAUCH(MuscleGroup.RUMPF),
    SEITLICHE_BAUCHMUSKELN(MuscleGroup.RUMPF),
    GESAESS(MuscleGroup.BEINE),
    BEINE_VORNE(MuscleGroup.BEINE),
    BEINE_HINTEN(MuscleGroup.BEINE),
    ADDUKTOREN(MuscleGroup.BEINE),
    ABDUKTOREN(MuscleGroup.BEINE),
    WADEN(MuscleGroup.BEINE),
}

@Serializable
data class ExerciseImages(val start: String, val end: String? = null)

/**
 * Eine Übung aus der mitgelieferten Liste oder eine selbst angelegte.
 *
 * Mitgelieferte Übungen haben eine feste [id] aus dem englischen Namen, eigene beginnen mit "eigene-".
 */
@Serializable
data class Exercise(
    val id: String,
    val nameDe: String,
    val nameEn: String = "",
    val aliases: List<String> = emptyList(),
    val equipment: Equipment,
    val tracking: Tracking,
    val primary: List<Muscle>,
    val secondary: List<Muscle> = emptyList(),
    val unilateral: Boolean = false,
    val stepsDe: List<String> = emptyList(),
    val images: ExerciseImages? = null,
    val source: String = "OWN",
    /** 1 = in fast jedem Gym, 3 = selten. Steuert nur die Reihenfolge der Treffer. */
    val popularity: Int = 3,
    /** Eigenes Foto, Pfad im privaten Speicher der App. */
    val photoPath: String? = null,
) {
    val isCustom: Boolean get() = id.startsWith(CUSTOM_PREFIX)

    companion object {
        const val CUSTOM_PREFIX = "eigene-"
    }
}
