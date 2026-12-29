package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import com.mackodes.yggdrasilcore.core.module.DoubleJumpService
import com.mackodes.yggdrasilcore.core.module.DoubleJumpSpec
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RaceManager(
    private val configManager: ConfigManager,
    private val registry: RaceRegistry,
    private val profileCache: PlayerProfileCache,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val itemModelProvider: VanillaItemModelProvider,
    private val bonusService: BonusModifierService,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val hooks: HookRegistry,
    private val doubleJumpService: DoubleJumpService? = null,
) {
    private val maxHealthKey: NamespacedKey = keys.custom("race_max_health")
    private val moveSpeedKey: NamespacedKey = keys.custom("race_movement_speed")
    private val knockbackResistKey: NamespacedKey = keys.custom("race_knockback_resistance")
    private val waterEfficiencyKey: NamespacedKey = keys.custom("race_water_efficiency")
    private val condHealthKey: NamespacedKey = keys.custom("race_cond_health")
    private val condSpeedKey: NamespacedKey = keys.custom("race_cond_speed")

    private val meleeFragilityUntil = ConcurrentHashMap<UUID, Long>()
    private val stormWardUntil = ConcurrentHashMap<UUID, Long>()
    private val pendingRebirth = ConcurrentHashMap.newKeySet<UUID>()
    private val registeredRuneItemKeys = mutableListOf<String>()
    private val tierChangeListeners = ConcurrentHashMap<String, (Player) -> Unit>()

    fun registerTierChangeListener(key: String, listener: (Player) -> Unit) {
        tierChangeListeners[key] = listener
    }

    fun unregisterTierChangeListener(key: String) {
        tierChangeListeners.remove(key)
    }

    private fun notifyTierChanged(player: Player) {
        tierChangeListeners.values.forEach { it(player) }
    }

    fun start() {
        bonusService.registerProvider(BONUS_SOURCE) { playerId, type ->
            val race = getEffectivePlayerRace(playerId) ?: return@registerProvider 0.0
            when (type) {
                BonusType.POTION_DURATION -> race.utility.potionDurationBonus
                BonusType.VAULT_LUCK -> race.utility.vaultLuckBonus
                BonusType.COMBAT_XP -> race.utility.combatXpBonus
                BonusType.TRADE_PAYOUT -> race.utility.tradePayoutBonus
                BonusType.ORE_FORTUNE -> race.utility.oreFortuneBonus
                BonusType.ENCHANTING_EFFICIENCY -> race.utility.enchantingEfficiencyBonus
                BonusType.RACE_SKILL_COOLDOWN_REDUCTION -> 0.0
            }
        }

        itemGrantRegistry.register(REBIRTH_ITEM_KEY) { _, amount ->
            createRebirthDraught(amount)
        }
        registeredRuneItemKeys.clear()
        registry.settings.runeShards.all().forEach { shard ->
            val shardKey = "$SHARD_ITEM_PREFIX${shard.id}"
            registeredRuneItemKeys += shardKey
            itemGrantRegistry.register(shardKey) { _, amount ->
                createRuneShard(shard.id, amount)
            }
        }
        registry.all().filter { !it.legendary }.forEach { race ->
            val upgradeKey = "$UPGRADE_RUNE_ITEM_PREFIX${race.id}"
            registeredRuneItemKeys += upgradeKey
            itemGrantRegistry.register(upgradeKey) { _, amount ->
                createUpgradeRune(race, amount)
            }
            val tier3Key = "$TIER3_RUNE_ITEM_PREFIX${race.id}"
            registeredRuneItemKeys += tier3Key
            itemGrantRegistry.register(tier3Key) { _, amount ->
                createTier3Rune(race, amount)
            }
            val masterKey = "$MASTER_RUNE_ITEM_PREFIX${race.id}"
            registeredRuneItemKeys += masterKey
            itemGrantRegistry.register(masterKey) { _, amount ->
                createMasterRune(race, amount)
            }
        }

        hooks.placeholders.register("race") { offlinePlayer, param ->
            val uuid = offlinePlayer?.uniqueId ?: return@register null
            val race = getPlayerRace(uuid)
            when (param) {
                "", "id" -> race?.id ?: "none"
                "name" -> race?.displayName ?: "Unchosen"
                "subtitle" -> race?.subtitle ?: ""
                "legendary" -> (race?.legendary == true).toString()
                "suppressed" -> isSuppressed(uuid).toString()
                "tier" -> getPlayerTier(uuid).toString()
                "tier_name" -> RaceTier.displayName(getPlayerTier(uuid))
                "tier_short" -> RaceTier.shortName(getPlayerTier(uuid))
                else -> null
            }
        }
        doubleJumpService?.registerProvider(BONUS_SOURCE) { player ->
            val race = getEffectivePlayerRace(player.uniqueId) ?: return@registerProvider null
            if (race.utility.doubleJumpVelocity <= 0.0) return@registerProvider null
            DoubleJumpSpec(
                velocity = race.utility.doubleJumpVelocity,
                cooldownMs = race.utility.doubleJumpCooldownMs,
                particle = Particle.GUST,
                accentParticle = Particle.ELECTRIC_SPARK,
                sound = Sound.ENTITY_BREEZE_JUMP,
                soundPitch = 1.05f,
            )
        }
    }

    fun stop(onlinePlayers: Iterable<Player>) {
        bonusService.unregisterProvider(BONUS_SOURCE)
        doubleJumpService?.unregisterProvider(BONUS_SOURCE)
        itemGrantRegistry.unregister(REBIRTH_ITEM_KEY)
        registeredRuneItemKeys.forEach { itemGrantRegistry.unregister(it) }
        registeredRuneItemKeys.clear()
        hooks.placeholders.unregister("race")
        onlinePlayers.forEach { clearAllModifiers(it) }
        meleeFragilityUntil.clear()
        stormWardUntil.clear()
        pendingRebirth.clear()
    }

    fun hasLoadedProfile(playerId: UUID): Boolean =
        profileCache.get(playerId) != null

    fun getPlayerRaceId(playerId: UUID): String? =
        profileCache.get(playerId)?.raceId

    fun getPlayerRace(playerId: UUID): RaceDefinition? {
        val id = getPlayerRaceId(playerId) ?: return null
        return registry.get(id)
    }

    fun isGlobalStandardSuppressed(): Boolean =
        configManager.coreConfig().getBoolean("races.standard-suppressed", false)

    fun isSuppressed(playerId: UUID): Boolean {
        val race = getPlayerRace(playerId) ?: return false
        if (race.legendary) return false
        return isGlobalStandardSuppressed() || (profileCache.get(playerId)?.raceSuppressed == true)
    }

    fun getPlayerTier(playerId: UUID): Int {
        val race = getPlayerRace(playerId) ?: return RaceTier.MIN
        if (race.legendary) return RaceTier.MASTER
        return profileCache.get(playerId)?.getRaceTier(race.id) ?: RaceTier.MIN
    }

    fun getEffectivePlayerRace(playerId: UUID): RaceDefinition? {
        if (isSuppressed(playerId)) return null
        val race = getPlayerRace(playerId) ?: return null
        return race.forTier(getPlayerTier(playerId))
    }

    fun togglePlayerSuppression(target: Player): Boolean {
        var newState = false
        profileCache.update(target.uniqueId) { profile ->
            newState = !profile.raceSuppressed
            profile.raceSuppressed = newState
        }
        meleeFragilityUntil.remove(target.uniqueId)
        stormWardUntil.remove(target.uniqueId)
        applyBaseModifiers(target)
        return isSuppressed(target.uniqueId)
    }

    fun toggleGlobalStandardSuppression(onlinePlayers: Iterable<Player>): Boolean {
        val next = !isGlobalStandardSuppressed()
        configManager.coreConfig().set("races.standard-suppressed", next)
        configManager.save(ConfigManager.CORE_CONFIG)
        onlinePlayers.forEach { player ->
            meleeFragilityUntil.remove(player.uniqueId)
            stormWardUntil.remove(player.uniqueId)
            applyBaseModifiers(player)
        }
        return next
    }

    fun announceBloodlineAcquired(
        player: Player,
        race: RaceDefinition,
        subtitleKey: String = "races.acquired-subtitle",
    ) {
        val plainName = race.displayName.replace(Regex("<[^>]+>"), "").ifBlank { race.id }
        val plainSub = race.subtitle.replace(Regex("<[^>]+>"), "")
        messages.title(
            player,
            messages.raw("races.acquired-title"),
            messages.raw(subtitleKey),
            fadeIn = Duration.ofMillis(300),
            stay = Duration.ofMillis(2600),
            fadeOut = Duration.ofMillis(600),
            MessageService.placeholder("race", plainName),
            MessageService.placeholder("subtitle", plainSub),
        )
        player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.05f)
        player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.75f, 1.2f)
    }

    fun announceNornsDecree(player: Player, sealed: Boolean) {
        if (sealed) {
            messages.title(
                player,
                messages.raw("races.norns-sealed-title"),
                messages.raw("races.norns-sealed-subtitle"),
            )
            messages.send(player, "races.norns-sealed-chat")
            player.playSound(player.location, Sound.BLOCK_END_PORTAL_SPAWN, 0.7f, 0.65f)
            player.playSound(player.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.45f, 0.7f)
        } else {
            messages.title(
                player,
                messages.raw("races.norns-unsealed-title"),
                messages.raw("races.norns-unsealed-subtitle"),
            )
            messages.send(player, "races.norns-unsealed-chat")
            player.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.15f)
            player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f)
        }
    }

    fun isPendingRebirth(playerId: UUID): Boolean =
        pendingRebirth.contains(playerId)

    fun clearPendingRebirth(playerId: UUID): Boolean =
        pendingRebirth.remove(playerId)

    fun beginRebirth(player: Player) {
        val resetTiers = registry.settings.rebirth.resetTierOnRebirth
        profileCache.update(player.uniqueId) { profile ->
            profile.raceId = null
            profile.raceSuppressed = false
            profile.lastRaceChangeEpochMs = System.currentTimeMillis()
            if (resetTiers) {
                profile.clearAllRaceTiers()
            }
        }
        profileCache.saveAsync(player.uniqueId)
        pendingRebirth.add(player.uniqueId)
        meleeFragilityUntil.remove(player.uniqueId)
        stormWardUntil.remove(player.uniqueId)
        clearAllModifiers(player)
        applyRebirthPulse(player)
        notifyTierChanged(player)
    }

    fun assignRandomOfflineSafe(playerId: UUID): RaceDefinition? {
        val picked = registry.randomSelectable() ?: return null
        profileCache.update(playerId) { profile ->
            if (profile.raceId == null) {
                profile.raceId = picked.id
            }
        }
        return picked
    }

    fun assignRace(
        player: Player,
        raceId: String,
        recordChangeTimestamp: Boolean = true,
        resetTiers: Boolean = false,
    ): RaceDefinition? {
        val definition = registry.get(raceId) ?: return null
        profileCache.update(player.uniqueId) { profile ->
            profile.raceId = definition.id
            if (recordChangeTimestamp) {
                profile.lastRaceChangeEpochMs = System.currentTimeMillis()
            }
            if (resetTiers) {
                profile.clearAllRaceTiers()
            }
        }
        if (resetTiers) {
            profileCache.saveAsync(player.uniqueId)
        }
        meleeFragilityUntil.remove(player.uniqueId)
        stormWardUntil.remove(player.uniqueId)
        applyBaseModifiers(player)
        notifyTierChanged(player)
        return definition
    }

    fun resetRace(player: Player) {
        profileCache.update(player.uniqueId) { profile ->
            profile.raceId = null
            profile.raceSuppressed = false
            profile.clearAllRaceTiers()
        }
        profileCache.saveAsync(player.uniqueId)
        meleeFragilityUntil.remove(player.uniqueId)
        stormWardUntil.remove(player.uniqueId)
        clearAllModifiers(player)
        notifyTierChanged(player)
    }

    fun setPlayerTier(player: Player, tier: Int): Int? {
        val race = getPlayerRace(player.uniqueId) ?: return null
        if (race.legendary) return null
        val clamped = RaceTier.clamp(tier)
        profileCache.update(player.uniqueId) { profile ->
            profile.setRaceTier(race.id, clamped)
        }
        profileCache.saveAsync(player.uniqueId)
        applyBaseModifiers(player)
        notifyTierChanged(player)
        return clamped
    }

    fun upgradePlayerTier(player: Player, requiredCurrentTier: Int): Int? {
        val race = getPlayerRace(player.uniqueId) ?: return null
        if (race.legendary) return null
        val current = getPlayerTier(player.uniqueId)
        if (current >= RaceTier.MASTER || current != requiredCurrentTier) return null
        val upgraded = setPlayerTier(player, current + 1) ?: return null
        announceTierUpgraded(player, race, upgraded)
        return upgraded
    }

    fun announceTierUpgraded(player: Player, race: RaceDefinition, tier: Int) {
        val plainName = race.displayName.replace(Regex("<[^>]+>"), "").ifBlank { race.id }
        val tierLabel = RaceTier.displayName(tier)
        messages.title(
            player,
            messages.raw("races.tier-upgraded-title"),
            messages.raw("races.tier-upgraded-subtitle"),
            fadeIn = Duration.ofMillis(250),
            stay = Duration.ofMillis(2400),
            fadeOut = Duration.ofMillis(500),
            MessageService.placeholder("race", plainName),
            MessageService.placeholder("tier", tierLabel),
        )
        messages.send(
            player,
            "races.tier-upgraded-chat",
            MessageService.placeholder("race", plainName),
            MessageService.placeholder("tier", tierLabel),
        )
        player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f)
        player.playSound(player.location, Sound.BLOCK_ANVIL_USE, 0.6f, 1.25f)
    }

    fun applyRebirthPulse(player: Player) {
        val rebirth = registry.settings.rebirth
        if (rebirth.nauseaTicks > 0) {
            player.addPotionEffect(PotionEffect(PotionEffectType.NAUSEA, rebirth.nauseaTicks, 0, true, false, false))
        }
        if (rebirth.visionTicks > 0) {
            val visionType = if (rebirth.visionEffect.equals("BLINDNESS", ignoreCase = true)) {
                PotionEffectType.BLINDNESS
            } else {
                PotionEffectType.DARKNESS
            }
            player.addPotionEffect(PotionEffect(visionType, rebirth.visionTicks, 0, true, false, false))
        }
        player.playSound(player.location, Sound.BLOCK_END_PORTAL_SPAWN, 0.7f, 0.75f)
        player.playSound(player.location, Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 0.85f)
    }

    fun createUpgradeRune(race: RaceDefinition, amount: Int = 1): ItemStack {
        val spec = registry.settings.upgradeRune
        return buildAttunedRune(
            race = race,
            amount = amount,
            material = spec.material,
            displayNameTemplate = spec.displayName,
            loreTemplates = spec.lore,
            maxStackSize = spec.maxStackSize,
            pdcKey = keys.raceUpgradeRune,
            visual = ItemVisualSpec(
                itemModel = race.upgradeRuneModel,
                customModelData = race.upgradeRuneCustomModelData,
                glint = spec.glint,
            ),
        )
    }

    fun createTier3Rune(race: RaceDefinition, amount: Int = 1): ItemStack {
        val spec = registry.settings.tier3Rune
        return buildAttunedRune(
            race = race,
            amount = amount,
            material = spec.material,
            displayNameTemplate = spec.displayName,
            loreTemplates = spec.lore,
            maxStackSize = spec.maxStackSize,
            pdcKey = keys.raceTier3Rune,
            visual = ItemVisualSpec(
                itemModel = race.tier3RuneModel,
                customModelData = race.tier3RuneCustomModelData,
                glint = spec.glint,
            ),
        )
    }

    fun createRuneShard(shardId: String, amount: Int = 1): ItemStack? {
        val spec = registry.settings.runeShards.byId(shardId) ?: return null
        val builder = DataItemBuilder(spec.material, amount.coerceIn(1, spec.maxStackSize))
            .displayName(messages.parseItemText(spec.displayName))
            .lore(spec.lore.map { messages.parseItemText(it) })
            .maxStackSize(spec.maxStackSize)
            .pdcString(keys.raceRuneShard, spec.id)
        itemModelProvider.apply(builder, spec.visual)
        return builder.build()
    }

    fun getRuneShardId(item: ItemStack?): String? {
        if (item == null || item.type.isAir) return null
        return item.persistentDataContainer.get(keys.raceRuneShard, PersistentDataType.STRING)
    }

    fun createMasterRune(race: RaceDefinition, amount: Int = 1): ItemStack {
        val spec = registry.settings.masterRune
        return buildAttunedRune(
            race = race,
            amount = amount,
            material = spec.material,
            displayNameTemplate = spec.displayName,
            loreTemplates = spec.lore,
            maxStackSize = spec.maxStackSize,
            pdcKey = keys.raceMasterRune,
            visual = ItemVisualSpec(
                itemModel = race.masterRuneModel,
                customModelData = race.masterRuneCustomModelData,
                glint = spec.glint,
            ),
        )
    }

    private fun buildAttunedRune(
        race: RaceDefinition,
        amount: Int,
        material: Material,
        displayNameTemplate: String,
        loreTemplates: List<String>,
        maxStackSize: Int,
        pdcKey: NamespacedKey,
        visual: ItemVisualSpec,
    ): ItemStack {
        val plainName = race.displayName.replace(Regex("<[^>]+>"), "").ifBlank { race.id }
        val masterName = race.masterRuneName ?: "Master Rune ($plainName)"
        fun fill(template: String): String = template
            .replace("<race>", race.displayName)
            .replace("<race_plain>", plainName)
            .replace("<master_rune>", masterName)

        val builder = DataItemBuilder(material, amount.coerceIn(1, maxStackSize))
            .displayName(messages.parseItemText(fill(displayNameTemplate)))
            .lore(loreTemplates.map { messages.parseItemText(fill(it)) })
            .maxStackSize(maxStackSize)
            .pdcString(pdcKey, race.id)
        itemModelProvider.apply(builder, visual)
        return builder.build()
    }

    fun getUpgradeRuneRaceId(item: ItemStack?): String? =
        readRuneRaceId(item, keys.raceUpgradeRune)

    fun getTier3RuneRaceId(item: ItemStack?): String? =
        readRuneRaceId(item, keys.raceTier3Rune)

    fun getMasterRuneRaceId(item: ItemStack?): String? =
        readRuneRaceId(item, keys.raceMasterRune)

    fun consumeOneUpgradeRune(player: Player, raceId: String): Boolean =
        consumeHeldRune(player, keys.raceUpgradeRune, raceId)

    fun consumeOneTier3Rune(player: Player, raceId: String): Boolean =
        consumeHeldRune(player, keys.raceTier3Rune, raceId)

    fun consumeOneMasterRune(player: Player, raceId: String): Boolean =
        consumeHeldRune(player, keys.raceMasterRune, raceId)

    private fun readRuneRaceId(item: ItemStack?, key: NamespacedKey): String? {
        if (item == null || item.type.isAir) return null
        return item.persistentDataContainer.get(key, PersistentDataType.STRING)
    }

    private fun consumeHeldRune(player: Player, key: NamespacedKey, raceId: String): Boolean {
        val inventory = player.inventory
        val mainHand = inventory.itemInMainHand
        if (readRuneRaceId(mainHand, key) == raceId) {
            decrementHandOrSlot(inventory.heldItemSlot, mainHand, player)
            return true
        }
        val offHand = inventory.itemInOffHand
        if (readRuneRaceId(offHand, key) == raceId) {
            if (offHand.amount > 1) {
                offHand.amount -= 1
            } else {
                inventory.setItemInOffHand(null)
            }
            return true
        }
        return false
    }

    fun clearTransientState(playerId: UUID) {
        meleeFragilityUntil.remove(playerId)
        stormWardUntil.remove(playerId)
    }

    fun applyBaseModifiers(player: Player, race: RaceDefinition? = getEffectivePlayerRace(player.uniqueId)) {
        clearBaseModifiers(player)
        if (race == null) {
            clearConditionalModifiers(player)
            clampHealth(player)
            return
        }

        val attrs = race.attributes
        if (attrs.maxHealthDelta != 0.0) {
            addModifier(player, Attribute.MAX_HEALTH, maxHealthKey, attrs.maxHealthDelta, AttributeModifier.Operation.ADD_NUMBER)
        }
        if (attrs.movementSpeedMultiplier != 0.0) {
            addModifier(player, Attribute.MOVEMENT_SPEED, moveSpeedKey, attrs.movementSpeedMultiplier, AttributeModifier.Operation.ADD_SCALAR)
        }
        if (attrs.knockbackResistance != 0.0) {
            addModifier(player, Attribute.KNOCKBACK_RESISTANCE, knockbackResistKey, attrs.knockbackResistance, AttributeModifier.Operation.ADD_NUMBER)
        }
        if (attrs.waterMovementEfficiency != 0.0) {
            addModifier(player, Attribute.WATER_MOVEMENT_EFFICIENCY, waterEfficiencyKey, attrs.waterMovementEfficiency, AttributeModifier.Operation.ADD_NUMBER)
        }
        clampHealth(player)
        doubleJumpService?.syncPlayer(player)
    }

    fun setConditionalHealthDelta(player: Player, delta: Double) {
        setSingleModifier(player, Attribute.MAX_HEALTH, condHealthKey, delta, AttributeModifier.Operation.ADD_NUMBER)
        clampHealth(player)
        doubleJumpService?.syncPlayer(player)
    }

    fun setConditionalSpeedScalar(player: Player, scalar: Double) {
        setSingleModifier(player, Attribute.MOVEMENT_SPEED, condSpeedKey, scalar, AttributeModifier.Operation.ADD_SCALAR)
    }

    fun triggerMeleeFragility(playerId: UUID, durationTicks: Long) {
        if (durationTicks <= 0L) return
        meleeFragilityUntil[playerId] = System.currentTimeMillis() + (durationTicks * 50L)
    }

    fun isMeleeFragilityActive(playerId: UUID): Boolean =
        (meleeFragilityUntil[playerId] ?: 0L) > System.currentTimeMillis()

    fun activateStormWard(playerId: UUID, durationTicks: Int) {
        if (durationTicks <= 0) return
        stormWardUntil[playerId] = System.currentTimeMillis() + (durationTicks * 50L)
    }

    fun isStormWardActive(playerId: UUID): Boolean =
        (stormWardUntil[playerId] ?: 0L) > System.currentTimeMillis()

    fun tryConsumeUndying(playerId: UUID, race: RaceDefinition): Boolean {
        val cooldownSeconds = race.combat.undyingCooldownSeconds
        if (cooldownSeconds <= 0L) return false
        val key = "race_undying:${race.id}"
        val now = System.currentTimeMillis()
        val profile = profileCache.getOrCreate(playerId)
        if (profile.getCooldownExpiry(key) > now) return false
        profileCache.update(playerId) {
            it.setCooldownExpiry(key, now + (cooldownSeconds * 1000L))
        }
        return true
    }

    fun remainingRebirthCooldownSeconds(player: Player): Long {
        if (player.isOp || player.hasPermission(PERM_REBIRTH_COOLDOWN_BYPASS)) return 0L
        return remainingRebirthCooldownSeconds(player.uniqueId)
    }

    fun remainingRebirthCooldownSeconds(playerId: UUID): Long {
        val cooldown = registry.settings.rebirth.cooldownSeconds
        if (cooldown <= 0L) return 0L
        val profile = profileCache.get(playerId) ?: return 0L
        if (profile.raceId == null || profile.lastRaceChangeEpochMs <= 0L) return 0L
        val elapsedSeconds = (System.currentTimeMillis() - profile.lastRaceChangeEpochMs) / 1000L
        return (cooldown - elapsedSeconds).coerceAtLeast(0L)
    }

    fun createRebirthDraught(amount: Int = 1): ItemStack {
        val spec = registry.settings.rebirth.item
        val builder = DataItemBuilder(spec.material, amount.coerceIn(1, 64))
            .displayName(messages.parseItemText(spec.displayName))
            .lore(spec.lore.map { messages.parseItemText(it) })
            .maxStackSize(1)
            .pdcByte(keys.rebirthDraught, 1)
        itemModelProvider.apply(builder, spec.visual)
        return builder.build()
    }

    fun isRebirthDraught(item: ItemStack?): Boolean {
        if (item == null || item.type.isAir) return false
        return item.persistentDataContainer.has(keys.rebirthDraught, PersistentDataType.BYTE)
    }

    fun consumeOneRebirthDraught(player: Player): Boolean {
        val inventory = player.inventory
        val mainHand = inventory.itemInMainHand
        if (isRebirthDraught(mainHand)) {
            decrementHandOrSlot(inventory.heldItemSlot, mainHand, player)
            return true
        }
        val offHand = inventory.itemInOffHand
        if (isRebirthDraught(offHand)) {
            if (offHand.amount > 1) {
                offHand.amount -= 1
            } else {
                inventory.setItemInOffHand(null)
            }
            return true
        }
        for (slot in 0 until inventory.size) {
            val stack = inventory.getItem(slot) ?: continue
            if (isRebirthDraught(stack)) {
                decrementHandOrSlot(slot, stack, player)
                return true
            }
        }
        return false
    }

    private fun decrementHandOrSlot(slot: Int, stack: ItemStack, player: Player) {
        if (stack.amount > 1) {
            stack.amount -= 1
        } else {
            player.inventory.setItem(slot, null)
        }
    }

    private fun clearAllModifiers(player: Player) {
        clearBaseModifiers(player)
        clearConditionalModifiers(player)
        clampHealth(player)
        doubleJumpService?.syncPlayer(player)
    }

    private fun clearBaseModifiers(player: Player) {
        removeModifier(player, Attribute.MAX_HEALTH, maxHealthKey)
        removeModifier(player, Attribute.MOVEMENT_SPEED, moveSpeedKey)
        removeModifier(player, Attribute.KNOCKBACK_RESISTANCE, knockbackResistKey)
        removeModifier(player, Attribute.WATER_MOVEMENT_EFFICIENCY, waterEfficiencyKey)
    }

    private fun clearConditionalModifiers(player: Player) {
        removeModifier(player, Attribute.MAX_HEALTH, condHealthKey)
        removeModifier(player, Attribute.MOVEMENT_SPEED, condSpeedKey)
    }

    private fun setSingleModifier(
        player: Player,
        attribute: Attribute,
        key: NamespacedKey,
        amount: Double,
        operation: AttributeModifier.Operation,
    ) {
        val instance = player.getAttribute(attribute) ?: return
        val existing = instance.getModifier(key)
        if (amount == 0.0) {
            if (existing != null) instance.removeModifier(key)
            return
        }
        if (existing != null && existing.amount == amount && existing.operation == operation) {
            return
        }
        if (existing != null) {
            instance.removeModifier(key)
        }
        instance.addModifier(AttributeModifier(key, amount, operation))
    }

    private fun addModifier(
        player: Player,
        attribute: Attribute,
        key: NamespacedKey,
        amount: Double,
        operation: AttributeModifier.Operation,
    ) {
        val instance = player.getAttribute(attribute) ?: return
        instance.removeModifier(key)
        instance.addModifier(AttributeModifier(key, amount, operation))
    }

    private fun removeModifier(player: Player, attribute: Attribute, key: NamespacedKey) {
        player.getAttribute(attribute)?.removeModifier(key)
    }

    private fun clampHealth(player: Player) {
        val max = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (player.health > max) {
            player.health = max
        }
    }

    companion object {
        const val BONUS_SOURCE = "races"
        const val REBIRTH_ITEM_KEY = "rebirth_draught"
        const val SHARD_ITEM_PREFIX = "race_shard_"
        const val UPGRADE_RUNE_ITEM_PREFIX = "race_upgrade_rune_"
        const val TIER3_RUNE_ITEM_PREFIX = "race_tier3_rune_"
        const val MASTER_RUNE_ITEM_PREFIX = "race_master_rune_"
        const val PERM_REBIRTH_COOLDOWN_BYPASS = "yggdrasilcore.admin.race.rebirth.bypass"
    }
}
