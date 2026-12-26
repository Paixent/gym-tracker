package io.github.paixent.gymtracker.feature.training

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.data.Rest
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Raise
import io.github.paixent.gymtracker.core.model.SetField
import io.github.paixent.gymtracker.core.model.SetKind
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.fields
import io.github.paixent.gymtracker.core.model.formatTimer
import io.github.paixent.gymtracker.core.model.formatWeight
import io.github.paixent.gymtracker.core.model.partners
import io.github.paixent.gymtracker.core.model.previousSets
import io.github.paixent.gymtracker.core.model.suggestedRaise
import io.github.paixent.gymtracker.core.model.text
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.CheckButton
import io.github.paixent.gymtracker.core.ui.Ease
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
import io.github.paixent.gymtracker.core.ui.FittedText
import io.github.paixent.gymtracker.core.ui.Foot
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.PickTarget
import io.github.paixent.gymtracker.core.ui.RestBar
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.ScreenTitle
import io.github.paixent.gymtracker.core.ui.StepButton
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.lineAbove
import io.github.paixent.gymtracker.core.ui.lineBelow
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.outline
import io.github.paixent.gymtracker.core.ui.rememberNow
import io.github.paixent.gymtracker.core.ui.rememberRestCountdown
import io.github.paixent.gymtracker.core.ui.screenPadding
import io.github.paixent.gymtracker.core.ui.tap
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.launch

@Composable
fun TrainingScreen(viewModel: TrainingViewModel = gymViewModel { TrainingViewModel(it) }) {
    val navigator = LocalNavigator.current
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val running by viewModel.workout.collectAsStateWithLifecycle()
    // Beim Beenden bleibt das letzte Bild stehen, bis die Zusammenfassung da ist.
    var shown by remember { mutableStateOf(running) }
    if (running != null) shown = running
    val workout = shown
    LaunchedEffect(viewModel) { viewModel.messages.collect(navigator::toast) }
    if (workout == null) {
        LaunchedEffect(loaded) { if (loaded) navigator.back() }
        return
    }
    val index by viewModel.entryIndex.collectAsStateWithLifecycle()
    val info by viewModel.info.collectAsStateWithLifecycle()
    RecognisePlace(workout, viewModel)
    val finished = { id: Long? ->
        if (id != null) navigator.replace(Route.Summary(id)) else {
            navigator.back()
            navigator.toast("Nichts abgehakt, nichts gespeichert")
        }
    }
    val addExercise = { navigator.show(Overlay.PickExercise(PickTarget.ToTraining)) }

    Column(Modifier.fillMaxSize()) {
        Header(workout, info, onPlace = { viewModel.sheet = TrainingSheet.ChoosePlace }, onFinish = { viewModel.finishOrAsk(finished) })
        val entry = workout.entries.getOrNull(index)
        if (entry == null) {
            Column(Modifier.weight(1f).padding(screenPadding())) {
                ScreenTitle("Bereit")
                Muted("Wähl deine erste Übung.", Modifier.padding(top = 6.dp, bottom = 18.dp), Gym.type.body)
                GymButton("Übung hinzufügen", addExercise, accent = true, icon = GymIcon.PLUS)
            }
        } else {
            ExerciseStrip(workout, index, info.exercises, viewModel::openEntry, addExercise)
            ExercisePage(workout, index, entry, info, viewModel, Modifier.weight(1f))
            Controls(workout, index, entry, info, viewModel) { viewModel.finishOrAsk(finished) }
        }
    }
    TrainingSheets(workout, index, info, viewModel, finished, addExercise)
}

/** Fragt beim ersten Mal nach der Berechtigung und sucht dann einmal je Training das Gym. */
@Composable
private fun RecognisePlace(workout: Workout, viewModel: TrainingViewModel) {
    val context = LocalContext.current
    var triedFor by rememberSaveable { mutableStateOf(0L) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { granted -> if (granted.values.any { it }) viewModel.recognisePlace() }
    val info by viewModel.info.collectAsStateWithLifecycle()
    LaunchedEffect(workout.id, info.locate) {
        val fresh = Duration.between(workout.startedAt, Instant.now()) < JUST_STARTED
        if (workout.id == triedFor || workout.placeId != null || !fresh || !info.locate) return@LaunchedEffect
        triedFor = workout.id
        val allowed = listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION).any { context.checkSelfPermission(it) == PERMISSION_GRANTED }
        if (allowed) viewModel.recognisePlace() else ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
    }
}

private val JUST_STARTED = Duration.ofMinutes(2)

@Composable
private fun Header(workout: Workout, info: TrainingInfo, onPlace: () -> Unit, onFinish: () -> Unit) {
    val navigator = LocalNavigator.current
    val now = rememberNow(5_000)
    val minutes by remember(workout.startedAt) { derivedStateOf { Duration.between(workout.startedAt, now.value).toMinutes().coerceAtLeast(0) } }
    val place = info.places.find { it.id == workout.placeId }?.name
    val padding = if (Gym.compact) 4.dp else 8.dp
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = padding, bottom = padding), verticalAlignment = Alignment.CenterVertically) {
        IconButton(GymIcon.RUNTER, "Training kleiner machen", navigator::back, size = 26.dp)
        Column(Modifier.weight(1f).tap(shrinkTo = 0.985f, onTap = onPlace).heightIn(min = 48.dp).padding(horizontal = 6.dp), Arrangement.Center) {
            Text(workout.title, style = Gym.type.section, maxLines = 1)
            Muted("$minutes Min" + if (place == null) "" else ", $place", maxLines = 1)
        }
        TextButton("Beenden", onFinish, style = Gym.type.section)
    }
}

// ---------------------------------------------------------------- Übungsleiste

private val StripItem = 54.dp
private val StripGap = 6.dp

@Composable
private fun ExerciseStrip(workout: Workout, open: Int, exercises: Map<String, Exercise>, onOpen: (Int) -> Unit, onAdd: () -> Unit) {
    val colors = Gym.colors
    val scroll = rememberScrollState()
    val item = with(LocalDensity.current) { (StripItem + StripGap).roundToPx() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(open, scroll.maxValue) {
        val target = (open * item + item / 2 - scroll.viewportSize / 2).coerceIn(0, scroll.maxValue)
        if (placed) scroll.animateScrollTo(target, tween(200, easing = Ease)) else scroll.scrollTo(target)
        placed = true
    }
    Row(
        Modifier.fillMaxWidth().lineBelow(colors.line).horizontalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
        Arrangement.spacedBy(StripGap),
    ) {
        workout.entries.forEachIndexed { i, entry ->
            val exercise = exercises[entry.exerciseId]
            val done = entry.sets.count { it.done }
            val complete = done == entry.sets.size && done > 0
            val linked = entry.supersetGroup != null && workout.entries.getOrNull(i + 1)?.supersetGroup == entry.supersetGroup
            Column(
                Modifier.drawBehind {
                    // Ein Steg zur nächsten Übung im Supersatz.
                    val thick = 4.dp.toPx()
                    if (linked) drawRect(colors.accentEdge, Offset(size.width - 1.dp.toPx(), StripItem.toPx() / 2 - thick / 2), Size(StripGap.toPx() + 2.dp.toPx(), thick))
                }.width(StripItem).tap(shrinkTo = 0.94f) { onOpen(i) }.semantics(mergeDescendants = true) {
                    contentDescription = "${exercise.name}, $done von ${entry.sets.size} Sätzen"
                    if (i == open) stateDescription = "offen"
                },
            ) {
                Box {
                    ExerciseThumb(
                        exercise, StripItem,
                        Modifier.graphicsLayer { alpha = if (i == open) 1f else 0.7f }.outline(if (i == open) colors.accentEdge else colors.edge, Gym.shapes.picture, if (i == open) 2.dp else 1.dp),
                        colors.surface,
                    )
                    if (complete) Box(
                        Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(20.dp).frame(colors.accent, colors.bg, 10.dp, 2.dp),
                        contentAlignment = Alignment.Center,
                    ) { Icon(GymIcon.HAKEN, size = 13.dp, stroke = 3f, color = colors.onAccent) }
                }
                Spacer(
                    Modifier.padding(start = 4.dp, end = 4.dp, top = 5.dp).fillMaxWidth().height(3.dp).drawBehind {
                        val radius = CornerRadius(size.height / 2)
                        drawRoundRect(colors.surfaceHigh, cornerRadius = radius)
                        if (done > 0) drawRoundRect(colors.accentEdge, size = Size(size.width * done / entry.sets.size, size.height), cornerRadius = radius)
                    },
                )
            }
        }
        Box(
            Modifier.size(StripItem).tap(shrinkTo = 0.94f, onTap = onAdd).semantics { contentDescription = "Übung hinzufügen" }.frame(colors.surface, colors.edge, Gym.shapes.picture),
            contentAlignment = Alignment.Center,
        ) { Icon(GymIcon.PLUS, color = colors.muted) }
    }
}

// ---------------------------------------------------------------- Satztabelle

@Composable
private fun ExercisePage(workout: Workout, index: Int, entry: WorkoutEntry, info: TrainingInfo, viewModel: TrainingViewModel, modifier: Modifier) {
    val exercise = info.exercises[entry.exerciseId]
    val fields = remember(exercise) { exercise?.tracking?.fields.orEmpty() }
    val previous = remember(workout, index, info.last) { workout.previousSets(index, info.last) }
    val current = viewModel.selected?.takeIf { it in entry.sets.indices } ?: entry.firstOpen
    // Beim Wechsel der Übung schiebt sich die Tabelle aus der Richtung herein, in die man geht.
    val slide = remember { Animatable(0f) }
    var before by remember { mutableIntStateOf(index) }
    var direction by remember { mutableIntStateOf(1) }
    LaunchedEffect(index) {
        if (index == before) return@LaunchedEffect
        direction = if (index > before) 1 else -1
        before = index
        slide.snapTo(1f)
        slide.animateTo(0f, tween(180, easing = Ease))
    }
    val scroll = key(index) { rememberScrollState() }
    Column(modifier.fillMaxWidth().verticalScroll(scroll).padding(start = Gym.side, end = Gym.side, top = 12.dp, bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(exercise.name, Modifier.weight(1f), Gym.type.title.copy(fontSize = Gym.type.sheetTitle.fontSize, lineHeight = Gym.type.sheetTitle.lineHeight))
            IconButton(GymIcon.MEHR, "Mehr zu dieser Übung", { viewModel.sheet = TrainingSheet.More }, Modifier.offset(12.dp, (-8).dp))
        }
        Muted(goalText(entry, info))
        val partners = remember(workout.entries, index, info.exercises) { partnerNames(workout, index, info.exercises) }
        if (partners.isNotEmpty()) Text("Supersatz mit $partners", Modifier.padding(top = 2.dp), Gym.type.small, Gym.colors.accentText)
        val raise = remember(entry, info) { info.raiseFor(entry) }
        if (raise != null) RaiseHint(raise) { viewModel.raise(raise) }
        if (entry.note.isNotEmpty()) Text(entry.note, Modifier.padding(top = 4.dp), Gym.type.small, Gym.colors.accentText)
        Column(
            Modifier.graphicsLayer {
                translationX = slide.value * direction * 28.dp.toPx()
                alpha = 1f - slide.value
            },
        ) {
            TableHead(fields)
            entry.sets.forEachIndexed { i, set ->
                key(index, i) {
                    SetRow(
                        number = i,
                        set = set,
                        last = previous.getOrNull(i)?.text(exercise?.tracking),
                        record = SetPosition(index, i) in info.records,
                        current = i == current,
                        fields = fields,
                        onKind = { viewModel.sheet = TrainingSheet.Kind(i) },
                        onSelect = { viewModel.select(i) },
                        onToggle = { viewModel.toggle(i) },
                    )
                }
            }
        }
        Row(Modifier.padding(top = 2.dp).tap(onTap = viewModel::addSet).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(GymIcon.PLUS, size = 20.dp, color = Gym.colors.muted)
            Text("Satz", style = Gym.type.label, color = Gym.colors.muted)
        }
    }
}

/** Mit welchen Übungen die an [index] einen Supersatz bildet, sonst leer. */
internal fun partnerNames(workout: Workout, index: Int, exercises: Map<String, Exercise>): String =
    workout.entries.partners(index).joinToString(" und ") { exercises[workout.entries[it].exerciseId].name }

internal fun TrainingInfo.raiseFor(entry: WorkoutEntry): Raise? =
    exercises[entry.exerciseId]?.let { exercise -> suggestedRaise(entry, planDay?.exercises?.find { it.exerciseId == entry.exerciseId }, last[entry.exerciseId].orEmpty(), exercise) }

/** Beim letzten Mal war alles geschafft, also darf es mehr sein. */
@Composable
private fun RaiseHint(raise: Raise, onRaise: () -> Unit) {
    val colors = Gym.colors
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().frame(colors.surface, colors.line).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Letztes Mal alles geschafft. Heute ${formatWeight(raise.toKg)} kg?", Modifier.weight(1f).padding(vertical = 8.dp), Gym.type.small)
        TextButton("Übernehmen", onRaise, spoken = "${formatWeight(raise.toKg)} Kilogramm mit ${raise.reps} Wiederholungen übernehmen")
    }
}

/** „Ziel 8 bis 12 Wdh, Pause 2:00“, das Ziel nur bei Übungen aus dem Plan. */
private fun goalText(entry: WorkoutEntry, info: TrainingInfo): String {
    val planned = info.planDay?.exercises?.find { it.exerciseId == entry.exerciseId }
    val countsReps = SetField.WIEDERHOLUNGEN in info.exercises[entry.exerciseId]?.tracking?.fields.orEmpty()
    val goal = if (planned == null || !countsReps) "" else
        "Ziel ${if (planned.repsMin == planned.repsMax) "${planned.repsMin}" else "${planned.repsMin} bis ${planned.repsMax}"} Wdh, "
    return goal + "Pause ${formatTimer(Duration.ofSeconds(entry.restSeconds.toLong()))}"
}

/** Spalten: Nummer, letztes Mal, ein oder zwei Werte, Haken. Ragt etwas über den Rand, damit die Zahlen unter dem Titel stehen. */
@Composable
private fun TableRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(Modifier.bleed(10.dp).then(modifier).fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun TableHead(fields: List<SetField>) {
    TableRow(Modifier.padding(top = 12.dp).heightIn(min = 28.dp)) {
        Muted("Satz", Modifier.width(34.dp), Gym.type.smallStrong, TextAlign.Center, 1)
        Muted("Zuletzt", Modifier.weight(1.25f), Gym.type.smallStrong, TextAlign.Center, 1)
        for (field in fields) Muted(field.label, Modifier.weight(1f), Gym.type.smallStrong, TextAlign.Center, 1)
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun SetRow(
    number: Int,
    set: WorkoutSet,
    last: String?,
    record: Boolean,
    current: Boolean,
    fields: List<SetField>,
    onKind: () -> Unit,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
) {
    val colors = Gym.colors
    val height = if (Gym.compact) 50.dp else 52.dp
    val corner = Gym.shapes.row
    val flash = remember { Animatable(0f) }
    val bump = remember { Animatable(0f) }
    var done by remember { mutableStateOf(set.done) }
    LaunchedEffect(set.done) {
        if (set.done == done) return@LaunchedEffect
        done = set.done
        if (!set.done) return@LaunchedEffect flash.snapTo(0f)
        launch { bump.animateTo(0f, keyframes { durationMillis = 170; 4f at 0; -1f at 85 }) }
        flash.snapTo(0.75f)
        flash.animateTo(0f, tween(380))
    }
    val ink = if (set.done || current) colors.text else colors.muted
    TableRow(
        Modifier.graphicsLayer { translationY = bump.value.dp.toPx() }
            .then(if (current) Modifier.frame(colors.surface, colors.edgeStrong, corner) else Modifier)
            .drawWithContent {
                drawContent()
                if (flash.value > 0f) drawRoundRect(colors.accentEdge, cornerRadius = CornerRadius(corner.toPx()), alpha = flash.value)
            }
            .height(height),
    ) {
        Box(
            Modifier.width(34.dp).fillMaxHeight().tap(shrinkTo = 0.9f, onTap = onKind).semantics { contentDescription = "Satz ${number + 1}, ${set.kind.nameDe}, ändern" },
            contentAlignment = Alignment.Center,
        ) {
            val mark = set.kind.mark
            Text(mark ?: "${number + 1}", style = Gym.type.label, color = if (mark != null) colors.accentText else if (current) colors.text else colors.muted)
        }
        if (record) Text("Rekord", Modifier.weight(1.25f), Gym.type.smallStrong, colors.accentText, TextAlign.Center, 1)
        else Muted(last ?: "–", Modifier.weight(1.25f), Gym.type.small, TextAlign.Center, 1)
        for (field in fields) {
            val value = field.textOf(set)
            Box(
                Modifier.weight(1f).fillMaxHeight().tap(shrinkTo = 0.95f, onTap = onSelect).semantics { contentDescription = "Satz ${number + 1}, ${field.nameDe} $value, ändern" },
                contentAlignment = Alignment.Center,
            ) { FittedText(value, style = Gym.type.number(24, 30), color = ink) }
        }
        CheckButton(set.done, "Satz ${number + 1} geschafft", { onToggle() })
    }
}

internal val SetKind.nameDe: String
    get() = when (this) {
        SetKind.NORMAL -> "Normaler Satz"
        SetKind.AUFWAERMEN -> "Aufwärmsatz"
        SetKind.DROPSATZ -> "Dropsatz"
        SetKind.BIS_VERSAGEN -> "Bis zum Versagen"
    }

internal val SetKind.mark: String?
    get() = when (this) {
        SetKind.NORMAL -> null
        SetKind.AUFWAERMEN -> "A"
        SetKind.DROPSATZ -> "D"
        SetKind.BIS_VERSAGEN -> "V"
    }

// ---------------------------------------------------------------- Unten

@Composable
private fun Controls(workout: Workout, index: Int, entry: WorkoutEntry, info: TrainingInfo, viewModel: TrainingViewModel, onFinish: () -> Unit) {
    val rest by viewModel.rest.collectAsStateWithLifecycle()
    val exercise = info.exercises[entry.exerciseId]
    val current = viewModel.selected?.takeIf { it in entry.sets.indices } ?: entry.firstOpen
    val set = entry.sets.getOrNull(current)
    Foot(Modifier.lineAbove(Gym.colors.line)) {
        RestRow(rest, viewModel)
        if (set != null && exercise != null) Row(Modifier.fillMaxWidth().padding(bottom = if (Gym.compact) 8.dp else 12.dp), Arrangement.spacedBy(14.dp)) {
            for (field in exercise.tracking.fields) key(field) {
                ValueSetter(
                    field, field.textOf(set), index to current,
                    onStep = { viewModel.step(current, field, it) },
                    onEnter = { viewModel.sheet = TrainingSheet.Number(current, field) },
                    Modifier.weight(1f),
                )
            }
        }
        val next = workout.entries.indices.firstOrNull { i -> i != index && workout.entries[i].firstOpen >= 0 }
        when {
            set != null && set.done -> GymButton("Fertig geändert", { viewModel.select(current) }, accent = true, size = ButtonSize.MAIN)
            set != null -> GymButton("Satz ${current + 1} abhaken", { viewModel.toggle(current) }, accent = true, size = ButtonSize.MAIN)
            next != null -> GymButton("Weiter: ${info.exercises[workout.entries[next].exerciseId].name}", { viewModel.openEntry(next) }, accent = true, size = ButtonSize.MAIN)
            else -> GymButton("Training beenden", onFinish, accent = true, size = ButtonSize.MAIN)
        }
    }
}

@Composable
private fun RestRow(rest: Rest?, viewModel: TrainingViewModel) {
    val countdown = rememberRestCountdown(rest)
    val text = countdown.text ?: return
    Column(Modifier.offset(y = (-4).dp).padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            Muted("Pause", maxLines = 1)
            FittedText(text, Modifier.weight(1f).padding(start = 10.dp), Gym.type.number(28, 36))
            TextButton("−15", { viewModel.changeRest(-15) }, spoken = "15 Sekunden kürzer")
            TextButton("+15", { viewModel.changeRest(15) }, spoken = "15 Sekunden länger")
            TextButton("Weiter", viewModel::skipRest, Modifier.offset(x = 10.dp))
        }
        RestBar(countdown)
    }
}

/** Minus, große Zahl zum direkten Eingeben, Plus. */
@Composable
internal fun ValueSetter(field: SetField, value: String, of: Any, onStep: (Int) -> Unit, onEnter: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val nudge = remember(of) { Animatable(0f) }
    val step = { direction: Int ->
        onStep(direction)
        scope.launch {
            nudge.snapTo(direction * -7f)
            nudge.animateTo(0f, tween(110, easing = Ease))
        }
        Unit
    }
    Column(modifier) {
        Muted(field.label, Modifier.fillMaxWidth(), align = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(GymIcon.MINUS, "${field.nameDe} verringern", { step(-1) })
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp).tap(shrinkTo = 0.95f, onTap = onEnter).semantics { contentDescription = "${field.nameDe}: $value, direkt eingeben" },
                contentAlignment = Alignment.Center,
            ) { FittedText(value, Modifier.padding(horizontal = 3.dp).graphicsLayer { translationY = nudge.value.dp.toPx() }, Gym.type.number(36, 40)) }
            StepButton(GymIcon.PLUS, "${field.nameDe} erhöhen", { step(1) })
        }
    }
}
