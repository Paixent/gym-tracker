package io.github.paixent.gymtracker.core.data.db

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Schreibt Zeitangaben in der Sicherung als ISO-Text. */
internal abstract class IsoSerializer<T>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor("gymtracker.$name", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): T {
        val text = decoder.decodeString()
        return try {
            parse(text)
        } catch (e: DateTimeException) {
            throw SerializationException("Keine gültige Zeitangabe: $text", e)
        }
    }
}

internal object InstantSerializer : IsoSerializer<Instant>("Instant", Instant::parse)

internal object LocalDateSerializer : IsoSerializer<LocalDate>("LocalDate", LocalDate::parse)

internal object LocalTimeSerializer : IsoSerializer<LocalTime>("LocalTime", LocalTime::parse)
