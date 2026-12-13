package com.mackodes.yggdrasilcore.core.database

import java.sql.Types
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class PlayerProfileRepository(
    private val databaseManager: DatabaseManager,
) {
    fun load(uuid: UUID): PlayerProfile = databaseManager.useConnection { conn ->
        val id = uuid.toString()
        var raceId: String? = null
        var lastRaceChange = 0L
        var raceSuppressed = false

        conn.prepareStatement(
            "SELECT race_id, last_race_change, race_suppressed FROM ygg_players WHERE uuid = ?"
        ).use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs ->
                if (rs.next()) {
                    raceId = rs.getString("race_id")
                    lastRaceChange = rs.getLong("last_race_change")
                    raceSuppressed = rs.getInt("race_suppressed") != 0
                }
            }
        }

        val raceTiers = ConcurrentHashMap<String, Int>()
        conn.prepareStatement(
            "SELECT race_id, tier FROM ygg_race_tiers WHERE uuid = ?"
        ).use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    val tier = rs.getInt("tier").coerceIn(1, 4)
                    if (tier > 1) {
                        raceTiers[rs.getString("race_id").lowercase()] = tier
                    }
                }
            }
        }

        val pity = ConcurrentHashMap<String, Int>()
        conn.prepareStatement(
            "SELECT vault_id, pity_count FROM ygg_vault_pity WHERE uuid = ?"
        ).use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    pity[rs.getString("vault_id")] = rs.getInt("pity_count")
                }
            }
        }

        val now = System.currentTimeMillis()
        val cooldowns = ConcurrentHashMap<String, Long>()
        conn.prepareStatement(
            "SELECT cooldown_key, expires_at FROM ygg_cooldowns WHERE uuid = ? AND expires_at > ?"
        ).use { ps ->
            ps.setString(1, id)
            ps.setLong(2, now)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    cooldowns[rs.getString("cooldown_key")] = rs.getLong("expires_at")
                }
            }
        }

        PlayerProfile(
            uuid = uuid,
            raceId = raceId,
            lastRaceChangeEpochMs = lastRaceChange,
            raceSuppressed = raceSuppressed,
            raceTiers = raceTiers,
            vaultPity = pity,
            cooldowns = cooldowns,
        )
    }

    fun save(profile: PlayerProfile) {
        val now = System.currentTimeMillis()
        profile.pruneExpiredCooldowns(now)
        val id = profile.uuid.toString()

        databaseManager.transaction { conn ->
            val upsertPlayerSql = when (databaseManager.dialect) {
                DatabaseDialect.SQLITE ->
                    """
                    INSERT INTO ygg_players (uuid, race_id, last_race_change, race_suppressed, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT(uuid) DO UPDATE SET
                        race_id = excluded.race_id,
                        last_race_change = excluded.last_race_change,
                        race_suppressed = excluded.race_suppressed,
                        updated_at = excluded.updated_at
                    """.trimIndent()
                DatabaseDialect.MARIADB ->
                    """
                    INSERT INTO ygg_players (uuid, race_id, last_race_change, race_suppressed, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE
                        race_id = VALUES(race_id),
                        last_race_change = VALUES(last_race_change),
                        race_suppressed = VALUES(race_suppressed),
                        updated_at = VALUES(updated_at)
                    """.trimIndent()
            }

            conn.prepareStatement(upsertPlayerSql).use { ps ->
                ps.setString(1, id)
                val race = profile.raceId
                if (race != null) {
                    ps.setString(2, race)
                } else {
                    ps.setNull(2, Types.VARCHAR)
                }
                ps.setLong(3, profile.lastRaceChangeEpochMs)
                ps.setInt(4, if (profile.raceSuppressed) 1 else 0)
                ps.setLong(5, now)
                ps.executeUpdate()
            }

            conn.prepareStatement("DELETE FROM ygg_race_tiers WHERE uuid = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }

            if (profile.raceTiers.isNotEmpty()) {
                conn.prepareStatement(
                    "INSERT INTO ygg_race_tiers (uuid, race_id, tier) VALUES (?, ?, ?)"
                ).use { ps ->
                    profile.raceTiers.forEach { (raceId, tier) ->
                        val clamped = tier.coerceIn(1, 4)
                        if (clamped > 1) {
                            ps.setString(1, id)
                            ps.setString(2, raceId.lowercase())
                            ps.setInt(3, clamped)
                            ps.addBatch()
                        }
                    }
                    ps.executeBatch()
                }
            }

            val upsertPitySql = when (databaseManager.dialect) {
                DatabaseDialect.SQLITE ->
                    """
                    INSERT INTO ygg_vault_pity (uuid, vault_id, pity_count)
                    VALUES (?, ?, ?)
                    ON CONFLICT(uuid, vault_id) DO UPDATE SET pity_count = excluded.pity_count
                    """.trimIndent()
                DatabaseDialect.MARIADB ->
                    """
                    INSERT INTO ygg_vault_pity (uuid, vault_id, pity_count)
                    VALUES (?, ?, ?)
                    ON DUPLICATE KEY UPDATE pity_count = VALUES(pity_count)
                    """.trimIndent()
            }

            if (profile.vaultPity.isNotEmpty()) {
                conn.prepareStatement(upsertPitySql).use { ps ->
                    profile.vaultPity.forEach { (vaultId, count) ->
                        ps.setString(1, id)
                        ps.setString(2, vaultId)
                        ps.setInt(3, count)
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }
            }

            conn.prepareStatement("DELETE FROM ygg_cooldowns WHERE uuid = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }

            if (profile.cooldowns.isNotEmpty()) {
                conn.prepareStatement(
                    "INSERT INTO ygg_cooldowns (uuid, cooldown_key, expires_at) VALUES (?, ?, ?)"
                ).use { ps ->
                    profile.cooldowns.forEach { (key, expiresAt) ->
                        if (expiresAt > now) {
                            ps.setString(1, id)
                            ps.setString(2, key)
                            ps.setLong(3, expiresAt)
                            ps.addBatch()
                        }
                    }
                    ps.executeBatch()
                }
            }
        }
    }
}
