# Configuration Reference

All YAML files are stored in `plugins/YggdrasilCore/` and support live reload via `/ygg reload`.

## `config.yml`

### `modules`
Enables or disables individual gameplay pillars. Toggling a module and running `/ygg reload` enables or disables it cleanly at runtime.
```yaml
modules:
  races: true
  runic: true
  artifacts: true
  vaults: true
  bosses: true
```

### `database`
- `type`: `sqlite` (default, zero-setup) or `mariadb` (also accepts `mysql`).
- `sqlite.file`: File path relative to `plugins/YggdrasilCore/`.
- `mariadb.*`: Connection credentials, pool size (`1–32`), and TLS toggle.
- `autosave-interval-seconds`: Dirty player profile flush interval (minimum `30` seconds).

### `ui`
- `menu-tick-interval-ticks`: Tick interval for animated Chest GUIs (such as Jarl's Vaults roulette).

### `visuals`
- `namespace`: Default resource pack namespace applied when an `item-model` omits a namespace prefix (default `yggdrasilcore`).
- `enable-custom-model-data-fallback`: Also writes `minecraft:custom_model_data` floats when configured alongside `item-model`.

### `races`
- `standard-suppressed`: Global Norns suppression toggle (`false` by default). When `true`, all standard bloodlines' passives, attributes, bonuses, and active skills are suppressed without deleting players' bloodlines.

## `messages.yml`
Uses [MiniMessage](https://docs.advntr.dev/minimessage/format.html) syntax with a Nordic prefix (`ᛉ Yggdrasil »`) and named placeholders (for example `<modules>`, `<time>`, `<version>`, `<database>`, `<race>`, `<player>`), including bloodline acquisition titles and Norns suppression decrees.

## `races.yml`
Configures player Bloodlines & Origins (`races` module):
- **`settings.first-join`**: Controls automatic bloodline UI opening on join when the player has no bloodline (`open-delay-ticks`, `assign-random-on-dismiss`). Players who already belong to a standard or legendary bloodline do not see the join prompt.
- **`settings.ui`**: Selects `mode` (`native` for Java Paper Dialogs + Bedrock Floodgate Forms, or `chest` for inventory GUIs), Java selector `columns` (`1–3`, default `2`), `random-glyph`, and `random-bedrock-icon`.
- **`settings.rebirth`**: Configures cooldown (`cooldown-seconds`), whether legendary races can use rebirth (`allow-change-from-legendary`), and the **Draught of Yggdrasil Rebirth** item (`material`, `display-name`, `lore`, `item-model`, `custom-model-data`).
- **`settings.active-skill`**: Configures `double-sneak-trigger` (default `true`), `double-sneak-window-ms` (default `400`), and optional `sneak-swap-trigger` (default `false`) in addition to `/ygg skill`.
- **`races.<id>`**: Defines each standard (`selectable: true`) or legendary (`selectable: false`, `legendary: true`) bloodline, its Java `icon` / `icon-model` / `icon-glyph` / `menu-slot`, Bedrock `bedrock-icon` (pack path or HTTP/HTTPS URL), optional `passive-aura-color`, `attributes`, `combat` multipliers (including `all-damage-reduction`, `dodge-chance`, `melee-lifesteal`, `immune-fire`, `undying-cooldown-seconds`, `undying-heal-amount`, `undying-invuln-ticks`), `utility` bonuses, and active `skill` (`VALKYRIE_ASCENT`, `BERSERKER_FURY`, `HYMN_OF_RENEWAL`, `TEMPEST_SURGE`, `WORLD_TREE_EMBRACE`, `SEER_REFLEX`, `ALLFATHER_SIGHT_WARD`, `WRATH_OF_MIDGARD`, `TRICKSTER_DECOY`, `GRASP_OF_HELHEIM`, `BIFROST_VIGILANCE`, or `NONE`, with optional `aura-color`, `instant-heal`, and `bonus-damage`).
