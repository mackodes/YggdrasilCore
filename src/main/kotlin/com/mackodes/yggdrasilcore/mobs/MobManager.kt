package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Equippable
import net.kyori.adventure.key.Key
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.ceil

class ActiveNorseMob(
    val definition: NorseMobDefinition,
    val entity: LivingEntity,
    val level: Int,
) {
    val startDelay = System.currentTimeMillis() + 2500L
    var nextPrimarySkillMillis: Long = startDelay
    var nextSecondarySkillMillis: Long = startDelay + 2000L
    var globalSkillLockUntilMillis: Long = startDelay
    var nextPassiveHitMillis: Long = 0L
    var enraged: Boolean = false
    var pendingPostDamageUpdate: Boolean = false
    var lastCombatMillis: Long = System.currentTimeMillis()
    var nextAntiCheeseCounterMillis: Long = 0L
}

class MobManager(
    private val plugin: Plugin,
    private val registry: MobRegistry,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val itemModelProvider: VanillaItemModelProvider? = null,
) {
    private val activeElites = ConcurrentHashMap<UUID, ActiveNorseMob>()
    private val skillExecutor = NorseMobSkillExecutor(plugin, registry, keys) { elite ->
        refreshNameplate(elite)
    }
    private val antiCheese = MobAntiCheese(keys)
    private var tickTask: BukkitTask? = null

    fun start() {
        startTicker()
    }

    fun reload() {
        startTicker()
        activeElites.values.forEach { elite ->
            if (elite.entity.isValid && !elite.entity.isDead) {
                refreshNameplate(elite)
            }
        }
    }

    fun stop() {
        tickTask?.cancel()
        tickTask = null
        activeElites.clear()
    }

    fun activeEliteCount(): Int = activeElites.size

    fun getActiveElite(entityId: UUID): ActiveNorseMob? = activeElites[entityId]

    fun getOrTrackElite(entity: LivingEntity): ActiveNorseMob? {
        activeElites[entity.uniqueId]?.let { return it }
        if (!entity.isValid || entity.isDead) return null
        val pdc = entity.persistentDataContainer
        val id = pdc.get(keys.norseMobId, PersistentDataType.STRING) ?: return null
        val def = registry.get(id) ?: return null
        val level = pdc.get(keys.mobLevel, PersistentDataType.INTEGER) ?: registry.settings.minLevel
        val wasEnraged = pdc.has(keys.norseMobEnraged, PersistentDataType.BYTE)
        val active = ActiveNorseMob(def, entity, level).apply {
            enraged = wasEnraged
        }
        return activeElites.putIfAbsent(entity.uniqueId, active) ?: active
    }

    fun countElitesInChunk(worldId: UUID, chunkX: Int, chunkZ: Int): Int {
        var count = 0
        for (mob in activeElites.values) {
            val e = mob.entity
            if (!e.isValid || e.isDead) continue
            if (e.world.uid == worldId && (e.location.blockX shr 4) == chunkX && (e.location.blockZ shr 4) == chunkZ) {
                count++
            }
        }
        return count
    }

    fun setDifficulty(presetId: String): DifficultyPreset? {
        val oldPreset = registry.activePreset()
        val newPreset = registry.setDifficulty(presetId) ?: return null

        if (registry.settings.announceRangeChange && newPreset.id != oldPreset.id) {
            val increased = newPreset.order > oldPreset.order ||
                MobScalingFormula.isDifficultyIncrease(oldPreset.minLevel, oldPreset.maxLevel, newPreset.minLevel, newPreset.maxLevel)
            if (increased) {
                Bukkit.broadcast(
                    messages.prefixed(
                        "mobs.difficulty-increased-broadcast",
                        MessageService.placeholder("difficulty", newPreset.plainName),
                        MessageService.placeholder("subtitle", newPreset.subtitle),
                        MessageService.placeholder("min", newPreset.minLevel.toString()),
                        MessageService.placeholder("max", newPreset.maxLevel.toString()),
                    ),
                )
                val isFinalTier = newPreset.order >= (registry.allPresets().maxOfOrNull { it.order } ?: newPreset.order)
                val sound = if (isFinalTier) Sound.ENTITY_WITHER_SPAWN else Sound.ENTITY_WITHER_AMBIENT
                val volume = if (isFinalTier) 0.7f else 0.9f
                val pitch = if (isFinalTier) 0.75f else 0.7f
                plugin.server.onlinePlayers.forEach { player ->
                    messages.title(
                        player,
                        messages.raw("mobs.difficulty-increased-title"),
                        messages.raw("mobs.difficulty-increased-subtitle"),
                        Duration.ofMillis(350),
                        Duration.ofMillis(2600),
                        Duration.ofMillis(500),
                        MessageService.placeholder("difficulty", newPreset.plainName),
                        MessageService.placeholder("subtitle", newPreset.subtitle),
                        MessageService.placeholder("min", newPreset.minLevel.toString()),
                        MessageService.placeholder("max", newPreset.maxLevel.toString()),
                    )
                    player.playSound(player.location, sound, volume, pitch)
                }
            } else {
                Bukkit.broadcast(
                    messages.prefixed(
                        "mobs.difficulty-changed-broadcast",
                        MessageService.placeholder("difficulty", newPreset.plainName),
                        MessageService.placeholder("subtitle", newPreset.subtitle),
                        MessageService.placeholder("min", newPreset.minLevel.toString()),
                        MessageService.placeholder("max", newPreset.maxLevel.toString()),
                    ),
                )
            }
        }
        return newPreset
    }

    fun setScalingEnabled(enabled: Boolean) {
        registry.setScalingEnabled(enabled)
    }

    fun clearAllElites(): Int {
        val snapshot = activeElites.values.toList()
        activeElites.clear()
        var removed = 0
        snapshot.forEach { mob ->
            if (mob.entity.isValid) {
                mob.entity.remove()
                removed++
            }
        }
        return removed
    }

    fun applyHostileScaling(entity: LivingEntity, level: Int) {
        val settings = registry.settings
        val hpMult = MobScalingFormula.healthMultiplier(level, settings)
        val dmgMult = MobScalingFormula.damageMultiplier(level, settings)
        val bonusArmor = MobScalingFormula.bonusArmor(level, settings)

        entity.getAttribute(Attribute.MAX_HEALTH)?.let { attr ->
            attr.baseValue = attr.baseValue * hpMult
            entity.health = attr.value
        }
        entity.getAttribute(Attribute.ATTACK_DAMAGE)?.let { attr ->
            attr.baseValue = attr.baseValue * dmgMult
        }
        if (bonusArmor > 0.0) {
            entity.getAttribute(Attribute.ARMOR)?.let { attr ->
                attr.baseValue = (attr.baseValue + bonusArmor).coerceAtMost(24.0)
            }
        }

        entity.persistentDataContainer.set(keys.mobLevel, PersistentDataType.INTEGER, level)

        if (settings.showHostileLevelTag && entity.customName() == null) {
            val typeName = formatEntityName(entity.type.name)
            entity.customName(messages.parse("<gray>[Lv.$level]</gray> <white>$typeName</white>"))
            entity.isCustomNameVisible = false
        }
    }

    fun spawnNorseElite(def: NorseMobDefinition, location: Location, level: Int): ActiveNorseMob? {
        val world = location.world ?: return null
        val spawned = world.spawnEntity(location, def.carrier) as? LivingEntity ?: return null
        val settings = registry.settings

        val hpMult = MobScalingFormula.healthMultiplier(level, settings)
        val dmgMult = MobScalingFormula.damageMultiplier(level, settings)
        val bonusArmor = MobScalingFormula.bonusArmor(level, settings)

        spawned.getAttribute(Attribute.MAX_HEALTH)?.let { attr ->
            attr.baseValue = def.baseHealth * hpMult
            spawned.health = attr.value
        }
        spawned.getAttribute(Attribute.ATTACK_DAMAGE)?.baseValue = def.baseDamage * dmgMult
        spawned.getAttribute(Attribute.ARMOR)?.baseValue = (def.baseArmor + bonusArmor).coerceAtMost(24.0)
        spawned.getAttribute(Attribute.ARMOR_TOUGHNESS)?.baseValue = def.baseArmorToughness
        spawned.getAttribute(Attribute.KNOCKBACK_RESISTANCE)?.baseValue = def.knockbackResistance
        spawned.getAttribute(Attribute.MOVEMENT_SPEED)?.baseValue = def.movementSpeed
        spawned.getAttribute(Attribute.SCALE)?.baseValue = def.scale
        if (settings.antiCheese.enabled) {
            spawned.getAttribute(Attribute.FOLLOW_RANGE)?.baseValue = settings.antiCheese.followRangeBlocks
        }

        spawned.equipment?.let { eq ->
            def.weapon?.let {
                eq.setItemInMainHand(buildMobWeapon(it, def))
                eq.setDropChance(EquipmentSlot.HAND, 0f)
            }
            def.helmet?.let {
                eq.setHelmet(buildMobArmor(it, EquipmentSlot.HEAD, def.equipmentAsset))
                eq.setDropChance(EquipmentSlot.HEAD, 0f)
            }
            def.chestplate?.let {
                eq.setChestplate(buildMobArmor(it, EquipmentSlot.CHEST, def.equipmentAsset))
                eq.setDropChance(EquipmentSlot.CHEST, 0f)
            }
            def.leggings?.let {
                eq.setLeggings(buildMobArmor(it, EquipmentSlot.LEGS, def.equipmentAsset))
                eq.setDropChance(EquipmentSlot.LEGS, 0f)
            }
            def.boots?.let {
                eq.setBoots(buildMobArmor(it, EquipmentSlot.FEET, def.equipmentAsset))
                eq.setDropChance(EquipmentSlot.FEET, 0f)
            }
        }

        val pdc = spawned.persistentDataContainer
        pdc.set(keys.norseMobId, PersistentDataType.STRING, def.id)
        pdc.set(keys.mobLevel, PersistentDataType.INTEGER, level)

        val active = ActiveNorseMob(def, spawned, level)
        refreshNameplate(active)
        activeElites[spawned.uniqueId] = active
        return active
    }

    private fun buildMobWeapon(material: Material, def: NorseMobDefinition): ItemStack {
        if (def.weaponModel == null && def.weaponCustomModelData == null) {
            return ItemStack.of(material)
        }
        val spec = ItemVisualSpec(
            itemModel = def.weaponModel,
            customModelData = def.weaponCustomModelData,
            glint = false,
        )
        return itemModelProvider?.apply(DataItemBuilder(material), spec)?.build() ?: ItemStack.of(material)
    }

    private fun buildMobArmor(material: Material, slot: EquipmentSlot, equipmentAsset: String?): ItemStack {
        val stack = ItemStack.of(material)
        val asset = equipmentAsset ?: return stack
        val assetKey = if (':' in asset) Key.key(asset) else Key.key("yggdrasilcore", asset)
        stack.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(slot).assetId(assetKey).build())
        return stack
    }

    fun refreshNameplate(elite: ActiveNorseMob) {
        val entity = elite.entity
        if (!entity.isValid) return
        val prefix = if (elite.enraged) "<dark_red>☠ </dark_red>" else ""
        val text = if (registry.settings.showHealthInName) {
            val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
            val current = ceil(entity.health.coerceAtLeast(0.0)).toInt()
            val max = ceil(maxHp.coerceAtLeast(1.0)).toInt()
            "$prefix<gold>[Lv.${elite.level}]</gold> ${elite.definition.displayName} <gray>·</gray> <red>❤ $current/$max</red>"
        } else {
            "$prefix<gold>[Lv.${elite.level}]</gold> ${elite.definition.displayName}"
        }
        entity.customName(messages.parse(text))
        entity.isCustomNameVisible = true
    }

    fun schedulePostDamageUpdate(elite: ActiveNorseMob) {
        if (elite.pendingPostDamageUpdate) return
        elite.pendingPostDamageUpdate = true
        plugin.server.scheduler.runTask(plugin, Runnable {
            elite.pendingPostDamageUpdate = false
            val entity = elite.entity
            if (!entity.isValid || entity.isDead) return@Runnable
            val settings = registry.settings
            val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
            if (!elite.enraged && entity.health <= maxHp * settings.enrageHealthThreshold) {
                skillExecutor.triggerEnrage(elite, settings)
            } else {
                refreshNameplate(elite)
            }
        })
    }

    fun handleEliteOnHit(elite: ActiveNorseMob, victim: Player) {
        elite.lastCombatMillis = System.currentTimeMillis()
        skillExecutor.applyPassiveOnHit(elite, victim)
    }

    fun handleEliteDamagedByPlayer(elite: ActiveNorseMob, attacker: Player, distanceBlocks: Double): Double =
        antiCheese.handlePlayerDamage(elite, attacker, distanceBlocks, registry.settings)

    fun handleEliteDeath(entity: LivingEntity) {
        val elite = activeElites.remove(entity.uniqueId)
        val def = elite?.definition ?: run {
            val id = entity.persistentDataContainer.get(keys.norseMobId, PersistentDataType.STRING) ?: return
            registry.get(id) ?: return
        }
        val loc = entity.location
        val world = loc.world ?: return
        val rng = ThreadLocalRandom.current()

        val dropMult = registry.activePreset().dropChanceMultiplier
        def.drops.forEach { drop ->
            val effectiveChance = (drop.chance * dropMult).coerceAtMost(1.0)
            if (effectiveChance < 1.0 && rng.nextDouble() > effectiveChance) return@forEach
            val amount = if (drop.max > drop.min) rng.nextInt(drop.min, drop.max + 1) else drop.min
            val stack = itemGrantRegistry.resolve(drop.item, amount) ?: return@forEach
            world.dropItemNaturally(loc, stack)
        }
    }

    private fun startTicker() {
        tickTask?.cancel()
        val interval = registry.settings.skillTickIntervalTicks
        tickTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickActiveElites() },
            interval,
            interval,
        )
    }

    private fun tickActiveElites() {
        if (activeElites.isEmpty()) return
        val now = System.currentTimeMillis()
        val settings = registry.settings
        val rng = ThreadLocalRandom.current()
        val iterator = activeElites.entries.iterator()

        while (iterator.hasNext()) {
            val (_, elite) = iterator.next()
            val entity = elite.entity
            if (!entity.isValid || entity.isDead) {
                iterator.remove()
                continue
            }

            elite.definition.ambientParticle?.let { particle ->
                entity.world.spawnParticle(particle, entity.location.add(0.0, 1.1, 0.0), 2, 0.35, 0.45, 0.35, 0.01)
            }

            val mob = entity as? Mob ?: continue
            val target = mob.target as? Player
            if (target == null || !isValidTarget(target) || target.world != entity.world) {
                antiCheese.tickOutOfCombatRegen(elite, now, settings) { refreshNameplate(it) }
                continue
            }

            elite.lastCombatMillis = now
            if (antiCheese.tryAntiPillar(elite, target, now, settings)) {
                elite.globalSkillLockUntilMillis = now + 1500L
                continue
            }

            if (elite.definition.skill == NorseMobSkill.TIDAL_PULL && entity.isInWater) {
                entity.addPotionEffect(PotionEffect(PotionEffectType.DOLPHINS_GRACE, 40, 0, true, false, false))
                entity.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 40, 0, true, false, false))
            }

            if (now < elite.globalSkillLockUntilMillis) continue

            val def = elite.definition
            val primaryReady = now >= elite.nextPrimarySkillMillis
            val secondaryReady = def.secondarySkill != NorseMobSkill.NONE && now >= elite.nextSecondarySkillMillis

            val trySecondaryFirst = secondaryReady && (!primaryReady || rng.nextBoolean())
            val firstChoice = if (trySecondaryFirst) def.secondarySkill else if (primaryReady) def.skill else NorseMobSkill.NONE
            val secondChoice = if (trySecondaryFirst) {
                if (primaryReady) def.skill else NorseMobSkill.NONE
            } else {
                if (secondaryReady) def.secondarySkill else NorseMobSkill.NONE
            }

            var castSkill = NorseMobSkill.NONE
            if (firstChoice != NorseMobSkill.NONE && skillExecutor.tryCastSkill(elite, firstChoice, target, settings)) {
                castSkill = firstChoice
            } else if (secondChoice != NorseMobSkill.NONE && skillExecutor.tryCastSkill(elite, secondChoice, target, settings)) {
                castSkill = secondChoice
            }

            if (castSkill != NorseMobSkill.NONE) {
                elite.globalSkillLockUntilMillis = now + settings.globalSkillLockMs
                if (castSkill == def.skill) {
                    elite.nextPrimarySkillMillis = now + MobScalingFormula.effectiveCooldownMillis(
                        def.skillCooldownSeconds,
                        elite.enraged,
                        settings,
                    )
                } else {
                    elite.nextSecondarySkillMillis = now + MobScalingFormula.effectiveCooldownMillis(
                        def.secondaryCooldownSeconds,
                        elite.enraged,
                        settings,
                    )
                }
            }
        }
    }

    private fun isValidTarget(player: Player): Boolean =
        player.isValid &&
            !player.isDead &&
            player.gameMode != GameMode.CREATIVE &&
            player.gameMode != GameMode.SPECTATOR

    private fun formatEntityName(enumName: String): String =
        enumName.lowercase().split('_').joinToString(" ") { part ->
            part.replaceFirstChar { it.uppercase() }
        }
}
