package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID

class BonusModifierServiceTest {
    @Test
    fun `aggregates additive bonuses from multiple providers and clamps negative floor`() {
        val service = BonusModifierService()
        val playerId = UUID.randomUUID()

        service.registerProvider("races") { _, type ->
            if (type == BonusType.POTION_DURATION) 0.15 else 0.0
        }
        service.registerProvider("relics") { _, type ->
            if (type == BonusType.POTION_DURATION) 0.10 else -1.5
        }

        assertEquals(0.25, service.totalAdditive(playerId, BonusType.POTION_DURATION), 1e-6)
        assertEquals(1.25, service.multiplier(playerId, BonusType.POTION_DURATION), 1e-6)
        assertEquals(0.0, service.multiplier(playerId, BonusType.VAULT_LUCK), 1e-6)

        service.unregisterProvider("relics")
        assertEquals(1.15, service.multiplier(playerId, BonusType.POTION_DURATION), 1e-6)
    }
}
