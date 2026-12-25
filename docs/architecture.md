# Architecture

YggdrasilCore is written in Kotlin for **Paper 1.26+**. Gameplay features live in separate modules and talk through core services instead of importing one another directly.

## Startup & Dependency Loading

`YggdrasilPluginLoader` implements Paper's `PluginLoader` and reads the Gradle-generated `runtime-libraries.txt` file on boot. Before `YggdrasilCorePlugin` is created, it resolves `kotlin-stdlib`, `kotlinx-coroutines-core`, `HikariCP`, `sqlite-jdbc`, and `mariadb-java-client` from `MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR`.

## Package Layout

- **`core/config`**: YAML file handling (`ConfigManager`), MiniMessage formatting (`MessageService`), shared PDC/attribute keys (`PluginKeys`), and item builders using `DataComponentTypes` (`DataItemBuilder`).
- **`core/database`**: `HikariCP` pool management (`DatabaseManager`), schema migrations (`SchemaMigrator`: `v1` base tables, `v2` `race_suppressed`, `v3` `ygg_race_tiers`), JDBC queries (`PlayerProfileRepository`), and dirty-tracked caching (`PlayerProfileCache`). All database reads and writes run on a virtual-thread `CoroutineDispatcher`.
- **`core/hooks`**: Safe wrappers for optional plugins (`Floodgate` with Cumulus forms, `Vault` economy & chat metadata, `LuckPerms` reflection fallback via `ChatMetaHook`, `PlaceholderAPI`, and `AuthMe` plus command-based auth fallback). Everything degrades cleanly when a plugin isn't installed.
- **`core/model`**: Native visuals via `VanillaItemModelProvider` (`DataComponentTypes.ITEM_MODEL` with optional `custom_model_data`) and `DisplayEntityRigProvider` (`ItemDisplay` / `BlockDisplay` rigs).
- **`core/ui`**: Click-locked chest menus (`MenuView`, `MenuManager`) for inventory GUIs, paired with native Paper `Dialog` and Bedrock Cumulus forms (`RaceSelectionUi`).
- **`core/module`**: Module lifecycle (`FeatureModule`, `ModuleRegistry`), cross-module stat stacking (`BonusModifierService`), item grants (`ItemGrantRegistry`), profile summaries (`ProfileSectionRegistry`), and boss entity tagging (`BossEntityTag`).
- **`core/command`**: Brigadier root command (`/yggdrasil`, aliases `/ygg`, `/yg`) registered on `LifecycleEvents.COMMANDS`.

## Local Build & Server Deploy

`build.gradle.kts` hooks a `deployJar` task onto `build`. When `deployPluginsDir` is set in your user Gradle config (`~/.gradle/gradle.properties`) or passed via `-PdeployPluginsDir=/path/to/plugins`, it copies the compiled JAR into that server's `plugins/` folder. If the running server has the JAR locked on Windows, it falls back to `plugins/update/` so Paper swaps it on the next restart.

## Modules

1. `races` — Bloodlines & Origins
2. `talismans` — Norse Talismans
3. `artifacts` — Mythic Artifacts
4. `armors` — Norse Armors
5. `vaults` — Jarl's Vaults
6. `bosses` — World Bosses
7. `mobs` — Levelled Mobs & Norse Elites
