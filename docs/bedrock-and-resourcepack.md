# Java & Bedrock Parity and Resource Packs

YggdrasilCore sticks to native Paper (1.26+) APIs and Floodgate so Java and Bedrock players see the same content without client mods or third-party model plugins.

## Custom Items

- Items use Paper's native `minecraft:item_model` component (`DataComponentTypes.ITEM_MODEL`) via `VanillaItemModelProvider`, pointing to keys like `yggdrasilcore:artifact_mjolnir`, `yggdrasilcore:rune_valkyrie_sworn`, or `yggdrasilcore:talisman_sleipnir`.
- Numeric `custom_model_data` floats (`1001` for Draught, `1101–1106` for Tier II Runes, `1121–1126` for Tier III Runes, `1151–1156` for Master Runes, `1181–1183` for Rune Shards, `1201–1207` for Talismans, `1301–1309` for Mythic Artifacts, `1401–1403` for Vault Keys, `1411–1413` for Key Materials, `1501–1519` for World Boss rig parts, and `1601–1608` for Norse Armors) are also written alongside `item_model` when enabled.
- Items also carry PDC tags under `minecraft:custom_data.PublicBukkitValues` (`yggdrasilcore:rebirth_draught`, `yggdrasilcore:race_upgrade_rune`, `yggdrasilcore:race_tier3_rune`, `yggdrasilcore:race_master_rune`, `yggdrasilcore:race_rune_shard`, `yggdrasilcore:talisman_id`, `yggdrasilcore:artifact_id`, `yggdrasilcore:armor_id`, `yggdrasilcore:vault_key_tier`, `yggdrasilcore:vault_material`) for datapack recipes and loot tables.
- For Bedrock clients, map each `yggdrasilcore:*` `item_model` entry in Geyser's v2 `custom_mappings/` JSON and ship the matching Bedrock texture/model pack.

## Norse Armors

- **Worn Layers:** **Runic Battlegear** (`runic`) and **Odin's Golden Armor** (`odin`) use Paper's native `minecraft:equippable` component to point at custom humanoid armor assets inside the Java resource pack.
- **3D Winged Crown-Helm:** `odin_helmet` (`armor_odin_helmet`) leaves `equipment-asset` empty so Java renders the custom 3D feathered crown-helm directly as a head item model.
- **Bedrock Parity:** Matching 2D sprites, worn armor textures, and custom head geometry are shipped in the companion Bedrock `.mcpack` and mapped through Geyser custom mappings.

## Boss Rigs

- Event World Bosses use multi-part `ItemDisplay` rigs (`DisplayEntityRigProvider`) set to `FIXED` display transform, with atomic `Transformation` pose blending for smooth animations, `bodyYaw` tracking for torso/wings/weapons, head yaw tracking for crowns, shoulder-hinged wing flaps, and trail-sampled spines for serpentine bosses.
- Rig entities are non-persistent and tagged with PDC `yggdrasilcore:boss_rig_owner` so leftovers clean up automatically on despawn or restart.
- Companion Bedrock animated packs sync boss animations cleanly alongside Java rigs. When a boss doesn't yet have custom Blockbench `ItemDisplay` models and a matching Bedrock `.mcpack` loaded, `bosses.yml` keeps carriers visible (`invisible-carrier: false`) and hides raw display rigs from Bedrock clients (`hide-display-rig-from-bedrock: true`) so both Java and Bedrock players can clearly see and fight every boss. Once both packs are installed, flip `hide-display-rig-from-bedrock: false` (and optionally `invisible-carrier: true`).

## UI Parity

- **Bloodline Selector & Profile (`RaceSelectionUi`):**
  - **Java:** Native Paper Dialogs — a 2-column `multiAction` grid, a `confirmation` detail screen with inline item icon + title headers, and a read-only `notice` screen for `/yggprofile` showing exact active-tier durations and stats.
  - **Bedrock:** Native Floodgate Cumulus Forms — `SimpleForm` with Bedrock texture-path or HTTP/HTTPS URL icons, paired with a `ModalForm` detail view.
  - Both UIs include a **Random Bloodline** button, and first-join dismissal falls back to a random standard bloodline when configured.
- **Jarl's Vaults:** Java uses a 3-row chest roulette and paginated 6-row drop preview. Bedrock automatically receives a centered 5-slot hopper roulette (preventing Pocket UI row wrapping) and a native Floodgate `SimpleForm` drop preview.
- **Chest Menus (`MenuView`):** All inventory menus cancel clicks and drags to avoid Bedrock cursor desync.
- **Skill Controls:** Active skills run on **Double-Sneak (`Shift ×2`)** or `/ygg skill`, which works cleanly on keyboard, controller, and touch.
