# What's unsure and needs testing in-game

Everything here passed the automated tests. These points depend on how the game or RuneLite actually behaves, which
the plugin can only find out in-game. For each: how to test, what you should see, and what to send if it doesn't work.

Status: ✅ = confirmed in-game.

Priority: **A** = core, test first · **B** = specific sources · **C** = only if you happen to do it.

## A. Core behaviour

| # | What's unsure | How to test | Expected | If not, send |
|---|---|---|---|---|
| A1 ✅ | Reading owned items from the collection log | Open a few clog pages (e.g. Slayer, Amoxliatl) | Items you have (Frozen tear, Adamant boots, Long bone, Tea flask) disappear from the panel | Which item, which page |
| A2 ✅ | Reading kill counts from clog page headers | Open a boss page (e.g. Brutus) | A chat line adds the earlier kills for items you don't have (10 or more); with "Fill in earlier kills from game counts" off they appear in Import… instead | The exact header text on that page |
| A3 ✅ | Kill-count chat messages | Kill a boss | Its count is known: earlier kills are added as in A2, and Import… offers nothing extra | The exact chat message |
| A4 ✅ | Importing from the Loot Tracker | Import… | Sensible counts; items you own unticked | A screenshot of the list |
| A5 ✅ | Panel layout with the real fonts | Open the panel, expand everything | Nothing cut off; long names wrap; % right of headers | Screenshot |
| A6 ✅ | Item icons | Same | Icons next to groups, sources and items | Which items have no icon |
| A7 ✅ | Info box | Do any tracked activity | Box with the item icon and the % who would have it; tooltip has the count, ~1/N and the activities when there are two or more | Screenshot |
| A8 ✅ | Right-click menu | Right-click an item | Add/Remove earlier rolls, Reset, Mark as in my collection log | — |
| A9 ✅ | Expand state | Expand some groups, restart the client | Same groups still expanded | — |
| A10 ✅ | Saved progress | Restart the client | Counts are kept | — |
| A11 | Progress from the first version | Open the panel | Old rolls show as "Earlier rolls (no breakdown)" under an item once it also has new rolls | — |
| A12 | Someone else's collection log | View another player's log via their Adventure Log | Your owned items don't change | — |

## B. Specific sources

### Kills

| # | What's unsure | How to test | Expected |
|---|---|---|---|
| B1 | Kills without loot | Kill 10 jellies | Mithril boots: 10 kills (not fewer) |
| B2 ✅ | No double counting at bosses | Kill a boss with a long death animation (e.g. Royal Titans, Kalphite Queen) | 1 kill per kill |
| B3 | Location-bound drop tables | Jellies outside the Wilderness Slayer Cave | No Revenant cave teleport rolls |
| B4 | Superior names | Kill a superior | Imbued heart/Eternal gem rolls under that superior's name |
| B5 | Obor / Bryophyta chest | Open the chest with a key | "Obor's chest" +1. **Unsure whether the key is used up when opening**; if the count doesn't go up, tell me |

### Skilling

| # | What's unsure | How to test | Expected |
|---|---|---|---|
| B6 (trees ✅) | Check-health names for trees, fruit trees, bushes, cacti, Calquat, Crystal and Celastrus trees (other patches use the "...is now empty." message, see B7) | Check-health a bush or cactus | Tangleroot +1. If not: **the exact name after "Check-health" in the right-click menu** |
| B7 (herb patch ✅; allotments/hops still open) | Patches without check-health: the "The ... is now empty." message (seen in-game for herb patches); crop from the harvested produce | Harvest a herb patch, then an allotment (e.g. strawberries) until empty | Tangleroot +1 per patch, under "Herb patch" / "Strawberries" |
| B8 ✅ | Rift guardian, normal altars | One trip, including emptying pouches | Rolls = essence crafted |
| B9 | Rift guardian, Ourania (ZMI) | One trip | Rolls at the Ourania rate |
| B10 | Rift guardian, Arceuus blood/soul altar (regions 6715/7228 not confirmed; counts dark essence fragments) | One trip | Rolls at the blood/soul rate |
| B11 | Unverified fishing messages: dark crab, sacred eel, minnows, swordtip squid, leechfin | Catch one | Heron +1 |
| B12 | Unverified woodcutting messages: camphor, ironwood, rosewood, jatoba, bloodwood | Chop one log | Beaver +1 |
| B13 | Unverified mining messages: lovakite, nickel, volcanic ash, barronite shards, stardust, Volcanic Mine fragments | Mine one | Rock golem +1 |
| B14 | The Brimhaven Agility Arena ticket (the course lap messages are verified) | Collect a ticket | Giant squirrel +1 |
| B15 | Pickpocket messages for Watchman, Paladin, Gnome and TzHaar-Hur, and Hunter chinchompas | Pickpocket/catch one | Rocky / Baby chinchompa +1 |

### Loot Tracker events

| # | What's unsure | How to test | Expected |
|---|---|---|---|
| B16 | Vale Totems: 100 offerings = 1 roll | Rummage, then Hasty-rummage | +1 and +5 rolls |
| B17 | Wintertodt: one event per reward? | One game | Rolls = rewards, not 1 per game |
| B18 | Tempoross / Guardians of the Rift per reward | One game | Rolls = reward rolls |
| B19 | Hunters' loot sack event names per tier | Open a sack | Quetzin (expert/master) and outfit rolls go up |
| B20 | "Dossier" and Lunar Chest event names; Royal Titans kills (NPC loot of Branda and Eldric) | Open/loot one | Rolls go up |
| B21 ✅ | Clue caskets | Open a casket | +1 per casket for that tier |

## C. Known approximations (no test needed, just be aware)

- **Hallowed Sepulchre:** the lockpick's floor is read from the floor-completion messages (floor 5 if the plugin started mid-run).
- **Bloodwood trees:** the Beaver chance is per swing, not per log, so dryness is understated there.
- **Hespori seed:** assumes one high-tier roll per seed pack.
- **Group bosses:** uniques use your measured damage share. Zalcano's tool seed and onyx aren't scaled, so in a team they're overstated.
- **Barracuda paint:** rolled at every Marlin-rank completion; the target-time condition isn't checked.
- **Clue rates:** converted from per draw to per casket using the average number of draws.
- **200m XP:** a click or the essence used counts instead of an XP drop (not testable unless you're 200m).
- **Obor/Bryophyta:** if the chest gives a new key in the same tick yours is used, that opening is missed (about 1 in 16).

## Added after comparing with other plugins (to test)

| # | What changed | How to test | Expected |
|---|---|---|---|
| D1 | Ordinary monsters listed on boss pages (jellies, dust devils, dragons…) count kills without loot again | Kill 10 (Warped) jellies | Mithril boots / Ancient shard +10 |
| D2 | Kills are yours only if you attacked or hit them; burst/barrage hits count | Barrage a stack of monsters | One roll per monster that dies |
| D3 | Chinchompas: Check/Reset on a caught trap + Hunter XP | Catch a chinchompa | Baby chinchompa +1 |
| D4 | Arctic pine: "You get an arctic log." | Chop one log | Beaver +1 |
| D5 | Forestry Enchantment Ritual: "Well done, you completed N steps of the ritual" | Finish a ritual | Petal garland +1 |
| D6 | Sailing salvage items (Dull knife, bottles, Dragon cannonball…) from the Loot Tracker's salvage events | Sort one salvage | Those items +1 |
| D7 | Collection log pop-up is read when the chat message is off | Get a new log slot with only the pop-up on | The drop is recorded once |

## Added in the coverage update (to test)

| # | What changed | How to test | Expected |
|---|---|---|---|
| E1 | Barrows per run | Kill some brothers, loot the chest | Pieces of the brothers you killed +1, others unchanged |
| E2 | CoX per points | Finish a raid, open the chest | Uniques +1 at a rate that matches your points (hover the item) |
| E3 | ToB / ToA estimates | Finish a raid | Uniques +1; Entry Mode ToB adds nothing |
| E4 | Doom / Fortis | Claim at a delve level / after some waves | Rolls +1, higher rate at deeper levels / more waves |
| E5 | Maggot King | Open-stomach once; Take-eggs and Pop an egg | Fang/kisten/Maggot marquess +1; Maggot marquess +1 per egg |
| E6 | Pyramid Plunder | Search a Grand Gold Chest in a room | Sceptre and Rocky +1 at that room's rate |
| E7 | Sepulchre partial runs | Stop after floor 2 | Giant squirrel rolls for floors 1 and 2 |
| E8 | Automatic catch-up | Do a lap (or kill) after logging in | With the item's collection log page opened once and the item not owned: if you did laps before (or on mobile), a chat line says how many earlier rolls were added (10 or more; fewer are added silently) |
| E9 | `!dryness` and Check | Type `!dryness tangleroot`; Check an item in the log | Your own chat line shows its dryness |
| E10 | Thieving stalls | Steal from a stall | Rocky +1 (stall messages are no longer used) |
| E12 | Group boss damage share | Kill Nex / Nightmare / Hueycoatl / Royal Titans in a team | Unique rates in the tooltip are lower than solo, by your share |
| E13 | Fractured Archive | Finish a raid | Uniques +1 at the team-size rate |
| E14 | House on the Hill | Put 100 numulites in the stone chest | The next missing note +1 at 1/3 (any outcome counts) |
| E15 | Gnome Restaurant | Finish a hard delivery to Ninto/Daerkin or Brambickle/Wingstone/Penwie | Goggles+scarf or seed pod+cake +1 |
| E16 | Forestry | Save the fox (Poachers); collect a pheasant egg | Fox whistle +1; Golden pheasant egg +1 |
| E17 | Camdozaal fishing | Catch a guppy/cavefish/tetra/catfish | Barronite handle +1 |
| E18 | Barracuda Trials | Finish a ranked trial | Soup +1 at that trial's and rank's rate; Barracuda paint +1 at Marlin |
| E19 | Fountain of Rune | Charge glories at the fountain | Amulet of eternal glory + one roll per glory charged |
| E20 | Port tasks | Finish a port task | Soup +1 ("You have finished the ... port task." unconfirmed) |
| E21 | DT2 quartz | Kill Vardorvis/Duke/Leviathan/Whisperer with a known kill count | Quartz rate between the base rate (about 1/205) and 1/50 by kill count |
| E22 | Collection log overlay | Turn on "Dryness on collection log slots", open a log page | % (or x rate) on slots you don't have, coloured white/orange/red like the panel; nothing on owned slots or on someone else's log |
| E23 | Report a problem | Right-click an item, "Report a problem with this item (opens GitHub)…" | Browser opens a new GitHub issue with the item filled in |
| E24 | Shipwreck salvage | Salvage a shipwreck yourself ("You reel in some salvage.") | Soup +1 per salvage at that wreck's rate; nothing for "watching your crew work" |
| E25 | Compact panel | Turn on "Compact panel" | One line per item, % on the right; hovering shows rolls, ~1/N and the %; nothing cut off |
| E11 | Special worlds | Play on a Leagues/Deadman world | Nothing counts |
| E26 | Big-search | Big-search the Wintertodt cart, the Tempoross pool or the Rewards Guardian | Their items +5 rolls (one per "You found some loot:" line) |
| E27 | Outfit order | Wintertodt cart without the Pyromancer garb | Only the garb gets a roll; after the garb, only the hood |
| E28 | Lunar Chest | Kill only the Blood Moon, open the chest | Only Blood Moon items +1. If all twelve +1, the Moon varbits are already cleared when the chest opens |
| E29 | On-task rates | Kill a Drake on a Drakes task and off task | Drake's claw tooltip rate between 1/512 and 1/2,560 after both |
| E30 | Awakened DT2 | Kill an awakened DT2 boss | The kill count message names "(awakened)"; vestige rate shown 3x better for that kill |
| E31 | Araxxor | Harvest a kill; Destroy a kill | Harvest: Araxxor +1 kill even when nothing drops on the ground. Destroy: Nid +1 at 1/1,500 under "Araxxor (Destroy)" |
| E32 | Royal Titans | Sacrifice; Take pages | Sacrifice: Bran +1 at 1/1,500. Take pages: only Bran +1, not the crowns or scrolls |
| E33 | Wall beast | Kill a wall beast | Mystic hat (light) +1 under "Wall beast" |
| E34 | Sepulchre lockpick | Search coffins on floors 1 and 3 | Lockpick rate 1/200 on floor 1, 1/90 on floor 3 |
| E35 | Free-to-play world | Fish or mine on a free-to-play world | Nothing counts; Obor still does |
| E37 | 1,000+ clues | Open a casket of a tier with 1,000+ completions | That tier's items +1 (the Loot Tracker misses these counts) |
| E38 | Port tasks | Finish a courier task and a bounty task | Shark paint +1 and Soup +1 for each, from "You have finished the ... port task." |
| E39 | Sailing rewards | Open a Huge port reward bag; kill a Veiled kraken; open a Forgotten lockbox | Dragon cannonball/nails/metal sheet +1; Dragon cannon barrel +1; Oathplate pieces +1 |
| E40 | ToB reclaim | Open the vault chest, leave the loot, claim it from the chest outside the bank | Raid items +1 once, not twice |
| E41 | Pickpocketing | Pickpocket a Paladin a few times | No Paladin kills counted (only the pickpocket rolls) |
| E42 | Mimic casket | Fight a Mimic from a master casket and claim the reward | The master casket items +1 as well as the Mimic's own rolls. If only the Mimic's change, the casket roll is missed (send a chat log) |
| E43 | Continuous skilling | Mine Ascension rocks, chop the Engorged bloodwood tree, steal valuables in Civitas, hunt goats on Wyrmscraig | Rock golem / Beaver / Rocky / Mr McGroot +1 per XP drop until you click something else |
| E44 | Shared kills | As an ironman, let another player hit a monster you kill; as a main, let someone out-damage you on one with no loot for you | No roll for that kill |
| E45 | Following pet | Pick up your skilling pet while skilling | No new drop, no chat line |
| E46 | Add earlier rolls | After opening a boss's log page, right-click an item, Add earlier rolls | The dialog says how many are already counted; "Done at 200m" is offered for skilling pets |
| E47 | Logged out | Log out with the panel open | The panel says "Log in to see your progress"; Import… asks you to log in first; log back in and everything is back |
| E48 | Revenant maledictus | Hit the maledictus but let someone else do most of the damage; then get top damage on one | Blighted supplies only: no emblem/totem roll counted. The top-damage kill is counted once (also check where its loot lands: at the boss or under you) |
| E49 | Ring of wealth | Kill a monster with the rare drop table while wearing any ring of wealth | Shield left half's tooltip shows about 8.5 times (rare drop table monsters) to 17 times (gem table only) the chance it has without the ring |
| E50 | Jad / Zuk on task | Do the Fight Caves on a TzTok-Jad Slayer task | TzRek-Jad's roll is 1/100 (the task name the game gives must be "TzTok-Jad") |
| E51 | Moon key chest | Open the Chest (Moon key) and get Huasca seeds | No Huasca seed roll or drop is counted (they don't fill the log) |
| E52 | Pet while trawling | Get a Heron (or the duplicate-pet message) while trawling | Heron is credited, not Soup |
| E53 | Group boat catches | On a boat with other players, watch their catch lines | Another player's "X catches a golden haddock!" adds no roll (unverified wording) |
| E54 | Grand Hallowed Coffin | Open it | Only the Grand coffin's roll is counted (no extra Coffin lockpick/page roll) |
| E55 | Little Nightmare team | Do the Nightmare in a team of 3 | Little Nightmare's roll is 1/2,400 (1/800 solo, 1/4,000 from 5) |
| E56 | Scurrius duo | Duo Scurrius doing less than half the damage | No Scurry roll; with more than half, 1/3,000 |
| E57 | Lunar Chest, one Moon | Defeat only one Moon, open the chest | Atlatl dart roll about 1/6 (1/1.6 with all three) |
| E58 | Diary rates | With the easy Kourend & Kebos diary, kill a lizardman | Xeric's talisman roll is 1/125 (1/250 without) |
| E59 | Giants | Kill a hill giant in the Wilderness, and a moss giant in the Giants' Den | Giant key 1/64 in the Wilderness; Den giants also roll ancient shards and dark totems |
| E60 | Defenders | Kill Warriors' Guild rooftop cyclopes with only a rune defender in your log | Only the Rune defender rolls (1/50), no Bronze rolls |
| E61 | Chompy chick | Hunt chompies without the elite Western Provinces diary | No Chompy chick rolls; with the diary, 1/500 |
| E62 | Frozen tear | Kill blue dragons in Taverley Dungeon, then in the Ruins of Tapoyauik | No Frozen tear rolls in Taverley; one per kill in the Ruins |

## Found in testing

- **Fixed:** clue casket drops were reported twice. The collection log message arrived before the Loot Tracker's
  casket event, so that casket's roll landed in the new streak; and the reward moving into the inventory at the next
  casket looked like a second drop. Drops from kills and Loot Tracker events are now read from their loot, and a roll
  reported just after its drop counts towards that drop. Retest: open a few caskets; when a new item drops, the chat
  line should appear once, and the streak afterwards should count from the next casket.
- **Fixed:** herb patch harvests didn't count: the guessed menu names didn't match. Patches without check-health now use
  the game's own "The herb patch is now empty." message (seen in-game), and for allotments and hops the crop is taken
  from the produce you just harvested.

