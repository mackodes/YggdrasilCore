package com.mackodes.yggdrasilcore.core

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.logging.Logger

class ConfigManagerTest {
    private val logger = Logger.getLogger("ConfigManagerTest")

    @Test
    fun `loads defaults and preserves user overrides on reload`(@TempDir tempDir: File) {
        val defaultYaml = """
            modules:
              races: true
              bosses: true
            visuals:
              namespace: yggdrasilcore
        """.trimIndent()

        val manager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { name ->
                if (name == ConfigManager.CORE_CONFIG) {
                    ByteArrayInputStream(defaultYaml.toByteArray(StandardCharsets.UTF_8))
                } else {
                    null
                }
            },
            logger = logger,
        )

        val initial = manager.load(ConfigManager.CORE_CONFIG)
        assertTrue(initial.getBoolean("modules.races"))
        assertEquals("yggdrasilcore", initial.getString("visuals.namespace"))

        File(tempDir, ConfigManager.CORE_CONFIG).writeText(
            """
            modules:
              races: false
            """.trimIndent(),
            StandardCharsets.UTF_8,
        )

        manager.reloadAll()
        assertFalse(manager.isModuleEnabled("races"))
        assertTrue(manager.isModuleEnabled("bosses"))
        assertEquals("yggdrasilcore", manager.coreConfig().getString("visuals.namespace"))
    }
}
