package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import org.bukkit.Color
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Enemy
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.Stray
import org.bukkit.entity.WitherSkeleton
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

class RaceSkillService(
    private val plugin: Plugin,
    private val raceManager: RaceManager,
    private val profileCache: PlayerProfileCache,
    private val messages: MessageService,
    private val hooks: HookRegistry,
    private val bonusService: BonusModifierService? = null,
    private val keys: PluginKeys? = null,
) {
    private data class DecoyEntry(
        val stand: ArmorStand,
        val ownerId: UUID,
        val explosionDamage: Double,
        val explosionRadius: Double,
        val expiresAtMs: Long,
        var detonated: Boolean = false,
    )

    private data class ActiveSkillAura(
        val type: RaceActiveSkillType,
        var expiresAtMs: Long,
        val dust: Particle.DustOptions,
        val accent: Particle?,
        val colorHex: String,
        var angle: Double = 0.0,
        var extendedTicks: Int = 0,
        var tickCount: Int = 0,
    )

    data class JudgmentMark(
        val casterId: UUID,
        val bonusFraction: Double,
        val suppressCrits: Boolean,
        val expiresAtMs: Long,
    )

    data class SeerMark(
        val casterId: UUID,
        val bonusFraction: Double,
        val expiresAtMs: Long,
    )

    data class AmbushState(
        val multiplier: Double,
        val armorPierce: Double,
        val expiresAtMs: Long,
    )

    private data class AllyShield(
        val reduction: Double,
        val expiresAtMs: Long,
    )

    private val activeDecoys = ConcurrentHashMap<UUID, DecoyEntry>()
    private val decoysByStandId = ConcurrentHashMap<UUID, DecoyEntry>()
    private val activeAuras = ConcurrentHashMap<UUID, ActiveSkillAura>()
    private val firstSkillHitArmed = ConcurrentHashMap<UUID, RaceActiveSkillType>()
    private val judgmentMarks = ConcurrentHashMap<UUID, JudgmentMark>()
    private val seerMarks = ConcurrentHashMap<UUID, SeerMark>()
    private val ambushArmed = ConcurrentHashMap<UUID, AmbushState>()
    private val allyShields = ConcurrentHashMap<UUID, AllyShield>()
    private val activeThralls = ConcurrentHashMap<UUID, MutableList<LivingEntity>>()
    private val foresightDodgeExpiry = ConcurrentHashMap<UUID, Long>()
    private val tempestHitCounter = ConcurrentHashMap<UUID, Int>()
    private val ironbarkRecoilCooldown = ConcurrentHashMap<UUID, Long>()
    private val targetPolicy = RaceTargetPolicy()
    private val chainGuard = ConcurrentHashMap.newKeySet<UUID>()
    private val skillCastListeners = ConcurrentHashMap<String, (Player) -> Unit>()
    private var auraTask: BukkitTask? = null

    fun registerSkillCastListener(key: String, listener: (Player) -> Unit) {
        skillCastListeners[key] = listener
    }

    fun unregisterSkillCastListener(key: String) {
        skillCastListeners.remove(key)
    }

    fun start() {
        stop()
        auraTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickAuras() },
            10L,
            10L,
        )
    }

    fun stop() {
        auraTask?.cancel()
        auraTask = null
        cleanupAll()
    }

    fun hasActiveAura(playerId: UUID): Boolean {
        val aura = activeAuras[playerId] ?: return false
        if (aura.expiresAtMs <= System.currentTimeMillis()) {
            activeAuras.remove(playerId, aura)
            return false
        }
        return true
    }

    fun isSkillActive(playerId: UUID, type: RaceActiveSkillType): Boolean {
        val aura = activeAuras[playerId] ?: return false
        if (aura.expiresAtMs <= System.currentTimeMillis()) {
            activeAuras.remove(playerId, aura)
            return false
        }
        return aura.type == type
    }

    fun armFirstSkillHit(playerId: UUID, type: RaceActiveSkillType) {
        firstSkillHitArmed[playerId] = type
    }

    fun consumeFirstSkillHit(playerId: UUID, type: RaceActiveSkillType): Boolean {
        if (!isSkillActive(playerId, type)) {
            firstSkillHitArmed.remove(playerId, type)
            return false
        }
        return firstSkillHitArmed.remove(playerId, type)
    }

    fun clearAura(playerId: UUID) {
        activeAuras.remove(playerId)
        firstSkillHitArmed.remove(playerId)
        ambushArmed.remove(playerId)
        allyShields.remove(playerId)
        foresightDodgeExpiry.remove(playerId)
        tempestHitCounter.remove(playerId)
        ironbarkRecoilCooldown.remove(playerId)
        targetPolicy.clearPlayer(playerId)
        judgmentMarks.entries.removeIf { it.value.casterId == playerId }
        seerMarks.entries.removeIf { it.value.casterId == playerId }
        removeThrallsFor(playerId)
    }

    fun recordPvpHit(a: UUID, b: UUID) {
        targetPolicy.recordPvpHit(a, b)
    }

    fun isAlly(caster: Player, other: Player): Boolean =
        targetPolicy.isAlly(caster, other)

    fun isHostileTarget(caster: Player, entity: LivingEntity): Boolean =
        targetPolicy.isHostileTarget(caster, entity, keys)

    fun tryConsumeForesightDodge(playerId: UUID): Boolean {
        val expiresAt = foresightDodgeExpiry.remove(playerId) ?: return false
        return expiresAt > System.currentTimeMillis()
    }

    fun incrementTempestHitAndCheckBolt(playerId: UUID): Boolean {
        val next = (tempestHitCounter[playerId] ?: 0) + 1
        return if (next >= 3) {
            tempestHitCounter[playerId] = 0
            true
        } else {
            tempestHitCounter[playerId] = next
            false
        }
    }

    fun tryTriggerIronbarkRecoil(casterId: UUID, cooldownMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val readyAt = ironbarkRecoilCooldown[casterId] ?: 0L
        if (now < readyAt) return false
        ironbarkRecoilCooldown[casterId] = now + cooldownMs
        return true
    }

    fun getJudgmentMark(entityId: UUID): JudgmentMark? {
        val mark = judgmentMarks[entityId] ?: return null
        if (mark.expiresAtMs <= System.currentTimeMillis()) {
            judgmentMarks.remove(entityId, mark)
            return null
        }
        return mark
    }

    fun getSeerMark(entityId: UUID, attackerId: UUID): SeerMark? {
        val mark = seerMarks[entityId] ?: return null
        if (mark.expiresAtMs <= System.currentTimeMillis()) {
            seerMarks.remove(entityId, mark)
            return null
        }
        return if (mark.casterId == attackerId) mark else null
    }

    fun consumeAmbush(playerId: UUID): AmbushState? {
        val state = ambushArmed.remove(playerId) ?: return null
        if (state.expiresAtMs <= System.currentTimeMillis()) return null
        return state
    }

    fun getAllyShieldReduction(playerId: UUID): Double {
        val shield = allyShields[playerId] ?: return 0.0
        if (shield.expiresAtMs <= System.currentTimeMillis()) {
            allyShields.remove(playerId, shield)
            return 0.0
        }
        return shield.reduction
    }

    fun detonateDecoyByStandId(standId: UUID): Boolean {
        val entry = decoysByStandId.remove(standId) ?: return false
        activeDecoys.remove(entry.ownerId, entry)
        detonateDecoy(entry)
        return true
    }

    fun triggerChainLightning(
        caster: Player,
        initialTarget: LivingEntity,
        baseDamage: Double,
        skill: RaceActiveSkillConfig,
    ) {
        if (skill.chainTargets <= 0 || skill.chainDamageRatio <= 0.0) return
        if (!chainGuard.add(caster.uniqueId)) return
        try {
            val chainDamage = (baseDamage * skill.chainDamageRatio).coerceAtLeast(1.0)
            val targets = initialTarget.getNearbyEntities(skill.chainRange, skill.chainRange * 0.75, skill.chainRange)
                .filterIsInstance<LivingEntity>()
                .filter {
                    it.uniqueId != caster.uniqueId &&
                        it.uniqueId != initialTarget.uniqueId &&
                        !it.isDead &&
                        !isOwnedThrall(it, caster.uniqueId)
                }
                .take(skill.chainTargets)
            targets.forEach { target ->
                target.damage(chainDamage, caster)
                target.world.strikeLightningEffect(target.location)
                target.world.spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    target.location.add(0.0, 1.0, 0.0),
                    6,
                    0.25,
                    0.35,
                    0.25,
                    0.04,
                )
            }
        } finally {
            chainGuard.remove(caster.uniqueId)
        }
    }

    fun extendFuryOnKill(player: Player, skill: RaceActiveSkillConfig) {
        if (skill.killExtendTicks <= 0 || skill.maxExtendTicks <= 0) return
        val aura = activeAuras[player.uniqueId] ?: return
        val now = System.currentTimeMillis()
        if (aura.type != RaceActiveSkillType.BERSERKER_FURY || aura.expiresAtMs <= now) return
        val remainingExtend = (skill.maxExtendTicks - aura.extendedTicks).coerceAtLeast(0)
        val grantTicks = skill.killExtendTicks.coerceAtMost(remainingExtend)
        if (grantTicks <= 0) return

        aura.extendedTicks += grantTicks
        aura.expiresAtMs += grantTicks * 50L
        val newDurationTicks = ((aura.expiresAtMs - now) / 50L).toInt().coerceAtLeast(20)
        player.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, newDurationTicks, 0, true, false, true))
        player.addPotionEffect(PotionEffect(PotionEffectType.HASTE, newDurationTicks, 0, true, false, true))
        RaceSkillVisuals.playFuryExtendBurst(player)
    }

    private fun isOwnedThrall(entity: LivingEntity, ownerId: UUID): Boolean {
        val summonKey = keys?.raceSummonOwner ?: return false
        return entity.persistentDataContainer.get(summonKey, PersistentDataType.STRING) == ownerId.toString()
    }

    private fun removeThrallsFor(ownerId: UUID) {
        activeThralls.remove(ownerId)?.forEach { thrall ->
            if (thrall.isValid) thrall.remove()
        }
    }

    fun remainingCooldownSeconds(playerId: UUID, race: RaceDefinition): Long {
        if (race.skill.type == RaceActiveSkillType.NONE) return 0L
        val profile = profileCache.get(playerId) ?: return 0L
        val expiresAt = profile.getCooldownExpiry("race_skill:${race.id}")
        val remainingMs = expiresAt - System.currentTimeMillis()
        if (remainingMs <= 0L) return 0L
        return ceil(remainingMs / 1000.0).toLong().coerceAtLeast(1L)
    }

    fun trigger(player: Player): Boolean {
        val baseRace = raceManager.getPlayerRace(player.uniqueId)
        if (baseRace == null || baseRace.skill.type == RaceActiveSkillType.NONE) {
            messages.send(player, "races.skill-unavailable")
            return false
        }
        val race = raceManager.getEffectivePlayerRace(player.uniqueId)
        if (race == null) {
            messages.send(player, "races.suppressed-blocked")
            player.playSound(player.location, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.7f, 0.7f)
            return false
        }
        val skill = race.skill

        val remainingSeconds = remainingCooldownSeconds(player.uniqueId, race)
        if (remainingSeconds > 0L) {
            messages.send(
                player,
                "races.skill-cooldown",
                MessageService.placeholder("skill", skill.type.displayName),
                MessageService.placeholder("remaining", remainingSeconds.toString()),
            )
            return false
        }

        val cooldownKey = "race_skill:${race.id}"
        val now = System.currentTimeMillis()

        when (skill.type) {
            RaceActiveSkillType.VALKYRIE_ASCENT -> executeValkyrieAscent(player, skill, race.tier)
            RaceActiveSkillType.BERSERKER_FURY -> executeBerserkerFury(player, skill, race.tier)
            RaceActiveSkillType.HYMN_OF_RENEWAL -> executeHymnOfRenewal(player, skill, race.tier)
            RaceActiveSkillType.TEMPEST_SURGE -> executeTempestSurge(player, skill, race.tier)
            RaceActiveSkillType.WORLD_TREE_EMBRACE -> executeWorldTreeEmbrace(player, skill, race.tier)
            RaceActiveSkillType.SEER_REFLEX -> executeSeerReflex(player, skill, race.tier)
            RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> executeAllfatherSightWard(player, skill)
            RaceActiveSkillType.WRATH_OF_MIDGARD -> executeWrathOfMidgard(player, skill)
            RaceActiveSkillType.TRICKSTER_DECOY -> executeTricksterDecoy(player, skill)
            RaceActiveSkillType.GRASP_OF_HELHEIM -> executeGraspOfHelheim(player, skill)
            RaceActiveSkillType.BIFROST_VIGILANCE -> executeBifrostVigilance(player, skill)
            RaceActiveSkillType.NONE -> return false
        }

        registerAura(player, skill)
        skillCastListeners.values.forEach { it(player) }

        if (skill.cooldownSeconds > 0L) {
            val cdReduction = bonusService
                ?.totalAdditive(player.uniqueId, BonusType.RACE_SKILL_COOLDOWN_REDUCTION)
                ?.coerceIn(0.0, 0.50)
                ?: 0.0
            val effectiveCooldownMs = (skill.cooldownSeconds * 1000.0 * (1.0 - cdReduction)).toLong().coerceAtLeast(1000L)
            profileCache.update(player.uniqueId) {
                it.setCooldownExpiry(cooldownKey, now + effectiveCooldownMs)
            }
        }

        messages.send(
            player,
            "races.skill-activated",
            MessageService.placeholder("skill", skill.type.displayName),
        )
        return true
    }

    fun reduceCooldown(playerId: UUID, raceId: String, seconds: Long) {
        if (seconds <= 0L) return
        val key = "race_skill:$raceId"
        val profile = profileCache.get(playerId) ?: return
        val currentExpiry = profile.getCooldownExpiry(key)
        val now = System.currentTimeMillis()
        if (currentExpiry <= now) return
        profileCache.update(playerId) {
            it.setCooldownExpiry(key, currentExpiry - (seconds * 1000L))
        }
    }

    fun tickDecoys() {
        val now = System.currentTimeMillis()
        activeDecoys.entries.removeIf { (_, entry) ->
            if (entry.expiresAtMs <= now || !entry.stand.isValid) {
                decoysByStandId.remove(entry.stand.uniqueId, entry)
                detonateDecoy(entry)
                true
            } else {
                false
            }
        }
    }

    fun cleanupAll() {
        activeDecoys.values.forEach { entry ->
            if (entry.stand.isValid) entry.stand.remove()
        }
        activeDecoys.clear()
        decoysByStandId.clear()
        activeThralls.values.forEach { list ->
            list.forEach { thrall -> if (thrall.isValid) thrall.remove() }
        }
        activeThralls.clear()
        activeAuras.clear()
        firstSkillHitArmed.clear()
        judgmentMarks.clear()
        seerMarks.clear()
        ambushArmed.clear()
        allyShields.clear()
        foresightDodgeExpiry.clear()
        tempestHitCounter.clear()
        ironbarkRecoilCooldown.clear()
        targetPolicy.clearAll()
        chainGuard.clear()
    }

    private fun tickAuras() {
        if (activeAuras.isEmpty()) return
        val now = System.currentTimeMillis()
        val iterator = activeAuras.entries.iterator()

        while (iterator.hasNext()) {
            val (uuid, aura) = iterator.next()
            val player = plugin.server.getPlayer(uuid)
            if (player == null || !player.isOnline || player.isDead || aura.expiresAtMs <= now) {
                iterator.remove()
                continue
            }
            if (player.isInvisible) {
                continue
            }

            aura.angle += 0.9
            aura.tickCount++
            if (aura.tickCount % 2 == 1) {
                val remainingSec = ceil((aura.expiresAtMs - now) / 1000.0).toLong().coerceAtLeast(1L)
                player.sendActionBar(
                    messages.parse(
                        "<color:${aura.colorHex}>✦ <bold>${aura.type.displayName}</bold></color> <dark_gray>·</dark_gray> <white>${remainingSec}s</white>",
                    ),
                )
            }
            val base = player.location
            val world = base.world ?: continue
            val radius = 0.65

            for (i in 0 until 3) {
                val theta = aura.angle + (i * (Math.PI * 2.0 / 3.0))
                world.spawnParticle(
                    Particle.DUST,
                    base.x + cos(theta) * radius,
                    base.y + 0.9,
                    base.z + sin(theta) * radius,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    aura.dust,
                )
            }

            aura.accent?.let { accentParticle ->
                world.spawnParticle(
                    accentParticle,
                    base.x,
                    base.y + 1.15,
                    base.z,
                    1,
                    0.25,
                    0.25,
                    0.25,
                    0.01,
                )
            }
        }
    }

    private fun registerAura(player: Player, skill: RaceActiveSkillConfig) {
        val color = parseColor(skill.auraColorHex)
        val accent = accentParticleFor(skill.type)
        val expiresAt = System.currentTimeMillis() + (skill.durationTicks * 50L)
        activeAuras[player.uniqueId] = ActiveSkillAura(
            type = skill.type,
            expiresAtMs = expiresAt,
            dust = Particle.DustOptions(color, 1.15f),
            accent = accent,
            colorHex = skill.auraColorHex,
        )
    }

    private fun executeValkyrieAscent(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val horiz = caster.location.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize().multiply(0.45) else org.bukkit.util.Vector()
        }
        val launchY = skill.jumpLaunchVelocity.coerceAtLeast(0.75)
        caster.velocity = horiz.setY(launchY)
        caster.addPotionEffect(PotionEffect(PotionEffectType.JUMP_BOOST, duration, skill.jumpBoostAmplifier, true, false, true))

        if (tier >= RaceTier.TIER_II) {
            val origin = caster.location.toVector()
            caster.getNearbyEntities(3.5, 3.0, 3.5)
                .filterIsInstance<LivingEntity>()
                .filter { isHostileTarget(caster, it) }
                .forEach { target ->
                    val push = target.location.toVector().subtract(origin).setY(0.0)
                    val horizontal = if (push.lengthSquared() > 0.001) push.normalize().multiply(0.65) else caster.location.direction.setY(0.0).multiply(0.5)
                    target.velocity = target.velocity.add(horizontal.setY(0.28))
                }
        }
        if (skill.slamBonusDamage > 0.0 || tier >= RaceTier.MASTER) {
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)
        }

        RaceSkillVisuals.playValkyrieWings(caster)
    }

    private fun executeBerserkerFury(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        if (skill.warcryRadius > 0.0) {
            val origin = caster.location.toVector()
            caster.getNearbyEntities(skill.warcryRadius, skill.warcryRadius * 0.7, skill.warcryRadius)
                .filterIsInstance<LivingEntity>()
                .filter { isHostileTarget(caster, it) }
                .take(8)
                .forEach { target ->
                    val push = target.location.toVector().subtract(origin).setY(0.0)
                    val horizontal = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.45) else caster.location.direction.setY(0.0).multiply(0.35)
                    target.velocity = target.velocity.add(horizontal.setY(0.20))
                    if (skill.warcryWeaknessTicks > 0) {
                        target.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, skill.warcryWeaknessTicks, 0, true, true, true))
                    }
                }
        }
        if (tier >= RaceTier.TIER_II) {
            if (skill.instantHeal > 0.0 && !caster.isDead) {
                val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
            }
            caster.removePotionEffect(PotionEffectType.SLOWNESS)
            caster.removePotionEffect(PotionEffectType.WEAKNESS)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.HASTE, duration, 0, true, false, true))
        if (tier >= RaceTier.MASTER) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 60, 1, true, false, true))
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.BERSERKER_FURY)
        }
        val absAmp = if (tier >= RaceTier.TIER_III) 1 else 0
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, absAmp, true, false, true))

        RaceSkillVisuals.playWarCryRing(caster, skill.warcryRadius.coerceAtLeast(3.5))
    }

    private fun executeHymnOfRenewal(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val pulses = skill.pulseCount.coerceAtLeast(1)
        val intervalTicks = skill.pulseIntervalTicks.coerceAtLeast(20)
        val healPerPulse = if (skill.pulseHealAmount > 0.0) skill.pulseHealAmount else skill.instantHeal
        val allyRadius = skill.allyBuffRadius
        val buffTicks = intervalTicks + 20

        val runPulse: (Int) -> Unit = { pulseIdx ->
            if (caster.isOnline && !caster.isDead) {
                if (healPerPulse > 0.0) {
                    val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                    caster.health = (caster.health + healPerPulse).coerceAtMost(maxHp)
                }
                if (skill.cleanseDebuffs && (pulseIdx == 0 || tier >= RaceTier.MASTER)) {
                    caster.removePotionEffect(PotionEffectType.POISON)
                    caster.removePotionEffect(PotionEffectType.WEAKNESS)
                    caster.removePotionEffect(PotionEffectType.SLOWNESS)
                    caster.removePotionEffect(PotionEffectType.WITHER)
                }
                caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, buffTicks, 0, true, false, true))
                caster.addPotionEffect(PotionEffect(PotionEffectType.HASTE, buffTicks, 0, true, false, true))
                if (tier >= RaceTier.TIER_II) {
                    caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, intervalTicks + 10, 0, true, false, true))
                }
                val shieldExpiry = System.currentTimeMillis() + (skill.allyDamageReductionTicks.coerceAtLeast(buffTicks) * 50L)
                if (skill.allyDamageReduction > 0.0) {
                    allyShields[caster.uniqueId] = AllyShield(skill.allyDamageReduction, shieldExpiry)
                }

                caster.getNearbyEntities(allyRadius, allyRadius * 0.6, allyRadius)
                    .filterIsInstance<Player>()
                    .filter { isAlly(caster, it) }
                    .forEach { ally ->
                        if (healPerPulse > 0.0 && !ally.isDead) {
                            val allyHeal = healPerPulse * if (tier >= RaceTier.TIER_III) 1.0 else 0.75
                            val allyMaxHp = ally.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                            ally.health = (ally.health + allyHeal).coerceAtMost(allyMaxHp)
                        }
                        if (skill.cleanseDebuffs && tier >= RaceTier.MASTER) {
                            ally.removePotionEffect(PotionEffectType.POISON)
                            ally.removePotionEffect(PotionEffectType.WEAKNESS)
                            ally.removePotionEffect(PotionEffectType.SLOWNESS)
                            ally.removePotionEffect(PotionEffectType.WITHER)
                        }
                        ally.addPotionEffect(PotionEffect(PotionEffectType.SPEED, buffTicks, 0, true, false, true))
                        ally.addPotionEffect(PotionEffect(PotionEffectType.HASTE, buffTicks, 0, true, false, true))
                        if (tier >= RaceTier.TIER_III) {
                            ally.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false, true))
                        }
                        if (skill.allyDamageReduction > 0.0) {
                            allyShields[ally.uniqueId] = AllyShield(skill.allyDamageReduction, shieldExpiry)
                        }
                    }

                RaceSkillVisuals.playHymnPulse(caster, allyRadius.coerceAtMost(8.0), pulseIdx)
            }
        }

        runPulse(0)
        for (idx in 1 until pulses) {
            plugin.server.scheduler.runTaskLater(plugin, Runnable { runPulse(idx) }, (idx * intervalTicks).toLong())
        }
    }

    private fun executeTempestSurge(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        caster.removePotionEffect(PotionEffectType.SLOWNESS)
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 0, true, false, true))
        tempestHitCounter[caster.uniqueId] = 0

        val dashBase = skill.dashVelocity
        if (dashBase > 0.0) {
            val scale = if (caster.isInWater || caster.world.hasStorm()) dashBase * 1.35 else dashBase
            val dir = caster.location.direction.normalize()
            caster.velocity = dir.multiply(scale).setY(0.18)

            val pushed = HashSet<UUID>()
            val pushWake: (Boolean) -> Unit = { playSound ->
                if (caster.isOnline && !caster.isDead) {
                    RaceSkillVisuals.playTempestWake(caster, playSound)
                    caster.getNearbyEntities(3.5, 2.5, 3.5)
                        .filterIsInstance<LivingEntity>()
                        .filter { isHostileTarget(caster, it) && pushed.size < 6 && pushed.add(it.uniqueId) }
                        .forEach { target ->
                            val push = target.location.toVector().subtract(caster.location.toVector()).setY(0.0)
                            val horizontal = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.55) else dir.clone().setY(0.0).multiply(0.5)
                            target.velocity = target.velocity.add(horizontal.setY(0.22))
                            target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 30, 0, true, true, true))
                        }
                }
            }
            pushWake(true)
            plugin.server.scheduler.runTaskLater(plugin, Runnable { pushWake(false) }, 4L)
            plugin.server.scheduler.runTaskLater(plugin, Runnable { pushWake(false) }, 8L)
        } else {
            RaceSkillVisuals.playTempestWake(caster, true)
        }
        if (skill.firstHitSlowTicks > 0) {
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.TEMPEST_SURGE)
        }
    }

    private fun executeWorldTreeEmbrace(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        if (tier >= RaceTier.TIER_II) {
            caster.foodLevel = (caster.foodLevel + 3).coerceAtMost(20)
            caster.saturation = (caster.saturation + 2.0f).coerceAtMost(caster.foodLevel.toFloat())
        }
        if (skill.cureFireAndPoison) {
            caster.fireTicks = 0
            caster.removePotionEffect(PotionEffectType.POISON)
            caster.removePotionEffect(PotionEffectType.WITHER)
            val allyRadius = skill.allyBuffRadius
            caster.getNearbyEntities(allyRadius, allyRadius * 0.6, allyRadius)
                .filterIsInstance<Player>()
                .filter { isAlly(caster, it) }
                .forEach { ally ->
                    ally.fireTicks = 0
                    ally.removePotionEffect(PotionEffectType.POISON)
                    ally.removePotionEffect(PotionEffectType.WITHER)
                }
        }
        val rooted = mutableListOf<LivingEntity>()
        if (skill.rootTicks > 0) {
            val r = skill.rootRadius
            caster.getNearbyEntities(r, r * 0.6, r)
                .filterIsInstance<LivingEntity>()
                .filter { isHostileTarget(caster, it) }
                .forEach { target ->
                    target.addPotionEffect(
                        PotionEffect(PotionEffectType.SLOWNESS, skill.rootTicks, skill.rootAmplifier, true, true, true),
                    )
                    rooted += target
                }
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
        if (tier >= RaceTier.MASTER) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 60, 1, true, false, true))
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, duration, 0, true, false, true))

        RaceSkillVisuals.playVerdantRoots(caster, skill.rootRadius, rooted)
    }

    private fun executeSeerReflex(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 0, true, false, true))
        if (tier >= RaceTier.TIER_II) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.NIGHT_VISION, duration + 100, 0, true, false, true))
        }
        if (skill.dashVelocity > 0.0) {
            val dash = caster.location.direction.normalize().multiply(skill.dashVelocity).setY(0.22)
            caster.velocity = dash
        }
        if (skill.foresightDodgeWindowTicks > 0) {
            foresightDodgeExpiry[caster.uniqueId] = System.currentTimeMillis() + (skill.foresightDodgeWindowTicks * 50L)
        }
        if (tier >= RaceTier.MASTER) {
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.SEER_REFLEX)
        }

        val origin = caster.location.clone()
        RaceSkillVisuals.playSeerSonarStep(origin, 3.0, playSound = true)
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (caster.isOnline && !caster.isDead) {
                    RaceSkillVisuals.playSeerSonarStep(origin, 6.0, playSound = false)
                }
            },
            4L,
        )

        val markExpiry = System.currentTimeMillis() + (duration * 50L)
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { isHostileTarget(caster, it) }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (skill.markDamageBonus > 0.0) {
                    seerMarks[target.uniqueId] = SeerMark(caster.uniqueId, skill.markDamageBonus, markExpiry)
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, target.location, Color.fromRGB(250, 204, 21))
                } else {
                    caster.spawnParticle(Particle.END_ROD, target.location.add(0.0, 1.2, 0.0), 3, 0.2, 0.3, 0.2, 0.01)
                }
            }
    }

    private fun executeAllfatherSightWard(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        raceManager.activateStormWard(caster.uniqueId, duration)
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 2, true, false, true))

        val markExpiry = System.currentTimeMillis() + (duration * 50L)
        var decreed = 0
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (decreed < 10 && target.location.distanceSquared(caster.location) <= 24.0 * 24.0) {
                    decreed++
                    target.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 120, 0, true, true, true))
                    target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 120, 0, true, true, true))
                    if (skill.markDamageBonus > 0.0 || skill.markSuppressCrits) {
                        judgmentMarks[target.uniqueId] = JudgmentMark(
                            casterId = caster.uniqueId,
                            bonusFraction = skill.markDamageBonus,
                            suppressCrits = skill.markSuppressCrits,
                            expiresAtMs = markExpiry,
                        )
                    }
                    for (step in 0 until 4) {
                        caster.world.spawnParticle(
                            Particle.END_ROD,
                            target.location.x,
                            target.location.y + 0.5 + (step * 1.2),
                            target.location.z,
                            1,
                            0.04,
                            0.04,
                            0.04,
                            0.01,
                        )
                    }
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, target.location, Color.fromRGB(80, 210, 255))
                }
            }

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 20, 1.0, 0.6, 1.0, 0.06)
        caster.world.playSound(caster.location, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.9f, 1.2f)
    }

    private fun executeWrathOfMidgard(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        val base = caster.location
        val world = caster.world
        for (i in 0 until 6) {
            val theta = i * (Math.PI * 2.0 / 6.0)
            val strikeLoc = base.clone().add(cos(theta) * 4.5, 0.0, sin(theta) * 4.5)
            world.strikeLightningEffect(strikeLoc)
        }

        val origin = base.toVector()
        caster.getNearbyEntities(6.0, 4.0, 6.0)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && !it.isDead }
            .take(8)
            .forEach { target ->
                if (skill.bonusDamage > 0.0) {
                    target.damage(skill.bonusDamage, caster)
                }
                val push = target.location.toVector().subtract(origin).setY(0.0)
                val horizontal = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.55) else base.direction.setY(0.0).multiply(0.4)
                target.velocity = target.velocity.add(horizontal.setY(0.55))
            }

        world.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0.0, 1.0, 0.0), 24, 0.8, 0.7, 0.8, 0.08)
        world.playSound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.1f)
    }

    private fun executeTricksterDecoy(caster: Player, skill: RaceActiveSkillConfig) {
        val origin = caster.location.clone()
        spawnDecoy(caster, origin, skill)

        if (skill.ambushMultiplier > 1.0 || skill.ambushArmorPierce > 0.0) {
            ambushArmed[caster.uniqueId] = AmbushState(
                multiplier = skill.ambushMultiplier,
                armorPierce = skill.ambushArmorPierce,
                expiresAtMs = System.currentTimeMillis() + (skill.durationTicks * 50L),
            )
        }

        caster.getNearbyEntities(skill.decoyExplosionRadius, 4.0, skill.decoyExplosionRadius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .take(8)
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 40, 0, true, true, true))
            }

        caster.world.spawnParticle(Particle.LARGE_SMOKE, origin.clone().add(0.0, 1.0, 0.0), 18, 0.6, 0.6, 0.6, 0.04)
        caster.world.spawnParticle(Particle.PORTAL, origin.clone().add(0.0, 1.0, 0.0), 16, 0.5, 0.6, 0.5, 0.25)
        caster.world.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.35f)

        val dir = caster.location.direction.normalize()
        val eye = caster.eyeLocation
        val ray = caster.world.rayTraceBlocks(eye, dir, skill.radius, FluidCollisionMode.NEVER, true)
        val blinkDist = if (ray != null) {
            (ray.hitPosition.distance(eye.toVector()) - 0.8).coerceAtLeast(0.0)
        } else {
            (skill.radius - 0.5).coerceAtLeast(1.0)
        }
        val targetLoc = origin.clone().add(dir.clone().multiply(blinkDist))
        targetLoc.yaw = origin.yaw
        targetLoc.pitch = origin.pitch
        if (blinkDist >= 1.0 && targetLoc.block.isPassable && targetLoc.block.getRelative(0, 1, 0).isPassable) {
            caster.teleport(targetLoc)
            caster.world.spawnParticle(Particle.PORTAL, targetLoc.clone().add(0.0, 1.0, 0.0), 14, 0.4, 0.5, 0.4, 0.2)
        } else {
            caster.velocity = dir.multiply(1.15).setY(0.32)
        }

        caster.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, skill.durationTicks, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, skill.durationTicks, 2, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, skill.durationTicks, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, skill.durationTicks, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, skill.durationTicks, 2, true, false, true))
    }

    private fun executeGraspOfHelheim(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        var totalDrained = 0.0
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && !it.isDead && !isOwnedThrall(it, caster.uniqueId) }
            .take(10)
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 1, true, true, true))
                target.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 1, true, true, true))
                target.freezeTicks = maxOf(target.freezeTicks, 160)
                val drainDamage = if (skill.hpDrainPercent > 0.0) {
                    (target.health * skill.hpDrainPercent).coerceAtLeast(4.0)
                } else {
                    4.0
                }
                target.damage(drainDamage, caster)
                totalDrained += drainDamage
            }
        if (totalDrained > 0.0 && !caster.isDead) {
            val newHp = caster.health + totalDrained
            if (newHp > maxHp) {
                val overflow = newHp - maxHp
                caster.health = maxHp
                val absAmp = ((overflow / 4.0).toInt()).coerceIn(0, 4)
                caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, maxOf(3, absAmp), true, false, true))
            } else {
                caster.health = newHp
            }
        }

        if (skill.summonCount > 0) {
            spawnHelheimThralls(caster, skill.summonCount, skill.summonDurationTicks)
        }

        val base = caster.location
        val world = caster.world
        for (i in 0 until 12) {
            val theta = i * (Math.PI * 2.0 / 12.0)
            val px = base.x + cos(theta) * 3.5
            val pz = base.z + sin(theta) * 3.5
            world.spawnParticle(Particle.SNOWFLAKE, px, base.y + 0.8, pz, 1, 0.1, 0.1, 0.1, 0.02)
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, px, base.y + 0.5, pz, 1, 0.05, 0.05, 0.05, 0.01)
        }
        world.playSound(base, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.0f, 0.7f)
    }

    private fun spawnHelheimThralls(caster: Player, count: Int, durationTicks: Int) {
        removeThrallsFor(caster.uniqueId)
        val summonKey = keys?.raceSummonOwner ?: return
        val spawned = mutableListOf<LivingEntity>()
        val base = caster.location
        val world = caster.world
        val initialTarget = caster.getNearbyEntities(16.0, 8.0, 16.0)
            .filterIsInstance<LivingEntity>()
            .firstOrNull { it.uniqueId != caster.uniqueId && it is Enemy && !it.isDead }

        for (i in 0 until count) {
            val theta = i * (Math.PI * 2.0 / count)
            val loc = base.clone().add(cos(theta) * 2.0, 0.0, sin(theta) * 2.0)
            val mob: Mob = if (i % 2 == 0) {
                world.spawn(loc, WitherSkeleton::class.java) { m ->
                    m.isPersistent = false
                    m.persistentDataContainer.set(summonKey, PersistentDataType.STRING, caster.uniqueId.toString())
                    m.addPotionEffect(PotionEffect(PotionEffectType.SPEED, durationTicks, 0, true, false, false))
                    m.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, durationTicks, 0, true, false, false))
                    m.customName(messages.parse("<aqua>Helheim Thrall</aqua>"))
                    m.isCustomNameVisible = true
                }
            } else {
                world.spawn(loc, Stray::class.java) { m ->
                    m.isPersistent = false
                    m.persistentDataContainer.set(summonKey, PersistentDataType.STRING, caster.uniqueId.toString())
                    m.addPotionEffect(PotionEffect(PotionEffectType.SPEED, durationTicks, 0, true, false, false))
                    m.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, durationTicks, 0, true, false, false))
                    m.customName(messages.parse("<aqua>Frost Thrall</aqua>"))
                    m.isCustomNameVisible = true
                }
            }
            initialTarget?.let { mob.target = it }
            spawned += mob
        }

        activeThralls[caster.uniqueId] = spawned
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                val current = activeThralls[caster.uniqueId]
                if (current === spawned) {
                    activeThralls.remove(caster.uniqueId)
                    spawned.forEach { if (it.isValid) it.remove() }
                }
            },
            durationTicks.toLong(),
        )
    }

    private fun executeBifrostVigilance(caster: Player, skill: RaceActiveSkillConfig) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)
        val duration = skill.durationTicks

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 2, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        val allyRadius = skill.allyBuffRadius
        caster.getNearbyEntities(allyRadius, allyRadius * 0.6, allyRadius)
            .filterIsInstance<Player>()
            .forEach { ally ->
                ally.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
                ally.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
            }

        val base = caster.location
        val world = caster.world
        BIFROST_BEAM_COLORS.forEachIndexed { idx, color ->
            val dust = Particle.DustOptions(color, 1.5f)
            val theta = idx * (Math.PI * 2.0 / BIFROST_BEAM_COLORS.size)
            val px = base.x + cos(theta) * 0.75
            val pz = base.z + sin(theta) * 0.75
            for (h in 0 until 3) {
                world.spawnParticle(Particle.DUST, px, base.y + 1.0 + (h * 4.5), pz, 1, 0.05, 0.3, 0.05, 0.0, dust)
            }
        }

        val origin = base.toVector()
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && (it is Enemy || it is Player) }
            .forEach { threat ->
                threat.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (threat.location.distanceSquared(base) <= 49.0) {
                    val push = threat.location.toVector().subtract(origin).setY(0.0)
                    if (push.lengthSquared() > 1e-4) {
                        threat.velocity = push.normalize().multiply(1.25).setY(0.45)
                    }
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, threat.location, Color.fromRGB(255, 90, 180))
                }
            }

        world.playSound(base, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.45f)
    }

    fun triggerUndyingBurst(player: Player, race: RaceDefinition) {
        when (race.skill.type) {
            RaceActiveSkillType.TRICKSTER_DECOY -> {
                spawnDecoy(player, player.location.clone(), race.skill.copy(durationTicks = 120))
                player.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 100, 0, true, false, true))
                player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 100, 2, true, false, true))
                player.world.spawnParticle(Particle.LARGE_SMOKE, player.location.add(0.0, 1.0, 0.0), 20, 0.6, 0.6, 0.6, 0.05)
            }
            RaceActiveSkillType.GRASP_OF_HELHEIM -> {
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 2, true, true, true))
                        target.freezeTicks = maxOf(target.freezeTicks, 160)
                    }
                player.world.spawnParticle(Particle.SNOWFLAKE, player.location.add(0.0, 1.0, 0.0), 24, 1.2, 0.5, 1.2, 0.03)
            }
            RaceActiveSkillType.WRATH_OF_MIDGARD -> {
                player.world.strikeLightningEffect(player.location)
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        target.damage(6.0, player)
                    }
            }
            RaceActiveSkillType.BIFROST_VIGILANCE -> {
                val origin = player.location.toVector()
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        val push = target.location.toVector().subtract(origin).setY(0.0)
                        if (push.lengthSquared() > 1e-4) {
                            target.velocity = push.normalize().multiply(1.25).setY(0.45)
                        }
                    }
            }
            else -> {
                player.world.spawnParticle(Particle.END_ROD, player.location.add(0.0, 1.0, 0.0), 20, 0.8, 0.6, 0.8, 0.04)
            }
        }
    }

    private fun detonateDecoy(entry: DecoyEntry) {
        if (entry.detonated) return
        entry.detonated = true
        val loc = entry.stand.location.clone()
        val world = loc.world
        if (entry.stand.isValid) {
            entry.stand.remove()
        }
        if (world == null || entry.explosionDamage <= 0.0) return

        val owner = plugin.server.getPlayer(entry.ownerId)
        val r = entry.explosionRadius
        world.getNearbyEntities(loc, r, r * 0.75, r)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != entry.ownerId && !it.isDead }
            .take(10)
            .forEach { target ->
                if (owner != null) {
                    target.damage(entry.explosionDamage, owner)
                } else {
                    target.damage(entry.explosionDamage)
                }
                target.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 60, 0, true, true, true))
                target.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 1, true, true, true))
            }
        world.spawnParticle(Particle.EXPLOSION, loc.clone().add(0.0, 1.0, 0.0), 2, 0.4, 0.4, 0.4, 0.0)
        world.spawnParticle(Particle.LARGE_SMOKE, loc.clone().add(0.0, 1.0, 0.0), 20, 0.8, 0.6, 0.8, 0.05)
        world.spawnParticle(Particle.PORTAL, loc.clone().add(0.0, 1.0, 0.0), 18, 0.6, 0.6, 0.6, 0.25)
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.35f)
    }

    private fun spawnDecoy(caster: Player, location: Location, skill: RaceActiveSkillConfig) {
        activeDecoys.remove(caster.uniqueId)?.let { old ->
            decoysByStandId.remove(old.stand.uniqueId, old)
            if (old.stand.isValid) old.stand.remove()
        }

        val stand = location.world?.spawn(location, ArmorStand::class.java) { decoy ->
            decoy.isPersistent = false
            decoy.isInvulnerable = false
            decoy.setGravity(false)
            decoy.setBasePlate(false)
            decoy.setArms(true)
            decoy.customName(caster.displayName())
            decoy.isCustomNameVisible = true
            decoy.equipment.setHelmet(
                caster.inventory.helmet.takeUnless { it.isEmpty }?.clone() ?: ItemStack.of(Material.PLAYER_HEAD)
            )
            decoy.equipment.setChestplate(caster.inventory.chestplate.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setLeggings(caster.inventory.leggings.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setBoots(caster.inventory.boots.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setItemInMainHand(caster.inventory.itemInMainHand.clone())
        } ?: return

        val expiresAt = System.currentTimeMillis() + (skill.durationTicks * 50L)
        val entry = DecoyEntry(
            stand = stand,
            ownerId = caster.uniqueId,
            explosionDamage = skill.decoyExplosionDamage,
            explosionRadius = skill.decoyExplosionRadius,
            expiresAtMs = expiresAt,
        )
        activeDecoys[caster.uniqueId] = entry
        decoysByStandId[stand.uniqueId] = entry

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                val current = activeDecoys[caster.uniqueId]
                if (current === entry) {
                    activeDecoys.remove(caster.uniqueId)
                    decoysByStandId.remove(stand.uniqueId, entry)
                    detonateDecoy(entry)
                }
            },
            skill.durationTicks.toLong(),
        )
    }

    private fun spawnBeaconMarker(viewer: Player, target: Location, color: Color) {
        val dust = Particle.DustOptions(color, 1.5f)
        for (i in 0..4) {
            viewer.spawnParticle(
                Particle.DUST,
                target.x,
                target.y + 0.6 + (i * 0.6),
                target.z,
                2,
                0.08,
                0.05,
                0.08,
                0.0,
                dust,
            )
        }
    }

    private fun accentParticleFor(type: RaceActiveSkillType): Particle? = when (type) {
        RaceActiveSkillType.VALKYRIE_ASCENT -> Particle.CLOUD
        RaceActiveSkillType.BERSERKER_FURY -> Particle.FLAME
        RaceActiveSkillType.HYMN_OF_RENEWAL -> Particle.NOTE
        RaceActiveSkillType.TEMPEST_SURGE -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.WORLD_TREE_EMBRACE -> Particle.HAPPY_VILLAGER
        RaceActiveSkillType.SEER_REFLEX -> Particle.END_ROD
        RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.WRATH_OF_MIDGARD -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.TRICKSTER_DECOY -> Particle.SMOKE
        RaceActiveSkillType.GRASP_OF_HELHEIM -> Particle.SNOWFLAKE
        RaceActiveSkillType.BIFROST_VIGILANCE -> Particle.END_ROD
        RaceActiveSkillType.NONE -> null
    }

    fun parseColorPublic(hex: String): Color = parseColor(hex)

    private fun parseColor(hex: String): Color {
        val cleaned = hex.trim().removePrefix("#")
        return try {
            Color.fromRGB(cleaned.toInt(16) and 0xFFFFFF)
        } catch (_: Throwable) {
            Color.WHITE
        }
    }

    companion object {
        private val BIFROST_BEAM_COLORS = listOf(
            Color.fromRGB(239, 68, 68),
            Color.fromRGB(249, 115, 22),
            Color.fromRGB(250, 204, 21),
            Color.fromRGB(34, 197, 94),
            Color.fromRGB(56, 189, 248),
            Color.fromRGB(168, 85, 247),
        )
    }
}
