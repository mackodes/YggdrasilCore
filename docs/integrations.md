# Optional Plugin Integrations

YggdrasilCore runs standalone on Paper 26.3 and automatically integrates with the following optional plugins when present on the server:

## Floodgate (GeyserMC)
- **Plugin name:** `floodgate`
- **Usage:** Detects Bedrock players (`BedrockHook`) to enable Bedrock-friendly visual feedback (such as particle awareness markers alongside Java glowing effects).
- **Fallback:** When absent, all players use standard behavior without errors.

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
- **Fallback:** Skipped cleanly when PlaceholderAPI is not installed.
