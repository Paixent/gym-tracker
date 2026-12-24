package io.github.paixent.gymtracker.core.model

import kotlinx.serialization.Serializable

enum class AppDesign { GRUEN, BLAU, ROT, HELL }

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
    val design: AppDesign = AppDesign.GRUEN,
    val gymStyle: GymStyle = GymStyle.KELLER,
    val figure: FigureLook = FigureLook(),
    /** Besuche pro Woche. */
    val weeklyGoal: Int = 3,
    val setupDone: Boolean = false,
    val restTimerSound: Boolean = true,
    val restTimerVibration: Boolean = true,
    /** Ordner für die Sicherung, als Text einer content-URI. */
    val backupFolder: String? = null,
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
    /** Ab so vielen Tagen ohne Besuch gibt es den Comeback-Bonus auch ohne Krankheit. */
    val comebackAfterDays: Int = 14,
    /** Pro Woche zählen höchstens Wochenziel plus so viele Besuche für Coins. */
    val extraVisitsPerWeek: Int = 1,
    val floorPrices: List<Int> = listOf(300, 600, 1000, 1500, 2000),
)
