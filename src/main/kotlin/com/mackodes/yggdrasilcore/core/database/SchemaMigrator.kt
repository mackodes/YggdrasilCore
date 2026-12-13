package com.mackodes.yggdrasilcore.core.database

import java.sql.Connection

class SchemaMigrator(
    private val dialect: DatabaseDialect,
) {
    fun migrate(databaseManager: DatabaseManager) {
        if (dialect == DatabaseDialect.SQLITE) {
            databaseManager.useConnection { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("PRAGMA foreign_keys = ON")
                    stmt.execute("PRAGMA journal_mode = WAL")
                }
            }
        }
        databaseManager.transaction { conn ->
            ensureVersionTable(conn)
            val current = readSchemaVersion(conn)
            if (current < 1) {
                applyV1(conn)
                writeSchemaVersion(conn, 1)
            }
            if (current < 2) {
                applyV2(conn)
                writeSchemaVersion(conn, 2)
            }
            if (current < 3) {
                applyV3(conn)
                writeSchemaVersion(conn, 3)
            }
        }
    }

    private fun ensureVersionTable(conn: Connection) {
        conn.createStatement().use { stmt ->
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_schema_version (
                    id INT PRIMARY KEY,
                    version INT NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    private fun readSchemaVersion(conn: Connection): Int {
        conn.prepareStatement("SELECT version FROM ygg_schema_version WHERE id = 1").use { ps ->
            ps.executeQuery().use { rs ->
                return if (rs.next()) rs.getInt("version") else 0
            }
        }
    }

    private fun writeSchemaVersion(conn: Connection, version: Int) {
        val sql = when (dialect) {
            DatabaseDialect.SQLITE ->
                "INSERT INTO ygg_schema_version (id, version) VALUES (1, ?) ON CONFLICT(id) DO UPDATE SET version = excluded.version"
            DatabaseDialect.MARIADB ->
                "INSERT INTO ygg_schema_version (id, version) VALUES (1, ?) ON DUPLICATE KEY UPDATE version = VALUES(version)"
        }
        conn.prepareStatement(sql).use { ps ->
            ps.setInt(1, version)
            ps.executeUpdate()
        }
    }

    private fun applyV1(conn: Connection) {
        conn.createStatement().use { stmt ->
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_players (
                    uuid VARCHAR(36) PRIMARY KEY,
                    race_id VARCHAR(64),
                    last_race_change BIGINT NOT NULL DEFAULT 0,
                    updated_at BIGINT NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_vault_pity (
                    uuid VARCHAR(36) NOT NULL,
                    vault_id VARCHAR(64) NOT NULL,
                    pity_count INT NOT NULL DEFAULT 0,
                    PRIMARY KEY (uuid, vault_id)
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_cooldowns (
                    uuid VARCHAR(36) NOT NULL,
                    cooldown_key VARCHAR(128) NOT NULL,
                    expires_at BIGINT NOT NULL,
                    PRIMARY KEY (uuid, cooldown_key)
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_vault_locations (
                    world VARCHAR(128) NOT NULL,
                    x INT NOT NULL,
                    y INT NOT NULL,
                    z INT NOT NULL,
                    vault_id VARCHAR(64) NOT NULL,
                    PRIMARY KEY (world, x, y, z)
                )
                """.trimIndent()
            )
        }
    }

    private fun applyV2(conn: Connection) {
        conn.createStatement().use { stmt ->
            stmt.execute("ALTER TABLE ygg_players ADD COLUMN race_suppressed INT NOT NULL DEFAULT 0")
        }
    }

    private fun applyV3(conn: Connection) {
        conn.createStatement().use { stmt ->
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS ygg_race_tiers (
                    uuid VARCHAR(36) NOT NULL,
                    race_id VARCHAR(64) NOT NULL,
                    tier INT NOT NULL DEFAULT 1,
                    PRIMARY KEY (uuid, race_id)
                )
                """.trimIndent()
            )
        }
    }
}
