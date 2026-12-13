# Commands & Permissions

Root command: `/yggdrasil` (aliases: `/ygg`, `/yg`).

## Core

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg reload` | Reloads all YAML configs and active modules. | `yggdrasilcore.admin.reload` |
| `/ygg status` | Shows plugin version, active database dialect, module states, and detected hooks. | `yggdrasilcore.admin.status` |

## Bloodlines & Origins (`races`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/ygg race select` | Opens the bloodline selector if you don't have a race yet. | `yggdrasilcore.race.select` |
| `/ygg profile` | Opens your read-only Bloodline Profile (passives, trade-offs, active skill info, and module summaries). | `yggdrasilcore.race.info` |
| `/ygg race info [player]` | Opens the profile view (or prints details to console) for yourself or another player. | `yggdrasilcore.race.info` / `yggdrasilcore.admin.race.info` |
| `/ygg skill` | Activates your bloodline's active skill (alternative to Double-Sneak). | `yggdrasilcore.race.skill` |
| `/ygg race set <player> <raceId>` | Assigns any bloodline (including Legendary ones) to an online player. | `yggdrasilcore.admin.race.set` |
| `/ygg race reset <player> [openSelect]` | Clears a player's race and opens the selector (`true`, default) or assigns a random standard race (`false`). | `yggdrasilcore.admin.race.reset` |
| `/ygg race give-draught <player> [amount]` | Gives Draught of Yggdrasil Rebirth item(s). | `yggdrasilcore.admin.race.give` |
| `/ygg race suppress [player]` | Toggles Norns suppression on all standard bloodlines globally (no arg) or on a single player without deleting their race. | `yggdrasilcore.admin.race.suppress` |

## Notes

- **Activating skills:** Double-Sneak (`Shift ×2` within 400ms by default) is the main combat trigger so Java and Bedrock players don't need extra commands. `/ygg skill` does the exact same thing.
- **Norns suppression:** Sealing a player or all standard races keeps their assigned bloodline stored in the database and restores everything as soon as you toggle it back off.
