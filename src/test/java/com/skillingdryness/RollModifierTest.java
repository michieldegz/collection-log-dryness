package com.skillingdryness;

import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** Rates that change with the game state: Slayer task, skull, ring of wealth, diaries, awakened bosses, team size and damage share, outfit pieces. */
public class RollModifierTest extends TestSupport
{
	@Test
	public void pyromancerRollsOnlyTheNextPieceInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleLoot("Reward cart (Wintertodt)", 1, 1, levels);
		assertEquals(152.22, oneIn(t, "Pyromancer garb", "Reward cart (Wintertodt)"), 1e-6);
		assertEquals(0, t.progressFor("Pyromancer hood").rolls);

		t.updateOwned("Pyromancer garb", true);
		t.handleLoot("Reward cart (Wintertodt)", 1, 10, levels);
		assertEquals(1, t.progressFor("Pyromancer hood").rolls);
		assertEquals(152.22, oneIn(t, "Pyromancer hood", "Reward cart (Wintertodt)"), 1e-6);
		assertEquals(0, t.progressFor("Pyromancer boots").rolls);
	}

	@Test
	public void unsiredRollsOutOf123OnceTheOrphanIsOwned() throws Exception
	{
		// wiki Unsired: "If the player has obtained the abyssal orphan, a roll out of 123 is performed"
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleLoot("Unsired", 1, 1, levels);
		assertEquals(10.67, oneIn(t, "Abyssal whip", "Unsired"), 1e-6);
		t.updateOwned("Abyssal orphan", true);
		t.handleLoot("Unsired", 1, 10, levels);
		assertEquals("the average of 1/10.67 and 1/10.25", 2 / (1 / 10.67 + 1 / 10.25),
			oneIn(t, "Abyssal whip", "Unsired"), 1e-6);
	}

	@Test
	public void riteOfVileTransferenceIsGuaranteedFrom100YamaKills() throws Exception
	{
		// wiki Dossier: "guaranteed from the first Dossier opened with at least 100 Yama kill count"
		long[] kc = {99};
		TestLevels levels = new TestLevels()
		{
			@Override
			public long killCount(String npc)
			{
				return "Yama".equals(npc) ? kc[0] : -1;
			}
		};
		DrynessTracker t = tracker();
		t.handleLoot("Dossier", 1, 1, levels);
		assertEquals(15, oneIn(t, "Rite of vile transference", "Dossier"), 1e-6);
		kc[0] = 100;
		t.handleLoot("Dossier", 1, 10, levels);
		assertTrue(t.progressFor("Rite of vile transference").chanceToHaveByNow() > 0.999);
		assertEquals("the chasm scrolls keep their rate", 15, oneIn(t, "Chasm teleport scroll", "Dossier"), 1e-6);
	}

	@Test
	public void vestigesNeedThreeHiddenHits() throws Exception
	{
		// wiki Vardorvis: a hidden ~1/362.66 roll, and "when the third such roll occurs, the vestige is dropped"
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		for (int i = 0; i < 300; i++)
		{
			t.handleNpcKill("Vardorvis", 1, i * 10, levels);
		}
		ItemProgress p = t.progressFor("Ultor vestige");
		assertEquals("the average rate is unchanged", 1088, p.averageOneIn(), 1e-6);
		// P(Poisson(3 x 300/1,088) >= 3); a single 1/1,088 roll would say 24.1%
		assertEquals(0.0514, p.chanceToHaveByNow(), 5e-4);
		assertEquals(p.chanceToHaveByNow(), p.breakdown.get("Vardorvis").chanceToHaveByNow(), 1e-12);
		assertEquals("kept in the panel's copy", p.chanceToHaveByNow(), p.copy().chanceToHaveByNow(), 1e-12);
		assertFalse("the calculator would treat it as one roll", DrynessPanel.offersWhatIf(p));
		assertTrue(DrynessPanel.offersWhatIf(t.progressFor("Executioner's axe head")));
		// Loaded from a save: the count of hits comes from the data, not the save
		Map<String, ItemProgress> saved = new HashMap<>();
		ItemProgress plain = new ItemProgress();
		plain.addRolls("Vardorvis", 1088, 1 / 1088.0);
		saved.put("Ultor vestige", plain);
		t.setProgress(saved);
		assertEquals(0.577, t.getProgress().get("Ultor vestige").chanceToHaveByNow(), 1e-3);
		assertEquals("other items are unchanged", 1 - Math.pow(1 - 1 / 1088.0, 1088),
			ItemProgress.chanceOfDrop(1, 1088 * Math.log1p(-1 / 1088.0), 1), 1e-12);
	}

	@Test
	public void anglerSplitsTheChanceOverMissingPieces() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleLoot("Fishing Trawler", 1, 1, levels);
		assertEquals(48, oneIn(t, "Angler boots", "Fishing Trawler"), 1e-6);

		t.updateOwned("Angler hat", true);
		t.updateOwned("Angler top", true);
		t.handleLoot("Fishing Trawler", 1, 10, levels);
		// 1/12 over the two missing pieces; the average of 1/48 and 1/24
		assertEquals(2, t.progressFor("Angler boots").rolls);
		assertEquals(1 / (1 - (1 - 1.0 / 48) * (1 - 1.0 / 24)) , 1 / t.progressFor("Angler boots")
			.breakdown.get("Fishing Trawler").chanceToHaveByNow(), 1e-6);
	}

	@Test
	public void lunarChestRollsOnlyTheDefeatedMoonsSets() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.varbits.put(9858, 1);
		t.handleLoot("Lunar Chest", 1, 1, levels);
		assertEquals(224, oneIn(t, "Blood Moon helm", "Lunar Chest"), 1e-6);
		assertEquals(0, t.progressFor("Blue Moon helm").rolls);
		assertEquals(0, t.progressFor("Eclipse atlatl").rolls);

		// Nothing known: all three sets
		levels.varbits.clear();
		t.handleLoot("Lunar Chest", 1, 10, levels);
		assertEquals(1, t.progressFor("Eclipse atlatl").rolls);
	}

	@Test
	public void defendersComeInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Cyclops", 1, 11319, new TestLevels());
		assertEquals(1, t.progressFor("Bronze defender").rolls);
		assertEquals(0, t.progressFor("Rune defender").rolls);
		// Only a rune defender in the log: the rune one again, at 1/50
		DrynessTracker t2 = tracker();
		t2.updateOwned("Rune defender", true);
		t2.handleNpcKill("Cyclops", 1, 11319, new TestLevels());
		assertEquals(0, t2.progressFor("Bronze defender").rolls);
		assertEquals(50, oneIn(t2, "Rune defender", "Cyclops (Warriors' Guild Rooftop)"), 1e-6);
	}

	@Test
	public void hydraRingPiecesComeInOrder() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Alchemical Hydra", 1, 0, new TestLevels());
		assertEquals(181.1, oneIn(t, "Hydra's eye", "Alchemical Hydra"), 0.1);
		assertEquals(0, t.progressFor("Hydra's heart").rolls);
		t.updateOwned("Hydra's eye", true);
		t.handleNpcKill("Alchemical Hydra", 20, 0, new TestLevels());
		assertEquals(1, t.progressFor("Hydra's fang").rolls);
	}

	@Test
	public void drakeUsesTheOnTaskRateOnlyOnTask() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Drake", 1, 0, levels);
		assertEquals(2560, oneIn(t, "Drake's claw", "Drake"), 1e-6);
		levels.task = "Drakes";
		t.handleNpcKill("Drake", 20, 0, levels);
		assertEquals(2, t.progressFor("Drake's claw").rolls);
		assertEquals(1 / (1 - (1 - 1.0 / 2560) * (1 - 1.0 / 512)), 1 / t.progressFor("Drake's claw")
			.breakdown.get("Drake").chanceToHaveByNow(), 1e-6);
	}

	@Test
	public void jadAndZukPetsOnTask() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.task = "TzTok-Jad";
		t.handleMessage("Your TzTok-Jad kill count is: 5.", 1, levels);
		assertEquals(100, oneIn(t, "TzRek-Jad", "Fight Caves"), 1e-6);
		levels.task = "TzKal-Zuk";
		t.handleMessage("Your TzKal-Zuk kill count is: 5.", 50, levels);
		assertEquals(75, oneIn(t, "Jal-Nib-Rek", "Inferno"), 1e-6);
		levels.task = null;
		t.handleMessage("Your TzKal-Zuk kill count is: 6.", 100, levels);
		assertEquals(2 / (1 / 75.0 + 1 / 100.0), oneIn(t, "Jal-Nib-Rek", "Inferno"), 1e-6);
	}

	@Test
	public void revenantsUseTheSkullAndTaskRates() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Revenant knight", 1, 0, levels);
		double base = oneIn(t, "Craw's bow (u)", "Revenant knight");
		double emblem = oneIn(t, "Ancient emblem", "Revenant knight");
		DrynessTracker t2 = tracker();
		levels.task = "Revenants";
		levels.skulled = true;
		t2.handleNpcKill("Revenant knight", 1, 0, levels);
		assertEquals(base * 0.2 * 0.55, oneIn(t2, "Craw's bow (u)", "Revenant knight"), base * 0.01);
		// Skulled, the emblem is rarer
		assertEquals(emblem * 3.3, oneIn(t2, "Ancient emblem", "Revenant knight"), emblem * 0.01);
	}

	@Test
	public void skulledMaledictusKeepsTheGuaranteedEmblemOrTotem() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.skulled = true;
		t.handleNpcKill("Revenant maledictus", 1, 0, levels);
		// The skull only changes the two table rolls: the emblem or totem stays about one in two
		assertEquals(2.0, oneIn(t, "Ancient emblem", "Revenant maledictus"), 0.05);
		assertEquals(2.0, oneIn(t, "Ancient totem", "Revenant maledictus"), 0.05);
	}

	@Test
	public void chompyChickNeedsTheEliteDiaryAndSkullHalvesTheStronghold() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMessage("You scratch a notch on your bow for the chompy bird kill.", 1, levels);
		assertEquals(0, t.progressFor("Chompy chick").rolls);
		levels.varbits.put(4474, 1);
		t.handleMessage("You scratch a notch on your bow for the chompy bird kill.", 2, levels);
		assertEquals(1, t.progressFor("Chompy chick").rolls);
		t.handleNpcKill("Ankou", 3, 6556, new TestLevels());
		assertEquals(0, t.progressFor("Left skull half").rolls);
		t.handleNpcKill("Ankou", 4, 7757, new TestLevels());
		assertEquals(1, t.progressFor("Left skull half").rolls);
		// The Sepulchre of Death's south-west room
		t.handleNpcKill("Ankou", 5, 7756, new TestLevels());
		assertEquals(2, t.progressFor("Left skull half").rolls);
	}

	@Test
	public void ringOfWealthUsesTheRareDropTableRingRate() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Abyssal demon", 1, 0, levels);
		double base = oneIn(t, "Shield left half", "Abyssal demon");
		DrynessTracker t2 = tracker();
		levels.ring = true;
		t2.handleNpcKill("Abyssal demon", 1, 0, levels);
		// The ring removes 113 of the mega-rare table's 128 slots: about 8.5 times as likely
		assertEquals(base * 15 / 128, oneIn(t2, "Shield left half", "Abyssal demon"), base * 0.02);
	}

	@Test
	public void ringOfWealthAtMonstersThatRollTwice() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.ring = true;
		t.handleNpcKill("Zulrah", 1, 0, levels);
		// wiki: 1/780.78 per roll with the ring, two rolls per kill
		assertEquals(1 / (1 - Math.pow(1 - 1 / 780.78, 2)), oneIn(t, "Shield left half", "Zulrah"), 1);
	}

	@Test
	public void ringOfWealthForCombinedTablesAndLocationTables() throws Exception
	{
		TestLevels levels = new TestLevels();
		levels.ring = true;
		DrynessTracker t = tracker();
		t.handleNpcKill("Brutal black dragon", 1, 0, levels);
		assertEquals(417.0, oneIn(t, "Dragon spear", "Brutal black dragon"), 1);
		DrynessTracker t2 = tracker();
		t2.handleNpcKill("Skeleton", 1, 6043, levels);
		assertEquals(3333.93, oneIn(t2, "Shield left half", "Skeleton (Shayzien Crypts)"), 1);
	}

	@Test
	public void awakenedKillsTripleTheUniqueTable() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.awakened = "Vardorvis";
		t.handleNpcKill("Vardorvis", 1, 0, levels);
		assertEquals(1088 / 3.0, oneIn(t, "Ultor vestige", "Vardorvis"), 1e-6);
		// The pet and the secondary table are unchanged
		assertEquals(3000, oneIn(t, "Butch", "Vardorvis"), 1e-6);
	}

	@Test
	public void littleNightmareGoesByTeamSize() throws Exception
	{
		for (int team : new int[]{1, 2, 7})
		{
			DrynessTracker t = tracker();
			TestLevels levels = new TestLevels();
			levels.team = team;
			t.handleNpcKill("The Nightmare", 1, 0, levels);
			assertEquals(Math.min(800.0 * team, 4000), oneIn(t, "Little Nightmare", "The Nightmare"), 1e-6);
		}
	}

	@Test
	public void scurryOnlyForTheTopDamagerAndYamaNeedsFifteenPercent()
	{
		RunTracker rt = new RunTracker();
		// A duo: 60% is always the most damage, 40% never
		rt.onHit("Scurrius", 60, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 40, false, true, false, 2, () -> 2);
		assertEquals(1, rt.contribution("Scurrius"), 1e-9);
		rt.endFights();
		rt.onHit("Scurrius", 40, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 60, false, true, false, 2, () -> 2);
		assertEquals(0, rt.contribution("Scurrius"), 1e-9);
		// A third player joining later: in a trio less than half is only an estimate, not zero
		rt.endFights();
		rt.onHit("Scurrius", 45, true, false, false, 1, () -> 2);
		rt.onHit("Scurrius", 35, false, true, false, 2, () -> 2);
		rt.onHit("Scurrius", 20, false, true, false, 40, () -> 3);
		assertEquals(0.45, rt.contribution("Scurrius"), 1e-9);
	}

	@Test
	public void yamaBelowFifteenPercentRollsNothing() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels()
		{
			@Override
			public double contribution(String npc)
			{
				return 0.1;
			}
		};
		t.handleNpcKill("Yama", 1, 0, levels);
		assertEquals(0, t.progressFor("Yami").rolls);
		assertEquals(0, t.progressFor("Soulflame horn").rolls);
	}

	@Test
	public void frozenTearOnlyInTheRuinsAndNoxiousPiecesShareOneChance() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Blue dragon", 1, 11673, new TestLevels());
		assertEquals(0, t.progressFor("Frozen tear").rolls);
		t.handleNpcKill("Blue dragon", 2, 6550, new TestLevels());
		assertEquals(1, t.progressFor("Frozen tear").rolls);
		t.handleNpcKill("Araxxor", 3, 14489, new TestLevels());
		double any = 0;
		for (String piece : new String[]{"Noxious point", "Noxious blade", "Noxious pommel"})
		{
			any += 1 / oneIn(t, piece, "Araxxor");
		}
		assertEquals(1 / 200.0, any, 1e-9);
	}

	@Test
	public void diaryRewardRates() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleNpcKill("Lizardman", 1, 0, levels);
		assertEquals(250, oneIn(t, "Xeric's talisman (inert)", "Lizardman"), 1e-6);
		DrynessTracker t2 = tracker();
		levels.varbits.put(7925, 1);
		t2.handleNpcKill("Lizardman", 1, 0, levels);
		assertEquals(125, oneIn(t2, "Xeric's talisman (inert)", "Lizardman"), 1e-6);
	}

	@Test
	public void atlatlDartsByMoonsDefeated() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.varbits.put(9858, 1);
		t.handleLoot("Lunar Chest", 1, 1, levels);
		assertEquals(6.109, oneIn(t, "Atlatl dart", "Lunar Chest"), 0.01);
	}

	@Test
	public void p11_computedP1AndNaNAreSafe()
	{
		DrynessTracker t = synth();
		t.handleComputed("m", 1, with(Collections.singletonMap("Hand", 1.0), 1, -1));
		assertTrue(Double.isFinite(t.progressFor("Hand").logNone));
		t.handleComputed("m", 2, with(Collections.singletonMap("Hand", Double.NaN), 1, -1));
		assertEquals(1, t.progressFor("Hand").rolls);
		assertTrue(Double.isFinite(t.progressFor("Hand").expected));
	}

	@Test
	public void p12_zeroAndNaNContribution()
	{
		DrynessTracker t = synth();
		t.handleNpcKill("Boss", 1, 0, with(null, 0, -1));
		assertEquals(0, t.progressFor("Hand").rolls);
		t.handleNpcKill("Boss", 2, 0, with(null, Double.NaN, -1));
		assertTrue(Double.isFinite(t.progressFor("Hand").expected));
	}

	@Test
	public void p13_badLuckProtectionCapsAtBestRate() throws Exception
	{
		DrynessTracker t = real();
		t.handleNpcKill("Duke Sucellus", 1, 0, with(null, 1, 5000));
		// wiki: the quartz roll reaches 1/50, after the unique and orb rolls miss: 1/51.65 per kill at Duke Sucellus
		assertEquals(1.0 / 51.65, t.progressFor("Ice quartz").expected, 1e-12);
	}

	@Test
	public void mortimersModifierRaisesSuperiorUniques() throws Exception
	{
		// The game shows "+150% Superior unique chance" for modifier 4 with value 150
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.varbits.put(net.runelite.api.gameval.VarbitID.SLAYER_MODIFIER_ID, 5);
		levels.varbits.put(net.runelite.api.gameval.VarbitID.SLAYER_MODIFIER_VALUE, 150);
		t.handleNpcKill("Nechryarch", 1, 0, levels);
		assertEquals("another modifier (Slayer XP)", 440, oneIn(t, "Imbued heart", "Nechryarch"), 1e-6);
		DrynessTracker t2 = tracker();
		levels.varbits.put(net.runelite.api.gameval.VarbitID.SLAYER_MODIFIER_ID, 4);
		t2.handleNpcKill("Nechryarch", 1, 0, levels);
		assertEquals(440 / 2.5, oneIn(t2, "Imbued heart", "Nechryarch"), 1e-6);
		assertEquals("not on the superior tables", 39, oneIn(t2, "Rune boots", "Nechryarch"), 1e-6);
		// The three rolls on the dust devil's own table keep their 1/4,000
		t2.handleNpcKill("Choke devil", 2, 0, levels);
		assertEquals(1 / (2.5 / 194.29 + 3.0 / 4000), oneIn(t2, "Dust battlestaff", "Choke devil"), 0.1);
	}

	@Test
	public void chokeDevilRollsTheDustDevilTableThreeTimes() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Choke devil", 1, 0, new TestLevels());
		assertEquals(1 / (1 / 194.29 + 3.0 / 4000), oneIn(t, "Dust battlestaff", "Choke devil"), 0.2);
		assertEquals(194.29, oneIn(t, "Mist battlestaff", "Choke devil"), 1e-6);
	}

	@Test
	public void eachLevelOfAMonsterRollsAtItsOwnRate() throws Exception
	{
		// wiki Araxyte: boots 1/4,000 at level 96 and 1/2,000 at level 146; on task 1/1,600 and 1/800
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.combatLevel = 96;
		t.handleNpcKill("Araxyte", 96, 1, 0, levels, null);
		assertEquals(4000, oneIn(t, "Aranea boots", "Araxyte"), 1e-6);
		DrynessTracker t2 = tracker();
		levels.combatLevel = 146;
		t2.handleNpcKill("Araxyte", 146, 1, 0, levels, null);
		assertEquals(2000, oneIn(t2, "Aranea boots", "Araxyte"), 1e-6);
		DrynessTracker t3 = tracker();
		levels.task = "Araxytes|Spiders";
		t3.handleNpcKill("Araxyte", 146, 1, 0, levels, null);
		assertEquals(800, oneIn(t3, "Aranea boots", "Araxyte"), 1e-6);

		// wiki Crab 1/16 and 1/8, Mogre (land, level 60) hat 5/128 and Mogre (sea) 2/60
		levels.combatLevel = 23;
		t.handleNpcKill("Crab", 23, 2, 0, levels, null);
		assertEquals(8, oneIn(t, "Fresh crab claw", "Crab"), 1e-6);
		levels.combatLevel = 60;
		t.handleNpcKill("Mogre", 60, 3, 0, levels, null);
		assertEquals(25.6, oneIn(t, "Mudskipper hat", "Mogre"), 0.01);
		assertEquals(64, oneIn(t, "Flippers", "Mogre"), 1e-3);
		levels.combatLevel = 54;
		t2.handleNpcKill("Mogre", 54, 3, 0, levels, null);
		assertEquals(30, oneIn(t2, "Mudskipper hat", "Mogre"), 1e-3);
		assertEquals(60, oneIn(t2, "Flippers", "Mogre"), 1e-3);

		// wiki Dark totem: 1/(500 - hitpoints): 430 for the level 74 dagannoth, 380 for the level 92 one; next piece only
		levels.combatLevel = 92;
		t.handleNpcKill("Dagannoth", 92, 4, 6556, levels, null);
		assertEquals(380, oneIn(t, "Dark totem base", "Dagannoth (Catacombs of Kourend)"), 0.01);
		assertEquals(253, oneIn(t, "Ancient shard", "Dagannoth (Catacombs of Kourend)"), 1);
	}

	@Test
	public void combatAchievementRewardsRaiseTheEcumenicalKey() throws Exception
	{
		// wiki Ecumenical key: 1/60; 1/55, 1/50, 1/45, 1/40 with the hard to grandmaster rewards. Status 2 is claimed
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		String imp = "Imp (Wilderness God Wars Dungeon)";
		levels.varbits.put(net.runelite.api.gameval.VarbitID.CA_TIER_STATUS_HARD, 1);
		t.handleNpcKill("Imp", 1, 12190, levels);
		assertEquals("completed but not claimed", 60, oneIn(t, "Ecumenical key", imp), 1e-6);
		DrynessTracker t2 = tracker();
		levels.varbits.put(net.runelite.api.gameval.VarbitID.CA_TIER_STATUS_ELITE, 2);
		t2.handleNpcKill("Imp", 1, 12190, levels);
		assertEquals("the highest claimed tier", 50, oneIn(t2, "Ecumenical key", imp), 1e-6);
	}

	@Test
	public void krystiliasMossGiantTaskOnlyCountsInTheWilderness() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.task = "Moss Giants";
		levels.varbits.put(net.runelite.api.gameval.VarbitID.SLAYER_MASTER, 7);
		t.handleNpcKill("Moss giant", 1, 12441, levels);
		t.handleNpcKill("Moss giant", 2, 12603, levels);
		t.handleNpcKill("Moss giant", 3, 12737, levels);
		t.handleNpcKill("Bryophyta", 4, 12955, levels);
		assertEquals(150, oneIn(t, "Mossy key", "Moss giant"), 1e-6);
		assertEquals(75, oneIn(t, "Mossy key", "Moss giant (Wilderness)"), 1e-6);
		assertEquals(120, oneIn(t, "Mossy key", "Moss giant (Iorwerth Dungeon)"), 1e-6);
		assertEquals(16, oneIn(t, "Mossy key", "Bryophyta"), 1e-6);
		DrynessTracker t2 = tracker();
		levels.varbits.put(net.runelite.api.gameval.VarbitID.SLAYER_MASTER, 6);
		t2.handleNpcKill("Moss giant", 1, 12441, levels);
		t2.handleNpcKill("Bryophyta", 2, 12955, levels);
		assertEquals("another master's task", 75, oneIn(t2, "Mossy key", "Moss giant"), 1e-6);
		assertEquals(8, oneIn(t2, "Mossy key", "Bryophyta"), 1e-6);
	}

	/** A group fight: this team size and share of the damage. */
	private static TestLevels fight(int team, double share)
	{
		TestLevels levels = new TestLevels()
		{
			@Override
			public double contribution(String npc)
			{
				return share;
			}
		};
		levels.team = team;
		return levels;
	}

	@Test
	public void massNightmaresCanRollTheUniquesTwice() throws Exception
	{
		// wiki The Nightmare: a second roll of both unique tables, (party size - 5)%, at most 75%
		DrynessTracker t = tracker();
		t.handleNpcKill("The Nightmare", 1, 0, fight(5, 0.2));
		assertEquals("not up to 5 players", 750 / 0.2, oneIn(t, "Inquisitor's mace", "The Nightmare"), 1e-6);
		DrynessTracker t2 = tracker();
		t2.handleNpcKill("The Nightmare", 1, 0, fight(45, 0.02));
		assertEquals(750 / 0.02 / 1.4, oneIn(t2, "Inquisitor's mace", "The Nightmare"), 1);
		assertEquals("the pet isn't on those tables", 4000, oneIn(t2, "Little Nightmare", "The Nightmare"), 1e-6);
		DrynessTracker t3 = tracker();
		t3.handleNpcKill("The Nightmare", 1, 0, fight(100, 0.02));
		assertEquals("capped", 750 / 0.02 / 1.75, oneIn(t3, "Inquisitor's mace", "The Nightmare"), 1);
	}

	@Test
	public void yamaDuoRollsTheLaterTablesMoreOften() throws Exception
	{
		// wiki Yama: unique 1/120 and dossier 1/12 by share, then the lockbox 1/30, the shards 1/15, the standard table
		DrynessTracker solo = tracker();
		solo.handleNpcKill("Yama", 1, 0, fight(1, 1));
		assertEquals(33, oneIn(solo, "Forgotten lockbox", "Yama"), 1e-6);
		DrynessTracker duo = tracker();
		duo.handleNpcKill("Yama", 1, 0, fight(2, 0.5));
		assertEquals(30 / ((1 - 0.5 / 120) * (1 - 0.5 / 12)), oneIn(duo, "Forgotten lockbox", "Yama"), 0.05);
		assertEquals("rarer than solo", 600, oneIn(duo, "Soulflame horn", "Yama"), 1e-6);
		assertEquals("fixed", 2500, oneIn(duo, "Yami", "Yama"), 1e-6);
	}

	@Test
	public void entranaCasketsRollTheirRewardsTwiceAsOften() throws Exception
	{
		// wiki Reward casket (easy), Entrana table: Saradomin page 1 1/408 per draw instead of 11/9,504; medium 1/408 for 10/8,184
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		levels.entrana = true;
		t.handleLoot("Clue Scroll (Easy)", 1, 1, levels, SkillingDrynessPlugin::entranaCasketItem);
		t.handleLoot("Clue Scroll (Medium)", 1, 20, levels, SkillingDrynessPlugin::entranaCasketItem);
		assertEquals("3 draws", 408 / 3.0, oneIn(t, "Saradomin page 1", "Clue Scroll (Easy)"), 0.5);
		assertEquals("4 draws", 408 / 4.0, oneIn(t, "Saradomin page 1", "Clue Scroll (Medium)"), 0.5);
		assertEquals("not on Entrana", 0, t.progressFor("Ranger boots").rolls);
		DrynessTracker t2 = tracker();
		levels.entrana = false;
		t2.handleLoot("Clue Scroll (Easy)", 1, 1, levels);
		assertEquals(288.37, oneIn(t2, "Saradomin page 1", "Clue Scroll (Easy)"), 1e-6);
	}

	@Test
	public void zalcanoGoesByYourShareOfThePoints() throws Exception
	{
		RunTracker rt = new RunTracker();
		String kill = "Your Zalcano kill count is: 12.";
		TestLevels levels = new TestLevels()
		{
			@Override
			public Map<String, Double> computedChances(String model)
			{
				return rt.chances(model, id -> 0, id -> 0, Collections.emptySet());
			}
		};
		// Solo: 1,000 health and 600 shield, all by the player
		rt.onZalcanoHit(600, true, true, false, 1);
		rt.onZalcanoHit(1000, false, true, false, 2);
		DrynessTracker solo = real();
		solo.handleMessage(kill, 3, levels);
		assertEquals(8000 / 39.0, oneIn(solo, "Crystal tool seed", "Zalcano"), 0.01);
		assertEquals(750, oneIn(solo, "Zalcano shard", "Zalcano"), 1e-6);
		assertEquals(2250, oneIn(solo, "Smolcano", "Zalcano"), 1e-6);
		assertEquals("one kill", 1L, (long) solo.getActivityCounts().get("Zalcano"));
		rt.onBossLoot("Zalcano", 3);

		// A team: 100 health + 2 x 50 shield of the player's, 800 points of the others: a fifth
		rt.onZalcanoHit(50, true, true, false, 50);
		rt.onZalcanoHit(100, true, false, true, 51);
		rt.onZalcanoHit(100, false, true, false, 60);
		rt.onZalcanoHit(600, false, false, true, 61);
		DrynessTracker team = real();
		team.handleMessage(kill, 62, levels);
		assertEquals(8000 / 39.0 * 5, oneIn(team, "Crystal tool seed", "Zalcano"), 0.01);
		assertEquals(40_000, oneIn(team, "Uncut onyx", "Zalcano"), 0.01);
		assertEquals("200 of 1,000 points", 1350, oneIn(team, "Zalcano shard", "Zalcano"), 1e-6);
		assertEquals("a fixed chance", 2250, oneIn(team, "Smolcano", "Zalcano"), 1e-6);
	}

	@Test
	public void zalcanoWithoutHitsSeenOrBelowTheThreshold() throws Exception
	{
		RunTracker rt = new RunTracker();
		assertEquals("nothing seen: a solo kill", 1 / 750.0,
			rt.chances(RunTracker.ZALCANO, id -> 0, id -> 0, Collections.emptySet()).get("Zalcano shard"), 1e-9);
		rt.onZalcanoHit(30, false, true, false, 1);
		rt.onZalcanoHit(500, false, false, true, 2);
		assertTrue("wiki: 31 damage for the uniques",
			rt.chances(RunTracker.ZALCANO, id -> 0, id -> 0, Collections.emptySet()).isEmpty());
	}

	@Test
	public void pastZalcanoKillsOnlyFillInThePet() throws Exception
	{
		// How the team split those kills isn't known, the pet's chance never depended on it
		DrynessTracker t = real();
		t.updateOwned("Smolcano", false);
		t.updateOwned("Crystal tool seed", false);
		List<DrynessTracker.ImportCandidate> added = t.catchUp("Zalcano", 100, 0, new TestLevels());
		assertEquals(1, added.size());
		assertEquals("Smolcano", added.get(0).getItem());
	}

	@Test
	public void slepeyTabletIsGuaranteedOnThe25thPhosaniKill() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Phosani's Nightmare", 1, 0, with(null, 1, 24));
		assertEquals(25, oneIn(t, "Slepey tablet", "Phosani's Nightmare"), 1e-6);
		t.handleNpcKill("Phosani's Nightmare", 50, 0, with(null, 1, 25));
		assertTrue(t.progressFor("Slepey tablet").chanceToHaveByNow() > 0.999);
		assertTrue(t.progressFor("Inquisitor's mace").chanceToHaveByNow() < 0.01);
	}
}
