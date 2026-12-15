# Commands & Permissions

Root command: `/yggdrasil` (aliases: `/ygg`, `/yg`).

## Core

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg reload` | Reloads all YAML configs and active modules. | `yggdrasilcore.admin.reload` |
| `/ygg status` | Shows plugin version, active database dialect, module states, and detected hooks. | `yggdrasilcore.admin.status` |
| `/ygg items` | Opens the GUI for items. | `yggdrasilcore.admin.items` |

## Bloodlines & Origins (`races`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg race select` | Opens the bloodline selector if you don't have a race yet. | `yggdrasilcore.race.select` |
| `/yggprofile` *(or `/ygg profile`)* | Opens your live Bloodline Profile (active skill stats, unified tier list with unlocked/locked status, trade-off, and active talisman). | `yggdrasilcore.race.info` |
| `/ygg profile <player>` | Admin view of another player's live Bloodline Profile. | `yggdrasilcore.admin.race.info` |
| `/ygginfo [raceId]` | Publicly views the full Bloodline Codex (skills & passives across Tier I → Master) for your race or any race ID. | `yggdrasilcore.race.info` |
| `/ygg race info [player]` | Views the informative Bloodline Codex for your race or another player's race. | `yggdrasilcore.race.info` / `yggdrasilcore.admin.race.info` |
| `/ygg skill` | Activates your bloodline's active skill (alternative to Double-Sneak). | `yggdrasilcore.race.skill` |
| `/ygg race set <player> <raceId>` | Assigns any bloodline (including Legendary ones) to an online player. | `yggdrasilcore.admin.race.set` |
| `/ygg race reset <player> [openSelect]` | Clears a player's race and opens the selector (`true`, default) or assigns a random standard race (`false`). | `yggdrasilcore.admin.race.reset` |
| `/ygg race give-draught <player> [amount]` | Gives Draught of Yggdrasil Rebirth item(s). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-upgrade-rune <player> <raceId> [amount]` | Gives race-specific Bloodline Upgrade Rune(s) (`Tier I → III`). | `yggdrasilcore.admin.race.give` |
| `/ygg race give-master-rune <player> <raceId> [amount]` | Gives race-specific Norse Master Rune(s) (`Tier III → Master`). | `yggdrasilcore.admin.race.give` |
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

## Notes

- **Activating skills:** Double-Sneak (`Shift ×2` within 400ms by default) is the main combat trigger so Java and Bedrock players don't need extra commands. `/ygg skill` does the exact same thing.
- **Norns suppression:** Sealing a player or all standard races keeps their assigned bloodline stored in the database and restores everything as soon as you toggle it back off.
