package com.mackodes.yggdrasilcore.core.database

import org.bukkit.configuration.ConfigurationSection
import java.io.File

enum class DatabaseDialect {
    SQLITE,
    MARIADB,
}

data class DatabaseConfig(
    val dialect: DatabaseDialect,
    val sqliteFile: File,
    val host: String,
    val port: Int,
    val database: String,
    val username: String,
    val password: String,
    val poolSize: Int,
    val useSsl: Boolean,
    val autosaveIntervalSeconds: Long,
) {
    companion object {
        fun fromConfig(section: ConfigurationSection?, dataFolder: File): DatabaseConfig {
            val rawType = section?.getString("type")?.lowercase() ?: "sqlite"
            val dialect = when (rawType) {
                "mariadb", "mysql" -> DatabaseDialect.MARIADB
                else -> DatabaseDialect.SQLITE
            }
            val sqliteName = section?.getString("sqlite.file") ?: "yggdrasilcore.db"
            return DatabaseConfig(
                dialect = dialect,
                sqliteFile = File(dataFolder, sqliteName),
                host = section?.getString("mariadb.host") ?: "localhost",
                port = section?.getInt("mariadb.port", 3306) ?: 3306,
                database = section?.getString("mariadb.database") ?: "yggdrasilcore",
                username = section?.getString("mariadb.username") ?: "root",
                password = section?.getString("mariadb.password") ?: "",
                poolSize = (section?.getInt("mariadb.pool-size", 8) ?: 8).coerceIn(1, 32),
                useSsl = section?.getBoolean("mariadb.use-ssl", false) ?: false,
                autosaveIntervalSeconds = (section?.getLong("autosave-interval-seconds", 300L) ?: 300L).coerceAtLeast(30L),
            )
        }
    }
}
