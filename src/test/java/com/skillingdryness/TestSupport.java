package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.SourceDefinitions;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Shared test helpers: trackers built from the bundled data or a small synthetic source, and game states. */
abstract class TestSupport
{
	static class TestLevels implements DrynessTracker.Levels
	{
		final Map<Integer, Integer> varbits = new HashMap<>();
		String task;
		String awakened;
		boolean skulled;
		boolean ring;
		int team = 1;
		String bounty;
		int portTaskLevel;
		int combatLevel = -1;
		boolean entrana;

		@Override
		public boolean onEntrana()
		{
			return entrana;
		}

		int questPoints = 300;

		@Override
		public int questPoints()
		{
			return questPoints;
		}

		@Override
		public int combatLevel()
		{
			return combatLevel;
		}

		@Override
		public boolean onBountyTask(String npc)
		{
			return npc.equalsIgnoreCase(bounty);
		}

		@Override
		public int portTaskLevel()
		{
			return portTaskLevel;
		}

		@Override
		public int teamSize(String npc)
		{
			return team;
		}

		@Override
		public boolean skulled()
		{
			return skulled;
		}

		@Override
		public boolean ringOfWealth()
		{
			return ring;
		}

		@Override
		public boolean awakened(String npc)
		{
			return npc.equalsIgnoreCase(awakened);
		}

		@Override
		public int level(String skill)
		{
			return 80;
		}

		@Override
		public boolean hasMaxExperience(String skill)
		{
			return false;
		}

		@Override
		public int varbit(int id)
		{
			return varbits.getOrDefault(id, 0);
		}

		@Override
		public boolean onSlayerTask(String t)
		{
			return t.equalsIgnoreCase(task);
		}
	}

	static DrynessTracker tracker() throws Exception
	{
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			return new DrynessTracker(new Gson().fromJson(r, SourceDefinitions.class));
		}
	}

	static DrynessTracker trackerUnchecked()
	{
		try
		{
			return tracker();
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}

	static double oneIn(DrynessTracker t, String item, String label)
	{
		return t.progressFor(item).breakdown.get(label).averageOneIn();
	}

	static java.util.List<DrynessTracker.ImportCandidate> importOf(DrynessTracker t, String name, long n)
	{
		Map<String, Long> counts = new HashMap<>();
		counts.put(name, n);
		return t.importCandidates(counts, null, "test", new TestLevels());
	}

	static DrynessTracker.ImportCandidate line(java.util.List<DrynessTracker.ImportCandidate> c, String item)
	{
		return c.stream().filter(x -> x.getItem().equals(item)).findFirst().orElse(null);
	}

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
}
