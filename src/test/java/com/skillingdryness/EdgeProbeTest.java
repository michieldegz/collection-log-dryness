package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class EdgeProbeTest
{
	static DrynessTracker.Levels L = new DrynessTracker.Levels()
	{
		public int level(String s) { return 80; }
		public boolean hasMaxExperience(String s) { return false; }
	};

	static DrynessTracker.Levels with(Map<String, Double> chances, double contribution, long kc)
	{
		return new DrynessTracker.Levels()
		{
			public int level(String s) { return 80; }
			public boolean hasMaxExperience(String s) { return false; }
			public Map<String, Double> computedChances(String m) { return chances; }
			public double contribution(String n) { return contribution; }
			public long killCount(String n) { return kc; }
		};
	}

	static DrynessTracker real() throws Exception
	{
		Gson g = new Gson();
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"), StandardCharsets.UTF_8);
			Reader r2 = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("run_sources.json"), StandardCharsets.UTF_8))
		{
			SourceDefinitions d = g.fromJson(r, SourceDefinitions.class);
			d.sources.addAll(g.fromJson(r2, SourceDefinitions.class).sources);
			return new DrynessTracker(d);
		}
	}

	static final String JSON = "{\"sources\":[{\"id\":\"s\",\"name\":\"S\",\"category\":\"Slayer\",\"items\":[\"Hand\",\"Sailors' amulet\"],"
		+ "\"triggers\":[{\"npc\":\"Demon\",\"label\":\"Demon\",\"rolls\":{\"Hand\":{\"oneIn\":100}}},"
		+ "{\"pattern\":\"^You sort through the small salvage\",\"label\":\"Small salvage\",\"rolls\":{\"Sailors' amulet\":{\"oneIn\":2000}}},"
		+ "{\"loot\":\"Small salvage\",\"label\":\"Small salvage\",\"rolls\":{\"Hand\":{\"oneIn\":750}}},"
		+ "{\"loot\":\"Offerings\",\"label\":\"Offerings\",\"amountPerRoll\":100,\"rolls\":{\"Hand\":{\"oneIn\":10}}},"
		+ "{\"computed\":\"m\",\"label\":\"Comp\",\"rolls\":{\"Hand\":{\"oneIn\":3}}},"
		+ "{\"npc\":\"Boss\",\"label\":\"Boss\",\"contributionItems\":[\"Hand\"],\"rolls\":{\"Hand\":{\"oneIn\":100}}}"
		+ "]}]}";

	static DrynessTracker synth()
	{
		return new DrynessTracker(new Gson().fromJson(JSON, SourceDefinitions.class));
	}

	// ---- 1. catch-up resurrects dismissed rolls
	@Test
	public void p01_catchUpDoesNotResurrectDismissedRolls()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		assertEquals(500, t.catchUp("Demon", 500, 0, L).get(0).count);
		assertTrue(t.removeEarlierRolls("Hand", "Demon"));
		// One kill without its loot event (filled quietly by the plugin)
		t.catchUp("Demon", 501, 0, L);
		assertEquals(1, t.progressFor("Hand").rolls);
		// The next kill-count message
		t.handleNpcKill("Demon", 10, 0, L);
		t.catchUp("Demon", 502, 0, L);
		assertEquals("dismissed 500 must stay dismissed", 2, t.progressFor("Hand").rolls);
	}

	// ---- 2. manual re-add after dismiss is subtracted twice by catch-up
	@Test
	public void p02_manualAddAfterDismissNotSubtractedTwice()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.catchUp("Demon", 500, 0, L);
		t.removeEarlierRolls("Hand", "Demon");
		t.addEarlierRolls("Hand", "Demon", 500, 0.01);
		// 1000 kills now, none of the extra 500 tracked
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
	}

	// ---- 3. DT2 / Nex: catch-up skips items that have a fixed rate
	@Test
	public void p03_catchUpFillsFixedRateItemsOfDt2Boss() throws Exception
	{
		DrynessTracker t = real();
		t.updateOwned("Baron", false);
		t.updateOwned("Ice quartz", false);
		List<DrynessTracker.ImportCandidate> added = t.catchUp("Duke Sucellus", 300, 0, L);
		assertTrue("Baron (fixed 1/2500) should be caught up", added.stream().anyMatch(c -> c.item.equals("Baron")));
	}

	@Test
	public void p04_catchUpLeavesNexlingToImportBecauseItScalesWithTheShare() throws Exception
	{
		// wiki Nex: the Nexling's chance is "affected by their contribution", so past kills' rate isn't known
		DrynessTracker t = real();
		t.updateOwned("Nexling", false);
		List<DrynessTracker.ImportCandidate> added = t.catchUp("Nex", 100, 0, L);
		assertTrue(added.stream().noneMatch(c -> c.item.equals("Nexling")));
	}

	// ---- 5. Loot Tracker received names are not canonicalised
	@Test
	public void p05_importSeesReceivedItemUnderGameName() throws Exception
	{
		DrynessTracker t = real();
		Map<String, Set<String>> received = new HashMap<>();
		received.put("Kraken", new HashSet<>(Collections.singletonList("Trident of the seas (full)")));
		received.put("Crawling Hand", new HashSet<>(Collections.singletonList("Crawling hand")));
		Map<String, Long> counts = new HashMap<>();
		counts.put("Kraken", 2000L);
		counts.put("Crawling Hand", 600L);
		for (DrynessTracker.ImportCandidate c : t.importCandidates(counts, received, "lt", L))
		{
			if (c.item.equals("Trident of the Seas") || c.item.equals("Crawling hand (item)"))
			{
				assertTrue(c.item + " was received per Loot Tracker", c.alreadyHave);
			}
		}
	}

	// ---- 6. renamed item: importedCounts/logSeen not migrated -> import counted twice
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

	// ---- 8/9. Formatting edges
	@Test
	public void p08_percentJustBelowCapNotShownAs100()
	{
		assertNotEquals("100.0%", Format.percent(0.99955));
	}

	@Test
	public void p09_rateJustBelowTenKeepsFormat()
	{
		assertNotEquals("10.00x", Format.rate(9.996));
	}

	// ---- below: probes expected to pass (fine)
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
		assertEquals(1.0 / 50, t.progressFor("Ice quartz").expected, 1e-12);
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
	public void p17_importThenCatchUpNoDouble()
	{
		DrynessTracker t = synth();
		t.updateOwned("Hand", false);
		t.applyImports(t.importCandidates(Collections.singletonMap("Demon", 900L), null, "lt", L));
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
		t.catchUp("Demon", 1000, 0, L);
		assertEquals(1000, t.progressFor("Hand").rolls);
	}

	@Test
	public void p18_suffixCanonicalisation() throws Exception
	{
		DrynessTracker t = real();
		assertEquals("Trident of the Seas", t.canonicalName("Trident of the seas (full)"));
		assertEquals("Crawling hand (item)", t.canonicalName("crawling hand"));
		assertNull(t.canonicalName("Amulet of power"));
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
	public void p20_formatEdges()
	{
		assertEquals("?", Format.percent(Double.NaN));
		assertEquals("0x", Format.rate(-1));
		assertEquals("9.9k", Format.compact(9999));
		assertEquals("1 in 0", Format.oneIn(Double.NaN));
	}
}
