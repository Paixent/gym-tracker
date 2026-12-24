package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Deutsche Texte, unabhängig von der Sprache des Handys. Ohne NumberFormat, weil Listen und Zähler sie bei jedem Bild
// neu brauchen können.

private val MONTHS = listOf(
    "Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember",
)
private val WEEKDAYS = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

/** Gewicht ohne Einheit mit höchstens zwei Nachkommastellen: „77,5“, „80“. */
fun formatWeight(kg: Double): String {
    val hundredths = Math.round(kg * 100)
    val text = StringBuilder()
    if (hundredths < 0) text.append('-')
    text.append(formatNumber(abs(hundredths) / 100))
    val decimals = (abs(hundredths) % 100).toInt()
    if (decimals != 0) {
        text.append(',').append(decimals / 10)
        if (decimals % 10 != 0) text.append(decimals % 10)
    }
    return text.toString()
}

/** „17.040“ */
fun formatNumber(number: Long): String {
    val digits = abs(number).toString()
    val text = StringBuilder(digits.length + digits.length / 3 + 1)
    if (number < 0) text.append('-')
    digits.forEachIndexed { i, digit ->
        if (i > 0 && (digits.length - i) % 3 == 0) text.append('.')
        text.append(digit)
    }
    return text.toString()
}

fun formatNumber(number: Int): String = formatNumber(number.toLong())

/** Trainingsmenge in ganzen Kilo: „9.640 kg“. */
fun formatVolume(kg: Double): String = formatNumber(Math.round(kg)) + " kg"

/** „58 Minuten“, „1 Std. 12 Min.“, angefangene Minuten zählen nicht. */
fun formatDuration(duration: Duration): String {
    val minutes = duration.toMinutes()
    return when {
        minutes < 1 -> "unter 1 Minute"
        minutes == 1L -> "1 Minute"
        minutes < 60 -> "$minutes Minuten"
        minutes % 60 == 0L -> "${minutes / 60} Std."
        else -> "${minutes / 60} Std. ${minutes % 60} Min."
    }
}

/** Pausenuhr: „1:24“, ab einer Stunde „1:02:03“. Aufgerundet, damit 0:00 erst am Ende erscheint. */
fun formatTimer(remaining: Duration): String {
    val seconds = (remaining.toMillis().coerceAtLeast(0) + 999) / 1000
    val minutes = seconds / 60 % 60
    val hours = seconds / 3600
    return if (hours > 0) "$hours:${twoDigits(minutes)}:${twoDigits(seconds % 60)}" else "$minutes:${twoDigits(seconds % 60)}"
}

private fun twoDigits(number: Long): String = if (number < 10) "0$number" else number.toString()

/** „24. Oktober“ */
fun formatDay(date: LocalDate): String = "${date.dayOfMonth}. ${MONTHS[date.monthValue - 1]}"

/** „Dezember 2026“ */
fun formatMonth(month: YearMonth): String = "${MONTHS[month.monthValue - 1]} ${month.year}"

/** „Heute“, „Gestern“, der Wochentag in den letzten sechs Tagen, sonst „24. Oktober“, in anderen Jahren mit Jahreszahl. */
fun formatRelativeDate(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(date, today)) {
    0L -> "Heute"
    1L -> "Gestern"
    in 2L..6L -> WEEKDAYS[date.dayOfWeek.value - 1]
    else -> if (date.year == today.year) formatDay(date) else "${formatDay(date)} ${date.year}"
}

/** „Mo“ bis „So“ */
val WEEKDAYS_SHORT: List<String> = WEEKDAYS.map { it.take(2) }

/** „Mittwoch“ */
val LocalDate.weekdayName: String get() = WEEKDAYS[dayOfWeek.value - 1]

/** Name eines Wochentags, 0 ist Montag. */
fun weekdayName(index: Int): String = WEEKDAYS[index]

/** „Mittwoch, 24. Dezember“ */
fun formatDayWithWeekday(date: LocalDate): String = "${date.weekdayName}, ${formatDay(date)}"

/** „Dezember“ */
val YearMonth.nameDe: String get() = MONTHS[monthValue - 1]

/** „Dez“ */
val YearMonth.shortNameDe: String get() = nameDe.take(3)

/** „1 Satz“, „18 Sätze“ */
fun plural(count: Int, one: String, many: String): String = "${formatNumber(count)} ${if (count == 1) one else many}"

/** Eine Nachkommastelle, wenn nötig: „12,5“ */
fun formatDecimal(value: Double): String = formatWeight(Math.round(value * 10) / 10.0)

/** „8:00“ */
fun formatTime(time: LocalTime): String = "${time.hour}:${twoDigits(time.minute.toLong())}"

/** Ein Satz in Kurzform: „60 × 10“, „+10 × 8“, „12 Wdh“, „45 s“ oder „2,5 km“ */
fun WorkoutSet.text(tracking: Tracking?): String {
    val weight = weightKg ?: 0.0
    val count = reps ?: 0
    return when (tracking) {
        Tracking.ZEIT -> "${seconds ?: 0} s"
        Tracking.STRECKE -> "${formatDecimal((meters ?: 0) / 1000.0)} km"
        Tracking.KOERPERGEWICHT_WDH -> if (weight == 0.0) "$count Wdh" else "${if (weight > 0) "+" else ""}${formatWeight(weight)} × $count"
        Tracking.GEWICHT_WDH, null -> "${formatWeight(weight)} × $count"
    }
}

/** Wie [text], aber mit Einheit am Gewicht: „60 kg × 10“ */
fun WorkoutSet.textWithUnit(tracking: Tracking?): String =
    if (tracking == Tracking.GEWICHT_WDH) "${formatWeight(weightKg ?: 0.0)} kg × ${reps ?: 0}" else text(tracking)
