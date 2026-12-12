package com.mackodes.yggdrasilcore.core.config

import org.bukkit.configuration.file.YamlConfiguration
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.logging.Logger

class ConfigManager(
    private val dataFolder: File,
    private val resourceProvider: (String) -> InputStream?,
    private val logger: Logger,
) {
    private val configs = mutableMapOf<String, YamlConfiguration>()

    fun load(fileName: String): YamlConfiguration {
        if (!dataFolder.exists()) {
            dataFolder.mkdirs()
        }
        val target = File(dataFolder, fileName)
        if (!target.exists()) {
            resourceProvider(fileName)?.use { input ->
                target.parentFile?.mkdirs()
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: run {
                target.parentFile?.mkdirs()
                target.createNewFile()
            }
        }

        val loaded = YamlConfiguration.loadConfiguration(target)
        resourceProvider(fileName)?.use { input ->
            InputStreamReader(input, StandardCharsets.UTF_8).use { reader ->
                val defaults = YamlConfiguration.loadConfiguration(reader)
                loaded.setDefaults(defaults)
                loaded.options().copyDefaults(true)
            }
        }

        configs[fileName] = loaded
        return loaded
    }

    fun get(fileName: String): YamlConfiguration =
        configs[fileName] ?: load(fileName)

    fun reloadAll(): Map<String, YamlConfiguration> {
        val names = configs.keys.toList()
        names.forEach { fileName ->
            try {
                load(fileName)
            } catch (ex: Exception) {
                logger.severe("Failed to reload $fileName: ${ex.message}")
                throw ex
            }
        }
        return configs.toMap()
    }

    fun save(fileName: String) {
        val config = configs[fileName] ?: return
        val target = File(dataFolder, fileName)
        config.save(target)
    }

    fun coreConfig(): YamlConfiguration = get(CORE_CONFIG)

    fun messagesConfig(): YamlConfiguration = get(MESSAGES_CONFIG)

    fun isModuleEnabled(moduleId: String): Boolean =
        coreConfig().getBoolean("modules.$moduleId", true)

    companion object {
        const val CORE_CONFIG = "config.yml"
        const val MESSAGES_CONFIG = "messages.yml"
    }
}
