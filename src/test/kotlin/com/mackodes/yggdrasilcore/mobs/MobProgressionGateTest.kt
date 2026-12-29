package com.mackodes.yggdrasilcore.mobs

import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MobProgressionGateTest {
    private val defaults = ProgressionSettings()

    @Test
    fun `overworld spawn safe zone checks horizontal radius and ignores other dimensions`() {
        assertTrue(
            MobProgressionGate.isInOverworldSpawnSafeZone(
                World.Environment.NORMAL, x = 150.0, z = 150.0, spawnX = 0.0, spawnZ = 0.0, settings = defaults,
            ),
        )
        assertFalse(
            MobProgressionGate.isInOverworldSpawnSafeZone(
                World.Environment.NORMAL, x = 300.0, z = 0.0, spawnX = 0.0, spawnZ = 0.0, settings = defaults,
            ),
        )
        assertFalse(
            MobProgressionGate.isInOverworldSpawnSafeZone(
                World.Environment.NETHER, x = 10.0, z = 10.0, spawnX = 0.0, spawnZ = 0.0, settings = defaults,
            ),
        )
        assertFalse(
            MobProgressionGate.isInOverworldSpawnSafeZone(
                World.Environment.THE_END, x = 10.0, z = 10.0, spawnX = 0.0, spawnZ = 0.0, settings = defaults,
            ),
        )

        val disabled = defaults.copy(spawnSafeRadiusBlocks = 0.0)
        assertFalse(
            MobProgressionGate.isInOverworldSpawnSafeZone(
                World.Environment.NORMAL, x = 0.0, z = 0.0, spawnX = 0.0, spawnZ = 0.0, settings = disabled,
            ),
        )
    }

    @Test
    fun `clamps hostile levels only inside spawn safe zone`() {
        assertEquals(12, MobProgressionGate.clampHostileLevel(42, inSafeZone = true, settings = defaults))
        assertEquals(7, MobProgressionGate.clampHostileLevel(7, inSafeZone = true, settings = defaults))
        assertEquals(42, MobProgressionGate.clampHostileLevel(42, inSafeZone = false, settings = defaults))
        assertEquals(
            42,
            MobProgressionGate.clampHostileLevel(42, inSafeZone = true, settings = defaults.copy(spawnSafeMaxHostileLevel = 0)),
        )
    }

    @Test
    fun `resolves capped level ranges without pinning every mob to one level`() {
        assertEquals(1 to 20, MobProgressionGate.resolveCappedRange(1, 20, 20))
        assertEquals(1 to 12, MobProgressionGate.resolveCappedRange(1, 20, 12))
        assertEquals(15 to 20, MobProgressionGate.resolveCappedRange(15, 40, 20))
        assertEquals(1 to 12, MobProgressionGate.resolveCappedRange(15, 40, 12))
        assertEquals(15 to 40, MobProgressionGate.resolveCappedRange(15, 40, 40))
        assertEquals(35 to 40, MobProgressionGate.resolveCappedRange(35, 60, 40))
        assertEquals(1 to 12, MobProgressionGate.resolveCappedRange(75, 100, 12))
        assertEquals(1 to 20, MobProgressionGate.resolveCappedRange(75, 100, 20))
        assertEquals(15 to 40, MobProgressionGate.resolveCappedRange(75, 100, 40))
        assertEquals(75 to 100, MobProgressionGate.resolveCappedRange(75, 100, 0))
        assertEquals(75 to 100, MobProgressionGate.resolveCappedRange(75, 100, 100))
    }

    @Test
    fun `resolves miniboss unlock and level limits by highest nearby bloodline tier`() {
        val tier1 = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, 1, 100, defaults)
        assertEquals(MinibossSpawnLimits(15, 20), tier1)

        val tier2 = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, 2, 100, defaults)
        assertEquals(MinibossSpawnLimits(35, 40), tier2)

        val tier3 = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, 3, 100, defaults)
        assertEquals(MinibossSpawnLimits(100, 100), tier3)

        val master = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, 4, 100, defaults)
        assertEquals(MinibossSpawnLimits(100, 100), master)

        val lowerServerCap = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, 1, 10, defaults)
        assertEquals(MinibossSpawnLimits(10, 10), lowerServerCap)

        val noPlayers = MobProgressionGate.resolveMinibossLimits(World.Environment.NORMAL, null, 100, defaults)
        assertEquals(MinibossSpawnLimits(100, 100), noPlayers)
    }

    @Test
    fun `exempts nether and end by default and honors toggle overrides`() {
        assertEquals(
            MinibossSpawnLimits(100, 100),
            MobProgressionGate.resolveMinibossLimits(World.Environment.NETHER, 1, 100, defaults),
        )
        assertEquals(
            MinibossSpawnLimits(100, 100),
            MobProgressionGate.resolveMinibossLimits(World.Environment.THE_END, 1, 100, defaults),
        )
        assertEquals(
            MinibossSpawnLimits(15, 20),
            MobProgressionGate.resolveMinibossLimits(
                World.Environment.NETHER, 1, 100, defaults.copy(applyInNetherAndEnd = true),
            ),
        )
        assertEquals(
            MinibossSpawnLimits(100, 100),
            MobProgressionGate.resolveMinibossLimits(
                World.Environment.NORMAL, 1, 100, defaults.copy(tierAwareSpawning = false),
            ),
        )
    }
}
