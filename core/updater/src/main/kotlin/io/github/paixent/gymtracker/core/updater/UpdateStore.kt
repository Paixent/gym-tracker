package io.github.paixent.gymtracker.core.updater

import kotlinx.serialization.Serializable

/** Was der [UpdateManager] über das Ende der App hinaus wissen muss. Zeiten in Millisekunden seit 1970. */
@Serializable
internal data class UpdateMemory(
    /** Letzte Suche, bei der GitHub geantwortet hat, egal was. */
    val lastCheckAt: Long? = null,
    val known: KnownAnswer? = null,
    /** Zeitpunkt, zu dem [known] zuletzt gestimmt hat. */
    val knownAt: Long? = null,
    val blockedUntil: Long? = null,
    val dismissedCode: Int? = null,
    val lastRunCode: Int? = null,
    val report: UpdateReport? = null,
    val permissionAskedAt: Long? = null,
)

internal interface UpdateStore {
    suspend fun load(): UpdateMemory

    suspend fun save(memory: UpdateMemory)
}
