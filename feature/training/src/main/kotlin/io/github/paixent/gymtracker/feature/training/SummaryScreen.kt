package io.github.paixent.gymtracker.feature.training

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.AchievementState
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.NextTraining
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.RecordLine
import io.github.paixent.gymtracker.core.model.Streak
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.brokenRecords
import io.github.paixent.gymtracker.core.model.duration
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.isVisit
import io.github.paixent.gymtracker.core.model.linePerExercise
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.nextTraining
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.model.valueText
import io.github.paixent.gymtracker.core.model.volumeKg
import io.github.paixent.gymtracker.core.ui.AchievementRing
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.GoalBar
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.PlateMark
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.ScreenTitle
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.Figure
import io.github.paixent.gymtracker.core.ui.Figures
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.lineAbove
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.toPlate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Coins desselben Grundes zusammengefasst, [count] mal. */
data class CoinLine(val text: String, val amount: Int, val count: Int)

class SummaryState(
    val workout: Workout,
    val level: DayState,
    val minutes: Int,
    val volumeKg: Double,
    val records: List<RecordLine>,
    val exercises: Map<String, Exercise>,
    val achievements: List<AchievementState>,
    val visit: Boolean,
    val coins: List<CoinLine>,
    val balance: Int,
    val streak: Streak,
    val next: NextTraining?,
    val today: LocalDate,
) {
    val earned: Int get() = coins.sumOf { it.amount }
}

private val NOT_EARNED = setOf(CoinReason.VERKAUF, CoinReason.START)

fun summaryState(id: Long, history: History, entries: List<CoinEntry>, achievements: List<AchievementState>, plan: Plan?, today: LocalDate): SummaryState? {
    val workout = history.workouts.find { it.id == id } ?: return null
    val date = workout.date(history.zone)
    return SummaryState(
        workout = workout,
        level = history.calendar.stateOf(date, today),
        minutes = maxOf(1, workout.duration?.toMinutes()?.toInt() ?: 0),
        volumeKg = workout.volumeKg(history.exercises),
        records = brokenRecords(workout, history.workouts, history.exercises).linePerExercise(),
        exercises = history.exercises,
        achievements = achievements.filter { it.earnedOn == date },
        visit = workout.isVisit(GameRules()),
        coins = entries.filter { it.date == date && it.amount > 0 && it.reason !in NOT_EARNED }.asReversed()
            .groupBy { it.textDe }.map { (text, group) -> CoinLine(text, group.sumOf { it.amount }, group.size) },
        balance = entries.sumOf { it.amount },
        streak = history.streak(today),
        next = plan?.nextTraining(today, today),
        today = today,
    )
}

class SummaryViewModel(services: AppServices, id: Long) : ViewModel() {
    private val data = services.data

    val state: StateFlow<SummaryState?> = combine(
        data.history.filterNotNull(),
        data.coins.observeAll(),
        data.achievements.observe(services.today.value),
        data.plans.observeActive(),
        services.today,
    ) { history, coins, achievements, plan, today -> summaryState(id, history, coins, achievements, plan, today) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun SummaryScreen(workoutId: Long, viewModel: SummaryViewModel = gymViewModel { SummaryViewModel(it, workoutId) }) {
    val navigator = LocalNavigator.current
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    Screen(foot = {
        ButtonPair {
            GymButton("Mein Gym", { navigator.go(Tab.GYM) }, Modifier.weight(1f))
            GymButton("Fertig", { navigator.go(Tab.HEUTE) }, Modifier.weight(1f), accent = true)
        }
    }) {
        Muted(state.workout.title)
        ScreenTitle("Geschafft")
        FallingPlate(state.level)
        Figures(
            listOf(
                Figure("${state.workout.doneSets}", if (state.workout.doneSets == 1) "Satz" else "Sätze"),
                Figure(formatNumber(Math.round(state.volumeKg)), "kg bewegt"),
                Figure("${state.minutes}", if (state.minutes == 1) "Minute" else "Minuten"),
            ),
            big = true,
        )
        if (state.records.isNotEmpty()) Section("Neue Rekorde") {
            RowList {
                for (record in state.records) {
                    val exercise = state.exercises[record.exerciseId]
                    ListRow(exercise.name, record.kind.nameDe) { Text(record.valueText(exercise, state.workout.bodyWeightKg), style = Gym.type.number) }
                }
            }
        }
        if (state.achievements.isNotEmpty()) Section("Neue Erfolge") {
            RowList {
                for (item in state.achievements) ListRow(
                    item.achievement.nameDe, item.achievement.textDe,
                    onTap = { navigator.show(Overlay.Achievement(item.achievement.id)) },
                    arrow = false,
                    leading = { AchievementRing(item, size = 44.dp) },
                )
            }
        }
        Section("Coins") { Coins(state) }
        SplitRow(Modifier.padding(top = 28.dp, bottom = 8.dp)) {
            Muted("Ziel diese Woche", style = Gym.type.body)
            Text("${state.streak.visitsThisWeek} von ${state.streak.goalThisWeek}", style = Gym.type.number)
        }
        GoalBar(state.streak.visitsThisWeek, state.streak.goalThisWeek)
        if (state.streak.weeks > 0) Muted("${plural(state.streak.weeks, "Woche", "Wochen")} in Folge geschafft", Modifier.padding(top = 8.dp))
        state.next?.let { Muted(it.whenText(state.today), Modifier.padding(top = 20.dp).fillMaxWidth().lineAbove(Gym.colors.line).padding(top = 10.dp), Gym.type.body) }
    }
}

@Composable
private fun Coins(state: SummaryState) {
    if (!state.visit) {
        Muted("Ab ${GameRules().minSetsForVisit} Sätzen zählt ein Training als Besuch und bringt Coins. Deine Sätze sind trotzdem gespeichert.", style = Gym.type.body)
        return
    }
    if (state.coins.isEmpty()) Muted("Heute gab es schon Coins oder die Woche ist voll.", style = Gym.type.body)
    else RowList {
        for (line in state.coins) ListRow(line.text + if (line.count > 1) " × ${line.count}" else "", minHeight = 52.dp) { Text("+${line.amount}", style = Gym.type.number) }
    }
    SplitRow(Modifier.padding(top = 10.dp)) {
        Muted("Dein Stand", style = Gym.type.body)
        CountUp(state.balance - state.earned, state.balance, Gym.type.number)
    }
}

/** Zählt beim ersten Zeigen einmal hoch. */
@Composable
private fun CountUp(from: Int, to: Int, style: TextStyle) {
    val value = remember { Animatable(from.toFloat()) }
    var counted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(to) {
        if (counted) value.snapTo(to.toFloat()) else value.animateTo(to.toFloat(), tween(700, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)))
        counted = true
    }
    Text(formatNumber(Math.round(value.value)), style = style, color = Gym.colors.accentText)
}

/** Die Scheibe des Tages fällt von oben und federt einmal nach. */
@Composable
private fun FallingPlate(level: DayState) {
    val plate = level.toPlate() ?: return
    var fell by rememberSaveable { mutableStateOf(false) }
    val time = remember { Animatable(if (fell) 1f else 0f) }
    LaunchedEffect(Unit) {
        fell = true
        time.animateTo(1f, keyframes { durationMillis = 620; 0f at 0; 1f at 620 })
    }
    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        PlateMark(
            plate,
            Modifier.graphicsLayer {
                val t = time.value
                when {
                    t < 0.62f -> {
                        val fall = (t / 0.62f).let { it * it }
                        translationY = -90.dp.toPx() * (1 - fall)
                        rotationZ = -120 * (1 - fall)
                        scaleX = 1 + 0.3f * (1 - fall)
                        scaleY = scaleX
                        alpha = fall
                    }
                    else -> {
                        val hop = 1 - kotlin.math.abs((t - 0.81f) / 0.19f)
                        translationY = -10.dp.toPx() * hop
                        rotationZ = 8 * hop
                    }
                }
            },
            3f,
        )
    }
}
