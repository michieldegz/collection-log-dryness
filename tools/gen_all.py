"""
Builds the plugin's sources.json from:
  - the hand-researched sources (tools/researched_sources.json: chat-message, menu and xp triggers for skilling,
    superiors, ...)
  - the wiki drop database (dropsline bucket) for every tracked collection log section (Bosses, Clues, Minigames
    and Other tabs), turned into npc-kill, Loot Tracker event and kill-count message triggers.
  - the wiki map data (LocLine) of NPCs whose drop table depends on where they are killed, turned into
    region-gated npc triggers.

Usage:
  python3 gen_all.py researched.json clog_sections.json drops_cache.json locations_cache.json out.json report.md

If location data is missing for some NPC pages, the list is written to <locations_cache>.pages.txt: fetch it with
fetch_locations.py and run gen_all.py again. See tools/GENERATOR.md.
"""
import json
import math
import os
import re
import sys
from collections import Counter, defaultdict

from item_aliases import ITEM_ALIASES

researched_path, sections_path, cache_path, locations_path, out_path, report_path = sys.argv[1:7]
researched = json.load(open(researched_path, encoding='utf-8'))
sections = json.load(open(sections_path, encoding='utf-8'))
cache = json.load(open(cache_path, encoding='utf-8'))
try:
    locations = json.load(open(locations_path, encoding='utf-8'))
except FileNotFoundError:
    locations = {}

# ---------------------------------------------------------------------------------------------------------------
# Section selection and categories
# ---------------------------------------------------------------------------------------------------------------

# Hand-researched sources whose kill-count approximations are replaced by exact per-reward Loot Tracker events
REPLACE_TRIGGERS = {'wintertodt', 'tempoross', 'guardians_of_the_rift', 'vale_totems'}
SKIP_SECTIONS = {'All Pets'}  # every pet is also in its own boss/skilling/other section

# Whole sections that are not tracked, with the reason (written to UNTRACKED.md)
EXCLUDED_SECTIONS = {
    'Chambers of Xeric': 'raid: unique chance depends on team points',
    'Theatre of Blood': 'raid: unique chance depends on team size, deaths and contribution',
    'Tombs of Amascut': 'raid: unique chance depends on raid level and points',
    'The Fractured Archive': 'raid: unique chance depends on points and team size',
    'Barrows Chests': 'chance depends on the number of brothers killed',
    'Doom of Mokhaiotl': 'chance depends on the delve level reached',
    'Fortis Colosseum': 'chance depends on the wave reached',
    'Maggot King': 'loot depends on the option taken at the corpse (Open-stomach or Take-eggs); the pet chance '
                   'is not fixed per kill',
    'Scroll Cases': 'guaranteed at fixed clue completion counts',
}

TAB_CATEGORY = {'Bosses': 'Boss', 'Raids': 'Boss', 'Clues': 'Clue', 'Minigames': 'Minigame', 'Other': 'Other'}
SECTION_CATEGORY = {
    'Slayer': 'Slayer',
    'Aerial Fishing': 'Skilling', 'Forestry': 'Skilling', 'Motherlode Mine': 'Skilling',
    'Rooftop Agility': 'Skilling', 'Skilling Pets': 'Skilling', 'Shooting Stars': 'Skilling',
    'Hunter Guild': 'Skilling', 'Colossal Wyrm Agility': 'Skilling', 'Camdozaal': 'Skilling',
    'Boat Paints': 'Sailing', 'Ocean Encounters': 'Sailing', 'Sailing Miscellaneous': 'Sailing',
    'Sea Treasures': 'Sailing', 'Lost Schematics': 'Sailing', 'Barracuda Trials': 'Sailing',
    # Skilling bosses keep the category they had before the Bosses tab was added
    'Wintertodt': 'Minigame', 'Tempoross': 'Minigame', 'Zalcano': 'Minigame',
}
# Categories of hand-researched sources that are not collection log sections
RESEARCHED_CATEGORY = {'shooting_stars': 'Skilling', 'superiors': 'Slayer'}
CATEGORIES = {'Skilling', 'Minigame', 'Boss', 'Clue', 'Slayer', 'Other', 'Sailing'}

# ---------------------------------------------------------------------------------------------------------------
# Wiki drop sources -> plugin triggers
# ---------------------------------------------------------------------------------------------------------------

# Wiki "Dropped from" (full, or without #variant) -> RuneLite Loot Tracker event name (LootTrackerPlugin.java)
LOOT_EVENTS = {
    'Rewards Guardian': 'Guardians of the Rift',
    'Reward pool': 'Reward pool (Tempoross)',
    'Casket (Tempoross)': 'Casket (Tempoross)',
    'Reward cart': 'Reward cart (Wintertodt)',
    'Reward Cart': 'Reward cart (Wintertodt)',
    'Supply crate (Wintertodt)': 'Supply crate (Wintertodt)',
    'Spoils of War': 'Spoils of war',
    'Ore pack (Volcanic Mine)': 'Ore Pack (Volcanic Mine)',
    'Brimstone chest': 'Brimstone Chest',
    "Larran's big chest": "Larran's big chest",
    "Larran's small chest": "Larran's small chest",
    'Elven Crystal Chest': 'Elven Crystal Chest',
    'Crystal chest': 'Crystal Chest',
    'Grubby Chest': 'Grubby Chest',
    'Chest (moon key)': 'Chest (Moon key)',
    'Stone chest': 'Stone chest',
    'Dark Chest': 'Dark Chest',
    "Rogues' Chest": "Rogues' Chest",
    'Hallowed Sack': 'Hallowed Sack',
    'Seed pack': 'Seed pack',
    'Supply crate (Mahogany Homes)': 'Supply crate (Mahogany Homes)',
    'Barbarian Assault/Gambles#High': 'Barbarian Assault high gamble',
    'Unsired': 'Unsired',
    'Herbiboar': 'Herbiboar',
    "Zombie Pirate's Locker": "Zombie Pirate's Locker",
    'Courier tasks': 'Courier tasks',
    # LootTrackerPlugin names opened items after the item ("(port)" stripped for the reward bags)
    'Huge port reward bag': 'Huge port reward bag',
    'Forgotten lockbox': 'Forgotten lockbox',
    'Golem (sunstone)': 'Golem Crafting',
    'Fishing Trawler': 'Fishing Trawler',
    "Hunters' loot sack (basic)": "Hunters' loot sack (basic)",
    "Hunters' loot sack (adept)": "Hunters' loot sack (adept)",
    "Hunters' loot sack (expert)": "Hunters' loot sack (expert)",
    "Hunters' loot sack (master)": "Hunters' loot sack (master)",
    'Lunar Chest': 'Lunar Chest',  # Moons of Peril, InterfaceID.PMOON_REWARD
    # Opened items whose Loot Tracker event is the item's own name (LootTrackerPlugin: itemManager
    # .getItemComposition(id).getName()/getMembersName() for GOTR_INTRICATE_POUCH, YAMA_DOSSIER, ENT_TOTEMS_LOOT;
    # amount = how many were opened, so Hasty-rummage of several Vale offerings counts each one)
    'Intricate pouch': 'Intricate pouch',
    'Dossier': 'Dossier',
    'Vale offerings': 'Vale offerings',
}
# Sailing salvage: LootTrackerPlugin SALVAGE_PATTERN "You sort through the <tier> salvage" -> "<Tier> salvage"
# (WordUtils.capitalizeFully; test "You sort through the large salvage and find: 4 x Steel nails.")
for _tier in ('Small', 'Fishy', 'Barracuda', 'Large', 'Plundered', 'Martial', 'Fremennik', 'Opulent'):
    LOOT_EVENTS[_tier + ' salvage'] = _tier + ' salvage'
# Items a loot event's wiki table folds in from an item that has its own event: rolling them on both would count
# every roll twice (GotR's 1/1680 Lost bag is the 1/28 Intricate pouch times the pouch's 1/60)
LOOT_EXCLUDED_ITEMS = {'Guardians of the Rift': {'Lost bag', 'Tarnished locket'}}
# Loot events whose amount is not a number of rolls: Courier tasks reports the quantity of the reward items
LOOT_ONE_ROLL_PER_EVENT = {'Courier tasks'}
# Loot event names that come from item/NPC names and could not be confirmed against RuneLite's source
# (none left: the Hunters' loot sacks, Dossier and Vale offerings are item names from RuneLite's gameval ItemID)
UNVERIFIED_LOOT = set()

# Loot events whose wiki rate is not exactly per event
LOOT_NOTES = {
    'Seed pack': 'Hespori seed is on the high-tier table (5/44 per high roll). The number of high rolls depends on '
                 'the pack tier: none for tier 1, 1/11 chance of one for tier 2, 0-1 for tier 3, 1-2 for tier 4 and 1-3 '
                 'for tier 5 (hard contracts). One high roll per pack is assumed, so this understates the chance for '
                 'hard-contract packs (about 1/4.7 for two rolls) and overstates it for easy ones.',
    'Fishing Trawler': 'Each angler piece is the 1/12 per-game chance of the next piece you do not own yet.',
    'Intricate pouch': 'Lost bag and Tarnished locket are only rolled until you have received one.',
}
SHADE_CHEST = re.compile(r"^(Bronze|Steel|Black|Silver|Gold) Chest \((red|brown|crimson|black|purple)\)$")

# Treasure Trail caskets: wiki page -> (Loot Tracker event, min draws, max draws). Draw counts from the wiki
# "Reward casket (<tier>)" pages ("Easy clues generate a minimum of 2 rewards and a maximum of 4, ...").
CASKETS = {
    'Reward casket (beginner)': ('Clue Scroll (Beginner)', 1, 3),
    'Reward casket (easy)': ('Clue Scroll (Easy)', 2, 4),
    'Reward casket (medium)': ('Clue Scroll (Medium)', 3, 5),
    'Reward casket (hard)': ('Clue Scroll (Hard)', 4, 6),
    'Reward casket (elite)': ('Clue Scroll (Elite)', 4, 6),
    'Reward casket (master)': ('Clue Scroll (Master)', 5, 7),
}
CASKET_TABLES = {'', 'Standard'}  # "#Entrana" tables only apply to caskets opened on Entrana
# The casket pages say "The listed rarities are per roll", except the Tertiary section, which is rolled once per
# casket. The only collection log item in a Tertiary section is the Bloodhound (master: "a 1/1,000 chance to
# receive the Bloodhound pet upon opening a master casket").
PER_CASKET_ITEMS = {'Bloodhound'}

# Wiki sources whose rolls are counted with a kill-count chat message instead (exact text in RuneLite tests,
# chatcommands/ChatCommandsPluginTest.java, unless noted). Keyed by the full "Dropped from", else the page.
PATTERN_SOURCES = {
    'Reward Chest (The Gauntlet)#Regular': (
        r'^Your Gauntlet completion count is', 'Gauntlet', True,
        "Loot comes from the reward chest, so there is no NPC loot event; the completion message is one per chest. "
        "RuneLite test: 'Your Gauntlet completion count is: 123.'. Does not match the Corrupted message."),
    'Reward Chest (The Gauntlet)#Corrupted': (
        r'^Your Corrupted Gauntlet completion count is', 'Corrupted Gauntlet', True,
        "Loot comes from the reward chest; one completion message per chest. "
        "RuneLite test: 'Your Corrupted Gauntlet completion count is: 4729.'."),
    'TzTok-Jad': (
        r'^Your TzTok-Jad kill count is', 'Fight Caves', True,
        "Pet roll per Fight Caves completion; the cape and tokkul are not dropped, so there is no NPC loot event. "
        "RuneLite test: 'Your TzTok-Jad kill count is: 2.'. Base rate 1/200; 1/100 on a TzTok-Jad Slayer task. "
        "Fire cape gambles are not counted."),
    'TzKal-Zuk': (
        r'^Your TzKal-Zuk kill count is', 'Inferno', True,
        "Pet roll per Inferno completion. RuneLite test: 'Your TzKal-Zuk kill count is: 2.'. Base rate 1/100; "
        "1/75 on a TzKal-Zuk Slayer task. Infernal cape gambles are not counted."),
    'Grotesque Guardians': (
        r'^Your Grotesque Guardians kill count is', 'Grotesque Guardians', True,
        "The loot NPC is Dusk, not 'Grotesque Guardians', so the kill-count message is used. "
        "RuneLite test: 'Your Grotesque Guardians kill count is: 179.'."),
}
# Lair chests are counted per opening: an "Open" click on the chest object, confirmed by the key leaving the
# inventory (the chest is opened with the key, once per kill). Object ids from the wiki infobox (closed chest).
LAIR_CHESTS = {
    "Chest (Obor's lair)": {'label': "Obor's chest", 'objectIds': [56380], 'consumes': 'Giant key'},
    "Chest (Bryophyta's lair)": {'label': "Bryophyta's chest", 'objectIds': [56378], 'consumes': 'Mossy key'},
}
CHEST_NOTE = ('Items from the lair chest (%s) are rolled once per chest opening; one opening per kill is assumed '
              '(RuneLite has no Loot Tracker event for this chest). Items on both the kill table and the chest table '
              'combine both rolls: 1 - (1 - p_kill)(1 - p_chest).')

# Untracked items whose reason is clearer than the generic one
ITEM_REASONS = {
    'Fire cape': 'guaranteed: Fight Caves completion reward',
    'Infernal cape': 'guaranteed: Inferno completion reward',
}

# Wiki drop rows stored under an item name fetch_drops.py does not look up: the dropsline item_name of the
# collection log's "Pendant of Ates (inert)" is the versioned "Pendant of Ates#Inert". Rows copied from the wiki
# bucket (dropsline where page_name = 'Frost Nagua' / 'Amoxliatl'); used only when the cache has none.
EXTRA_DROP_ROWS = {
    'Pendant of Ates (inert)': [
        {'Dropped item': 'Pendant of Ates#Inert', 'Dropped from': 'Frost Nagua', 'Rarity': '1/100',
         'Drop type': 'combat', 'Drop Quantity': '1', 'Rolls': 1},
        {'Dropped item': 'Pendant of Ates#Inert', 'Dropped from': 'Amoxliatl#Post-quest', 'Rarity': '1/25',
         'Drop type': 'combat', 'Drop Quantity': '1', 'Rolls': 1},
    ],
}
for _item, _rows in EXTRA_DROP_ROWS.items():
    if not cache.get(ITEM_ALIASES.get(_item, _item)):
        cache[ITEM_ALIASES.get(_item, _item)] = _rows

# Wiki sources that are not tracked (page or full "Dropped from" -> reason)
EXCLUDED_DROP_SOURCES = {
    'Doom of Mokhaiotl': 'Doom of Mokhaiotl: chance depends on the delve level',
    'Maggot King': 'Maggot King: loot depends on the option taken at the corpse',
    'The Mimic': "The Mimic: bonus loot per Mimic kill, not per casket; it is only possible with Mimics enabled "
                 "(1/15 master, 1/35 elite caskets). The casket's own draws are tracked",
    'Lizardman shaman (Chambers of Xeric)': 'raid NPC (Chambers of Xeric)',
}

# Bosses whose loot is shared or goes to one player in a group: the rate is per kill where you receive loot
DT2_AWAKENED = ('Awakened kills (from an awakener\'s orb) use the same NPC name; the kill count message tells them '
                'apart.')
NPC_NOTES = {
    'Duke Sucellus': DT2_AWAKENED, 'The Leviathan': DT2_AWAKENED, 'The Whisperer': DT2_AWAKENED,
    'Vardorvis': DT2_AWAKENED,
    'Corporeal Beast': 'In groups the loot goes to the player who dealt the most damage.',
}
# Revenants: the wiki's main rates are unskulled and off-task; the skull and task are applied per kill (below)
REVENANT_NOTE = 'Base rates are the unskulled, off-task rates (wiki Revenants/Drops).'
for _rev in ('cyclops', 'dark beast', 'demon', 'dragon', 'goblin', 'hellhound', 'hobgoblin', 'imp', 'knight',
             'maledictus', 'ork', 'pyrefiend'):
    NPC_NOTES['Revenant ' + _rev] = REVENANT_NOTE
SHARED_LOOT = {
    'Nex': 'Shared-loot boss. The unique rates are per kill for the whole team (1/43 unique table): one player gets '
           'the item, weighted by contribution (+10% for the MVP), so with n equal players your own chance is about '
           '1/n of these rates. The Nexling is a separate 1/500 roll. Solo, the rates are exact.',
    'The Nightmare': 'Shared-loot boss. Unique rates are per kill (rolled for the team, then given to one player '
                     'weighted by damage), so in a team your own chance is roughly your damage share of these rates; '
                     'from 6 players up there is also a (party size - 5)% chance of a second unique roll. Little '
                     'Nightmare is 1/800 solo, 1/1,600 duo, 1/2,400 trio, 1/3,200 for 4 and 1/4,000 for 5+ (team '
                     'size at the start): the 1/800 used here is the solo rate.',
    'Eldric the Ice King': 'Royal Titans (wiki rates assume one player; in a duo loot quantities and unique chances '
                           'scale with contribution, the pet and clues do not). Counted when you loot the Ice King: '
                           'Loot makes two rolls on his table. Sacrifice doubles the pet chance (1/1,500, its own '
                           'trigger); Take pages rolls only the pet.',
    'Branda the Fire Queen': 'Royal Titans (wiki rates assume one player; in a duo loot quantities and unique '
                             'chances scale with contribution, the pet and clues do not). Counted when you loot the '
                             'Fire Queen: Loot makes two rolls on her table. Sacrifice doubles the pet chance (1/1,500, '
                             'its own trigger); Take pages rolls only the pet.',
    'The Hueycoatl': 'Group boss. Each player rolls their own uniques (1/18 unique table) and the pet (1/400), both '
                     'scaled by personal contribution: these are the full-contribution rates, so in a group your '
                     'chance per kill is lower.',
}

# --- Location-specific drop tables (backlog bug "location-specific drop tables are applied everywhere") ---------
# "#<variant>" names that mean "killed in this place" (all other variants are levels, quest states, task status...)
LOCATION_VARIANTS = {'Catacombs', 'Catacombs of Kourend', 'Iorwerth Dungeon', "Warriors' Guild Basement",
                     "Warriors' Guild Rooftop", 'Wilderness Slayer Cave', 'Zaros'}
# "<NPC> (<qualifier>)" pages whose qualifier only disambiguates the page (same NPC everywhere)
NON_LOCATION_QUALIFIERS = {"Calvar'ion", "Vet'ion", 'Thieving', 'Troll', 'mage', 'monster', 'sea',
                           'tier 1', 'tier 2', 'tier 3', 'tier 4', 'tier 5'}
# Location pages that cannot be region-gated: instanced or quest-only
NO_REGION_QUALIFIERS = {
    'Nightmare Zone': 'Nightmare Zone dream (instanced)',
    'Chambers of Xeric': 'raid (instanced)',
    'Temple Trekking': 'Temple Trekking event (instanced)',
    'Defender of Varrock': 'quest-only NPC',
    'The Restless Ghost': 'quest-only NPC',
    'Shadows of Custodia': 'quest-only NPC',
}
# Non-location variants to prefer when an NPC has several and the item drops from more than one
PREFERRED_VARIANTS = ['', 'Regular', 'Standard', 'Normal', 'Post-quest', 'Members', 'Off-task']
# Regions that keep a location table even where the NPC's default spawns are too: wiki Giants' Den, "Giants in the
# den have access to the Catacombs of Kourend drop table" (its spawns are marked as the default table)
KEEP_REGIONS = {'Catacombs': [5786], 'Catacombs of Kourend': [5786]}
# Regions RuneLite itself uses for these places (DiscordGameEventType.java), added to the wiki-derived ones
RUNELITE_REGIONS = {
    'Catacombs of Kourend': [6556, 6557, 6812, 6813],        # DUNGEON_CATACOMBS_OF_KOUREND
    'Catacombs': [6556, 6557, 6812, 6813],                   # "Hill Giant#Catacombs" (of Kourend)
    "Warriors' Guild Basement": [11675],                     # DUNGEON_WARRIORS_GUILD
    'Iorwerth Dungeon': [12737, 12738, 12993, 12994],        # DUNGEON_IORWERTH
    # The whole cave (game cache map squares): kills from across a square border use the cave's table too
    'Wilderness Slayer Cave': [13469, 13470, 13725, 13726],
}
# Items that only drop in one place although the wiki lists them on the NPC's default table (or under a variant name
# that is not a place, e.g. "Fire giant#Level 104,Level 109" or "Dust devil#Regular"). Their combat rows are gated
# to these regions; NPCs listed as exempt only exist there (bosses fought in an instance of that place).
# RuneLite DiscordGameEventType.DUNGEON_CATACOMBS_OF_KOUREND, plus the Giants' Den (5786): wiki Giants' Den, its giants
# have the Catacombs drop table
CATACOMBS_REGIONS = [6556, 6557, 6812, 6813, 5786]
# The Wilderness God Wars Dungeon is one cave in map square 12190 (game cache map; the wiki's mapID 26 coordinates for
# its god camps, x 2938-2980, are out of date)
WILDERNESS_GWD_REGIONS = [12190]
ITEM_ONLY_IN = {
    # wiki Dark totem: "dropped by monsters in the Catacombs of Kourend"
    'Dark totem base': ('Catacombs of Kourend', CATACOMBS_REGIONS, {'Skotizo'}),
    'Dark totem middle': ('Catacombs of Kourend', CATACOMBS_REGIONS, {'Skotizo'}),
    'Dark totem top': ('Catacombs of Kourend', CATACOMBS_REGIONS, {'Skotizo'}),
    # wiki Ancient shard: "dropped by monsters in the Catacombs of Kourend"
    'Ancient shard': ('Catacombs of Kourend', CATACOMBS_REGIONS, {'Skotizo'}),
    # wiki Ecumenical key: "dropped by any monster in the Wilderness God Wars Dungeon"
    'Ecumenical key': ('Wilderness God Wars Dungeon', WILDERNESS_GWD_REGIONS, set()),
    # wiki Frozen tear: "a drop from creatures within the Ruins of Tapoyauik" (each monster's row: "Only dropped in the
    # Ruins of Tapoyauik"); regions from the wiki's live spawn coordinates there (the cached ones only have ice giants)
    'Frozen tear': ('Ruins of Tapoyauik', [6294, 6550, 6806], {'Amoxliatl', 'Frost Nagua', 'Frost Crab'}),
    # wiki Ankou: "Left skull halves are only dropped in the Stronghold of Security" (its Sepulchre of Death
    # spawns, x 1963-2006, y 4907-4955 with the usual padding; the south-west room is in 7756)
    'Left skull half': ('Stronghold of Security', [7756, 7757, 8012, 8013], set()),
    # wiki Teleport anchoring scroll: only the zombie pirates at the Chaos Temple (Wilderness); the Braindeath and
    # Harmony Island ones share the name. Every wiki spawn is at x 3225-3252, y 3598-3626: region 12856.
    'Teleport anchoring scroll': ('Chaos Temple (Wilderness)', [12856], set()),
}
# Monsters whose wiki "Alt Rarity" is the rate while on a Slayer task (the page says "while on a ... Slayer task"),
# with the Slayer task that counts. Elsewhere Alt Rarity means something else (party size, Destroy, Sacrifice).
ON_TASK_ALT = {'Drake': 'Drakes', 'Wyrm': 'Wyrms', 'Hydra': 'Hydras', 'Aquanite': 'Aquanites',
               # wiki Araxyte: "while on an araxyte or spider Slayer task" (RuneLite Task.SPIDERS lists Araxyte)
               'Araxyte': 'Araxytes|Spiders', 'Gryphon': 'Gryphons', 'Basilisk Knight': 'Basilisks',
               # wiki Bryophyta / Mossy key: the key chance doubles on a moss giant task
               # (Hill giants: the wiki's other rate is the Wilderness one, not a task: see WILDERNESS_KEY_RATES)
               'Bryophyta': 'Moss Giants', 'Moss giant': 'Moss Giants',
               # Dragon metal sheet on task (update "New Regional Worlds Launch TODAY!", 3 Jun 2026); Strykewyrms are on
               # wyrm tasks since 19 Nov 2025
               'Frost dragon': 'Frost dragons', 'Lava Strykewyrm': 'Wyrms'}
# On the rare drop table, Alt Rarity is the rate with a ring of wealth (i), not on task
RARE_DROP_TABLE_ITEMS = {'Dragon spear', 'Shield left half'}
# Rows that are not a chance at the item itself: (item, wiki source, quantity)
EXCLUDED_ROWS = {
    # wiki Reward pool: 25 Soaked pages replace the Fish barrel and the Tackle box when they are already owned
    ('Soaked page', 'Reward pool', '25'),
}
# The NPC name RuneLite's loot event reports, when it is not the monster's own: LootManager waits for the wall beast
# to turn back into the "Hole in the wall" (id 475) and posts the loot for that NPC
LOOT_NPC_NAME = {'Wall beast': 'Hole in the wall'}
GUARANTEED = 0.999  # chance at or above which a drop counts as guaranteed and is not rolled
REGION_MARGIN = 6  # tiles around each wiki spawn point; covers players fighting across a region border
INSTANCE_X = 6400  # coordinates at or beyond x=6400 are instance templates, not real map squares


def slug(name):
    return re.sub(r'[^a-z0-9]+', '_', name.lower().replace("'", '')).strip('_')


def parse_rarity(r):
    """Returns (probability, reason) where probability is None when there is no usable rate."""
    r = (r or '').strip().replace(',', '').lstrip('~')
    m = re.fullmatch(r'([\d.]+)\s*/\s*([\d.]+)', r)
    if m:
        a, b = float(m.group(1)), float(m.group(2))
        if b > 0 and 0 < a <= b:
            return a / b, None
    if r.lower() == 'always':
        return 1.0, None
    if r.lower() == 'once':
        return None, 'guaranteed'
    return None, 'no exact rate on the wiki (%s)' % (r or 'blank')


def split_source(src):
    """'Skeleton (Tarn's Lair)#Low level' -> (page, variant, base name, qualifier)."""
    page, _, variant = src.partition('#')
    page, variant = page.strip(), variant.strip()
    m = re.fullmatch(r'(.*?)\s*\(([^()]*)\)', page)
    if m:
        return page, variant, m.group(1).strip(), m.group(2).strip()
    return page, variant, page, ''


def region_of(x, y):
    return ((x >> 6) << 8) | (y >> 6)


def regions_of_loclines(lines):
    out = set()
    for line in lines:
        for x, y in line['coords']:
            if x >= INSTANCE_X:
                continue
            for dx in (-REGION_MARGIN, 0, REGION_MARGIN):
                for dy in (-REGION_MARGIN, 0, REGION_MARGIN):
                    out.add(region_of(x + dx, y + dy))
    return out


def qual_of(page):
    return split_source(page)[3]


def matches_version(line, variant):
    versions = [v.strip().lower() for v in line.get('dropversion', '').split(',')]
    return variant.lower() in versions


missing_location_pages = set()


# Location tables whose wiki map data is unusable, with regions taken from the wiki spawn list by hand
MANUAL_LOCATION_REGIONS = {
    # wiki "Armoured zombie (Zemouregal's Fort)": every spawn is in map square 11168
    "Armoured zombie (Zemouregal's Fort)": {11168},
}


def location_regions(page, variant, base):
    """Regions for a location-specific table, or (None, reason)."""
    if page in MANUAL_LOCATION_REGIONS:
        return sorted(MANUAL_LOCATION_REGIONS[page]), None
    if page not in locations:
        missing_location_pages.add(page)
        return None, 'no wiki map data fetched for "%s"' % page
    lines = locations[page]
    if variant and any(matches_version(l, variant) for l in lines):
        lines = [l for l in lines if matches_version(l, variant)]
    elif variant and page == base:
        # No drop version on the spawns: fall back to spawns whose location is the variant's place
        lines = [l for l in lines if l['location'].lower().startswith(variant.lower())]
        if not lines:
            return None, 'wiki map data for "%s" has no spawns marked "%s"' % (page, variant)
    regions = regions_of_loclines(lines)
    if regions:
        regions |= set(RUNELITE_REGIONS.get(variant if page == base else qual_of(page), []))
    if not regions:
        return None, 'wiki map data for "%s" has no usable coordinates' % page
    # Spawns of the same NPC that use a default table must not be inside the gated regions
    other = set()
    if base in locations:
        other = regions_of_loclines([l for l in locations[base] if l not in lines and not any(
            matches_version(l, v) or l['location'].lower().startswith(v.lower()) for v in LOCATION_VARIANTS)])
    elif page != base:
        missing_location_pages.add(base)
    overlap = regions & other
    if overlap:
        regions -= overlap
        if not regions:
            return None, 'location regions overlap other spawns of %s' % base
    if any("giants' den" in l['location'].lower() for l in locations.get(base, [])):
        # Only NPCs that spawn in the Giants' Den: its region also holds the Shayzien Crypts (skeletons)
        regions |= set(KEEP_REGIONS.get(variant if page == base else qual_of(page), []))
    return sorted(regions), None


def classify(row):
    """Returns (trigger, table, p_note) or (None, reason, None).

    trigger: ('npc'|'loot'|'pattern', name)
    table: dict(kind='default'|'location', src=..., variant=..., regions=..., where=...)
    """
    src = row.get('Dropped from', '')
    page, variant, base, qual = split_source(src)
    drop_type = row.get('Drop type', '')
    for key in (src, page, base):
        if key in EXCLUDED_DROP_SOURCES:
            return None, EXCLUDED_DROP_SOURCES[key], None
    default = {'kind': 'default', 'src': src, 'variant': variant}
    if page in CASKETS:
        if variant not in CASKET_TABLES:
            return None, 'casket table "%s" (only for caskets opened there)' % variant, None
        return ('loot', CASKETS[page][0]), default, 'casket'
    for key in (src, page):
        if key in PATTERN_SOURCES:
            return ('pattern', key), default, None
    if page in LAIR_CHESTS:
        return ('chest', page), default, None
    for key in (src, page):
        if key in LOOT_EVENTS:
            return ('loot', LOOT_EVENTS[key]), default, None
    m = SHADE_CHEST.match(page)
    if m:
        return ('loot', '%s key %s' % (m.group(1), m.group(2))), default, None
    if drop_type == 'combat':
        if qual in NO_REGION_QUALIFIERS:
            return ('npc', base), {'kind': 'location', 'src': src, 'variant': variant, 'regions': None,
                                   'why': NO_REGION_QUALIFIERS[qual], 'where': qual}, None
        if qual and qual not in NON_LOCATION_QUALIFIERS:
            regions, why = location_regions(page, variant, base)
            return ('npc', base), {'kind': 'location', 'src': src, 'variant': variant, 'regions': regions,
                                   'why': why, 'where': qual}, None
        if variant in LOCATION_VARIANTS:
            regions, why = location_regions(page, variant, base)
            return ('npc', base), {'kind': 'location', 'src': src, 'variant': variant, 'regions': regions,
                                   'why': why, 'where': variant}, None
        return ('npc', base), default, None
    if drop_type == 'thieving' and not re.search(r'chest|coffin|stall|crate|counter', page, re.I):
        # Pickpockets are reported by the Loot Tracker under the NPC's name
        return ('loot', base), default, None
    return None, 'no RuneLite event for "%s" (%s)' % (page, drop_type or 'unknown type'), None


def casket_per_open(p, page, item):
    """Per-draw rarity -> chance per opened casket, averaged over the tier's equally likely draw counts."""
    if item in PER_CASKET_ITEMS:
        return p
    lo, hi = CASKETS[page][1:]
    return sum(1 - (1 - p) ** n for n in range(lo, hi + 1)) / (hi - lo + 1)


def table_probability(rows):
    """Chance of the item from one wiki table (one "Dropped from"). Several rows of the same table are
    quantity variants of one roll (exclusive), so they add up; rows with several rolls are combined."""
    per_rolls = defaultdict(float)
    for row in rows:
        p, rolls = row[0], row[1]
        group = row[2] if len(row) > 2 else None
        per_rolls[(rolls or 1, group)] += p
    none = 1.0
    for (rolls, _group), p in per_rolls.items():
        none *= (1 - min(1.0, p)) ** rolls
    return 1 - none


# Rows of one source that come from a separately rolled table (the wiki's "Secondary"/"Supplies" sections),
# recognised by their quantity: they combine as 1 - (1 - a)(1 - b), not a + b.
# Araxxor: Araxyte venom sac 1/16 (x1) under Supplies, a separate roll from the 5/115 and 2/115 (x6, x12) under Other.
# Revenants: Revenant cave teleport 1/23 (x1) under Secondary, separate from 1/19.9 (x1-5) under Other.
SEPARATE_ROLL_ROWS = {
    ('Araxyte venom sac', 'Araxxor'): {'1'},
}
for _rev in ('Revenant imp', 'Revenant goblin', 'Revenant pyrefiend', 'Revenant hobgoblin', 'Revenant cyclops',
             'Revenant hellhound', 'Revenant demon', 'Revenant ork', 'Revenant dark beast', 'Revenant knight',
             'Revenant dragon', 'Revenant maledictus'):
    SEPARATE_ROLL_ROWS[('Revenant cave teleport', _rev)] = {'1'}


# ---------------------------------------------------------------------------------------------------------------
# Hand-researched sources
# ---------------------------------------------------------------------------------------------------------------

covered = set()  # items the hand-researched sources already roll for (except the ones being replaced)
covered_by = defaultdict(set)  # item -> lower-case names of the researched sources/NPCs that roll it
for s in researched['sources']:
    if s['id'] in REPLACE_TRIGGERS:
        s['triggers'] = []
        s['note'] = ((s.get('note') or '') + ' Rolls come from the Loot Tracker reward events, one per reward.').strip()
    s['category'] = RESEARCHED_CATEGORY.get(s['id'], SECTION_CATEGORY.get(s['name'], s.get('category', 'Other')))
    for t in s['triggers']:
        covered.update(t['rolls'])
        for item in t['rolls']:
            covered_by[item].update(n.lower() for n in (s['name'], t.get('npc'), t.get('label')) if n)

sources = {s['id']: s for s in researched['sources']}
order = [s['id'] for s in researched['sources']]
untracked = defaultdict(set)        # reason -> items
_run_path = os.path.join(os.path.dirname(os.path.abspath(out_path)), 'run_sources.json')
RUN_SOURCE_ITEMS = {}
if os.path.exists(_run_path):
    for _s in json.load(open(_run_path, encoding='utf-8'))['sources']:
        RUN_SOURCE_ITEMS[_s['name']] = set(_s['items'])
excluded_sections = {}              # section -> (reason, items)
variant_stats = Counter()
variant_dropped = defaultdict(set)  # reason -> "item (source)"

tracked_sections = []
for section, data in sections.items():
    if section in SKIP_SECTIONS:
        continue
    if section in EXCLUDED_SECTIONS:
        # Sections whose chances come from the run are computed by the plugin (run_sources.json, RunRewards.java):
        # only the items it doesn't roll are reported here
        run_items = RUN_SOURCE_ITEMS.get(section)
        if run_items is not None:
            rest = [i for i in data['items'] if i not in run_items]
            if rest:
                excluded_sections[section] = ('tracked per run in run_sources.json; not luck-based or not modelled: '
                                              'guaranteed rewards, cosmetics, commons', rest)
            continue
        excluded_sections[section] = (EXCLUDED_SECTIONS[section], data['items'])
        continue
    tracked_sections.append(section)
section_items = {s: sections[s]['items'] for s in tracked_sections}

# ---------------------------------------------------------------------------------------------------------------
# Wiki rows -> per item, per trigger, per table probabilities
# ---------------------------------------------------------------------------------------------------------------

# trigger -> item -> table src -> {'table':..., 'rows': [(p, rolls)], 'casket': page or None}
found = defaultdict(lambda: defaultdict(dict))
canonical_name = {}  # (kind, lower-case name) -> first spelling seen
all_items = list(dict.fromkeys(i for s in tracked_sections for i in section_items[s]))
item_reasons = defaultdict(list)
# Researched (superior) items that ordinary monsters drop too: wiki Dust devil (Dust battlestaff 1/4,000), Waterfiend
# (Mist battlestaff 1/3,000). Only the rows of the researched monsters themselves are skipped.
ALSO_FROM_OTHER_MONSTERS = {'Dust battlestaff', 'Mist battlestaff'}
boss_clue_items = {i for s in tracked_sections if sections[s]['tab'] in ('Bosses', 'Clues') for i in section_items[s]}
for item in all_items:
    # Items the researched sources roll are not generated again, so one activity never rolls twice. Boss and
    # clue items (e.g. Uncut onyx from Zalcano and from Zulrah) only skip the wiki rows of the same activity.
    if item in covered and item not in boss_clue_items and item not in ALSO_FROM_OTHER_MONSTERS:
        continue
    seen_rows = set()
    for row in cache.get(ITEM_ALIASES.get(item, item), []):
        # A combat table listed once per NPC version (e.g. the three Skeleton (Tarn's Lair) levels, the two Iorwerth
        # Warrior versions) repeats the same row; a kill is of one version, so the row counts once.
        ident = (row.get('Dropped from'), row.get('Rarity'), row.get('Drop Quantity'), row.get('Rolls'))
        if row.get('Drop type') == 'combat':
            if ident in seen_rows:
                variant_stats['duplicate combat rows (same table, rate and quantity) counted once'] += 1
                continue
            seen_rows.add(ident)
        if (item, row.get('Dropped from'), str(row.get('Drop Quantity'))) in EXCLUDED_ROWS:
            continue
        if 'port reward bag#port ' in (row.get('Dropped from') or '').lower():
            # Rewards of one port's bags only: the Loot Tracker names every port's bags the same ("(port)" stripped)
            continue
        p, why = parse_rarity(row.get('Rarity'))
        if p is None:
            item_reasons[item].append(why)
            continue
        trigger, table, extra = classify(row)
        if trigger is None:
            item_reasons[item].append(table)
            continue
        # NPC names are matched case-insensitively by the plugin: "Moss giant" and "Moss Giant (Iorwerth Dungeon)"
        # must be one trigger, or a kill would roll both the default and the location table
        trigger = (trigger[0], canonical_name.setdefault((trigger[0], trigger[1].lower()), trigger[1]))
        if item in ITEM_ONLY_IN and trigger[0] == 'npc' and table['kind'] == 'default':
            place, regions, exempt = ITEM_ONLY_IN[item]
            if trigger[1] not in exempt:
                table = {'kind': 'location', 'src': table['src'], 'variant': table['variant'],
                         'regions': list(regions), 'why': None, 'where': place}
                variant_stats['rows gated to the only place the item drops (ITEM_ONLY_IN)'] += 1
        elif item in ITEM_ONLY_IN and trigger[0] == 'npc' and table['kind'] == 'location' and table.get('regions'):
            # A location table still only drops the item in that place (wiki Ecumenical key: not the God Wars
            # Dungeon's goblins, only the Wilderness one's)
            place, regions, exempt = ITEM_ONLY_IN[item]
            if trigger[1] not in exempt:
                # A table for several places (the God Wars Dungeons' goblins) drops it only in that place
                kept = sorted(set(table['regions']) & set(regions)) or sorted(regions)
                table = dict(table, regions=kept)
        if item in covered and (trigger[1].lower() in covered_by[item] or
                                (trigger[0] == 'pattern' and PATTERN_SOURCES[trigger[1]][1].lower() in covered_by[item])):
            continue
        try:
            rolls = max(1.0, float(row.get('Rolls') or 1))
        except (TypeError, ValueError):
            rolls = 1
        entry = found[trigger][item].setdefault(table['src'], {'table': table, 'rows': [], 'casket': None})
        _sep = SEPARATE_ROLL_ROWS.get((item, split_source(table['src'])[0]))
        _qty = str(row.get('Drop Quantity') or '').replace('–', '-').strip()
        entry['rows'].append((p, rolls, 'separate' if _sep and _qty in _sep else None))
        if extra == 'casket':
            entry['casket'] = split_source(table['src'])[0]

# Resolve tables: default tables keep their rate everywhere; items that only drop from location tables get a
# region-gated trigger per location.
# final trigger key: (kind, name, regions tuple or ()) -> item -> (p, table)
resolved = defaultdict(dict)
location_label = {}
chest_items = {}  # npc trigger key -> (lair chest page, items with a chest roll)
for trigger, per_item in found.items():
    for item, tables in per_item.items():
        for t in tables.values():
            p = table_probability(t['rows'])
            if t['casket']:
                p = casket_per_open(p, t['casket'], item)
            t['p'] = p
        _d = [t for t in tables.values() if t['table']['kind'] == 'default']
        _rank = {v: i for i, v in enumerate(PREFERRED_VARIANTS)}
        _ref = [sorted(_d, key=lambda t: (_rank.get(t['table']['variant'], len(_rank)), t['p']))[0]] if _d else list(tables.values())
        if all(t['p'] >= GUARANTEED for t in _ref):
            # Always dropped by this source: nothing to be dry on (e.g. Skotizo's ancient shard)
            item_reasons[item].append('guaranteed')
            continue
        defaults = [t for t in tables.values() if t['table']['kind'] == 'default']
        locs = [t for t in tables.values() if t['table']['kind'] == 'location']
        if defaults:
            rank = {v: i for i, v in enumerate(PREFERRED_VARIANTS)}
            pick = lambda ts: sorted(ts, key=lambda t: (rank.get(t['table']['variant'], len(rank)), t['p']))[0]
            chests = [t for t in defaults if t['table'].get('chest')]
            kills = [t for t in defaults if not t['table'].get('chest')]
            best = pick(kills or chests)
            p_item = best['p']
            if kills and chests:
                # Separate kill roll and chest roll per kill (e.g. Giant key from Obor 1/16 and from his chest 1/16)
                p_item = 1 - (1 - best['p']) * (1 - pick(chests)['p'])
                variant_stats['kill + lair chest rolls combined'] += 1
            if chests:
                chest_items.setdefault((trigger[0], trigger[1], ()), (chests[0]['table']['chest'], set()))[1].add(item)
            resolved[(trigger[0], trigger[1], ())][item] = (p_item, best['table'])
            # A location table with a different rate gets its own region trigger holding the full rate there. The
            # plugin lets a matching region trigger replace the ungated trigger's roll for the same item, so the
            # two never add up (e.g. Mossy key 1/120 in the Iorwerth Dungeon, 1/150 elsewhere).
            for t in locs:
                if t['table']['regions'] is None or abs(t['p'] - best['p']) <= 0.01 * best['p']:
                    variant_stats['location rows ignored: item also on the default table'] += len(t['rows'])
                    continue
                variant_stats['location rows with their own rate inside their regions'] += len(t['rows'])
                key = (trigger[0], trigger[1], tuple(t['table']['regions']))
                location_label[key] = '%s (%s)' % (trigger[1], t['table']['where'])
                old = resolved[key].get(item)
                if old is None or t['p'] < old[0]:
                    resolved[key][item] = (t['p'], t['table'])
            continue
        for t in locs:
            n = len(t['rows'])
            if t['table']['regions'] is None:
                variant_stats['location rows dropped: no reliable regions'] += n
                variant_dropped[t['table']['why']].add('%s (%s)' % (item, t['table']['src']))
                item_reasons[item].insert(0, 'only drops from a location-specific table that could not be limited '
                                             'to map regions (see below)')
                continue
            variant_stats['location rows turned into region triggers'] += n
            key = (trigger[0], trigger[1], tuple(t['table']['regions']))
            location_label[key] = '%s (%s)' % (trigger[1], t['table']['where'])
            old = resolved[key].get(item)
            if old is None or t['p'] < old[0]:
                resolved[key][item] = (t['p'], t['table'])

generated_items = {item for per_item in resolved.values() for item in per_item}
RUN_ITEMS = set().union(*RUN_SOURCE_ITEMS.values()) if RUN_SOURCE_ITEMS else set()
for item in all_items:
    # Items rolled by a run model (run_sources.json) are tracked even when their section isn't a run section
    if item in covered or item in generated_items or item in RUN_ITEMS:
        continue
    if item in ITEM_REASONS:
        untracked[ITEM_REASONS[item]].add(item)
    elif not cache.get(ITEM_ALIASES.get(item, item)):
        untracked['not a drop: bought, guaranteed or a reward with no drop table on the wiki'].add(item)
    else:
        untracked[sorted(set(item_reasons[item]) or {'no usable source'})[0]].add(item)

# ---------------------------------------------------------------------------------------------------------------
# Assign each (trigger, item) to one collection log section
# ---------------------------------------------------------------------------------------------------------------
section_rank = {s: i for i, s in enumerate(tracked_sections)}
item_sections = defaultdict(list)
for s in tracked_sections:
    for i in section_items[s]:
        item_sections[i].append(s)

per_section = defaultdict(lambda: defaultdict(dict))  # section -> trigger key -> item -> (p, table)
for key, per_item in resolved.items():
    score = Counter(s for item in per_item for s in item_sections[item])
    for item, value in per_item.items():
        best = sorted(item_sections[item], key=lambda s: (-score[s], section_rank[s]))[0]
        per_section[best][key][item] = value


def casket_note(event, items):
    page = next(k for k, v in CASKETS.items() if v[0] == event)
    lo, hi = CASKETS[page][1:]
    note = ('One roll per opened casket (Loot Tracker event, amount = caskets). The wiki lists rarities per draw '
            '("The listed rarities are per roll"); a %s casket gives %d-%d draws (average %g), so the chance per '
            'casket is 1 - (1 - p)^n averaged over n = %d..%d.' % (page.split('(')[1].rstrip(')'), lo, hi,
                                                                   (lo + hi) / 2, lo, hi))
    if any(i in PER_CASKET_ITEMS for i in items):
        note += ' Bloodhound is a separate per-casket roll (wiki Tertiary table) and is not converted.'
    if event in ('Clue Scroll (Elite)', 'Clue Scroll (Master)'):
        note += (' Mimic bonus loot is rolled per Mimic kill instead (only with Mimics enabled): the Ring of 3rd Age '
                 'and the 3rd age pieces.')
    return note


def make_trigger(key, rolls):
    kind, name, regions = key
    notes = ['Rates from the OSRS Wiki drop tables.']
    verified = True
    if kind == 'pattern':
        pattern, label, verified, pnote = PATTERN_SOURCES[name]
        t = {'pattern': pattern, 'label': label}
        notes.append(pnote)
    elif kind == 'chest':
        chest = LAIR_CHESTS[name]
        t = {'menuOption': 'Open', 'menuTarget': 'Chest', 'objectIds': chest['objectIds'],
             'consumes': chest['consumes'], 'label': chest['label']}
        verified = False
        notes.append('One roll per chest opening: an Open click on the chest (object %s) confirmed by the %s leaving '
                     'the inventory within a few ticks. The wiki: the chest "can be opened with a %s after '
                     'defeating" the boss, "once per kill".' % (chest['objectIds'][0], chest['consumes'],
                                                               chest['consumes'].lower()))
    elif kind == 'loot':
        t = {'loot': name, 'label': name}
        verified = name not in UNVERIFIED_LOOT
        if name.startswith('Clue Scroll ('):
            notes.append(casket_note(name, rolls))
        elif name == 'Lunar Chest':
            notes.append('Moons of Peril reward chest (LootTrackerPlugin: InterfaceID.PMOON_REWARD).')
        if name in LOOT_NOTES:
            notes.append(LOOT_NOTES[name])
    else:
        t = {'npc': name, 'label': location_label.get(key, name)}
        if regions:
            t['regions'] = list(regions)
            srcs = sorted({v[1]['src'] for v in rolls.values()})
            notes.append('Location-specific drop table (%s): only counts kills while the player is in these map '
                         'regions, from the wiki spawn coordinates (LocLine map data) of that table, padded by %d '
                         'tiles.' % (', '.join(srcs), REGION_MARGIN))
        if key in chest_items and chest_items[key][1] & set(rolls):
            notes.append(CHEST_NOTE % chest_items[key][0])
        if name in SHARED_LOOT:
            notes.append(SHARED_LOOT[name])
        if name in NPC_NOTES:
            notes.append(NPC_NOTES[name])
    if kind == 'loot':
        rolls = {i: r for i, r in rolls.items() if i not in LOOT_EXCLUDED_ITEMS.get(name, ())}
        if name in LOOT_ONE_ROLL_PER_EVENT:
            t['onePerEvent'] = True
    t['rolls'] = {item: {'oneIn': round(1 / p, 2)} for item, (p, _) in sorted(rolls.items())}
    t['verified'] = verified
    t['note'] = ' '.join(notes)
    return t


def trigger_sort_key(key):
    kind, name, regions = key
    return ({'pattern': 0, 'loot': 1, 'npc': 2, 'chest': 3}[kind], name, regions)


tracked_items = generated_items | covered
for section in tracked_sections:
    sid = slug(section)
    src = sources.get(sid)
    keys = per_section.get(section, {})
    listed = [i for i in section_items[section] if i in tracked_items]
    if src is None:
        if not listed:
            continue
        src = {'id': sid, 'name': section, 'items': [], 'triggers': [],
               'note': 'Generated from the OSRS Wiki drop database.'}
        sources[sid] = src
        order.append(sid)
    src['category'] = SECTION_CATEGORY.get(section, TAB_CATEGORY[sections[section]['tab']])
    for item in listed:
        if item not in src['items']:
            src['items'].append(item)
    for key in sorted(keys, key=trigger_sort_key):
        for item in keys[key]:
            if item not in src['items']:
                src['items'].append(item)
        src['triggers'].append(make_trigger(key, keys[key]))

# Default labels for anything hand-written without one (pattern triggers must have one: validate.py checks)
for s in sources.values():
    for t in s['triggers']:
        if 'label' not in t:
            if 'npc' in t:
                t['label'] = t['npc']
            elif 'loot' in t:
                t['label'] = t['loot']
            elif 'menuOption' in t:
                t['label'] = t['menuTarget']

# Loot Tracker events whose amount counts items used, not openings
AMOUNT_PER_ROLL = {'Vale offerings': 100}  # wiki: rummaging consumes 100 offerings per roll (500 for hasty, 5 rolls)
for _src in sources.values():
    for _t in _src['triggers']:
        if _t.get('loot') in AMOUNT_PER_ROLL:
            _t['amountPerRoll'] = AMOUNT_PER_ROLL[_t['loot']]
            _t['note'] = (_t.get('note') or '') + ' One roll per 100 offerings (Rummage uses 100, Hasty-rummage 500 for 5 rolls).'

# Group bosses whose uniques scale with the player's share of the damage (wiki: Nex "1/43 x contribution",
# The Nightmare uniques by damage, The Hueycoatl "1/18 x contribution" and Huberte, Royal Titans crowns and
# prayer scrolls linear in damage %). The plugin measures the share from its own and all hitsplats on the boss.
CONTRIBUTION_ITEMS = {
    # wiki Nex: the Nexling's "individual chance [is] affected by their contribution" (Mod Ash)
    'Nex': ['Ancient hilt', 'Nihil horn', 'Torva full helm (damaged)', 'Torva platebody (damaged)',
            'Torva platelegs (damaged)', 'Zaryte vambraces', 'Nexling'],
    'The Nightmare': ['Nightmare staff', "Inquisitor's great helm", "Inquisitor's hauberk", "Inquisitor's plateskirt",
                      "Inquisitor's mace", 'Eldritch orb', 'Harmonised orb', 'Volatile orb'],
    'The Hueycoatl': ['Dragon hunter wand', 'Tome of Earth (empty)', 'Hueycoatl hide', 'Huberte'],
    'Branda the Fire Queen': ['Fire element staff crown', 'Mystic vigour prayer scroll'],
    'Eldric the Ice King': ['Ice element staff crown', 'Deadeye prayer scroll'],
    # wiki Callisto / Vet'ion / Venenatis: drops "including uniques, will be split proportionally based on damage",
    # and the pet "scales based on contribution"
    'Callisto': ['Callisto cub', 'Claws of Callisto', 'Dragon 2h sword', 'Dragon pickaxe', 'Tyrannical ring',
                 'Voidwaker hilt'],
    "Vet'ion": ['Dragon 2h sword', 'Dragon pickaxe', 'Ring of the gods', "Skull of Vet'ion", "Vet'ion Jr.",
                'Voidwaker blade'],
    'Venenatis': ['Dragon 2h sword', 'Dragon pickaxe', 'Fangs of Venenatis', 'Treasonous ring',
                  'Venenatis spiderling', 'Voidwaker gem'],
    # wiki Yama: the unique roll and the dossier "scale with contribution"
    'Yama': ['Soulflame horn', 'Oathplate helm', 'Oathplate chest', 'Oathplate legs', 'Dossier'],
    # wiki Scurrius: the pet is only rolled for the player who did the most damage
    'Scurrius': ['Scurry'],
}
for _src in sources.values():
    for _t in _src['triggers']:
        _items = [i for i in CONTRIBUTION_ITEMS.get(_t.get('npc'), []) if i in _t['rolls']]
        if _items:
            _t['contributionItems'] = _items
            _t['note'] = (_t.get('note') or '') + (' Rates shown are for doing all the damage: %s scale with your '
                                                   'share of the damage on the boss.' % ', '.join(_items))

# wiki Yama: "Minimum contribution: 15%"; below it the junk table is rolled "instead of all the others" (Yami too)
for _src in sources.values():
    for _t in _src['triggers']:
        if _t.get('npc') == 'Yama':
            _t['minContribution'] = 0.15

# wiki Little Nightmare: 1/800 solo, 1/1,600 duo ... 1/4,000 from 5 players up: by team size, not damage
for _src in sources.values():
    for _t in _src['triggers']:
        if _t.get('npc') == 'The Nightmare' and 'Little Nightmare' in _t['rolls']:
            _t['teamSizeOneIn'] = {'Little Nightmare': 800}
            _t['contributionMaxOneIn'] = {'Little Nightmare': 4000}
            _t['note'] = (_t.get('note') or '') + (' Little Nightmare: 1 in 800 per player at the start of the fight, '
                                                   'at most 1 in 4,000.')

# Desert Treasure II quartz: "drop rate scales from 1/200 to 1/50 as the player's kill count increases, where the
# best rate is reached at 300 kill count", until the first one (wiki The Leviathan, The Whisperer, Vardorvis, Duke
# Sucellus)
BAD_LUCK_PROTECTION = {
    'The Leviathan': {'Smoke quartz': {'bestOneIn': 50, 'killCount': 300}},
    'The Whisperer': {'Shadow quartz': {'bestOneIn': 50, 'killCount': 300}},
    'Vardorvis': {'Blood quartz': {'bestOneIn': 50, 'killCount': 300}},
    'Duke Sucellus': {'Ice quartz': {'bestOneIn': 50, 'killCount': 300}},
}
for _src in sources.values():
    for _t in _src['triggers']:
        _blp = {i: b for i, b in BAD_LUCK_PROTECTION.get(_t.get('npc'), {}).items() if i in _t['rolls']}
        if _blp:
            _t['badLuckProtection'] = _blp
            _t['note'] = (_t.get('note') or '') + (' %s rises from this rate to 1/50 at 300 kills until your first '
                                                   'one (bad-luck protection).' % ', '.join(_blp))

# Fixed-rate skilling pets that are also 15x as likely at 200m experience in their skill (wiki "Pet")
MAX_XP_PETS = {'Phoenix': 'FIREMAKING', 'Quetzin': 'HUNTER'}
for _src in sources.values():
    for _t in _src['triggers']:
        for _item, _skill in MAX_XP_PETS.items():
            if _item in _t['rolls'] and 'oneIn' in _t['rolls'][_item]:
                _t['rolls'][_item]['skill'] = _skill

# Items rolled when an intermediate item is used up, confirmed in-game by its chat message (pattern) plus the item
# leaving the inventory. Dragon full helm: 1/256 per Chewed bone laid to rest (wiki dropsline "Chewed bones");
# the bones themselves drop from Mithril dragons (3/128). The direct 1/32,768 kill drop stays on the npc trigger.
CONSUMED_ITEM_TRIGGERS = [
    {'section': 'miscellaneous', 'label': 'Chewed bones', 'pattern': '^Total spirits laid to rest: [\\d,]+',
     'consumes': 'Chewed bones', 'source': 'Chewed bones',
     'note': ('One roll per Chewed bone laid to rest: the message (seen in-game) only counts when a Chewed bone '
              'leaves the inventory at the same time.')},
]
for spec in CONSUMED_ITEM_TRIGGERS:
    rolls = {}
    for item, rows in cache.items():
        for row in rows:
            if row.get('Dropped from', '').split('#')[0] == spec['source']:
                p, _ = parse_rarity(row.get('Rarity'))
                if p and item in sources[spec['section']]['items']:
                    rolls[item] = {'oneIn': round(1 / p, 2)}
    if rolls:
        sources[spec['section']]['triggers'].append({
            'pattern': spec['pattern'], 'consumes': spec['consumes'], 'label': spec['label'], 'rolls': rolls,
            'verified': True, 'note': 'Rates from the OSRS Wiki drop tables. ' + spec['note']})

# Inventory items that roll when opened: an "Open" click on the item, confirmed by the item leaving the inventory.
# Mystery box (random event reward): Stale baguette 1/256, Dragon spear, Shield left half (wiki dropsline).
OPENED_ITEM_TRIGGERS = [
    {'item': 'Mystery box', 'option': 'Open', 'prefer': 'Members'},
]
# Random event NPCs whose reward is one of several items: a Talk-to click, confirmed by receiving a reward.
# Sandwich lady: offers 1 of 7 foods; a baguette is stale 1/64 of the time, so 1/448 per event (wiki).
NPC_REWARD_TRIGGERS = [
    {'section': 'Random Events', 'npc': 'Sandwich lady', 'option': 'Talk-to',
     'rewards': ['Baguette', 'Triangle sandwich', 'Square sandwich', 'Chocolate bar', 'Kebab', 'Roll', 'Meat pie',
                 'Stale baguette'],
     'rolls': {'Stale baguette': 448},
     'note': ('One roll per Sandwich lady event: Talk-to on her, confirmed by one of her foods entering the inventory. '
              'Wiki: 1/7 she offers a baguette, 1/64 it is stale ("The baguette looks tougher than expected!").')},
]

for spec in OPENED_ITEM_TRIGGERS:
    per_sec = defaultdict(dict)
    for item, rows in cache.items():
        best = None
        for row in rows:
            page, _, variant = row.get('Dropped from', '').partition('#')
            if page != spec['item']:
                continue
            p, _ = parse_rarity(row.get('Rarity'))
            if p and (best is None or variant == spec['prefer']):
                best = p
        if best is None or not item_sections.get(item):
            continue
        section = sorted(item_sections[item], key=lambda s: section_rank[s])[0]
        per_sec[section][item] = best
    for section, rolls in per_sec.items():
        sid = slug(section)
        src = sources.get(sid)
        if src is None:
            src = {'id': sid, 'name': section, 'items': [], 'triggers': [],
                   'category': SECTION_CATEGORY.get(section, TAB_CATEGORY[sections[section]['tab']]),
                   'note': 'Generated from the OSRS Wiki drop database.'}
            sources[sid] = src
            order.append(sid)
        for item in rolls:
            if item not in src['items']:
                src['items'].append(item)
            for untracked_items in untracked.values():
                untracked_items.discard(item)
        src['triggers'].append({
            'menuOption': spec['option'], 'menuTarget': spec['item'], 'consumes': spec['item'], 'label': spec['item'],
            'rolls': {i: {'oneIn': round(1 / p, 2)} for i, p in sorted(rolls.items())}, 'verified': False,
            'note': ('Rates from the OSRS Wiki drop tables. One roll per %s opened: an "%s" click on the item, confirmed '
                     'by the item leaving the inventory.' % (spec['item'], spec['option']))})

for spec in NPC_REWARD_TRIGGERS:
    sid = slug(spec['section'])
    src = sources[sid]
    for item in spec['rolls']:
        if item not in src['items']:
            src['items'].append(item)
        for untracked_items in untracked.values():
            untracked_items.discard(item)
    src['triggers'].append({
        'menuOption': spec['option'], 'menuTarget': spec['npc'], 'gainsAny': spec['rewards'], 'label': spec['npc'],
        'rolls': {i: {'oneIn': n} for i, n in spec['rolls'].items()}, 'verified': False,
        'note': 'Rates from the OSRS Wiki. ' + spec['note']})

def row_rolls(row):
    try:
        return max(1.0, float(row.get('Rolls') or 1))
    except (TypeError, ValueError):
        return 1.0


def per_kill(p, n):
    """1 in this per kill, for a chance p per roll and n rolls"""
    return 1 / (1 - (1 - p) ** n)


# On-task rates: the wiki row behind each rate, matched by monster and rate
for src in sources.values():
    for t in src['triggers']:
        task = ON_TASK_ALT.get(t.get('npc'))
        if not task:
            continue
        on_task = {}
        for item, roll in t['rolls'].items():
            if item in RARE_DROP_TABLE_ITEMS:
                continue
            for row in cache.get(ITEM_ALIASES.get(item, item), []):
                src_name = row.get('Dropped from') or ''
                # A location table's own page (e.g. "Moss Giant (Iorwerth Dungeon)") for its region trigger
                own_page = src_name.lower() == str(t.get('label', '')).lower()
                if (split_source(src_name)[0] != t['npc'] and not own_page) or not row.get('Alt Rarity'):
                    continue
                p, _ = parse_rarity(row.get('Rarity'))
                alt, _ = parse_rarity(row.get('Alt Rarity'))
                n = row_rolls(row)
                if p and alt and abs(per_kill(p, n) - roll['oneIn']) < 0.01 * roll['oneIn']:
                    on_task[item] = {'oneIn': round(per_kill(alt, n), 2)}
                    break
        if on_task:
            t['slayerTask'] = task
            t['onTaskRolls'] = on_task
            t['note'] = (t.get('note', '') + ' On a %s Slayer task the wiki\'s on-task rates are used.' % task).strip()

# wiki Giant key: "For hill giants located in the Wilderness, the drop rate is doubled to 1/64"; wiki Mossy key: "1/100
# from Wilderness moss giants", 1/75 on task ("Boosts to the drop rate do not stack")
WILDERNESS_KEY_RATES = {'Hill Giant': ('Giant key', 64, None), 'Moss giant': ('Mossy key', 100, 75)}


def in_wilderness(x, y):
    return 2944 <= x < 3392 and (3520 <= y < 3968 or 9920 <= y < 10368)


for npc, (item, one_in, task_one_in) in WILDERNESS_KEY_RATES.items():
    coords = [(x, y) for l in locations.get(npc, []) for x, y in l['coords'] if in_wilderness(x, y)]
    regions = sorted(regions_of_loclines([{'coords': coords}]))
    for src in sources.values():
        base = [t for t in src['triggers'] if t.get('npc') == npc and not t.get('regions') and item in t['rolls']]
        if not base or not regions:
            continue
        wild = {'npc': npc, 'label': npc + ' (Wilderness)', 'regions': regions,
                'rolls': {item: {'oneIn': one_in}}, 'verified': False,
                'note': 'Rates from the OSRS Wiki (%s): the Wilderness rate, in the regions of the wiki spawns there.'
                        % item}
        if task_one_in and base[0].get('slayerTask'):
            wild['slayerTask'] = base[0]['slayerTask']
            wild['onTaskRolls'] = {item: {'oneIn': task_one_in}}
        src['triggers'].append(wild)
        break

# Achievement diary rewards that raise a drop rate (the wiki's Alt Rarity / "#Diary" rows): varbit, rates
DIARY_RATES = [
    # wiki Xeric's talisman: 1/125 from lizardmen with the easy Kourend & Kebos diary (KOUREND_DIARY_EASY_COMPLETE)
    ({'Lizardman', 'Lizardman brute', 'Lizardman shaman'}, 7925, {"Xeric's talisman (inert)": 125}),
    # wiki Teleport anchoring scroll: 1/20,000 from zombie pirates with the medium Wilderness diary
    # (WILDERNESS_DIARY_MEDIUM_COMPLETE)
    ({'Zombie pirate'}, 4467, {'Teleport anchoring scroll': 20000}),
]
# Items that only roll with a diary: wiki Chompy chick, "can only be obtained by players who have completed the elite
# Western Provinces diary" (WESTERN_DIARY_ELITE_COMPLETE)
DIARY_ONLY = [({'Chompy bird'}, 4474, ['Chompy chick'])]
for src in sources.values():
    for t in src['triggers']:
        for npcs, varbit, rates in DIARY_RATES:
            if t.get('npc') in npcs:
                rolls = {i: {'oneIn': n} for i, n in rates.items() if i in t['rolls']}
                if rolls:
                    t['varbitRolls'] = {'varbit': varbit, 'rolls': rolls}
                    t['note'] = (t.get('note', '') + ' With the achievement diary reward: %s.' % ', '.join(
                        '%s 1/%s' % (i, '{:,}'.format(n)) for i, n in rates.items())).strip()

for src in sources.values():
    for t in src['triggers']:
        for npcs, varbit, items in DIARY_ONLY:
            if t.get('npc') in npcs:
                rolls = {i: dict(t['rolls'][i]) for i in items if i in t['rolls']}
                if rolls:
                    t['varbitRolls'] = {'varbit': varbit, 'only': True, 'rolls': rolls}
                    t['note'] = (t.get('note', '') + ' %s only rolls with the elite Western Provinces diary.'
                                 % ', '.join(rolls)).strip()

# Rare drop table: with a ring of wealth worn, the wiki's Alt Rarity (the ring removes the mega-rare table's empty slots)
for src in sources.values():
    for t in src['triggers']:
        if not t.get('npc'):
            continue
        ring = {}
        for item in sorted(RARE_DROP_TABLE_ITEMS & set(t['rolls'])):
            roll = t['rolls'][item]
            if not roll.get('oneIn'):
                continue
            # The dropper's rows: by NPC, or a location table's own page ("Skeleton (Shayzien Crypts)")
            rows = []
            for row in cache.get(item, []):
                src_name = row.get('Dropped from') or ''
                if split_source(src_name)[0] == t['npc'] or src_name.lower() == str(t.get('label', '')).lower():
                    p, _ = parse_rarity(row.get('Rarity'))
                    if p:
                        alt, _ = parse_rarity(row.get('Alt Rarity')) if row.get('Alt Rarity') else (None, None)
                        rows.append((p, alt, row_rolls(row)))
            if not any(alt for _, alt, _ in rows):
                continue
            # One row (Zulrah: two rolls of it) or several combined (Brutal black dragon: its own table and the rare
            # drop table's): the chance per kill, like the base rate; the ring changes the rows that have a ring rate
            candidates = [[r] for r in rows if r[1]] + [rows]
            for chosen in candidates:
                base = 1 - math.prod((1 - p) ** n for p, _, n in chosen)
                if abs(1 / base - roll['oneIn']) < 0.01 * roll['oneIn']:
                    with_ring = 1 - math.prod((1 - (alt or p)) ** n for p, alt, n in chosen)
                    ring[item] = {'oneIn': round(1 / with_ring, 2)}
                    break
        if ring:
            t['ringOfWealthRolls'] = ring

# wiki Chest (moon key): its huasca seeds and sunfire splinters don't fill the collection log slot, so not rolls
for src in sources.values():
    for t in src['triggers']:
        if t.get('loot') == 'Chest (Moon key)':
            for item in ('Huasca seed', 'Sunfire splinters'):
                t['rolls'].pop(item, None)
    src['triggers'] = [t for t in src['triggers'] if t['rolls'] or t.get('loot') != 'Chest (Moon key)']

# wiki Lunar Chest: the standard table (Atlatl darts 5/30) isn't rolled when a unique is hit (1/56 per Moon), and is
# rolled 1, 3 or 6 times for 1, 2 or 3 Moons defeated (varbits PMOON_BOSS_*_DEAD)
for src in sources.values():
    for t in src['triggers']:
        if t.get('loot') == 'Lunar Chest' and 'Atlatl dart' in t['rolls']:
            by_moons = [round(1 / ((55 / 56) ** n * (1 - (25 / 30) ** k)), 3) for n, k in ((1, 1), (2, 3), (3, 6))]
            t['rolls']['Atlatl dart'] = {'oneIn': by_moons[-1]}
            t['varbitCountRolls'] = {'varbits': [9858, 9859, 9860], 'oneIn': {'Atlatl dart': by_moons}}

# wiki TzRek-Jad / Jal-nib-rek: the pet is twice as likely on a TzTok-Jad task, 1/75 on a TzKal-Zuk task
for src in sources.values():
    for t in src['triggers']:
        for label, task, pet, one_in in (('Fight Caves', 'TzTok-Jad', 'TzRek-Jad', 100),
                                         ('Inferno', 'TzKal-Zuk', 'Jal-Nib-Rek', 75)):
            if t.get('label') == label and t.get('pattern') and pet in t['rolls']:
                t['slayerTask'] = task
                t['onTaskRolls'] = {pet: {'oneIn': one_in}}
                # Nearly all runs are done off task: past ones are imported at the base rate
                t['importOffTask'] = True

# Desert Treasure II: the unique table is 3/136 instead of 1/136 in the awakened fight (wiki Vardorvis and the others)
AWAKENED_ITEMS = {
    'Vardorvis': ['Ultor vestige', "Executioner's axe head"],
    'Duke Sucellus': ['Magus vestige', 'Eye of the Duke'],
    'The Leviathan': ['Venator vestige', "Leviathan's lure"],
    'The Whisperer': ['Bellator vestige', "Siren's staff"],
}
for src in sources.values():
    for t in src['triggers']:
        if t.get('npc') in AWAKENED_ITEMS:
            items = AWAKENED_ITEMS[t['npc']] + ['Chromium ingot', 'Virtus mask', 'Virtus robe top', 'Virtus robe bottom']
            t['awakenedItems'] = [i for i in items if i in t['rolls']]
            t['note'] = (t.get('note', '') + ' Awakened kills (from the kill count message) have 3 times the unique '
                         'table chance.').strip()

# Kills that give no loot: wiki Araxxor, "Destroy" rolls Nid at 1/1,500 instead of the loot (the plugin reports a
# Destroy click whose corpse goes without loot as this event); wiki Royal Titans, "Sacrifice" doubles the pet chance and
# says "You don't feel lucky during your sacrifice" when it misses
for src in sources.values():
    npcs = {t.get('npc') for t in src['triggers']}
    if 'Araxxor' in npcs and 'Nid' in src['items']:
        src['triggers'].append({'loot': 'Araxxor (Destroy)', 'label': 'Araxxor (Destroy)', 'rolls': {'Nid': {'oneIn': 1500}},
                                'verified': False, 'note': 'Rates from the OSRS Wiki (Araxxor). One roll per corpse '
                                'destroyed: a Destroy click on Araxxor whose corpse then goes without loot.'})
    if 'Branda the Fire Queen' in npcs and 'Bran' in src['items']:
        src['triggers'].append({'pattern': "^You don't feel lucky during your sacrifice", 'label': 'Royal Titans (Sacrifice)',
                                'rolls': {'Bran': {'oneIn': 1500}}, 'verified': False,
                                'note': 'Rates from the OSRS Wiki (Royal Titans). One roll per sacrifice that missed the '
                                'pet (a sacrifice that gives Bran shows the pet message instead).'})

# wiki Template:Revenants/Drops: on a revenants Slayer task the unique table is 5 times as likely (not on a ghosts
# task); skulled it is 1/0.55 as likely, the artefacts too (1/(A*22) instead of 1/(A*40)), but the emblem's weight
# drops from 6 to 1 (1/(A*22) instead of 1/(A*40/6)). The Revenant maledictus gives its top damager two rolls on the
# revenant dragon's table (wiki Revenant maledictus).
REVENANT_UNIQUES = ['Amulet of avarice', "Craw's bow (u)", "Thammaron's sceptre (u)", "Viggora's chainmace (u)"]
REVENANT_ARTEFACTS = ['Ancient totem', 'Ancient crystal', 'Ancient statuette', 'Ancient medallion', 'Ancient effigy',
                      'Ancient relic']
if 'revenants' in sources:
    for t in sources['revenants']['triggers']:
        if not str(t.get('npc', '')).startswith('Revenant'):
            continue
        uniques = [i for i in REVENANT_UNIQUES if i in t['rolls']]
        factor = {i: 0.55 for i in uniques + [a for a in REVENANT_ARTEFACTS if a in t['rolls']]}
        if 'Ancient emblem' in t['rolls']:
            factor['Ancient emblem'] = 3.3
        if t['npc'] == 'Revenant maledictus':
            def combined(item, one_in):
                p1 = 1 / one_in
                miss = (1 - p1) ** 2
                if item in ('Ancient emblem', 'Ancient totem'):
                    # wiki: the top damager also "will obtain either an ancient totem or ancient emblem drop"; the
                    # split isn't given, so even (an estimate)
                    miss *= 0.5
                return 1 / (1 - miss)
            for item, roll in t['rolls'].items():
                base = roll['oneIn']
                roll['oneIn'] = round(combined(item, base), 4)
                if item in factor:
                    # The skull only changes the two table rolls, not the guaranteed emblem or totem
                    factor[item] = round(combined(item, base * factor[item]) / combined(item, base), 4)
        t['slayerTask'] = 'Revenants'
        t['onTaskRolls'] = {i: {'oneIn': round(t['rolls'][i]['oneIn'] * 0.2, 2)} for i in uniques}
        # Most revenant kills are done off task: imported and caught-up kills use the base rates
        t['importOffTask'] = True
        t['skulledFactor'] = factor
        t['note'] = (t.get('note', '') + ' On a revenants Slayer task the uniques are 5 times as likely; skulled, the '
                     'uniques and artefacts are 1/0.55 as likely and the emblem 3.3 times rarer (high-risk world skulls '
                     "don't count)." + (' Two table rolls per kill for the top damager.'
                                         if t['npc'] == 'Revenant maledictus' else '')).strip()

# Outfits given one piece per success (the wiki lists each piece at the set's chance): (pieces in order, set chance
# 1 in, any missing piece rather than the next in order, varbit that must be set)
PIECE_SETS = [
    # wiki Reward cart: "the piece the player has least of, ties are broken in this order: Garb, hood, robe, boots"
    (['Pyromancer garb', 'Pyromancer hood', 'Pyromancer robe', 'Pyromancer boots'], 150, False, None),
    # wiki Zealot's robes: "a 1/128 chance of giving a piece ... in the following order: boots, helm, robe bottom,
    # and robe top"
    (["Zealot's boots", "Zealot's helm", "Zealot's robe bottom", "Zealot's robe top"], 128, False, None),
    # wiki Defender: the cyclopes only drop the defender after the last one shown to Kamfreena, 1/50 (in order)
    (['Bronze defender', 'Iron defender', 'Steel defender', 'Black defender', 'Mithril defender',
      'Adamant defender', 'Rune defender'], 50, False, None, True),
    # wiki Guild hunter outfit: "1/50 ... received in order of headwear, top, legs, boots"
    (['Guild hunter headwear', 'Guild hunter top', 'Guild hunter legs', 'Guild hunter boots'], 50, False, None),
    # wiki Fishing Trawler: "a 1/12 chance ... a piece of the angler's outfit they do not already own"
    (['Angler hat', 'Angler top', 'Angler waders', 'Angler boots'], 12, True, None),
    # wiki Lunar Chest: each Moon defeated gives a 1/56 chance at its own set, then 1/(pieces not obtained yet);
    # varbits PMOON_BOSS_BLOOD_DEAD, PMOON_BOSS_BLUE_DEAD, PMOON_BOSS_ECLIPSE_DEAD
    (['Blood Moon helm', 'Blood Moon chestplate', 'Blood Moon tassets', 'Dual macuahuitl'], 56, True, 9858),
    (['Blue Moon helm', 'Blue Moon chestplate', 'Blue Moon tassets', 'Blue Moon spear'], 56, True, 9859),
    (['Eclipse Moon helm', 'Eclipse Moon chestplate', 'Eclipse Moon tassets', 'Eclipse atlatl'], 56, True, 9860),
    # None: each trigger's own rate is the set's chance (it differs per monster, and on task)
    # wiki Alchemical Hydra / Hydra: the ring pieces are "dropped in order" (eye, fang, heart)
    (["Hydra's eye", "Hydra's fang", "Hydra's heart"], None, False, None),
    # wiki Araxxor: "The rate to receive any halberd piece is 1/200. Players will not receive duplicate pieces until
    # each full set is obtained."
    (['Noxious point', 'Noxious blade', 'Noxious pommel'], 200, True, None),
    # wiki Unsired: 62/128 for a bludgeon piece, no duplicates until all three are owned
    (['Bludgeon claw', 'Bludgeon spine', 'Bludgeon axon'], None, True, None),
    # wiki Dark totem: the piece you have fewest of, ties base, middle, top (Skotizo and the Catacombs)
    (['Dark totem base', 'Dark totem middle', 'Dark totem top'], None, False, None),
]
for src in sources.values():
    for t in src['triggers']:
        sets = []
        for pieces, one_in, any_unowned, varbit, *rest in PIECE_SETS:
            if all(i in t.get('rolls', {}) for i in pieces):
                piece_set = {'items': pieces, 'oneIn': one_in or 0, 'anyUnowned': any_unowned}
                if rest and rest[0]:
                    piece_set['afterHighestOwned'] = True
                if varbit is not None:
                    piece_set['varbit'] = varbit
                sets.append(piece_set)
                if one_in is not None:
                    for i in pieces:
                        # The average per piece, for imports and the rate shown
                        t['rolls'][i] = {'oneIn': one_in * len(pieces)}
        if sets:
            t['pieceSets'] = sets
            t['note'] = (t.get('note', '') + ' Outfit pieces come one at a time: only the piece that can come next '
                         'rolls (from the collection log), at the set\'s chance.').strip()

# wiki Extra supply crate: "Receiving a dragon axe is possible", 1/10,000 per roll. The Loot Tracker names the crates
# (WINT_REWARD_BOX and WINT_REROLL_BOX) "Supply crate (Wintertodt)". A full Pyromancer set gives one crate of 5 rolls,
# counted as one.
if 'wintertodt' in sources:
    sources['wintertodt']['triggers'].append({
        'loot': 'Supply crate (Wintertodt)', 'label': 'Supply crate (Wintertodt)', 'rolls': {'Dragon axe': {'oneIn': 10000}},
        'verified': False, 'note': 'Rates from the OSRS Wiki (Extra supply crate). One roll per crate; the crate for '
        'a full Pyromancer set has 5 rolls and is counted as one.'})

for src in sources.values():
    for t in src['triggers']:
        if t.get('npc') in LOOT_NPC_NAME:
            t['label'] = t.get('label', t['npc'])
            t['npc'] = LOOT_NPC_NAME[t['npc']]

out = {'sources': [sources[i] for i in order if sources[i]['items']]}
json.dump(out, open(out_path, 'w', encoding='utf-8'), indent=1, ensure_ascii=False)

if missing_location_pages:
    pages_path = locations_path + '.pages.txt'
    with open(pages_path, 'w', encoding='utf-8') as f:
        f.write('\n'.join(sorted(missing_location_pages | set(locations))) + '\n')
    print('WARNING: %d NPC pages have no map data; run fetch_locations.py %s %s and run again'
          % (len(missing_location_pages), pages_path, locations_path))

# ---------------------------------------------------------------------------------------------------------------
# Report
# ---------------------------------------------------------------------------------------------------------------
with open(report_path, 'w', encoding='utf-8') as f:
    f.write('# Collection log items the plugin does not track\n\n')
    f.write('Generated by gen_all.py from the OSRS Wiki collection log and drop database. '
            'Do not edit by hand; see GENERATOR.md.\n\n')
    n_sections = sum(len(v[1]) for v in excluded_sections.values())
    n_items = len({i for v in untracked.values() for i in v})
    n_variant = len({x for v in variant_dropped.values() for x in v})
    f.write('Totals: %d sections excluded (%d items), %d items without a usable source, %d location-specific '
            'drops dropped.\n\n' % (len(excluded_sections), n_sections, n_items, n_variant))
    f.write('## Excluded sections\n\n')
    f.write('These collection log sections are skipped as a whole. Items that are also in a tracked section can '
            'still be tracked there from other sources.\n\n')
    for section, (reason, items) in excluded_sections.items():
        f.write('- **%s** (%d items): %s.\n' % (section, len(items), reason))
    f.write('\n## Items without a usable source\n\n')
    f.write('Items in tracked sections that no trigger rolls for, grouped by the first reason found.\n\n')
    for reason, items in sorted(untracked.items(), key=lambda kv: (-len(kv[1]), kv[0])):
        if not items:
            continue
        f.write('### %s (%d)\n\n%s\n\n' % (reason, len(items), ', '.join(sorted(items))))
    f.write('## Location-specific drops that were dropped\n\n')
    f.write('Drops that only come from a location variant of an NPC\'s drop table (e.g. `Jelly#Wilderness Slayer '
            'Cave`) become npc triggers limited to that location\'s map regions. These could not be limited '
            'reliably, so they are not counted at all.\n\n')
    for reason, rows in sorted(variant_dropped.items()):
        f.write('### %s (%d)\n\n%s\n\n' % (reason, len(rows), ', '.join(sorted(rows))))
    f.write('## Partly tracked\n\n')
    f.write('- Elite and master clue items: Mimic bonus loot is not counted (rolled per Mimic kill, only with '
            'Mimics enabled) except the Ring of 3rd Age and the 3rd age pieces, which are rolled per Mimic kill. The regular casket draws are counted.\n')
    f.write('- Fight Caves and Inferno: the pets are tracked per completion; the capes are guaranteed.\n')
    f.write('- Location-specific drops: their rate is used inside the location\'s regions (%d tables), replacing the '
            'default rate there. Where a location\'s table has the same item at the default table\'s rate, the row is '
            'not repeated (%d wiki rows).\n' % (variant_stats['location rows with their own rate inside their regions'],
                                                 variant_stats['location rows ignored: item also on the default table']))

n_triggers = sum(len(s['triggers']) for s in out['sources'])
print('sources', len(out['sources']), 'triggers', n_triggers,
      'items', len({i for s in out['sources'] for i in s['items']}))
print('variants:', dict(variant_stats))
print('untracked items', sum(len(v) for v in untracked.values()), 'excluded sections', len(excluded_sections))
