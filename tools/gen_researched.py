import json, re, sys
S=[]
def P(base, skill): return {"base": base, "skill": skill}
def O(n): return {"oneIn": round(n,2) if isinstance(n,float) else n}
def T(pattern, rolls, verified, note=None, rollsGroup=None):
    t={"pattern":pattern,"rolls":rolls,"verified":verified}
    if rollsGroup: t["rollsGroup"]=rollsGroup
    if note: t["note"]=note
    re.compile(pattern)
    return t
def src(id,name,cat,items,triggers,note=None):
    d={"id":id,"name":name,"category":cat,"items":items,"triggers":triggers}
    if note: d["note"]=note
    for t in triggers:
        for k in t["rolls"]: assert k in items,(id,k)
    S.append(d)

# ---------------- FISHING ----------------
H="Heron"; F="FISHING"
fish=[]
def fc(nouns, base, verified, note, extra=None, prefix=r"^You catch (?:a |an |some )?(?:raw |enormous )?"):
    r={H:P(base,F)}
    if extra: r.update(extra)
    fish.append(T(prefix+"(?:"+nouns+r")\b", r, verified, note))
fc("shrimps?|anchovies",870330,True,"Wiki: message changed 27 Nov 2024 to 'You catch some raw shrimps.' / 'some raw anchovies.'; old form also matched.")
fc("sardine|herring",1056000,True,"Wiki (Raw sardine/Raw herring pages): 'You catch a raw sardine.' / 'You catch a raw herring.'")
fc("mackerel|cod",1147827,True,"Big net fishing base. Wiki: 'You catch a raw mackerel.' / 'a raw cod.' Junk catches (casket, seaweed, boots, gloves, oyster) not counted - unknown whether they roll the pet.")
fc("bass",1147827,True,"Big net base. Wiki: normal 'You catch a raw bass.', big fish 'You catch an enormous bass!' (both are bass catches, both roll).",{"Big bass":O(1000)})
fc("trout|salmon",923616,True,"Wiki: 'You catch a raw trout' / 'You catch a raw salmon' (no period, [sic]). Excludes leaping trout/salmon because of the (?:raw )? prefix + noun position.")
fc("pike",305792,True,"'You catch a pike.' seen in Skilling-Loot plugin test mapping (plugin hub).")
fc("rainbow fish",137739,True,"'You catch a rainbow fish.' (Skilling-Loot plugin mapping).")
fc("tuna",257770,True,"Wiki: 'You catch a raw tuna.'")
fc("swordfish",257770,True,"Wiki: 'You catch a raw swordfish.'; big: 'You catch an enormous swordfish!'",{"Big swordfish":O(2500)})
fc("lobster",116129,True,"'You catch a lobster.' (Skilling-Loot mapping; RuneLite FishingPlugin test uses same shape).")
fc("cave eel",257770,True,"Wiki: 'You catch a raw cave eel.'")
fc("monkfish",138583,True,"'You catch a monkfish.' (Skilling-Loot mapping).")
fc("karambwan",170874,True,"'You catch a Karambwan!' (Skilling-Loot mapping). Word boundary stops it matching 'Karambwanji'.")
fc("leaping (?:trout|salmon|sturgeon)",1280862,True,"'You catch a leaping trout/salmon/sturgeon.' (Skilling-Loot mapping).")
fc("shark",82243,True,"Wiki + Skilling-Loot: 'You catch a shark!'; big: 'You catch an enormous shark!'. Shark lures reduce the heron chance 4-6x (not modelled).",{"Big shark":O(5000)})
fc("infernal eel",165000,True,"'You catch an infernal eel. It hardens as you handle it with your ice gloves.' (Skilling-Loot mapping).")
fc("anglerfish",78649,True,"'You catch an anglerfish.' (Skilling-Loot mapping; RuneLite FishingPlugin test 'You catch an Anglerfish.').")
fc("dark crab",149434,False,"Prefix verified (RuneLite FishingPlugin 'You catch (?:a|an|some) '); the noun 'dark crab' is inferred, not seen in a source.")
fc("sacred eel",99000,False,"Prefix verified; noun inferred.")
fc("guppy",820330,True,"'You catch a Raw guppy.' (Skilling-Loot mapping).")
fc("cavefish",300792,True,"'You catch a Raw cavefish.' (Skilling-Loot mapping).")
fc("tetra",257770,True,"'You catch a Raw tetra.' (Skilling-Loot mapping).")
fc("catfish",152120,True,"'You catch a Raw catfish.' (Skilling-Loot mapping).")
fish.append(T(r"^You catch [\d,]+ karambwanji", {H:P(443697,F)}, True, "RuneLite FishingPlugin regex 'You catch .* Karambwanji' + test 'You catch 15 Karambwanji.'. One roll per catch regardless of quantity (wiki)."))
fish.append(T(r"^You catch [\d,]+ minnows?", {H:P(977778,F)}, False, "Minnow catch message not found in any source; pattern is a guess. One roll per catch (wiki)."))
fish.append(T(r"^You catch (?:a |an |some )?(?:swordtip|jumbo) squid", {H:P(257770,F)}, False, "Sailing squid catch message not verified."))
fish.append(T(r"^You catch (?:a |an |some )?leechfin", {H:P(1847827,F)}, False, "Leechfin success message not verified (failure is 'The fish slips past your net!')."))
src("fishing","Fishing","Skilling",["Heron","Big shark","Big swordfish","Big bass"],fish,
 "Heron chance 1/(base - 25*Fishing level) per catch (wiki Heron 'Drop rate'). Patterns allow both the pre- and post-Nov-2024 wording ('You catch a tuna.' vs 'You catch a raw tuna.') and the 'enormous' big-fish wording, because a big fish replaces a normal catch and still rolls the pet. Rada's blessing/spirit-flake extra fish do not add rolls. Tempoross harpoonfish cannot give Heron.")

# ---------------- AERIAL ----------------
src("aerial_fishing","Aerial Fishing","Skilling",["Heron","Golden tench"],[
 T(r"^Your cormorant returns with its catch", {H:P(636833,F),"Golden tench":O(20000)}, True, "String from RuneLite FishingPlugin (FISHING_CATCH_REGEX) and its test. A catch is guaranteed each throw (wiki). Golden tench 1/20,000 per catch (wiki)."),
],"Pearl rods, fish sack and angler pieces at Lake Molch are bought with molch pearls (shop).")

# ---------------- WOODCUTTING ----------------
W="WOODCUTTING"; B="Beaver"
wc=[]
def wt(noun, base, v, note): wc.append(T(r"^You get some "+noun+r"\.$", {B:P(base,W)}, v, note))
wt("logs",317647,True,"Normal trees AND achey trees (both 317,647; chunk-tasks plugin shows achey gives 'You get some logs.'). RuneLite crowdsourcing woodcutting list.")
wt("oak logs",361146,True,"RuneLite crowdsourcing woodcutting list.")
wt("willow logs",289286,True,"RuneLite crowdsourcing list. Note blisterwood also 289,286.")
wt("teak logs",264336,True,"RuneLite crowdsourcing list. '$' anchor excludes the Etceteria variant '... and give them to Carpenter Kjallak.' (no pet there).")
wt("maple logs",221918,True,"RuneLite crowdsourcing list. '$' excludes Miscellania variant.")
wt("mahogany logs",220623,True,"RuneLite crowdsourcing list.")
wt("arctic pine logs",145758,True,"chunk-tasks plugin message list.")
wt("yew logs",145013,True,"RuneLite crowdsourcing list.")
wt("magic logs",72321,True,"RuneLite crowdsourcing list.")
wt("redwood logs",72321,True,"RuneLite crowdsourcing list.")
wt("juniper logs",360000,True,"RuneLite crowdsourcing list.")
wt("bark",214367,True,"Hollow trees. RuneLite crowdsourcing list.")
wt("mushrooms",343000,True,"Sulliuscep. RuneLite crowdsourcing list + WoodcuttingPlugin regex.")
wt("blisterwood logs",289286,True,"chunk-tasks plugin message list.")
wt("camphor logs",145013,False,"Sailing tree; message not seen in any source.")
wt("ironwood logs",72321,False,"Sailing tree; message not seen.")
wt("rosewood logs",72321,False,"Sailing tree; message not seen.")
wt("jatoba logs",264336,False,"Message only seen in a private-server re-implementation.")
wt("bloodwood logs",969283,False,"Message not seen. Engorged bloodwood (319,283) cannot be told apart by message.")
src("woodcutting","Woodcutting","Skilling",["Beaver"],wc,
 "Beaver 1/(base - 25*WC level) per log received (wiki). Nature-offering extra logs do not roll. Logs consumed by infernal/felling axe still roll and still print the message (assumed). Ents, bruma roots, Miscellania/Etceteria, Pest Control and Forestry 'Rising Roots' roots give no pet; the '$' anchor excludes the Miscellania/Etceteria messages.")

# ---------------- MINING ----------------
M="MINING"; RG="Rock golem"
mn=[]
def mm(p, base, v, note): mn.append(T(p, {RG:P(base,M)}, v, note))
mm(r"^You manage to mine some (?:clay|copper|tin|iron|silver)\.", 741600, True, "Advanced-Mining plugin message table; 'clay' also in RuneLite test, 'iron' in rsprox packet capture.")
mm(r"^You manage to mine some (?:blurite|limestone|lead|sandstone|volcanic ash|barronite shards)\.", 741600, False, "Same base 741,600 for these rocks; 'volcanic ash' and 'barronite shards' are in Advanced-Mining, the other nouns are inferred.")
mm(r"^You manage to mine a (?:barronite|calcified) deposit\.", 741600, True, "Advanced-Mining plugin.")
mm(r"^You (?:manage to )?quarry some (?:granite|sandstone)", 741600, True, "rsprox capture: 'You manage to quarry some granite.' (older 'You quarry some granite.' also matched).")
mm(r"^You manage to mine some coal\.", 290640, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some gold\.", 296640, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some mithril\.", 148320, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some adamantite\.", 59328, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some runite\.", 42377, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some amethyst\.", 46350, True, "Advanced-Mining plugin.")
mm(r"^You manage to mine some lovakite\.", 245562, False, "Noun inferred.")
mm(r"^You manage to mine some nickel\.", 247200, False, "Noun inferred.")
mm(r"^You just mined (?:an? |a piece of )?(?:Opal|Jade|Red Topaz|Sapphire|Emerald|Ruby|Diamond)!", 211886, True, "Gem rocks. Advanced-Mining plugin. NOT 'You just found a ...!' which is the random gem while mining other rocks.")
mm(r"^You manage to mine some pay-dirt\.", 247200, True, "Motherlode Mine. Wiki crowdsourcing plugin + rsprox capture.")
mm(r"^You mine out ", 60000, False, "Volcanic Mine ore fragment. Prefix from wiki crowdsourcing plugin (VM_BOULDER_REWARDS_PREFIX); full text unknown; pet is rolled when an ore fragment is received (wiki).")
mm(r"^You manage to mine some stardust", 521550, False, "Crashed star. Message only seen in a server emulator.")
src("mining","Mining","Skilling",["Rock golem"],mn,
 "Rock golem 1/(base - 25*Mining level) per ore. Unhandled (no message found): blast mine (123,600, rolled on excavation), volcanic sulphur (710,000), sunstone, ash pile, rubium (unknown), ascension rocks (68,120). Not possible from salt, daeyalt, dense essence, infernal shale.")

# ---------------- AGILITY ----------------
A="AGILITY"; GS="Giant Squirrel"
courses=[("Gnome Stronghold Agility",35609,"RuneLite alias"),("Shayzien Basic Agility Course",31804,"RuneLite test"),("Draynor Village Rooftop",33005,"rsprox capture"),
("Al Kharid Rooftop",26648,"rsprox capture"),("Varrock Rooftop",24410,"rsprox capture"),("Agility Pyramid",9901,"RuneLite alias"),("Penguin Agility",9779,"RuneLite alias"),
("Barbarian Outpost",44376,"RuneLite alias"),("Canifis Rooftop",36842,"rsprox capture"),("Shayzien Advanced Agility Course",29738,"RuneLite test"),("Ape Atoll Agility",37720,"wiki Chat Interface page"),
("Falador Rooftop",26806,"RuneLite alias"),("Wilderness Agility",34666,"RuneLite alias"),("Seers' Village Rooftop",35205,"RuneLite alias"),("Werewolf Agility",32597,"RuneLite alias"),
("Pollnivneach Rooftop",33422,"RuneLite alias"),("Dorgesh-Kaan Agility",10561,"RuneLite alias"),("Prifddinas Agility Course",25146,"RuneLite test"),("Rellekka Rooftop",31063,"RuneLite alias"),("Ardougne Rooftop",34440,"RuneLite alias")]
ag=[]
for n,b,ev in courses:
    ag.append(T(r"^Your "+re.escape(n).replace("\\ "," ")+r" lap count is", {GS:P(b,A)}, True, "Lap name source: "+ev+(". 'RuneLite alias' = canonical name the chatcommands plugin maps !kc aliases to, which must equal the in-game lap-count name for !kc to work - indirect evidence." if ev=="RuneLite alias" else ".")))
ag.append(T(r"^Your Agility Arena Total Ticket count is", {GS:P(26404,A)}, False, "String verified (RuneLite chatcommands test), but whether it is printed once per ticket (the pet rolls per ticket) is unverified; Karamja elite diary gives 2 tickets per tag."))
src("agility","Agility","Skilling",["Giant Squirrel"],ag,
 "Collection log spells it 'Giant Squirrel' (Skilling Pets) - capital S. Chat matching is case-insensitive but the item name must match the clog. Colossal Wyrm (basic/advanced) and Prison of Raeun base chances are unknown on the wiki (marked obsolete/unknown) so no triggers. Hallowed Sepulchre squirrel is in the hallowed_sepulchre source.")

# ---------------- THIEVING ----------------
TH="THIEVING"; R="Rocky"
th=[
 T(r"^You pick (?:the )?(?!(?:watchman|paladin|gnome(?: child| woman)?|hero|elf|vyre|tzhaar-hur)'s)[^']+'s pocket", {R:P(257211,TH)}, True, "Shape from RuneLite LootTrackerPlugin PICKPOCKET_REGEX + test 'You pick the hero's pocket.'. Covers man/woman/farmer/HAM/warrior/villager/rogue/cave goblin/master farmer/guard/fremennik/bandit/knight/pirate/menaphite/wealthy citizen (all 257,211). Failures start 'You fail' so are excluded."),
 T(r"^You pick (?:the )?watchman's pocket", {R:P(134625,TH)}, False, "Target noun inferred from Skilling Pet Chance plugin regex."),
 T(r"^You pick (?:the )?paladin's pocket", {R:P(127056,TH)}, False, "Noun from Skilling Pet Chance plugin regex."),
 T(r"^You pick (?:the )?gnome(?: child| woman)?'s pocket", {R:P(108718,TH)}, False, "Noun from Skilling Pet Chance plugin regex."),
 T(r"^You pick (?:the )?(?:hero|elf|vyre)'s pocket", {R:P(99175,TH)}, True, "'hero' verified (RuneLite test); 'vyre' seen in open-osrs thieving plugin; 'elf' inferred."),
 T(r"^You pick (?:the )?tzhaar-hur's pocket", {R:P(176743,TH)}, False, "Inferred."),
 T(r"^You steal (?:a |an |some )?(?:bread|cake|slice of cake|chocolate slice)", {R:P(124066,TH)}, False, "Bakery stall. Item nouns from Skilling Pet Chance plugin; 'You steal ...' prefix verified by rsprox fruit-stall capture."),
 T(r"^You steal (?:a |an |some |the )?(?:apple|strawberry|pineapple|papaya|strange fruit|golovanova|lemon|lime|redberries|jangerberries|banana)", {R:P(124066,TH)}, False, "Fruit stall nouns from Skilling Pet Chance plugin. Conflicts: Ape Atoll banana is also a monkey-stall item."),
 T(r"^You steal (?:some |a )?silk", {R:P(68926,TH)}, False, "Silk stall, inferred."),
 T(r"^You steal (?:a )?(?:cup of )?tea", {R:P(68926,TH)}, False, "Tea stall, inferred."),
 T(r"^You steal (?:a |an )?(?:potato|tomato|clove of garlic|cabbage|onion)", {R:P(206777,TH)}, False, "Veg stall, inferred."),
]
src("thieving","Thieving","Skilling",["Rocky"],th,
 "Rocky 1/(base - 25*Thieving). All other stalls (fish, gem, silver, spice, seed, fur, wine, magic, scimitar, crossbow, ore, cannonball, crafting/food 47,718) are not covered: their 'You steal ...' item nouns were not verified and a catch-all would also match pickpocket-loot lines such as 'You steal 1 ranarr seed' (Master Farmer). Stealing valuables (206,777: 'You find some valuable items.' / 'You grab a bunch of valuables!' from the pet-chance plugin), Pyramid Plunder Grand Gold Chests (41,355 -> 6,893 by room) and sq'irk fruit (10,339) need room/state info not in chat.")

# ---------------- HUNTER ----------------
src("hunter","Hunter","Skilling",["Baby chinchompa","Herbi","Quetzin","Guild hunter headwear","Guild hunter top","Guild hunter legs","Guild hunter boots","Huntsman's kit"],[
 T(r"^You've caught a chinchompa", {"Baby chinchompa":P(131395,"HUNTER")}, False, "Grey. From the 'Skilling Pet Chance' plugin regex only."),
 T(r"^You've caught a (?:carnivorous|red) chinchompa", {"Baby chinchompa":P(98373,"HUNTER")}, False, "Red. 'carnivorous' from the same plugin regex; unconfirmed."),
 T(r"^You've caught a black chinchompa", {"Baby chinchompa":P(82758,"HUNTER")}, False, "Black. Same plugin."),
 T(r"^Your herbiboar harvest count is", {"Herbi":O(6500)}, True, "RuneLite chatcommands test 'Your herbiboar harvest count is: <col=ff0000>4091</col>.'; Herbi 1/6,500 per harvest (wiki)."),
 T(r"^You have completed (?:@[^@]+@)?[\d,]+ rumours? for the Hunter Guild", {"Quetzin":O(1000),"Guild hunter headwear":O(50),"Guild hunter top":O(50),"Guild hunter legs":O(50),"Guild hunter boots":O(50),"Huntsman's kit":O(50)}, True, "RuneLite HUNTER_RUMOUR_KC_PATTERN + tests. Note '@mes_hl_red@' is NOT an angle-bracket tag, so it survives tag removal - the pattern allows it. Quetzin is 1/1000 per EXPERT or MASTER hunters' loot sack only (wiki); basic/adept rumours have no chance, so this overstates dryness for low-tier rumours. Guild hunter outfit: 1/50 per adept/expert/master sack for 'the next piece' (order headwear > top > legs > boots, no duplicates until the set is complete), so only the next missing piece is really being rolled; basic sacks have none. Huntsman's kit 1/50 per adept+ sack (only one owned at a time). One sack per rumour; sack tier is not in the message."),
],"Herbi and Quetzin are in the clog's Miscellaneous / Hunter Guild sections; listed here for convenience.")

# ---------------- RUNECRAFT / FARMING (unverifiable) ----------------
src("runecraft","Runecraft","Skilling",["Rift guardian"],[],
 "NO TRIGGER. Rift guardian rolls once per ESSENCE crafted: base 1,795,758 (most altars), 1,487,213 (Ourania), 804,984 (Arceuus blood), 782,999 (soul). Craft messages do not state the essence count (ZMI only says 'You bind the temple's power into runes.'). Needs XP-drop or inventory-diff tracking. GOTR altars give no pet.")
src("farming","Farming","Skilling",["Tangleroot"],[],
 "NO TRIGGER. Tangleroot rolls at check-health (or final harvest if no check-health) with a per-crop base (e.g. herbs 98,364; trees: oak 22,483 ... magic 9,368; fruit trees 9,000; hardwood 5,000; cactus 7,000; belladonna 8,000; hespori 7,000; giant seaweed/mushroom 7,500; celastrus/crystal 9,000; spirit 5,000; redwood not listed). The check-health message does not name the crop, so the base cannot be chosen from chat alone; needs patch/varbit tracking (RuneLite timetracking farming).")

# ---------------- WINTERTODT ----------------
k=3
src("wintertodt","Wintertodt","Minigame",["Phoenix","Dragon axe","Tome of Fire (empty)","Warm gloves","Bruma torch","Pyromancer garb","Pyromancer hood","Pyromancer robe","Pyromancer boots","Burnt page"],[
 T(r"^Your subdued Wintertodt count is", {"Phoenix":O(5000/k),"Dragon axe":O(10000/k),"Tome of Fire (empty)":O(1000/k),"Warm gloves":O(150/k),"Bruma torch":O(150/k),
   "Pyromancer garb":O(150/k),"Pyromancer hood":O(150/k),"Pyromancer robe":O(150/k),"Pyromancer boots":O(150/k),"Burnt page":O(45/k)}, True,
   "KC string verified (RuneLite chatcommands test). EFFECTIVE per-KC rates assuming 3 reward-cart rolls per subdue (>=500 pts gives 2, +1 per 500 more). True per-reward rates: Phoenix 1/5000, Dragon axe 1/10000, Tome 1/1000, Warm gloves 1/150, Bruma torch 1/150, Pyromancer 1/150 (one roll gives the piece you own fewest of, so each piece listed at 1/150 is a group rate), Burnt page 1/45. Rewards are rolled when the cart is searched, not at KC time."),
],"Better alternative (needs region gating): every cart reward prints 'You found some loot: ...' (SPAM), e.g. 'You found some loot: 17 x Burnt page' (RuneLite LootTrackerPlugin + test). That is exactly one roll per message, but the same string is used at Tempoross and GotR, so it must be gated to region 6461. Extra supply crates (Ignisia trade-ins) can give a Dragon axe but are not modelled.")

# ---------------- TEMPOROSS ----------------
k=7
src("tempoross","Tempoross","Minigame",["Tiny tempor","Big harpoonfish","Tome of Water (empty)","Dragon harpoon","Fish barrel","Tackle box","Soaked page"],[
 T(r"^Your Tempoross kill count is", {"Tiny tempor":O(8000/k),"Big harpoonfish":O(1600/k),"Tome of Water (empty)":O(1600/k),"Dragon harpoon":O(8000/k),"Fish barrel":O(400/k),"Tackle box":O(400/k),"Soaked page":O(8000/149/k)}, True,
   "KC string verified (RuneLite chatcommands test). EFFECTIVE per-KC rates assuming 7 reward permits per KC (1 at 2,000 pts +1 per 700; mass worlds often 4-6, efficient solo ~10). True per-permit rates (reward pool): Tiny tempor 1/8000, Dragon harpoon 1/8000, Big harpoonfish 1/1600, Tome of Water 1/1600, Fish barrel 1/400, Tackle box 1/400, Soaked page 149/8000."),
],"Spirit angler headband/top/waders/boots are SHOP-ONLY (Gita Prymes: angler piece + 1,200 spirit flakes) - excluded. Per-permit alternative: 'You found some loot: ...' gated to region 12588 (RuneLite test 'You found some loot: <col=ef1020>Tome of water (empty)</col>').")

# ---------------- ZALCANO ----------------
src("zalcano","Zalcano","Minigame",["Smolcano","Crystal tool seed","Zalcano shard","Uncut onyx"],[
 T(r"^Your Zalcano kill count is", {"Smolcano":O(2250),"Crystal tool seed":O(8000/39),"Zalcano shard":O(750),"Uncut onyx":O(8000)}, True,
   "Standard 'Your <boss> kill count is:' form (RuneLite KILLCOUNT_PATTERN). Wiki: Smolcano 1/2250 static; Zalcano shard 1/750 (1/1500 alt rate shown for lower contribution); tool-seed table 1/200 per kill with 1/40 onyx, i.e. seed 39/8000, onyx 1/8000 - but the seed/onyx goes to ONE participant weighted by points, so in groups the personal rate is lower."),
],"Uncut onyx is also in the clog Miscellaneous section.")

# ---------------- GOTR ----------------
k=5
src("guardians_of_the_rift","Guardians of the Rift","Minigame",["Abyssal protector","Catalytic talisman","Abyssal needle","Abyssal lantern","Abyssal red dye","Abyssal green dye","Abyssal blue dye","Intricate pouch","Lost bag","Tarnished locket"],[
 T(r"Amount of Rifts you have closed: ?[\d,]+", {"Abyssal protector":O(4000/k),"Catalytic talisman":O(200/k),"Abyssal needle":O(300/k),"Abyssal lantern":O(700/k),"Abyssal red dye":O(1200/k),"Abyssal green dye":O(1200/k),"Abyssal blue dye":O(1200/k),"Intricate pouch":O(28/k),"Lost bag":O(1680/k),"Tarnished locket":O(1120/k)}, True,
   "RuneLite GUARDIANS_OF_THE_RIFT_PATTERN 'Amount of Rifts you have closed: <col=ff0000>N</col>.' (tags removed). EFFECTIVE per-game rates assuming 5 Rewards Guardian searches per game (1 search = 1 elemental + 1 catalytic point; 100 energy per point, max 1,200 energy/game). True per-search rates (wiki Rewards Guardian): protector 1/4000, catalytic talisman 1/200, needle 1/300 (once), lantern 1/700, each dye 1/1200, intricate pouch 5/140 (5/125 with all pouches), lost bag 1/1680 (1/1500; from intricate pouch, once), tarnished locket 1/1120 (1/1000; once)."),
],"Guardian's eye is SHOP-ONLY (3,000 abyssal pearls, cosmetic unlock). Searches using 25 pearls also roll uniques but have no KC. Per-search alternative: 'You found some loot: ...' gated to region 14484. The cumulative 'Total elemental energy: X. Total catalytic energy: Y.' message (GotR helper plugins) could be diffed to get searches per game.")

# ---------------- HALLOWED SEPULCHRE ----------------
src("hallowed_sepulchre","Hallowed Sepulchre","Minigame",["Giant Squirrel","Ring of endurance","Strange old lockpick","Mysterious page"],[
 T(r"^You have completed Floor 5 of the Hallowed Sepulchre", {GS:O(2000)}, True, "RuneLite HS_KC_FLOOR_PATTERN + test. Squirrel is rolled once per run on returning to the lobby with the HIGHEST floor completed (static 1/35000, 1/16000, 1/8000, 1/4000, 1/2000 for floors 1-5, no level scaling). Only full runs are counted here; partial runs (ending on floors 1-4) are ignored (a per-floor trigger would over-count because every floor prints this message)."),
 T(r"^You have opened the Grand Hallowed Coffin [\d,]+ times?", {"Ring of endurance":O(200)}, True, "RuneLite HS_KC_GHC_PATTERN. Ring of endurance 1/200 per Grand Hallowed Coffin loot (wiki)."),
 T(r"^You push the coffin lid aside", {"Strange old lockpick":O(40),"Mysterious page":O(10)}, True, "Coffin loot success message from the OSRS Wiki crowdsourcing plugin (SEPULCHRE_SUCCESS). Lockpick rate depends on floor: 1/200, 1/120, 1/90, 1/60, 1/40 for floors 1-5 - this uses the floor-5 rate (floor not in message). Mysterious page 1/10 per coffin but only until that floor's page is found (5 pages, one per floor). Unverified whether the Grand Hallowed Coffin prints the same line."),
],"Dark acorn is SHOP-ONLY (3,000 hallowed marks). Hallowed sack contents not modelled.")

# ---------------- SOUL WARS / VM / PLUNDER / ROGUES / SHADES / FORESTRY ----------------
src("soul_wars","Soul Wars","Minigame",["Lil' Creator"],[],
 "NO TRIGGER. Lil' Creator 1/400 per spoils of war opened (spoils bought for 30 zeal). No chat message on opening is documented; RuneLite LootTracker detects the 'Open' menu action on item SOUL_WARS_SPOILS instead.")
src("volcanic_mine","Volcanic Mine","Minigame",["Dragon pickaxe (broken)"],[],
 "NO TRIGGER. Dragon pickaxe (broken) 1/100 per ore pack (bought for 4,000 points). Only the success message is documented ('You find something unexpected in the ore pack... it's a broken pickaxe!'); RuneLite detects ore-pack opening by menu action (WBR_VM_OREPACK). Ash covered tome is SHOP-ONLY (40,000 points). Rock golem at VM is in the mining source.")
src("pyramid_plunder","Pyramid Plunder","Minigame",["Pharaoh's sceptre (uncharged)"],[],
 "NO TRIGGER. Per room, Grand Gold Chest and sarcophagus each: 1/4200, 1/2800, 1/1600, 1/950, 1/800, 1/750, 1/650, 1/650 (rooms 1-8). No verified per-chest chat message and the room number is a varbit (RuneLite pyramidplunder plugin), not chat.")
src("rogues_den","Rogues' Den","Minigame",["Rogue mask","Rogue top","Rogue trousers","Rogue boots","Rogue gloves"],[],
 "NO TRIGGER. Cracking the maze-end safe gives a Rogue's equipment crate 5/8 of the time; the crate lets you CHOOSE a piece (or a rogue kit), so per piece it is ~1/1.6 per completion while you still need pieces. Safe-crack message not found. RuneLite's 'You find (a|some)... inside.' pattern is the Rogues' Chest, not the Den.")
src("shades_of_mortton","Shades of Mort'ton","Minigame",["Zealot's helm","Zealot's robe top","Zealot's robe bottom","Zealot's boots","Amulet of the Damned","Fine cloth","Bronze locks","Steel locks","Black locks","Silver locks","Gold locks","Tree wizards' journal","Bloody notes"],[],
 "NO TRIGGER. All are random chest rewards (Zealot's from gold chests; Amulet of the damned from silver/gold; fine cloth from non-bronze; journal/notes from higher tiers, ring of wealth helps), but rates depend on chest tier x key colour (25 key types) and no per-chest chat message was verified (RuneLite detects shade chests by object id). Item names should be checked against the clog's Shades of Mort'ton section.")
src("forestry","Forestry","Skilling",["Petal garland"],[],
 "NO TRIGGER. Petal garland 1/30 per completed Flowering Bush event (wiki); only the success message is documented ('The Dryad also hands you a Petal garland.'). Twitcher's gloves, Funky shaped log, Felling axe handle and Cape pouch are SHOP-ONLY (Forestry Shop, anima-infused bark).")
src("vale_totems","Vale Totems","Minigame",["Fletching knife","Bow string spool","Greenman mask"],[
 T(r"^You rummage through the offerings", {"Fletching knife":O(1000/3),"Bow string spool":O(200),"Greenman mask":O(500)}, True,
   "String from RuneLite LootTrackerPlugin (startsWith). Rates per Vale offering (wiki Vale offerings: 3/1000, 5/1000, 2/1000). 'Hasty-rummage' may open several offerings with one message - then this undercounts rolls."),
],"All three can alternatively be bought from the Vale Research Exchange.")

# ---------------- SAILING ----------------
SA="SAILING"; SO="Soup"
def sf(noun, big, bigrate, heron, v=True):
    return T(r"^You catch (?:a |an )?(?:"+noun+"|"+big+")!", {H:P(heron,F),SO:O(360000),big_name[big]:O(bigrate)}, v,
      "Wiki: player catch 'You catch a "+noun+"!' / big 'You catch a "+big+"!'. Big-fish rate is for a normal shoal (shimmering/glistening shoals differ). Soup 1/360,000 per trawling attempt (assumed = per catch message; wiki says per Sailing XP drop). Heron base from wiki Heron table.")
big_name={"giant blue krill":"Giant blue krill","golden haddock":"Golden haddock","orangefin":"Orangefin","huge halibut":"Huge halibut","purplefin":"Purplefin","swift marlin":"Swift marlin"}
sail=[sf("giant krill","giant blue krill",2000,257770), sf("haddock","golden haddock",2000,247770), sf("yellowfin","orangefin",4000,237770),
      sf("halibut","huge halibut",4000,227770), sf("bluefin","purplefin",6000,217770), sf("marlin","swift marlin",6000,207770)]
for noun,big,rate in [("giant krill","giant blue krill",2000),("haddock","golden haddock",2000),("yellowfin","orangefin",4000),("halibut","huge halibut",4000),("bluefin","purplefin",6000),("marlin","swift marlin",6000)]:
    sail.append(T(r"\S catches an? (?:"+noun+"|"+big+")!", {big_name[big]:O(rate)}, True, "Crewmate catch, wiki example 'Jolly Jim catches a golden haddock!'. Wiki says crewmate catches can give the big fish; no Heron/Soup roll for crewmate actions (assumed for Heron)."))
salv=[("small",2000),("fishy",1500),("barracuda",1000),("large",500),("plundered",450),("martial",400),("fremennik",350)]
for tier,r in salv:
    sail.append(T(r"^You sort through the\s+"+tier+r"\s+salvage", {"Sailors' amulet (inert)":O(r),SO:O(800000)}, True, "RuneLite LootTrackerPlugin SALVAGE_PATTERN + test 'You sort through the large salvage and find: 4 x Steel nails.'. Sailors' amulet rate from wiki "+tier+" salvage page; Soup 1/800,000 per sort (added 13 May 2026)."))
sail.append(T(r"^You sort through the\s+opulent\s+salvage", {"Sailors' amulet (inert)":O(300),"Dragon cannon barrel":O(20000),SO:O(800000)}, True, "As above; opulent salvage also has Dragon cannon barrel 1/20,000."))
src("sailing","Sailing","Sailing",["Soup","Heron","Giant blue krill","Golden haddock","Orangefin","Huge halibut","Purplefin","Swift marlin","Sailors' amulet (inert)","Dragon cannon barrel"],sail,
 "Soup uses FIXED rates (not level-scaled). Not covered (no verified message): port tasks 1/6000-1/3150, sea charting 1/30,000, trimming sails 1/120,000, shipwreck salvaging 1/800,000 (small) .. 1/160,000 (merchant) rolled on collecting salvage, Barracuda Trials Soup 1/16,000-1/3,000 by trial/rank. Barracuda Trials clog items (keys, fabric rolls, wind mote, Heart of Ithell) are GUARANTEED for beating a time - not random. Giant clam pearls depend on the item value you gave the clam - not random. Echo pearl (dolphins/orcas), Broken dragon hook (great white sharks), Dragon cannon barrel (veiled kraken) are also NPC combat drops - not covered. Ghostly sail fabric comes from a secret chest (Prison of Raeun) - not covered.")

src("shooting_stars","Shooting Stars","Other",["Star fragment"],[],"Star fragment is SHOP-ONLY (Dusuri's Star Shop, 3,000 stardust). Kept only so the plugin knows it is not random.")

sup=json.load(open(sys.argv[2]))
fix={"Cockathrice":25,"Nechryarch":80}
st=[]
for lvl,normal,name,_ in sup:
    L=fix.get(name,lvl)
    X=200-(L+55)**2/125.0
    st.append({"npc":name,"rolls":{"Imbued heart":O(round(8*X,2)),"Eternal gem":O(round(8*X,2)),"Dust battlestaff":O(round(16*X/7,2)),"Mist battlestaff":O(round(16*X/7,2))},"verified":True,
      "note":"Superior of %s (Slayer req %d). X = 200 - (%d+55)^2/125 = %.2f; heart = gem = 1/(8X), each staff = 7/(16X). Base wiki rates; Mortimer drop-rate boosts not modelled."%(normal,L,L,X)})
S.append({"id":"superiors","name":"Superior Slayer monsters","category":"Other","iconSkill":"SLAYER","items":["Imbued heart","Eternal gem","Dust battlestaff","Mist battlestaff"],"triggers":st,
 "note":"NPC-kill triggers (fire on NpcLootReceived for the named NPC). Every superior spawn prints the same message 'A superior foe has appeared...' so a chat trigger cannot tell monsters apart. Formula and per-monster table from the wiki 'Superior slayer monster' page (Drop rate / Monsters sections); NPC names are the superior names as written in that table and should be checked against NpcLootReceived names (capitalisation e.g. 'Insatiable Bloodveld', 'Vitreous Warped Jelly', 'Guardian Drake', 'Dreadborn Araxyte' is copied from the wiki)."})
json.dump({"sources":S}, open(sys.argv[1],"w"), indent=2, ensure_ascii=False)
print(len(S), sum(len(s["triggers"]) for s in S))
