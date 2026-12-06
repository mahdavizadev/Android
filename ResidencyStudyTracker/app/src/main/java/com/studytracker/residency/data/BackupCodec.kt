package com.studytracker.residency.data

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Segment
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Thrown by [BackupCodec.decode] when a backup cannot be used. The message is user-readable. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Backup file layout (format "residency-study-tracker-backup", version 1):
 * the table rows of the config and the log, as JSON.
 */
@Serializable
data class BackupFile(
    val format: String = BackupCodec.FORMAT,
    val version: Int = BackupCodec.VERSION,
    val config: ConfigRows,
    val log: LogRows
)

data class DecodedBackup(val config: PlanConfig, val log: List<DayLog>)

object BackupCodec {
    const val FORMAT = "residency-study-tracker-backup"
    const val VERSION = 1

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * [segments] are the segments to write (normally only manual overrides; an empty list means
     * "auto-built"). The default writes whatever the config holds.
     */
    fun encode(config: PlanConfig, log: List<DayLog>, segments: List<Segment> = config.segments): String =
        encodeFile(toFile(config, log, segments))

    internal fun toFile(config: PlanConfig, log: List<DayLog>, segments: List<Segment> = config.segments): BackupFile =
        BackupFile(config = config.toRows(segments), log = log.toLogRows())

    internal fun encodeFile(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** Parses and validates [text]. Nothing is returned unless the whole file is usable. */
    fun decode(text: String): DecodedBackup {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw BackupException("This is not a valid backup file.", e)
        }
        if (file.format != FORMAT) fail("This file is not a Residency Study Tracker backup.")
        if (file.version > VERSION) {
            fail("This backup was made by a newer version of the app (format ${file.version}). Update the app first.")
        }
        if (file.version < 1) fail("Unsupported backup format version ${file.version}.")

        val config = try {
            file.config.toConfig()
        } catch (e: RuntimeException) {
            throw BackupException("The backup contains invalid data (${e.message}).", e)
        }
        validateConfig(config)

        val dayDates = file.log.days.map { it.date }
        if (dayDates.distinct().size != dayDates.size) fail("The backup log lists the same day twice.")
        val known = dayDates.toSet()
        if (file.log.entries.any { it.date !in known }) fail("The backup log has pages for a day that does not exist.")
        if (file.log.entries.any { it.pages < 0 }) fail("The backup log has negative page counts.")
        if (file.log.days.any { (it.anki ?: 0) < 0 }) fail("The backup log has a negative Anki count.")

        val log = try {
            logFromRows(file.log.days, file.log.entries)
        } catch (e: RuntimeException) {
            throw BackupException("The backup log contains invalid data (${e.message}).", e)
        }
        return DecodedBackup(config, log)
    }

    private fun fail(message: String): Nothing = throw BackupException(message)

    private fun validateConfig(c: PlanConfig) {
        val s = c.settings
        if (s.hoursPerDay <= 0.0 || s.hoursPerDay > 24.0) fail("Hours per day is out of range.")
        if (s.blockMinutes <= 0) fail("Block length must be positive.")
        if (s.groupOrder.isEmpty() || s.groupOrder.distinct().size != s.groupOrder.size) {
            fail("The group order is invalid.")
        }
        if (c.groups.map { it.id }.distinct().size != c.groups.size) fail("A group appears twice.")
        if (c.groups.any { it.total < 0 || it.baselinePace < 0 }) fail("A group has negative numbers.")
        if (c.rounds.isEmpty()) fail("The backup has no rounds.")
        if (c.rounds.map { it.id }.distinct().size != c.rounds.size) fail("A round id appears twice.")
        if (c.rounds.any { it.end.isBefore(it.start) }) fail("A round ends before it starts.")
        if (c.rounds.none { it.id == s.paceRoundId }) fail("The pace round does not exist.")
        if (c.exams.map { it.id }.distinct().size != c.exams.size) fail("An exam id appears twice.")
        val roundIds = c.rounds.map { it.id }.toSet()
        if (c.exams.any { it.roundId !in roundIds }) fail("An exam belongs to a round that does not exist.")
        if (c.segments.any { it.fromDay < 1 || it.toDay < it.fromDay }) fail("A segment has invalid days.")
        if (c.subjects.map { it.name }.distinct().size != c.subjects.size) fail("A subject appears twice.")
        if (c.subjects.any { (it.pages ?: 0) < 0 }) fail("A subject has negative pages.")
    }
}
