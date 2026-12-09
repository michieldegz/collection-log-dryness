# Collection Log Dryness

Tracks how dry you are on collection log items: skilling pets, big fish, skilling minigames, Slayer and other
monster drops, superiors, simple bosses and clue scroll rewards.

Also raids (Chambers of Xeric, Theatre of Blood, Tombs of Amascut), Barrows, Doom of Mokhaiotl, Fortis Colosseum and
the Maggot King, where the chance depends on the run itself.

For every item it shows, since your last drop:

- **Rolls**: how many chances you've had (kills, caskets, catches, laps...).
- **~1/390**: the average drop rate of those rolls (rates differ per monster, level or tier). The tooltip also
  gives the x rate: how many drops you'd expect by now, e.g. `2.30x` means you've done 2.3 times the drop rate.
- **% would have it**: the share of players with the same rolls who would have had the item by now.

Chances that differ per roll are added up roll by roll. A skilling pet's chance depends on your level and on what
you're gathering (`1 / (base − 25 × level)`, 15× at 200m experience), and every monster has its own rate for an
item. So the totals are exact, not based on a single average rate.

<p>
  <img src="https://raw.githubusercontent.com/michieldegz/collection-log-dryness/main/docs/panel.png" width="225" alt="The panel: bosses expanded, each item with its rolls, average rate and the share of players who would have it">
  <img src="https://raw.githubusercontent.com/michieldegz/collection-log-dryness/main/docs/getting-started.png" width="225" alt="The Getting started steps at the top of the panel">
</p>

## The panel

A collapsible tree in the sidebar, like the collection log's tabs:

- **Group** (Bosses, Clues, Minigames, Skilling, Slayer, Sailing, Other) → **source** (e.g. Mining, Cerberus) →
  **item** → the **activities** your rolls came from (ores, monsters, chests...), each with its own chance and %.
- **The % on a group or source** is its driest item's: the share of players who would have that item by now. The
  higher it is, the unluckier you are there.
- **Order:** the groups and sources your last kill or action rolled for are on top (specific pages such as Slayer
  or a boss before Miscellaneous), then the driest; items within a source are driest first. "Open what you're working on" opens
  the current group and source, but never reopens what you collapsed yourself.
- **Hidden items:** items already in your collection log are hidden once you've opened their page in the collection
  log, and as soon as you get one. You can turn that off in the settings.
- **Right-click an item to:**
  - Add earlier rolls (e.g. 9,000 pay-dirt from before you installed the plugin), or remove them again.
  - Reset the item.
  - Mark it as in your collection log yourself.
- **Missed rolls are filled in automatically** from the counts the game shows: kill, lap and chest counts in chat,
  collection log page headers and the counts RuneLite's chat commands plugin saved. That covers what you did before
  installing the plugin, and on mobile, for everything the game counts (boss kills, laps, chest openings, clues), the
  next time RuneLite sees that count. Skilling without a count (mining, fishing, woodcutting…) and ordinary Slayer
  kills can't be filled in that way: use Add earlier rolls… for those. This only happens for items the collection log
  shows you don't have, so open your collection log pages once. Items you already have are left alone. Left to
  Import…, because the chance of past rolls isn't known: run rewards (raids, Barrows, Doom, Colosseum, Fractured
  Archive), group-boss uniques and Scurry, Desert Treasure II quartz, on-task Slayer rates and pieces of a partly
  collected outfit. You can turn this off.
- **Import…** does the same on request, and also reads RuneLite's Loot Tracker, without counting anything twice.
- **Earlier runs (settings, for Import…):** how earlier raids and group-boss fights went isn't known, so Import…
  adds them at your usual run: CoX team and own points, ToB team size and mode, ToA raid level, points and team,
  Fractured Archive team and share, the Nightmare team size, and your usual damage share at each group boss. The
  defaults are the typical runs the data shows (e.g. CoX 30,000 points, a ToB team of 4, ToA raid level 300 with
  25,000 points); a share of 100% is a solo kill. Runs while the plugin is on use what happened in them.
- **Compact panel (opt-in):** one line per item with the % on the right; the rolls and rate are in the tooltip.
- **Collection log slots (opt-in):** turn on "Dryness on collection log slots" in the settings to see, on each
  tracked slot you don't have yet and have rolls for, how many players would have had it by now (or the x rate).
- **Chat:** type `!dryness <item>` (or `!dryness` for your driest item), or Check an item in the collection log, to see how
  dry you are on it. Others see what you typed; only you see the answer.

**Colours:** white until 63% of players would have it (what "1x the rate" means), orange from 63%, red from 90%.

Info boxes show the items your current kill or action rolls for (driest first, items you own left out while "Hide
items you have" is on, at most 4 by default). Their text is the share of players who'd have it by now; the tooltip has the count and the rate.
When you get an item, a chat message tells you how dry you were (for items rarer than 1 in 50 by default; see the
settings).

## Setup

- **Keep RuneLite's Loot Tracker plugin enabled.** Raid, Barrows, Colosseum and Doom rewards, chests, crates, reward
  pools, salvage, caskets and some pickpocket loot are counted from its events.
- **Keep the collection log notification on** (the chat message or the pop-up): in-game Settings → Chat →
  "Collection log - New addition notification". The plugin uses it to see new drops.
- **Open the collection log pages you care about once,** so items you already have are hidden.

## How rolls are counted

- **Skilling:**
  - Game chat messages, such as `You catch a shark.` or `The herb patch is now empty.`
  - Check-health clicks confirmed by an XP drop.
  - Runecraft XP drops, counted per essence used.
  - XP drops only confirm that an action happened. Their size is never used, so bonus-XP equipment doesn't matter.
- **Monsters:** each kill, including kills that drop nothing. Location-specific drop tables only count where they
  apply. A kill with no loot for you isn't yours when someone else hit it: for ironmen whenever another player hit it
  (no kill credit), otherwise when they did at least as much damage (the drop is theirs).
- **Chests, crates, reward pools and caskets:** RuneLite's Loot Tracker events.
- **Obor's and Bryophyta's chests:** opening the chest with a key.
- **Runs:** the chance is worked out when the reward arrives, from the wiki's reward mechanics:
  - Barrows: brothers killed and reward potential.
  - Chambers of Xeric: your points and the team's (Challenge Mode dust and kit within the time limit).
  - Theatre of Blood: team size, mode and your deaths. MVP points can't be seen, so your share is estimated. A reward
    left in the vault and claimed outside the bank is the same raid, not another roll.
  - Tombs of Amascut: raid level, team size and your points, estimated from your own damage; other players are
    assumed to score like you.
  - Doom of Mokhaiotl: every delve level up to the one you claim. Fortis Colosseum: every wave you completed.
  - Maggot King: Open-stomach for the uniques and the pet, and every egg you pop for the pet, by egg type.
  - The Fractured Archive: team size and your share of the damage.
- **Group bosses:** Nex, The Nightmare, The Hueycoatl and Royal Titans uniques, and Yama's uniques and dossier (none
  below 15% of the damage), scale with your share of the damage, measured from your own and everyone's hits on the
  boss. Little Nightmare goes by the number of players at the start of the fight. The Scurrius pet is only for the top
  damager: more than half the damage counts as top, in a duo less than half doesn't, and in bigger teams your share
  is the estimate.
- **Slayer:** on a Drakes, Wyrms, Hydras, Aquanites, Araxytes, Gryphons or Basilisks task, those monsters' on-task
  rates are used (read from the current task, like RuneLite's Slayer plugin).
- **Ring of wealth:** worn, the Shield left half and Dragon spear (rare drop table) use the wiki's ring rates. A
  TzTok-Jad or TzKal-Zuk Slayer task makes their pets more likely (1/100 and 1/75).
- **Awakened Desert Treasure II bosses:** the unique table is 3 times as likely, when the kill count message names the
  awakened fight.
- **Outfits and sets given one piece at a time** (Pyromancer, Zealot's robes, Guild hunter, Angler, the Warriors' Guild defenders): only the piece that can come
  next rolls, from what your collection log shows. The Lunar Chest rolls the sets of the Moons you defeated.
- **Reward searches:** a Big-search at Wintertodt, Tempoross or Guardians of the Rift counts every reward it gives.
- **Pyramid Plunder:** chests and sarcophagi at the rate of the room you're in.
- Nothing is counted on Leagues, Deadman, tournament, beta and other special worlds. On free-to-play worlds only
  Obor, Bryophyta, Scurrius, Brutus (the Mooleta), their chests, Hill and Moss giants, the Mystery box and Sandwich
  lady random events, the Ruins of Camdozaal (crusher, fishing and the Flawed, Mind and Body Golems) and beginner
  clues count, without members' items (pets and the Imcando hammer need membership).

- **Two clients:** each RuneLite keeps its own copy of the saved progress. Close the other client before logging the
  same account in elsewhere: otherwise the older copy's counts are saved over the newer ones, and a later catch-up can
  add those kills a second time.

## Data and privacy

- **Everything stays on your computer.** The plugin makes no network requests. Progress is saved in your RuneLite
  profile.
- **Loot Tracker data is read, never changed.** For the import, the plugin reads the kill and opening counts that
  RuneLite's Loot Tracker has already saved in your RuneLite profile.
- **Rates come from the Old School RuneScape Wiki.** Drop rates and skilling pet base chances are taken from the wiki
  (https://oldschool.runescape.wiki), whose content is licensed under CC BY-NC-SA 3.0. The generated data is in
  `src/main/resources/com/skillingdryness/sources.json`.

## Limitations

- **Tracking starts when you install the plugin.** Earlier kills and laps are filled in from the game's counts
  (see the panel section); use Import… or Add earlier rolls for the rest.
- **Some sources aren't tracked:**
  - Guaranteed raid rewards (Tombs of Amascut kits, phalanx, remnants, shrouds), and items you buy with points or currency.
- **Some rates are approximations:**
  - Group bosses use your share of the damage. Zalcano isn't scaled, so in a team its rates are overstated. Theatre
    of Blood and Tombs of Amascut points are estimates. The Nightmare's extra unique roll in masses over 5 players
    and Nex's MVP bonus aren't used.
  - Barracuda paint is rolled at every Marlin-rank completion; the target time isn't checked.
  - Ascension rocks, the engorged bloodwood tree, stealing valuables and goat hunting count one roll per XP drop; at
    200m experience there are no XP drops, so they count one roll per click.
  - Slayer: Mortimer's superior drop modifier and Konar's task locations aren't used; the level 146 Araxyte's
    doubled boots chance isn't told apart from the level 96 one.
  - Import and catch-up don't offer location-only drops (ancient shards, dark totems, Wilderness Slayer Cave
    tables) or drops of one level of a monster (obsidian armour from the level 221 TzHaar-Ket): the Loot Tracker's
    counts don't say where the kills were or which level.
  - Catch-up from kill counts also counts kills from before an item was added to a source (e.g. pristine spider
    silk, added to Sarachnis on 25 February 2026).
  - Sailing: bounty-task boosted rates, mixed shoals' own tables and group-boat damage shares aren't used; Soup from
    trawling is counted per catch (the wiki rolls it per attempt); port-task Soup uses a level-50 task's rate.
  - The Ruins of Camdozaal's Charm of Luck (5% better chances at rare items there) isn't used: base rates are.
  - Guardians of the Rift's abyssal pearls and intricate pouch use the rates for players who own all essence pouches
    (1/6.9 and 1/25; slightly lower before that).
  - The Nechryarch rolls Rune boots at the nechryael table's 1/39 everywhere (in the Catacombs and the Wilderness
    Slayer Cave its table has 1/43).
  - Frozen tears from ice warriors, ice giants, ice spiders and chilled jellies in the Ruins of Tapoyauik aren't
    counted: the wiki gives no rate for them.
  - Desert Treasure II bosses: the tablets "become more common at an unknown rate" with kill count (the flat rate is
    used), and in awakened fights the orb and tablet chances are 1.5-3.4% too high (they're rolled only when the
    unique table misses).
  - Desert Treasure II vestiges come on the third success of a hidden roll; successes from before you installed the
    plugin (the gold rings) aren't known, so the count starts from none.
  - The Nightmare's Jar of Dreams uses the MVP's 5% higher chance for everyone; the Slepey tablet is guaranteed on the
    25th Phosani's kill, which isn't used; Moons of Peril armour sacrificed at Eyatlalli (about 1/50) isn't counted.
  - Tithe Farm rolls the Tangleroot once per harvest: the wiki gives the Tithe Farm chance but not the action.
  - The Phantom Muspah's Venator shard and Ancient icon include the chance from its frozen caches, counted at the kill
    and assuming you open every cache.
  - Pets: shark lures make the Heron 4-6x rarer (not used); the Rock golem from rubium rocks and the Giant squirrel
    from the Prison of Ræun and Colossal Wyrm courses aren't counted (no confirmed rate).
  - Clue rates are converted from per draw to per casket.
  - Clue caskets opened on Entrana roll the rewards they can give at the normal rates; there those rewards are about
    twice as common (wiki Reward casket (easy) and (medium), Entrana tables).
  - Beginner clue uniques need 10 hours of play time on the account (wiki Reward casket (beginner)); caskets
    opened before that are still counted.
  - The Hallowed Sepulchre lockpick uses the floor from the floor-completion messages (floor 5 when the plugin
    started mid-run).
  - Elite Mimic kills are counted at the master Mimic's rates (the two can't be told apart), and at the rates for a
    kill on the first attempt (a kill on a later attempt has slightly lower chances, e.g. Ring of 3rd Age 1/40
    instead of 1/38).
  - The Hallowed Sepulchre's Mysterious pages count as one item: shown as in your log once you have all five, and
    every coffin rolls for a page, also on floors whose page you have.
  - Wintertodt supply crates from before the rework, and the extra supply crate for a full Pyromancer set, count one
    roll each (they have several).
  - Scurrius' spine goes to one player per kill, so in the public room its rate is overstated.
  - Yama in a duo: the forgotten lockbox, oathplate shards, barrel of demonic tallow and chasm teleport scroll are up
    to 9% more common than shown (they're on the standard table, rolled only when the unique and dossier rolls
    miss). Under a contract other than Familiar Acquisition the standard table isn't rolled, but those fights are
    still counted.
  - Ancient artefacts (emblem, totem, statuette, medallion, effigy, relic) from Bounty Hunter's bounty crates aren't
    counted: the crates have no Loot Tracker event.
  - The Lumberjack outfit gives one piece per Temple Trekking event, but every Undead Lumberjack kill in the event
    is counted as a roll.
  - The Ancient pages count as one item (the log has 26 slots), and every page drop counts, duplicates included.
  - Champion scrolls need 32 quest points (Champions' Challenge); kills before that are still counted.
  - Shades of Mort'ton chests give better chances at the Amulet of the Damned and Fine cloth while you carry a
    medium, hard or elite clue scroll; the base rates are used.
  - Superior Slayer monsters' extra rolls on their regular monster's table aren't added (e.g. the Choke devil's Dust
    battlestaff is 1/194 instead of about 1/170).
  - The ring of wealth is only used for the rare drop table (not, e.g., the Shades of Mort'ton chests' Fine cloth).
  - The Ecumenical key's Combat Achievement boosts (1/55 to 1/40) aren't used: it's always 1/60.
  - Monsters with several level versions whose rates differ (e.g. crabs, Mogres) use the rarest version's rate.
  - Fishing Trawler's Heron chance assumes full contribution (1/2,500; as low as 1/5,000 with little contribution).
  - Pet gambles aren't counted: a fire or infernal cape for a TzRek-Jad or Jal-nib-rek chance, or Dizana's quiver
    for another Smol heredit chance.
  - A boss kill whose loot went to someone else (a team-mate with more damage, or another player's hit on an
    ironman) can still be filled in from the kill count if the game raised it.

## Feedback

Found something that isn't counted, or counted wrongly? Right-click the item in the panel and choose "Report a
problem with this item (opens GitHub)…": it opens a GitHub issue with the item filled in. Or open an issue at
https://github.com/michieldegz/collection-log-dryness/issues with what you did and the exact chat message or menu
text. Several chat messages (some fishing spots, agility courses, thieving targets) still need confirming in-game.

## Development

```
./gradlew test   # unit tests, including validation of sources.json and a panel layout check
./gradlew run    # starts a RuneLite development client with the plugin loaded
```

Use Java 11 to 21; the Gradle version from RuneLite's plugin template doesn't run on Java 25. `sources.json` and
`item_ids.json` are generated from the wiki by a separate generator; don't edit them by hand.

## License

BSD 2-Clause, see `LICENSE`.
