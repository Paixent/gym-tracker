package io.github.paixent.gymtracker.core.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Wandelt Zeilen im Hintergrund um. Room meldet jede Änderung an einer Tabelle, auch wenn die beobachteten
 * Zeilen gleich geblieben sind; solche Meldungen fallen hier weg.
 */
internal fun <R, D> Flow<R>.toDomain(transform: suspend (R) -> D): Flow<D> =
    map(transform).distinctUntilChanged().flowOn(Dispatchers.Default)
