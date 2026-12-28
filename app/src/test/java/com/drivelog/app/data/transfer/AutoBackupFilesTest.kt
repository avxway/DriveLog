package com.drivelog.app.data.transfer

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoBackupFilesTest {

    @Test
    fun onlyTheOldestAutomaticBackupsAreOutdated() {
        val start = LocalDateTime.of(2025, 12, 29, 3, 5)
        val backups = List(7) { autoBackupName(start.plusDays(it.toLong())) }
        assertEquals("DriveLog auto 2025-12-29 0305.json", backups.first())
        val others = listOf(
            "DriveLog backup 2020-01-01.json",
            "DriveLog auto 2020-01-01 0000.json.bak",
            "My DriveLog auto 2020-01-01 0000.json",
            "DriveLog auto notes.json",
            "photo.jpg",
        )

        assertEquals(backups.take(2).toSet(), outdatedAutoBackups((backups + others).shuffled(), keep = 5))
        assertEquals(emptySet<String>(), outdatedAutoBackups(backups.take(5) + others, keep = 5))
    }

    @Test
    fun copiesOfTheSameMinuteCountToo() {
        val names = listOf("DriveLog auto 2025-12-29 0305 (1).json", "DriveLog auto 2025-12-29 0305.json")
        assertEquals(1, outdatedAutoBackups(names, keep = 1).size)
    }
}
