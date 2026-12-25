# Optional Plugin Integrations

YggdrasilCore runs standalone on Paper 1.26+. When any of these plugins are installed, it hooks into them automatically.

## Floodgate (GeyserMC)
- **Plugin name:** `floodgate`
- **What it does:** Detects Bedrock players (`BedrockHook`), opens native Cumulus `SimpleForm` and `ModalForm` menus (supporting both Bedrock texture paths and HTTP/HTTPS URL icons), and adds particle awareness cues alongside Java glowing effects.
- **Without it:** Everyone gets the standard Java experience (Paper Dialogs and glowing/effect cues) with no errors.

## Vault
- **Plugin name:** `Vault`
- **What it does:** Pays currency bonuses from bloodline fortune/prosperity perks and relics through `EconomyHook`, and reads player rank prefixes/suffixes for the overhead race indicator via `VaultChatMetaHook` when a Vault-compatible chat plugin is loaded.
- **Without it:** Economy payouts fall back to gold ingots and gold nuggets, and chat metadata falls back to LuckPerms directly (or plain player names).

## LuckPerms
- **Plugin name:** `LuckPerms`
- **What it does:** Provides player rank prefixes and suffixes for the overhead race indicator through `LuckPermsReflectionChatMetaHook` as an automatic fallback when Vault Chat isn't available, supporting legacy `&`/`§`, hex, and MiniMessage formatting.
- **Without it:** Overhead indicators simply display the player's plain name on Line 2.

## PlaceholderAPI
- **Plugin name:** `PlaceholderAPI`
- **Identifier:** `%yggdrasil_<key>%`
- **Placeholders:**

| Placeholder | Output |
| :--- | :--- |
| `%yggdrasil_race%` / `%yggdrasil_race_id%` | Raw race ID (`none` if unchosen) |
| `%yggdrasil_race_name%` | MiniMessage display name (`Unchosen` if unchosen) |
| `%yggdrasil_race_subtitle%` | Race subtitle |
| `%yggdrasil_race_legendary%` | `true` or `false` |
| `%yggdrasil_race_suppressed%` | `true` when sealed by the Norns, else `false` |
| `%yggdrasil_race_tier%` | Numeric bloodline tier (`1`–`4`) |
| `%yggdrasil_race_tier_name%` | Display tier (`Tier I`, `Tier II`, `Tier III`, or `Master`) |
| `%yggdrasil_race_tier_short%` | Short tier label (`I`, `II`, `III`, or `Master`) |
| `%yggdrasil_talisman%` / `%yggdrasil_talisman_id%` | Active talisman ID (`none` if inactive) |
| `%yggdrasil_talisman_name%` | Active talisman display name (`None` if inactive) |
| `%yggdrasil_talisman_subtitle%` | Active talisman subtitle |
| `%yggdrasil_pity_<vaultId>%` | Current vault milestone counter (`X/Y`) |

- **Without it:** Expansion registration is simply skipped.

## AuthMe & Auth Plugins
- **Plugin names:** `AuthMe` (via `AuthMeApi` and `LoginEvent` / `RegisterEvent` / `RestoreSessionEvent`), plus command fallback for `nLogin`, `LoginSecurity`, and `OpeNLogin`.
- **What it does:** Holds back the first-join Bloodline Selection prompt until the player finishes `/register`, `/login`, or session restore (`AuthHook`).
- **Without it:** Players are treated as authenticated on join.
