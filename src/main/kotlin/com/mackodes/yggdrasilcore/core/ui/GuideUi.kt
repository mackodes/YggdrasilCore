package com.mackodes.yggdrasilcore.core.ui

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.hooks.BedrockFormButton
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.action.DialogActionCallback
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.time.Duration
import java.util.Locale

enum class GuideTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: Material,
    val bedrockIcon: String,
) {
    BLOODLINES(
        id = "bloodlines",
        title = "Bloodlines & Catalysts",
        subtitle = "Tier I → Master Runes",
        icon = Material.NETHER_STAR,
        bedrockIcon = "textures/items/book_enchanted.png",
    ),
    VAULTS(
        id = "vaults",
        title = "Vaults & Key Crafting",
        subtitle = "Keys, Pity & Drop Tiers",
        icon = Material.TRIPWIRE_HOOK,
        bedrockIcon = "textures/items/tripwire_hook.png",
    ),
    ARMORS(
        id = "armors",
        title = "Armors & Weapons Smithing",
        subtitle = "Runic, Odin & Mid-Game Gear",
        icon = Material.NETHERITE_CHESTPLATE,
        bedrockIcon = "textures/items/netherite_chestplate.png",
    ),
    MOBS(
        id = "mobs",
        title = "Difficulty & Minibosses",
        subtitle = "Realm Scaling & Elites",
        icon = Material.IRON_SWORD,
        bedrockIcon = "textures/items/iron_sword.png",
    ),
    BOSSES(
        id = "bosses",
        title = "Event World Bosses",
        subtitle = "Raid Scaling & Spoils",
        icon = Material.DRAGON_HEAD,
        bedrockIcon = "textures/items/nether_star.png",
    ),
    COMMANDS(
        id = "commands",
        title = "Commands & Controls",
        subtitle = "Quick Reference",
        icon = Material.WRITABLE_BOOK,
        bedrockIcon = "textures/items/book_writable.png",
    );

    companion object {
        fun fromId(raw: String?): GuideTopic? =
            raw?.trim()?.lowercase()?.let { id -> entries.firstOrNull { it.id == id } }
    }
}

class GuideUi(
    private val plugin: YggdrasilCorePlugin,
) {
    private val legacySerializer = LegacyComponentSerializer.legacySection()

    fun openHub(player: Player) {
        if (!player.isOnline) return
        if (plugin.hooks.bedrock.isBedrockPlayer(player)) {
            openBedrockHub(player)
        } else {
            openJavaHub(player)
        }
    }

    fun openTopic(player: Player, topic: GuideTopic) {
        if (!player.isOnline) return
        val lines = buildTopicLines(topic)
        if (plugin.hooks.bedrock.isBedrockPlayer(player)) {
            openBedrockTopic(player, topic, lines)
        } else {
            openJavaTopic(player, topic, lines)
        }
    }

    private fun openJavaHub(player: Player) {
        val buttons = GuideTopic.entries.map { topic ->
            val label = plugin.messages.parse("<gold><bold>${topic.title}</bold></gold>")
            val tooltip = plugin.messages.parse("<gray>${topic.subtitle}</gray>\n<yellow>Click to open</yellow>")
            ActionButton.builder(label)
                .width(185)
                .tooltip(tooltip)
                .action(callbackAction { openTopic(player, topic) })
                .build()
        }

        val closeButton = ActionButton.builder(plugin.messages.parse("<gray>Close</gray>"))
            .width(140)
            .action(callbackAction {})
            .build()

        val dialog = Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(plugin.messages.parse("<gold><bold>Yggdrasil Compendium</bold></gold>"))
                        .body(
                            listOf(
                                DialogBody.plainMessage(
                                    plugin.messages.parse(
                                        "<gray>Browse recipes, bloodline catalysts, smithing upgrades, realm scaling, and controls.</gray>"
                                    ),
                                    300,
                                )
                            )
                        )
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build()
                )
                .type(
                    DialogType.multiAction(buttons)
                        .columns(2)
                        .exitAction(closeButton)
                        .build()
                )
        }
        player.showDialog(dialog)
    }

    private fun openJavaTopic(player: Player, topic: GuideTopic, lines: List<String>) {
        val headerText = Component.join(
            JoinConfiguration.newlines(),
            listOf(
                plugin.messages.parse("<gold><bold>${topic.title}</bold></gold>"),
                plugin.messages.parse("<gray>${topic.subtitle}</gray>"),
            ),
        )
        val header = DialogBody.item(ItemStack.of(topic.icon))
            .description(DialogBody.plainMessage(headerText, 240))
            .showDecorations(false)
            .showTooltip(false)
            .build()

        val backButton = ActionButton.builder(plugin.messages.parse("<yellow>← Back to Guide</yellow>"))
            .width(150)
            .action(callbackAction { openHub(player) })
            .build()

        val closeButton = ActionButton.builder(plugin.messages.parse("<gray>Close</gray>"))
            .width(120)
            .action(callbackAction {})
            .build()

        val dialog = Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(plugin.messages.parse("<gold><bold>${topic.title}</bold></gold>"))
                        .body(
                            listOf(
                                header,
                                DialogBody.plainMessage(joinLines(lines), 310),
                            )
                        )
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build()
                )
                .type(DialogType.confirmation(backButton, closeButton))
        }
        player.showDialog(dialog)
    }

    private fun openBedrockHub(player: Player) {
        val topics = GuideTopic.entries
        val buttons = topics.map { topic ->
            BedrockFormButton(
                label = "§6§l${topic.title}\n§7${topic.subtitle}",
                iconPath = topic.bedrockIcon,
            )
        }
        val sent = plugin.hooks.bedrock.sendSimpleForm(
            playerId = player.uniqueId,
            title = "Yggdrasil Compendium",
            content = "Select a topic to view recipes, upgrades, and progression details.",
            buttons = buttons,
            onSelect = { index ->
                if (player.isOnline && index in topics.indices) {
                    openTopic(player, topics[index])
                }
            },
            onClose = {},
        )
        if (!sent) {
            openJavaHub(player)
        }
    }

    private fun openBedrockTopic(player: Player, topic: GuideTopic, lines: List<String>) {
        val content = buildString {
            lines.forEach { line ->
                append(if (line.isEmpty()) "" else toLegacy(line)).append('\n')
            }
        }.trimEnd()

        val sent = plugin.hooks.bedrock.sendSimpleForm(
            playerId = player.uniqueId,
            title = topic.title,
            content = content,
            buttons = listOf(
                BedrockFormButton("§e← Back to Guide"),
                BedrockFormButton("§7Close"),
            ),
            onSelect = { index ->
                if (player.isOnline && index == 0) {
                    openHub(player)
                }
            },
            onClose = {},
        )
        if (!sent) {
            openJavaTopic(player, topic, lines)
        }
    }

    private fun buildTopicLines(topic: GuideTopic): List<String> = when (topic) {
        GuideTopic.BLOODLINES -> buildBloodlinesLines()
        GuideTopic.VAULTS -> buildVaultsLines()
        GuideTopic.ARMORS -> buildArmorsLines()
        GuideTopic.MOBS -> buildMobsLines()
        GuideTopic.BOSSES -> buildBossesLines()
        GuideTopic.COMMANDS -> buildCommandsLines()
    }

    private fun buildBloodlinesLines(): List<String> = buildList {
        add("<aqua><bold>Bloodline Rune Crafting</bold></aqua>")
        add("  <white>• Tier II Rune:</white> <gray>8× Asgardian Ember + Bloodline Catalyst (center)</gray>")
        add("  <white>• Tier III Rune:</white> <gray>8× Niflheim Frost + Tier II Rune (center)</gray>")
        add("  <white>• Master Rune:</white> <gray>7× Valhalla Aether + Nether Star (top) + Tier III Rune (center)</gray>")
        add("")
        add("<aqua><bold>Standard Bloodline Catalysts</bold></aqua>")
        val selectable = plugin.racesModule?.registry?.selectable().orEmpty()
        if (selectable.isEmpty()) {
            add("  <gray>Races module is disabled.</gray>")
        } else {
            selectable.forEach { race ->
                val catalyst = race.catalystMaterial?.let(::formatMaterialName) ?: "None"
                add("  <white>• ${race.displayName}:</white> <yellow>$catalyst</yellow>")
            }
        }
        add("")
        add("<aqua><bold>Where Rune Shards Drop</bold></aqua>")
        add("  <gray>• Early Chests & Norse Elites drop Asgardian Embers & Niflheim Frost.</gray>")
        add("  <gray>• High-Risk Chests & Jarl's Vault drop Tier III runes & shards.</gray>")
        add("  <gray>• World Bosses, Muspel Pyromancer, Dragon & Wither drop Valhalla Aether.</gray>")
    }

    private fun buildVaultsLines(): List<String> = buildList {
        add("<aqua><bold>Vault Key Crafting</bold></aqua>")
        add("  <white>• Karl's Key:</white> <gray>4× Runic Key Shards + 1× Iron Ingot</gray>")
        add("  <white>• Jarl's Key:</white> <gray>2× Karl's Keys + 3× Iron Blocks + 1× Jarl Key Rune</gray>")
        add("  <white>• Odin's Key:</white> <gray>3× Jarl's Keys + 3× Gold Blocks + 1× Nether Star</gray>")
        add("  <dark_gray>  (Armor upgrades now use dedicated Smithing Templates.)</dark_gray>")
        add("")
        add("<aqua><bold>Vault Tiers & Pity</bold></aqua>")
        val vaults = plugin.vaultsModule?.registry?.all().orEmpty()
        if (vaults.isEmpty()) {
            add("  <gray>Vaults module is disabled.</gray>")
        } else {
            vaults.forEach { vault ->
                val focus = when (vault.id) {
                    "karls_wooden" -> "Talismans & Tier II Runes"
                    "jarls_runic" -> "Ascended Tier III Runes & Artifacts"
                    "odins_mythic" -> "Master Runes & Mythic Artifacts"
                    else -> vault.recommendedStage
                }
                add("  <white>• ${vault.displayName}</white> <gray>(Pity ${vault.pityThreshold} · ${vault.recommendedStage})</gray>")
                add("    <gray>Focus: $focus</gray>")
            }
        }
        add("")
        add("<aqua><bold>Material Drop Sources</bold></aqua>")
        val acq = plugin.vaultsModule?.registry?.settings?.acquisition
        if (acq != null) {
            add("  <gray>• Early Chests: ${pct(acq.earlyChestKeyChance)} Karl's Key, ${pct(acq.earlyChestShardChance)} Key Shard, ${pct(acq.earlyChestTier2ShardChance)} Ember</gray>")
            add("  <gray>• High-Risk Chests: ${pct(acq.highRiskChestKeyChance)} Key, ${pct(acq.highRiskChestJarlRuneChance)} Jarl Rune, ${pct(acq.highRiskChestRunicTemplateChance)} Runic Template, ${pct(acq.highRiskChestAsgardianTemplateChance)} Asgardian Template</gray>")
            add("  <gray>• Norse Elites: ${pct(acq.minibossJarlRuneChance)} Jarl Rune, ${pct(acq.minibossRunicTemplateChance)} Runic Template (scales with realm difficulty)</gray>")
            add("  <gray>• Ender Dragon / Wither: ${pct(acq.endgameBossMythicKeyChance)} Odin Key, ${pct(acq.endgameBossAsgardianTemplateChance)} Asgardian Template, ${pct(acq.endgameBossMasterShardChance)} Master Shard</gray>")
        } else {
            add("  <gray>Vaults acquisition settings unavailable.</gray>")
        }
        add("  <dark_gray>• Warden does not drop Odin Key Runes.</dark_gray>")
    }

    private fun buildArmorsLines(): List<String> = buildList {
        add("<aqua><bold>Smithing Table Upgrades</bold></aqua>")
        add("  <gray>Existing enchantments are preserved. Templates are non-duplicatable and consumed on each upgrade.</gray>")
        add("  <white>• Runic Battlegear:</white> <aqua>Runic Smithing Template</aqua> <gray>+ Netherite Armor + Iron Block</gray>")
        add("  <white>• Odin's Golden Armor:</white> <gold>Asgardian Smithing Template</gold> <gray>+ Runic Armor + Gold Block</gray>")
        add("  <red>  Requires Master Bloodline Tier to equip Odin's Armor.</red>")
        add("")
        add("<aqua><bold>Set Bonuses</bold></aqua>")
        val sets = plugin.armorsModule?.registry?.sets.orEmpty()
        if (sets.isEmpty()) {
            add("  <gray>Armors module is disabled.</gray>")
        } else {
            sets.values.forEach { set ->
                val masterTag = if (set.requiresMasterTier) " <red>(Master Tier)</red>" else ""
                add("  <white>• ${set.displayName}$masterTag</white>")
                val twoPc = buildList {
                    if (set.twoPieceProjectileExplosionReduction > 0.0) {
                        add("-${pct(set.twoPieceProjectileExplosionReduction)} proj/explosion")
                    }
                    if (set.twoPieceMagicReduction > 0.0) {
                        add("-${pct(set.twoPieceMagicReduction)} magic")
                    }
                }.joinToString(", ")
                if (twoPc.isNotEmpty()) add("    <green>2pc:</green> <gray>$twoPc damage</gray>")
                val fourPc = buildList {
                    if (set.fourPieceSkillCooldownReduction > 0.0) {
                        add("-${pct(set.fourPieceSkillCooldownReduction)} Skill CD")
                    }
                    if (set.fourPieceCastAbsorptionTicks > 0) {
                        add("Absorption ${roman(set.fourPieceCastAbsorptionAmplifier + 1)} on cast")
                    }
                    if (set.fourPieceCastResistanceTicks > 0) {
                        add("Resistance ${roman(set.fourPieceCastResistanceAmplifier + 1)} on cast")
                    }
                    if (set.emergencyPulseHpThreshold > 0.0) {
                        add("Emergency poise below ${pct(set.emergencyPulseHpThreshold)} HP")
                    }
                }.joinToString(", ")
                if (fourPc.isNotEmpty()) add("    <green>4pc:</green> <gray>$fourPc</gray>")
            }
        }
        add("")
        add("<aqua><bold>Where Smithing Templates Drop</bold></aqua>")
        add("  <gray>• Runic Smithing Template: Norse Elites, high-risk chests, Warden/Elder Guardian & Jarl's Vault.</gray>")
        add("  <gray>• Asgardian Smithing Template: World Bosses, Fallen Valkyrie, high-risk chests, Odin's Vault & Dragon/Wither.</gray>")
        add("")
        add("<aqua><bold>Mid-Game Norse Weapons</bold></aqua>")
        add("  <gray>All use Runic Smithing Template + keep enchantments:</gray>")
        add("  <white>• Ulfberht Blade:</white> <gray>Diamond Sword + Iron Block (+15% vs Elites/Undead/Illagers)</gray>")
        add("  <white>• Skeggöx:</white> <gray>Diamond Axe + Iron Block (Crits/shield hits apply Weakness I)</gray>")
        add("  <white>• Seax of Nidavellir:</white> <gray>Diamond Sword + Amethyst Block (Faster swing, 4th-hit +2.5 dmg)</gray>")
        add("  <white>• Jötunn-Bane Longbow:</white> <gray>Bow + Bone Block (+15% arrow speed, full draw Slowness I)</gray>")
        add("  <white>• Atgeir:</white> <gray>Diamond Sword + Copper Block (+0.60 block reach, slower swing)</gray>")
        add("  <white>• Runic Battle Shield:</white> <gray>Shield + Iron Block (Blocking melee deals 1.5 recoil dmg, 4s CD)</gray>")
    }

    private fun buildMobsLines(): List<String> = buildList {
        val mobRegistry = plugin.mobsModule?.registry
        if (mobRegistry == null) {
            add("<gray>Mobs module is disabled.</gray>")
            return@buildList
        }
        val active = mobRegistry.activePreset()
        add("<aqua><bold>Active Realm Difficulty</bold></aqua>")
        add("  <white>${active.displayName}</white> <gray>(Lv.${active.minLevel}–${active.maxLevel} · ${formatMult(active.dropChanceMultiplier)} drops)</gray>")
        add("")
        add("<aqua><bold>Realm Difficulty Presets</bold></aqua>")
        mobRegistry.allPresets().forEach { preset ->
            val marker = if (preset.id == active.id) "<green>▶</green> " else "  "
            add("$marker<white>${preset.displayName}:</white> <gray>Lv.${preset.minLevel}–${preset.maxLevel} · ${formatMult(preset.dropChanceMultiplier)} drops</gray>")
        }
        add("")
        add("<aqua><bold>Progression Protection & Drops</bold></aqua>")
        val prog = mobRegistry.settings.progression
        add("  <gray>• Spawn Safe Zone: within ${prog.spawnSafeRadiusBlocks.toInt()}b (capped at Lv.${prog.spawnSafeMaxHostileLevel}).</gray>")
        if (prog.tierAwareSpawning) {
            add("  <gray>• Tier-Aware Spawning keeps early players matched to manageable foes.</gray>")
        }
        add("  <gray>• Muspel Pyromancer drops rare Master Shards (Valhalla Aether).</gray>")
        add("  <gray>• Fallen Valkyrie drops rare Odin Key Runes.</gray>")
    }

    private fun buildBossesLines(): List<String> = buildList {
        add("<aqua><bold>Event World Bosses</bold></aqua>")
        add("  <white>• Hrungnir</white> <gray>— Stone Jotunn Champion</gray>")
        add("  <white>• Fáfnir</white> <gray>— Cursed Hoard-Wyrm</gray>")
        add("  <white>• Thrym</white> <gray>— Frost Giant King</gray>")
        add("  <white>• Hræsvelgr</white> <gray>— Corpse-Swallower Eagle</gray>")
        add("")
        add("<aqua><bold>Raid Mechanics</bold></aqua>")
        add("  <gray>• 3-phase fights with live raid scaling based on nearby players.</gray>")
        add("  <gray>• Ranged Ward dulls attacks from farther than 28 blocks — press closer!</gray>")
        add("  <gray>• Defeating a boss awards spoils based on combat contribution.</gray>")
        add("")
        add("<aqua><bold>Spoils Highlights</bold></aqua>")
        add("  <white>• Champion (#1 Damage):</white> <gray>Odin's Key, 2–3× Master Shards & 60% Odin Key Rune.</gray>")
        add("  <white>• Qualifying Raiders:</white> <gray>Jarl's Key, Runic/T3 Shards, 50% Master Shard & 12% Odin Key Rune.</gray>")
    }

    private fun buildCommandsLines(): List<String> = buildList {
        add("<aqua><bold>Combat & Controls</bold></aqua>")
        add("  <white>• Double-Sneak</white> <gray>(or /ygg skill) — Activate your bloodline skill.</gray>")
        add("")
        add("<aqua><bold>Player Commands</bold></aqua>")
        add("  <white>• /ygg guide [topic]</white> <gray>— Open this Compendium.</gray>")
        add("  <white>• /yggprofile</white> <gray>— View your live Bloodline Profile & active Talisman.</gray>")
        add("  <white>• /ygginfo [race]</white> <gray>— Browse bloodline tiers & skill scaling.</gray>")
        add("  <white>• /ygg tag [on|off]</white> <gray>— Toggle overhead race & tier tags.</gray>")
        add("  <white>• /ygg vault preview <id></white> <gray>— View live vault drop rates & pity progress.</gray>")
        add("  <white>• /ygg race select</white> <gray>— Open the selector if you have no bloodline.</gray>")
    }

    private fun callbackAction(action: () -> Unit): DialogAction =
        DialogAction.customClick(
            DialogActionCallback { _, audience ->
                val target = audience as? Player ?: return@DialogActionCallback
                if (!target.isOnline) return@DialogActionCallback
                plugin.server.scheduler.runTask(plugin, Runnable { action() })
            },
            ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(10))
                .build(),
        )

    private fun joinLines(lines: List<String>): Component = Component.join(
        JoinConfiguration.newlines(),
        lines.map { line -> if (line.isEmpty()) Component.empty() else plugin.messages.parse(line) },
    )

    private fun toLegacy(miniMessage: String): String =
        legacySerializer.serialize(plugin.messages.parse(miniMessage))

    private fun formatMaterialName(material: Material): String =
        material.name.lowercase(Locale.ROOT)
            .split('_')
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }

    private fun pct(fraction: Double): String {
        val value = fraction * 100.0
        return if (value % 1.0 == 0.0) {
            "${value.toInt()}%"
        } else {
            String.format(Locale.US, "%.1f%%", value)
        }
    }

    private fun formatMult(multiplier: Double): String =
        String.format(Locale.US, "%.2f×", multiplier)

    private fun roman(level: Int): String = when (level) {
        1 -> "I"
        2 -> "II"
        3 -> "III"
        4 -> "IV"
        else -> level.toString()
    }
}
