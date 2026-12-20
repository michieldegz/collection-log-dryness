package com.skillingdryness;

/**
 * The player's deep sea trawling net and the Sailing XP one trawling roll gives, in tenths of XP. The player's XP per
 * roll is from the wiki's net table (Deep sea trawling); it's halved at the wrong depth. A crewmate's scales with
 * their Deckhandiness: the wiki's only data point is cotton at Deckhandiness 4, 10.5 (5.2 at the wrong depth), 70% of
 * the player's. Hemp's 7.7 matches what was seen in-game.
 */
public enum TrawlNet
{
	ROPE("Rope", 7),
	LINEN("Linen", 9),
	HEMP("Hemp", 11),
	COTTON("Cotton", 15);

	private final String name;
	private final int xp;

	TrawlNet(String name, int xp)
	{
		this.name = name;
		this.xp = xp;
	}

	/** The player's roll in tenths of XP, at the right depth or (half) at the wrong one. */
	int playerTenths(boolean rightDepth)
	{
		return rightDepth ? xp * 10 : xp * 5;
	}

	/** A crewmate's roll in tenths of XP: 70% of the player's, halved and rounded down at the wrong depth. */
	int crewTenths(boolean rightDepth)
	{
		int crew = xp * 7;
		return rightDepth ? crew : crew / 2;
	}

	@Override
	public String toString()
	{
		return name;
	}
}
