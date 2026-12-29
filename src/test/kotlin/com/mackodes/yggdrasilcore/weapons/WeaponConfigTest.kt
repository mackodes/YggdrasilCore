package com.mackodes.yggdrasilcore.weapons

import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.EntityType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

class WeaponConfigTest {
    private fun loadBundledConfig(): WeaponConfiguration {
        val stream = requireNotNull(javaClass.classLoader.getResourceAsStream("weapons.yml")) {
            "weapons.yml resource missing from classpath"
        }
        val yaml = YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8))
        return WeaponConfigLoader.parse(yaml)
    }

    @Test
    fun `loads all 6 craftable mid-game Norse weapons and shield with unique CMDs and runic template`() {
        val config = loadBundledConfig()
        assertTrue(config.settings.smithingEnabled)
        assertTrue(config.settings.preserveEnchantmentsOnUpgrade)
        assertEquals(6, config.weapons.size)

        val expectedIds = setOf(
            "ulfberht_blade",
            "skeggox",
            "seax_nidavellir",
            "jotunn_longbow",
            "atgeir",
            "runic_shield",
        )
        assertEquals(expectedIds, config.weapons.keys)

        val cmds = config.weapons.values.mapNotNull { it.customModelData }
        assertEquals(6, cmds.size)
        assertEquals(setOf(1701, 1702, 1703, 1704, 1705, 1706), cmds.toSet())

        config.weapons.values.forEach { w ->
            assertEquals("runic_smithing_template", w.smithingTemplate)
            assertNotNull(w.smithingFrom, "Weapon '${w.id}' must define smithing-from")
            assertNotNull(w.smithingAddition, "Weapon '${w.id}' must define smithing-addition")
            assertTrue(w.lore.isNotEmpty(), "Weapon '${w.id}' must define lore")
        }

        val atgeir = config.weapons.getValue("atgeir")
        assertEquals(0.60, atgeir.attributes.entityInteractionRange!!, 1e-6)
        assertEquals(-2.65, atgeir.attributes.attackSpeed!!, 1e-6)

        val seax = config.weapons.getValue("seax_nidavellir")
        assertEquals(-2.0, seax.attributes.attackSpeed!!, 1e-6)
        assertEquals(4, seax.stats.comboHits)
        assertEquals(2.5, seax.stats.comboBonusDamage, 1e-6)

        val bow = config.weapons.getValue("jotunn_longbow")
        assertEquals(Material.BOW, bow.material)
        assertFalse(bow.attributes.hasAny())
        assertEquals(1.15, bow.stats.velocityMultiplier, 1e-6)

        val shield = config.weapons.getValue("runic_shield")
        assertEquals(Material.SHIELD, shield.material)
        assertEquals(Material.IRON_BLOCK, shield.smithingAddition)
        assertEquals("weapon_runic_shield", shield.itemModel)
        assertEquals(1.5, shield.stats.blockRecoilDamage, 1e-6)
        assertEquals(4L, shield.stats.blockRecoilCooldownSeconds)
    }

    @Test
    fun `combo helper counts consecutive hits within window and resets after trigger or timeout`() {
        val (s1, t1) = WeaponListener.computeComboStep(null, 1_000L, comboHits = 4, windowMs = 4_000L)
        assertEquals(1, s1.count)
        assertFalse(t1)

        val (s2, t2) = WeaponListener.computeComboStep(s1, 2_000L, comboHits = 4, windowMs = 4_000L)
        assertEquals(2, s2.count)
        assertFalse(t2)

        val (s3, t3) = WeaponListener.computeComboStep(s2, 3_000L, comboHits = 4, windowMs = 4_000L)
        assertEquals(3, s3.count)
        assertFalse(t3)

        val (s4, t4) = WeaponListener.computeComboStep(s3, 4_000L, comboHits = 4, windowMs = 4_000L)
        assertEquals(0, s4.count)
        assertTrue(t4)

        val (expired, te) = WeaponListener.computeComboStep(s2, 10_000L, comboHits = 4, windowMs = 4_000L)
        assertEquals(1, expired.count)
        assertFalse(te)
    }

    @Test
    fun `ulfberht target helper matches undead and illagers but skips passive mobs`() {
        assertTrue(WeaponListener.isEligibleUlfberhtTargetType(EntityType.ZOMBIE))
        assertTrue(WeaponListener.isEligibleUlfberhtTargetType(EntityType.VINDICATOR))
        assertTrue(WeaponListener.isEligibleUlfberhtTargetType(EntityType.WITHER))
        assertFalse(WeaponListener.isEligibleUlfberhtTargetType(EntityType.COW))
        assertFalse(WeaponListener.isEligibleUlfberhtTargetType(EntityType.VILLAGER))
    }
}
