package com.mackodes.yggdrasilcore.core.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class DatabaseManager(
    val config: DatabaseConfig,
) : AutoCloseable {
    private val ioExecutor: ExecutorService = Executors.newVirtualThreadPerTaskExecutor()
    val ioDispatcher: CoroutineDispatcher = ioExecutor.asCoroutineDispatcher()
    private val dataSource: HikariDataSource = createDataSource(config)

    val dialect: DatabaseDialect
        get() = config.dialect

    fun migrate() {
        SchemaMigrator(dialect).migrate(this)
    }

    fun <T> useConnection(block: (Connection) -> T): T =
        dataSource.connection.use(block)

    fun <T> transaction(block: (Connection) -> T): T =
        dataSource.connection.use { conn ->
            val previousAutoCommit = conn.autoCommit
            conn.autoCommit = false
            try {
                val result = block(conn)
                conn.commit()
                result
            } catch (ex: Throwable) {
                try {
                    conn.rollback()
                } catch (_: Throwable) {
                }
                throw ex
            } finally {
                try {
                    conn.autoCommit = previousAutoCommit
                } catch (_: Throwable) {
                }
            }
        }

    suspend fun <T> useConnectionAsync(block: (Connection) -> T): T =
        withContext(ioDispatcher) { useConnection(block) }

    suspend fun <T> transactionAsync(block: (Connection) -> T): T =
        withContext(ioDispatcher) { transaction(block) }

    override fun close() {
        try {
            dataSource.close()
        } catch (_: Throwable) {
        }
        ioExecutor.shutdown()
    }

    private fun createDataSource(cfg: DatabaseConfig): HikariDataSource {
        val hikari = HikariConfig().apply {
            poolName = "YggdrasilCore-DB"
            connectionTimeout = 10_000L
            when (cfg.dialect) {
                DatabaseDialect.SQLITE -> {
                    cfg.sqliteFile.parentFile?.mkdirs()
                    driverClassName = "org.sqlite.JDBC"
                    jdbcUrl = "jdbc:sqlite:${cfg.sqliteFile.absolutePath}"
                    maximumPoolSize = 1
                    connectionTestQuery = "SELECT 1"
                }
                DatabaseDialect.MARIADB -> {
                    driverClassName = "org.mariadb.jdbc.Driver"
                    jdbcUrl = "jdbc:mariadb://${cfg.host}:${cfg.port}/${cfg.database}?useSsl=${cfg.useSsl}&characterEncoding=utf8mb4"
                    username = cfg.username
                    password = cfg.password
                    maximumPoolSize = cfg.poolSize
                }
            }
        }
        return HikariDataSource(hikari)
    }
}
