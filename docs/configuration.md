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

## `messages.yml`
Uses [MiniMessage](https://docs.advntr.dev/minimessage/format.html) syntax with named placeholders (for example `<modules>`, `<time>`, `<version>`, `<database>`).

## `races.yml`
Configures player Bloodlines & Origins (`races` module):
- **`settings.first-join`**: Controls whether players who haven't chosen a bloodline automatically receive the selection GUI after joining (`open-delay-ticks`, `allow-close-without-choosing`).
- **`settings.rebirth`**: Configures cooldown (`cooldown-seconds`), whether legendary races can use rebirth (`allow-change-from-legendary`), and the **Draught of Yggdrasil Rebirth** item (`material`, `display-name`, `lore`, `item-model`, `custom-model-data`).
- **`settings.active-skill.sneak-swap-trigger`**: Enables triggering active race skills by pressing Sneak + Swap-Hand (in addition to `/ygg skill`).
- **`races.<id>`**: Defines each standard (`selectable: true`) or legendary (`selectable: false`, `legendary: true`) bloodline, its GUI `icon`/`menu-slot`, `attributes`, `combat` multipliers, `utility` bonuses, and active `skill` (`SONG_OF_RENEWAL`, `FORESIGHT_PULSE`, `ALLFATHER_SIGHT_WARD`, `TRICKSTER_DECOY`, `BIFROST_VIGILANCE`, or `NONE`).
