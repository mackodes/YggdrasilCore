package com.mackodes.yggdrasilcore.armors

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ArmorManager(
    private val registry: ArmorRegistry,
    private val bonusService: BonusModifierService,
    private val profileSections: ProfileSectionRegistry,
    private val messages: MessageService,
    private val isMasterTierCheck: (UUID) -> Boolean,
) {
    private val stateByPlayer = ConcurrentHashMap<UUID, EquippedArmorState>()
    private val emergencyPulseCooldownUntil = ConcurrentHashMap<UUID, Long>()

    fun start() {
        bonusService.registerProvider(BONUS_SOURCE) { playerId, type ->
            if (type != BonusType.RACE_SKILL_COOLDOWN_REDUCTION) return@registerProvider 0.0
            stateByPlayer[playerId]?.skillCooldownReduction ?: 0.0
        }

        profileSections.register(PROFILE_SECTION_ID) { player ->
            val state = stateByPlayer[player.uniqueId] ?: return@register emptyList()
            val setId = state.primarySetId ?: return@register emptyList()
            val setDef = registry.getSet(setId) ?: return@register emptyList()
            val tierLabel = if (state.primarySetCount >= 4) "4/4 Active" else "${state.primarySetCount}/4 Active"
            listOf(
                "<gold>Armor Set:</gold> ${setDef.displayName} <gray>($tierLabel)</gray>",
            )
        }
    }

    fun stop() {
        bonusService.unregisterProvider(BONUS_SOURCE)
        profileSections.unregister(PROFILE_SECTION_ID)
        stateByPlayer.clear()
        emergencyPulseCooldownUntil.clear()
    }

    fun canWear(playerId: UUID, piece: ArmorPieceDefinition): Boolean {
        if (!piece.requiresMasterTier) return true
        return isMasterTierCheck(playerId)
    }

    fun getState(playerId: UUID): EquippedArmorState =
        stateByPlayer[playerId] ?: EquippedArmorState.EMPTY

    fun clearPlayer(playerId: UUID) {
        stateByPlayer.remove(playerId)
        emergencyPulseCooldownUntil.remove(playerId)
    }

    fun refreshPlayer(player: Player): EquippedArmorState {
        val equipped = ArrayList<ArmorPieceDefinition>(4)
        val armorContents = player.inventory.armorContents
        for (stack in armorContents) {
            val piece = registry.resolvePiece(stack) ?: continue
            if (canWear(player.uniqueId, piece)) {
                equipped.add(piece)
            }
        }
        val state = ArmorBonusCalculator.compute(equipped, registry.sets)
        if (state == EquippedArmorState.EMPTY) {
            stateByPlayer.remove(player.uniqueId)
        } else {
            stateByPlayer[player.uniqueId] = state
        }
        return state
    }

    /**
     * Safely removes any equipped armor piece whose Master-tier requirement is no longer met
     * (e.g., after drinking a Draught of Yggdrasil Rebirth), moving it to the player's inventory
     * or dropping it at their feet if full.
     */
    fun enforceEquipmentRequirements(player: Player) {
        val inv = player.inventory
        var changed = false
        for (slot in ArmorSlot.entries) {
            val current = getEquippedSlot(inv, slot.equipmentSlot) ?: continue
            val piece = registry.resolvePiece(current) ?: continue
            if (!canWear(player.uniqueId, piece)) {
                setEquippedSlot(inv, slot.equipmentSlot, null)
                val overflow = inv.addItem(current.clone())
                overflow.values.forEach { drop ->
                    player.world.dropItemNaturally(player.location, drop)
                }
                messages.send(
                    player,
                    "armors.unequipped-tier-lost",
                    MessageService.placeholder("armor", piece.plainName),
                )
                changed = true
            }
        }
        if (changed) {
            player.playSound(player.location, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.8f, 0.7f)
        }
        refreshPlayer(player)
    }

    fun onActiveSkillCast(player: Player) {
        val state = getState(player.uniqueId)
        if (state.castAbsorptionTicks > 0) {
            player.addPotionEffect(
                PotionEffect(
                    PotionEffectType.ABSORPTION,
                    state.castAbsorptionTicks,
                    state.castAbsorptionAmplifier,
                    true,
                    false,
                    true,
                ),
            )
        }
        if (state.castResistanceTicks > 0) {
            player.addPotionEffect(
                PotionEffect(
                    PotionEffectType.RESISTANCE,
                    state.castResistanceTicks,
                    state.castResistanceAmplifier,
                    true,
                    false,
                    true,
                ),
            )
        }
    }

    fun tryTriggerEmergencyPulse(player: Player, projectedHealthAfterHit: Double) {
        val state = getState(player.uniqueId)
        if (!state.hasEmergencyPulse) return
        val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (projectedHealthAfterHit <= 0.0 || (projectedHealthAfterHit / maxHp) > state.emergencyPulseHpThreshold) {
            return
        }
        val now = System.currentTimeMillis()
        val expiresAt = emergencyPulseCooldownUntil[player.uniqueId] ?: 0L
        if (expiresAt > now) return

        emergencyPulseCooldownUntil[player.uniqueId] = now + (state.emergencyPulseCooldownSeconds * 1000L)
        player.addPotionEffect(
            PotionEffect(PotionEffectType.RESISTANCE, state.emergencyPulseDurationTicks, 1, true, false, true),
        )
        player.addPotionEffect(
            PotionEffect(PotionEffectType.ABSORPTION, state.emergencyPulseDurationTicks, 1, true, false, true),
        )
        player.world.spawnParticle(
            Particle.TOTEM_OF_UNDYING,
            player.location.add(0.0, 1.0, 0.0),
            18,
            0.5,
            0.6,
            0.5,
            0.08,
        )
        player.world.playSound(player.location, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.3f)
        messages.send(player, "armors.emergency-pulse")
    }

    private fun getEquippedSlot(inv: org.bukkit.inventory.PlayerInventory, slot: EquipmentSlot): ItemStack? =
        inv.getItem(slot).takeUnless { it.type.isAir }

    private fun setEquippedSlot(inv: org.bukkit.inventory.PlayerInventory, slot: EquipmentSlot, item: ItemStack?) {
        inv.setItem(slot, item)
    }

    companion object {
        const val BONUS_SOURCE = "armors"
        const val PROFILE_SECTION_ID = "armors"
    }
}
