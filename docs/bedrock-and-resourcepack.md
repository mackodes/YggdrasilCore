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
- Menus are built on standard Chest GUIs (`MenuView`) with full click/drag cancellation to prevent Bedrock cursor desynchronization.
- Gameplay triggers avoid Java-only key assumptions by always offering intuitive command or action fallbacks.
