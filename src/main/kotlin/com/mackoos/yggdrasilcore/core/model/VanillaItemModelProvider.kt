package com.mackodes.yggdrasilcore.core.model

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import net.kyori.adventure.key.Key

data class ItemVisualSpec(
    val itemModel: String? = null,
    val customModelData: Int? = null,
    val glint: Boolean? = null,
)

class VanillaItemModelProvider(
    private val configManager: ConfigManager,
) {
    fun apply(builder: DataItemBuilder, spec: ItemVisualSpec): DataItemBuilder {
        val defaultNamespace = configManager.coreConfig().getString("visuals.namespace", "yggdrasilcore")
            ?: "yggdrasilcore"
        val allowCmdFallback = configManager.coreConfig()
            .getBoolean("visuals.enable-custom-model-data-fallback", true)

        spec.itemModel?.takeIf { it.isNotBlank() }?.let { raw ->
            val resolvedKey = if (':' in raw) Key.key(raw) else Key.key(defaultNamespace, raw)
            builder.itemModel(resolvedKey)
        }

        if (allowCmdFallback) {
            spec.customModelData?.takeIf { it > 0 }?.let { cmd ->
                builder.customModelData(cmd)
            }
        }

        spec.glint?.let { builder.glint(it) }
        return builder
    }
}
