# Regenerating sources.json

`src/main/resources/com/skillingdryness/sources.json` and `tools/UNTRACKED.md` are generated. Don't edit them by
hand: change the inputs or `gen_all.py`, then regenerate.

## Inputs

| File | What it is |
|---|---|
| `tools/researched_sources.json` | Hand-researched sources: chat-message (`pattern`), menu, xp and superior `npc` triggers. Edit this file directly. Every trigger needs a `label`. (`gen_researched.py` is the script that first produced it; it is out of date, so don't rerun it.) |
| `clog_sections.json` | Collection log sections and items from the wiki "Collection log" page (`clog_items.py`). |
| `drops_cache.json` | Wiki drop database rows (`dropsline` bucket) per item (`fetch_drops.py`). |
| `locations_cache.json` | Wiki NPC spawn coordinates (`{{LocLine}}`) per drop table (`fetch_locations.py`). |

The three caches live outside the plugin, in `../research/gen/` (`G` below). Only `fetch_*.py` and the first step
use the network (oldschool.runescape.wiki).

## Steps

```sh
cd tools
G=../../research/gen
# 1. Collection log sections (save the page's wikitext first: .../w/Collection_log?action=raw)
python3 clog_items.py clog.txt $G/clog_sections.json
# 2. Drop rows for new items (only fetches items missing from the cache; delete the cache to refresh all)
python3 fetch_drops.py $G/clog_sections.json $G/drops_cache.json
# 3. Generate. If NPC map data is missing it says so and writes $G/locations_cache.json.pages.txt
python3 gen_all.py researched_sources.json $G/clog_sections.json $G/drops_cache.json $G/locations_cache.json \
    ../src/main/resources/com/skillingdryness/sources.json UNTRACKED.md
# 4. Only if step 3 warned: fetch the map data, then repeat step 3 (twice at most)
python3 fetch_locations.py $G/locations_cache.json.pages.txt $G/locations_cache.json
# 5. Check (the same checks as SourcesJsonTest)
python3 validate.py
```

## What gen_all.py does

- **Sections:** the Bosses, Clues, Minigames and Other tabs, except `All Pets` and the sections in
  `EXCLUDED_SECTIONS` (raids, Barrows, Doom of Mokhaiotl, Fortis Colosseum, Maggot King, Scroll Cases). Source
  `name` = section name, `category` from the tab or `SECTION_CATEGORY`.
- **Triggers from wiki rows:** combat rows become `npc` triggers. Chests, caskets and rewards become `loot` triggers
  (`LOOT_EVENTS`, `CASKETS`). Chest bosses without an NPC loot event become kill-count `pattern` triggers
  (`PATTERN_SOURCES`: Gauntlet, Corrupted Gauntlet, Fight Caves, Inferno, Grotesque Guardians). Lair chests without
  a Loot Tracker event (`CHEST_TO_NPC`: Obor, Bryophyta) are rolled on the boss's npc trigger, once per kill; an item
  on both the kill table and the chest table gets 1 − (1 − p_kill)(1 − p_chest).
  Several rows of one table add up (quantity variants of the same roll), except identical combat rows (same rate and
  quantity: one per NPC version), which count once. Guaranteed drops (chance ≥ 0.999) are not rolled.
- **NPC names** are merged case-insensitively (the plugin matches them that way), so `Moss giant` and
  `Moss Giant (Iorwerth Dungeon)` are one NPC.
- **Items that only drop in one place** (`ITEM_ONLY_IN`: Dark totem pieces → Catacombs of Kourend, Ecumenical key →
  Wilderness God Wars Dungeon) are region-gated even where the wiki lists them on a default table.
- **Clues:** the wiki gives casket rarities per draw. They are converted to per casket as 1 − (1 − p)^n, averaged
  over the tier's draw counts (beginner 1–3, easy 2–4, medium 3–5, hard/elite 4–6, master 5–7). The Bloodhound is
  already per casket. Each tier is its own `Clue Scroll (<tier>)` trigger. Mimic bonus loot is not included.
- **Location variants:** rows like `Jelly#Wilderness Slayer Cave` or `Skeleton (Tarn's Lair)` are location tables
  (`LOCATION_VARIANTS`, all page qualifiers except `NON_LOCATION_QUALIFIERS`).
  - If the item also drops from the NPC's default table, the default rate is used everywhere, and a location table
    with a different rate also gets its own region trigger. The plugin lets a matching region trigger replace the
    ungated trigger's roll for that item, so a region trigger always holds the full rate for that place.
  - Otherwise the drop gets its own `npc` trigger, labelled `NPC (place)`, with `regions`. The regions come from
    the wiki spawn points of that table (LocLine `dropversion`), padded by 6 tiles, plus RuneLite's own region
    constants where it has them (`RUNELITE_REGIONS`).
  - Regions that contain default-table spawns of the same NPC are removed.
  - If no regions are left, or the place is instanced or quest-only, the rows are dropped and listed in
    UNTRACKED.md.
- **Ownership:** each (trigger, item) pair goes into exactly one source: the section listing the item that has most
  of that trigger's items. So Dragon axe from the reward cart goes to Wintertodt, and from Dagannoth Rex to
  Dagannoth Kings. An item can be listed in several sources.
- **Researched items:** items the researched triggers roll aren't generated again. Boss/clue items only skip rows
  from the same activity, e.g. Uncut onyx skips Zalcano but keeps Zulrah.
- **Labels:** npc = NPC name (or `NPC (place)` when region-gated), loot = event name, pattern = from
  `PATTERN_SOURCES`, researched triggers = their own `label`.
