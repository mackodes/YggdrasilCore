# Optional Plugin Integrations

YggdrasilCore runs standalone on Paper 26.3 and automatically integrates with the following optional plugins when present on the server:

## Floodgate (GeyserMC)
- **Plugin name:** `floodgate`
- **Usage:** Detects Bedrock players (`BedrockHook`), renders native Cumulus `SimpleForm` and `ModalForm` UIs (with Bedrock texture path and HTTP/HTTPS URL icon support), and enables Bedrock-friendly visual feedback (such as particle awareness markers alongside Java glowing effects).
- **Fallback:** When absent, all players use standard Java behavior without errors.

## Vault
- **Plugin name:** `Vault`
- **Usage:** Deposits currency payouts for fortune/prosperity perks and relics (`EconomyHook`).
- **Fallback:** When absent (or no Economy provider is registered), payouts seamlessly convert into gold ingots and gold nuggets.

## PlaceholderAPI
- **Plugin name:** `PlaceholderAPI`
- **Identifier:** `%yggdrasil_<key>%`
- **Usage:** Exposes player bloodline, pity counters, cooldowns, and active boss placeholders to scoreboards, TAB, and holograms via `PlaceholderRegistry`.
- **Available Placeholders:**
  - `%yggdrasil_race%` / `%yggdrasil_race_id%` — Raw race ID (`none` if unchosen)
  - `%yggdrasil_race_name%` — MiniMessage display name (`Unchosen` if unchosen)
  - `%yggdrasil_race_subtitle%` — Race subtitle
  - `%yggdrasil_race_legendary%` — `true` or `false`
  - `%yggdrasil_race_suppressed%` — `true` if sealed by the Norns, else `false`
- **Fallback:** Skipped cleanly when PlaceholderAPI is not installed.

## AuthMe / Authentication Plugins
- **Plugin names:** `AuthMe` (native API + `LoginEvent` / `RegisterEvent` / `RestoreSessionEvent`), with command-based fallback for `nLogin`, `LoginSecurity`, and `OpeNLogin`.
- **Usage:** Delays the first-join Bloodline Selection UI until the player finishes `/register`, `/login`, or session restore (`AuthHook`), preventing the selection dialog/form from appearing before authentication.
- **Fallback:** When no auth plugin is installed, players are treated as authenticated immediately upon join.
