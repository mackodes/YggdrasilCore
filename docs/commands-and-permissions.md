# Commands & Permissions

Root command: `/yggdrasil` (aliases: `/ygg`, `/yg`).

## Core Commands

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg reload` | Reloads all YAML configuration files and active feature modules. | `yggdrasilcore.admin.reload` |
| `/ygg status` | Displays plugin version, active database dialect, module states, and detected hooks. | `yggdrasilcore.admin.status` |

## Bloodlines & Origins (`races`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg race select` | Opens the Bloodline Selector GUI if you have not chosen one yet. | `yggdrasilcore.race.select` |
| `/ygg race info [player]` | Displays your bloodline (or another player's bloodline with admin perm). | `yggdrasilcore.race.info` / `yggdrasilcore.admin.race.info` |
| `/ygg skill` | Triggers your bloodline's active skill (alternative to Sneak + Swap-Hand). | `yggdrasilcore.race.skill` |
| `/ygg race set <player> <raceId>` | Assigns any bloodline (including Legendary races) to an online player. | `yggdrasilcore.admin.race.set` |
| `/ygg race reset <player>` | Clears a player's bloodline and removes active racial attribute modifiers. | `yggdrasilcore.admin.race.reset` |
| `/ygg race give-draught <player> [amount]` | Grants Draught of Yggdrasil Rebirth item(s). | `yggdrasilcore.admin.race.give` |
