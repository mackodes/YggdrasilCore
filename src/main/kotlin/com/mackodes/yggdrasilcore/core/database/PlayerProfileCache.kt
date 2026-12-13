package com.mackodes.yggdrasilcore.core.database

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

class PlayerProfileCache(
    private val repository: PlayerProfileRepository,
    private val scope: CoroutineScope,
    private val logger: Logger,
) {
    private val cache = ConcurrentHashMap<UUID, PlayerProfile>()
    private val dirty = ConcurrentHashMap.newKeySet<UUID>()

    fun get(uuid: UUID): PlayerProfile? = cache[uuid]

    fun getOrCreate(uuid: UUID): PlayerProfile =
        cache.computeIfAbsent(uuid) { PlayerProfile(uuid) }

    fun loadSync(uuid: UUID): PlayerProfile {
        val loaded = repository.load(uuid)
        cache[uuid] = loaded
        dirty.remove(uuid)
        return loaded
    }

    fun loadAsync(uuid: UUID, onLoaded: ((PlayerProfile) -> Unit)? = null) {
        scope.launch {
            try {
                val loaded = repository.load(uuid)
                cache[uuid] = loaded
                dirty.remove(uuid)
                onLoaded?.invoke(loaded)
            } catch (ex: Exception) {
                logger.severe("Failed to load profile for $uuid: ${ex.message}")
            }
        }
    }

    fun markDirty(uuid: UUID) {
        dirty.add(uuid)
    }

    fun update(uuid: UUID, mutator: (PlayerProfile) -> Unit): PlayerProfile {
        val profile = getOrCreate(uuid)
        mutator(profile)
        dirty.add(uuid)
        return profile
    }

    fun saveAsync(uuid: UUID) {
        val profile = cache[uuid] ?: return
        dirty.remove(uuid)
        scope.launch {
            try {
                repository.save(profile)
            } catch (ex: Exception) {
                dirty.add(uuid)
                logger.severe("Failed to save profile for $uuid: ${ex.message}")
            }
        }
    }

    fun saveAndEvictAsync(uuid: UUID) {
        val profile = cache.remove(uuid) ?: return
        val wasDirty = dirty.remove(uuid)
        if (!wasDirty) return
        scope.launch {
            try {
                repository.save(profile)
            } catch (ex: Exception) {
                logger.severe("Failed to save profile for $uuid: ${ex.message}")
            }
        }
    }

    fun flushDirtyAsync() {
        val snapshot = dirty.toList()
        if (snapshot.isEmpty()) return
        scope.launch {
            snapshot.forEach { uuid ->
                val profile = cache[uuid] ?: return@forEach
                if (dirty.remove(uuid)) {
                    try {
                        repository.save(profile)
                    } catch (ex: Exception) {
                        dirty.add(uuid)
                        logger.severe("Failed to autosave profile for $uuid: ${ex.message}")
                    }
                }
            }
        }
    }

    fun flushAllSync() {
        val snapshot = dirty.toList()
        snapshot.forEach { uuid ->
            val profile = cache[uuid] ?: return@forEach
            dirty.remove(uuid)
            try {
                repository.save(profile)
            } catch (ex: Exception) {
                logger.severe("Failed to flush profile for $uuid on shutdown: ${ex.message}")
            }
        }
        cache.clear()
    }
}
