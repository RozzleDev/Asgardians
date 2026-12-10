package com.asgardians;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Santa Claws chat messages from the board's latest entries. Only the member's own drops are about them; the clan-wide
 * ones are a boss being defeated, a boss (or its minions) charging a new attack, and the clan earning a skip. Nothing for
 * anyone else's drops.
 */
final class SantaMessages
{
	private SantaMessages()
	{
	}

	/**
	 * The chat lines for entries newer than {@code afterId}, oldest first. Pass a negative {@code afterId} the first
	 * time: that only takes the starting point, so logging in never replays old news.
	 */
	static List<String> lines(SantaData.Board board, long afterId, String me)
	{
		List<String> out = new ArrayList<>();
		if (board == null || afterId < 0)
		{
			return out;
		}
		List<SantaData.LogItem> fresh = new ArrayList<>();
		for (SantaData.LogItem item : SantaData.orEmpty(board.getRecent()))
		{
			if (item.getId() > afterId)
			{
				fresh.add(item);
			}
		}
		fresh.sort(Comparator.comparingLong(SantaData.LogItem::getId));
		for (SantaData.LogItem item : fresh)
		{
			String line = line(board, item, me);
			if (line != null)
			{
				out.add(line);
			}
		}
		return out;
	}

	/** The newest entry's id, or {@code fallback} when there are none. */
	static long newest(SantaData.Board board, long fallback)
	{
		long max = fallback;
		for (SantaData.LogItem item : SantaData.orEmpty(board != null ? board.getRecent() : null))
		{
			max = Math.max(max, item.getId());
		}
		return max;
	}

	private static String line(SantaData.Board board, SantaData.LogItem item, String me)
	{
		String boss = bossName(board, item.getEncounterId());
		switch (item.getKind() == null ? "" : item.getKind())
		{
			case "hit":
				if (!DropRecorder.sameRsn(item.getRsn(), me))
				{
					return null;
				}
				return item.isHidden()
					? "Santa Claws: your " + item.getItemName() + " hit " + boss + ", but the shade hides the damage."
					: "Santa Claws: your " + item.getItemName() + " hit " + targets(board, item, boss) + " for " + item.getDamage() + " damage!";
			case "attack":
				return "Santa Claws: " + (item.isMinion() ? "the minions are" : boss + " is") + " charging "
					+ (item.getAttackName() != null ? item.getAttackName() : "a new attack")
					+ "! Help block it in the Santa Claws panel.";
			case "defeat":
				return "Santa Claws: " + boss + " has been defeated!";
			case "skip":
				return "Santa Claws: " + skipText(item);
			default:
				return null;
		}
	}

	/** How the clan earned a skip, like the Discord post: who, and the pet, mega rare or egged star rank. */
	static String skipText(SantaData.LogItem item)
	{
		String who = item.getRsn() != null ? item.getRsn() : "Someone";
		String source = item.getSource() != null ? item.getSource() : "";
		switch (source)
		{
			case "egg":
				return who + " egged " + (item.getNotes() != null ? item.getNotes() : "a mod") + ", one of the star ranks! The clan earned a skip.";
			case "pet":
				return who + " got a pet" + (item.getItemName() != null ? " (" + item.getItemName() + ")" : "") + ": the clan earned a skip!";
			case "mega":
				return who + " got a " + (item.getItemName() != null ? item.getItemName() : "mega rare") + ": the clan earned a skip!";
			default:
				return who + " earned the clan a skip!";
		}
	}

	/**
	 * Who a drop hit, like the website: "Robbin" when one minion took it all, else each with its share ("Robbin (30) and
	 * Frosty (12)"). The boss when the split isn't known.
	 */
	static String targets(SantaData.Board board, SantaData.LogItem item, String boss)
	{
		java.util.List<SantaData.Unit> units = java.util.Collections.emptyList();
		for (SantaData.Encounter e : SantaData.orEmpty(board.getEncounters()))
		{
			if (item.getEncounterId() != null && e.getId() == item.getEncounterId())
			{
				units = SantaData.orEmpty(e.getUnits());
			}
		}
		java.util.List<String> names = new java.util.ArrayList<>();
		java.util.List<Integer> shares = new java.util.ArrayList<>();
		for (SantaData.Split s : SantaData.orEmpty(item.getSplit()))
		{
			if (s.getDamage() <= 0)
			{
				continue;
			}
			String name = boss;
			for (SantaData.Unit u : units)
			{
				if (u.getKey() != null && u.getKey().equalsIgnoreCase(s.getUnit()) && u.getName() != null)
				{
					name = u.getName();
				}
			}
			names.add(name);
			shares.add(s.getDamage());
		}
		if (names.isEmpty())
		{
			return boss;
		}
		if (names.size() == 1)
		{
			return names.get(0);
		}
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < names.size(); i++)
		{
			text.append(i == 0 ? "" : i == names.size() - 1 ? " and " : ", ").append(names.get(i)).append(" (").append(shares.get(i)).append(')');
		}
		return text.toString();
	}

	private static String bossName(SantaData.Board board, Integer encounterId)
	{
		for (SantaData.Encounter e : SantaData.orEmpty(board.getEncounters()))
		{
			if (encounterId != null && e.getId() == encounterId && e.isRevealed())
			{
				return e.getShortName() != null ? e.getShortName() : e.getName();
			}
		}
		return "the boss";
	}
}
