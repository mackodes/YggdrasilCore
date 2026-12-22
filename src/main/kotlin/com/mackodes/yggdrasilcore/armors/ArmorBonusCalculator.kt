package com.mackodes.yggdrasilcore.armors

data class EquippedArmorState(
    val setCounts: Map<String, Int> = emptyMap(),
    val primarySetId: String? = null,
    val primarySetCount: Int = 0,
    val projectileExplosionReduction: Double = 0.0,
    val magicReduction: Double = 0.0,
    val skillCooldownReduction: Double = 0.0,
    val castAbsorptionTicks: Int = 0,
    val castAbsorptionAmplifier: Int = 0,
    val castResistanceTicks: Int = 0,
    val castResistanceAmplifier: Int = 0,
    val emergencyPulseHpThreshold: Double = 0.0,
    val emergencyPulseCooldownSeconds: Long = 0L,
    val emergencyPulseDurationTicks: Int = 0,
) {
    val hasEmergencyPulse: Boolean
        get() = emergencyPulseHpThreshold > 0.0 && emergencyPulseDurationTicks > 0

    companion object {
        val EMPTY = EquippedArmorState()
    }
}

object ArmorBonusCalculator {
    fun compute(
        equippedPieces: List<ArmorPieceDefinition>,
        sets: Map<String, ArmorSetDefinition>,
    ): EquippedArmorState {
        if (equippedPieces.isEmpty()) return EquippedArmorState.EMPTY

        val counts = LinkedHashMap<String, Int>()
        equippedPieces.forEach { piece ->
            if (piece.setId.isNotBlank()) {
                counts[piece.setId] = (counts[piece.setId] ?: 0) + 1
            }
        }

        var projectileExplosion = 0.0
        var magic = 0.0
        var skillCooldown = 0.0
        var castAbsTicks = 0
        var castAbsAmp = 0
        var castResTicks = 0
        var castResAmp = 0
        var emergencyThreshold = 0.0
        var emergencyCooldown = 0L
        var emergencyDuration = 0

        counts.forEach { (setId, count) ->
            val setDef = sets[setId] ?: return@forEach
            if (count >= 2) {
                projectileExplosion = maxOf(projectileExplosion, setDef.twoPieceProjectileExplosionReduction)
                magic = maxOf(magic, setDef.twoPieceMagicReduction)
            }
            if (count >= 4) {
                skillCooldown = maxOf(skillCooldown, setDef.fourPieceSkillCooldownReduction)
                if (setDef.fourPieceCastAbsorptionTicks > castAbsTicks ||
                    (setDef.fourPieceCastAbsorptionTicks == castAbsTicks && setDef.fourPieceCastAbsorptionAmplifier > castAbsAmp)
                ) {
                    castAbsTicks = setDef.fourPieceCastAbsorptionTicks
                    castAbsAmp = setDef.fourPieceCastAbsorptionAmplifier
                }
                if (setDef.fourPieceCastResistanceTicks > castResTicks ||
                    (setDef.fourPieceCastResistanceTicks == castResTicks && setDef.fourPieceCastResistanceAmplifier > castResAmp)
                ) {
                    castResTicks = setDef.fourPieceCastResistanceTicks
                    castResAmp = setDef.fourPieceCastResistanceAmplifier
                }
                if (setDef.emergencyPulseHpThreshold > emergencyThreshold) {
                    emergencyThreshold = setDef.emergencyPulseHpThreshold
                    emergencyCooldown = setDef.emergencyPulseCooldownSeconds
                    emergencyDuration = setDef.emergencyPulseDurationTicks
                }
            }
        }

        val primary = counts.entries
            .filter { it.value >= 2 }
            .maxWithOrNull(
                compareBy<Map.Entry<String, Int>> { it.value }
                    .thenBy { sets[it.key]?.requiresMasterTier == true }
            )

        return EquippedArmorState(
            setCounts = counts,
            primarySetId = primary?.key,
            primarySetCount = primary?.value ?: 0,
            projectileExplosionReduction = projectileExplosion.coerceIn(0.0, 0.75),
            magicReduction = magic.coerceIn(0.0, 0.75),
            skillCooldownReduction = skillCooldown.coerceIn(0.0, 0.50),
            castAbsorptionTicks = castAbsTicks,
            castAbsorptionAmplifier = castAbsAmp,
            castResistanceTicks = castResTicks,
            castResistanceAmplifier = castResAmp,
            emergencyPulseHpThreshold = emergencyThreshold,
            emergencyPulseCooldownSeconds = emergencyCooldown,
            emergencyPulseDurationTicks = emergencyDuration,
        )
    }
}
