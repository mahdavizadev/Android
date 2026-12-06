package com.studytracker.residency.data

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class BackupCodecTest {

    private val base = DefaultPlan.config().copy(
        exams = listOf(
            Exam(1, 1, LocalDate.of(2026, 2, 1), Institute.KAMRAN, "Core Medicine", 50, "test fixture")
        )
    )

    private val log = listOf(
        DayLog(LocalDate.of(2026, 1, 1), listOf(Entry("Core Medicine", 178)), null, 50, null, "sample"),
        DayLog(
            LocalDate.of(2026, 1, 2),
            listOf(Entry("Core Medicine", 64), Entry("Surgery", 114)),
            "Core Medicine rapid sheet", 50, null, ""
        ),
        DayLog(LocalDate.of(2026, 1, 13), emptyList(), "Surgery", 40, Mock(1, "62%"), "")
    )

    private fun validFile(): BackupFile = BackupCodec.toFile(base, log)

    private fun assertRejected(file: BackupFile) {
        try {
            BackupCodec.decode(BackupCodec.encodeFile(file))
            fail("The backup should have been rejected")
        } catch (e: BackupException) {
            assertTrue(e.message!!.isNotBlank())
        }
    }

    @Test
    fun backupRoundTripGivesTheSameConfigAndLog() {
        val decoded = BackupCodec.decode(BackupCodec.encode(base, log))
        assertEquals(base, decoded.config)
        assertEquals(log, decoded.log)
    }

    @Test
    fun roundTripKeepsExamTicksScoresOverridesAndSettings() {
        val c = base.copy(
            settings = base.settings.copy(
                reminder = LocalTime.of(21, 0),
                theme = ThemeMode.LIGHT,
                groupOrder = listOf(GroupId.C, GroupId.B, GroupId.A)
            ),
            segments = listOf(Segment(GroupId.C, 1, 11), Segment(GroupId.B, 12, 47), Segment(GroupId.A, 48, 53)),
            aliases = mapOf("core" to "Core Medicine"),
            exams = listOf(base.exams[0].copy(done = true, score = "71%")) + base.exams.drop(1)
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(c, log))
        assertEquals(c, decoded.config)
    }

    @Test
    fun emptySegmentsListMeansAutoBuiltAndIsPreserved() {
        val c = base.copy(segments = listOf(Segment(GroupId.A, 1, 6)))
        val decoded = BackupCodec.decode(BackupCodec.encode(c, log, segments = emptyList()))
        assertTrue(decoded.config.segments.isEmpty())
    }

    @Test
    fun emptyLogIsAccepted() {
        val decoded = BackupCodec.decode(BackupCodec.encode(base, emptyList()))
        assertTrue(decoded.log.isEmpty())
    }

    @Test
    fun fileCarriesFormatAndVersion() {
        val file = validFile()
        assertEquals(BackupCodec.FORMAT, file.format)
        assertEquals(1, file.version)
    }

    @Test
    fun garbageIsRejected() {
        for (text in listOf("", "not json", "{}", "[1,2,3]", "{\"format\": 5}")) {
            try {
                BackupCodec.decode(text)
                fail("Should reject: $text")
            } catch (e: BackupException) {
                assertTrue(e.message!!.isNotBlank())
            }
        }
    }

    @Test
    fun wrongFormatIsRejected() {
        assertRejected(validFile().copy(format = "something-else"))
    }

    @Test
    fun newerVersionIsRejected() {
        assertRejected(validFile().copy(version = 99))
    }

    @Test
    fun versionZeroIsRejected() {
        assertRejected(validFile().copy(version = 0))
    }

    @Test
    fun badDateIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(rounds = f.config.rounds.map { it.copy(startDate = "not-a-date") })))
    }

    @Test
    fun unknownGroupIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(subjects = f.config.subjects.map { it.copy(groupId = "Q") })))
    }

    @Test
    fun missingPaceRoundIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(settings = f.config.settings.copy(paceRoundId = 9))))
    }

    @Test
    fun duplicateExamIdIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(exams = listOf(f.config.exams[0], f.config.exams[0]))))
    }

    @Test
    fun examInUnknownRoundIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(exams = f.config.exams.map { it.copy(roundId = 77) })))
    }

    @Test
    fun logEntryForUnknownDayIsRejected() {
        val f = validFile()
        assertRejected(f.copy(log = f.log.copy(entries = f.log.entries + LogEntryEntity(0L, "2030-01-01", 0, "X", 1))))
    }

    @Test
    fun negativePagesAreRejected() {
        val f = validFile()
        assertRejected(f.copy(log = f.log.copy(entries = f.log.entries.map { it.copy(pages = -5) })))
    }

    @Test
    fun invalidHoursPerDayIsRejected() {
        val f = validFile()
        assertRejected(f.copy(config = f.config.copy(settings = f.config.settings.copy(hoursPerDay = 0.0))))
    }
}
