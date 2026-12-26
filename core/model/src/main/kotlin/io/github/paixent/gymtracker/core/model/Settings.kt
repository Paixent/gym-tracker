package io.github.paixent.gymtracker.core.model

import kotlinx.serialization.Serializable

enum class AppBackground { DUNKEL, SCHWARZ, HELL }

/** Klassisch: feine Linien, die Farbe überall leicht dabei. Schlicht: ruhige, neutrale Flächen ohne Rahmen, die Farbe nur als Akzent. */
enum class AppStyle { KLASSISCH, SCHLICHT }

/**
 * Aussehen der App: ein Stil, eine frei wählbare Farbe und ein Hintergrund. Alle übrigen Farben werden daraus berechnet.
 *
 * [color] ist 0xRRGGBB, voreingestellt ist Moosgrün.
 */
@Serializable
data class AppDesign(
    val color: Int = 0x364F29,
    val background: AppBackground = AppBackground.DUNKEL,
    val style: AppStyle = AppStyle.KLASSISCH,
)

enum class FigureBody { MANN, FRAU }

enum class TrouserLength { LANG, KURZ }

/** Farben als 0xRRGGBB. */
@Serializable
data class FigureLook(
    val body: FigureBody = FigureBody.MANN,
    val shirtColor: Int? = null,
    val trousers: TrouserLength = TrouserLength.LANG,
    val trousersColor: Int = 0x15181A,
)

@Serializable
data class AppSettings(
    val design: AppDesign = AppDesign(),
    val gymStyle: GymStyle = GymStyle.KELLER,
    val figure: FigureLook = FigureLook(),
    /** Besuche pro Woche. */
    val weeklyGoal: Int = 3,
    val setupDone: Boolean = false,
    /** Meldet das Ende der Pause, auch bei gesperrtem Handy. */
    val restReminder: Boolean = true,
    /** Aus heißt: keine Erinnerung an Supplements, egal was bei den einzelnen steht. */
    val supplementReminders: Boolean = true,
    /** Läuft auf dem Handy Musik, spielt die Anlage im eigenen Gym mit. */
    val musicInGym: Boolean = true,
    /** Beim Tippen auf „Ich bin im Gym“ nachsehen, in welchem. */
    val locateGym: Boolean = true,
    /** Ordner für die Sicherung, als Text einer content-URI. */
    val backupFolder: String? = null,
    /** Läufe und Ähnliches von selbst aus Health Connect holen. */
    val healthSync: Boolean = false,
    /** Dabei auch Spaziergänge mitnehmen, die viele Handys von selbst aufzeichnen. */
    val healthWalks: Boolean = false,
    /** Gewicht der leeren Stange für den Scheibenrechner. */
    val barKg: Double = 20.0,
    /** Dasselbe für die SZ-Stange. */
    val curlBarKg: Double = 10.0,
    val updateCheckEnabled: Boolean = true,
    val showFrameMeter: Boolean = false,
)

/**
 * Regeln, zu denen noch Vorschläge gelten. Alles an einer Stelle, damit sie sich leicht ändern lassen.
 */
data class GameRules(
    val minSetsForVisit: Int = 8,
    val startCoins: Int = 300,
    val visitCoins: Int = 100,
    val weeklyGoalCoins: Int = 60,
    val recordCoins: Int = 20,
    val maxRecordsPerWeek: Int = 3,
    val comebackCoins: Int = 40,
    /** Ab so vielen Tagen ohne Besuch gibt es den Comeback-Bonus auch ohne Krankheit. Öfter gibt es ihn nie, auch nicht bei vielen einzelnen Kranktagen. */
    val comebackAfterDays: Int = 14,
    /** Pro Woche zählen höchstens Wochenziel plus so viele Besuche für Coins. */
    val extraVisitsPerWeek: Int = 1,
    val floorPrices: List<Int> = listOf(300, 600, 1000, 1500, 2000),
)
