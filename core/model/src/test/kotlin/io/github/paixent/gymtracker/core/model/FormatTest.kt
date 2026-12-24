package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun `weights use a comma and no trailing zeros`() {
        assertEquals("77,5", formatWeight(77.5))
        assertEquals("80", formatWeight(80.0))
        assertEquals("61,25", formatWeight(61.25))
        assertEquals("80,05", formatWeight(80.05))
        assertEquals("0", formatWeight(0.0))
        assertEquals("1.250,5", formatWeight(1250.5))
    }

    @Test
    fun `weights are rounded to two decimals`() {
        assertEquals("106,67", formatWeight(80 * (1 + 10 / 30.0)))
        assertEquals("80", formatWeight(79.999))
        assertEquals("0,3", formatWeight(0.1 + 0.2))
    }

    @Test
    fun `support is shown as negative weight, but never as minus zero`() {
        assertEquals("-20", formatWeight(-20.0))
        assertEquals("-2,5", formatWeight(-2.5))
        assertEquals("-0,5", formatWeight(-0.5))
        assertEquals("0", formatWeight(-0.001))
    }

    @Test
    fun `numbers get a point every three digits`() {
        assertEquals("0", formatNumber(0))
        assertEquals("999", formatNumber(999))
        assertEquals("1.000", formatNumber(1000))
        assertEquals("17.040", formatNumber(17040))
        assertEquals("1.234.567", formatNumber(1234567))
        assertEquals("-100", formatNumber(-100))
        assertEquals("-2.500", formatNumber(-2500))
    }

    @Test
    fun `volume is shown in whole kilos`() {
        assertEquals("9.640 kg", formatVolume(9640.0))
        assertEquals("9.641 kg", formatVolume(9640.5))
        assertEquals("0 kg", formatVolume(0.0))
    }

    @Test
    fun `texts do not depend on the language of the phone`() {
        val before = Locale.getDefault()
        try {
            for (locale in listOf(Locale.US, Locale.forLanguageTag("ar-EG"))) {
                Locale.setDefault(locale)
                assertEquals("1.250,5", formatWeight(1250.5))
                assertEquals("1:04", formatTimer(Duration.ofSeconds(64)))
                assertEquals("24. März", formatDay(date("2026-03-24")))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `durations are written in minutes and hours`() {
        fun text(minutes: Long) = formatDuration(Duration.ofMinutes(minutes))
        assertEquals("58 Minuten", text(58))
        assertEquals("1 Minute", text(1))
        assertEquals("59 Minuten", formatDuration(Duration.ofSeconds(59 * 60 + 59)))
        assertEquals("1 Std.", text(60))
        assertEquals("1 Std. 12 Min.", text(72))
        assertEquals("2 Std. 1 Min.", text(121))
        assertEquals("unter 1 Minute", formatDuration(Duration.ofSeconds(59)))
        assertEquals("unter 1 Minute", formatDuration(Duration.ofSeconds(-5)))
    }

    @Test
    fun `the rest timer shows minutes and seconds`() {
        assertEquals("1:24", formatTimer(Duration.ofSeconds(84)))
        assertEquals("0:05", formatTimer(Duration.ofSeconds(5)))
        assertEquals("12:00", formatTimer(Duration.ofMinutes(12)))
        assertEquals("1:02:03", formatTimer(Duration.ofSeconds(3723)))
    }

    @Test
    fun `the rest timer reaches zero only at the end`() {
        assertEquals("0:01", formatTimer(Duration.ofMillis(1)))
        assertEquals("1:30", formatTimer(Duration.ofMillis(89_001)))
        assertEquals("0:00", formatTimer(Duration.ZERO))
        assertEquals("0:00", formatTimer(Duration.ofSeconds(-10)))
    }

    @Test
    fun `dates of the last week have names`() {
        val today = date("2026-12-24")
        assertEquals("Heute", formatRelativeDate(today, today))
        assertEquals("Gestern", formatRelativeDate(date("2026-12-23"), today))
        assertEquals("Dienstag", formatRelativeDate(date("2026-12-22"), today))
        assertEquals("Freitag", formatRelativeDate(date("2026-12-18"), today))
        assertEquals("17. Dezember", formatRelativeDate(date("2026-12-17"), today))
        assertEquals("24. Oktober", formatRelativeDate(date("2026-10-24"), today))
    }

    @Test
    fun `dates in the future and in other years are written out`() {
        val today = date("2027-01-02")
        assertEquals("3. Januar", formatRelativeDate(date("2027-01-03"), today))
        assertEquals("Gestern", formatRelativeDate(date("2027-01-01"), today))
        assertEquals("Donnerstag", formatRelativeDate(date("2026-12-31"), today))
        assertEquals("24. Dezember 2026", formatRelativeDate(date("2026-12-24"), today))
    }

    @Test
    fun `months are written with their year`() {
        assertEquals("Dezember 2026", formatMonth(YearMonth.of(2026, 12)))
        assertEquals("März 2027", formatMonth(YearMonth.of(2027, 3)))
    }
}
