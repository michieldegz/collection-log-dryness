package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PanelModelTest
{
	private static final String JSON = "{\"sources\":["
		+ "{\"id\":\"mining\",\"name\":\"Mining\",\"category\":\"Skilling\",\"items\":[\"Rock golem\"],\"triggers\":["
		+ "{\"label\":\"Pay-dirt\",\"pattern\":\"pay-dirt\",\"rolls\":{\"Rock golem\":{\"oneIn\":245000}}},"
		+ "{\"label\":\"Gold\",\"pattern\":\"gold\",\"rolls\":{\"Rock golem\":{\"oneIn\":294000}}}]},"
		+ "{\"id\":\"slayer\",\"name\":\"Slayer\",\"category\":\"Slayer\",\"items\":[\"Imbued heart\",\"Mithril boots\"],\"triggers\":["
		+ "{\"npc\":\"Greater abyssal demon\",\"rolls\":{\"Imbued heart\":{\"oneIn\":352}}},"
		+ "{\"npc\":\"Nuclear smoke devil\",\"rolls\":{\"Imbued heart\":{\"oneIn\":200}}},"
		+ "{\"npc\":\"Jelly\",\"rolls\":{\"Mithril boots\":{\"oneIn\":32}}}]},"
		+ "{\"id\":\"fishing\",\"name\":\"Fishing\",\"category\":\"Skilling\",\"items\":[\"Big shark\"],\"triggers\":["
		+ "{\"label\":\"Shark\",\"pattern\":\"shark\",\"rolls\":{\"Big shark\":{\"oneIn\":5000}}}]}"
		+ "]}";

	private static final DrynessTracker.Levels LEVELS = new DrynessTracker.Levels()
	{
		@Override
		public int level(String skill)
		{
			return 99;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}
	};

	private static List<PanelModel.SourceNode> model(DrynessTracker t)
	{
		Map<String, ItemProgress> snapshot = new HashMap<>();
		t.getProgress().forEach((k, v) -> snapshot.put(k, v.copy()));
		return PanelModel.build(t, snapshot, t.getOwned(), false, true);
	}

	private static DrynessTracker tracker()
	{
		DrynessTracker t = new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
		for (int i = 0; i < 300; i++)
		{
			t.handleNpcKill("Greater abyssal demon", i, 0, LEVELS);
		}
		for (int i = 0; i < 60; i++)
		{
			t.handleNpcKill("Nuclear smoke devil", i, 0, LEVELS);
		}
		t.handleNpcKill("Jelly", 1, 0, LEVELS);
		for (int i = 0; i < 1000; i++)
		{
			t.handleMessage("shark", i, LEVELS);
		}
		t.handleMessage("gold", 1, LEVELS);
		t.handleMessage("pay-dirt", 2, LEVELS);
		return t;
	}

	@Test
	public void currentSourceFirstThenDriest()
	{
		DrynessTracker t = tracker();
		// Last roll was pay-dirt: Mining first although it is the least dry
		List<PanelModel.SourceNode> m = model(t);
		assertEquals("mining", m.get(0).getId());
		assertEquals("slayer", m.get(1).getId());
		assertEquals("fishing", m.get(2).getId());

		t.handleMessage("shark", 2000, LEVELS);
		m = model(t);
		assertEquals("fishing", m.get(0).getId());
		assertEquals("slayer", m.get(1).getId());
		assertEquals("mining", m.get(2).getId());
	}

	@Test
	public void itemsDriestFirstAndActivitiesCurrentThenDriest()
	{
		DrynessTracker t = tracker();
		t.handleNpcKill("Nuclear smoke devil", 3000, 0, LEVELS);
		PanelModel.SourceNode slayer = model(t).get(0);
		assertEquals("slayer", slayer.getId());
		assertEquals("Imbued heart", slayer.getItems().get(0).getName());
		assertEquals("Mithril boots", slayer.getItems().get(1).getName());

		PanelModel.ItemNode heart = slayer.getItems().get(0);
		assertTrue(heart.isKills());
		assertEquals(2, heart.getActivities().size());
		// Current activity first even though the demon (300 kills at 1/352) is drier
		assertEquals("Nuclear smoke devil", heart.getActivities().get(0).getLabel());
		assertEquals("Greater abyssal demon", heart.getActivities().get(1).getLabel());
	}

	@Test
	public void singleActivityItemsHaveNoThirdLevelAndOwnedItemsAreHidden()
	{
		DrynessTracker t = tracker();
		t.updateOwned("Imbued heart", true);
		PanelModel.SourceNode slayer = model(t).stream().filter(s -> s.getId().equals("slayer")).findFirst().get();
		assertEquals(1, slayer.getItems().size());
		assertEquals("Mithril boots", slayer.getItems().get(0).getName());
		assertTrue(slayer.getItems().get(0).getActivities().isEmpty());
		assertEquals(Collections.emptyList(), PanelModel.build(t, new HashMap<>(), new HashSet<>(), false, true));
	}

	@Test
	public void groupsLikeTheCollectionLogTabsCurrentFirstThenDriest()
	{
		DrynessTracker t = tracker();
		// Current activity is pay-dirt (Skilling), although Slayer is drier
		List<PanelModel.GroupNode> groups = PanelModel.group(t, model(t), t.getLastSourceId());
		assertEquals("Skilling", groups.get(0).getName());
		assertEquals(2, groups.get(0).getSources().size());
		assertEquals("Slayer", groups.get(1).getName());
		assertEquals(2, groups.get(0).itemCount());
		assertEquals(2, groups.get(1).itemCount());
		assertEquals("group:Slayer", groups.get(1).getId());
	}
}
