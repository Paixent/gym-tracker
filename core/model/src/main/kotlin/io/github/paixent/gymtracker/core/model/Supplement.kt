package io.github.paixent.gymtracker.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

sealed interface SupplementDays {
    data object Taeglich : SupplementDays
    data class Wochentage(val days: Set<DayOfWeek>) : SupplementDays

    /** Fällig an Tagen, an denen ein Training begonnen wurde. */
    data object Trainingstage : SupplementDays
}

data class Supplement(
    val id: Long = 0,
    val name: String,
    /** Freitext wie "5 g" oder "2 Kapseln"; die App empfiehlt keine Mengen. */
    val amount: String,
    val times: List<LocalTime>,
    val days: SupplementDays = SupplementDays.Taeglich,
    val startDate: LocalDate,
    /** Ab diesem Tag nicht mehr fällig. Der Verlauf davor bleibt erhalten. */
    val endDate: LocalDate? = null,
    val reminder: Boolean = true,
)

/** Eine fällige Einnahme: ein Supplement an einem Tag zu einer Uhrzeit. */
data class IntakeKey(val supplementId: Long, val date: LocalDate, val time: LocalTime)

/** Häkchen des Nutzers. Ohne Eintrag gilt eine Einnahme nach Mitternacht als vergessen. */
data class IntakeLog(val key: IntakeKey, val taken: Boolean, val loggedAt: Instant)

enum class IntakeStatus { OFFEN, GENOMMEN, VERGESSEN, KOMMT_NOCH }
