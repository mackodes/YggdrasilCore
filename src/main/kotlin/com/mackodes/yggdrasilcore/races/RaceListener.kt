package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuManager
import io.papermc.paper.event.player.PlayerTradeEvent
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.Tag
import org.bukkit.entity.Boat
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.enchantment.EnchantItemEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityPotionEffectEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.vehicle.VehicleMoveEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.attribute.Attribute
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

class RaceListener(
    private val plugin: Plugin,
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val skillService: RaceSkillService,
    private val menuManager: MenuManager,
    private val messages: MessageService,
    private val hooks: HookRegistry,
) : Listener {
    private val lightningDischargeCooldown = ConcurrentHashMap<UUID, Long>()
    private val boatBoostCooldown = ConcurrentHashMap<UUID, Long>()

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        raceManager.applyBaseModifiers(player)

        val settings = registry.settings.firstJoin
        if (settings.enabled && raceManager.getPlayerRaceId(player.uniqueId) == null) {
            plugin.server.scheduler.runTaskLater(
                plugin,
                Runnable {
                    if (!player.isOnline) return@Runnable
                    if (raceManager.getPlayerRaceId(player.uniqueId) != null) return@Runnable
                    menuManager.open(player, RaceSelectorMenu(registry, raceManager, messages, isRebirth = false))
                    messages.send(player, "races.prompt-first-join")
                },
                settings.openDelayTicks,
            )
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerRespawn(event: PlayerRespawnEvent) {
        val player = event.player
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (player.isOnline) {
                    raceManager.applyBaseModifiers(player)
                }
            },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        raceManager.clearTransientState(uuid)
        lightningDischargeCooldown.remove(uuid)
        boatBoostCooldown.remove(uuid)
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val attacker = resolvePlayerAttacker(event.damager)
        val isProjectile = event.damager is Projectile

        if (attacker != null) {
            val race = raceManager.getPlayerRace(attacker.uniqueId)
            if (race != null) {
                val weaponKind = classifyWeapon(attacker, event.damager, isProjectile)
                event.damage = RaceDamageCalculator.scaleOutgoingDamage(event.damage, race.combat, weaponKind)

                if (!isProjectile) {
                    if (race.combat.meleeFragilityHealthDelta != 0.0) {
                        raceManager.triggerMeleeFragility(attacker.uniqueId, race.combat.meleeFragilityDurationTicks)
                    }
                    applyMeleeOnHitEffects(attacker, event.entity as? LivingEntity, race)
                }
            }
        }

        val victim = event.entity as? Player
        if (victim != null && !isProjectile) {
            val victimRace = raceManager.getPlayerRace(victim.uniqueId)
            if (victimRace != null && victimRace.combat.meleeFragilityHealthDelta != 0.0) {
                raceManager.triggerMeleeFragility(victim.uniqueId, victimRace.combat.meleeFragilityDurationTicks)
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return

        val kind = classifyDamageCause(event)
        val inForest = kind == EnvironmentalDamageKind.FALL && isForestBiome(player.location.block.biome.key.key)
        val stormWard = kind == EnvironmentalDamageKind.LIGHTNING && raceManager.isStormWardActive(player.uniqueId)

        val scaled = RaceDamageCalculator.scaleIncomingDamage(
            baseDamage = event.damage,
            combat = race.combat,
            kind = kind,
            inForestBiome = inForest,
            stormWardActive = stormWard,
        )

        if (scaled <= 0.0 && kind == EnvironmentalDamageKind.FREEZE_WITHER_POISON) {
            event.isCancelled = true
            return
        }
        event.damage = scaled

        if (kind == EnvironmentalDamageKind.FALL &&
            race.combat.landingGustVelocity > 0.0 &&
            player.fallDistance >= race.combat.landingGustMinFall
        ) {
            val gustY = race.combat.landingGustVelocity
            plugin.server.scheduler.runTask(
                plugin,
                Runnable {
                    if (!player.isOnline || player.isDead) return@Runnable
                    val velocity = player.velocity.clone()
                    velocity.y = maxOf(velocity.y, gustY)
                    player.velocity = velocity
                    player.world.spawnParticle(Particle.GUST, player.location, 3, 0.25, 0.1, 0.25, 0.02)
                    player.world.playSound(player.location, Sound.ENTITY_BREEZE_JUMP, 0.7f, 1.2f)
                },
            )
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPotionEffect(event: EntityPotionEffectEvent) {
        val player = event.entity as? Player ?: return
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        if (!race.combat.immuneFreezeWitherPoison) return
        val type = event.newEffect?.type ?: return
        if (type == PotionEffectType.WITHER || type == PotionEffectType.POISON) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onEntityDeath(event: EntityDeathEvent) {
        val killer = event.entity.killer ?: return
        val race = raceManager.getPlayerRace(killer.uniqueId) ?: return

        if (race.utility.combatXpBonus > 0.0 && event.droppedExp > 0) {
            event.droppedExp = (event.droppedExp * (1.0 + race.utility.combatXpBonus)).toInt().coerceAtLeast(1)
        }

        if (race.combat.postKillSpeedTicks > 0) {
            killer.addPotionEffect(
                PotionEffect(
                    PotionEffectType.SPEED,
                    race.combat.postKillSpeedTicks,
                    race.combat.postKillSpeedAmplifier,
                    true,
                    false,
                    true,
                ),
            )
        }

        if (race.combat.soulDrainHeal > 0.0 && !killer.isDead) {
            val maxHp = killer.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
            killer.health = (killer.health + race.combat.soulDrainHeal).coerceAtMost(maxHp)
            killer.world.spawnParticle(Particle.SOUL, killer.location.add(0.0, 1.0, 0.0), 8, 0.3, 0.4, 0.3, 0.02)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPlayerFish(event: PlayerFishEvent) {
        if (event.state != PlayerFishEvent.State.CAUGHT_FISH) return
        val player = event.player
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        val chance = race.utility.fishingBonusChance
        if (chance <= 0.0 || ThreadLocalRandom.current().nextDouble() >= chance) return

        val bonusMaterial = when (ThreadLocalRandom.current().nextInt(100)) {
            in 0..49 -> Material.COD
            in 50..79 -> Material.SALMON
            in 80..92 -> Material.NAUTILUS_SHELL
            else -> Material.PRISMARINE_CRYSTALS
        }
        val drop = ItemStack.of(bonusMaterial, 1)
        val overflow = player.inventory.addItem(drop)
        overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onVehicleMove(event: VehicleMoveEvent) {
        val boat = event.vehicle as? Boat ?: return
        if (!boat.isInWater) return
        val driver = boat.passengers.firstOrNull() as? Player ?: return
        val race = raceManager.getPlayerRace(driver.uniqueId) ?: return
        val bonus = race.utility.boatSpeedMultiplier
        if (bonus <= 0.0) return

        val now = System.currentTimeMillis()
        val last = boatBoostCooldown[driver.uniqueId] ?: 0L
        if (now - last < 100L) return

        val deltaX = event.to.x - event.from.x
        val deltaZ = event.to.z - event.from.z
        if ((deltaX * deltaX + deltaZ * deltaZ) < 0.0025) return

        boatBoostCooldown[driver.uniqueId] = now
        val vel = boat.velocity
        val boostedX = (vel.x * (1.0 + bonus)).coerceIn(-0.9, 0.9)
        val boostedZ = (vel.z * (1.0 + bonus)).coerceIn(-0.9, 0.9)
        boat.velocity = vel.setX(boostedX).setZ(boostedZ)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        if (!event.isDropItems) return
        val player = event.player
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        val block = event.block
        val type = block.type

        if (race.utility.cropYieldBonus > 0.0 && (Tag.CROPS.isTagged(type) || Tag.SAPLINGS.isTagged(type))) {
            if (ThreadLocalRandom.current().nextDouble() < race.utility.cropYieldBonus) {
                block.getDrops(player.inventory.itemInMainHand, player).firstOrNull()?.let { sample ->
                    val bonus = sample.clone().apply { amount = 1 }
                    block.world.dropItemNaturally(block.location.add(0.5, 0.3, 0.5), bonus)
                }
            }
        }

        if (race.utility.oreFortuneBonus > 0.0 && isNaturalOre(type)) {
            if (ThreadLocalRandom.current().nextDouble() < race.utility.oreFortuneBonus) {
                block.getDrops(player.inventory.itemInMainHand, player).firstOrNull()?.let { sample ->
                    if (sample.type != type) {
                        val bonus = sample.clone().apply { amount = 1 }
                        block.world.dropItemNaturally(block.location.add(0.5, 0.3, 0.5), bonus)
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPlayerTrade(event: PlayerTradeEvent) {
        val player = event.player
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        val payoutBonus = race.utility.tradePayoutBonus
        if (payoutBonus <= 0.0) return

        if (hooks.economy.available) {
            val baseAmount = 10.0 * payoutBonus
            hooks.economy.deposit(player, baseAmount)
        } else if (ThreadLocalRandom.current().nextDouble() < payoutBonus) {
            val overflow = player.inventory.addItem(ItemStack.of(Material.EMERALD, 1))
            overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEnchantItem(event: EnchantItemEvent) {
        val player = event.enchanter
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        val bonus = race.utility.enchantingEfficiencyBonus
        if (bonus <= 0.0) return

        val refundLevels = (event.whichButton() + 1) * bonus
        val wholeRefund = refundLevels.toInt()
        val extraChance = refundLevels - wholeRefund
        val finalRefund = wholeRefund + if (ThreadLocalRandom.current().nextDouble() < extraChance) 1 else 0
        if (finalRefund > 0) {
            plugin.server.scheduler.runTask(
                plugin,
                Runnable {
                    if (player.isOnline) {
                        player.giveExpLevels(finalRefund)
                    }
                },
            )
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onSwapHand(event: PlayerSwapHandItemsEvent) {
        if (!registry.settings.sneakSwapTrigger) return
        val player = event.player
        if (!player.isSneaking) return
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        if (race.skill.type == RaceActiveSkillType.NONE) return

        event.isCancelled = true
        skillService.trigger(player)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onInteractRebirth(event: PlayerInteractEvent) {
        if (event.hand != EquipmentSlot.HAND) return
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val item = event.item ?: return
        if (!raceManager.isRebirthDraught(item)) return

        event.isCancelled = true
        menuManager.open(event.player, RaceSelectorMenu(registry, raceManager, messages, isRebirth = true))
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onConsumeRebirth(event: PlayerItemConsumeEvent) {
        if (!raceManager.isRebirthDraught(event.item)) return
        event.isCancelled = true
        menuManager.open(event.player, RaceSelectorMenu(registry, raceManager, messages, isRebirth = true))
    }

    private fun applyMeleeOnHitEffects(attacker: Player, target: LivingEntity?, race: RaceDefinition) {
        if (target == null) return

        if (race.combat.lightningDischargeChance > 0.0 && race.combat.lightningDischargeDamage > 0.0) {
            val now = System.currentTimeMillis()
            val last = lightningDischargeCooldown[attacker.uniqueId] ?: 0L
            if (now - last >= race.combat.lightningDischargeCooldownMs &&
                ThreadLocalRandom.current().nextDouble() < race.combat.lightningDischargeChance
            ) {
                lightningDischargeCooldown[attacker.uniqueId] = now
                target.world.strikeLightningEffect(target.location)
                target.damage(race.combat.lightningDischargeDamage, attacker)
            }
        }

        if (race.combat.frostAuraSlowTicks > 0) {
            target.addPotionEffect(
                PotionEffect(PotionEffectType.SLOWNESS, race.combat.frostAuraSlowTicks, 0, true, true, true),
            )
            if (race.combat.frostAuraFreezeTicks > 0) {
                target.freezeTicks = maxOf(target.freezeTicks, race.combat.frostAuraFreezeTicks)
            }
            target.world.spawnParticle(Particle.SNOWFLAKE, target.location.add(0.0, 1.0, 0.0), 8, 0.3, 0.4, 0.3, 0.02)
        }
    }

    private fun resolvePlayerAttacker(damager: org.bukkit.entity.Entity): Player? = when (damager) {
        is Player -> damager
        is Projectile -> damager.shooter as? Player
        else -> null
    }

    private fun classifyWeapon(attacker: Player, damager: org.bukkit.entity.Entity, isProjectile: Boolean): AttackWeaponKind {
        if (isProjectile) {
            return if (damager is Trident) {
                AttackWeaponKind.PROJECTILE_SPEAR_OR_TRIDENT
            } else {
                AttackWeaponKind.PROJECTILE_GENERIC
            }
        }
        val mainHand = attacker.inventory.itemInMainHand.type
        return when {
            Tag.ITEMS_AXES.isTagged(mainHand) || mainHand == Material.MACE -> AttackWeaponKind.AXE_OR_MACE
            mainHand == Material.TRIDENT || mainHand.name.endsWith("_SPEAR") -> AttackWeaponKind.SPEAR_OR_TRIDENT_MELEE
            else -> AttackWeaponKind.MELEE_OTHER
        }
    }

    private fun classifyDamageCause(event: EntityDamageEvent): EnvironmentalDamageKind {
        val damageTypeKey = event.damageSource.damageType.key.key
        if (damageTypeKey == "campfire" || damageTypeKey == "hot_floor") {
            return EnvironmentalDamageKind.FIRE_OR_LAVA
        }
        return when (event.cause) {
            EntityDamageEvent.DamageCause.FALL -> EnvironmentalDamageKind.FALL
            EntityDamageEvent.DamageCause.FIRE,
            EntityDamageEvent.DamageCause.FIRE_TICK,
            EntityDamageEvent.DamageCause.LAVA -> EnvironmentalDamageKind.FIRE_OR_LAVA
            EntityDamageEvent.DamageCause.LIGHTNING -> EnvironmentalDamageKind.LIGHTNING
            EntityDamageEvent.DamageCause.FREEZE,
            EntityDamageEvent.DamageCause.WITHER,
            EntityDamageEvent.DamageCause.POISON -> EnvironmentalDamageKind.FREEZE_WITHER_POISON
            else -> EnvironmentalDamageKind.OTHER
        }
    }

    private fun isForestBiome(biomeKey: String): Boolean =
        "forest" in biomeKey || "taiga" in biomeKey || "grove" in biomeKey

    private fun isNaturalOre(material: Material): Boolean =
        material.name.endsWith("_ORE") || material == Material.ANCIENT_DEBRIS
}
