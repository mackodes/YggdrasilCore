package com.mackodes.yggdrasilcore.bosses

import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class BossAbilityExecutor(plugin: Plugin) {
    private val helpers = BossAbilityHelpers(plugin)
    private val hrungnir = HrungnirAbilities(helpers)
    private val fafnir = FafnirAbilities(helpers)
    private val thrym = ThrymAbilities(helpers)
    private val hraesvelgr = HraesvelgrAbilities(helpers)

    fun execute(boss: ActiveBoss, ability: BossAbilityType, target: Player) {
        val p2 = boss.phaseTwo
        when (ability) {
            BossAbilityType.WHETSTONE_SLAM -> hrungnir.whetstoneSlam(boss, p2)
            BossAbilityType.BOULDER_TOSS -> hrungnir.boulderToss(boss, target, p2)
            BossAbilityType.WHETSTONE_BARRAGE -> hrungnir.whetstoneBarrage(boss, p2)
            BossAbilityType.TECTONIC_FISSURE -> hrungnir.tectonicFissure(boss, target)
            BossAbilityType.STONEQUAKE -> hrungnir.stonequake(boss)
            BossAbilityType.EARTHEN_WARD -> hrungnir.earthenWard(boss)
            BossAbilityType.JOTUNN_LEAP_CRUSH -> hrungnir.jotunnLeapCrush(boss, target)
            BossAbilityType.GULLFAXI_CHARGE -> hrungnir.gullfaxiCharge(boss, target)
            BossAbilityType.RUMBLE_OF_JOTUNHEIM -> hrungnir.rumbleOfJotunheim(boss)

            BossAbilityType.CURSED_FLAME_BREATH -> fafnir.cursedFlameBreath(boss, target, p2)
            BossAbilityType.TAIL_SWEEP -> fafnir.tailSweep(boss, p2)
            BossAbilityType.DRAGONFIRE_VOLLEY -> fafnir.dragonfireVolley(boss, p2)
            BossAbilityType.CURSED_GOLD_RAIN -> fafnir.cursedGoldRain(boss)
            BossAbilityType.GREED_BURST -> fafnir.greedBurst(boss)
            BossAbilityType.VENOM_COIL -> fafnir.venomCoil(boss)
            BossAbilityType.WYRM_SLITHER_LUNGE -> fafnir.wyrmSlitherLunge(boss, target)
            BossAbilityType.MIASMA_LOB -> fafnir.miasmaLob(boss)
            BossAbilityType.CURSE_OF_ANDVARI -> fafnir.curseOfAndvari(boss)

            BossAbilityType.GLACIAL_STOMP -> thrym.glacialStomp(boss, p2)
            BossAbilityType.ICE_LANCE -> thrym.iceLance(boss, target, p2)
            BossAbilityType.HAILSTORM_BARRAGE -> thrym.hailstormBarrage(boss, p2)
            BossAbilityType.PERMAFROST_NOVA -> thrym.permafrostNova(boss)
            BossAbilityType.BLIZZARD_VORTEX -> thrym.blizzardVortex(boss)
            BossAbilityType.FROST_PILLARS -> thrym.frostPillars(boss)
            BossAbilityType.RIME_STEP_BLINK -> thrym.rimeStepBlink(boss, target)
            BossAbilityType.GLACIAL_CHARGE -> thrym.glacialCharge(boss, target)
            BossAbilityType.HEART_OF_NIFLHEIM -> thrym.heartOfNiflheim(boss)

            BossAbilityType.GALE_DIVE -> hraesvelgr.galeDive(boss, target, p2)
            BossAbilityType.RAZOR_FEATHERS -> hraesvelgr.razorFeathers(boss, target, p2)
            BossAbilityType.GALE_TORNADO -> hraesvelgr.galeTornado(boss, target, p2)
            BossAbilityType.STORM_SNIPE -> hraesvelgr.stormSnipe(boss)
            BossAbilityType.TEMPEST_CYCLONE -> hraesvelgr.tempestCyclone(boss)
            BossAbilityType.SKYFALL -> hraesvelgr.skyfall(boss)
            BossAbilityType.GALE_STRAFE -> hraesvelgr.galeStrafe(boss, target)
            BossAbilityType.FEATHER_TEMPEST -> hraesvelgr.featherTempest(boss)
            BossAbilityType.WRATH_OF_CORPSE_SWALLOWER -> hraesvelgr.wrathOfCorpseSwallower(boss)
        }
    }
}
