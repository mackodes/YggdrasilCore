package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Bukkit
import org.bukkit.entity.AbstractVillager
import org.bukkit.entity.Enemy
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import org.bukkit.persistence.PersistentDataType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RaceTargetPolicy {
    private val pvpPairs = ConcurrentHashMap<String, Long>()

    fun recordPvpHit(a: UUID, b: UUID, nowMs: Long = System.currentTimeMillis()) {
        if (a == b) return
        pvpPairs[pairKey(a, b)] = nowMs + PVP_MEMORY_MS
    }

    fun isInPvp(a: UUID, b: UUID, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (a == b) return false
        val key = pairKey(a, b)
        val expiresAt = pvpPairs[key] ?: return false
        if (expiresAt <= nowMs) {
            pvpPairs.remove(key, expiresAt)
            return false
        }
        return true
    }

    fun clearPlayer(uuid: UUID) {
        val token = uuid.toString()
        pvpPairs.keys.removeIf { it.contains(token) }
    }

    fun clearAll() {
        pvpPairs.clear()
    }

    fun isAlly(caster: Player, other: Player): Boolean {
        if (caster.uniqueId == other.uniqueId) return false
        val scoreboard = Bukkit.getScoreboardManager().mainScoreboard
        val casterTeam = scoreboard.getEntryTeam(caster.name)
        val otherTeam = scoreboard.getEntryTeam(other.name)
        val sameTeam = casterTeam != null && otherTeam != null && casterTeam.name == otherTeam.name
        val opposingTeams = casterTeam != null && otherTeam != null && casterTeam.name != otherTeam.name
        val inPvp = isInPvp(caster.uniqueId, other.uniqueId)
        return evaluatePlayerAlly(sameTeam, opposingTeams, inPvp)
    }

    fun isHostileTarget(caster: Player, entity: LivingEntity, keys: PluginKeys?): Boolean {
        if (entity.uniqueId == caster.uniqueId || entity.isDead) return false
        if (entity is Player) return !isAlly(caster, entity)
        if (entity is Tameable && entity.isTamed) return false
        if (entity is AbstractVillager) return false
        if (keys != null) {
            val pdc = entity.persistentDataContainer
            if (pdc.has(keys.bossId, PersistentDataType.STRING) ||
                pdc.has(keys.norseMobId, PersistentDataType.STRING)
            ) {
                return true
            }
        }
        if (entity is Enemy) return true
        if (entity is Mob && entity.target != null) return true
        return false
    }

    companion object {
        const val PVP_MEMORY_MS = 10_000L

        fun evaluatePlayerAlly(sameTeam: Boolean, opposingTeams: Boolean, inPvp: Boolean): Boolean = when {
            sameTeam -> true
            opposingTeams -> false
            else -> !inPvp
        }

        private fun pairKey(a: UUID, b: UUID): String {
            val sa = a.toString()
            val sb = b.toString()
            return if (sa <= sb) "$sa:$sb" else "$sb:$sa"
        }
    }
}
