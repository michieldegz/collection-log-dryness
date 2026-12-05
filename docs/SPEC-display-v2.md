# Spec: clearer numbers and per-activity breakdown (display v2)

Status: **built**, waiting for in-game testing (see the backlog at the end).

## Problem

For rare items the panel and info box show `0.00x` and `0.00%` for a long time: a Rock golem from
pay-dirt is about 1 in 245,000 per roll, so both numbers stay at zero for thousands of rolls. Players
also can't see which activities their rolls came from or what chance they are currently rolling at.

## Goals

1. Every number shows something meaningful from the first roll.
2. Show the average chance per roll.
3. Show which activities the rolls came from (ores, fish, monsters, chests...), and at what chance.
4. Make the panel scannable with collapsible source → item → activity levels.
5. Keep the existing colour meaning: white = normal, orange = past the drop rate (≥ 63.2% would have it),
   red = ≥ 90%.

Out of scope: changing how rolls are counted, or the data in `sources.json`.

## Number formatting

All formatting lives in `Format.java` and is unit tested.

| Value | Rule | Examples |
|---|---|---|
| Rolls | Thousands separators | `27`, `12,345` |
| Chance per roll | `1 in N`, N rounded to 3 significant digits, with separators | `1 in 245,000`, `1 in 5,000`, `1 in 128` |
| x rate (expected drops) | ≥ 10: 1 decimal; ≥ 0.01: 2 decimals; < 0.01: 2 significant digits; 0: `0x` | `12.3x`, `1.40x`, `0.032x`, `0.00011x` |
| % would have it | ≥ 99.99: `>99.99%`; ≥ 1: 1 decimal; < 1: 2 significant digits; 0: `0%` | `>99.99%`, `63.2%`, `0.011%`, `0.00082%` |

**Average chance per roll** = rolls / expected (since the last drop). Shown as `avg 1 in N`. Hidden when
rolls = 0. When all rolls had the same chance, show it without `avg`.

## Side panel: collapsible tree

The panel becomes a three-level tree. Every level can be expanded and collapsed by clicking its header row
(arrow `▸` collapsed, `▾` expanded).

```
▾ Mining                                   1 item · driest 0.011%
   ▾ Rock golem          27 rolls · avg 1 in 245,000 · 0.00011x · 0.011%
        Pay-dirt         25 rolls · 1 in 244,950 · 0.010%
        Gold              2 rolls · 1 in 294,390 · 0.00068%
▸ Fishing                                  2 items · driest 4.1%
▾ Slayer                                   3 items · driest 62%
   ▾ Imbued heart        312 kills · avg 1 in 321 · 0.97x · 62%
        Greater abyssal demon   201 kills · 1 in 352 · 43.6%
        Nuclear smoke devil      61 kills · 1 in 200 · 26.3%
        Marble gargoyle          50 kills · 1 in 520 · 9.2%
   ▸ Long bone           5,410 kills · avg 1 in 400 · 13.5x · >99.99%
```

### Level 1: source header

One header per source, e.g. Mining, Fishing, Slayer, Tempoross. Sources follow the collection log page or skill
they come from in `sources.json`.

- **Shows:** the source name and a summary: the number of items shown and the highest "% would have it" among them.
- **Colour:** the summary uses the colour of that highest value.
- **Hidden** when it has no items to show; the "hide items you have" and "show items without rolls" rules apply.

### Level 2: item

- **Shows:** the item name (with `(2x)` when obtained before), rolls, average chance per roll, x rate and
  % would have it. The colour is based on %.
- **Wording:** for sources whose rolls are kills (`npc` triggers), the count says `kills` instead of `rolls`.
- **Hover** shows the "previous drops after" history, as now.
- **Right-click:** "Reset" as now.

### Level 3: activity

One line per activity that has actually rolled for this item since the last drop: the ore or fish you
gathered, the monster you killed, the chest you opened, the patch you checked.

- **Shows:** the activity name, its roll or kill count, its own average chance per roll, and its own
  "% would have it": the chance that those rolls alone would have given the item, `1 − Π(1 − p)` over this
  activity's rolls. The percentage uses the same colours as the other levels.
- **The percentages don't add up** to the item's total. The total combines them:
  `1 − (1 − a)(1 − b)(1 − c)…`. In the Slayer example: 1 − (0.565 × 0.737 × 0.908) ≈ 62%. The panel hover on the
  item explains this in one line.
- **Sorted:** see Order below.
- **Only activities with rolls are listed.** Monsters that can drop the item but that you never killed are not
  shown.
- **Items rolled from more than one source**, e.g. Dragon axe from Wintertodt and the Dagannoth Kings, list all
  their activities wherever the item appears, because dryness is per item and not per source.
- **No level 3** when an item has only one activity: the item line already says it all, so there's no arrow.

### Order

- **Sources:** the source you rolled for most recently (your current activity) is always first. All other
  sources follow, sorted by their highest "% would have it", driest first.
- **Items within a source:** sorted by "% would have it", driest first.
- **Activities within an item:** the activity you rolled most recently is first, then the rest by their own
  "% would have it", driest first.
- **Current activity:** the most recent roll in this session. Before the first roll after logging in, there is
  no current activity and everything is sorted by dryness.
- **Re-sorting:** the order updates with the panel after every roll, so a source can move up as you get drier.
  Expanded and collapsed state follows the source and item ids, so it is kept when the order changes.

### Expanded and collapsed state

- **Default:** sources collapsed, items collapsed.
- **Remembered:** which sources and items are expanded is saved in the plugin config (key `expanded`, a list of
  `source` and `source/item` ids) and survives restarts. It is not per account.
- **Buttons:** "Expand all" and "Collapse all" at the top of the panel.
- **Auto-expand (config, on by default):** when you roll for a source, its header expands so the active activity
  is visible; nothing collapses automatically.
- **Rebuilds** of the panel keep the expanded state and the scroll position.

## Info box

The text in the box changes with progress, so it is never a plain zero:

| Progress | Text | Example |
|---|---|---|
| % would have it < 1% | roll count, compact | `27`, `1.2k`, `45k` |
| 1% to < 63.2% | % would have it, no decimals | `12%` |
| ≥ 63.2% (past the drop rate) | x rate, 1 decimal | `1.4x` |

- **Colour:** as now.
- **Compact counts:** `999`, `1.2k`, `45k`, `1.2m`.

## Info box tooltip

The breakdown in the panel is the tree; the info box tooltip shows the same per-activity lines, since the panel
may be closed while playing.

```
Rock golem: 27 rolls · 0.00011x · 0.011%
  Pay-dirt: 25 rolls (1 in 244,950) · 0.010%
  Gold: 2 rolls (1 in 294,390) · 0.00068%
```

- **One line per item:** the same as now, with the new formatting.
- **Indented lines:** one per activity the rolls came from, since the last drop, sorted by rolls (most first).
  - The number shown is that activity's average chance per roll.
  - Show at most 5; the rest as `+ 3 more`.
- **When the breakdown is shown:** only when the rolls came from 2 or more activities. With one activity, the
  item line already says it all.

## Scope extension: clues and simple bosses

### Clues

- **Sections:** all Treasure Trail sections of the collection log (Beginner to Master, the Rare reward sections,
  Shared Treasure Trail Rewards). Scroll cases are excluded, because they are guaranteed at fixed clue counts.
- **Trigger:** one roll per opened casket, via the Loot Tracker events `Clue Scroll (Beginner)` … `Clue Scroll
  (Master)` (from `LootTrackerPlugin.java`; `amount` = caskets opened).
- **Rates:** from the wiki drop database, per casket.
  - **Check per tier:** whether the wiki's rate is per casket or per draw (caskets give a varying number of draws,
    e.g. 2–4 for easy). If it is per draw, convert with the tier's average number of draws and say so in `note`.
  - **Mimic and gilded items** use their own rates if the wiki lists them per casket.
- **Generator:** `gen_all.py` adds the Clues tab sections and maps the wiki's casket sources to these event names.

### Simple bosses

- **In scope:** every boss collection log section whose uniques have a fixed chance per kill, including the boss
  pets. That covers Vorkath, Zulrah, Cerberus, the God Wars bosses, Kraken, Giant Mole, Kalphite Queen, King Black
  Dragon, the Wilderness bosses, Sarachnis, Grotesque Guardians, Thermonuclear smoke devil, Abyssal Sire, Alchemical
  Hydra, the DT2 bosses, Phantom Muspah, Scurrius, Obor, Bryophyta, Skotizo, Hespori, Amoxliatl, the Hueycoatl,
  Araxxor, Moons of Peril, and similar.
- **Trigger:** `npc` kill triggers from the wiki drop database, the same as Slayer.
  - **Chest bosses:** bosses whose loot comes from a chest use the matching Loot Tracker event, e.g. Moons of Peril
    `Lunar Chest`.
- **Not in this release** (the chance isn't fixed per kill; planned separately):
  - Chambers of Xeric, Theatre of Blood, Tombs of Amascut, Fractured Archive (points, raid level, team size).
  - Barrows (number of brothers killed).
  - Nex, Nightmare, Royal Titans and other shared-loot bosses: may be included with the personal-share caveat in
    `note`, or excluded. Decide per boss when generating.
  - Doom of Mokhaiotl (delve level), Fortis Colosseum (wave), the Gauntlet (normal and Corrupted rates differ; can
    use separate `npc` names if they differ in-game).
  - Fight Caves and Inferno capes (guaranteed). Their pets are in scope if their chance is fixed.
- **Generator:** `gen_all.py` takes the Bosses tab sections, minus the list above, and writes the skipped bosses to
  `UNTRACKED.md` with the reason.

### Naming

With bosses and clues the plugin is no longer only about skilling. Rename it to **Collection Log Dryness**: display
name, `runelite-plugin.properties` and the panel tooltip. The config group stays `skillingdryness`, so saved
progress is kept (AGENTS.md: never rename a config group without a migration).

## Starting points: earlier rolls

The plugin only counts from the moment it is installed. Many players already have thousands of rolls in a
grind (e.g. 9,000 pay-dirt shown in another app, or kill counts in RuneLite's Loot Tracker). Players can add
those as a starting point, per item and per activity, so dryness reflects the whole grind.

### Way 1: enter them by hand

Right-click an item (level 2) or one of its activities (level 3) → **"Add earlier rolls…"**. A small dialog asks:

| Field | Notes |
|---|---|
| Activity | Dropdown of every activity that can roll this item, from `sources.json` (e.g. Pay-dirt, Gold, Runite for Rock golem). Pre-selected when opened from a level-3 row. |
| Count | Number of earlier rolls (pay-dirt mined, kills, chests opened...). Must be > 0. |
| Level at the time | Only shown for skilling-pet activities, whose chance depends on level. Defaults to your current level. If your level changed during the grind, enter an average. |

- **What it adds:** `count` rolls at that activity's chance (with that level), so rolls, x rate, % and the
  per-activity breakdown all include them. Example: 9,000 pay-dirt at level 90 adds 9,000 rolls at 1 in 244,950,
  i.e. 0.037x and 3.6%.
- **Clearly marked:** the activity line shows the imported part, e.g. `Pay-dirt  9,025 rolls (9,000 earlier) ·
  1 in 244,950 · 3.6%`.
- **Since your last drop:** the dialog says to enter only rolls since your last drop of that item (for items you
  already have, e.g. duplicates you're hunting).
- **Undo:** right-click → **"Remove earlier rolls"** removes exactly what was imported for that activity.
- **Several imports** for the same activity add up.

### Way 2: import from the Loot Tracker

RuneLite's Loot Tracker saves, per account, how many times you killed each monster or opened each chest/crate/
reward (config group `loottracker`, keys `drops_<TYPE>_<name>`, JSON with `kills` and the item ids dropped). The
plugin can read that, so kill counts from before installing it aren't lost.

- **Where:** a button **"Import from Loot Tracker"** at the top of the panel. It reads the current account's Loot
  Tracker records only, with no network access.
- **Matching:** each record matches by name against the `npc` and `loot` triggers (e.g. record `NPC` `Greater
  abyssal demon` → superior trigger; `EVENT` `Spoils of war` → Lil' Creator).
- **Preview first:** a list of what would be added, one line per item and activity, with a checkbox each, e.g.:
  ```
  [x] Imbued heart · Greater abyssal demon · 201 kills
  [x] Long bone · Cave horror · 1,350 kills
  [ ] Dragon pickaxe (broken) · Ore Pack (Volcanic Mine) · 85 opened (you got it 1x there)
  ```
- **Items the Loot Tracker says you already received from that source** are unticked by default and marked
  "(you got it Nx there)". The Loot Tracker can't tell when that drop happened, so the kills since your last drop
  are unknown. Ticking it anyway adds the kills as lifetime rolls only (shown in the history), not as dryness since
  the last drop.
- **No double counting:**
  - Kills after the plugin was installed are already counted, so the plugin only imports kills the Loot Tracker
    recorded before the plugin's first roll for that activity.
  - The import remembers what it added per record. Running it again only adds the difference, and "Remove earlier
    rolls" undoes it.
- **Limits:**
  - Only what the Loot Tracker recorded. That's nothing for skilling actions like pay-dirt, fish or logs; use
    Way 1 for those.
  - Nothing from before the Loot Tracker was enabled, or if its history was cleared.
  - Records whose name matches no trigger are skipped and listed at the bottom of the preview.

### Way 3: read kill counts from the game itself

The game already shows many counts the plugin can read locally when they appear on screen:

- **Collection log pages:** boss, raid, clue and minigame pages show counts in their header, e.g. "Zulrah kills: 123"
  or "Clues completed: 45" (`InterfaceID.Collection.HEADER_TEXT` and its child lines). When a page is open,
  the plugin reads these counts next to the "which items do you have" check, which already runs on the same pages.
- **Kill-count chat messages:** "Your Zulrah kill count is: 124." The plugin keeps the last seen count per boss.

These are lifetime counts, so for items you have never had, they are exactly your rolls so far. The plugin offers
them in the same preview as Way 2:

```
[x] Tanzanite fang · Zulrah · 123 kills (from collection log)        rolls so far: 0 → 123
[ ] Pet snakeling · Zulrah · 123 kills (you have it)
```

- **Items you already have:** the collection log also shows how many of each you have, so these are unticked by
  default and marked "(you have it)". Their kills since the last drop are unknown.
- **Difference only:** the plugin imports the difference between the game's count and the rolls it already has for
  that source, so nothing is counted twice.
- **Where there's no game count:** most Slayer monsters and other non-boss kills. The Loot Tracker (Way 2) covers
  those, but only from when it was enabled.

### What can't be filled automatically

Skilling actions (pay-dirt, ore, fish, logs, laps, essence, patches): neither the game nor the Loot Tracker keeps
those counts per activity. Use Way 1 (by hand), e.g. 9,000 pay-dirt from another app.

### Data

Add to `ActivityProgress`: `long importedRolls; double importedExpected; double importedLogNone` (included in the
totals, kept separately for display and undo). Imports from the Loot Tracker also store, per record key, the kill
count already imported (`importedFromLootTracker: Map<String, Integer>`, RS-profile config key `lootTrackerImports`).

### Tests

- Entering 9,000 pay-dirt at level 90 gives exactly 9,000 rolls, `expected = 9000 / 244,950` and the matching %.
- "Remove earlier rolls" restores the previous state exactly.
- A Loot Tracker record JSON (copied from the format above) is parsed. Items already received there default to
  unticked, unknown names are listed, and a second import only adds the difference.

## Data changes

### Activity label per trigger

Add an optional `label` to `TriggerDefinition`. When it is missing, derive one:

| Trigger kind | Default label |
|---|---|
| `npc` | NPC name, e.g. `Greater abyssal demon` |
| `loot` | Event name, e.g. `Reward pool (Tempoross)` |
| `menuOption` | Target, e.g. `Yew tree` |
| `xp` only | Skill name plus region note from `note`, else the skill name |
| `pattern` | Must have an explicit `label` |

- **Pattern triggers:** `tools/researched_sources.json` must give every one an explicit label (e.g. `Gold`,
  `Pay-dirt`, `Shark`). `SourcesJsonTest` fails on a pattern trigger without one.
- **Generated triggers:** `gen_all.py` writes labels for NPC and loot triggers.

### Per-activity progress

Add to `ItemProgress`:

```java
/** Label -> rolls, summed probability and summed ln(1 - p) since the last drop. */
Map<String, ActivityProgress> breakdown;   // ActivityProgress { long rolls; double expected; double logNone; }
```

- **Updating:** `addRoll(p, label)` updates the totals and `breakdown[label]`.
- **Resetting:** `markObtained()` and `resetStreak()` clear the breakdown.
- **Copying:** `copy()` deep-copies it.
- **Migration:** progress saved by v1 has no breakdown. On load, if `rolls > 0` and the breakdown is empty or
  sums to fewer rolls than `rolls`, the difference is shown as `Earlier rolls (no breakdown)`. Nothing is
  rewritten, so no config migration is needed and the config key stays `progress`.
- **Size:** at most one entry per trigger label that has rolled for the item. Worst case is about 100 for Long
  bone, which is fine for JSON in the profile config.

## Tests

- **Formatting:** `FormatTest` covers every row of the formatting table, including 0, the boundaries (0.01x,
  1%, 63.2%, 99.99%) and the compact counts.
- **Breakdown:** `DrynessTrackerTest`:
  - Two triggers with different chances for the same item give a correct breakdown and average.
  - Each activity's % equals `1 − exp(logNone)` of its own rolls, and combining all activities' logNone gives
    exactly the item's total %.
  - Obtaining clears the breakdown.
  - v1 JSON without a breakdown loads and shows `Earlier rolls (no breakdown)`.
- **Data:** `SourcesJsonTest` checks that every pattern trigger has a label.
- **Order:** `PanelModelTest` checks that the current source and activity come first, and that everything else
  is sorted by dryness.
- **Panel tree:** a `DrynessPanelTest` builds the tree from a snapshot (no Swing rendering) and checks grouping
  (source → item → activities), sorting, hiding of single-activity level 3, the kills/rolls wording, and that the
  expanded state is applied.

## Feedback backlog (fix in the same release)

From in-game testing so far:

- [x] Motherlode Mine pay-dirt is counted (base 247,200).
- [x] Gold ore is counted (base 296,640).
- [ ] Poison ivy bush: confirm whether Check-health counts. If not, get the exact menu target name (currently
  assumed `Poison ivy bush`).
- [ ] Confirm the unverified crop names, Arceuus blood/soul altar regions, superior NPC names, and hunter loot sack
  event names as they come up.
- [x] **Bug: location-specific drop tables are applied everywhere.** The wiki has variant drop tables per location
  (e.g. `Jelly#Wilderness Slayer Cave` drops the Revenant cave teleport at 1/29.2). The generator strips the
  variant, so every Jelly kill anywhere rolls for it. 199 rows come from such variants. Fix: in `gen_all.py`,
  items that only drop from a location variant become an `npc` trigger with `regions` for that location, and
  `handleNpcKill` checks the player's region. Everything else keeps the default variant's rate.
- [x] **Bug: kills without loot are not counted.** RuneLite's `NpcLootReceived` only fires when the kill drops at
  least one item (`LootManager.processNpcLoot`: `if (!allItems.isEmpty())`). Monsters that can drop nothing
  (e.g. jellies, which have no bones) undercount. Fix: also count a kill when an NPC the player was fighting dies
  (`ActorDeath` for an NPC the local player interacted with) and no `NpcLootReceived` arrived for it within a
  few ticks. Test with jellies and a cannon. The same applies to the Loot Tracker import, which has the same gap.
- [x] Starting points: enter earlier rolls by hand (e.g. 9,000 pay-dirt), import from the Loot Tracker, and read
  kill counts from the collection log and kill-count messages.
- [x] Scope: clues and simple bosses; rename to Collection Log Dryness.
- [x] Gradle 8.10 doesn't run on Java 25 ("Unsupported class file major version 69"): documented Java 11–21 in the
  README (the wrapper stays on the template's version for Plugin Hub compatibility).
- [ ] To confirm in-game: the collection log header widget (`InterfaceID.Collection.HEADER_TEXT`) holds the count
  lines; the kill-count message wording for non-boss counts; kills without loot are counted once (not twice) for
  bosses with long death animations.
- [x] Code review (see conversation): double counting with region tables, respawned NPC indexes, pet attribution
  timing, boss pets, import/manual sync, 200m XP, thread safety, profile switching, panel rebuild cost, other players'
  logs, Plugin Hub details. Boss deaths only count through loot (Royal Titans, multi-form bosses).
- [x] Data audit: 17 groups of calculation errors fixed; see `tools/AUDIT.md`.
- [ ] Hallowed Sepulchre: pattern triggers can't be limited to a floor yet, so the lockpick uses the floor-5 rate on
  every floor and squirrel runs that stop before floor 5 aren't counted. Needs regions (or floor detection) on
  pattern triggers.
- [ ] Bloodwood trees: the Beaver rate is per chop swing, not per log; there is no swing event, so dryness is
  understated there.
- [ ] Confirm in-game: Loot Tracker event names for Hunters' loot sacks (each tier), "Vale offerings" and "Dossier";
  whether the Wintertodt reward cart gives one loot event per reward; Hespori seed rate per seed pack tier.
- [ ] Confirm in-game: opening Obor's / Bryophyta's chest uses the key (the plugin counts an opening when the key
  leaves the inventory after clicking Open).
