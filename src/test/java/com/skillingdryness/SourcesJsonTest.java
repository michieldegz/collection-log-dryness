package com.skillingdryness;

import com.google.gson.Gson;
import com.skillingdryness.data.RollDefinition;
import com.skillingdryness.data.SourceDefinition;
import com.skillingdryness.data.SourceDefinitions;
import com.skillingdryness.data.TriggerDefinition;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.runelite.api.Skill;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Sanity checks on the bundled data file, so a typo there fails the build instead of silently not tracking.
 */
public class SourcesJsonTest
{
	@Test
	public void sourcesJsonIsValid() throws Exception
	{
		SourceDefinitions defs;
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("sources.json"),
			StandardCharsets.UTF_8))
		{
			defs = new Gson().fromJson(r, SourceDefinitions.class);
		}
		assertFalse("no sources", defs.sources.isEmpty());

		Set<String> ids = new HashSet<>();
		for (SourceDefinition source : defs.sources)
		{
			assertNotNull("source without id", source.id);
			assertTrue("duplicate id " + source.id, ids.add(source.id));
			assertNotNull(source.id + " has no name", source.name);
			if (source.iconSkill != null)
			{
				Skill.valueOf(source.iconSkill);
			}
			for (TriggerDefinition trigger : source.triggers)
			{
				boolean xpOnly = trigger.xp != null && trigger.menuOption == null;
				// A computed trigger without a loot event is rolled by the plugin itself (Soup per trawling attempt)
				boolean computedOnly = trigger.computed != null && trigger.loot == null && trigger.pattern == null
					&& trigger.npc == null && trigger.menuOption == null && trigger.xp == null;
				int kinds = (trigger.pattern != null ? 1 : 0) + (trigger.npc != null ? 1 : 0)
					+ (trigger.loot != null ? 1 : 0) + (trigger.menuOption != null ? 1 : 0) + (xpOnly ? 1 : 0)
					+ (computedOnly ? 1 : 0);
				assertEquals(source.id + ": a trigger needs exactly one of pattern, npc, loot, menuOption, xp or computed",
					1, kinds);
				if (trigger.menuOption != null)
				{
					assertNotNull(source.id + ": menu trigger needs a target", trigger.menuTarget);
					int confirmations = (trigger.xp != null ? 1 : 0) + (trigger.consumes != null ? 1 : 0)
						+ (trigger.gainsAny != null ? 1 : 0);
					assertEquals(source.id + ": menu trigger needs exactly one confirmation: xp, consumes or gainsAny",
						1, confirmations);

				}
				if (trigger.xp != null)
				{
					Skill.valueOf(trigger.xp);
				}
				// Without a label the NPC, event, menu target, skill or pattern names the trigger
				String label = DrynessTracker.labelOf(trigger);
				assertNotNull(source.id + ": trigger without label " + trigger.pattern, label);
				assertFalse(source.id + ": empty label", label.trim().isEmpty());
				Pattern p = Pattern.compile(trigger.pattern != null ? trigger.pattern : "", Pattern.CASE_INSENSITIVE);
				if (trigger.rollsGroup != null)
				{
					assertTrue(source.id + ": rollsGroup beyond groups in " + trigger.pattern,
						trigger.rollsGroup <= p.matcher("").groupCount());
				}
				assertFalse(source.id + ": trigger without rolls " + trigger.pattern, trigger.rolls.isEmpty());
				for (Map.Entry<String, RollDefinition> roll : trigger.rolls.entrySet())
				{
					RollDefinition d = roll.getValue();
					String where = source.id + "/" + roll.getKey();
					assertTrue(where + " must have exactly one of oneIn or base", (d.oneIn == null) != (d.base == null));
					if (d.oneIn != null)
					{
						assertTrue(where + " oneIn must be >= 1", d.oneIn >= 1);
					}
					else
					{
						assertNotNull(where + " pet roll needs a skill", d.skill);
						Skill.valueOf(d.skill);
						assertTrue(where + " base too small", d.base > 99 * 25);
					}
					assertTrue(where + " is not listed in the source's items", source.items.contains(roll.getKey()));
				}
			}
		}
		assertEquals(ids.size(), defs.sources.size());
	}

	@Test
	public void iconsAreOfTheUndamagedItems() throws Exception
	{
		try (Reader r = new InputStreamReader(SkillingDrynessPlugin.class.getResourceAsStream("item_ids.json"),
			StandardCharsets.UTF_8))
		{
			com.google.gson.JsonObject ids = new Gson().fromJson(r, com.google.gson.JsonObject.class);
			assertEquals(net.runelite.api.gameval.ItemID.BARROWS_AHRIM_HEAD, ids.get("Ahrim's hood").getAsInt());
			assertEquals(net.runelite.api.gameval.ItemID.DRAGON_PARRYINGDAGGER, ids.get("Dragon defender").getAsInt());
		}
	}
}
