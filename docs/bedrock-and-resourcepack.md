# Java & Bedrock Parity and Resource Pack Guide

YggdrasilCore relies exclusively on native Minecraft 26.3 / Paper APIs so both Java and Bedrock (via Geyser + Floodgate) players share the same experience without client mods or third-party model plugins.

## Custom Item Visuals
- Items use Paper's native `minecraft:item_model` data component (`DataComponentTypes.ITEM_MODEL`) via `VanillaItemModelProvider`, pointing to keys under `yggdrasilcore:<id>` (e.g., `yggdrasilcore:mjolnir`).
- Optional numeric `custom_model_data` values can be emitted alongside `item_model` for legacy pack compatibility.
- For Bedrock clients, map each `yggdrasilcore:*` `item_model` predicate in Geyser's v2 `custom_mappings/` JSON and distribute the matching Bedrock resource pack.

## Boss Visuals
- World bosses render using native multi-part `ItemDisplay` and `BlockDisplay` rigs (`DisplayEntityRigProvider`), including trail-sampled segmented spines for serpentine bosses.
- All rig entities are marked non-persistent and tagged with PDC `yggdrasilcore:boss_rig_owner`, allowing automatic orphan cleanup on despawn or restart.

## User Interface Parity
- **Bloodline Selection & Profile (`RaceSelectionUi`):** Uses native **Paper 26.3 Dialogs** (2-column `DialogType.multiAction` grid + `DialogType.confirmation` detail view with side-by-side item icon/title headers, plus read-only `DialogType.notice` profile) on Java clients and native **Floodgate Cumulus Forms** (`SimpleForm` with left-side Bedrock path or URL item icons + `ModalForm` detail view) on Bedrock clients, with a dedicated **Random Bloodline** option and automatic random standard bloodline assignment on first-join dismissal.
- **Chest Menus (`MenuView`):** Inventory-based menus (such as the optional `chest` fallback and upcoming Runic Forge / Jarl's Vaults) enforce full click/drag cancellation to prevent Bedrock cursor desynchronization.
- **Controls:** Active bloodline skills trigger via **Double-Sneak (`Shift ×2`)** or `/ygg skill` so Java and Bedrock players share the same quick combat activation.
