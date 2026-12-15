# Java & Bedrock Parity and Resource Packs

YggdrasilCore sticks to native Paper (1.26+) APIs and Floodgate so Java and Bedrock players see the same content without client mods or third-party model plugins.

## Custom Items

- Items use Paper's native `minecraft:item_model` component (`DataComponentTypes.ITEM_MODEL`) via `VanillaItemModelProvider`, pointing to keys like `yggdrasilcore:artifact_mjolnir`, `yggdrasilcore:rune_valkyrie_sworn`, or `yggdrasilcore:talisman_sleipnir`.
- Numeric `custom_model_data` floats (`1001` for Draught, `1101–1106` for Tier II Runes, `1121–1126` for Tier III Runes, `1151–1156` for Master Runes, `1181–1183` for Rune Shards, `1201–1207` for Talismans, `1301–1309` for Mythic Artifacts, `1401–1403` for Vault Keys, and `1411–1413` for Key Materials) are also written alongside `item_model` when enabled.
- Items also carry PDC tags under `minecraft:custom_data.PublicBukkitValues` (`yggdrasilcore:rebirth_draught`, `yggdrasilcore:race_upgrade_rune`, `yggdrasilcore:race_tier3_rune`, `yggdrasilcore:race_master_rune`, `yggdrasilcore:race_rune_shard`, `yggdrasilcore:talisman_id`, `yggdrasilcore:artifact_id`, `yggdrasilcore:vault_key_tier`, `yggdrasilcore:vault_material`) for datapack recipes and loot tables.
- For Bedrock clients, map each `yggdrasilcore:*` `item_model` entry in Geyser's v2 `custom_mappings/` JSON and ship the matching Bedrock texture/model pack.


## Boss Rigs

- Custom world bosses use multi-part `ItemDisplay` and `BlockDisplay` rigs (`DisplayEntityRigProvider`), including trail-sampled spines for serpentine bosses.
- Rig entities are non-persistent and tagged with PDC `yggdrasilcore:boss_rig_owner` so leftovers clean up automatically on despawn or restart.

## UI Parity

- **Bloodline Selector & Profile (`RaceSelectionUi`):**
  - **Java:** Native Paper Dialogs — a 2-column `multiAction` grid, a `confirmation` detail screen with inline item icon + title headers, and a read-only `notice` screen for `/ygg profile`.
  - **Bedrock:** Native Floodgate Cumulus Forms — `SimpleForm` with Bedrock texture-path or HTTP/HTTPS URL icons, paired with a `ModalForm` detail view.
  - Both UIs include a **Random Bloodline** button, and first-join dismissal falls back to a random standard bloodline when configured.
- **Chest Menus (`MenuView`):** The optional `chest` selector fallback and upcoming inventory GUIs cancel all clicks and drags to avoid Bedrock cursor desync.
- **Skill Controls:** Active skills run on **Double-Sneak (`Shift ×2`)** or `/ygg skill`, which works cleanly on keyboard, controller, and touch.
