package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.AchievementGroup
import io.github.paixent.gymtracker.core.model.AchievementState

val AchievementGroup.icon: GymIcon
    get() = when (this) {
        AchievementGroup.DRAN -> GymIcon.PLAN
        AchievementGroup.GESUND -> GymIcon.HERZ
        AchievementGroup.KRAFT -> GymIcon.HANTEL
        AchievementGroup.ORTE -> GymIcon.ORT
        AchievementGroup.GYM -> GymIcon.HAMMER
    }

/** Anteil von 0 bis 1. Einmal geschafft bleibt voll. */
val AchievementState.share: Float
    get() = if (earnedOn != null) 1f else (progress / achievement.goal).toFloat().coerceIn(0f, 1f)

/** Zeichen eines Erfolgs mit einem Ring, der sich bis zum Ziel füllt. */
@Composable
fun AchievementRing(state: AchievementState, modifier: Modifier = Modifier, size: Dp = 60.dp) {
    val colors = Gym.colors
    val share = state.share
    Box(
        modifier.size(size).drawBehind {
            val unit = this.size.width / 60
            val line = Stroke(3 * unit, cap = StrokeCap.Round)
            drawCircle(colors.line, 26 * unit, style = line)
            if (share > 0f) drawArc(colors.accentEdge, -90f, 360 * share, false, Offset(4 * unit, 4 * unit), Size(52 * unit, 52 * unit), style = line)
        },
        contentAlignment = Alignment.Center,
    ) { Icon(state.achievement.group.icon, size = size * 0.42f, color = if (state.earnedOn == null) colors.steel else colors.accentEdge) }
}
