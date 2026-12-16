package com.skillingdryness;

import java.util.regex.Pattern;

/**
 * Picks the player's own deep sea trawling attempts out of the Sailing XP drops: Soup rolls once per attempt, "per
 * Sailing experience drop" (wiki Deep sea trawling), never for a crewmate's ("No pet roll is given when a crewmate
 * action results in earned experience", wiki Soup).
 * <p>
 * The client only reports the new XP total. Each crewmate attempt gives about 10.5 XP and the player's own about 7.5
 * (15 with a better net at the right depth; the Keg of Horizon's Lure adds 2.5%), and attempts on one tick arrive as
 * one drop. So a drop is split into crewmate parts and a rest: seen in-game, 11 is a crewmate alone, 7 or 8 the
 * player alone, 19 the player and one crewmate, 29 the player and two.
 */
final class TrawlAttempts
{
	/** A crewmate's attempt, in XP. */
	static final double CREW_XP = 10.5;
	/** Ticks after a catch in which Sailing XP still counts as trawling (a minute). */
	static final int WINDOW_TICKS = 100;
	/** A catch from any trawl: the player's ("You catch three haddock!") or a crewmate's ("Jolly Jim catches..."). */
	static final Pattern CATCH = Pattern.compile("^(?:You catch|\\S.* catches) (?:a |an |[\\d,]+ |(?:one|two|three|four"
		+ "|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen"
		+ "|twenty) )?(?:giant krill|giant blue krill|haddock|golden haddock|yellowfin|orangefin|halibut|huge halibut"
		+ "|bluefin|purplefin|marlin|swift marlin)!");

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
	boolean endTick(int tick)
	{
		int xp = xpThisTick;
		boolean other = otherSailingThisTick;
		xpThisTick = 0;
		otherSailingThisTick = false;
		return xp > 0 && !other && tick - lastCatchTick <= WINDOW_TICKS && hasOwnAttempt(xp);
	}

	/**
	 * Whether a drop holds the player's own attempt: after taking off whole crewmate attempts, about 7.5 or about 15
	 * is left. A drop of crewmate attempts only (11, 21, 32) doesn't.
	 */
	static boolean hasOwnAttempt(int xp)
	{
		for (int crew = 0; crew <= 5; crew++)
		{
			double rest = xp - crew * CREW_XP;
			if (rest < 0)
			{
				return false;
			}
			// 7.5 arrives as 7 or 8 (with a crewmate's 10.5, as 18 or 19); 15 as 15 or 16 (the lure's 15.3)
			if ((rest >= 6.5 && rest <= 9) || (rest >= 14 && rest <= 17))
			{
				return true;
			}
		}
		return false;
	}
}
