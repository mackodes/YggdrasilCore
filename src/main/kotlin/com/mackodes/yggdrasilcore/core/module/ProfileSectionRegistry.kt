package com.mackodes.yggdrasilcore.core.module

import org.bukkit.entity.Player
import java.util.Collections

fun interface ProfileSectionProvider {
    fun linesFor(player: Player): List<String>
}

/**
 * Collects MiniMessage profile lines from independent feature modules (bloodlines, vaults, armors)
 * for display inside the unified player profile dialog/form.
 */
class ProfileSectionRegistry {
    private val providers = Collections.synchronizedMap(linkedMapOf<String, ProfileSectionProvider>())

    fun register(sectionId: String, provider: ProfileSectionProvider) {
        providers[sectionId.lowercase()] = provider
    }

    fun unregister(sectionId: String) {
        providers.remove(sectionId.lowercase())
    }

    fun collect(player: Player): List<String> {
        val snapshot = synchronized(providers) { providers.values.toList() }
        if (snapshot.isEmpty()) return emptyList()
        return buildList {
            snapshot.forEachIndexed { index, provider ->
                val lines = provider.linesFor(player)
                if (lines.isNotEmpty()) {
                    if (isNotEmpty() && index > 0) add("")
                    addAll(lines)
                }
            }
        }
    }
}
