package com.skillingdryness;

import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** How many rolls an event counts: shared labels, amounts per roll, late drops, tick edge cases. */
public class RollCountingTest extends TestSupport
{
	@Test
	public void p10_salvageChatAndLootCountActivityOnce()
	{
		DrynessTracker t = synth();
		t.handleMessage("You sort through the small salvage.", 1, L);
		t.handleLoot("Small salvage", 1, 1, L);
		assertEquals(Long.valueOf(1), t.getActivityCounts().get("Small salvage"));
		assertEquals(1, t.progressFor("Hand").rolls);
		assertEquals(1, t.progressFor("Sailors' amulet").rolls);
	}

	@Test
	public void p14_onlyOneLateRollPerDrop()
	{
		DrynessTracker t = synth();
		t.recordObtained("Hand", 10, 3, true);
		t.handleNpcKill("Demon", 11, 0, L);
		t.handleNpcKill("Demon", 12, 0, L);
		assertEquals(1, t.progressFor("Hand").rolls);
		assertEquals(Long.valueOf(1), t.progressFor("Hand").history.get(0));
	}

	@Test
	public void p15_amountPerRollCarriesRemainder()
	{
		DrynessTracker t = synth();
		t.handleLoot("Offerings", 150, 1, L);
		t.handleLoot("Offerings", 50, 2, L);
		assertEquals(2, t.progressFor("Hand").rolls);
		// importing 250 offerings = 2 rolls, both tracked
		assertTrue(t.importCandidates(Collections.singletonMap("Offerings", 250L), null, "lt", L).stream()
			.noneMatch(c -> c.label.equals("Offerings")));
	}

	@Test
	public void p16_pendingItemMessageRollsOnce() throws Exception
	{
		DrynessTracker t = real();
		t.handleMessage("You reel in some salvage.", 1, L);
		t.noteItemsGained(Collections.singletonList("Small salvage"), 2);
		t.handleItemsGained(Collections.singletonList("Small salvage"), 2, L);
		t.noteItemsGained(Collections.singletonList("Small salvage"), 3);
		t.handleItemsGained(Collections.singletonList("Small salvage"), 3, L);
		assertEquals(1, t.progressFor("Soup").rolls);
	}

	@Test
	public void p19_tickGoingBackwardsCountsAsRecent()
	{
		DrynessTracker t = synth();
		t.handleMessage("You sort through the small salvage.", 100000, L);
		// conditional: only matters if the tick counter restarts without clearSession()
		assertTrue(t.rolledRecently("Sailors' amulet", 5, 2));
	}

	@Test
	public void r02_lootAmountZeroStillOneRoll()
	{
		DrynessTracker t = synth();
		t.handleLoot("Small salvage", 0, 1, L);
		t.handleLoot("Small salvage", -3, 2, L);
		assertEquals(2, t.progressFor("Hand").rolls);
	}
}
