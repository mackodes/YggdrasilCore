package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mackodes.yggdrasilcore.core.module.ModuleRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.logging.Logger

class ModuleRegistryTest {
    private val logger = Logger.getLogger("ModuleRegistryTest")

    private class FakeModule(override val id: String) : FeatureModule {
        override val displayName: String = id
        var enables = 0
        var reloads = 0
        var disables = 0

        override fun enable() {
            enables++
        }

        override fun reload() {
            reloads++
        }

        override fun disable() {
            disables++
        }
    }

    @Test
    fun `toggles module lifecycle transitions on enable, reload, and disable`(@TempDir tempDir: File) {
        val initialYaml = """
            modules:
              races: true
              bosses: false
        """.trimIndent()

        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { name ->
                if (name == ConfigManager.CORE_CONFIG) {
                    ByteArrayInputStream(initialYaml.toByteArray(StandardCharsets.UTF_8))
                } else {
                    null
                }
            },
            logger = logger,
        )
        configManager.load(ConfigManager.CORE_CONFIG)

        val races = FakeModule("races")
        val bosses = FakeModule("bosses")
        val registry = ModuleRegistry(configManager, logger)
        registry.register(races)
        registry.register(bosses)

        registry.enableAll()
        assertTrue(registry.isActive("races"))
        assertFalse(registry.isActive("bosses"))
        assertEquals(1, races.enables)
        assertEquals(0, bosses.enables)

        File(tempDir, ConfigManager.CORE_CONFIG).writeText(
            """
            modules:
              races: false
              bosses: true
            """.trimIndent(),
            StandardCharsets.UTF_8,
        )
        configManager.reloadAll()

        val reloadedCount = registry.reloadAll()
        assertEquals(1, reloadedCount)
        assertFalse(registry.isActive("races"))
        assertTrue(registry.isActive("bosses"))
        assertEquals(1, races.disables)
        assertEquals(1, bosses.enables)

        registry.disableAll()
        assertFalse(registry.isActive("bosses"))
        assertEquals(1, bosses.disables)
    }
}
