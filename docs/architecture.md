# YggdrasilCore Architecture

## Overview
YggdrasilCore targets **Paper 26.3** on **Java 25** and **Kotlin 2.5.0**. Gameplay features are separated into isolated modules that communicate exclusively through core services rather than direct cross-module imports.

## Runtime Dependency Loading
`YggdrasilPluginLoader` implements Paper's `PluginLoader` and reads the Gradle-generated `runtime-libraries.txt` resource during plugin startup. Runtime libraries (`kotlin-stdlib`, `kotlinx-coroutines-core`, `HikariCP`, `sqlite-jdbc`, `mariadb-java-client`) are resolved via `MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR` before `YggdrasilCorePlugin` is instantiated.

## Layer Structure
- **`core/config`**: YAML lifecycle (`ConfigManager`), MiniMessage formatting (`MessageService`), centralized PDC/attribute keys (`PluginKeys`), and Paper `DataComponentTypes` item construction (`DataItemBuilder`).
- **`core/database`**: `HikariCP` connection pooling (`DatabaseManager`), schema migrations (`SchemaMigrator` `v1` base tables and `v2` `race_suppressed`), JDBC persistence (`PlayerProfileRepository`), and dirty-tracked memory caching (`PlayerProfileCache`). All database I/O executes on a Java 25 virtual-thread `CoroutineDispatcher`.
- **`core/hooks`**: Optional runtime integrations (`Floodgate` including Cumulus Forms, `Vault`, `PlaceholderAPI`, `AuthMe` + generic auth command fallback) behind safe fallback interfaces.
- **`core/model`**: Native Paper visual helpers (`VanillaItemModelProvider` using `DataComponentTypes.ITEM_MODEL` + optional `custom_model_data`, and `DisplayEntityRigProvider` using `ItemDisplay` / `BlockDisplay` rigs).
- **`core/ui`**: Click-safe, tickable Chest GUI framework (`MenuView`, `MenuManager`), alongside native Paper 26.3 `Dialog` and Bedrock Floodgate Cumulus Forms (`RaceSelectionUi`) for cross-platform modal UIs.
- **`core/module`**: Module lifecycle (`FeatureModule`, `ModuleRegistry`), cross-module stat aggregation (`BonusModifierService`), cross-module item resolution (`ItemGrantRegistry`), extensible `/ygg profile` summaries (`ProfileSectionRegistry`), and boss tagging (`BossEntityTag`).
- **`core/command`**: Brigadier root command (`/yggdrasil`, aliases `/ygg`, `/yg`) registered through `LifecycleEvents.COMMANDS`.

## Build & Local Deployment
`build.gradle.kts` provides a `deployJar` task wired into `build` that copies the compiled plugin JAR to the directory configured by `deployPluginsDir` in `gradle.properties`. If the destination JAR is locked by a running Paper server on Windows, `deployJar` automatically stages it into `plugins/update/` for swap on next restart.

## Feature Module Roadmap
1. `races` — Bloodlines & Origins **(Implemented)**
2. `runic` — Runic Blacksmithing
3. `artifacts` — Mythic Artifacts
4. `vaults` — Jarl's Vaults
5. `bosses` — Custom World Bosses
