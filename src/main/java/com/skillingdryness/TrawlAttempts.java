package com.skillingdryness;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.runelite.api.gameval.ObjectID;

/**
 * Picks the player's own deep sea trawling attempts out of the Sailing XP drops: Soup rolls once per attempt, "per
 * Sailing experience drop" (wiki Deep sea trawling), never for a crewmate's ("No pet roll is given when a crewmate
 * action results in earned experience", wiki Soup).
 * <p>
 * The client only reports the new XP total, and attempts on one tick arrive as one drop. The player's roll depends on
 * the net ({@link TrawlNet}: hemp 11, cotton 15, half at the wrong depth); a crewmate's is about 70% of it (hemp 7.7,
 * cotton 10.5). Seen in-game with a hemp net: 11 is the player alone, 7 or 8 a crewmate alone, 18 or 19 both. The game
 * keeps XP to a tenth and shows the total rounded down, so the sizes are worked out in tenths: a whole award arrives
 * whole, anything else as the XP just below or just above it.
 */
final class TrawlAttempts
{
	/** Ticks after a catch in which Sailing XP still counts as trawling (a minute). */
	static final int WINDOW_TICKS = 100;
	/**
	 * A catch from any trawl: the player's ("You catch three haddock!") or a crewmate's ("Jolly Jim catches..."). Group
	 * 1 is the fish.
	 */
	static final Pattern CATCH = Pattern.compile("^(?:You catch|\\S.* catches) (?:a |an |[\\d,]+ |(?:one|two|three|four"
		+ "|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen"
		+ "|twenty) )?(giant krill|giant blue krill|haddock|golden haddock|yellowfin|orangefin|halibut|huge halibut"
		+ "|bluefin|purplefin|marlin|swift marlin)!");
	/** "You gain some experience by watching your crew work.": that tick's XP isn't the player's own attempt. */
	static final String CREW_XP_MESSAGE = "You gain some experience by watching your crew work";

	/** The shoals' clickable objects: shoal name. Regular shoals are named after their fish. */
	static final Map<Integer, String> SHOAL_OBJECTS;
	/** Mixed shoals and the fish they yield (wiki Shimmering, Glistening and Vibrant shoal). */
	static final Map<String, Set<String>> MIXED_YIELDS;
	/** A big fish and the regular fish it comes with. */
	private static final Map<String, String> REGULAR = new HashMap<>();

	static
	{
		Map<Integer, String> ids = new HashMap<>();
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_GIANT_KRILL, "giant krill");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_HADDOCK, "haddock");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_YELLOWFIN, "yellowfin");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_HALIBUT, "halibut");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_BLUEFIN, "bluefin");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_MARLIN, "marlin");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_SHIMMERING, "shimmering");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_GLISTENING, "glistening");
		ids.put(ObjectID.SAILING_SHOAL_CLICKBOX_VIBRANT, "vibrant");
		SHOAL_OBJECTS = Collections.unmodifiableMap(ids);
		Map<String, Set<String>> mixed = new HashMap<>();
		mixed.put("shimmering", new HashSet<>(Arrays.asList("giant krill", "haddock", "yellowfin", "halibut")));
		mixed.put("glistening", new HashSet<>(Arrays.asList("yellowfin", "halibut", "bluefin", "marlin")));
		mixed.put("vibrant", new HashSet<>(Arrays.asList("bluefin", "marlin")));
		MIXED_YIELDS = Collections.unmodifiableMap(mixed);
		REGULAR.put("giant blue krill", "giant krill");
		REGULAR.put("golden haddock", "haddock");
		REGULAR.put("orangefin", "yellowfin");
		REGULAR.put("huge halibut", "halibut");
		REGULAR.put("purplefin", "bluefin");
		REGULAR.put("swift marlin", "marlin");
	}

	/**
	 * The mixed shoal a catch came from, or null for a regular one: the nearest shoal that yields the fish caught.
	 *
	 * @param fish as the catch message names it ("haddock", "golden haddock")
	 * @param distances shoal name -> its distance from the boat (the nearest of each kind)
	 */
	static String mixedShoal(String fish, Map<String, Integer> distances)
	{
		String regular = REGULAR.getOrDefault(fish, fish);
		String nearest = null;
		int best = Integer.MAX_VALUE;
		for (Map.Entry<String, Integer> e : distances.entrySet())
		{
			String shoal = e.getKey();
			boolean yields = shoal.equals(regular)
				|| (MIXED_YIELDS.containsKey(shoal) && MIXED_YIELDS.get(shoal).contains(regular));
			if (yields && e.getValue() != null && e.getValue() < best)
			{
				best = e.getValue();
				nearest = shoal;
			}
		}
		return nearest != null && MIXED_YIELDS.containsKey(nearest) ? nearest : null;
	}

	private int xpThisTick;
	private boolean otherSailingThisTick;
	private int lastCatchTick = Integer.MIN_VALUE / 2;

	void onSailingXp(int gained)
	{
		if (gained > 0)
		{
			xpThisTick += gained;
		}
	}

	/** A trawl catch message: trawling is going on. */
	void onCatch(int tick)
	{
		lastCatchTick = tick;
	}

	/** Sailing XP from something else this tick (trimming the sails): the drop can't be split safely. */
	void onOtherSailingXp()
	{
		otherSailingThisTick = true;
	}

	/** At the end of a tick: whether its Sailing XP held one of the player's own trawling attempts. */
	boolean endTick(int tick, TrawlNet net, boolean keg)
	{
		int xp = xpThisTick;
		boolean other = otherSailingThisTick;
		xpThisTick = 0;
		otherSailingThisTick = false;
		return xp > 0 && !other && tick - lastCatchTick <= WINDOW_TICKS && hasOwnAttempt(xp, net, keg);
	}

	/**
	 * Whether a drop holds the player's own attempt: it matches the player's roll (either depth), alone or with one
	 * crewmate's (either depth). On a sloop with two nets and the player on one, at most one crewmate is on a net. A
	 * size one crewmate alone could also give doesn't count, nor one that two crewmates at the same depth give while
	 * the player steers (cotton: 10.5 twice is 21): it can't be told apart.
	 *
	 * @param keg a Keg of horizon's lure is aboard: 2.5% more Sailing XP
	 */
	static boolean hasOwnAttempt(int xp, TrawlNet net, boolean keg)
	{
		boolean[] depths = {true, false};
		for (boolean depth : depths)
		{
			int crew = boosted(net.crewTenths(depth), keg);
			if (arrivesAs(crew, xp) || arrivesAs(2 * crew, xp))
			{
				return false;
			}
		}
		for (boolean playerDepth : depths)
		{
			int player = boosted(net.playerTenths(playerDepth), keg);
			if (arrivesAs(player, xp))
			{
				return true;
			}
			for (boolean crewDepth : depths)
			{
				if (arrivesAs(player + boosted(net.crewTenths(crewDepth), keg), xp))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** wiki Keg of horizon's lure: +2.5%, awards are in whole tenths (15 becomes 15.3). */
	private static int boosted(int tenths, boolean keg)
	{
		return keg ? tenths * 1025 / 1000 : tenths;
	}

	/**
	 * Whether an award of this many tenths of XP can show as this whole-XP drop: a whole award as itself, any other
	 * as the XP just below or above it (18.7 as 18 or 19), depending on the tenths already banked.
	 */
	static boolean arrivesAs(int tenths, int xp)
	{
		if (tenths % 10 == 0)
		{
			return xp * 10 == tenths;
		}
		return xp == tenths / 10 || xp == tenths / 10 + 1;
	}
}
