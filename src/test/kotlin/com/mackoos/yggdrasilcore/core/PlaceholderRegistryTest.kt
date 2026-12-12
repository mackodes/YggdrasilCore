package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.hooks.PlaceholderRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlaceholderRegistryTest {
    @Test
    fun `resolves exact and prefixed placeholders case-insensitively`() {
        val registry = PlaceholderRegistry()
        registry.register("race") { _, param ->
            when (param) {
                "" -> "einjar_born"
                "name" -> "Einjar-Born"
                else -> null
            }
        }
        registry.register("pity") { _, vault -> "pity:$vault" }

        assertEquals("einjar_born", registry.resolve(null, "race"))
        assertEquals("Einjar-Born", registry.resolve(null, "RACE_NAME"))
        assertEquals("pity:odins_mythic", registry.resolve(null, "pity_odins_mythic"))
        assertNull(registry.resolve(null, "unknown_key"))
    }
}
