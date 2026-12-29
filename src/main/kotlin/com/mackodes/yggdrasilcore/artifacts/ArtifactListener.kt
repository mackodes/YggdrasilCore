package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.artifacts.ability.MeleeArtifactHandler
import com.mackodes.yggdrasilcore.artifacts.ability.ProjectileArtifactHandler
import com.mackodes.yggdrasilcore.artifacts.ability.RangedAndShieldHandler
import com.mackodes.yggdrasilcore.artifacts.ability.TyrfingCurseTracker
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.entity.EntityTargetLivingEntityEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.plugin.Plugin

class ArtifactListener(
    private val plugin: Plugin,
    private val registry: ArtifactRegistry,
    private val cooldowns: ArtifactCooldownManager,
    private val projectiles: ProjectileArtifactHandler,
    private val melee: MeleeArtifactHandler,
    private val rangedAndShield: RangedAndShieldHandler,
    private val tyrfing: TyrfingCurseTracker,
    private val isHostileTarget: (Player, LivingEntity) -> Boolean = { _, _ -> true },
) : Listener {

    @EventHandler(priority = EventPriority.NORMAL)
    fun onInteract(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val player = event.player
        val item = event.item
        if (event.hand == EquipmentSlot.HAND && (item == null || item.type.isAir)) {
            if (projectiles.recallActiveByEmptyHand(player)) {
                event.isCancelled = true
            }
            return
        }
        val clickedItem = item ?: return
        val def = registry.resolve(clickedItem) ?: return

        if (def.type == ArtifactType.SVALINN) {
            rangedAndShield.recordShieldRaise(player)
            return
        }

        if (event.hand != EquipmentSlot.HAND) return

        when (def.type) {
            ArtifactType.MJOLNIR -> {
                event.isCancelled = true
                projectiles.triggerMjolnirThrow(player, def)
            }
            ArtifactType.GUNGNIR -> {
                event.isCancelled = true
                projectiles.triggerGungnirThrow(player, def, isLance = player.isSneaking)
            }
            ArtifactType.GRAM -> {
                event.isCancelled = true
                melee.triggerGramCleave(player, def)
            }
            ArtifactType.HOFUND -> {
                event.isCancelled = true
                melee.triggerHofundFlash(player, def)
            }
            ArtifactType.SKOFNUNG -> {
                if (player.isSneaking) {
                    event.isCancelled = true
                    melee.triggerSkofnungSummons(player, def)
                }
            }
            ArtifactType.LAEVATEINN -> {
                event.isCancelled = true
                projectiles.triggerLaevateinnBolt(player, def)
            }
            else -> Unit
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onTridentLaunch(event: ProjectileLaunchEvent) {
        val trident = event.entity as? Trident ?: return
        if (registry.resolve(trident.itemStack)?.type == ArtifactType.GUNGNIR) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onShootBow(event: EntityShootBowEvent) {
        val shooter = event.entity as? Player ?: return
        val arrow = event.projectile as? Arrow ?: return
        val def = registry.resolve(event.bow) ?: return
        if (def.type == ArtifactType.IVALDIS_REPEATER) {
            rangedAndShield.handleRepeaterShot(shooter, arrow, def)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val damager = event.damager
        if (damager is AbstractArrow) {
            rangedAndShield.resolveBoltPierceDamage(damager, event.damage)?.let { pierced ->
                event.damage = pierced
            }
        }

        val victim = event.entity as? Player
        if (victim != null && damager !is Projectile) {
            rangedAndShield.trySvalinnParry(victim, damager as? LivingEntity)
        }

        val attacker = damager as? Player ?: return
        val target = event.entity as? LivingEntity ?: return

        melee.directSummonsToTarget(attacker, target)

        val held = registry.resolve(attacker.inventory.itemInMainHand) ?: return
        event.damage = melee.applyMeleeHit(attacker, target, held, event.damage)
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (rangedAndShield.isSvalinnBlockingFire(player, event.cause)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onSummonTarget(event: EntityTargetLivingEntityEvent) {
        val ownerId = melee.summonOwnerId(event.entity) ?: return
        val target = event.target ?: return
        if (target.uniqueId == ownerId || melee.summonOwnerId(target) == ownerId) {
            event.isCancelled = true
            return
        }
        val owner = plugin.server.getPlayer(ownerId) ?: return
        if (!isHostileTarget(owner, target)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onEntityDeath(event: EntityDeathEvent) {
        if (melee.isSummonedMinion(event.entity.uniqueId)) {
            event.droppedExp = 0
            event.drops.clear()
            return
        }
        val killer = event.entity.killer ?: return
        tyrfing.handleKill(killer)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHeldChange(event: PlayerItemHeldEvent) {
        scheduleTyrfingSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSwapHand(event: PlayerSwapHandItemsEvent) {
        scheduleTyrfingSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDropItem(event: PlayerDropItemEvent) {
        scheduleTyrfingSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        scheduleTyrfingSync(player)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        scheduleTyrfingSync(event.player)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        val uuid = event.player.uniqueId
        tyrfing.clearPlayer(uuid)
        melee.cleanupSummonsFor(uuid)
        projectiles.handleOwnerDeath(event.player, event.keepInventory, event.drops)
        rangedAndShield.clearPlayer(uuid)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        tyrfing.clearPlayer(uuid)
        melee.cleanupSummonsFor(uuid)
        projectiles.cleanupFor(uuid)
        rangedAndShield.clearPlayer(uuid)
        cooldowns.clear(uuid)
    }

    private fun scheduleTyrfingSync(player: Player) {
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (player.isOnline && !player.isDead) {
                    tyrfing.syncPlayerHand(player)
                }
            },
        )
    }
}
