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
