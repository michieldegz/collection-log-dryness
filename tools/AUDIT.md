# Drop-chance audit (2026-12-05)

Audit of every calculation in `sources.json` against the plugin's counting rules (`DrynessTracker.java`) and the
OSRS Wiki (`dropsline` bucket, item and activity pages, fetched 2026-12-05). Fixes are made in `gen_all.py` and
`researched_sources.json`, then regenerated; `validate.py`: 0 problems.

Before: 104 sources, 1,071 triggers. After: 104 sources, 1,113 triggers. Most new triggers are region triggers: Dark totem and
Ecumenical key gating, and location tables that have their own rate.

## Fixes

### Double counting
| # | Item / trigger | Before → after | Reason and source |
|---|---|---|---|
| D1 | Giant key (Obor), Mossy key (Bryophyta) | kill-count `pattern` 1/16 **plus** `npc` 1/16, separate triggers → one `npc` trigger, 1/8.26 | The kill-count pattern and the npc trigger fired for the same kill. The wiki has a kill roll (Obor 1/16) and a separate chest roll (Chest (Obor's lair) 1/16). With no Loot Tracker event for the chest, both rolls are now one per-kill trigger: 1 − (15/16)² (new `CHEST_TO_NPC` in gen_all.py; coordinator/wiki). |
| D2 | Hill giant club, Bryophyta's essence | `pattern` "Your Obor/Bryophyta kill count is" (unverified) 1/118 → `npc` Obor/Bryophyta 1/118 | Same event. Chest roll assumed once per kill; the note says so. |
| D3 | Moss giant (Long bone, Curved bone, Dragon spear, Shield left half, Mossy key, Giant champion scroll); Thrower troll (Long/Curved bone) | ungated `Moss giant` + gated `Moss Giant (Iorwerth Dungeon)` both rolled in the Iorwerth Dungeon → one trigger (Mossy key keeps a gated 1/120 in the Iorwerth Dungeon, 1/150 elsewhere) | The generator keyed NPCs case-sensitively ("Moss giant" ≠ "Moss Giant"), but the plugin matches names case-insensitively. NPC names are now merged case-insensitively. |
| D4 | Dragon spear / Shield left half: Iorwerth Warrior, Skeleton (Tarn's Lair), Dagannoth (Waterbirth Island), Barbarian (Barbarian Camp) | e.g. Iorwerth Warrior 1/69,905 → 1/139,810 (Tarn's Lair skeleton ×3 → ×1) | The wiki repeats the same row once per NPC version (levels). The generator summed them as if they were separate rolls. Identical combat rows now count once. Reward tables keep their sums, e.g. Tempoross has two real 1/400 soaked-page rows. |

### Wrong scope
| # | Item / trigger | Before → after | Reason and source |
|---|---|---|---|
| S1 | Ecumenical key, 1/60 on **every** Imp, Bloodveld, Werewolf, Ogre, Ork, Pyrefiend, Icefiend, Aviansie, Spiritual mage/ranger/warrior, Knight of Saradomin, Feral Vampyre, Flaming pyrelord and Gorak | ungated → gated to the Wilderness God Wars Dungeon (region 12190) | Wiki: dropped only by monsters in the Wilderness GWD. This is the same bug as the Jelly → Revenant cave teleport one. Region from every wiki LocLine spawn labelled "Wilderness God Wars Dungeon" (`ITEM_ONLY_IN`). |
| S2 | Dark totem base/middle/top on Dust devil, Fire giant ("Level 104,Level 109"), Magic axe, Mutated Bloodveld, Brutal black/blue/red dragon, Deviant spectre, King Sand Crab, Twisted Banshee, Warped Jelly | ungated (e.g. every dust devil in the Smoke Dungeon 1/370) → gated to the Catacombs of Kourend (6556, 6557, 6812, 6813); Skotizo is exempt | Wiki: totem pieces only drop in the Catacombs. The wiki puts them on default or level variants, not on a location variant. |
| S3 | Goblin champion scroll on `Guard` | every Guard (Falador, Varrock, …) 1/5000 → `Guard (Cave goblin)` gated to Dorgesh-Kaan spawns | Wiki row "Guard (Cave goblin)": the qualifier is a place and NPC type, not a page disambiguator. Removed 'Cave goblin' from `NON_LOCATION_QUALIFIERS`, fetched its map data. |
| S4 | Quetzin 1/1000; Guild hunter headwear/top/legs/boots and Huntsman's kit 1/50 | per rumour completed (any tier) → per Hunters' loot sack opened, by tier: Quetzin only expert/master, outfit adept/expert/master | Wiki rows are per sack and tier. RuneLite LootTrackerPlugin records each sack (HG_LOOTSACK_T0..T3) under the item name, with amount = sacks opened. Removed the rumour trigger from researched_sources.json. |

### Wrong unit
| # | Item / trigger | Before → after | Reason and source |
|---|---|---|---|
| U1 | Vale Totems: Fletching knife 1/333.33, Bow string spool 1/200, Greenman mask 1/500 (+ Ent branch 1/6.14 now tracked) | one roll per "You rummage through the offerings" message → `loot` "Vale offerings", one roll per offering | Hasty-rummage opens several offerings with one message. RuneLite `countChangedItems(ENT_TOTEMS_LOOT)` gives amount = offerings opened. Event name from the item name: unverified. |

### Wrong rates
| # | Item / trigger | Before → after | Reason and source |
|---|---|---|---|
| R1 | Superior unique tables (38 superiors): Imbued heart, Eternal gem, Dust/Mist battlestaff | 1/(8X) with X = 200 − (req+55)²/125 → X = 200 − **floor**((req+55)²/125). E.g. Greater abyssal demon heart 1/345.6 → 1/352, Dreadborn Araxyte 1/217 → 1/224, staffs 1/62.0 → 1/64 | Every wiki superior row (Imbued heart, 39 rows) is 8·X with X an integer. Rates are taken from those rows. |

### Missing rolls
| # | Item / trigger | Before → after | Reason and source |
|---|---|---|---|
| M1 | Lost bag 1/60, Tarnished locket 1/40 (plus Dragon spear, Shield left half 1/45) | not rolled → `loot` "Intricate pouch" | RuneLite records GOTR_INTRICATE_POUCH under its item name. Wiki Intricate pouch pre-roll. |
| M2 | Rite of vile transference, Chasm teleport scroll 1/15 | untracked → `loot` "Dossier" | RuneLite YAMA_DOSSIER event (item name; unverified). |
| M3 | Location tables with their own rate (38 wiki rows): e.g. Mithril boots 1/32 from Jelly (Wilderness Slayer Cave), Draconic visage 1/5000 Black dragon (Wilderness Slayer Cave), Smouldering stone 1/16,384 Hellhound (Wilderness Slayer Cave), Rune boots 1/112, Dragon spear in the Shayzien Crypts | default rate everywhere → gated trigger with the location rate | The plugin now lets a region trigger replace the ungated roll for the same item (coordinator's code change), so a region trigger holds the full rate there. Rates within 1% of the default are not split. |

### Notes corrected (no rate change)
- Nex, The Nightmare, Royal Titans, The Hueycoatl: shared-loot notes rewritten from the wiki. Nex uniques are
  per kill for the team and given to one player weighted by contribution. Little Nightmare is 1/800 solo but
  1/4,000 for 5+ players. Huey uniques and pet are personal and scaled by contribution. Royal Titans: rates are
  solo, Loot makes 2 rolls, and Sacrifice doubles the pet (not modelled).
- Revenants: rates are unskulled and off-task. Skulled is about 1.8× and on-task 5×.
- Seed pack: Hespori seed 5/44 per high-tier roll, and the number of high rolls depends on the pack tier (1 assumed).
- Bloodwood logs (Beaver): the wiki rate 1/969,283 is per chop swing, not per log, so rolls are undercounted. Kept,
  with a note.
- Hallowed Sepulchre: the lockpick uses the floor-5 rate (1/40) for every floor (1/200 on floor 1 down to 1/40 on
  floor 5). The squirrel is one roll per run at the highest floor completed.

## Checked and correct (spot checks, 60+ items vs live wiki)
- **Boss pets** (31): GWD ×4, Vorki, Snakeling, Hellpuppy, Mole, KQ, KBD, Chaos Ele/Fanatic, Dark core, Nexling,
  Little Nightmare/Phosani, Bran, Huberte, Scurry, Muphin, the DT2 pets, Ikkle hydra, Sraracha, Noon, Abyssal orphan
  (via Unsired 5/128), the wildy pets ×6, Smoke devil, Kraken, Rex.
- **Slayer**: Abyssal whip (incl. Greater abyssal ×3 rolls → 1/171), Kraken tentacle, Dark bow, Draconic visage
  ×15, Dragon chainbody ×8, Dragon warhammer, Zenyte shard.
- **Long bone and Curved bone**: all ~100 NPC rows; Crazy/Deranged archaeologist 2/128 and 2/131.
- **Champion scrolls**: Giant ×11, Goblin, Skeleton, Zombie, Imp.
- **Clues**: per draw to per casket for Ranger boots, Holy sandals, Bucket helm (g), Gilded scimitar and 3rd age
  platebody (hard, elite and master). Bloodhound is already per casket.
- **Skilling pets**: Heron (all methods), Rock golem, Beaver, Rocky, Baby chinchompa, Tangleroot (all 70 crops),
  Rift guardian (4 altar groups), Giant squirrel courses.
- **Minigames**:
  - Wintertodt per reward: Phoenix 1/5000, Tome 1/1000, Pyromancer 1/150, Burnt page 4/180.
  - Tempoross per permit.
  - GotR per search.
  - Zalcano: tool seed 39/8000, shard 1/750, onyx 1/8000, Smolcano 1/2250.
  - Fishing Trawler 1/12.
  - Vale offerings.
  - Herbi 1/6,500.
  - Uncut onyx: Zulrah 2 rolls → 1/512.25.

## Not fixed (needs code or in-game confirmation)
See the final report: Royal Titans both counted, pattern triggers without regions (Sepulchre lockpick per floor),
kill-count overcount for multi-phase bosses, unverified loot event names (Hunters' loot sack, Vale offerings,
Dossier).

## Full list of changed rolls
Superior rows are omitted (R1 covers all 38).

| Source | Trigger | Item | Before (1 in) | After (1 in) |
|---|---|---|---|---|
| bryophyta | pattern Bryophyta | Bryophyta's essence | 118.0 | — |
| bryophyta | npc Bryophyta | Bryophyta's essence | — | 118.0 |
| cerberus | npc Hellhound (Wilderness Slayer Cave) [1 regions] | Smouldering stone | — | 16384.0 |
| champions_challenge | npc Guard | Goblin champion scroll | 5000.0 | — |
| champions_challenge | npc Guard (Cave goblin) [5 regions] | Goblin champion scroll | — | 5000.0 |
| champions_challenge | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Giant champion scroll | 5000.0 | — |
| guardians_of_the_rift | loot Intricate pouch | Lost bag | — | 60.0 |
| guardians_of_the_rift | loot Intricate pouch | Tarnished locket | — | 40.0 |
| hunter | pattern Hunter rumour | Guild hunter boots | 50 | — |
| hunter | pattern Hunter rumour | Guild hunter headwear | 50 | — |
| hunter | pattern Hunter rumour | Guild hunter legs | 50 | — |
| hunter | pattern Hunter rumour | Guild hunter top | 50 | — |
| hunter | pattern Hunter rumour | Huntsman's kit | 50 | — |
| hunter | pattern Hunter rumour | Quetzin | 1000 | — |
| hunter_guild | loot Hunters' loot sack (adept) | Guild hunter boots | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (adept) | Guild hunter headwear | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (adept) | Guild hunter legs | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (adept) | Guild hunter top | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (adept) | Huntsman's kit | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Guild hunter boots | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Guild hunter headwear | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Guild hunter legs | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Guild hunter top | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Huntsman's kit | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (expert) | Quetzin | — | 1000.0 |
| hunter_guild | loot Hunters' loot sack (master) | Guild hunter boots | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (master) | Guild hunter headwear | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (master) | Guild hunter legs | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (master) | Guild hunter top | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (master) | Huntsman's kit | — | 50.0 |
| hunter_guild | loot Hunters' loot sack (master) | Quetzin | — | 1000.0 |
| kalphite_queen | npc Dust devil (Wilderness Slayer Cave) [2 regions] | Dragon chainbody | — | 32256.0 |
| king_black_dragon | npc Black dragon (Wilderness Slayer Cave) [1 regions] | Draconic visage | — | 5000.0 |
| miscellaneous | npc Abyssal demon (Wilderness Slayer Cave) [1 regions] | Dragon spear | — | 10516.69 |
| miscellaneous | npc Abyssal demon (Wilderness Slayer Cave) [1 regions] | Shield left half | — | 7887.52 |
| miscellaneous | npc Ankou (Wilderness Slayer Cave) [1 regions] | Dragon spear | — | 259413.33 |
| miscellaneous | npc Ankou (Wilderness Slayer Cave) [1 regions] | Shield left half | — | 194560.0 |
| miscellaneous | npc Aviansie | Ecumenical key | 60.0 | — |
| miscellaneous | npc Aviansie (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Black demon (Wilderness Slayer Cave) [2 regions] | Dragon spear | — | 20050.29 |
| miscellaneous | npc Black demon (Wilderness Slayer Cave) [2 regions] | Shield left half | — | 15037.72 |
| miscellaneous | npc Bloodveld | Ecumenical key | 60.0 | — |
| miscellaneous | npc Bloodveld (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Brutal black dragon | Dark totem base | 185.0 | — |
| miscellaneous | npc Brutal black dragon | Dark totem middle | 185.0 | — |
| miscellaneous | npc Brutal black dragon | Dark totem top | 185.0 | — |
| miscellaneous | npc Brutal black dragon (Catacombs of Kourend) [4 regions] | Dark totem base | — | 185.0 |
| miscellaneous | npc Brutal black dragon (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 185.0 |
| miscellaneous | npc Brutal black dragon (Catacombs of Kourend) [4 regions] | Dark totem top | — | 185.0 |
| miscellaneous | npc Brutal blue dragon | Dark totem base | 255.0 | — |
| miscellaneous | npc Brutal blue dragon | Dark totem middle | 255.0 | — |
| miscellaneous | npc Brutal blue dragon | Dark totem top | 255.0 | — |
| miscellaneous | npc Brutal blue dragon (Catacombs of Kourend) [4 regions] | Dark totem base | — | 255.0 |
| miscellaneous | npc Brutal blue dragon (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 255.0 |
| miscellaneous | npc Brutal blue dragon (Catacombs of Kourend) [4 regions] | Dark totem top | — | 255.0 |
| miscellaneous | npc Brutal red dragon | Dark totem base | 215.0 | — |
| miscellaneous | npc Brutal red dragon | Dark totem middle | 215.0 | — |
| miscellaneous | npc Brutal red dragon | Dark totem top | 215.0 | — |
| miscellaneous | npc Brutal red dragon (Catacombs of Kourend) [4 regions] | Dark totem base | — | 215.0 |
| miscellaneous | npc Brutal red dragon (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 215.0 |
| miscellaneous | npc Brutal red dragon (Catacombs of Kourend) [4 regions] | Dark totem top | — | 215.0 |
| miscellaneous | pattern Bryophyta | Mossy key | 16.0 | — |
| miscellaneous | npc Bryophyta | Mossy key | 16.0 | 8.26 |
| miscellaneous | npc Deviant spectre | Dark totem base | 310.0 | — |
| miscellaneous | npc Deviant spectre | Dark totem middle | 310.0 | — |
| miscellaneous | npc Deviant spectre | Dark totem top | 310.0 | — |
| miscellaneous | npc Deviant spectre (Catacombs of Kourend) [4 regions] | Dark totem base | — | 310.0 |
| miscellaneous | npc Deviant spectre (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 310.0 |
| miscellaneous | npc Deviant spectre (Catacombs of Kourend) [4 regions] | Dark totem top | — | 310.0 |
| miscellaneous | npc Dust devil | Dark totem base | 370.0 | — |
| miscellaneous | npc Dust devil | Dark totem middle | 370.0 | — |
| miscellaneous | npc Dust devil | Dark totem top | 370.0 | — |
| miscellaneous | npc Dust devil (Catacombs of Kourend) [4 regions] | Dark totem base | — | 370.0 |
| miscellaneous | npc Dust devil (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 370.0 |
| miscellaneous | npc Dust devil (Catacombs of Kourend) [4 regions] | Dark totem top | — | 370.0 |
| miscellaneous | npc Dust devil (Wilderness Slayer Cave) [2 regions] | Dragon spear | — | 62557.09 |
| miscellaneous | npc Dust devil (Wilderness Slayer Cave) [2 regions] | Shield left half | — | 46917.82 |
| miscellaneous | npc Feral Vampyre | Ecumenical key | 60.0 | — |
| miscellaneous | npc Feral Vampyre (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Fire giant | Dark totem base | 370.0 | — |
| miscellaneous | npc Fire giant | Dark totem middle | 370.0 | — |
| miscellaneous | npc Fire giant | Dark totem top | 370.0 | — |
| miscellaneous | npc Fire giant (Catacombs of Kourend) [4 regions] | Dark totem base | — | 370.0 |
| miscellaneous | npc Fire giant (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 370.0 |
| miscellaneous | npc Fire giant (Catacombs of Kourend) [4 regions] | Dark totem top | — | 370.0 |
| miscellaneous | npc Flaming pyrelord | Ecumenical key | 60.0 | — |
| miscellaneous | npc Flaming pyrelord (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Gorak | Ecumenical key | 60.0 | — |
| miscellaneous | npc Gorak (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Greater Nechryael (Wilderness Slayer Cave) [3 regions] | Dragon spear | — | 203889.78 |
| miscellaneous | npc Greater Nechryael (Wilderness Slayer Cave) [3 regions] | Shield left half | — | 152917.33 |
| miscellaneous | npc Greater demon (Wilderness Slayer Cave) [1 regions] | Dragon spear | — | 44782.93 |
| miscellaneous | npc Greater demon (Wilderness Slayer Cave) [1 regions] | Shield left half | — | 33587.2 |
| miscellaneous | npc Ice giant (Wilderness Slayer Cave) [4 regions] | Dragon spear | — | 84650.67 |
| miscellaneous | npc Ice giant (Wilderness Slayer Cave) [4 regions] | Shield left half | — | 63488.0 |
| miscellaneous | npc Icefiend | Ecumenical key | 60.0 | — |
| miscellaneous | npc Icefiend (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Imp | Ecumenical key | 60.0 | — |
| miscellaneous | npc Imp (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | loot Intricate pouch | Dragon spear | — | 45.0 |
| miscellaneous | loot Intricate pouch | Shield left half | — | 45.0 |
| miscellaneous | npc Iorwerth Warrior | Dragon spear | 69905.07 | 139810.13 |
| miscellaneous | npc Iorwerth Warrior | Shield left half | 52428.8 | 104857.6 |
| miscellaneous | npc Jelly (Wilderness Slayer Cave) [2 regions] | Dragon spear | — | 69905.07 |
| miscellaneous | npc Jelly (Wilderness Slayer Cave) [2 regions] | Shield left half | — | 52428.8 |
| miscellaneous | npc King Sand Crab | Dark totem base | 300.0 | — |
| miscellaneous | npc King Sand Crab | Dark totem middle | 300.0 | — |
| miscellaneous | npc King Sand Crab | Dark totem top | 300.0 | — |
| miscellaneous | npc King Sand Crab (Catacombs of Kourend) [4 regions] | Dark totem base | — | 300.0 |
| miscellaneous | npc King Sand Crab (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 300.0 |
| miscellaneous | npc King Sand Crab (Catacombs of Kourend) [4 regions] | Dark totem top | — | 300.0 |
| miscellaneous | npc Knight of Saradomin | Ecumenical key | 60.0 | — |
| miscellaneous | npc Knight of Saradomin (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Lesser demon (Wilderness Slayer Cave) [2 regions] | Dragon spear | — | 42598.4 |
| miscellaneous | npc Lesser demon (Wilderness Slayer Cave) [2 regions] | Shield left half | — | 31948.8 |
| miscellaneous | npc Magic axe | Dark totem base | 455.0 | — |
| miscellaneous | npc Magic axe | Dark totem middle | 455.0 | — |
| miscellaneous | npc Magic axe | Dark totem top | 455.0 | — |
| miscellaneous | npc Magic axe (Catacombs of Kourend) [4 regions] | Dark totem base | — | 455.0 |
| miscellaneous | npc Magic axe (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 455.0 |
| miscellaneous | npc Magic axe (Catacombs of Kourend) [4 regions] | Dark totem top | — | 455.0 |
| miscellaneous | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Curved bone | 5012.5 | — |
| miscellaneous | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Dragon spear | 174762.67 | — |
| miscellaneous | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Long bone | 400.0 | — |
| miscellaneous | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Mossy key | 120.0 | — |
| miscellaneous | npc Moss Giant (Iorwerth Dungeon) [4 regions] | Shield left half | 131072.0 | — |
| miscellaneous | npc Moss giant (Iorwerth Dungeon) [4 regions] | Mossy key | — | 120.0 |
| miscellaneous | npc Mutated Bloodveld | Dark totem base | 330.0 | — |
| miscellaneous | npc Mutated Bloodveld | Dark totem middle | 330.0 | — |
| miscellaneous | npc Mutated Bloodveld | Dark totem top | 330.0 | — |
| miscellaneous | npc Mutated Bloodveld (Catacombs of Kourend) [4 regions] | Dark totem base | — | 330.0 |
| miscellaneous | npc Mutated Bloodveld (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 330.0 |
| miscellaneous | npc Mutated Bloodveld (Catacombs of Kourend) [4 regions] | Dark totem top | — | 330.0 |
| miscellaneous | pattern Obor | Giant key | 16.0 | — |
| miscellaneous | npc Obor | Giant key | 16.0 | 8.26 |
| miscellaneous | npc Ogre | Ecumenical key | 60.0 | — |
| miscellaneous | npc Ogre (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Ork | Ecumenical key | 60.0 | — |
| miscellaneous | npc Ork (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Pyrefiend | Ecumenical key | 60.0 | — |
| miscellaneous | npc Pyrefiend (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Skeleton (Lucien's camp) [2 regions] | Dragon spear | — | 40563.87 |
| miscellaneous | npc Skeleton (Lucien's camp) [2 regions] | Shield left half | — | 30422.9 |
| miscellaneous | npc Skeleton (Shayzien Crypts) [10 regions] | Dragon spear | — | 40563.87 |
| miscellaneous | npc Skeleton (Shayzien Crypts) [10 regions] | Shield left half | — | 30422.9 |
| miscellaneous | npc Spiritual mage | Ecumenical key | 60.0 | — |
| miscellaneous | npc Spiritual mage (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Spiritual mage (Zaros) [2 regions] | Dragon spear | — | 699050.67 |
| miscellaneous | npc Spiritual mage (Zaros) [2 regions] | Shield left half | — | 524288.0 |
| miscellaneous | npc Spiritual ranger | Ecumenical key | 60.0 | — |
| miscellaneous | npc Spiritual ranger (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Spiritual warrior | Ecumenical key | 60.0 | — |
| miscellaneous | npc Spiritual warrior (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Spiritual warrior (Zaros) [2 regions] | Dragon spear | — | 699050.67 |
| miscellaneous | npc Spiritual warrior (Zaros) [2 regions] | Shield left half | — | 524288.0 |
| miscellaneous | npc Thrower troll (Trollheim) [1 regions] | Curved bone | 5012.5 | — |
| miscellaneous | npc Thrower troll (Trollheim) [1 regions] | Long bone | 400.0 | — |
| miscellaneous | npc Twisted Banshee | Dark totem base | 391.0 | — |
| miscellaneous | npc Twisted Banshee | Dark totem middle | 391.0 | — |
| miscellaneous | npc Twisted Banshee | Dark totem top | 391.0 | — |
| miscellaneous | npc Twisted Banshee (Catacombs of Kourend) [4 regions] | Dark totem base | — | 391.0 |
| miscellaneous | npc Twisted Banshee (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 391.0 |
| miscellaneous | npc Twisted Banshee (Catacombs of Kourend) [4 regions] | Dark totem top | — | 391.0 |
| miscellaneous | npc Warped Jelly | Dark totem base | 360.0 | — |
| miscellaneous | npc Warped Jelly | Dark totem middle | 360.0 | — |
| miscellaneous | npc Warped Jelly | Dark totem top | 360.0 | — |
| miscellaneous | npc Warped Jelly (Catacombs of Kourend) [4 regions] | Dark totem base | — | 360.0 |
| miscellaneous | npc Warped Jelly (Catacombs of Kourend) [4 regions] | Dark totem middle | — | 360.0 |
| miscellaneous | npc Warped Jelly (Catacombs of Kourend) [4 regions] | Dark totem top | — | 360.0 |
| miscellaneous | npc Werewolf | Ecumenical key | 60.0 | — |
| miscellaneous | npc Werewolf (Wilderness God Wars Dungeon) [1 regions] | Ecumenical key | — | 60.0 |
| miscellaneous | npc Zombie (Sepulchre of Death) [1 regions] | Dragon spear | — | 99864.38 |
| miscellaneous | npc Zombie (Sepulchre of Death) [1 regions] | Shield left half | — | 74898.29 |
| miscellaneous | npc Zombie (Shayzien Crypts) [8 regions] | Dragon spear | — | 40563.87 |
| miscellaneous | npc Zombie (Shayzien Crypts) [8 regions] | Shield left half | — | 30422.9 |
| miscellaneous | npc Zombie (Stronghold of Security) [4 regions] | Dragon spear | — | 273066.67 |
| miscellaneous | npc Zombie (Stronghold of Security) [4 regions] | Shield left half | — | 204800.0 |
| obor | npc Obor | Hill giant club | — | 118.0 |
| obor | pattern Obor | Hill giant club | 118.0 | — |
| slayer | npc Greater Nechryael (Wilderness Slayer Cave) [3 regions] | Rune boots | — | 112.0 |
| slayer | npc Jelly (Wilderness Slayer Cave) [2 regions] | Mithril boots | — | 32.0 |
| vale_totems | pattern Vale offering | Bow string spool | 200 | — |
| vale_totems | pattern Vale offering | Fletching knife | 333.33 | — |
| vale_totems | pattern Vale offering | Greenman mask | 500 | — |
| vale_totems | loot Vale offerings | Bow string spool | — | 200.0 |
| vale_totems | loot Vale offerings | Ent branch | — | 6.14 |
| vale_totems | loot Vale offerings | Fletching knife | — | 333.33 |
| vale_totems | loot Vale offerings | Greenman mask | — | 500.0 |
| yama | loot Dossier | Chasm teleport scroll | — | 15.0 |
| yama | loot Dossier | Rite of vile transference | — | 15.0 |

## Lair chests counted per opening (user request)

- Hill giant club, Bryophyta's essence: per kill (assumed one opening per kill) → per chest opening, detected as an
  "Open" click on the chest (object 56380 / 56378) confirmed by the Giant key / Mossy key leaving the inventory within
  5 ticks. Source: wiki "Chest (Obor's lair)" / "Chest (Bryophyta's lair)": opened "with a giant key after defeating
  Obor, once per kill".
- Giant key, Mossy key: combined 1/8.26 per kill → two separate rolls: 1/16 per kill and 1/16 per chest opening.
- Known gap: if the chest gives a new key in the same tick the old one is used, the inventory count doesn't change and
  that opening is missed. To confirm in-game.
