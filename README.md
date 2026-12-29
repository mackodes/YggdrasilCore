# YggdrasilCore

YggdrasilCore is a Vanilla+ gameplay plugin for Paper (1.26+) inspired by Norse mythology. It adds progression systems from the Nine Realms to survival Minecraft and works on both Java and Bedrock.

## Features

### Bloodlines & Origins 
Players choose a Norse bloodline that shapes how they fight, explore, and progress:

- **Standard Bloodlines:** 6 selectable origins (`Valkyrie-Sworn`, `Einjar-Born`, `Skald-Weaver`, `Fjord-Voyager`, `Yggdrasil-Verdant`, and `Vanaheim-Seer`) that progress from **Tier I** to **Master**, unlocking stronger passives, active skills, and longer durations as they ascend.
- **Legendary Bloodlines:** 5 rare origins (`Allfather's Chosen`, `Thunder-Sworn`, `Trickster's Shadow`, `Helheim Sovereign`, and `Bifrost Warden`) starting at Master power with mythic passives, active skills, auras, and unique survival mechanics.
- **Overhead Race Indicator:** Proximity single-line display above each player's existing LuckPerms/vanilla nametag showing their bloodline and tier (visible in third-person view and hidden when sneaking).
- **Cross-Platform Menus:** Native UIs on both Java and Bedrock for picking a bloodline, rolling a random one, checking your live progress with `/yggprofile`, browsing full tier details with `/ygginfo`, and checking recipes, catalysts, armor smithing, and progression with `/ygg guide`.
- **Simple Skill Activation:** Trigger active abilities mid-combat with Double-Sneak or `/ygg skill`.
- **Rebirth, Ascension & Admin Controls:** Ascend through **Tier II**, **Tier III**, and **Master** using Bloodline Runes or craftable Norse rune shards (`Asgardian Ember`, `Niflheim Frost`, and `Valhalla Aether`), switch races using the **Draught of Yggdrasil Rebirth**, assign or reset player races, or temporarily seal standard bloodline powers during events.

### Portable Talismans 
12 Norse talisman items (`Yggdrasil's Root`, `Sleipnir`, `Kvasir's Mead`, `Muspel's Ember`, `Ægir's Tide`, `Hliðskjálf`, `Naglfar's Fang`, `Brokkr's Chisel`, `Freyr's Sickle`, `Gullinbursti`, `Iðunn's Apple`, and `Sindri's Grasp`) with everyday utility, travel, farming, mining, and combat effects active while carried in your off-hand or hotbar (one active at a time).

### Mythic Artifacts
9 Norse mythic weapons and shields (`Mjölnir`, `Gungnir`, `Tyrfing`, `Gram`, `Hofund`, `Skofnung`, `Ivaldi's Repeater`, `Lævateinn`, and `Svalinn`) with zero-loss returning throws, boss-slaying strikes, timed shield parries, and resource-pack ready models.

### Norse Armors
Two upgradeable 4-piece armor sets forged at the Smithing Table while keeping your existing enchantments:
- **Runic Battlegear (Silver Viking Plate):** Upgraded from Netherite armor using a non-duplicatable **Runic Smithing Template** and Iron Block. Grants 2-piece projectile/explosion reduction and 4-piece skill cooldown reduction with Absorption on cast.
- **Odin's Golden Armor (Master Tier):** Upgraded from Runic Battlegear using a non-duplicatable **Asgardian Smithing Template** and Gold Block. Requires Master bloodline tier to wear, adding stronger magic/projectile/explosion reductions, skill cooldown reduction, cast Resistance + Absorption, an emergency low-HP poise pulse, custom worn layers, and a 3D winged crown-helm.

### Craftable Norse Weapons
5 mid-game weapons (`Ulfberht Blade`, `Skeggöx`, `Seax of Nidavellir`, `Jötunn-Bane Longbow`, and `Atgeir`) forged at the Smithing Table with a **Runic Smithing Template** while preserving existing enchantments. Each offers a grounded passive without replacing Mythic Artifacts.

### Jarl's Vaults
3 progression-based reward vaults (`Karl's Ironbound Vault`, `Jarl's Runic Vault`, and `Odin's Mythic Vault`) with animated Java & Bedrock reward rolls, drop previews, guaranteed milestone protection, and craftable keys earned through exploration and boss fights. Each vault can be enabled or disabled individually and opened at bound vault blocks or directly from your hand.

### Event World Bosses
4 colossal, multi-phase Norse World Bosses (`Hrungnir`, `Fáfnir`, `Thrym`, and `Hræsvelgr`) built for group raids. Each boss scales its health and damage with nearby players, telegraphs both melee and long-range abilities, shifts into Phase II at half health, and awards champion and participant spoils based on combat contribution.

### Levelled Mobs & Norse Elites
All naturally spawning hostile mobs scale within a live level range controlled by admins, with server-wide announcements when the realm's difficulty rises. Eight biome- and dimension-specific Norse Elites (`Draugr Marauder`, `Frost Jotunn Raider`, `Fjord Reaver`, `Seiðr Hexweaver`, `Einherjar Revenant`, `Helheim Stalker`, `Muspel Pyromancer`, and `Fallen Valkyrie`) unlock as the level range grows, wear custom `64×32` equipment layers (and a custom Seiðr Wyrd Staff + aura on the Hexweaver) with zero extra entity overhead, and drop key shards, rune shards, smithing templates, and vault keys.

## Compatibility

- Runs standalone on **Paper 1.26+** (or compatible forks).
- Works with **Geyser / Floodgate** for Bedrock players.
- Optional support for **LuckPerms**, **Vault**, **PlaceholderAPI**, and login plugins like **AuthMe**.

## Documentation

For commands, YAML configuration, Bedrock setup, integrations, and project details, see the guides in `docs/`:

- [Commands & Permissions](docs/commands-and-permissions.md)
- [Configuration](docs/configuration.md)
- [Bedrock & Resource Packs](docs/bedrock-and-resourcepack.md)
- [Plugin Integrations](docs/integrations.md)
- [Architecture & Building](docs/architecture.md)

## License

Licensed under the [MIT](LICENSE) License.
