package io.github.paixent.gymtracker.feature.gym

import io.github.paixent.gymtracker.core.gymengine.Body
import io.github.paixent.gymtracker.core.gymengine.Cell
import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.Look
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.Training
import io.github.paixent.gymtracker.core.gymengine.Trousers
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.model.FigureBody
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.TrouserLength

// Der Zeichner kennt die Datenklassen der App nicht. Hier wird übersetzt.

internal fun GymItem.toEquipment(): Equipment = checkNotNull(Equipment.byId(id)) { "Der Zeichner kennt $id nicht" }

internal fun Cell.toGrid() = GridCell(x, y)

internal fun GymState.toLayout() = GymLayout(
    items = items.map { PlacedItem(it.id, it.item.toEquipment(), it.level, it.cell?.let { cell -> Cell(cell.x, cell.y) }, it.rotation) },
    floorLevel = floorLevel,
    wall = WallKind.byId(wallId),
    floor = FloorKind.byId(floorId),
    renovated = renovated.mapNotNullTo(HashSet()) { Job.byId(it.id) },
)

internal fun GymStyle.toRoomStyle() = if (this == GymStyle.CLEAN) RoomStyle.CLEAN else RoomStyle.KELLER

/** Ohne eigene Farbe trägt das Männchen die Farbe der App. */
internal fun FigureLook.toLook(accent: Int) = Look(
    body = if (body == FigureBody.FRAU) Body.FRAU else Body.MANN,
    shirtColor = shirtColor ?: accent,
    trousers = if (trousers == TrouserLength.KURZ) Trousers.KURZ else Trousers.LANG,
    trousersColor = trousersColor,
)

internal fun Running.toTraining() = Training(exercise?.id, exercise?.nameDe, exercise?.equipment?.name)
