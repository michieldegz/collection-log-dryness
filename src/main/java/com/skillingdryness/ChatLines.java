package com.skillingdryness;

import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;

/** The plugin's chat lines about an item's dryness. */
final class ChatLines
{
	private ChatLines()
	{
	}

	/** "Dragon pickaxe: 1,234 rolls since your last one, about 1 in 3,000 each, 90% of players would have it by now." */
	static String dryness(DrynessTracker tracker, String itemName)
	{
		String item = tracker.canonicalName(itemName);
		ItemProgress p = item == null ? null : tracker.getProgress().get(item);
		ChatMessageBuilder b = new ChatMessageBuilder().append(ChatColorType.HIGHLIGHT).append(item == null ? itemName : item)
			.append(ChatColorType.NORMAL);
		if (p == null || p.rolls == 0)
		{
			return b.append(p != null && p.obtained > 0 ? ": nothing since your last one." : ": nothing tracked yet.")
				.build();
		}
		String since = p.obtained > 0 ? " since your last one" : tracker.isOwned(item) ? " since tracking started" : "";
		return b.append(": " + Format.count(p.rolls, tracker.rollNoun(p)) + since + ", "
			+ (p.expected > 0 ? "about " + Format.oneInRounded(p.averageOneIn()) + " each, " : "")
			+ Format.percent(p.chanceToHaveByNow()) + " of players would have "
			+ (p.obtained > 0 || tracker.isOwned(item) ? "another" : "it") + " by now.").build();
	}

	/**
	 * "Dragon pickaxe after 1,234 rolls (about 1 in 3,000 each, 34% of players would have had it)."
	 *
	 * @param before the item's progress up to this drop
	 * @param sinceTracking owned before the plugin saw a drop: the streak only started when tracking did
	 */
	static String obtained(DrynessTracker tracker, String item, ItemProgress before, boolean sinceTracking)
	{
		return new ChatMessageBuilder()
			.append(ChatColorType.HIGHLIGHT)
			.append(tracker.canonicalName(item))
			.append(ChatColorType.NORMAL)
			.append(sinceTracking
				// Owned before tracking: the streak's start isn't known, so a % would mean nothing
				? ": your first since tracking started, after " + Format.count(before.rolls, tracker.rollNoun(before)) + "."
				: " after " + Format.count(before.rolls, tracker.rollNoun(before)) + " ("
				+ (before.expected > 0 ? "about " + Format.oneInRounded(before.averageOneIn()) + " each, " : "")
				+ Format.percent(before.chanceToHaveByNow())
				+ " of players would have had it).")
			.build();
	}
}
