package com.skillingdryness;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

/** What the side panel shows: now, driest, and which pages. With the bundled data. */
public class PanelOverviewTest extends TestSupport
{
	private DrynessTracker t;
	private final CurrentActivity current = new CurrentActivity();
	private int tick;

	@Before
	public void setUp() throws Exception
	{
		t = real();
	}

	private void rolled(List<com.skillingdryness.data.SourceDefinition> pages)
	{
		Set<String> ids = pages.stream().map(p -> p.id).collect(Collectors.toSet());
		current.rolled(InfoBoxes.activityKeys(ids, t.getEventActivities()), t.getEventItems(), t.getEventActivities());
	}

	private void kill(String npc, int n)
	{
		for (int i = 0; i < n; i++)
		{
			rolled(t.handleNpcKill(npc, tick += 5, 0, new TestLevels()));
		}
	}

	private PanelOverview view(boolean allPages)
	{
		Map<String, ItemProgress> snapshot = new HashMap<>();
		t.getProgress().forEach((k, v) -> snapshot.put(k, v.copy()));
		Set<String> owned = new HashSet<>(t.getOwned());
		return PanelOverview.of(t, PanelModel.group(t, PanelModel.build(t, snapshot, owned, false, true),
			t.getCurrentSources(), owned), current, allPages);
	}

	private Set<String> pages(PanelOverview v)
	{
		return v.getGroups().stream().flatMap(g -> g.getSources().stream()).map(PanelModel.SourceNode::getName)
			.collect(Collectors.toSet());
	}

	private static List<String> items(PanelOverview.Now now)
	{
		return now.getItems().stream().map(PanelModel.ItemNode::getName).collect(Collectors.toList());
	}

	@Test
	public void pagesThatOnlyShareAnItemArentListed()
	{
		kill("Abyssal demon", 500);
		assertTrue(pages(view(false)).contains("Slayer"));
		assertFalse("whip rolls from abyssal demons", pages(view(false)).contains("Abyssal Sire"));
		assertTrue("every page, when asked for", pages(view(true)).contains("Abyssal Sire"));
		kill("Abyssal Sire", 1);
		assertTrue(pages(view(false)).contains("Abyssal Sire"));
	}

	@Test
	public void bossesNamedDifferentlyFromTheirPageCount()
	{
		kill("Branda the Fire Queen", 1);
		kill("Phosani's Nightmare", 1);
		assertTrue(pages(view(false)).containsAll(Arrays.asList("Royal Titans", "The Nightmare")));
	}

	@Test
	public void importedKillsCountAsDone()
	{
		t.applyImports(importOf(t, "Zulrah", 400));
		assertTrue(pages(view(false)).contains("Zulrah"));
	}

	@Test
	public void noItemWithRollsDisappears() throws Exception
	{
		// Every monster in the data, one at a time: whatever it rolls is listed somewhere
		Set<String> npcs = new HashSet<>();
		t.getSources().forEach(s -> s.triggers.forEach(d ->
		{
			if (d.npc != null)
			{
				npcs.add(d.npc);
			}
		}));
		for (String npc : npcs)
		{
			t = real();
			kill(npc, 1);
			Set<String> shown = view(false).getGroups().stream().flatMap(g -> g.getSources().stream())
				.flatMap(s -> s.getItems().stream()).map(PanelModel.ItemNode::getName).collect(Collectors.toSet());
			assertEquals(npc, t.getProgress().keySet(), shown);
		}
	}

	@Test
	public void nowIsTheBossWithItsKillsAndTheChanceOfAnythingNext()
	{
		assertNull(view(false).getNow());
		kill("Vorkath", 640);
		PanelOverview.Now now = view(false).getNow();
		assertEquals("Vorkath", now.getTitle());
		assertNull(now.getPage());
		assertEquals("640 kills", now.getCount());
		double none = 1;
		for (PanelModel.ItemNode i : now.getItems())
		{
			none *= Math.pow(1 - 1 / i.getProgress().averageOneIn(), 100);
		}
		assertEquals(1 - none, now.getNextAny(), 1e-6);
	}

	@Test
	public void nowOnTheSlayerPageIsTheMonster()
	{
		kill("Abyssal demon", 30);
		kill("Gargoyle", 20);
		PanelOverview.Now now = view(false).getNow();
		assertEquals("Gargoyle", now.getTitle());
		assertEquals("Slayer", now.getPage());
		assertEquals("20 kills", now.getCount());
		assertTrue(items(now).contains("Granite maul"));
		assertFalse("the demons' item", items(now).contains("Abyssal whip"));
		// In the data on the Abyssal Sire's page
		kill("Abyssal demon", 1);
		now = view(false).getNow();
		assertEquals("Abyssal demon", now.getTitle());
		assertEquals("Slayer", now.getPage());
		assertTrue(items(now).contains("Abyssal whip"));
	}

	@Test
	public void nowPutsVeryCommonItemsLastAndTheyDontMakeAPageDry()
	{
		for (int i = 0; i < 30; i++)
		{
			rolled(t.handleLoot("Lunar Chest", 1, tick += 5, new TestLevels()));
		}
		PanelOverview v = view(false);
		List<String> items = items(v.getNow());
		// 1/1.59: after 30 chests nearly everybody has it
		assertEquals("Atlatl dart", items.get(items.size() - 1));
		PanelModel.SourceNode moons = v.getGroups().get(0).getSources().get(0);
		assertEquals("Moons of Peril", moons.getName());
		assertTrue("the page's own rare items: " + moons.getHighestChance(), moons.getHighestChance() < 0.5);
		assertEquals(0, moons.getDry());
		assertTrue(v.getDriest().stream().noneMatch(d -> d.getItem().getName().equals("Atlatl dart")));
	}

	@Test
	public void driestAreTheRareItemsWithTheHighestChanceOnceEach()
	{
		kill("Abyssal demon", 900);
		kill("Vorkath", 300);
		List<PanelOverview.DryItem> driest = view(false).getDriest();
		assertEquals(PanelOverview.DRIEST, driest.size());
		PanelOverview.DryItem whip = driest.stream().filter(d -> d.getItem().getName().equals("Abyssal whip")).findFirst()
			.orElseThrow(AssertionError::new);
		assertEquals("Slayer", whip.getPage());
		for (int i = 1; i < driest.size(); i++)
		{
			assertTrue(driest.get(i - 1).getItem().getProgress().chanceToHaveByNow()
				>= driest.get(i).getItem().getProgress().chanceToHaveByNow());
		}
		assertEquals(5, driest.stream().map(d -> d.getItem().getName()).distinct().count());
		t.updateOwned("Abyssal whip", true);
		assertTrue(view(false).getDriest().stream().noneMatch(d -> d.getItem().getName().equals("Abyssal whip")));
	}

	@Test
	public void anotherActivityReplacesNowAndTheSameOneAddsToIt()
	{
		current.rolled(new HashSet<>(Arrays.asList("sailing", "activity:Haddock")), Collections.singletonList("Heron"),
			Collections.singleton("Haddock"));
		current.rolled(new HashSet<>(Arrays.asList("sailing", "activity:Trawling attempt")),
			Collections.singletonList("Soup"), Collections.singleton("Trawling attempt"));
		assertEquals(new HashSet<>(Arrays.asList("Heron", "Soup")), current.getItems());
		current.rolled(new HashSet<>(Arrays.asList("zulrah", "activity:Zulrah")), Collections.singletonList("Magic fang"),
			Collections.singleton("Zulrah"));
		assertEquals(Collections.singleton("Magic fang"), current.getItems());
	}

	@Test
	public void longListsShowTheFirstItems()
	{
		assertEquals(10, DrynessPanel.shown(108, 10, false));
		assertEquals(108, DrynessPanel.shown(108, 10, true));
		assertEquals("not worth a click", 12, DrynessPanel.shown(12, 10, false));
	}
}
