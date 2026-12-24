package io.github.paixent.gymtracker.core.model

val Equipment.nameDe: String
    get() = when (this) {
        Equipment.LANGHANTEL -> "Langhantel"
        Equipment.KURZHANTEL -> "Kurzhanteln"
        Equipment.SZ_STANGE -> "SZ-Stange"
        Equipment.KABEL -> "Kabelzug"
        Equipment.MASCHINE -> "Maschine"
        Equipment.KETTLEBELL -> "Kettlebell"
        Equipment.KOERPERGEWICHT -> "Körpergewicht"
        Equipment.BAND -> "Band"
        Equipment.SMITH -> "Multipresse"
        Equipment.CARDIO -> "Ausdauer"
        Equipment.SONSTIGES -> "Sonstiges"
    }

val MuscleGroup.nameDe: String
    get() = when (this) {
        MuscleGroup.BRUST -> "Brust"
        MuscleGroup.RUECKEN -> "Rücken"
        MuscleGroup.SCHULTERN -> "Schultern"
        MuscleGroup.ARME -> "Arme"
        MuscleGroup.BEINE -> "Beine"
        MuscleGroup.RUMPF -> "Rumpf"
    }

val Muscle.nameDe: String
    get() = when (this) {
        Muscle.BRUST -> "Brust"
        Muscle.RUECKEN_LAT -> "Latissimus"
        Muscle.RUECKEN_OBERER -> "Oberer Rücken"
        Muscle.RUECKEN_UNTERER -> "Unterer Rücken"
        Muscle.TRAPEZ -> "Trapez"
        Muscle.SCHULTER_VORNE -> "Vordere Schulter"
        Muscle.SCHULTER_SEITE -> "Seitliche Schulter"
        Muscle.SCHULTER_HINTEN -> "Hintere Schulter"
        Muscle.BIZEPS -> "Bizeps"
        Muscle.TRIZEPS -> "Trizeps"
        Muscle.UNTERARME -> "Unterarme"
        Muscle.BAUCH -> "Bauch"
        Muscle.SEITLICHE_BAUCHMUSKELN -> "Seitlicher Bauch"
        Muscle.GESAESS -> "Gesäß"
        Muscle.BEINE_VORNE -> "Vorderer Oberschenkel"
        Muscle.BEINE_HINTEN -> "Hinterer Oberschenkel"
        Muscle.ADDUKTOREN -> "Adduktoren"
        Muscle.ABDUKTOREN -> "Abduktoren"
        Muscle.WADEN -> "Waden"
    }

/** „Brust und Arme, Langhantel“ */
val Exercise.subtitleDe: String
    get() = (primary.map { it.group.nameDe }.distinct().joinToString(" und ") + ", " + equipment.nameDe).removePrefix(", ")
