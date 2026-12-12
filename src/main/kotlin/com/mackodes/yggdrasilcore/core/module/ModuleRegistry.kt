package com.mackodes.yggdrasilcore.core.module

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import java.util.logging.Logger

class ModuleRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val orderedModules = linkedMapOf<String, FeatureModule>()
    private val activeIds = linkedSetOf<String>()

    fun register(module: FeatureModule) {
        orderedModules[module.id] = module
    }

    fun enableAll() {
        orderedModules.values.forEach { module ->
            if (!configManager.isModuleEnabled(module.id)) {
                logger.info("Module '${module.id}' is disabled in config.yml")
                return@forEach
            }
            try {
                module.enable()
                activeIds.add(module.id)
                logger.info("Enabled module '${module.displayName}'")
            } catch (ex: Exception) {
                logger.severe("Failed to enable module '${module.id}': ${ex.message}")
            }
        }
    }

    fun reloadAll(): Int {
        var reloaded = 0
        orderedModules.values.forEach { module ->
            val shouldBeEnabled = configManager.isModuleEnabled(module.id)
            val isEnabled = module.id in activeIds
            when {
                shouldBeEnabled && isEnabled -> {
                    module.reload()
                    reloaded++
                }
                shouldBeEnabled && !isEnabled -> {
                    module.enable()
                    activeIds.add(module.id)
                    reloaded++
                }
                !shouldBeEnabled && isEnabled -> {
                    module.disable()
                    activeIds.remove(module.id)
                }
            }
        }
        return reloaded
    }

    fun disableAll() {
        orderedModules.values.reversed().forEach { module ->
            if (module.id in activeIds) {
                runCatching { module.disable() }
                    .onFailure { logger.severe("Error disabling module '${module.id}': ${it.message}") }
                activeIds.remove(module.id)
            }
        }
    }

    fun allModules(): List<FeatureModule> = orderedModules.values.toList()

    fun isActive(moduleId: String): Boolean = moduleId in activeIds
}
