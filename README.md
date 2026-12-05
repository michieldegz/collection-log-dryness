# Collection Log Dryness

A RuneLite plugin that tracks how dry you are on collection log items: skilling pets, big fish, skilling
minigames, Slayer and other monster drops, simple bosses, and clue scroll rewards.

For every item it shows, since your last drop:

- **Rolls**: how many chances you have had.
- **Rate**: how many drops you would expect by now (e.g. `2.30x` means you have done 2.3 times the drop rate).
- **%**: the share of players with the same rolls who would have had the item by now.

Skilling pet chances depend on your level and on what you are gathering (`1 / (base − 25 × level)`, 15× more often
with 200m experience), so the plugin adds up the real chance of every roll instead of assuming a single fixed rate.

## How it works

- Rolls are counted from game chat messages, such as `You catch a shark.` or a minigame's kill count message.
  The messages and rates live in `src/main/resources/com/skillingdryness/sources.json`, so adding a source means
  adding a JSON entry, not code.
- **Rift guardian**: a Runecraft XP drop rolls once per essence that left your inventory that tick, with the base
  chance of the altar you are at (Ourania, Arceuus blood, soul, or any other; Guardians of the Rift gives no pet).
- **Tangleroot**: clicking *Check-health* on a grown crop, followed by a Farming XP drop, rolls with that crop's base
  chance. Crops without check-health (herbs, allotments, flowers, hops, seaweed, mushrooms, belladonna) roll on the final
  harvest, when the patch stops showing the crop. Hespori rolls when killed.
- XP drops only confirm that an action happened. Their size is never used, so bonus-XP equipment (farmer's outfit,
  Daeyalt essence, ...) can't skew the counts. Pet chances depend only on your level (and 200m XP).
- Drops are detected from the collection log chat message (turn on *Settings → Chat → Collection log - New
  addition notification*), the pet messages, and the item appearing in your inventory right after a roll.
- Progress is saved per account in your RuneLite profile.

## Limitations

- Tracking starts when you install the plugin, and it cannot see your previous attempts.
- Rolls that produce no chat message (for example a fish going straight into a fish barrel, if the game is silent)
  are missed.
- A few rates are approximations; see the `note` fields in `sources.json` and `tools/RESEARCH_NOTES.md`.
- Superior and other NPC names come from the wiki and may need adjusting if the game reports a different name.

## Panel

The side panel is a collapsible tree: source (e.g. Mining, Slayer) → item → the activities your rolls came from
(ores, monsters, chests...), each with its own chance and "% would have it". Your current activity is on top,
then the driest sources and items. Right-click an item to add earlier rolls (e.g. 9,000 pay-dirt from before you
installed the plugin), remove them again, or reset it. **Import…** brings in kill counts from RuneLite's Loot
Tracker and from collection log pages and kill-count messages you've seen.

## Development

```
./gradlew test   # unit tests, including validation of sources.json
./gradlew run    # starts a RuneLite development client with the plugin loaded
```

Use Java 11 to 21 (17 recommended). The Gradle version used by the RuneLite plugin template doesn't run on
Java 25 ("Unsupported class file major version 69"). On Windows PowerShell, point a session at Java 17 with:

```
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17...-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

## Data

`sources.json` is generated:

1. `tools/researched_sources.json`: hand-researched chat-message triggers (skilling pets, big fish, agility laps,
   superiors, ...). See `tools/RESEARCH_NOTES.md` for sources and assumptions.
2. `tools/clog_items.py` + `tools/fetch_drops.py`: pull every item of the collection log's Minigames and Other tabs
   (plus Wintertodt and Tempoross) and its drop sources from the OSRS Wiki drop database.
3. `tools/gen_all.py`: turns those into NPC-kill and Loot Tracker triggers and merges everything.
   `tools/UNTRACKED.md` lists every item that is not tracked and why (bought, guaranteed, or no event to count).

Chest, crate, reward-pool and pickpocket rolls come from RuneLite's **Loot Tracker** plugin, so keep it enabled.
