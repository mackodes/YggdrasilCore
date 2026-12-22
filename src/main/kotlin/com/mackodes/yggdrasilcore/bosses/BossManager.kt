package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.ActiveDisplayRig
import com.mackodes.yggdrasilcore.core.model.DisplayEntityRigProvider
import com.mackodes.yggdrasilcore.core.model.RigPose
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

class ActiveBoss(
    val instanceId: UUID,
    val definition: BossDefinition,
    val entity: LivingEntity,
    val rig: ActiveDisplayRig,
    val bossBar: BossBar,
    val tracker: BossContributionTracker,
    val spawnedAtMillis: Long,
    val damageMultiplier: Double = 1.0,
    val incomingDamageScale: Double = 1.0,
) {
    var animTick: Int = 0
    var phaseTwo: Boolean = false
    var pose: RigPose = RigPose.IDLE
        private set
    var poseResetAtTick: Int = 0
        private set
    var nextAbilityTick: Int = 36
    var lastAbility: BossAbilityType? = null
    val barViewers: MutableSet<UUID> = hashSetOf()
    private val scheduledTasks = mutableListOf<BukkitTask>()

    fun isAlive(): Boolean = entity.isValid && !entity.isDead

    fun setPose(newPose: RigPose, durationTicks: Int) {
        pose = newPose
        poseResetAtTick = animTick + durationTicks.coerceAtLeast(2)
    }

    fun updatePoseExpiry() {
        if (pose != RigPose.IDLE && animTick >= poseResetAtTick) {
            pose = RigPose.IDLE
        }
    }

    fun trackTask(task: BukkitTask) {
        scheduledTasks += task
    }

    fun cleanup() {
        scheduledTasks.forEach { it.cancel() }
        scheduledTasks.clear()
        rig.destroy()
        barViewers.forEach { viewerId ->
            Bukkit.getPlayer(viewerId)?.hideBossBar(bossBar)
        }
        barViewers.clear()
    }
}

sealed interface BossSpawnResult {
    data class Success(val boss: ActiveBoss) : BossSpawnResult
    data object Disabled : BossSpawnResult
    data class CapReached(val active: Int, val max: Int) : BossSpawnResult
    data object InvalidLocation : BossSpawnResult
}

class BossManager(
    private val plugin: Plugin,
    private val registry: BossRegistry,
    private val rigProvider: DisplayEntityRigProvider,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val hooks: HookRegistry,
    private val keys: PluginKeys,
    private val messages: MessageService,
) {
    private val activeByEntityId = ConcurrentHashMap<UUID, ActiveBoss>()
    private val abilityExecutor = BossAbilityExecutor(plugin)
    private var tickTask: BukkitTask? = null

    fun start() {
        rigProvider.purgeOrphans(plugin.server.worlds, activeOwnerIds())
        startTicker()
    }

    fun reload() {
        startTicker()
    }

    fun stop() {
        tickTask?.cancel()
        tickTask = null
        killAll()
    }

    fun activeBosses(): List<ActiveBoss> = activeByEntityId.values.toList()

    fun getByEntity(entityId: UUID): ActiveBoss? = activeByEntityId[entityId]

    fun onPlayerJoin(player: Player) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(player)
        activeByEntityId.values.forEach { boss ->
            applyCrossPlayVisibility(player, isBedrock, boss.definition, boss.rig)
        }
    }

    fun spawn(definition: BossDefinition, location: Location): BossSpawnResult {
        if (!definition.enabled) return BossSpawnResult.Disabled
        val world = location.world ?: return BossSpawnResult.InvalidLocation
        val maxActive = registry.settings.maxActiveBosses
        if (activeByEntityId.size >= maxActive) {
            return BossSpawnResult.CapReached(activeByEntityId.size, maxActive)
        }

        val nearbyCount = countNearbyPlayers(location, registry.settings.scaling.scanRadius).coerceAtLeast(1)
        val healthMult = registry.settings.scaling.healthMultiplier(nearbyCount)
        val damageMult = registry.settings.scaling.damageMultiplier(nearbyCount)

        val instanceId = UUID.randomUUID()
        val spawned = world.spawnEntity(location, definition.carrier) as? LivingEntity
            ?: return BossSpawnResult.InvalidLocation

        val incomingDamageScale = configureCarrier(spawned, definition, instanceId, healthMult, damageMult)
        val rig = rigProvider.spawn(instanceId, spawned.location, definition.rig)
        val bar = BossBar.bossBar(
            messages.parse("${definition.displayName} <gray>— ${definition.subtitle}</gray>"),
            1.0f,
            definition.bossBarColor,
            BossBar.Overlay.NOTCHED_10,
        )

        val active = ActiveBoss(
            instanceId = instanceId,
            definition = definition,
            entity = spawned,
            rig = rig,
            bossBar = bar,
            tracker = BossContributionTracker(),
            spawnedAtMillis = System.currentTimeMillis(),
            damageMultiplier = damageMult,
            incomingDamageScale = incomingDamageScale,
        )
        active.setPose(RigPose.ROAR, 28)
        activeByEntityId[spawned.uniqueId] = active

        plugin.server.onlinePlayers.forEach { player ->
            val isBedrock = hooks.bedrock.isBedrockPlayer(player)
            applyCrossPlayVisibility(player, isBedrock, definition, rig)
        }

        world.playSound(location, Sound.ENTITY_WITHER_SPAWN, 1.4f, 0.75f)
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, location.clone().add(0.0, 1.6, 0.0), 38, 1.1, 1.3, 1.1, 0.15)

        if (registry.settings.announceSpawn) {
            Bukkit.broadcast(
                messages.prefixed(
                    "bosses.spawn-broadcast",
                    MessageService.componentPlaceholder("boss", messages.parse(definition.displayName)),
                    MessageService.placeholder("subtitle", definition.subtitle),
                    MessageService.placeholder("world", world.name),
                    MessageService.placeholder("x", location.blockX.toString()),
                    MessageService.placeholder("y", location.blockY.toString()),
                    MessageService.placeholder("z", location.blockZ.toString()),
                ),
            )
        }
        return BossSpawnResult.Success(active)
    }

    fun handleDefeat(boss: ActiveBoss, slayer: Player?) {
        if (activeByEntityId.remove(boss.entity.uniqueId) == null) return
        val deathLoc = boss.entity.location.clone()
        val world = deathLoc.world
        boss.cleanup()

        world?.playSound(deathLoc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 0.9f)
        world?.spawnParticle(Particle.TOTEM_OF_UNDYING, deathLoc.clone().add(0.0, 1.5, 0.0), 45, 1.2, 1.2, 1.2, 0.2)

        val summary = boss.tracker.resolve(
            minShare = registry.settings.minContributionPercent,
            slayerId = slayer?.uniqueId,
            slayerName = slayer?.name,
        )

        summary.champion?.let { champ ->
            Bukkit.getPlayer(champ.playerId)?.let { player ->
                grantRewards(player, boss.definition.topRewards)
                messages.send(
                    player,
                    "bosses.reward-champion",
                    MessageService.placeholder("boss", boss.definition.plainName),
                    MessageService.placeholder("share", champ.sharePercent.toString()),
                )
            }
        }

        summary.participants.forEach { participant ->
            Bukkit.getPlayer(participant.playerId)?.let { player ->
                grantRewards(player, boss.definition.participantRewards)
                messages.send(
                    player,
                    "bosses.reward-participant",
                    MessageService.placeholder("boss", boss.definition.plainName),
                    MessageService.placeholder("share", participant.sharePercent.toString()),
                )
            }
        }

        if (registry.settings.announceDefeat) {
            val championName = summary.champion?.playerName ?: (slayer?.name ?: "Midgard")
            val share = summary.champion?.sharePercent ?: 100
            Bukkit.broadcast(
                messages.prefixed(
                    "bosses.defeated-broadcast",
                    MessageService.componentPlaceholder("boss", messages.parse(boss.definition.displayName)),
                    MessageService.placeholder("champion", championName),
                    MessageService.placeholder("share", share.toString()),
                ),
            )
        }
    }

    fun removePlayerFromBars(player: Player) {
        activeByEntityId.values.forEach { boss ->
            if (boss.barViewers.remove(player.uniqueId)) {
                player.hideBossBar(boss.bossBar)
            }
        }
    }

    fun killAll(): Pair<Int, Int> {
        val snapshot = activeByEntityId.values.toList()
        activeByEntityId.clear()
        snapshot.forEach { boss ->
            boss.cleanup()
            if (boss.entity.isValid) {
                boss.entity.remove()
            }
        }
        val orphans = rigProvider.purgeOrphans(plugin.server.worlds, emptySet())
        return snapshot.size to orphans
    }

    private fun startTicker() {
        tickTask?.cancel()
        val interval = registry.settings.rigSyncIntervalTicks
        tickTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickAll(interval.toInt()) },
            interval,
            interval,
        )
    }

    private fun tickAll(stepTicks: Int) {
        if (activeByEntityId.isEmpty()) return
        val now = System.currentTimeMillis()
        val timeoutMs = registry.settings.despawnTimeoutSeconds * 1000L
        val barRangeSq = registry.settings.bossBarRange * registry.settings.bossBarRange
        val aggroRange = registry.settings.aggroRange

        val iterator = activeByEntityId.entries.iterator()
        while (iterator.hasNext()) {
            val (_, boss) = iterator.next()
            if (!boss.isAlive()) {
                boss.cleanup()
                iterator.remove()
                continue
            }

            if (now - boss.spawnedAtMillis >= timeoutMs) {
                despawnBoss(boss)
                iterator.remove()
                continue
            }

            boss.animTick += stepTicks
            boss.updatePoseExpiry()

            val maxHealth = boss.entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: boss.definition.maxHealth
            val hpRatio = (boss.entity.health / maxHealth.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)

            if (!boss.phaseTwo && hpRatio <= boss.definition.phaseTwoThreshold) {
                triggerPhaseTwo(boss)
            }

            boss.bossBar.progress(hpRatio.toFloat())
            updateBossBarViewers(boss, barRangeSq)

            val nearbyPlayers = findTargetsInRange(boss.entity.location, aggroRange)
            val nearestTarget = nearbyPlayers.minByOrNull { it.location.distanceSquared(boss.entity.location) }
            val mob = boss.entity as? Mob
            if (mob != null && nearestTarget != null && mob.target != nearestTarget) {
                mob.target = nearestTarget
            }

            if (nearbyPlayers.isNotEmpty() && boss.animTick >= boss.nextAbilityTick) {
                castNextAbility(boss, nearbyPlayers)
            }

            if (registry.settings.ambientAuraParticles && boss.animTick % 10 == 0) {
                emitAmbientAura(boss)
            }

            if (boss.definition.invisibleCarrier && boss.animTick % 40 == 0) {
                boss.entity.addPotionEffect(
                    PotionEffect(PotionEffectType.INVISIBILITY, 120, 0, false, false, false),
                )
            }
            if (boss.entity.fireTicks > 0) {
                boss.entity.fireTicks = 0
            }

            boss.rig.sync(boss.entity.location, boss.pose, boss.animTick, boss.phaseTwo, boss.entity.bodyYaw)
        }
    }

    private fun emitAmbientAura(boss: ActiveBoss) {
        val loc = boss.entity.location
        val world = loc.world ?: return
        val h = boss.entity.height.coerceAtLeast(1.5)
        val w = boss.entity.width.coerceAtLeast(0.8)
        val count = if (boss.phaseTwo) 10 else 6
        world.spawnParticle(
            boss.definition.ambientParticle,
            loc.clone().add(0.0, h * 0.52, 0.0),
            count,
            w * 0.55,
            h * 0.35,
            w * 0.55,
            0.02,
        )
    }

    private fun triggerPhaseTwo(boss: ActiveBoss) {
        boss.phaseTwo = true
        boss.setPose(RigPose.ROAR, 30)
        boss.bossBar.color(boss.definition.phaseTwoColor)
        boss.bossBar.name(
            messages.parse("${boss.definition.displayName} <dark_red>[Phase II]</dark_red> <gray>— ${boss.definition.subtitle}</gray>"),
        )
        val loc = boss.entity.location
        loc.world?.playSound(loc, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.6f, 0.7f)
        loc.world?.spawnParticle(Particle.EXPLOSION, loc.clone().add(0.0, 1.6, 0.0), 4, 1.2, 1.0, 1.2, 0.0)
        loc.world?.spawnParticle(Particle.SOUL_FIRE_FLAME, loc.clone().add(0.0, 1.2, 0.0), 34, 1.5, 1.2, 1.5, 0.08)

        if (registry.settings.announcePhaseTwo) {
            Bukkit.broadcast(
                messages.prefixed(
                    "bosses.phase-two-broadcast",
                    MessageService.componentPlaceholder("boss", messages.parse(boss.definition.displayName)),
                ),
            )
        }
    }

    private fun castNextAbility(boss: ActiveBoss, nearbyPlayers: List<Player>) {
        val pool = if (boss.phaseTwo) boss.definition.phaseTwoAbilities else boss.definition.phaseOneAbilities
        if (pool.isEmpty()) return

        val rng = ThreadLocalRandom.current()
        val origin = boss.entity.location
        val rangedPlayers = nearbyPlayers.filter { it.location.distanceSquared(origin) > 81.0 }
        val target = if (rangedPlayers.isNotEmpty() && rng.nextDouble() < 0.65) {
            rangedPlayers[rng.nextInt(rangedPlayers.size)]
        } else {
            nearbyPlayers[rng.nextInt(nearbyPlayers.size)]
        }

        val targetDistSq = target.location.distanceSquared(origin)
        val filteredPool = if (targetDistSq > 81.0) {
            pool.filter { it.isRanged }.ifEmpty { pool }
        } else {
            pool
        }
        val candidates = if (filteredPool.size > 1 && boss.lastAbility != null) {
            filteredPool.filter { it != boss.lastAbility }
        } else {
            filteredPool
        }
        val chosen = candidates[rng.nextInt(candidates.size)]
        boss.lastAbility = chosen
        val cd = if (boss.phaseTwo) boss.definition.phaseTwoCooldownTicks else boss.definition.abilityCooldownTicks
        boss.nextAbilityTick = boss.animTick + cd.toInt()
        abilityExecutor.execute(boss, chosen, target)
    }

    private fun updateBossBarViewers(boss: ActiveBoss, rangeSq: Double) {
        val world = boss.entity.world
        val center = boss.entity.location
        val shouldSee = hashSetOf<UUID>()

        world.players.forEach { player ->
            if (player.location.distanceSquared(center) <= rangeSq) {
                shouldSee += player.uniqueId
                if (boss.barViewers.add(player.uniqueId)) {
                    player.showBossBar(boss.bossBar)
                }
            }
        }

        val iterator = boss.barViewers.iterator()
        while (iterator.hasNext()) {
            val viewerId = iterator.next()
            if (viewerId !in shouldSee) {
                Bukkit.getPlayer(viewerId)?.hideBossBar(boss.bossBar)
                iterator.remove()
            }
        }
    }

    private fun findTargetsInRange(center: Location, range: Double): List<Player> {
        val world = center.world ?: return emptyList()
        val maxSq = range * range
        return world.players.filter { player ->
            player.isValid &&
                !player.isDead &&
                player.gameMode != GameMode.CREATIVE &&
                player.gameMode != GameMode.SPECTATOR &&
                player.location.distanceSquared(center) <= maxSq
        }
    }

    private fun countNearbyPlayers(center: Location, radius: Double): Int =
        findTargetsInRange(center, radius).size

    private fun despawnBoss(boss: ActiveBoss) {
        boss.cleanup()
        if (boss.entity.isValid) {
            boss.entity.remove()
        }
        Bukkit.broadcast(
            messages.prefixed(
                "bosses.despawned",
                MessageService.componentPlaceholder("boss", messages.parse(boss.definition.displayName)),
            ),
        )
    }

    private fun grantRewards(player: Player, drops: List<BossRewardDrop>) {
        val rng = ThreadLocalRandom.current()
        drops.forEach { drop ->
            if (drop.chance < 1.0 && rng.nextDouble() > drop.chance) return@forEach
            val amount = if (drop.max > drop.min) rng.nextInt(drop.min, drop.max + 1) else drop.min
            val stack = itemGrantRegistry.resolve(drop.item, amount) ?: return@forEach
            val overflow = player.inventory.addItem(stack)
            overflow.values.forEach { remaining ->
                player.world.dropItemNaturally(player.location, remaining)
            }
        }
    }

    private fun configureCarrier(
        entity: LivingEntity,
        def: BossDefinition,
        instanceId: UUID,
        healthMultiplier: Double,
        damageMultiplier: Double,
    ): Double {
        entity.isPersistent = false
        entity.isSilent = false
        entity.customName(messages.parse(def.displayName))
        entity.isCustomNameVisible = true

        val desiredMaxHealth = def.maxHealth * healthMultiplier
        entity.getAttribute(Attribute.MAX_HEALTH)?.baseValue = desiredMaxHealth
        val actualMaxHealth = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: def.maxHealth
        entity.health = actualMaxHealth
        val incomingDamageScale = if (desiredMaxHealth > actualMaxHealth && actualMaxHealth > 0.0) {
            (actualMaxHealth / desiredMaxHealth).coerceIn(0.15, 1.0)
        } else {
            1.0
        }

        entity.getAttribute(Attribute.ATTACK_DAMAGE)?.baseValue = def.attackDamage * damageMultiplier
        entity.getAttribute(Attribute.ARMOR)?.baseValue = def.armor
        entity.getAttribute(Attribute.ARMOR_TOUGHNESS)?.baseValue = def.armorToughness
        entity.getAttribute(Attribute.MOVEMENT_SPEED)?.baseValue = def.movementSpeed
        entity.getAttribute(Attribute.KNOCKBACK_RESISTANCE)?.baseValue = def.knockbackResistance
        entity.getAttribute(Attribute.SCALE)?.baseValue = def.scale
        entity.getAttribute(Attribute.FOLLOW_RANGE)?.baseValue = registry.settings.aggroRange

        if (def.invisibleCarrier) {
            entity.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 200, 0, false, false, false))
        }

        val pdc = entity.persistentDataContainer
        pdc.set(keys.bossId, PersistentDataType.STRING, def.id)
        pdc.set(keys.bossInstanceId, PersistentDataType.STRING, instanceId.toString())
        return incomingDamageScale
    }

    private fun applyCrossPlayVisibility(
        player: Player,
        isBedrock: Boolean,
        def: BossDefinition,
        rig: ActiveDisplayRig,
    ) {
        if (isBedrock) {
            if (registry.settings.hideDisplayRigFromBedrock || def.rig.bedrockAttachable != null) {
                rig.hideFrom(plugin, player)
            }
        } else {
            rig.hideBedrockModelFrom(plugin, player)
        }
    }

    private fun activeOwnerIds(): Set<UUID> =
        activeByEntityId.values.mapTo(HashSet()) { it.instanceId }
}
