# Commands & Permissions

Root command: `/yggdrasil` (aliases: `/ygg`, `/yg`).

## Core

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg reload` | Reloads all YAML configs and active modules. | `yggdrasilcore.admin.reload` |
| `/ygg status` | Shows plugin version, active database dialect, module states, and detected hooks. | `yggdrasilcore.admin.status` |
| `/ygg items` | Opens the GUI for items. | `yggdrasilcore.admin.items` |
| `/ygg guide [topic]` | Opens the in-game Java & Bedrock Compendium (bloodlines, catalysts, key crafting, armor smithing, difficulty, bosses, and controls). | `yggdrasilcore.guide` *(default: all players)* |

## Bloodlines & Origins (`races`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg race select` | Opens the bloodline selector if you don't have a race yet. | `yggdrasilcore.race.select` |
| `/yggprofile` *(or `/ygg profile`)* | Opens your live Bloodline Profile (active skill stats, unified tier list with unlocked/locked status, trade-off, and active talisman). | `yggdrasilcore.race.info` |
| `/ygg profile <player>` | Admin view of another player's live Bloodline Profile. | `yggdrasilcore.admin.race.info` |
| `/ygginfo [raceId]` | Publicly views the full Bloodline Codex (skills & passives across Tier I → Master) for your race or any race ID. | `yggdrasilcore.race.info` |
| `/ygg race info [player]` | Views the informative Bloodline Codex for your race or another player's race. | `yggdrasilcore.race.info` / `yggdrasilcore.admin.race.info` |
| `/ygg skill` | Activates your bloodline's active skill (alternative to Double-Sneak). | `yggdrasilcore.race.skill` |
| `/ygg tag [on\|off]` | Toggles overhead race & tier tag visibility for yourself (useful for screenshots). | `yggdrasilcore.race.tag` |
| `/ygg race set <player> <raceId>` | Assigns any bloodline (including Legendary ones) to an online player. | `yggdrasilcore.admin.race.set` |
| `/ygg race reset <player> [openSelect]` | Clears a player's race and opens the selector (`true`, default) or assigns a random standard race (`false`). | `yggdrasilcore.admin.race.reset` |
| `/ygg race give-draught <player> [amount]` | Gives Draught of Yggdrasil Rebirth item(s). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-upgrade-rune <player> <raceId> [amount]` | Gives race-specific Tier II Bloodline Rune(s) (`Tier I → II`). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-tier3-rune <player> <raceId> [amount]` | Gives race-specific Ascended Tier III Rune(s) (`Tier II → III`). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-master-rune <player> <raceId> [amount]` | Gives race-specific Norse Master Rune(s) (`Tier III → Master`). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-shard <player> <tier2\|tier3\|master> [amount]` | Gives Norse rune crafting shard(s). | `yggdrasilcore.admin.race.give` |
| `/ygg race tier <player> <tier>` | Sets a player's standard bloodline tier (`1`, `2`, `3`, `4`, or `master`). | `yggdrasilcore.admin.race.tier` |
| `/ygg race suppress [player]` | Toggles Norns suppression on all standard bloodlines globally (no arg) or on a single player without deleting their race. | `yggdrasilcore.admin.race.suppress` |

## Norse Talismans (`talismans`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg talisman list` | Lists all configured portable Talismans and their IDs. | `yggdrasilcore.talisman.list` |
| `/ygg talisman give <player> <talismanId> [amount]` | Gives portable Talisman item(s) to an online player. | `yggdrasilcore.admin.talisman.give` |

## Mythic Artifacts (`artifacts`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg artifact list` | Lists all configured Mythic Artifacts and their IDs. | `yggdrasilcore.artifact.list` |
| `/ygg artifact give <player> <artifactId> [amount]` | Gives Mythic Artifact item(s) to an online player. | `yggdrasilcore.admin.artifact.give` |

## Norse Armors (`armors`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg armor list` | Lists all configured Norse armor pieces and their sets. | `yggdrasilcore.armor.list` |
| `/ygg armor give <player> <armorId> [amount]` | Gives Norse armor piece(s) to an online player. | `yggdrasilcore.admin.armor.give` |

## Norse Weapons (`weapons`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg weapon list` | Lists all configured craftable mid-game Norse weapons. | `yggdrasilcore.weapon.list` |
| `/ygg weapon give <player> <weaponId> [amount]` | Gives mid-game Norse weapon(s) to an online player. | `yggdrasilcore.admin.weapon.give` |

## Jarl's Vaults (`vaults`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg vault list` | Lists all configured vaults, their stages, and enabled states. | `yggdrasilcore.vault.list` |
| `/ygg vault preview <vaultId>` | Opens the drop preview menu with your live rates and progress. | `yggdrasilcore.vault.preview` |
| `/ygg vault give-key <player> <vaultId> [amount]` | Gives vault key(s) to an online player. | `yggdrasilcore.admin.vault.give` |
| `/ygg vault give-material <player> <materialId> [amount]` | Gives vault key crafting material(s) to an online player. | `yggdrasilcore.admin.vault.give` |
| `/ygg vault bind <vaultId>` | Binds the block you are looking at to a physical vault. | `yggdrasilcore.admin.vault.manage` |
| `/ygg vault unbind` | Unbinds the physical vault block you are looking at. | `yggdrasilcore.admin.vault.manage` |
| `/ygg vault pity <player> <vaultId> [value]` | Views or updates a player's vault milestone counter. | `yggdrasilcore.admin.vault.pity` |

## World Bosses (`bosses`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg boss list` | Lists all 4 event World Bosses, their HP, and enabled states. | `yggdrasilcore.boss.list` |
| `/ygg boss spawn <bossId>` | Summons a colossal World Boss (`hrungnir`, `fafnir`, `thrym`, `hraesvelgr`) at your location. | `yggdrasilcore.admin.boss.spawn` |
| `/ygg boss killall` | Removes all active World Bosses, clears stray rig entities, and increments the purge epoch so unloaded event bosses self-delete on chunk load. | `yggdrasilcore.admin.boss.manage` |

## Levelled Mobs & Norse Elites (`mobs`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg mob list` | Lists all 8 Norse Elites, unlock levels, and enabled states. | `yggdrasilcore.mob.list` |
| `/ygg mob difficulty [preset]` | Views or switches the realm difficulty preset (`midgard`, `jotunheim`, `helheim`, `fimbulwinter`, `ragnarok`). Broadcasts when difficulty rises. | `yggdrasilcore.admin.mob.manage` |
| `/ygg mob scaling <on\|off>` | Toggles hostile mob level scaling live. | `yggdrasilcore.admin.mob.manage` |
| `/ygg mob spawn <mobId> [level]` | Spawns a Norse Elite at your location with an optional level override. | `yggdrasilcore.admin.mob.spawn` |
| `/ygg mob stats` | Shows active level range, scaling state, and current elite count. | `yggdrasilcore.admin.mob.manage` |
| `/ygg mob clear` | Removes all active tracked Norse Elites. | `yggdrasilcore.admin.mob.manage` |

## Notes

- **Activating skills:** Double-Sneak (`Shift ×2` within 400ms by default) is the main combat trigger so Java and Bedrock players don't need extra commands. `/ygg skill` does the exact same thing.
- **Norns suppression:** Sealing a player or all standard races keeps their assigned bloodline stored in the database and restores everything as soon as you toggle it back off.
