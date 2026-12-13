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
| `/ygg race select` | Opens the Bloodline Selector UI if you have not chosen one yet. | `yggdrasilcore.race.select` |
| `/ygg profile` | Opens the read-only native Bloodline Profile menu (buffs, perks, trade-offs, active skill info, and future module sections). | `yggdrasilcore.race.info` |
| `/ygg race info [player]` | Opens the native Bloodline Profile menu (or prints to console) for yourself or another player. | `yggdrasilcore.race.info` / `yggdrasilcore.admin.race.info` |
| `/ygg skill` | Triggers your bloodline's active skill (alternative to Double-Sneak). | `yggdrasilcore.race.skill` |
| `/ygg race set <player> <raceId>` | Assigns any bloodline (including Legendary races) to an online player. | `yggdrasilcore.admin.race.set` |
| `/ygg race reset <player> [openSelect]` | Clears a player's bloodline and opens the selector (`true`, default) or assigns a random standard bloodline (`false`). | `yggdrasilcore.admin.race.reset` |
| `/ygg race give-draught <player> [amount]` | Grants Draught of Yggdrasil Rebirth item(s). | `yggdrasilcore.admin.race.give` |
| `/ygg race suppress [player]` | Toggles Norns suppression on all standard bloodlines globally (no arg) or on a specific player without removing their bloodline. | `yggdrasilcore.admin.race.suppress` |
