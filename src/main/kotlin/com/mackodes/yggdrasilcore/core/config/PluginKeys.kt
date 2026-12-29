package com.mackodes.yggdrasilcore.core.config

import org.bukkit.NamespacedKey
import org.bukkit.plugin.Plugin

class PluginKeys(plugin: Plugin) {
    val artifactId = NamespacedKey(plugin, "artifact_id")
    val weaponId = NamespacedKey(plugin, "weapon_id")
    val weaponArrowId = NamespacedKey(plugin, "weapon_arrow_id")
    val uniqueInstanceId = NamespacedKey(plugin, "unique_uid")
    val runes = NamespacedKey(plugin, "runes")
    val runestoneId = NamespacedKey(plugin, "runestone_id")
    val runestoneTier = NamespacedKey(plugin, "runestone_tier")
    val vaultKeyTier = NamespacedKey(plugin, "vault_key_tier")
    val vaultMaterial = NamespacedKey(plugin, "vault_material")
    val rebirthDraught = NamespacedKey(plugin, "rebirth_draught")
    val raceUpgradeRune = NamespacedKey(plugin, "race_upgrade_rune")
    val raceTier3Rune = NamespacedKey(plugin, "race_tier3_rune")
    val raceMasterRune = NamespacedKey(plugin, "race_master_rune")
    val raceRuneShard = NamespacedKey(plugin, "race_rune_shard")
    val talismanId = NamespacedKey(plugin, "talisman_id")
    val armorId = NamespacedKey(plugin, "armor_id")
    val armorSetId = NamespacedKey(plugin, "armor_set_id")
    val bossId = NamespacedKey(plugin, "boss_id")
    val bossInstanceId = NamespacedKey(plugin, "boss_instance_id")
    val bossRigOwner = NamespacedKey(plugin, "boss_rig_owner")
    val bossPurgeEpoch = NamespacedKey(plugin, "boss_purge_epoch")
    val bossSpawnEpoch = NamespacedKey(plugin, "boss_spawn_epoch")
    val bossPhase = NamespacedKey(plugin, "boss_phase")
    val bossPeakRaiders = NamespacedKey(plugin, "boss_peak_raiders")
    val bossDamageMult = NamespacedKey(plugin, "boss_damage_mult")
    val bossIncomingScale = NamespacedKey(plugin, "boss_incoming_scale")
    val bossContributions = NamespacedKey(plugin, "boss_contributions")
    val norseMobId = NamespacedKey(plugin, "norse_mob_id")
    val norseMobEnraged = NamespacedKey(plugin, "norse_mob_enraged")
    val norseMobProjectileSkill = NamespacedKey(plugin, "norse_mob_proj_skill")
    val norseMobProjectileDamage = NamespacedKey(plugin, "norse_mob_proj_dmg")
    val mobLevel = NamespacedKey(plugin, "mob_level")
    val artifactSummonOwner = NamespacedKey(plugin, "artifact_summon_owner")
    val raceSummonOwner = NamespacedKey(plugin, "race_summon_owner")
    val raceOverheadOwner = NamespacedKey(plugin, "race_overhead_owner")
    val artifactBoltArmorPierce = NamespacedKey(plugin, "artifact_armor_pierce")

    fun custom(key: String): NamespacedKey = NamespacedKey(namespace, key)

    private val namespace: String = plugin.name.lowercase()
}
