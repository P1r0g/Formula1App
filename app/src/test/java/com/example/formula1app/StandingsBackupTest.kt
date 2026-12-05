package com.example.formula1app

import com.example.formula1app.data.DriverStanding
import com.example.formula1app.data.StandingsBackup
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class StandingsBackupTest {
    private val driver = DriverStanding(
        driverId = "norris",
        position = null,
        points = 25.5,
        driverName = "Lando Norris",
        teamId = "mclaren",
        teamName = "McLaren"
    )

    @Test
    fun restoresStandingsAndCreationTimeFromJson() {
        val backup = StandingsBackup(standings = listOf(driver), createdAtMillis = 1_000L)

        val json = Json.encodeToString(StandingsBackup.serializer(), backup)
        val restored = Json.decodeFromString(StandingsBackup.serializer(), json)

        assertEquals(backup, restored)
    }

    @Test
    fun updatesStandingsWithoutChangingPreviousBackup() {
        val original = StandingsBackup(standings = listOf(driver), createdAtMillis = 1_000L)
        val updatedDriver = driver.copy(position = 1, points = 43.5)

        val updated = original.copy(standings = listOf(updatedDriver), createdAtMillis = 2_000L)

        assertEquals(listOf(updatedDriver), updated.standings)
        assertEquals(2_000L, updated.createdAtMillis)
        assertEquals(listOf(driver), original.standings)
        assertEquals(1_000L, original.createdAtMillis)
    }
}
