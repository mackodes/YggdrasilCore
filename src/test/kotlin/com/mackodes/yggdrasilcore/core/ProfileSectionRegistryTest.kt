package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import io.mockk.mockk
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProfileSectionRegistryTest {
    @Test
    fun `collects ordered profile sections with spacing and supports unregister`() {
        val registry = ProfileSectionRegistry()
        val player = mockk<Player>(relaxed = true)

        registry.register("runic") { listOf("Runes: 2/3") }
        registry.register("empty") { emptyList() }
        registry.register("vaults") { listOf("Vault Pity: 4/10") }

        assertEquals(
            listOf("Runes: 2/3", "", "Vault Pity: 4/10"),
            registry.collect(player),
        )

        registry.unregister("runic")
        assertEquals(listOf("Vault Pity: 4/10"), registry.collect(player))
    }
}
