# Configuration

All config files live in `plugins/YggdrasilCore/` and reload cleanly with `/ygg reload`.

## `config.yml`

### `modules`
Turn individual gameplay modules on or off without restarting:

```yaml
modules:
  races: true
  runic: true
  artifacts: true
  vaults: true
  bosses: true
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
- **`settings.rebirth`**: Cooldown (`cooldown-seconds`), `allow-change-from-legendary`, and the **Draught of Yggdrasil Rebirth** item (`material`, `display-name`, `lore`, `item-model`, `custom-model-data`, `glint`).
- **`settings.active-skill`**: `double-sneak-trigger` (default `true`), `double-sneak-window-ms` (default `400`), and optional `sneak-swap-trigger` (default `false`), all alongside `/ygg skill`.
- **`races.<id>`**: Defines each standard (`selectable: true`) or legendary (`selectable: false`, `legendary: true`) bloodline:
  - **Icons & display:** `icon`, `icon-model`, `icon-glyph`, `menu-slot`, `bedrock-icon` (pack path or HTTP/HTTPS URL), and optional `passive-aura-color`.
  - **Stats & combat:** `attributes`, `combat` multipliers (including `all-damage-reduction`, `dodge-chance`, `melee-lifesteal`, `immune-fire`, `undying-cooldown-seconds`, `undying-heal-amount`, `undying-invuln-ticks`), and `utility` bonuses.
  - **Active skill:** `skill.type` (`VALKYRIE_ASCENT`, `BERSERKER_FURY`, `HYMN_OF_RENEWAL`, `TEMPEST_SURGE`, `WORLD_TREE_EMBRACE`, `SEER_REFLEX`, `ALLFATHER_SIGHT_WARD`, `WRATH_OF_MIDGARD`, `TRICKSTER_DECOY`, `GRASP_OF_HELHEIM`, `BIFROST_VIGILANCE`, or `NONE`), cooldown, duration, `aura-color`, `instant-heal`, and `bonus-damage`.
