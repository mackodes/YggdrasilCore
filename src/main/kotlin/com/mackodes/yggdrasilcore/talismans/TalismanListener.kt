package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.MessageService
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.Tag
import org.bukkit.block.data.Ageable
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Boat
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDropItemEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.enchantment.EnchantItemEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.player.PlayerExpChangeEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.vehicle.VehicleMoveEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

class TalismanListener(
    private val plugin: Plugin,
    private val registry: TalismanRegistry,
    private val manager: TalismanManager,
    private val messages: MessageService,
) : Listener {
    private val lastCombatMs = ConcurrentHashMap<UUID, Long>()
    private val naglfarCooldown = ConcurrentHashMap<UUID, Long>()
    private val boatBoostCooldown = ConcurrentHashMap<UUID, Long>()

    fun isOutOfCombat(playerId: UUID, windowMs: Long = 5000L): Boolean {
        val last = lastCombatMs[playerId] ?: return true
        return System.currentTimeMillis() - last >= windowMs
    }

    fun clearSessionState() {
        lastCombatMs.clear()
        naglfarCooldown.clear()
        boatBoostCooldown.clear()
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        lastCombatMs.remove(uuid)
        naglfarCooldown.remove(uuid)
        boatBoostCooldown.remove(uuid)
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val now = System.currentTimeMillis()
        val victimPlayer = event.entity as? Player
        if (victimPlayer != null) {
            lastCombatMs[victimPlayer.uniqueId] = now
            val active = manager.resolveActiveTalisman(victimPlayer)
            if (active != null && event.damager is Projectile && active.effects.projectileDamageMultiplier != 1.0) {
                event.damage = (event.damage * active.effects.projectileDamageMultiplier).coerceAtLeast(0.0)
            }
        }

        val attacker = when (val damager = event.damager) {
            is Player -> damager
            is Projectile -> damager.shooter as? Player
            else -> null
        } ?: return

        lastCombatMs[attacker.uniqueId] = now
        if (event.damager is Projectile) return

        val active = manager.resolveActiveTalisman(attacker) ?: return
        val effects = active.effects
        if (effects.firstStrikeBonus <= 0.0) return

        val lastStrike = naglfarCooldown[attacker.uniqueId] ?: 0L
        if (now - lastStrike < effects.firstStrikeCooldownMs) return

        naglfarCooldown[attacker.uniqueId] = now
        event.damage *= (1.0 + effects.firstStrikeBonus)
        if (registry.settings.showEffectFeedback) {
            messages.actionBar(attacker, messages.raw("talismans.naglfar-proc"))
        }
        (event.entity as? LivingEntity)?.let { target ->
            if (effects.firstStrikeSlowTicks > 0) {
                target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, effects.firstStrikeSlowTicks, 0, true, true, true))
            }
            target.world.spawnParticle(Particle.SQUID_INK, target.location.add(0.0, 1.0, 0.0), 8, 0.3, 0.3, 0.3, 0.02)
            target.world.playSound(target.location, Sound.ENTITY_WITHER_HURT, 0.45f, 1.4f)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val active = manager.resolveActiveTalisman(player) ?: return
        val effects = active.effects

        when (event.cause) {
            EntityDamageEvent.DamageCause.FALL -> if (effects.fallDamageMultiplier != 1.0) {
                event.damage = (event.damage * effects.fallDamageMultiplier).coerceAtLeast(0.0)
            }
            EntityDamageEvent.DamageCause.FIRE,
            EntityDamageEvent.DamageCause.FIRE_TICK,
            EntityDamageEvent.DamageCause.LAVA -> if (effects.fireDamageMultiplier != 1.0) {
                event.damage = (event.damage * effects.fireDamageMultiplier).coerceAtLeast(0.0)
            }
            else -> Unit
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onExpChange(event: PlayerExpChangeEvent) {
        if (event.amount <= 0) return
        val active = manager.resolveActiveTalisman(event.player) ?: return
        if (active.effects.xpBonus <= 0.0) return
        event.amount = (event.amount * (1.0 + active.effects.xpBonus)).toInt().coerceAtLeast(event.amount)
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEnchantItem(event: EnchantItemEvent) {
        val player = event.enchanter
        val active = manager.resolveActiveTalisman(player) ?: return
        val chance = active.effects.enchantLapisSaveChance
        if (chance <= 0.0 || ThreadLocalRandom.current().nextDouble() >= chance) return

        val lapisCost = (event.whichButton() + 1).coerceIn(1, 3)
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (!player.isOnline) return@Runnable
                val overflow = player.inventory.addItem(ItemStack.of(Material.LAPIS_LAZULI, lapisCost))
                overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
                if (registry.settings.showEffectFeedback) {
                    messages.actionBar(
                        player,
                        messages.raw("talismans.kvasir-lapis-saved"),
                        MessageService.placeholder("amount", lapisCost.toString()),
                    )
                }
            },
        )
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockPlace(event: BlockPlaceEvent) {
        if (manager.getTalismanId(event.itemInHand) != null) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onItemConsume(event: PlayerItemConsumeEvent) {
        if (manager.getTalismanId(event.item) != null) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        if (!event.isDropItems) return
        val player = event.player
        val active = manager.resolveActiveTalisman(player) ?: return
        val bonus = active.effects.cropGrowthBonus
        if (bonus <= 0.0) return
        val block = event.block
        if (!Tag.CROPS.isTagged(block.type)) return
        val ageable = block.blockData as? Ageable ?: return
        if (ageable.age < ageable.maximumAge) return

        if (ThreadLocalRandom.current().nextDouble() < bonus) {
            block.getDrops(player.inventory.itemInMainHand, player).firstOrNull()?.let { sample ->
                block.world.dropItemNaturally(block.location.add(0.5, 0.3, 0.5), sample.clone().apply { amount = 1 })
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockDropItem(event: BlockDropItemEvent) {
        val player = event.player
        val active = manager.resolveActiveTalisman(player) ?: return
        if (!active.effects.autoSmeltOres) return
        if (player.inventory.itemInMainHand.containsEnchantment(Enchantment.SILK_TOUCH)) return

        var smeltedAny = false
        event.items.forEach { entity ->
            val smelted = when (entity.itemStack.type) {
                Material.RAW_IRON -> Material.IRON_INGOT
                Material.RAW_COPPER -> Material.COPPER_INGOT
                Material.RAW_GOLD -> Material.GOLD_INGOT
                else -> null
            } ?: return@forEach
            entity.itemStack = ItemStack.of(smelted, entity.itemStack.amount)
            smeltedAny = true
        }
        if (smeltedAny) {
            event.block.world.spawnParticle(Particle.FLAME, event.block.location.add(0.5, 0.5, 0.5), 6, 0.25, 0.25, 0.25, 0.01)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onVehicleMove(event: VehicleMoveEvent) {
        val boat = event.vehicle as? Boat ?: return
        if (!boat.isInWater) return
        val driver = boat.passengers.firstOrNull() as? Player ?: return
        val active = manager.resolveActiveTalisman(driver) ?: return
        val bonus = active.effects.boatSpeedMultiplier
        if (bonus <= 0.0) return

        val now = System.currentTimeMillis()
        val last = boatBoostCooldown[driver.uniqueId] ?: 0L
        if (now - last < 100L) return

        val dx = event.to.x - event.from.x
        val dz = event.to.z - event.from.z
        if ((dx * dx + dz * dz) < 0.0025) return

        boatBoostCooldown[driver.uniqueId] = now
        val vel = boat.velocity
        boat.velocity = vel
            .setX((vel.x * (1.0 + bonus)).coerceIn(-0.9, 0.9))
            .setZ((vel.z * (1.0 + bonus)).coerceIn(-0.9, 0.9))
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPlayerFish(event: PlayerFishEvent) {
        if (event.state != PlayerFishEvent.State.CAUGHT_FISH) return
        val player = event.player
        val active = manager.resolveActiveTalisman(player) ?: return
        val chance = active.effects.fishingBonusChance
        if (chance <= 0.0 || ThreadLocalRandom.current().nextDouble() >= chance) return

        val dropMaterial = when (ThreadLocalRandom.current().nextInt(100)) {
            in 0..49 -> Material.COD
            in 50..79 -> Material.SALMON
            in 80..92 -> Material.NAUTILUS_SHELL
            else -> Material.PRISMARINE_CRYSTALS
        }
        val overflow = player.inventory.addItem(ItemStack.of(dropMaterial, 1))
        overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
    }
}
