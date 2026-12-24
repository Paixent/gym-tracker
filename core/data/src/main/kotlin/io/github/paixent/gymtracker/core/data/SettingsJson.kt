package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.AppSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

internal fun encodeSettings(settings: AppSettings): JsonElement = json.encodeToJsonElement(AppSettings.serializer(), settings)

/** Lässt weg, was sich nicht lesen lässt, damit ein einzelner kaputter Wert nicht alle Einstellungen kostet. */
internal fun decodeSettings(element: JsonElement): AppSettings {
    if (element !is JsonObject) return AppSettings()
    fun decode(fields: Map<String, JsonElement>) = try {
        json.decodeFromJsonElement(AppSettings.serializer(), JsonObject(fields))
    } catch (_: IllegalArgumentException) {
        null
    }
    return decode(element)
        ?: decode(element.filter { (key, value) -> decode(mapOf(key to value)) != null })
        ?: AppSettings()
}

internal fun decodeSettings(text: String): AppSettings = try {
    decodeSettings(json.parseToJsonElement(text))
} catch (_: SerializationException) {
    AppSettings()
}
