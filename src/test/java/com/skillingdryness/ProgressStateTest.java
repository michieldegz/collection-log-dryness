package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import com.skillingdryness.data.SourceDefinition;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** Saved progress and item names: renames, owned and seen items, streaks, config keys. */
public class ProgressStateTest extends TestSupport
{
	@Test
	public void itemNamesAreValidConfigKeys() throws Exception
	{
		// RuneLite's ConfigManager rejects keys containing ':' or starting with '$'
		for (String file : new String[]{"sources.json", "run_sources.json"})
		{
			try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream(file),
				StandardCharsets.UTF_8))
			{
				for (com.skillingdryness.data.SourceDefinition src : new Gson().fromJson(r, SourceDefinitions.class).sources)
				{
					for (String item : src.items)
					{
						assertEquals(item, false, item.contains(":") || item.startsWith("$"));
					}
				}
			}
		}
	}

	@Test
	public void caseOnlyRenamesMoveTheProgress() throws Exception
	{
		DrynessTracker t = tracker();
		Map<String, ItemProgress> saved = new HashMap<>();
		ItemProgress p = new ItemProgress();
		p.rolls = 500;
		saved.put("tanzanite fang", p);
		java.util.Set<String> moved = t.setProgress(saved);
		assertEquals(java.util.Collections.singleton("tanzanite fang"), moved);
		assertEquals(500, t.getProgress().get("Tanzanite fang").rolls);
	}

	@Test
	public void gameNamesOfTrackedItemsResolve() throws Exception
	{
		DrynessTracker t = tracker();
		// The collection log message and pop-up name the casket glory by its charges
		assertEquals("Amulet of glory (t)", t.canonicalName("Amulet of glory (t4)"));
		assertEquals("Imcando hammer", t.canonicalName("Imcando hammer (broken)"));
	}

	@Test
	public void aDropSeenOnlyInTheCollectionLogEndsTheStreak() throws Exception
	{
		DrynessTracker t = tracker();
		t.updateOwned("Quetzin", false, true);
		t.handleLoot("Hunters' loot sack (expert)", 1, 1, new TestLevels());
		// Got it on mobile: the log now shows it
		t.updateOwned("Quetzin", true, true);
		assertEquals(0, t.progressFor("Quetzin").rolls);
		assertEquals(java.util.Collections.singletonList(1L), t.progressFor("Quetzin").history);
	}

	@Test
	public void markingAnItemByHandKeepsItsRolls() throws Exception
	{
		DrynessTracker t = tracker();
		t.updateOwned("Quetzin", false, true);
		t.handleLoot("Hunters' loot sack (expert)", 1, 1, new TestLevels());
		t.updateOwned("Quetzin", true, false);
		t.updateOwned("Quetzin", false, false);
		assertEquals(1, t.progressFor("Quetzin").rolls);
		// The log read after an un-mark doesn't end the streak either
		t.updateOwned("Quetzin", true, true);
		assertEquals(1, t.progressFor("Quetzin").rolls);
	}

	@Test
	public void p06_renamedItemKeepsImportedCounts()
	{
		DrynessTracker t = synth();
		ItemProgress old = new ItemProgress();
		old.addImported("Small salvage", 1000, 1 / 2000.0);
		Map<String, ItemProgress> saved = new LinkedHashMap<>();
		saved.put("Sailors' amulet (inert)", old);
		t.setProgress(saved);
		Map<String, Long> imported = new HashMap<>();
		imported.put("Sailors' amulet (inert)|Small salvage", 1000L);
		t.setImportedCounts(imported);
		assertEquals(1000, t.progressFor("Sailors' amulet").rolls);
		long offered = t.importCandidates(Collections.singletonMap("Small salvage", 1000L), null, "lt", L).stream()
			.filter(c -> c.item.equals("Sailors' amulet")).mapToLong(c -> c.count).sum();
		assertEquals("already imported under the old name", 0, offered);
	}

	@Test
	public void p07_renamedItemLogSeenCanonicalised()
	{
		DrynessTracker t = synth();
		t.setOwned(new HashSet<>());
		t.setLogSeen(new HashSet<>(Collections.singletonList("Sailors' amulet (inert)")));
		assertTrue(t.getLogSeen().contains("Sailors' amulet"));
	}

	@Test
	public void p18_suffixCanonicalisation() throws Exception
	{
		DrynessTracker t = real();
		assertEquals("Trident of the Seas", t.canonicalName("Trident of the seas (full)"));
		assertEquals("Crawling hand (item)", t.canonicalName("crawling hand"));
		assertNull(t.canonicalName("Amulet of power"));
	}
}
