package io.github.paixent.gymtracker.core.data.repository

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.paixent.gymtracker.core.data.SettingsRepository
import io.github.paixent.gymtracker.core.data.decodeSettings
import io.github.paixent.gymtracker.core.data.encodeSettings
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppSettings
import io.github.paixent.gymtracker.core.model.AppStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.io.File
import java.io.IOException
import java.time.LocalDate

internal class DataStoreSettingsRepository(
    directory: File,
    /** Entsteht wie [store] erst bei Bedarf, damit [startDesign] vor dem ersten Bild nichts anderes lädt. */
    goals: Lazy<RoomWeeklyGoalRepository>,
    scope: CoroutineScope,
    private val today: () -> LocalDate = LocalDate::now,
) : SettingsRepository {
    private val goals by goals
    private val store by lazy {
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { File(directory, "settings.preferences_pb") },
        )
    }

    /** Kopie des Aussehens als eine Zeile Text, etwa „364F29 DUNKEL KLASSISCH“. Früher fehlte der Stil. */
    private val startDesignFile = File(directory, "start-design")

    override val settings: Flow<AppSettings> by lazy {
        store.data
            .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
            .map(::read)
            .distinctUntilChanged()
            // Holt die Kopie nach, falls die App zwischen beiden Schreibvorgängen beendet wurde.
            .onEach { copyDesign(it.design) }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun update(change: (AppSettings) -> AppSettings): AppSettings = read(
        store.edit { preferences ->
            val before = read(preferences)
            val after = change(before)
            if (after.weeklyGoal != before.weeklyGoal) goals.change(before.weeklyGoal, after.weeklyGoal, today())
            preferences[KEY] = encodeSettings(after).toString()
            copyDesign(after.design)
        },
    )

    /**
     * Ersetzt die Einstellungen beim Einspielen einer Sicherung, ohne die Wochenziele anzufassen. [writeData] läuft
     * davor im selben Schritt; schlägt es fehl, bleiben auch die Einstellungen.
     */
    suspend fun replace(settings: (AppSettings) -> AppSettings, writeData: suspend () -> Unit) {
        store.edit { preferences ->
            val after = settings(read(preferences))
            writeData()
            preferences[KEY] = encodeSettings(after).toString()
            copyDesign(after.design)
        }
    }

    override fun startDesign(): AppDesign = try {
        val parts = startDesignFile.readText().split(' ')
        AppDesign(parts[0].toInt(16), AppBackground.valueOf(parts[1]), AppStyle.entries.find { it.name == parts.getOrNull(2) } ?: AppStyle.KLASSISCH)
    } catch (_: IOException) {
        AppDesign()
    } catch (_: IllegalArgumentException) {
        AppDesign()
    } catch (_: IndexOutOfBoundsException) {
        AppDesign()
    }

    private fun read(preferences: Preferences): AppSettings = preferences[KEY]?.let(::decodeSettings) ?: AppSettings()

    @Synchronized
    private fun copyDesign(design: AppDesign) {
        val text = "%06X %s %s".format(design.color, design.background, design.style)
        try {
            if (startDesignFile.exists() && startDesignFile.readText() == text) return
            val temporary = File(startDesignFile.path + ".tmp")
            temporary.writeText(text)
            temporary.renameTo(startDesignFile)
        } catch (_: IOException) {
            // Etwa bei vollem Speicher. Schlimmstenfalls hat das erste Bild die alten Farben.
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("settings")
    }
}
