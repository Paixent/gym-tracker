package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.executeSQL
import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteException
import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.BackupException.Reason
import io.github.paixent.gymtracker.core.data.BackupExport
import io.github.paixent.gymtracker.core.data.BackupRepository
import io.github.paixent.gymtracker.core.data.BackupSummary
import io.github.paixent.gymtracker.core.data.backup.BackupFile
import io.github.paixent.gymtracker.core.data.backup.BackupTables
import io.github.paixent.gymtracker.core.data.backup.PHOTO_NAME
import io.github.paixent.gymtracker.core.data.backup.validate
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.GymItemRow
import io.github.paixent.gymtracker.core.data.decodeSettings
import io.github.paixent.gymtracker.core.data.encodeSettings
import io.github.paixent.gymtracker.core.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal class JsonBackupRepository(
    private val db: GymDatabase,
    private val settings: DataStoreSettingsRepository,
    private val photos: PhotoFolder,
    private val appVersion: String,
    private val now: () -> Instant = Instant::now,
) : BackupRepository {
    private val dao = db.backupDao()

    override suspend fun export(): BackupExport = withContext(Dispatchers.Default) {
        val tables = db.withReadTransaction { readTables() }
        val photoFiles = tables.exercises.mapNotNull { it.photoFile }.map(photos::file).filter { it.isFile }
        val file = BackupFile(
            backupVersion = BackupFile.VERSION,
            appVersion = appVersion,
            createdAt = now(),
            settings = encodeSettings(settings.settings.first().copy(backupFolder = null)),
            tables = tables,
        )
        Export(json.encodeToString(file).encodeToByteArray(), photoFiles)
    }

    private class Export(private val content: ByteArray, private val photos: List<File>) : BackupExport {
        override val extension = if (photos.isEmpty()) "json" else "zip"

        override suspend fun writeTo(output: OutputStream) = withContext(Dispatchers.IO) {
            if (photos.isEmpty()) {
                output.write(content)
                output.flush()
            } else {
                // Nicht schließen: Der Aufrufer muss die Datei vorher noch auf den Speicher zwingen können.
                val zip = ZipOutputStream(output)
                zip.putNextEntry(ZipEntry(JSON_ENTRY))
                zip.write(content)
                for (photo in photos) {
                    zip.putNextEntry(ZipEntry(PHOTO_PREFIX + photo.name))
                    photo.inputStream().use { it.copyTo(zip) }
                }
                zip.finish()
                zip.flush()
            }
        }
    }

    override suspend fun inspect(input: InputStream): BackupSummary =
        withParsed(input) { file, photoFiles -> file.summary(photoFiles.keys) }

    override suspend fun import(input: InputStream): BackupSummary = withParsed(input) { file, photoFiles ->
        val added = photoFiles.filterKeys { !photos.file(it).exists() }
        try {
            added.forEach { (name, source) -> photos.put(name, source) }
            val tables = file.tables.withoutMissingPhotos()
            settings.replace({ decodeSettings(file.settings).copy(backupFolder = it.backupFolder) }) {
                db.withWriteTransaction {
                    TABLES.forEach { executeSQL("DELETE FROM $it") }
                    writeTables(tables)
                    db.workoutDao().bumpRevision()
                }
            }
            photos.deleteAllExcept(tables.exercises.mapNotNull { it.photoFile }.toSet())
        } catch (e: Exception) {
            added.keys.forEach(photos::delete)
            throw if (e is SQLiteException) damaged(e) else e
        }
        file.summary(photoFiles.keys)
    }

    private fun BackupFile.summary(photoFiles: Set<String>) = BackupSummary(
        createdAt = createdAt,
        appVersion = appVersion,
        workouts = tables.workouts.size,
        missingPhotos = tables.exercises.count { it.photoFile != null && it.photoFile !in photoFiles },
    )

    private fun BackupTables.withoutMissingPhotos() = copy(
        exercises = exercises.map { if (it.photoFile != null && !photos.file(it.photoFile).isFile) it.copy(photoFile = null) else it },
    )

    /** Liest und prüft die ganze Datei. Fotos liegen so lange in einem Ordner daneben, bis [use] fertig ist. */
    private suspend fun <T> withParsed(input: InputStream, use: suspend (BackupFile, Map<String, File>) -> T): T =
        withContext(Dispatchers.IO) {
            val unpacked = photos.createTemporaryDirectory()
            try {
                val buffered = input.buffered()
                buffered.mark(ZIP_START.length)
                val isZip = ZIP_START.all { it.code == buffered.read() }
                buffered.reset()
                val content = if (isZip) unzip(buffered, unpacked) else readJson(buffered)
                use(parse(content), unpacked.listFiles().orEmpty().associateBy { it.name })
            } catch (e: IOException) {
                throw damaged(e)
            } finally {
                unpacked.deleteRecursively()
            }
        }

    private fun unzip(input: InputStream, photoDirectory: File): ByteArray {
        var content: ByteArray? = null
        val zip = ZipInputStream(input)
        while (true) {
            val entry = zip.nextEntry ?: break
            val photo = entry.name.removePrefix(PHOTO_PREFIX)
            when {
                entry.name == JSON_ENTRY -> content = readJson(zip)
                photo != entry.name && PHOTO_NAME.matches(photo) -> File(photoDirectory, photo).outputStream().use { zip.copyTo(it) }
            }
        }
        return content ?: throw notABackup()
    }

    /** Bricht bei fremden und riesigen Dateien ab, bevor sie den Speicher füllen. */
    private fun readJson(input: InputStream): ByteArray {
        val content = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (content.size() == 0 && buffer[0] != '{'.code.toByte()) throw notABackup()
            content.write(buffer, 0, count)
            if (content.size() > MAX_JSON_BYTES) throw notABackup()
        }
        if (content.size() == 0) throw notABackup()
        return content.toByteArray()
    }

    private fun parse(content: ByteArray): BackupFile = try {
        val root = json.parseToJsonElement(content.decodeToString()) as JsonObject
        val version = (root["backupVersion"] as? JsonPrimitive)?.intOrNull ?: throw notABackup()
        if (version > BackupFile.VERSION) {
            throw BackupException(
                Reason.NEWER_VERSION,
                "Diese Sicherung stammt von einer neueren Version der App. Aktualisiere zuerst die App und versuche es dann noch einmal.",
            )
        }
        json.decodeFromJsonElement(BackupFile.serializer(), root).also { it.tables.validate() }
    } catch (e: IllegalArgumentException) {
        // Auch SerializationException gehört dazu.
        throw damaged(e)
    }

    private suspend fun readTables() = BackupTables(
        exercises = dao.exercises(),
        plans = dao.plans(),
        planDays = dao.planDays(),
        planExercises = dao.planExercises(),
        places = dao.places(),
        workouts = dao.workouts(),
        workoutEntries = dao.workoutEntries(),
        workoutSets = dao.workoutSets(),
        sickPeriods = dao.sickPeriods(),
        bodyWeights = dao.bodyWeights(),
        supplements = dao.supplements(),
        intakeLogs = dao.intakeLogs(),
        intakeSnoozes = dao.intakeSnoozes(),
        coinEntries = dao.coinEntries(),
        gymItems = dao.gymItems(),
        lastGymItemId = dao.lastGymItemId(),
        gymState = dao.gymState(),
        achievements = dao.achievements(),
        weeklyGoals = dao.weeklyGoals(),
        activities = dao.activities(),
    )

    private suspend fun writeTables(tables: BackupTables) {
        dao.insertExercises(tables.exercises)
        dao.insertPlans(tables.plans)
        dao.insertPlanDays(tables.planDays)
        dao.insertPlanExercises(tables.planExercises)
        dao.insertPlaces(tables.places)
        dao.insertWorkouts(tables.workouts)
        dao.insertWorkoutEntries(tables.workoutEntries)
        dao.insertWorkoutSets(tables.workoutSets)
        dao.insertSickPeriods(tables.sickPeriods)
        dao.insertBodyWeights(tables.bodyWeights)
        dao.insertSupplements(tables.supplements)
        dao.insertIntakeLogs(tables.intakeLogs)
        dao.insertIntakeSnoozes(tables.intakeSnoozes)
        dao.insertCoinEntries(tables.coinEntries)
        dao.insertGymItems(tables.gymItems)
        if (tables.lastGymItemId > 0 && tables.gymItems.none { it.id == tables.lastGymItemId }) {
            // SQLite merkt sich die höchste Id, die je in der Tabelle stand.
            val soldItem = GymItemRow(tables.lastGymItemId, itemId = "", level = 1, cellX = null, cellY = null, rotation = 0)
            dao.insertGymItems(listOf(soldItem))
            db.gymDao().deleteItem(soldItem.id)
        }
        tables.gymState?.let { dao.insertGymState(it) }
        dao.insertAchievements(tables.achievements)
        dao.insertWeeklyGoals(tables.weeklyGoals)
        dao.insertActivities(tables.activities)
    }

    private companion object {
        const val JSON_ENTRY = "backup.json"
        const val PHOTO_PREFIX = "photos/"
        const val MAX_JSON_BYTES = 100 * 1024 * 1024
        const val ZIP_START = "PK\u0003\u0004"

        val json = Json { explicitNulls = false }

        /** Kinder vor Eltern, sonst löscht SQLite jede Kindzeile einzeln über den Fremdschlüssel. */
        val TABLES = listOf(
            "workout_sets", "workout_entries", "workouts", "places", "plan_exercises", "plan_days", "plans", "exercises", "sick_periods",
            "body_weights", "activities", "intake_logs", "intake_snoozes", "supplements", "coin_entries", "gym_items", "gym_state",
            "achievements", "weekly_goals",
        )

        fun notABackup() = BackupException(Reason.NOT_A_BACKUP, "Diese Datei ist keine Sicherung aus dem Gym-Tracker. Wähle eine andere aus.")

        fun damaged(cause: Exception) = BackupException(
            Reason.DAMAGED,
            "Diese Sicherung ist beschädigt oder unvollständig. Deine jetzigen Daten sind unverändert. Versuche es mit einer älteren.",
            cause,
        )
    }
}
