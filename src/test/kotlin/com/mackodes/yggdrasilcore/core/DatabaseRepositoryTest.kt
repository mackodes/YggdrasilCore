package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.database.DatabaseConfig
import com.mackodes.yggdrasilcore.core.database.DatabaseDialect
import com.mackodes.yggdrasilcore.core.database.DatabaseManager
import com.mackodes.yggdrasilcore.core.database.PlayerProfile
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.database.PlayerProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.UUID
import java.util.logging.Logger

class DatabaseRepositoryTest {
    private val logger = Logger.getLogger("DatabaseRepositoryTest")

    private fun sqliteConfig(dir: File) = DatabaseConfig(
        dialect = DatabaseDialect.SQLITE,
        sqliteFile = File(dir, "test.db"),
        host = "localhost",
        port = 3306,
        database = "test",
        username = "",
        password = "",
        poolSize = 1,
        useSsl = false,
        autosaveIntervalSeconds = 60L,
    )

    @Test
    fun `persists race, vault pity, and active cooldowns while pruning expired entries`(@TempDir tempDir: File) {
        val db = DatabaseManager(sqliteConfig(tempDir))
        try {
            db.migrate()
            val repo = PlayerProfileRepository(db)
            val uuid = UUID.randomUUID()
            val futureExpiry = System.currentTimeMillis() + 60_000L
            val expired = System.currentTimeMillis() - 10_000L

            val profile = PlayerProfile(uuid).apply {
                raceId = "valkyrie_sworn"
                lastRaceChangeEpochMs = 1_700_000_000_000L
                raceSuppressed = true
                setRaceTier("valkyrie_sworn", 3)
                setRaceTier("einjar_born", 4)
                setPity("odins_mythic", 14)
                setPity("jarls_runic", 3)
                cooldowns["mjolnir_throw"] = futureExpiry
                cooldowns["stale_skill"] = expired
            }

            repo.save(profile)
            val reloaded = repo.load(uuid)

            assertEquals("valkyrie_sworn", reloaded.raceId)
            assertEquals(1_700_000_000_000L, reloaded.lastRaceChangeEpochMs)
            assertTrue(reloaded.raceSuppressed)
            assertEquals(3, reloaded.getRaceTier("valkyrie_sworn"))
            assertEquals(4, reloaded.getRaceTier("einjar_born"))
            assertEquals(14, reloaded.getPity("odins_mythic"))
            assertEquals(3, reloaded.getPity("jarls_runic"))
            assertEquals(futureExpiry, reloaded.getCooldownExpiry("mjolnir_throw"))
            assertEquals(0L, reloaded.getCooldownExpiry("stale_skill"))

            reloaded.clearAllRaceTiers()
            repo.save(reloaded)
            val afterWipe = repo.load(uuid)
            assertEquals(1, afterWipe.getRaceTier("valkyrie_sworn"))
            assertEquals(1, afterWipe.getRaceTier("einjar_born"))
            assertTrue(afterWipe.raceTiers.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `cache flushes dirty updates synchronously on shutdown`(@TempDir tempDir: File) {
        val db = DatabaseManager(sqliteConfig(tempDir))
        val scope = CoroutineScope(SupervisorJob() + db.ioDispatcher)
        try {
            db.migrate()
            val repo = PlayerProfileRepository(db)
            val cache = PlayerProfileCache(repo, scope, logger)
            val uuid = UUID.randomUUID()

            cache.update(uuid) { profile ->
                profile.raceId = "skald_weaver"
                profile.incrementPity("hersirs_gilded")
            }
            cache.flushAllSync()

            assertNull(cache.get(uuid))
            val persisted = repo.load(uuid)
            assertEquals("skald_weaver", persisted.raceId)
            assertEquals(1, persisted.getPity("hersirs_gilded"))
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
