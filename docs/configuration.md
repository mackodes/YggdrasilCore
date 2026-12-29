# Configuration

All config files live in `plugins/YggdrasilCore/` and reload cleanly with `/ygg reload`.

## `config.yml`

### `modules`
Turn individual gameplay modules on or off without restarting:

```yaml
modules:
  races: true
  talismans: true
  runic: true
  artifacts: true
  armors: true
  vaults: true
  bosses: true
  mobs: true
```

### `database`
- `type`: `sqlite` (default, zero setup) or `mariadb` (`mysql` also works).
- `sqlite.file`: Path relative to `plugins/YggdrasilCore/`.
- `mariadb.*`: Host, port, database name, credentials, pool size (`1–32`), and TLS toggle.
- `autosave-interval-seconds`: How often dirty player profiles flush to disk (minimum `30`).

### `ui`
- `menu-tick-interval-ticks`: Tick rate for animated chest GUIs (such as Jarl's Vaults).

### `visuals`
- `namespace`: Default resource pack namespace when an `item-model` omits one (default `yggdrasilcore`).
- `enable-custom-model-data-fallback`: Emits `minecraft:custom_model_data` floats alongside `item-model` when configured.

### `races`
- `standard-suppressed`: Global Norns suppression toggle (`false` by default). Setting this to `true` disables all standard bloodlines' passives, attributes, bonuses, and active skills without erasing anyone's bloodline.

## `messages.yml`

Uses [MiniMessage](https://docs.advntr.dev/minimessage/format.html) formatting with the `ᛉ Yggdrasil »` prefix and named placeholders (`<modules>`, `<time>`, `<version>`, `<database>`, `<race>`, `<player>`), including bloodline acquisition titles and Norns suppression announcements.

## `races.yml`

Configures the Bloodlines & Origins (`races`) module:

- **`settings.first-join`**: Delay (`open-delay-ticks`) and dismiss behavior (`assign-random-on-dismiss`) for players who join without a bloodline. Players who already have a standard or legendary race aren't prompted.
- **`settings.ui`**: `mode` (`native` for Paper Dialogs + Bedrock Forms, or `chest` for inventory menus), Java grid `columns` (`1–3`, default `2`), `random-glyph`, and `random-bedrock-icon`.
- **`settings.rebirth`**: Cooldown (`cooldown-seconds`, 12 hours by default with OP bypass), `allow-change-from-legendary`, sensory pulse triggered when drinking the Draught (`nausea-ticks`, `vision-effect`: `DARKNESS` or `BLINDNESS`, `vision-ticks`), `reset-tier-on-rebirth`, and the **Draught of Yggdrasil Rebirth** item (`material`, `display-name`, `lore`, `item-model`, `custom-model-data`, `glint`).
- **`settings.upgrade-rune` & `settings.tier3-rune`**: Item templates for **Tier II** (`Tier I → Tier II`) and **Tier III** (`Tier II → Tier III`) Bloodline Runes.
- **`settings.master-rune`**: Base item template for Norse Master Runes (`Tier III → Master`).
- **`settings.rune-shards`**: Defines the 3 Norse crafting shards (`tier2`, `tier3`, `master`) used to forge bloodline runes.
- **`settings.active-skill`**: `double-sneak-trigger` (default `true`), `double-sneak-window-ms` (default `400`), and optional `sneak-swap-trigger` (default `false`), all alongside `/ygg skill`.
- **`settings.overhead-indicator`**: Controls the single-line passenger `TextDisplay` showing `Race [Tier]` above each player's existing LuckPerms/vanilla nametag (`enabled`, `view-range-blocks`, `y-offset`, `scale`, `text-opacity`, `hide-when-sneaking`, `show-to-self`, and `format`).
- **`races.<id>`**: Defines each standard (`selectable: true`) or legendary (`selectable: false`, `legendary: true`) bloodline:
  - **Icons & display:** `icon`, `icon-model`, `icon-glyph`, `menu-slot`, `bedrock-icon` (pack path or HTTP/HTTPS URL), `upgrade-rune-model`, `upgrade-rune-custom-model-data`, `tier3-rune-model`, `tier3-rune-custom-model-data`, `catalyst`, `master-rune-name`, `master-rune-model`, `master-rune-custom-model-data`, `trade-off`, and optional `passive-aura-color`.
  - **Stats & combat:** `attributes`, `combat` multipliers (including `all-damage-reduction`, `dodge-chance`, `projectile-dodge-chance`, `melee-lifesteal`, `immune-fire`, `low-health-resist-*`, `kill-heal-*`, `ally-aura-damage-reduction`, `wet-damage-multiplier`, `flora-projectile-reduction`, `undying-cooldown-seconds`, `undying-heal-amount`, `undying-invuln-ticks`), and `utility` bonuses (including `potion-duration-bonus` for extending beneficial finite-duration potions, `xp-orb-bonus`, `water-breathing-in-water`, `glide-no-hunger-drain`, `golden-fortune-chance`).
  - **Active skill:** `skill.type` (`VALKYRIE_ASCENT`, `BERSERKER_FURY`, `HYMN_OF_RENEWAL`, `TEMPEST_SURGE`, `WORLD_TREE_EMBRACE`, `SEER_REFLEX`, `ALLFATHER_SIGHT_WARD`, `WRATH_OF_MIDGARD`, `TRICKSTER_DECOY`, `GRASP_OF_HELHEIM`, `BIFROST_VIGILANCE`, or `NONE`), cooldown, duration, `aura-color`, `instant-heal`, `bonus-damage`, `cleanse-debuffs`, `cure-fire-and-poison`, and per-skill scaling parameters (`jump-launch-velocity`, `jump-boost-amplifier`, `warcry-radius`, `warcry-weakness-ticks`, `pulse-count`, `pulse-interval-ticks`, `pulse-heal-amount`, `recoil-damage`, `recoil-cooldown-ms`, `foresight-dodge-window-ticks`, damage multipliers, radii, durations, summon/chain counts, etc.). Ally/enemy targeting respects scoreboard teams and a 10s recent-PvP window while sparing villagers and tamed pets.
  - **Tiers (`tiers.2`, `tiers.3`, `tiers.4`):** Cumulative overrides for **Tier II**, **Tier III**, and **Master** (`name`, `lore`, `attributes`, `combat`, `utility`, and `skill` scaling via `duration-bonus-ticks`, `cooldown-multiplier`, `extra-heal`, `cleanse-debuffs`, `cure-fire-and-poison`). Legendary bloodlines always operate at **Master** power.

## `talismans.yml`

Configures portable Norse Talismans (`talismans` module):
- **`settings.activation-mode`**: `OFFHAND_OR_HOTBAR` (off-hand first, then hotbar `0–8`, max 1 active at a time) or `OFFHAND_ONLY`.
- **`settings.show-effect-feedback`**: Shows vanilla Water Breathing HUD icon for Ægir's Tide plus subtle particle/ActionBar proc cues for Yggdrasil's Root, Kvasir's Mead, Naglfar's Fang, and Freyr's Sickle (`true` by default).
- **`talismans.<id>`**: Defines each talisman's base `material`, `item-model`, `custom-model-data`, `glint`, `lore`, and `effects` (`out-of-combat-regen-amount`, `crop-growth-bonus`, `fall-damage-multiplier`, `double-jump-velocity`, `double-jump-cooldown-ms`, `xp-bonus`, `enchant-lapis-save-chance`, `fire-damage-multiplier`, `auto-smelt-ores`, `water-breathing`, `boat-speed-multiplier`, `fishing-bonus-chance`, `sneak-reveal-radius`, `sneak-night-vision`, `first-strike-*`, `block-interaction-range-bonus`, `block-break-speed-multiplier`, `step-height-bonus`, `mount-speed-multiplier`, `auto-replant-crops`, `bonemeal-save-chance`, `hunger-drain-save-chance`, `food-bonus-saturation`, `tool-durability-save-chance`, `direct-block-pickup`).

## `artifacts.yml`

Configures the 9 Mythic Artifacts (`artifacts` module):
- **`artifacts.<id>`**: Defines `type` (`MJOLNIR`, `GUNGNIR`, `TYRFING`, `GRAM`, `HOFUND`, `SKOFNUNG`, `IVALDIS_REPEATER`, `LAEVATEINN`, `SVALINN`), `material`, `item-model`, `custom-model-data` (`1301–1309`), `unbreakable`, `glint`, `cooldown-seconds`, `lore`, and per-artifact `stats` (including `summon-attack-damage`, `summon-max-health`, `side-bolt-damage-multiplier`, and 100-block ranges on Mjölnir, Gungnir, and Lævateinn). AoE actives and summons respect ally/villager/pet targeting rules.

## `armors.yml`

Configures **Runic Battlegear** and **Odin's Golden Armor** (`armors` module):
- **`settings`**: `smithing-enabled` and `preserve-enchantments-on-upgrade`.
- **`sets`**: Configures `runic` and `odin` set rules (`requires-master-tier`, 2-piece projectile/explosion/magic damage reductions, 4-piece race skill cooldown reduction, cast Absorption/Resistance buffs, and emergency poise threshold/cooldown).
- **`armors.<id>`**: Defines each piece (`runic_helmet`, `runic_chestplate`, `runic_leggings`, `runic_boots`, `odin_helmet`, `odin_chestplate`, `odin_leggings`, `odin_boots`) with `set`, `slot`, `material`, `item-model`, `equipment-asset`, `custom-model-data` (`1601–1608`), `unbreakable`, `glint`, `requires-master-tier`, `smithing-template-rune`, `smithing-from`, `smithing-addition-material`, `attributes`, and `lore`.

## `weapons.yml`

Configures the 6 craftable mid-game Norse weapons & shield (`weapons` module):
- **`settings`**: `smithing-enabled` and `preserve-enchantments-on-upgrade`.
- **`weapons.<id>`**: Defines each item (`ulfberht_blade`, `skeggox`, `seax_nidavellir`, `jotunn_longbow`, `atgeir`, `runic_shield`) forged at a Smithing Table with the non-duplicatable `runic_smithing_template`, vanilla base item, and addition block (`custom-model-data` `1701–1706`). Supports `attributes` (`attack-damage`, `attack-speed`, `entity-interaction-range`) and per-weapon `stats` (no tick loops or DB tables).

## `vaults.yml`

Configures Jarl's Vaults (`vaults` module):
- **`settings`**: Global `physical-vaults` toggles (`enabled`, `holograms-enabled`, `ambient-particles`), `portable-key-open`, `roll-animation-ticks`, `smart-rune-pity-multiplier` (weights bloodline rune drops toward the opener's active race), `crafting-enabled`, and `acquisition` drop chances for structure chests and vanilla bosses (`high-risk-chest-runic-template-chance: 0.15`, `miniboss-runic-template-chance: 0.35`, `high-risk-chest-asgardian-template-chance: 0.02`, `endgame-boss-asgardian-template-chance: 0.04`, `endgame-boss-mythic-key-chance: 0.015`, `endgame-boss-master-shard-chance: 0.05` for Ender Dragon & Wither; legacy `high-risk-chest-odin-rune-chance` and `endgame-boss-odin-rune-chance` default to `0.0`, and no Warden Odin Rune drop).
- **`materials`**: Defines the 3 key-crafting materials (`runic_key_shard`, `jarl_key_rune`, legacy `odin_key_rune`) plus the 2 non-duplicatable armor smithing templates (`runic_smithing_template`, `asgardian_smithing_template`). Key crafting recipes: **Karl's Key** (`4× Runic Key Shards + Iron Ingot`), **Jarl's Key** (`2× Karl's Keys + 3× Iron Blocks + Jarl Key Rune`), and **Odin's Key** (`3× Jarl's Keys + 3× Gold Blocks + Nether Star`).
- **`vaults.<id>`**: Defines each vault (`karls_wooden` pity `12`, `jarls_runic` pity `16` with Tier III bloodline runes, and `odins_mythic` pity `24` focused on Master Runes & Mythic Artifacts) with per-vault `enabled`, `physical-vault-enabled`, and `portable-key-open` overrides, `recommended-stage`, `key` item spec, milestone threshold & guaranteed rarity, `broadcast-mythic`, and weighted `rewards` entries.

## `bosses.yml`

Configures the 4 Event World Bosses (`bosses` module):
- **`settings`**: `max-active-bosses`, `rig-sync-interval-ticks`, `despawn-timeout-seconds` (default `0` = no time cap; bosses persist via vanilla entity NBT + PDC with a zero-DB world purge epoch for `/ygg boss killall`), `bossbar-range`, `aggro-range`, `min-contribution-percent`, `announce-spawn`, `announce-defeat`, `announce-phase-two`, `hide-display-rig-from-bedrock`, `ambient-aura-particles`, and `scaling` (`enabled`, `dynamic-live-rescaling`, `rescale-interval-ticks`, `scan-radius`, `health-per-extra-player`, `max-health-multiplier`, `min-incoming-damage-scale`, `damage-per-extra-player`, `max-damage-multiplier`, `dynamic-contribution-scaling`, `min-flat-contribution-damage`).
- **`bosses.<id>`**: Defines each boss (`hrungnir`, `fafnir`, `thrym`, `hraesvelgr`) with `carrier`, `invisible-carrier`, `scale`, `max-health`, `attack-damage`, `armor`, `armor-toughness`, `bossbar-color`, `phase-two-color`, `phase-two-threshold`, `phase-three-color`, `phase-three-threshold`, `phase-three-cooldown-ticks`, `phase-three-ultimate`, combat tuning (`ability-damage-multiplier`, `debuff-duration-multiplier`, `debuff-max-amplifier`, `freeze-ticks-multiplier`, `ward-heal-percent`, `ward-resistance-ticks`, `ward-resistance-amplifier`), `ambient-particle`, Phase I & Phase II ability lists, texture-ready `ItemDisplay` rig parts (`item-model` and `custom-model-data`), and `top-rewards` / `participant-rewards`.

## `mobs.yml`

Configures hostile mob levelling, Norse difficulty presets, and the 8 Norse Minibosses (`mobs` module):
- **`settings`**: `scaling-enabled`, `active-difficulty` (selects a preset from `difficulties`), `level-chance`, `scale-spawner-mobs`, `show-hostile-level-tag`, `health-per-level`, `damage-per-level`, `max-skill-damage`, `armor-per-10-levels`, `xp-bonus-per-level`, `announce-range-change`, `norse-mobs-enabled`, `norse-spawn-chance` (fallback when a preset omits one), `max-active-norse-mobs`, `max-norse-per-chunk`, `skill-tick-interval-ticks`, `show-health-in-name`, `global-skill-lock-ms`, `enrage-health-threshold`, `enrage-damage-multiplier`, `enrage-cooldown-multiplier`, `enrage-speed-bonus`, `enrage-resistance-ticks`, `enrage-resistance-amplifier`, `warcry-buff-duration-ticks`, `warcry-grant-resistance`, `seidr-ward-heal-percent`, `soul-siphon-heal-percent`, `soul-siphon-max-heal-percent`, `passive-on-hit-cooldown-ms`, `skill-debuff-max-amplifier`, `progression` (`spawn-safe-radius-blocks`, `spawn-safe-max-hostile-level`, `tier-aware-spawning`, `tier-scan-radius-blocks`, `tier1-max-unlock-level`, `tier1-max-mob-level`, `tier2-max-unlock-level`, `tier2-max-mob-level`, `apply-in-nether-and-end`), `anti-cheese` (`enabled`, `follow-range-blocks`, `ranged-ward-*` silent damage reduction with no player cue, `counter-cooldown-seconds`, `pillar-*`, `out-of-combat-regen-*`), and `eligible-hostiles`.
- **`difficulties.<id>`**: Defines the 5 realm difficulty presets (`midgard`, `jotunheim`, `helheim`, `fimbulwinter`, `ragnarok`) with `order`, `display-name`, `subtitle`, `min-level`, `max-level`, `drop-chance-multiplier`, and optional `norse-spawn-chance` override.
- **`norse-mobs.<id>`**: Defines each miniboss's `enabled` toggle, `carrier`, `scale`, base stats (`base-health`, `base-damage`, `base-armor`, `base-armor-toughness`, `knockback-resistance`, `movement-speed`), `min-unlock-level`, `dimensions`, `biomes`, optional `min-y`/`max-y`, full gear (`weapon`, `helmet`, `chestplate`, `leggings`, `boots`), primary and secondary skills (`skill`, `skill-cooldown-seconds`, `secondary-skill`, `secondary-cooldown-seconds`, `skill-damage-multiplier`), passive resistances/immunities/thorns (`projectile-resistance`, `magic-resistance`, `thorns-damage`, `enraged-thorns-damage`, `fire-immune`, `fall-immune`, `poison-wither-immune`, `lightning-immune`), `enrage-roar-radius`, and `drops`.
