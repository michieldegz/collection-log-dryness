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
  <img src="https://raw.githubusercontent.com/michieldegz/collection-log-dryness/main/docs/panel.png" width="225" alt="The panel: what you're doing now with a bar per item, the five driest items, and all pages">
  <img src="https://raw.githubusercontent.com/michieldegz/collection-log-dryness/main/docs/getting-started.png" width="225" alt="The Getting started steps at the top of the panel">
</p>

## The panel

- **Now:** what you're killing or doing, with a bar per item (the marks are at 63% and 90%), the chance of getting any of
  them in the next 100 kills, and how many kills it takes to finish the page. It appears with your first kill or action
  after logging in. You can turn it off ("Show what you're working on").
- **Driest:** your five driest items from anywhere. Drops more common than 1/50 are left out here, and don't count for
  how dry a page is.
- **All pages:** a tree like the collection log's tabs: **group** (Bosses, Clues, Minigames, Skilling, Slayer, Sailing,
  Other) → **source** (e.g. Mining, Cerberus) → **item** → the **activities** your rolls came from (ores, monsters,
  chests...), each with its own chance and %. Long pages show their ten driest items first.
- **Only pages you've done** are listed: whip rolls from abyssal demons don't put the Abyssal Sire in your list. An item
  that is on no other page keeps its page. "List items you haven't tried for yet" lists every page.
- **"2 dry"** under a source is how many of its items are past their drop rate.
- **Completion:** once you've opened a page in the collection log, its source shows how much of it you have, like
  the log does ("3/10 in log"); a group shows it once all its pages have been opened.
- **Kills to finish:** when one monster or activity can drop everything you're still missing on a page (Vorkath, not
  the Slayer page), its source says how many more kills that takes on average ("~8,600 kills to finish"; hover for
  the number by which half of players would have it all). The page's header in the collection log shows the
  same, with your driest item there: "~3,900 kills to finish · driest 43%" (setting "Kills to finish on log pages").
- **Drop history:** hover an item to see your earlier drops: after how many kills, how dry you were then
  ("at 61%"), and the date.
- **Order:** the groups and sources your last kill or action rolled for are on top (specific pages such as Slayer
  or a boss before Miscellaneous), then the driest; items within a source are driest first.
- **Hidden items:** items already in your collection log are hidden once you've opened their page in the collection
  log, and as soon as you get one. You can turn that off in the settings.
- **Right-click an item to:**
  - Add earlier rolls (e.g. 9,000 pay-dirt from before you installed the plugin), or remove them again.
  - Reset the item.
  - Mark it as in your collection log yourself.
- **Missed rolls are filled in automatically** from the counts the game shows: kill, lap and chest counts in chat,
  collection log page headers and the counts RuneLite's chat commands plugin saved. That covers what you did before
  installing the plugin, and on mobile, for everything the game counts (boss kills, laps, chest openings, clues), the
  next time RuneLite sees that count. Running totals count too: shrine offerings at the Woodcutting Guild ("You have
  made 22 offerings."), Hallowed Sepulchre floor completions and Barbarian Assault high gambles. Skilling without a count (mining, fishing, woodcutting…) and ordinary Slayer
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
- **What if… calculator:** the button at the bottom of the panel. Enter any drop rate ("1/512"), a kill count and the drops you
  had, for any item, tracked or not: the share of players who'd have had a drop by then, or with as many drops as
  you, the drops you'd expect, and the kills by which half and 90% of players get one. Right-click an item and choose
  "What if…" to fill in its own numbers (not for Desert Treasure II vestiges, which need three hidden successes).
- **Compact panel (opt-in):** one line per item with the % on the right; hover an item for its rolls and rate.
- **Collection log slots (opt-in):** turn on "Dryness on collection log slots" in the settings to see, on each
  tracked slot you don't have yet and have rolls for, how many players would have had it by now (or the x rate).
- **Chat:** type `!dryness <item>` (or `!dryness` for your driest item), or Check an item in the collection log, to see how
  dry you are on it. Others see what you typed; only you see the answer.

**Colours:** white until 63% of players would have it (what "1x the rate" means), orange and "dry" from 63%, red and "very
dry" from 90%.

Info boxes show the items you rolled for most recently (at most 4 by default, items you own left out while "Hide items
you have" is on). A box keeps its place while its item keeps rolling, so they don't jump around: new items of the same
activity take free slots, a different activity takes the slots of the items that rolled longest ago (a boss's own items
before what many monsters drop), and each box goes
5 minutes (by default) after its item's last roll. Their text is the share of
players who'd have it by now; the tooltip also has the count, the rate, the chance in the next 100 kills and where your
rolls came from.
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
- **Pet gambles:** a fire cape, infernal cape or Dizana's quiver given up for a chance at the pet, from what the NPC
  says.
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
  is the estimate. Zalcano's tool seed and onyx go by your share of the points, her shard by your own points.
- **Slayer:** on a Drakes, Wyrms, Hydras, Aquanites, Araxytes, Gryphons or Basilisks task, those monsters' on-task
  rates are used (read from the current task, like RuneLite's Slayer plugin). A Mortimer task with a "Superior unique
  chance" modifier raises the superior uniques by that much.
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

## Good to know

- **Tracking starts when you install the plugin.** Use Import… (or right-click an item and Add earlier rolls) for
  what came before.
- **Items you buy or are guaranteed aren't tracked**, because there's nothing to be dry on.
- **Rates come from the wiki.** A few depend on things the game doesn't show (who gets a shared drop, hidden
  counters), so for those the plugin uses the best rate the wiki gives.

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

The code is BSD 2-Clause, see `LICENSE`. The drop rates in `src/main/resources` come from the Old School RuneScape Wiki
and stay under its CC BY-NC-SA 3.0 licence.
