package com.mackodes.yggdrasilcore.core.module

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.persistence.PersistentDataType

class BossEntityTag(
    private val keys: PluginKeys,
) {
    fun customBossId(entity: Entity): String? =
        entity.persistentDataContainer.get(keys.bossId, PersistentDataType.STRING)

    fun isColossalOrBoss(entity: Entity): Boolean =
        customBossId(entity) != null || entity.type in COLOSSAL_VANILLA_TYPES

    companion object {
        private val COLOSSAL_VANILLA_TYPES = setOf(
            EntityType.ENDER_DRAGON,
            EntityType.WITHER,
            EntityType.WARDEN,
            EntityType.ELDER_GUARDIAN,
            EntityType.RAVAGER,
        )
    }
}
