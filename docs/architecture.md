# YggdrasilCore Architecture

## Overview
YggdrasilCore targets **Paper 26.3** on **Java 25** and **Kotlin 2.5.0**. Gameplay features are separated into isolated modules that communicate exclusively through core services rather than direct cross-module imports.

## Runtime Dependency Loading
`YggdrasilPluginLoader` implements Paper's `PluginLoader` and reads the Gradle-generated `runtime-libraries.txt` resource during plugin startup. Runtime libraries (`kotlin-stdlib`, `kotlinx-coroutines-core`, `HikariCP`, `sqlite-jdbc`, `mariadb-java-client`) are resolved via `MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR` before `YggdrasilCorePlugin` is instantiated.

## Layer Structure
- **`core/config`**: YAML lifecycle (`ConfigManager`), MiniMessage formatting (`MessageService`), centralized PDC/attribute keys (`PluginKeys`), and Paper `DataComponentTypes` item construction (`DataItemBuilder`).
- **`core/database`**: `HikariCP` connection pooling (`DatabaseManager`), schema migrations (`SchemaMigrator`), JDBC persistence (`PlayerProfileRepository`), and dirty-tracked memory caching (`PlayerProfileCache`). All database I/O executes on a Java 25 virtual-thread `CoroutineDispatcher`.
- **`core/hooks`**: Optional runtime integrations (`Floodgate`, `Vault`, `PlaceholderAPI`) behind safe fallback interfaces.
- **`core/model`**: Native Paper visual helpers (`VanillaItemModelProvider` using `DataComponentTypes.ITEM_MODEL` + optional `custom_model_data`, and `DisplayEntityRigProvider` using `ItemDisplay` / `BlockDisplay` rigs).
- **`core/ui`**: Click-safe, tickable Chest GUI framework (`MenuView`, `MenuManager`) designed for identical Java and Bedrock interaction.
- **`core/module`**: Module lifecycle (`FeatureModule`, `ModuleRegistry`), cross-module stat aggregation (`BonusModifierService`), cross-module item resolution (`ItemGrantRegistry`), and boss tagging (`BossEntityTag`).
- **`core/command`**: Brigadier root command (`/yggdrasil`, aliases `/ygg`, `/yg`) registered through `LifecycleEvents.COMMANDS`.

## Feature Module Roadmap
1. `races` — Bloodlines & Origins
2. `runic` — Runic Blacksmithing
3. `artifacts` — Mythic Artifacts
4. `vaults` — Jarl's Vaults
5. `bosses` — Custom World Bosses
