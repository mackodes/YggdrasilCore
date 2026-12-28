package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import io.papermc.paper.event.player.PlayerTradeEvent
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.Tag
import org.bukkit.block.BlockFace
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.ArmorStand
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
import org.bukkit.event.entity.EntityTargetLivingEntityEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerExpChangeEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.vehicle.VehicleMoveEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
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
    private val selectionUi: RaceSelectionUi,
    private val messages: MessageService,
    private val hooks: HookRegistry,
    private val keys: PluginKeys? = null,
) : Listener {
    private val lightningDischargeCooldown = ConcurrentHashMap<UUID, Long>()
    private val tempestShockCooldown = ConcurrentHashMap<UUID, Long>()
    private val lowHealthResistCooldown = ConcurrentHashMap<UUID, Long>()
    private val boatBoostCooldown = ConcurrentHashMap<UUID, Long>()
    private val lastSneakStartMs = ConcurrentHashMap<UUID, Long>()
    private val promptedThisSession = ConcurrentHashMap.newKeySet<UUID>()
    private val extendingPotionPlayers = ConcurrentHashMap.newKeySet<UUID>()

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        raceManager.applyBaseModifiers(player)

        val settings = registry.settings.firstJoin
        if (settings.enabled && hooks.auth.isAuthenticated(player)) {
            scheduleFirstJoinPrompt(player, settings.openDelayTicks, retriesRemaining = 2)
        }
    }

    fun onPlayerAuthenticated(player: Player) {
        if (!registry.settings.firstJoin.enabled) return
        scheduleFirstJoinPrompt(player, delayTicks = 10L, retriesRemaining = 2)
    }

    fun clearSessionState() {
        promptedThisSession.clear()
        lightningDischargeCooldown.clear()
        tempestShockCooldown.clear()
        lowHealthResistCooldown.clear()
        boatBoostCooldown.clear()
        lastSneakStartMs.clear()
        extendingPotionPlayers.clear()
    }

    private fun scheduleFirstJoinPrompt(player: Player, delayTicks: Long, retriesRemaining: Int) {
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!player.isOnline || !hooks.auth.isAuthenticated(player)) return@Runnable
                if (!raceManager.hasLoadedProfile(player.uniqueId)) {
                    if (retriesRemaining > 0) {
                        scheduleFirstJoinPrompt(player, 20L, retriesRemaining - 1)
                    }
                    return@Runnable
                }
                raceManager.applyBaseModifiers(player)
                if (raceManager.getPlayerRaceId(player.uniqueId) != null) return@Runnable
                if (!promptedThisSession.add(player.uniqueId)) return@Runnable
                selectionUi.open(player, isRebirth = false)
                messages.send(player, "races.prompt-first-join")
            },
            delayTicks,
        )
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

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        if (raceManager.clearPendingRebirth(uuid) && raceManager.getPlayerRaceId(uuid) == null) {
            raceManager.assignRandomOfflineSafe(uuid)
        }
        raceManager.clearTransientState(uuid)
        lightningDischargeCooldown.remove(uuid)
        tempestShockCooldown.remove(uuid)
        lowHealthResistCooldown.remove(uuid)
        boatBoostCooldown.remove(uuid)
        lastSneakStartMs.remove(uuid)
        extendingPotionPlayers.remove(uuid)
        promptedThisSession.remove(uuid)
        skillService.clearAura(uuid)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        skillService.clearAura(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onThrallTarget(event: EntityTargetLivingEntityEvent) {
        val summonKey = keys?.raceSummonOwner ?: return
        val ownerStr = event.entity.persistentDataContainer.get(summonKey, PersistentDataType.STRING) ?: return
        val target = event.target ?: return
        if (target.uniqueId.toString() == ownerStr) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        if (event.entity is ArmorStand && skillService.detonateDecoyByStandId(event.entity.uniqueId)) {
            event.isCancelled = true
            return
        }

        val attacker = resolvePlayerAttacker(event.damager)
        val isProjectile = event.damager is Projectile
        val victim = event.entity as? Player

        if (attacker != null && victim != null && attacker.uniqueId != victim.uniqueId) {
            skillService.recordPvpHit(attacker.uniqueId, victim.uniqueId)
        }

        val judgmentMark = skillService.getJudgmentMark(event.entity.uniqueId)
        if (judgmentMark != null && judgmentMark.bonusFraction > 0.0) {
            event.damage *= (1.0 + judgmentMark.bonusFraction)
        }

        if (victim != null) {
            val damagerMark = skillService.getJudgmentMark(event.damager.uniqueId)
            if (damagerMark != null && damagerMark.suppressCrits && damagerMark.casterId == victim.uniqueId && !isProjectile) {
                val damagerPlayer = attacker
                if (damagerPlayer != null &&
                    damagerPlayer.fallDistance > 0f &&
                    !damagerPlayer.isClimbing &&
                    !damagerPlayer.isInWater &&
                    damagerPlayer.velocity.y < 0.0
                ) {
                    event.damage /= 1.5
                }
            }

            val victimRace = raceManager.getEffectivePlayerRace(victim.uniqueId)
            if (victimRace != null) {
                if (isProjectile && skillService.isSkillActive(victim.uniqueId, RaceActiveSkillType.BIFROST_VIGILANCE)) {
                    event.isCancelled = true
                    val proj = event.damager as Projectile
                    val shooter = proj.shooter
                    proj.velocity = proj.velocity.multiply(-1.25)
                    proj.shooter = victim
                    if (proj is AbstractArrow) {
                        proj.damage *= victimRace.skill.reflectDamageMultiplier
                    } else if (shooter is LivingEntity && shooter.uniqueId != victim.uniqueId) {
                        shooter.damage(event.damage * victimRace.skill.reflectDamageMultiplier, victim)
                    }
                    victim.world.spawnParticle(Particle.FLASH, victim.location.add(0.0, 1.0, 0.0), 1)
                    victim.world.spawnParticle(Particle.END_ROD, victim.location.add(0.0, 1.0, 0.0), 10, 0.35, 0.35, 0.35, 0.04)
                    victim.world.playSound(victim.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f)
                    return
                }
                if (skillService.isSkillActive(victim.uniqueId, RaceActiveSkillType.BIFROST_VIGILANCE) && !isProjectile) {
                    val savedVelocity = victim.velocity.clone()
                    plugin.server.scheduler.runTask(plugin, Runnable {
                        if (victim.isOnline && !victim.isDead) victim.velocity = savedVelocity
                    })
                }
                if (skillService.tryConsumeForesightDodge(victim.uniqueId)) {
                    event.isCancelled = true
                    RaceSkillVisuals.playForesightDodge(victim)
                    victim.sendActionBar(messages.parse("<color:#FACC15>✦ <bold>Foresight Dodge!</bold></color>"))
                    return
                }
                val passiveDodge = victimRace.combat.dodgeChance
                val projDodge = if (isProjectile) victimRace.combat.projectileDodgeChance else 0.0
                val seerActiveDodge = if (victimRace.tier >= RaceTier.TIER_III &&
                    skillService.isSkillActive(victim.uniqueId, RaceActiveSkillType.SEER_REFLEX)
                ) {
                    0.15
                } else {
                    0.0
                }
                val totalDodge = (maxOf(passiveDodge, projDodge) + seerActiveDodge).coerceAtMost(0.75)
                if (totalDodge > 0.0 && ThreadLocalRandom.current().nextDouble() < totalDodge) {
                    event.isCancelled = true
                    victim.world.spawnParticle(Particle.LARGE_SMOKE, victim.location.add(0.0, 1.0, 0.0), 8, 0.35, 0.4, 0.35, 0.02)
                    victim.world.playSound(victim.location, Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 1.6f)
                    return
                }
                if (isProjectile && victimRace.combat.floraProjectileReduction > 0.0 && isStandingOnFloraBlock(victim)) {
                    event.damage *= (1.0 - victimRace.combat.floraProjectileReduction)
                }
                if (!isProjectile && victimRace.combat.meleeFragilityHealthDelta != 0.0) {
                    raceManager.triggerMeleeFragility(victim.uniqueId, victimRace.combat.meleeFragilityDurationTicks)
                }
                if (!isProjectile &&
                    victimRace.skill.type == RaceActiveSkillType.WORLD_TREE_EMBRACE &&
                    victimRace.skill.recoilDamage > 0.0 &&
                    skillService.isSkillActive(victim.uniqueId, RaceActiveSkillType.WORLD_TREE_EMBRACE)
                ) {
                    val meleeDamager = event.damager as? LivingEntity
                    if (meleeDamager != null &&
                        meleeDamager.uniqueId != victim.uniqueId &&
                        !meleeDamager.isDead &&
                        skillService.tryTriggerIronbarkRecoil(victim.uniqueId, victimRace.skill.recoilCooldownMs)
                    ) {
                        meleeDamager.damage(victimRace.skill.recoilDamage, victim)
                        RaceSkillVisuals.playIronbarkRecoil(meleeDamager)
                    }
                }
            }
            val allyReduction = maxOf(
                findHighestAllyAuraReduction(victim),
                skillService.getAllyShieldReduction(victim.uniqueId),
            )
            if (allyReduction > 0.0) {
                event.damage *= (1.0 - allyReduction)
            }
        }

        if (attacker != null) {
            val race = raceManager.getEffectivePlayerRace(attacker.uniqueId)
            if (race != null) {
                val weaponKind = classifyWeapon(attacker, event.damager, isProjectile)
                val inWaterOrRain = race.combat.wetDamageMultiplier != 0.0 &&
                    (attacker.isInWater || (attacker.world.hasStorm() && attacker.location.block.lightFromSky >= 15))
                event.damage = RaceDamageCalculator.scaleOutgoingDamage(
                    event.damage,
                    race.combat,
                    weaponKind,
                    inWaterOrRain = inWaterOrRain,
                )

                val seerMark = skillService.getSeerMark(event.entity.uniqueId, attacker.uniqueId)
                if (seerMark != null && seerMark.bonusFraction > 0.0) {
                    event.damage *= (1.0 + seerMark.bonusFraction)
                }

                if (race.skill.type == RaceActiveSkillType.TRICKSTER_DECOY && !isProjectile) {
                    val ambush = skillService.consumeAmbush(attacker.uniqueId)
                    if (ambush != null) {
                        val targetLiving = event.entity as? LivingEntity
                        val armorBonus = if (targetLiving != null && ambush.armorPierce > 0.0) {
                            val targetArmor = targetLiving.getAttribute(Attribute.ARMOR)?.value ?: 0.0
                            event.damage * ambush.armorPierce * (targetArmor / 25.0).coerceIn(0.0, 0.8)
                        } else {
                            0.0
                        }
                        event.damage = (event.damage * ambush.multiplier) + armorBonus
                        attacker.removePotionEffect(PotionEffectType.INVISIBILITY)
                        event.entity.world.spawnParticle(Particle.PORTAL, event.entity.location.add(0.0, 1.0, 0.0), 16, 0.35, 0.4, 0.35, 0.25)
                        event.entity.world.playSound(event.entity.location, Sound.ENTITY_ENDERMAN_SCREAM, 0.55f, 1.4f)
                    }
                }

                if (race.skill.type == RaceActiveSkillType.BIFROST_VIGILANCE &&
                    !isProjectile &&
                    race.skill.radiantBonusDamageFraction > 0.0 &&
                    skillService.isSkillActive(attacker.uniqueId, RaceActiveSkillType.BIFROST_VIGILANCE)
                ) {
                    event.damage *= (1.0 + race.skill.radiantBonusDamageFraction)
                    val targetLiving = event.entity as? LivingEntity
                    if (targetLiving != null && race.skill.radiantBlindTicks > 0) {
                        targetLiving.addPotionEffect(
                            PotionEffect(PotionEffectType.BLINDNESS, race.skill.radiantBlindTicks, 0, true, true, true),
                        )
                    }
                    event.entity.world.spawnParticle(Particle.END_ROD, event.entity.location.add(0.0, 1.1, 0.0), 10, 0.35, 0.35, 0.35, 0.03)
                }

                if (race.skill.type == RaceActiveSkillType.VALKYRIE_ASCENT &&
                    skillService.isSkillActive(attacker.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)
                ) {
                    if (race.skill.bonusDamage > 0.0 &&
                        weaponKind != AttackWeaponKind.MELEE_OTHER &&
                        weaponKind != AttackWeaponKind.AXE_OR_MACE
                    ) {
                        event.damage *= (1.0 + race.skill.bonusDamage)
                    }
                    if ((race.skill.slamBonusDamage > 0.0 || race.tier >= RaceTier.MASTER) &&
                        skillService.consumeFirstSkillHit(attacker.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)
                    ) {
                        val slamBonus = if (race.tier >= RaceTier.MASTER) race.skill.slamBonusDamage + 3.0 else race.skill.slamBonusDamage
                        event.damage += slamBonus
                        val targetEntity = event.entity
                        val knock = targetEntity.location.toVector().subtract(attacker.location.toVector())
                        knock.y = 0.0
                        val pushScale = race.skill.slamKnockback.coerceAtLeast(0.45)
                        val push = if (knock.lengthSquared() > 0.001) knock.normalize().multiply(pushScale) else attacker.location.direction.multiply(pushScale)
                        targetEntity.velocity = targetEntity.velocity.add(push.setY(0.28))
                        targetEntity.world.spawnParticle(Particle.GUST, targetEntity.location.add(0.0, 1.0, 0.0), 3, 0.25, 0.25, 0.25, 0.02)
                        targetEntity.world.playSound(targetEntity.location, Sound.ENTITY_BREEZE_WIND_BURST, 0.7f, 1.1f)
                    }
                }

                if (race.skill.type == RaceActiveSkillType.TEMPEST_SURGE &&
                    skillService.isSkillActive(attacker.uniqueId, RaceActiveSkillType.TEMPEST_SURGE)
                ) {
                    val targetLiving = event.entity as? LivingEntity
                    if (targetLiving != null &&
                        race.skill.firstHitSlowTicks > 0 &&
                        skillService.consumeFirstSkillHit(attacker.uniqueId, RaceActiveSkillType.TEMPEST_SURGE)
                    ) {
                        targetLiving.addPotionEffect(
                            PotionEffect(
                                PotionEffectType.SLOWNESS,
                                race.skill.firstHitSlowTicks,
                                race.skill.firstHitSlowAmplifier,
                                true,
                                true,
                                true,
                            ),
                        )
                    }
                    if (race.skill.bonusDamage > 0.0) {
                        val now = System.currentTimeMillis()
                        val lastShock = tempestShockCooldown[attacker.uniqueId] ?: 0L
                        if (now - lastShock >= 1000L) {
                            tempestShockCooldown[attacker.uniqueId] = now
                            event.damage += race.skill.bonusDamage
                            if (race.tier >= RaceTier.TIER_III) {
                                targetLiving?.addPotionEffect(
                                    PotionEffect(PotionEffectType.SLOWNESS, 20, 0, true, true, true),
                                )
                            }
                            if (race.tier >= RaceTier.MASTER &&
                                skillService.incrementTempestHitAndCheckBolt(attacker.uniqueId)
                            ) {
                                event.damage += 2.0
                                event.entity.world.strikeLightningEffect(event.entity.location)
                                event.entity.world.playSound(event.entity.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.4f, 1.5f)
                            }
                            event.entity.world.spawnParticle(
                                Particle.ELECTRIC_SPARK,
                                event.entity.location.add(0.0, 1.0, 0.0),
                                4,
                                0.25,
                                0.3,
                                0.25,
                                0.02,
                            )
                        }
                    }
                }

                if (race.skill.type == RaceActiveSkillType.BERSERKER_FURY &&
                    !isProjectile &&
                    skillService.isSkillActive(attacker.uniqueId, RaceActiveSkillType.BERSERKER_FURY)
                ) {
                    val targetLiving = event.entity as? LivingEntity
                    if (race.tier >= RaceTier.TIER_III && targetLiving != null) {
                        val push = attacker.location.direction.setY(0.0).normalize().multiply(0.20)
                        targetLiving.velocity = targetLiving.velocity.add(push)
                    }
                    if (race.tier >= RaceTier.MASTER &&
                        skillService.consumeFirstSkillHit(attacker.uniqueId, RaceActiveSkillType.BERSERKER_FURY)
                    ) {
                        val targetLoc = event.entity.location
                        targetLoc.world?.spawnParticle(Particle.SWEEP_ATTACK, targetLoc.clone().add(0.0, 1.0, 0.0), 2, 0.3, 0.1, 0.3, 0.0)
                        targetLoc.world?.spawnParticle(Particle.FLAME, targetLoc.clone().add(0.0, 1.0, 0.0), 10, 0.5, 0.3, 0.5, 0.03)
                        event.entity.getNearbyEntities(3.0, 2.0, 3.0)
                            .filterIsInstance<LivingEntity>()
                            .filter { it.uniqueId != event.entity.uniqueId && skillService.isHostileTarget(attacker, it) }
                            .take(4)
                            .forEach { cleaveTarget -> cleaveTarget.damage(3.0, attacker) }
                    }
                }

                if (race.skill.type == RaceActiveSkillType.SEER_REFLEX &&
                    race.tier >= RaceTier.MASTER &&
                    race.skill.bonusDamage > 0.0
                ) {
                    val targetLiving = event.entity as? LivingEntity
                    if (targetLiving != null &&
                        targetLiving.hasPotionEffect(PotionEffectType.GLOWING) &&
                        skillService.consumeFirstSkillHit(attacker.uniqueId, RaceActiveSkillType.SEER_REFLEX)
                    ) {
                        event.damage += race.skill.bonusDamage
                        targetLiving.world.spawnParticle(Particle.END_ROD, targetLiving.location.add(0.0, 1.1, 0.0), 8, 0.25, 0.3, 0.25, 0.02)
                    }
                }

                if (race.skill.type == RaceActiveSkillType.WRATH_OF_MIDGARD &&
                    skillService.isSkillActive(attacker.uniqueId, RaceActiveSkillType.WRATH_OF_MIDGARD)
                ) {
                    val targetLiving = event.entity as? LivingEntity
                    if (targetLiving != null && race.skill.chainTargets > 0) {
                        skillService.triggerChainLightning(attacker, targetLiving, event.damage, race.skill)
                    }
                    if (race.skill.bonusDamage > 0.0 && !isProjectile) {
                        val now = System.currentTimeMillis()
                        val lastShock = tempestShockCooldown[attacker.uniqueId] ?: 0L
                        if (now - lastShock >= 1500L) {
                            tempestShockCooldown[attacker.uniqueId] = now
                            event.damage += race.skill.bonusDamage
                            event.entity.world.strikeLightningEffect(event.entity.location)
                        }
                    }
                }

                if (!isProjectile) {
                    if (race.combat.meleeLifesteal > 0.0 && !attacker.isDead) {
                        val maxHp = attacker.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                        val heal = (event.damage * race.combat.meleeLifesteal).coerceAtLeast(0.0)
                        if (heal > 0.0) {
                            attacker.health = (attacker.health + heal).coerceAtMost(maxHp)
                        }
                    }
                    if (race.combat.meleeFragilityHealthDelta != 0.0) {
                        raceManager.triggerMeleeFragility(attacker.uniqueId, race.combat.meleeFragilityDurationTicks)
                    }
                    applyMeleeOnHitEffects(attacker, event.entity as? LivingEntity, race)
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return

        val kind = classifyDamageCause(event)
        val fallDist = player.fallDistance
        if (kind == EnvironmentalDamageKind.FALL &&
            skillService.isSkillActive(player.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)
        ) {
            event.isCancelled = true
            if (fallDist >= 3.0f) {
                RaceSkillVisuals.playValkyrieLandingGust(player)
            }
            return
        }
        val inForest = kind == EnvironmentalDamageKind.FALL && isForestBiome(player.location.block.biome.key.key)
        val stormWard = kind == EnvironmentalDamageKind.LIGHTNING && raceManager.isStormWardActive(player.uniqueId)

        val scaled = RaceDamageCalculator.scaleIncomingDamage(
            baseDamage = event.damage,
            combat = race.combat,
            kind = kind,
            inForestBiome = inForest,
            stormWardActive = stormWard,
        )

        if (scaled <= 0.0 && (kind == EnvironmentalDamageKind.FREEZE_WITHER_POISON || kind == EnvironmentalDamageKind.FIRE_OR_LAVA || kind == EnvironmentalDamageKind.LIGHTNING)) {
            event.isCancelled = true
            return
        }
        event.damage = scaled

        if (race.combat.lowHealthResistThreshold > 0.0 && race.combat.lowHealthResistTicks > 0) {
            val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
            val projected = player.health - event.finalDamage
            if (projected > 0.0 && (projected / maxHp) <= race.combat.lowHealthResistThreshold) {
                val now = System.currentTimeMillis()
                val last = lowHealthResistCooldown[player.uniqueId] ?: 0L
                if (now - last >= race.combat.lowHealthResistCooldownMs) {
                    lowHealthResistCooldown[player.uniqueId] = now
                    player.addPotionEffect(
                        PotionEffect(PotionEffectType.RESISTANCE, race.combat.lowHealthResistTicks, 0, true, true, true),
                    )
                    player.world.playSound(player.location, Sound.ITEM_SHIELD_BLOCK, 0.7f, 0.9f)
                }
            }
        }

        if (kind == EnvironmentalDamageKind.FALL &&
            race.skill.type == RaceActiveSkillType.WRATH_OF_MIDGARD &&
            fallDist >= 3.0f
        ) {
            val base = player.location
            val origin = base.toVector()
            player.world.strikeLightningEffect(base)
            player.getNearbyEntities(5.0, 3.5, 5.0)
                .filterIsInstance<LivingEntity>()
                .filter { it.uniqueId != player.uniqueId && !it.isDead }
                .take(8)
                .forEach { target ->
                    target.damage(6.0, player)
                    val push = target.location.toVector().subtract(origin).setY(0.0)
                    val horizontal = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.75) else base.direction.setY(0.0).multiply(0.6)
                    target.velocity = target.velocity.add(horizontal.setY(0.3))
                }
            player.world.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0.0, 0.5, 0.0), 14, 0.8, 0.3, 0.8, 0.05)
            player.world.playSound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.4f)
        }

        if (kind == EnvironmentalDamageKind.FALL &&
            race.combat.landingGustVelocity > 0.0 &&
            fallDist >= race.combat.landingGustMinFall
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

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onLethalDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (event.cause == EntityDamageEvent.DamageCause.VOID || event.cause == EntityDamageEvent.DamageCause.KILL) {
            return
        }
        if (player.health - event.finalDamage > 0.0) return

        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
        if (!raceManager.tryConsumeUndying(player.uniqueId, race)) return

        event.isCancelled = true
        val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        player.health = race.combat.undyingHealAmount.coerceIn(2.0, maxHp)
        player.fireTicks = 0

        val ticks = race.combat.undyingInvulnTicks.coerceAtLeast(40)
        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, ticks, 2, true, true, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, ticks, 2, true, true, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, ticks + 60, 3, true, true, true))

        player.world.playSound(player.location, Sound.ITEM_TOTEM_USE, 0.85f, 1.0f)
        skillService.triggerUndyingBurst(player, race)
        messages.send(
            player,
            "races.undying-triggered",
            MessageService.placeholder("race", race.displayName.replace(Regex("<[^>]+>"), "").ifBlank { race.id }),
        )
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPotionEffect(event: EntityPotionEffectEvent) {
        val player = event.entity as? Player ?: return
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
        val type = event.newEffect?.type ?: return
        if (skillService.isSkillActive(player.uniqueId, RaceActiveSkillType.BIFROST_VIGILANCE) &&
            type in BIFROST_IMMUNE_DEBUFFS
        ) {
            event.isCancelled = true
            return
        }
        if (race.combat.immuneFreezeWitherPoison &&
            (type == PotionEffectType.WITHER || type == PotionEffectType.POISON)
        ) {
            event.isCancelled = true
            return
        }

        val newEffect = event.newEffect ?: return
        if (event.action != EntityPotionEffectEvent.Action.ADDED &&
            event.action != EntityPotionEffectEvent.Action.CHANGED
        ) {
            return
        }
        if (event.cause !in EXTENDABLE_POTION_CAUSES) return
        if (newEffect.duration <= 20 || newEffect.type !in BENEFICIAL_POTION_TYPES) return

        val bonus = race.utility.potionDurationBonus
        if (bonus <= 0.0) return

        val extendedTicks = RaceDamageCalculator.scalePotionDuration(newEffect.duration, bonus)
        if (extendedTicks <= newEffect.duration) return

        val oldEffect = event.oldEffect
        if (oldEffect != null && oldEffect.amplifier == newEffect.amplifier && oldEffect.duration >= extendedTicks) {
            return
        }

        // Guard re-entry because re-applying fires EntityPotionEffectEvent with Cause.PLUGIN.
        if (!extendingPotionPlayers.add(player.uniqueId)) return
        try {
            event.isCancelled = true
            player.addPotionEffect(
                PotionEffect(
                    newEffect.type,
                    extendedTicks,
                    newEffect.amplifier,
                    newEffect.isAmbient,
                    newEffect.hasParticles(),
                    newEffect.hasIcon(),
                ),
            )
        } finally {
            extendingPotionPlayers.remove(player.uniqueId)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onEntityDeath(event: EntityDeathEvent) {
        val killer = event.entity.killer ?: return
        val race = raceManager.getEffectivePlayerRace(killer.uniqueId) ?: return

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

        if (race.combat.killHealAmount > 0.0 && !killer.isDead) {
            val validWeapon = !race.combat.killHealRangedOnly || isRangedOrSpearKill(killer, event.entity.lastDamageCause)
            if (validWeapon) {
                val maxHp = killer.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                killer.health = (killer.health + race.combat.killHealAmount).coerceAtMost(maxHp)
                if (race.combat.killSpeedTicks > 0) {
                    killer.addPotionEffect(
                        PotionEffect(
                            PotionEffectType.SPEED,
                            race.combat.killSpeedTicks,
                            race.combat.killSpeedAmplifier,
                            true,
                            false,
                            true,
                        ),
                    )
                }
            }
        }

        if (race.combat.killSkillCooldownReductionSeconds > 0L) {
            skillService.reduceCooldown(killer.uniqueId, race.id, race.combat.killSkillCooldownReductionSeconds)
        }

        if (race.skill.type == RaceActiveSkillType.BERSERKER_FURY) {
            skillService.extendFuryOnKill(killer, race.skill)
        }

        if (race.skill.type == RaceActiveSkillType.GRASP_OF_HELHEIM &&
            race.skill.activeKillHeal > 0.0 &&
            skillService.isSkillActive(killer.uniqueId, RaceActiveSkillType.GRASP_OF_HELHEIM) &&
            !killer.isDead
        ) {
            val maxHp = killer.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
            killer.health = (killer.health + race.skill.activeKillHeal).coerceAtMost(maxHp)
            killer.world.spawnParticle(Particle.SOUL_FIRE_FLAME, killer.location.add(0.0, 1.0, 0.0), 10, 0.35, 0.4, 0.35, 0.02)
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onExpChange(event: PlayerExpChangeEvent) {
        if (event.amount <= 0) return
        val race = raceManager.getEffectivePlayerRace(event.player.uniqueId) ?: return
        if (race.utility.xpOrbBonus <= 0.0) return
        event.amount = (event.amount * (1.0 + race.utility.xpOrbBonus)).toInt().coerceAtLeast(event.amount)
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onFoodLevelChange(event: FoodLevelChangeEvent) {
        val player = event.entity as? Player ?: return
        if (event.foodLevel >= player.foodLevel) return
        if (!player.isGliding && !skillService.isSkillActive(player.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)) return
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
        if (race.utility.glideNoHungerDrain) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPlayerFish(event: PlayerFishEvent) {
        if (event.state != PlayerFishEvent.State.CAUGHT_FISH) return
        val player = event.player
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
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
        val race = raceManager.getEffectivePlayerRace(driver.uniqueId) ?: return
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
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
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

        if (race.utility.goldenFortuneChance > 0.0 && isNaturalOre(type)) {
            if (ThreadLocalRandom.current().nextDouble() < race.utility.goldenFortuneChance) {
                val nuggets = ItemStack.of(Material.GOLD_NUGGET, ThreadLocalRandom.current().nextInt(1, 3))
                block.world.dropItemNaturally(block.location.add(0.5, 0.3, 0.5), nuggets)
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onPlayerTrade(event: PlayerTradeEvent) {
        val player = event.player
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
        val payoutBonus = race.utility.tradePayoutBonus
        if (payoutBonus > 0.0) {
            if (hooks.economy.available) {
                val baseAmount = 10.0 * payoutBonus
                hooks.economy.deposit(player, baseAmount)
            } else if (ThreadLocalRandom.current().nextDouble() < payoutBonus) {
                val overflow = player.inventory.addItem(ItemStack.of(Material.EMERALD, 1))
                overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
            }
        }
        if (race.utility.goldenFortuneChance > 0.0 &&
            ThreadLocalRandom.current().nextDouble() < race.utility.goldenFortuneChance
        ) {
            val nuggets = ItemStack.of(Material.GOLD_NUGGET, ThreadLocalRandom.current().nextInt(1, 3))
            val overflow = player.inventory.addItem(nuggets)
            overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEnchantItem(event: EnchantItemEvent) {
        val player = event.enchanter
        val race = raceManager.getEffectivePlayerRace(player.uniqueId) ?: return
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onToggleSneak(event: PlayerToggleSneakEvent) {
        if (!event.isSneaking) return
        val skillSettings = registry.settings.activeSkill
        if (!skillSettings.doubleSneakTrigger) return

        val player = event.player
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        if (race.skill.type == RaceActiveSkillType.NONE) return

        val now = System.currentTimeMillis()
        val previous = lastSneakStartMs[player.uniqueId]
        if (previous != null && (now - previous) <= skillSettings.doubleSneakWindowMs) {
            lastSneakStartMs.remove(player.uniqueId)
            skillService.trigger(player)
        } else {
            lastSneakStartMs[player.uniqueId] = now
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onSwapHand(event: PlayerSwapHandItemsEvent) {
        if (!registry.settings.activeSkill.sneakSwapTrigger) return
        val player = event.player
        if (!player.isSneaking) return
        val race = raceManager.getPlayerRace(player.uniqueId) ?: return
        if (race.skill.type == RaceActiveSkillType.NONE) return

        event.isCancelled = true
        skillService.trigger(player)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onInteractRebirthOrRune(event: PlayerInteractEvent) {
        if (event.hand != EquipmentSlot.HAND) return
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val item = event.item ?: return
        val player = event.player

        val runeRaceId = raceManager.getUpgradeRuneRaceId(item)
        if (runeRaceId != null) {
            event.isCancelled = true
            handleRuneUse(player, runeRaceId, requiredCurrentTier = RaceTier.MIN)
            return
        }

        val tier3RuneRaceId = raceManager.getTier3RuneRaceId(item)
        if (tier3RuneRaceId != null) {
            event.isCancelled = true
            handleRuneUse(player, tier3RuneRaceId, requiredCurrentTier = RaceTier.TIER_II)
            return
        }

        val masterRuneRaceId = raceManager.getMasterRuneRaceId(item)
        if (masterRuneRaceId != null) {
            event.isCancelled = true
            handleRuneUse(player, masterRuneRaceId, requiredCurrentTier = RaceTier.TIER_III)
            return
        }

        if (!raceManager.isRebirthDraught(item)) return
        if (!canStartRebirth(player)) {
            event.isCancelled = true
            return
        }
        if (isDrinkableOrEdible(item.type)) return

        event.isCancelled = true
        if (!raceManager.consumeOneRebirthDraught(player)) return
        startRebirthFlow(player)
    }

    private fun handleRuneUse(player: Player, runeRaceId: String, requiredCurrentTier: Int) {
        val current = raceManager.getPlayerRace(player.uniqueId)
        val targetRace = registry.get(runeRaceId)
        val runeDisplay = targetRace?.displayName?.replace(Regex("<[^>]+>"), "") ?: runeRaceId
        if (current == null || current.id != runeRaceId) {
            messages.send(
                player,
                "races.tier-wrong-race",
                MessageService.placeholder("race", runeDisplay),
            )
            return
        }
        if (current.legendary) {
            messages.send(player, "races.tier-legendary-max")
            return
        }
        val currentTier = raceManager.getPlayerTier(player.uniqueId)
        if (currentTier >= RaceTier.MASTER) {
            messages.send(
                player,
                "races.tier-already-max",
                MessageService.placeholder("race", runeDisplay),
            )
            return
        }
        if (currentTier != requiredCurrentTier) {
            val masterName = current.masterRuneName ?: "Master Rune ($runeDisplay)"
            when (requiredCurrentTier) {
                RaceTier.MIN -> {
                    if (currentTier >= RaceTier.TIER_III) {
                        messages.send(
                            player,
                            "races.tier-requires-master-rune",
                            MessageService.placeholder("race", runeDisplay),
                            MessageService.placeholder("master_rune", masterName),
                        )
                    } else {
                        messages.send(
                            player,
                            "races.tier-requires-tier1-for-tier2",
                            MessageService.placeholder("race", runeDisplay),
                            MessageService.placeholder("tier", RaceTier.displayName(currentTier)),
                        )
                    }
                }
                RaceTier.TIER_II -> {
                    if (currentTier >= RaceTier.TIER_III) {
                        messages.send(
                            player,
                            "races.tier-requires-master-rune",
                            MessageService.placeholder("race", runeDisplay),
                            MessageService.placeholder("master_rune", masterName),
                        )
                    } else {
                        messages.send(
                            player,
                            "races.tier-requires-tier2-for-tier3",
                            MessageService.placeholder("race", runeDisplay),
                            MessageService.placeholder("tier", RaceTier.displayName(currentTier)),
                        )
                    }
                }
                else -> {
                    messages.send(
                        player,
                        "races.tier-requires-tier3",
                        MessageService.placeholder("race", runeDisplay),
                        MessageService.placeholder("tier", RaceTier.displayName(currentTier)),
                    )
                }
            }
            return
        }
        val consumed = when (requiredCurrentTier) {
            RaceTier.MIN -> raceManager.consumeOneUpgradeRune(player, runeRaceId)
            RaceTier.TIER_II -> raceManager.consumeOneTier3Rune(player, runeRaceId)
            else -> raceManager.consumeOneMasterRune(player, runeRaceId)
        }
        if (!consumed) return
        raceManager.upgradePlayerTier(player, requiredCurrentTier)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onConsumeRebirth(event: PlayerItemConsumeEvent) {
        if (!raceManager.isRebirthDraught(event.item)) return
        val player = event.player
        if (!canStartRebirth(player)) {
            event.isCancelled = true
            return
        }
        startRebirthFlow(player)
    }

    private fun canStartRebirth(player: Player): Boolean {
        val current = raceManager.getPlayerRace(player.uniqueId)
        if (current != null && current.legendary && !registry.settings.rebirth.allowChangeFromLegendary) {
            messages.send(
                player,
                "races.rebirth-legendary-locked",
                MessageService.placeholder("race", current.displayName.replace(Regex("<[^>]+>"), "").ifBlank { current.id }),
            )
            return false
        }
        val remaining = raceManager.remainingRebirthCooldownSeconds(player)
        if (remaining > 0L) {
            messages.send(
                player,
                "races.rebirth-cooldown",
                MessageService.placeholder("remaining", formatSeconds(remaining)),
            )
            return false
        }
        return true
    }

    private fun startRebirthFlow(player: Player) {
        skillService.clearAura(player.uniqueId)
        raceManager.beginRebirth(player)
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (player.isOnline) {
                    selectionUi.open(player, isRebirth = true)
                }
            },
        )
    }

    private fun isDrinkableOrEdible(material: Material): Boolean =
        material == Material.POTION ||
            material == Material.MILK_BUCKET ||
            material == Material.HONEY_BOTTLE ||
            material.isEdible

    private fun formatSeconds(seconds: Long): String {
        val hours = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return when {
            hours > 0 -> "${hours}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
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

    private fun findHighestAllyAuraReduction(victim: Player): Double {
        var best = 0.0
        for (other in victim.world.players) {
            if (other.uniqueId == victim.uniqueId) continue
            if (!skillService.isAlly(other, victim)) continue
            val race = raceManager.getEffectivePlayerRace(other.uniqueId) ?: continue
            val reduction = race.combat.allyAuraDamageReduction
            if (reduction <= best) continue
            val radius = race.combat.allyAuraRadius
            if (other.location.distanceSquared(victim.location) <= radius * radius) {
                best = reduction
            }
        }
        return best
    }

    private fun isStandingOnFloraBlock(player: Player): Boolean {
        val below = player.location.block.getRelative(BlockFace.DOWN).type
        return below == Material.GRASS_BLOCK ||
            below == Material.MOSS_BLOCK ||
            Tag.DIRT.isTagged(below) ||
            Tag.LOGS.isTagged(below)
    }

    private fun isRangedOrSpearKill(killer: Player, lastDamage: EntityDamageEvent?): Boolean {
        if (lastDamage is EntityDamageByEntityEvent && lastDamage.damager is Projectile) return true
        val mainHand = killer.inventory.itemInMainHand.type
        return mainHand == Material.TRIDENT ||
            mainHand == Material.BOW ||
            mainHand == Material.CROSSBOW ||
            mainHand.name.endsWith("_SPEAR")
    }

    private fun isForestBiome(biomeKey: String): Boolean =
        "forest" in biomeKey || "taiga" in biomeKey || "grove" in biomeKey

    private fun isNaturalOre(material: Material): Boolean =
        material.name.endsWith("_ORE") || material == Material.ANCIENT_DEBRIS

    companion object {
        private val BIFROST_IMMUNE_DEBUFFS = setOf(
            PotionEffectType.POISON,
            PotionEffectType.WITHER,
            PotionEffectType.SLOWNESS,
            PotionEffectType.WEAKNESS,
            PotionEffectType.BLINDNESS,
            PotionEffectType.DARKNESS,
            PotionEffectType.MINING_FATIGUE,
            PotionEffectType.NAUSEA,
            PotionEffectType.LEVITATION,
        )

        private val EXTENDABLE_POTION_CAUSES = setOf(
            EntityPotionEffectEvent.Cause.POTION_DRINK,
            EntityPotionEffectEvent.Cause.POTION_SPLASH,
            EntityPotionEffectEvent.Cause.AREA_EFFECT_CLOUD,
            EntityPotionEffectEvent.Cause.FOOD,
            EntityPotionEffectEvent.Cause.ARROW,
        )

        private val BENEFICIAL_POTION_TYPES = setOf(
            PotionEffectType.SPEED,
            PotionEffectType.HASTE,
            PotionEffectType.STRENGTH,
            PotionEffectType.REGENERATION,
            PotionEffectType.RESISTANCE,
            PotionEffectType.FIRE_RESISTANCE,
            PotionEffectType.WATER_BREATHING,
            PotionEffectType.INVISIBILITY,
            PotionEffectType.NIGHT_VISION,
            PotionEffectType.HEALTH_BOOST,
            PotionEffectType.ABSORPTION,
            PotionEffectType.SATURATION,
            PotionEffectType.LUCK,
            PotionEffectType.SLOW_FALLING,
            PotionEffectType.CONDUIT_POWER,
            PotionEffectType.DOLPHINS_GRACE,
            PotionEffectType.JUMP_BOOST,
            PotionEffectType.HERO_OF_THE_VILLAGE,
        )
    }
}
