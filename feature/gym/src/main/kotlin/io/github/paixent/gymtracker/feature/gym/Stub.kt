package io.github.paixent.gymtracker.feature.gym

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.paixent.gymtracker.core.gymengine.*

@Composable
internal fun GymCanvas(layout: GymLayout, style: RoomStyle, look: Look, accent: Int, training: Training?, music: Music?, mode: SceneMode, selectedId: Long?, modifier: Modifier, onEvent: (SceneEvent) -> Unit) = Box(modifier)

@Composable
internal fun FigurePreview(look: Look, modifier: Modifier) = Box(modifier)
