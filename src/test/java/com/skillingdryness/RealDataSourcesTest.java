package com.skillingdryness;

import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.TriggerDefinition;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** Which events roll which items, checked against the bundled sources.json: bosses, clues, minigames and special cases. */
public class RealDataSourcesTest extends TestSupport
{
	@Test
	public void freeToPlayWorldsOnlyRollFreeToPlayContent() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.setMembersWorld(false);
		t.handleMessage("You catch a swordfish.", 1, levels);
		assertEquals(0, t.progressFor("Heron").rolls);
		t.handleNpcKill("Scurrius", 10, 0, levels);
		assertEquals(1, t.progressFor("Scurrius' spine").rolls);
		// Members' items on a free-to-play table don't roll there
		t.handleNpcKill("Obor", 12, 0, levels);
		assertEquals(0, t.progressFor("Giant champion scroll").rolls);
		t.setMembersWorld(true);
		t.handleMessage("You catch a swordfish.", 20, levels);
		assertEquals(1, t.progressFor("Heron").rolls);
	}

	@Test
	public void wildernessGiantKeysOnFreeWorlds() throws Exception
	{
		DrynessTracker t = tracker();
		t.setMembersWorld(false);
		t.handleNpcKill("Hill Giant", 1, 12348, new TestLevels());
		assertEquals(1, t.progressFor("Giant key").rolls);
		assertEquals(64, oneIn(t, "Giant key", "Hill Giant (Wilderness)"), 1e-6);
		t.handleNpcKill("Moss giant", 2, 12603, new TestLevels());
		assertEquals(1, t.progressFor("Mossy key").rolls);
	}

	@Test
	public void wallBeastLootIsReportedForTheHoleInTheWall() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Hole in the wall", 1, 0, new TestLevels());
		assertEquals(512, oneIn(t, "Mystic hat (light)", "Wall beast"), 1e-6);
	}

	@Test
	public void mimicRollsThirdAgeOnTopOfTheCasket() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("The Mimic", 1, 0, new TestLevels());
		assertEquals(5244, oneIn(t, "3rd Age platebody", "The Mimic"), 1e-6);
		assertNull(t.progressFor("3rd Age platebody").breakdown.get("Clue Scroll (Master)"));
	}

	@Test
	public void soakedPageIgnoresTheDuplicateReplacementRows() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleLoot("Reward pool (Tempoross)", 1, 1, new TestLevels());
		assertEquals(8000 / 149.0, oneIn(t, "Soaked page", "Reward pool (Tempoross)"), 0.01);
	}

	@Test
	public void royalTitansPagesOnlyRollsJustThePet() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Branda the Fire Queen", -1, 1, 0, new TestLevels(), java.util.Collections.singleton("Bran"));
		assertEquals(1, t.progressFor("Bran").rolls);
		assertEquals(0, t.progressFor("Fire element staff crown").rolls);
	}

	@Test
	public void sacrificeAndDestroyRollThePetAtDoubleRate() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMessage("You don't feel lucky during your sacrifice.", 1, levels);
		assertEquals(1500, oneIn(t, "Bran", "Royal Titans (Sacrifice)"), 1e-6);
		t.handleLoot(SkillingDrynessPlugin.ARAXXOR_DESTROY, 1, 10, levels);
		assertEquals(1500, oneIn(t, "Nid", "Araxxor (Destroy)"), 1e-6);
		assertEquals(0, t.progressFor("Araxyte fang").rolls);
	}

	@Test
	public void quetzinIsCountedFromExpertAndMasterSacksOnly() throws Exception
	{
		assertEquals(java.util.Arrays.asList("Hunters' loot sack (expert)", "Hunters' loot sack (master)"),
			tracker().rolledBy("Quetzin"));
	}

	@Test
	public void continuousActionsRollPerXpDrop() throws Exception
	{
		DrynessTracker t = tracker();
		TestLevels levels = new TestLevels();
		t.handleMenuClick("Chop", "Engorged bloodwood tree", 10048, 1, levels);
		t.handleXpDrop("WOODCUTTING", 5, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 9, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 13, 0, 10874, levels);
		assertEquals(3, t.progressFor("Beaver").breakdown.get("Engorged bloodwood tree").rolls);
		// A regular bloodwood tree is still one roll per click
		t.handleMenuClick("Chop", "Bloodwood tree", -1, 100, levels);
		t.handleXpDrop("WOODCUTTING", 104, 0, 10874, levels);
		t.handleXpDrop("WOODCUTTING", 108, 0, 10874, levels);
		assertEquals(1, t.progressFor("Beaver").breakdown.get("Bloodwood tree").rolls);
	}

	@Test
	public void shayzienCryptSkeletonsDontRollTheCatacombsTable() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Skeleton", 1, 5786, new TestLevels());
		assertEquals(0, t.progressFor("Ancient shard").rolls);
		t.handleNpcKill("Hill Giant", 2, 5786, new TestLevels());
		assertEquals(1, t.progressFor("Ancient shard").rolls);
	}

	@Test
	public void ordinarySlayerMonstersRollTheBattlestaffs() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Dust devil", 1, 12345, new TestLevels());
		assertEquals(4000, oneIn(t, "Dust battlestaff", "Dust devil"), 1e-6);
		t.handleNpcKill("Waterfiend", 2, 12345, new TestLevels());
		assertEquals(3000, oneIn(t, "Mist battlestaff", "Waterfiend"), 1e-6);
	}

	@Test
	public void wildernessGodWarsGoblinsRollTheEcumenicalKey() throws Exception
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Goblin", 1, 12190, new TestLevels());
		assertEquals(1, t.progressFor("Ecumenical key").rolls);
		// The regular God Wars Dungeon's goblins (Bandos) don't drop it
		t.handleNpcKill("Goblin", 2, 11347, new TestLevels());
		assertEquals(1, t.progressFor("Ecumenical key").rolls);
	}

	@Test
	public void moonKeyChestDoesNotRollTheHuascaSeed() throws Exception
	{
		DrynessTracker t = tracker();
		for (int i = 0; i < 5; i++)
		{
			t.handleLoot("Chest (Moon key)", 1, i * 10, new TestLevels());
		}
		assertEquals(5, t.progressFor("Helmet of the moon").rolls);
		assertEquals(0, t.progressFor("Huasca seed").rolls);
	}

	@Test
	public void onlyTheLevel221TzHaarKetRollsObsidianArmour() throws Exception
	{
		// wiki Obsidian armour: "only the level 221 TzHaar-Ket ... drop them"; both versions share the name
		DrynessTracker t = tracker();
		t.handleNpcKill("TzHaar-Ket", 149, 1, 9808, new TestLevels(), null);
		assertEquals(0, t.progressFor("Obsidian helmet").rolls);
		assertEquals("both levels drop the obsidian maul", 1, t.progressFor("Tzhaar-ket-om").rolls);
		t.handleNpcKill("TzHaar-Ket", 221, 2, 9808, new TestLevels(), null);
		assertEquals(1, t.progressFor("Obsidian helmet").rolls);
		assertEquals(2000, oneIn(t, "Obsidian helmet", "TzHaar-Ket (level 221)"), 1e-6);
		assertEquals(2, t.progressFor("Tzhaar-ket-om").rolls);
	}

	@Test
	public void onlyTheLevel110TerrorDogRollsTheBones()
	{
		// wiki Terror dog: long and curved bones are only on the level 110 drop table
		DrynessTracker t = trackerUnchecked();
		t.handleNpcKill("Terror dog", 100, 1, 0, new TestLevels(), null);
		assertEquals(0, t.progressFor("Long bone").rolls);
		t.handleNpcKill("Terror dog", 110, 2, 0, new TestLevels(), null);
		assertEquals(1, t.progressFor("Long bone").rolls);
	}

	@Test
	public void lostIronwoodCrateRollsTheDragonShortsword()
	{
		// wiki Lost ironwood crate: Retrieve gives Sailing XP; Dragon shortsword and Dragon metal sheet 1/8 each
		DrynessTracker t = trackerUnchecked();
		t.handleMenuClick("Retrieve", "Lost ironwood crate", -1, 10, new TestLevels());
		t.handleXpDrop("SAILING", 12, 0, 0, new TestLevels());
		assertEquals(1, t.progressFor("Dragon shortsword").rolls);
		assertEquals(8, oneIn(t, "Dragon shortsword", "Lost ironwood crate"), 1e-6);
		assertEquals(1, t.progressFor("Dragon metal sheet").rolls);
	}

	@Test
	public void strongholdOfSecurityPiecesRollOnFreeToPlayWorlds()
	{
		// wiki Flesh Crawler: members = No, and its free-to-play table has the Bottom of sceptre
		DrynessTracker t = trackerUnchecked();
		t.setMembersWorld(false);
		t.handleNpcKill("Flesh Crawler", 1, 0, new TestLevels());
		assertEquals(1, t.progressFor("Bottom of sceptre").rolls);
		assertEquals("members' rare drop table items still don't", 0, t.progressFor("Dragon spear").rolls);
	}

	@Test
	public void brutusRollsTheMooletaOnFreeToPlayWorlds()
	{
		// wiki Brutus: free-to-play, and "The mooleta's rarity is the same on both members' and free-to-play worlds";
		// the milk bucket, cow slippers and beef are members' items
		DrynessTracker t = trackerUnchecked();
		t.setMembersWorld(false);
		t.handleNpcKill("Brutus", 1, 0, new TestLevels());
		assertEquals(1, t.progressFor("Mooleta").rolls);
		assertEquals(0, t.progressFor("Cow slippers").rolls);
		assertEquals(0, t.progressFor("Bottomless milk bucket (empty)").rolls);
		assertEquals(0, t.progressFor("Beef").rolls);
	}

	@Test
	public void freeToPlayActivitiesNameRealTriggers()
	{
		// A label that matches no trigger would silently roll nothing on a free-to-play world
		Set<String> labels = new HashSet<>();
		for (SourceDefinition s : trackerUnchecked().getSources())
		{
			for (TriggerDefinition d : s.triggers)
			{
				labels.add(DrynessTracker.labelOf(d));
			}
		}
		for (String a : new String[]{"Brutus", "Mystery box", "Sandwich lady"})
		{
			assertTrue(a, labels.contains(a));
			assertTrue(a, DrynessTracker.F2P_ACTIVITIES.contains(a));
		}
	}

	@Test
	public void titheFarmHarvestRollsTheTangleroot()
	{
		// Assumed one roll per harvest (wiki Tangleroot: Tithe Farm base 7,494,389, action not given)
		DrynessTracker t = trackerUnchecked();
		TestLevels levels = new TestLevels();
		t.handleMenuClick("Harvest", "Logavano plant", -1, 1, levels);
		t.handleXpDrop("FARMING", 2, 0, 0, levels);
		assertEquals(1, t.progressFor("Tangleroot").breakdown.get("Tithe Farm (Logavano plant)").rolls);
	}

	@Test
	public void muspahKillsIncludeTheFrozenCachesChances()
	{
		// wiki Frozen cache: 1/25 per kill, 1/500 Venator shard and 2/500 Ancient icon when opened
		DrynessTracker t = trackerUnchecked();
		t.handleNpcKill("Phantom Muspah", 1, 0, new TestLevels());
		assertEquals(99.2, oneIn(t, "Venator shard", "Phantom Muspah"), 1e-6);
		assertEquals(49.6, oneIn(t, "Ancient icon", "Phantom Muspah"), 1e-6);
		assertEquals("a cache from a cache needs one first", 25, oneIn(t, "Frozen cache", "Phantom Muspah"), 1e-6);
	}

	@Test
	public void bagFullOfGemsRollsTheUncutOnyx()
	{
		DrynessTracker t = trackerUnchecked();
		t.handleLoot("Bag full of gems (Percy)", 1, 1, new TestLevels());
		assertEquals(1, t.progressFor("Uncut onyx").rolls);
		assertEquals(2500000, oneIn(t, "Uncut onyx", "Bag full of gems (Percy)"), 1e-3);
	}

	@Test
	public void tarnsLairZombiesStillRollTheRareDropTable()
	{
		// Zombie (Tarn's Lair) shares the default Zombie rate; the level gate must include its levels (wiki drop rows)
		DrynessTracker t = trackerUnchecked();
		t.handleNpcKill("Zombie", 70, 1, 0, new TestLevels(), null);
		assertEquals(1, t.progressFor("Dragon spear").rolls);
		// The level 13 zombies have no rare drop table
		t.handleNpcKill("Zombie", 13, 2, 0, new TestLevels(), null);
		assertEquals(1, t.progressFor("Dragon spear").rolls);
	}

	@Test
	public void goraksRollTheGemTable()
	{
		// wiki Gorak: "In most situations, goraks will always give a roll on the gem drop table"
		DrynessTracker t = trackerUnchecked();
		t.handleNpcKill("Gorak", 145, 1, 0, new TestLevels(), null);
		assertEquals(4096, oneIn(t, "Shield left half", "Gorak"), 1e-6);
	}

	@Test
	public void entranaCasketsRollOnlyTheItemsOnTheirEntranaTables()
	{
		// wiki Reward casket (easy), Rewards on Entrana: god pages, blessings, teleport scrolls...; no uniques or gear
		assertTrue(SkillingDrynessPlugin.entranaCasketItem("Holy blessing"));
		assertTrue(SkillingDrynessPlugin.entranaCasketItem("Saradomin page 1"));
		assertTrue(SkillingDrynessPlugin.entranaCasketItem("Purple sweets"));
		assertTrue(!SkillingDrynessPlugin.entranaCasketItem("Ranger boots"));
		assertTrue(!SkillingDrynessPlugin.entranaCasketItem("Black pickaxe"));
	}
}
