package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.EnumMap

enum class AchievementGroup(val nameDe: String) {
    DRAN("Dranbleiben"),
    GESUND("Gesund bleiben"),
    KRAFT("Kraft"),
    ORTE("Unterwegs"),
    GYM("Dein Gym"),
}

/** Geschafft ist ein Erfolg, sobald der Fortschritt [goal] erreicht. Die [id] steht in der Datenbank und ändert sich nie. */
enum class Achievement(
    val id: String,
    val group: AchievementGroup,
    val nameDe: String,
    val textDe: String,
    val goal: Int,
    /** Einheit von [goal], leer bei Erfolgen, die man nur einmal machen muss. */
    val unit: String,
    val coins: Int,
) {
    ERSTES("erstes", AchievementGroup.DRAN, "Der Anfang", "Mach dein erstes Training", 1, "", 25),
    BESUCHE10("besuche10", AchievementGroup.DRAN, "Warmgelaufen", "Geh 10-mal ins Gym", 10, "Besuche", 50),
    BESUCHE50("besuche50", AchievementGroup.DRAN, "Stammgast", "Geh 50-mal ins Gym", 50, "Besuche", 150),
    BESUCHE100("besuche100", AchievementGroup.DRAN, "Hundert", "Geh 100-mal ins Gym", 100, "Besuche", 300),
    BESUCHE250("besuche250", AchievementGroup.DRAN, "Gehört zum Inventar", "Geh 250-mal ins Gym", 250, "Besuche", 500),
    WOCHEN4("wochen4", AchievementGroup.DRAN, "Ein Monat am Stück", "Schaff 4 Wochen in Folge dein Ziel", 4, "Wochen", 75),
    WOCHEN12("wochen12", AchievementGroup.DRAN, "Drei Monate am Stück", "Schaff 12 Wochen in Folge dein Ziel", 12, "Wochen", 200),
    WOCHEN26("wochen26", AchievementGroup.DRAN, "Halbes Jahr am Stück", "Schaff 26 Wochen in Folge dein Ziel", 26, "Wochen", 400),
    GESUND90("gesund90", AchievementGroup.GESUND, "Eiserne Gesundheit", "Sei 3 Monate nicht krank", 90, "Tage", 150),
    GESUND180("gesund180", AchievementGroup.GESUND, "Unkaputtbar", "Sei 6 Monate nicht krank", 180, "Tage", 300),
    ZURUECK("zurueck", AchievementGroup.GESUND, "Wieder da", "Trainiere nach einer Krankheit wieder", 1, "", 25),
    PILLEN30("pillen30", AchievementGroup.GESUND, "Nichts vergessen", "Nimm 30 Tage in Folge alle Supplements", 30, "Tage", 100),
    REKORDE10("rekorde10", AchievementGroup.KRAFT, "Stärker geworden", "Stell 10 Rekorde auf", 10, "Rekorde", 50),
    REKORDE50("rekorde50", AchievementGroup.KRAFT, "Rekordjäger", "Stell 50 Rekorde auf", 50, "Rekorde", 200),
    HUNDERTKILO("hundertkilo", AchievementGroup.KRAFT, "Dreistellig", "Schaff einen Satz mit 100 kg", 100, "kg", 75),
    BANK100("bank100", AchievementGroup.KRAFT, "Die 100 auf der Bank", "Drück 100 kg auf der Bank", 100, "kg", 250),
    TONNEN150("tonnen150", AchievementGroup.KRAFT, "Blauwal", "Beweg insgesamt 150 Tonnen, so viel wiegt ein Blauwal", 150, "Tonnen", 75),
    TONNEN1000("tonnen1000", AchievementGroup.KRAFT, "Tausend Tonnen", "Beweg insgesamt 1.000 Tonnen", 1000, "Tonnen", 400),
    GYMS3("gyms3", AchievementGroup.ORTE, "Auf Reisen", "Trainiere in 3 verschiedenen Gyms", 3, "Gyms", 150),
    GYMS5("gyms5", AchievementGroup.ORTE, "Rumgekommen", "Trainiere in 5 verschiedenen Gyms", 5, "Gyms", 250),
    GYMS10("gyms10", AchievementGroup.ORTE, "Überall zu Hause", "Trainiere in 10 verschiedenen Gyms", 10, "Gyms", 500),
    RENOVIERT("renoviert", AchievementGroup.GYM, "Frisch renoviert", "Renovier deinen ganzen Keller", 8, "Arbeiten", 200),
    GERAETE12("geraete12", AchievementGroup.GYM, "Voll ausgestattet", "Stell 12 Dinge in dein Gym", 12, "Dinge", 150),
    ANLAGE("anlage", AchievementGroup.GYM, "Volle Lautstärke", "Bau die Musikanlage ganz aus", 4, "Stufen", 100),
    ;

    companion object {
        fun byId(id: String): Achievement? = entries.find { it.id == id }
    }
}

/** Alles, woraus sich der Fortschritt ergibt. [workouts] sind nur beendete, ihre Reihenfolge ist egal. */
class AchievementInput(
    val workouts: List<Workout>,
    val sickPeriods: List<SickPeriod>,
    val exercises: Map<String, Exercise>,
    /** Wochenziel zum Montag einer Woche, siehe [WeeklyGoals]. */
    val goalFor: (weekStart: LocalDate) -> Int,
    val supplements: List<Supplement>,
    /** Häkchen seit dem Beginn des ältesten Supplements. */
    val intakeLogs: Collection<IntakeLog>,
    val gym: GymState,
    val today: LocalDate,
    val zone: ZoneId,
    val rules: GameRules = GameRules(),
)

private const val BENCH_PRESS = "barbell-bench-press"

/**
 * Wie weit man bei jedem Erfolg ist, in dessen Einheit. Der Wert kann über das Ziel hinausgehen und auch wieder sinken,
 * etwa nach einer Krankheit; ob ein Erfolg geschafft ist, muss deshalb gespeichert werden.
 */
fun achievementProgress(input: AchievementInput): Map<Achievement, Double> = with(input) {
    val visitDays = visitDays(workouts, zone, rules)
    val firstDay = workouts.minByOrNull { it.startedAt }?.date(zone)
    val visits = visitDays.size.toDouble()
    val weeks = longestStreak(visitDays, sickPeriods, today, goalFor).toDouble()
    val healthy = healthyDays(firstDay, sickPeriods, today).toDouble()
    val records = recordCount(workouts, exercises).toDouble()
    val tonnes = workouts.sumOf { it.volumeKg(exercises) } / 1000
    val places = workouts.mapNotNullTo(HashSet()) { it.placeId }.size.toDouble()

    Achievement.entries.associateWithTo(EnumMap(Achievement::class.java)) { achievement ->
        when (achievement) {
            Achievement.ERSTES, Achievement.BESUCHE10, Achievement.BESUCHE50, Achievement.BESUCHE100, Achievement.BESUCHE250 -> visits
            Achievement.WOCHEN4, Achievement.WOCHEN12, Achievement.WOCHEN26 -> weeks
            Achievement.GESUND90, Achievement.GESUND180 -> healthy
            Achievement.ZURUECK -> if (cameBack(firstDay, visitDays.lastOrNull(), sickPeriods, today)) 1.0 else 0.0
            Achievement.PILLEN30 -> daysWithAllTaken(supplements, intakeLogs, trainingDays(workouts, zone), today).toDouble()
            Achievement.REKORDE10, Achievement.REKORDE50 -> records
            Achievement.HUNDERTKILO -> heaviestKg(workouts, exercises) { true }
            Achievement.BANK100 -> heaviestKg(workouts, exercises) { it == BENCH_PRESS }
            Achievement.TONNEN150, Achievement.TONNEN1000 -> tonnes
            Achievement.GYMS3, Achievement.GYMS5, Achievement.GYMS10 -> places
            Achievement.RENOVIERT -> Renovation.BASIC.count { it in gym.renovated }.toDouble()
            Achievement.GERAETE12 -> gym.items.size.toDouble()
            Achievement.ANLAGE -> (gym.items.filter { it.item == GymItem.MUSIKANLAGE }.maxOfOrNull { it.level } ?: 0).toDouble()
        }
    }
}

/** Tage seit dem letzten Kranktag, ohne Krankheit seit dem ersten Training. */
private fun healthyDays(firstDay: LocalDate?, sickPeriods: List<SickPeriod>, today: LocalDate): Long {
    if (firstDay == null || sickPeriods.any { today in it }) return 0
    val lastSickDay = sickPeriods.filter { it.to < today }.maxOfOrNull { it.to } ?: firstDay
    return ChronoUnit.DAYS.between(maxOf(firstDay, lastSickDay), today).coerceAtLeast(0)
}

/** Vor einer Krankheit trainiert und danach wieder im Gym gewesen. */
private fun cameBack(firstDay: LocalDate?, lastVisit: LocalDate?, sickPeriods: List<SickPeriod>, today: LocalDate): Boolean =
    firstDay != null && lastVisit != null && sickPeriods.any { it.to < today && firstDay < it.from && lastVisit > it.to }

/** Je Übung und Training höchstens einer, egal wie viele Bestwerte dabei fallen. */
private fun recordCount(workouts: List<Workout>, exercises: Map<String, Exercise>): Int {
    val book = RecordBook(exercises)
    var count = 0
    for (workout in workouts.sortedBy { it.startedAt }) {
        count += book.brokenBy(workout).mapTo(HashSet()) { it.exerciseId }.size
        book.add(workout)
    }
    return count
}

/** Bei Körpergewichtsübungen zählt nur das Zusatzgewicht. */
private inline fun heaviestKg(workouts: List<Workout>, exercises: Map<String, Exercise>, wanted: (exerciseId: String) -> Boolean): Double {
    var heaviest = 0.0
    for (workout in workouts) for (entry in workout.entries) {
        if (!wanted(entry.exerciseId)) continue
        val tracking = exercises[entry.exerciseId]?.tracking
        for (set in entry.sets) heaviest = maxOf(heaviest, set.comparableWeightKg(tracking) ?: 0.0)
    }
    return heaviest
}

/** [earnedOn] ist der Tag, an dem der Erfolg geschafft wurde, oder null. */
data class AchievementState(val achievement: Achievement, val progress: Double, val earnedOn: LocalDate?)

/** Offene Erfolge, der nächste zuerst. */
fun List<AchievementState>.upcoming(): List<AchievementState> =
    filter { it.earnedOn == null }.sortedByDescending { it.progress / it.achievement.goal }
