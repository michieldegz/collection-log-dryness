package com.skillingdryness;

import com.skillingdryness.data.RollDefinition;
import com.skillingdryness.data.TriggerDefinition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.runelite.api.gameval.VarbitID;

/**
 * The steps that turn a trigger's rates into the rates of one roll right now, applied in declaration order by
 * {@link #rollsNow}. Each step only reads its own fields of the trigger and the game state, and returns new rates
 * without changing its input.
 */
enum RollModifier
{
	/** Awakened boss versions: the listed uniques are three times as common. */
	AWAKENED
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.awakenedItems != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.awakened(d.npc))
				{
					return rolls;
				}
				Map<String, RollDefinition> boosted = new LinkedHashMap<>(rolls);
				for (String item : d.awakenedItems)
				{
					RollDefinition r = rolls.get(item);
					if (r != null && r.oneIn != null)
					{
						boosted.put(item, oneIn(r.oneIn / AWAKENED_FACTOR));
					}
				}
				return boosted;
			}
		},

	/** Fought under a contract (Yama): its own rates, and usually no standard table. */
	BOSS_CONTRACT
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.bossContracts != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				String contract = levels.bossContract(d.npc);
				if (contract == null)
				{
					return rolls;
				}
				TriggerDefinition.BossContracts c = d.bossContracts;
				Map<String, RollDefinition> changed = new LinkedHashMap<>(rolls);
				if (c.standardTable != null && (c.keepsStandardTable == null
					|| c.keepsStandardTable.stream().noneMatch(contract::equalsIgnoreCase)))
				{
					changed.keySet().removeAll(c.standardTable);
				}
				if (c.rolls != null)
				{
					c.rolls.forEach((name, own) ->
					{
						if (name.equalsIgnoreCase(contract))
						{
							changed.putAll(own);
						}
					});
				}
				return changed;
			}
		},

	/** On the trigger's Slayer task: the on-task rates replace the others. */
	SLAYER_TASK
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.slayerTask != null && d.onTaskRolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.onSlayerTask(d.slayerTask) || (d.exceptSlayerMaster != null
					&& levels.varbit(VarbitID.SLAYER_MASTER) == d.exceptSlayerMaster))
				{
					return rolls;
				}
				Map<String, RollDefinition> onTask = new LinkedHashMap<>(rolls);
				onTask.putAll(d.onTaskRolls);
				return onTask;
			}
		},

	/** A casket opened on Entrana: without weapons, armour and uniques the other rewards come up more. */
	ENTRANA
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.entranaFactor != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.onEntrana())
				{
					return rolls;
				}
				Map<String, Double> factors = new LinkedHashMap<>();
				rolls.keySet().forEach(item -> factors.put(item, d.entranaFactor));
				return scaled(rolls, factors);
			}
		},

	/** A Slayer task from Mortimer with more superior uniques: their tables are hit that much more often. */
	SUPERIOR_UNIQUES
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.superiorUniques != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (levels.varbit(VarbitID.SLAYER_MODIFIER_ID) != SUPERIOR_CHANCE_MODIFIER)
				{
					return rolls;
				}
				double bonus = levels.varbit(VarbitID.SLAYER_MODIFIER_VALUE) / 100.0;
				Map<String, RollDefinition> boosted = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, Double> e : d.superiorUniques.entrySet())
				{
					RollDefinition r = rolls.get(e.getKey());
					if (r != null && r.oneIn != null)
					{
						boosted.put(e.getKey(), oneIn(1 / (1 / r.oneIn + bonus / e.getValue())));
					}
				}
				return boosted;
			}
		},

	/** On a Sailing bounty task for the monster: the boosted rates replace the others. */
	BOUNTY_TASK
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.bountyRolls != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.onBountyTask(d.npc))
				{
					return rolls;
				}
				Map<String, RollDefinition> boosted = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, RollDefinition> e : d.bountyRolls.entrySet())
				{
					if (boosted.containsKey(e.getKey()))
					{
						boosted.put(e.getKey(), e.getValue());
					}
				}
				return boosted;
			}
		},

	/** A finished port task of a known level: the rate for that level instead of the assumed one. */
	PORT_TASK_LEVEL
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.portTaskLevelRolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				int level = levels.portTaskLevel();
				if (level <= 0)
				{
					return rolls;
				}
				Map<String, RollDefinition> scaled = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, TriggerDefinition.LevelRange> e : d.portTaskLevelRolls.entrySet())
				{
					if (scaled.containsKey(e.getKey()))
					{
						scaled.put(e.getKey(), oneIn(portTaskOneIn(e.getValue(), level)));
					}
				}
				return scaled;
			}
		},

	/** Rates that change once the player owns an item (the Unsired after the Abyssal orphan). */
	OWNED_ROLLS
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.ownedRolls != null && d.ownedRolls.item != null && d.ownedRolls.rolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!owned.test(d.ownedRolls.item))
				{
					return rolls;
				}
				Map<String, RollDefinition> changed = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, RollDefinition> e : d.ownedRolls.rolls.entrySet())
				{
					// Only items this roll still has (a step before may have removed some)
					if (changed.containsKey(e.getKey()))
					{
						changed.put(e.getKey(), e.getValue());
					}
				}
				return changed;
			}
		},

	/** A trawl catch at a mixed shoal: that shoal's whole rare-fish table replaces the fish's own. */
	MIXED_SHOAL
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.shoalRolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				String shoal = levels.trawlShoal();
				Map<String, RollDefinition> mixed = shoal == null ? null : d.shoalRolls.get(shoal);
				return mixed == null ? rolls : new LinkedHashMap<>(mixed);
			}
		},

	/** A rate chosen by how many of the listed varbits are set (Atlatl darts by Moons defeated), or by the highest tier. */
	VARBIT_COUNT
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.varbitCountRolls != null && d.varbitCountRolls.varbits != null
					&& d.varbitCountRolls.oneIn != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				int set = 0;
				int position = 0;
				Integer tierValue = d.varbitCountRolls.tierValue;
				for (Integer v : d.varbitCountRolls.varbits)
				{
					position++;
					if (v == null)
					{
						continue;
					}
					if (tierValue != null && levels.varbit(v) == tierValue)
					{
						set = position;
					}
					else if (tierValue == null && levels.varbit(v) != 0)
					{
						set++;
					}
				}
				if (set == 0)
				{
					return rolls;
				}
				Map<String, RollDefinition> counted = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, List<Double>> e : d.varbitCountRolls.oneIn.entrySet())
				{
					List<Double> byCount = e.getValue();
					if (rolls.containsKey(e.getKey()) && byCount != null && !byCount.isEmpty())
					{
						counted.put(e.getKey(), oneIn(byCount.get(Math.min(set, byCount.size()) - 1)));
					}
				}
				return counted;
			}
		},

	/**
	 * Rates that change when a varbit is set, usually an achievement diary. With {@code only}, the items can't drop
	 * at all without it (Chompy chick without the elite Western Provinces diary).
	 */
	VARBIT
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.varbitRolls != null && d.varbitRolls.rolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				boolean set = levels.varbit(d.varbitRolls.varbit) != 0;
				if (!set && !d.varbitRolls.only)
				{
					return rolls;
				}
				Map<String, RollDefinition> result = new LinkedHashMap<>(rolls);
				if (set)
				{
					result.putAll(d.varbitRolls.rolls);
				}
				else
				{
					result.keySet().removeAll(d.varbitRolls.rolls.keySet());
				}
				return result;
			}
		},

	/** Wearing a ring of wealth: the rare drop table rates with the ring replace the others. */
	RING_OF_WEALTH
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.ringOfWealthRolls != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.ringOfWealth())
				{
					return rolls;
				}
				Map<String, RollDefinition> ring = new LinkedHashMap<>(rolls);
				ring.putAll(d.ringOfWealthRolls);
				return ring;
			}
		},

	/** Skulled: the listed rates are multiplied by their factor (Wilderness bosses, revenants). */
	SKULLED
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.skulledFactor != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				if (!levels.skulled())
				{
					return rolls;
				}
				return scaled(rolls, d.skulledFactor);
			}
		},

	/** A level of the monster with its own rates (the level 146 Araxyte's boots are twice as common). */
	COMBAT_LEVEL
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.combatLevelFactor != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				Map<String, Double> factors = d.combatLevelFactor.get(String.valueOf(levels.combatLevel()));
				return factors == null ? rolls : scaled(rolls, factors);
			}
		},

	/**
	 * Bad luck protection: the chance grows linearly with the kill count up to the best rate, until the player has
	 * the item (then the base rate again).
	 */
	BAD_LUCK_PROTECTION
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.badLuckProtection != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				long kc = levels.killCount(d.npc);
				Map<String, RollDefinition> scaled = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, TriggerDefinition.BadLuck> e : d.badLuckProtection.entrySet())
				{
					RollDefinition r = rolls.get(e.getKey());
					if (r == null || r.oneIn == null || kc <= 0 || owned.test(e.getKey()))
					{
						continue;
					}
					TriggerDefinition.BadLuck b = e.getValue();
					double p0 = 1 / r.oneIn;
					double p = p0 + (1 / b.bestOneIn - p0) * Math.min(kc, b.killCount) / b.killCount;
					scaled.put(e.getKey(), oneIn(1 / p));
				}
				return scaled;
			}
		},

	/** Items guaranteed from a kill count on, until owned (the Rite of vile transference at 100 Yama kills). */
	KILL_COUNT_GUARANTEE
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.guaranteedAtKillCount != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				Map<String, RollDefinition> changed = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, TriggerDefinition.KillCountGuarantee> e : d.guaranteedAtKillCount.entrySet())
				{
					TriggerDefinition.KillCountGuarantee g = e.getValue();
					if (changed.containsKey(e.getKey()) && g.npc != null && !owned.test(e.getKey())
						&& levels.killCount(g.npc) >= g.killCount)
					{
						changed.put(e.getKey(), oneIn(1));
					}
				}
				return changed;
			}
		},

	/**
	 * Group bosses: the listed items' chance scales with the player's damage share, never rarer than
	 * {@code contributionMaxOneIn}. No share at all is no chance.
	 */
	CONTRIBUTION
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.contributionItems != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				double share = Math.max(0, Math.min(1, levels.contribution(d.npc)));
				if (share >= 1)
				{
					return rolls;
				}
				Map<String, RollDefinition> scaled = new LinkedHashMap<>(rolls);
				for (String item : d.contributionItems)
				{
					RollDefinition r = rolls.get(item);
					if (r != null && r.oneIn != null)
					{
						double n = share <= 0 ? Double.POSITIVE_INFINITY : r.oneIn / share;
						Double cap = d.contributionMaxOneIn == null ? null : d.contributionMaxOneIn.get(item);
						if (cap != null && share > 0)
						{
							n = Math.min(n, cap);
						}
						scaled.put(item, oneIn(n));
					}
				}
				return scaled;
			}
		},

	/** The Nightmare with more than 5 players: a chance at a second roll of the unique tables. */
	SECOND_ROLL
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.secondRollAbove != null && d.contributionItems != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				// wiki The Nightmare: "(partySize - 5)%, clamped between 0 and 75 percent"
				double second = Math.min(levels.teamSize(d.npc) - d.secondRollAbove, 75) / 100.0;
				if (second <= 0)
				{
					return rolls;
				}
				Map<String, RollDefinition> twice = new LinkedHashMap<>(rolls);
				for (String item : d.contributionItems)
				{
					RollDefinition r = rolls.get(item);
					if (r != null && r.oneIn != null && !Double.isInfinite(r.oneIn))
					{
						double p = 1 / r.oneIn;
						twice.put(item, oneIn(1 / (1 - (1 - p) * (1 - second * p))));
					}
				}
				return twice;
			}
		},

	/** Yama in a duo: with a smaller share the unique and dossier rolls miss more often, so the later ones come up more. */
	AFTER_CONTRIBUTION
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.afterContribution != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				double share = Math.max(0, Math.min(1, levels.contribution(d.npc)));
				double factor = 1;
				for (Double n : d.afterContribution.before)
				{
					factor *= (1 - 1 / n) / (1 - share / n);
				}
				Map<String, Double> factors = new LinkedHashMap<>();
				for (String item : d.afterContribution.items)
				{
					factors.put(item, factor);
				}
				return factor == 1 ? rolls : scaled(rolls, factors);
			}
		},

	/** Rates per player in the fight (1 in rate × team size), never rarer than {@code contributionMaxOneIn}. */
	TEAM_SIZE
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.teamSizeOneIn != null && d.npc != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				int team = Math.max(1, levels.teamSize(d.npc));
				Map<String, RollDefinition> byTeam = new LinkedHashMap<>(rolls);
				for (Map.Entry<String, Double> e : d.teamSizeOneIn.entrySet())
				{
					if (rolls.containsKey(e.getKey()) && e.getValue() != null && e.getValue() > 0)
					{
						double n = e.getValue() * team;
						Double cap = d.contributionMaxOneIn == null ? null : d.contributionMaxOneIn.get(e.getKey());
						if (cap != null)
						{
							n = Math.min(n, cap);
						}
						byTeam.put(e.getKey(), oneIn(n));
					}
				}
				return byTeam;
			}
		},

	/** Outfit pieces given one at a time: only the pieces that can come next roll. Last, as it uses the final rates. */
	PIECE_SETS
		{
			@Override
			boolean appliesTo(TriggerDefinition d)
			{
				return d.pieceSets != null;
			}

			@Override
			Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
				DrynessTracker.Levels levels, Predicate<String> owned)
			{
				return pieceSetRolls(d.pieceSets, rolls, levels, owned);
			}
		};

	/** Wiki Vardorvis: "Roll 1/136 for the tradeable unique drop table (3/136 for awakened variant)". */
	static final double AWAKENED_FACTOR = 3;
	/** The game's slayer_modifiers table: id 4, shown as "+N% Superior unique chance" with N the value varbit. */
	static final int SUPERIOR_CHANCE_MODIFIER = 4;

	/** Whether the trigger has this step's fields at all. */
	abstract boolean appliesTo(TriggerDefinition d);

	/** The rates after this step; {@code rolls} itself when the step changes nothing now. */
	abstract Map<String, RollDefinition> apply(TriggerDefinition d, Map<String, RollDefinition> rolls,
		DrynessTracker.Levels levels, Predicate<String> owned);

	/**
	 * The rolls of a trigger right now. Computed models (raids, Barrows...) give their own chances. Otherwise the base
	 * rates (per varbit value for state-dependent rates, else the fixed ones) go through every step in order.
	 */
	static Map<String, RollDefinition> rollsNow(TriggerDefinition d, DrynessTracker.Levels levels,
		Predicate<String> owned)
	{
		if (d.computed != null)
		{
			return computedRolls(d, levels);
		}
		Map<String, RollDefinition> rolls = d.rolls;
		if (d.varbit != null && d.rollsByVarbit != null)
		{
			rolls = d.rollsByVarbit.get(String.valueOf(levels.varbit(d.varbit)));
			if (rolls == null)
			{
				return Collections.emptyMap();
			}
		}
		if (d.minContribution != null && d.npc != null && levels.contribution(d.npc) < d.minContribution)
		{
			// Below the minimum contribution only a junk table instead of all the others (wiki Yama)
			return new LinkedHashMap<>();
		}
		for (RollModifier step : values())
		{
			if (step.appliesTo(d))
			{
				rolls = step.apply(d, rolls, levels, owned);
			}
		}
		return rolls;
	}

	private static Map<String, RollDefinition> computedRolls(TriggerDefinition d, DrynessTracker.Levels levels)
	{
		Map<String, Double> chances = levels.computedChances(d.computed);
		Map<String, RollDefinition> rolls = new LinkedHashMap<>();
		if (chances != null)
		{
			for (String item : d.rolls.keySet())
			{
				Double p = chances.get(item);
				if (p != null && p > 0 && p <= 1)
				{
					rolls.put(item, oneIn(1 / p));
				}
			}
		}
		return rolls;
	}

	/** The rolls of outfit pieces given one at a time: only the pieces that can come next roll. */
	static Map<String, RollDefinition> pieceSetRolls(List<TriggerDefinition.PieceSet> sets,
		Map<String, RollDefinition> rolls, DrynessTracker.Levels levels, Predicate<String> owned)
	{
		boolean anyGate = false;
		for (TriggerDefinition.PieceSet set : sets)
		{
			anyGate |= set.varbit != null && levels.varbit(set.varbit) > 0;
		}
		Map<String, RollDefinition> result = new LinkedHashMap<>(rolls);
		for (TriggerDefinition.PieceSet set : sets)
		{
			if (set.items == null || set.items.isEmpty())
			{
				continue;
			}
			double setOneIn = setOneIn(set, rolls);
			if (!(setOneIn > 0))
			{
				continue;
			}
			set.items.forEach(result::remove);
			if (anyGate && (set.varbit == null || levels.varbit(set.varbit) <= 0))
			{
				// e.g. a Moon that wasn't defeated this run
				continue;
			}
			List<String> missing = new ArrayList<>();
			for (String item : set.items)
			{
				if (!owned.test(item))
				{
					missing.add(item);
				}
			}
			List<String> next;
			if (set.afterHighestOwned)
			{
				// wiki Defender: the cyclopes drop the defender after the best one you have, the best one again at the end
				int highest = -1;
				for (int i = 0; i < set.items.size(); i++)
				{
					if (owned.test(set.items.get(i)))
					{
						highest = i;
					}
				}
				next = Collections.singletonList(set.items.get(Math.min(highest + 1, set.items.size() - 1)));
			}
			else if (missing.isEmpty())
			{
				// Complete: further pieces are duplicates of any of them
				next = set.items;
			}
			else
			{
				next = set.anyUnowned ? missing : Collections.singletonList(missing.get(0));
			}
			for (String item : next)
			{
				result.put(item, oneIn(setOneIn * next.size()));
			}
		}
		return result;
	}

	/** The chance of a piece of the set at all: fixed, or the trigger's own rate for its pieces (on-task included). */
	static double setOneIn(TriggerDefinition.PieceSet set, Map<String, RollDefinition> rolls)
	{
		if (set.oneIn > 0)
		{
			return set.oneIn;
		}
		for (String item : set.items)
		{
			RollDefinition r = rolls.get(item);
			if (r != null && r.oneIn != null)
			{
				return r.oneIn;
			}
		}
		return 0;
	}

	/** 1 in this for a task of this level: straight from the level-1 rate to the level-99 one (wiki Soup). */
	static double portTaskOneIn(TriggerDefinition.LevelRange range, int level)
	{
		int l = Math.max(1, Math.min(99, level));
		return range.atLevel1 - (range.atLevel1 - range.atLevel99) / 98 * (l - 1);
	}

	/** The rolls with each listed item's 1-in-N multiplied by its factor. */
	private static Map<String, RollDefinition> scaled(Map<String, RollDefinition> rolls, Map<String, Double> factors)
	{
		Map<String, RollDefinition> scaled = new LinkedHashMap<>(rolls);
		for (Map.Entry<String, Double> e : factors.entrySet())
		{
			RollDefinition r = rolls.get(e.getKey());
			if (r != null && r.oneIn != null && e.getValue() > 0)
			{
				scaled.put(e.getKey(), oneIn(r.oneIn * e.getValue()));
			}
		}
		return scaled;
	}

	private static RollDefinition oneIn(double n)
	{
		RollDefinition r = new RollDefinition();
		r.oneIn = n;
		return r;
	}
}
