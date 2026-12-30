package com.asgardians;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import lombok.Value;

/** The words for each Battleships shot, in chat and in the on-screen popup, from the member's own side. */
final class BattleMessages
{
	enum Kind
	{
		HIT, MISS, SUNK
	}

	/** One popup. {@code enemy} is whose ship is in the picture: theirs when the member's team fired. */
	@Value
	static class Popup
	{
		Kind kind;
		boolean enemy;
		String title;
		List<String> lines;
	}

	private BattleMessages()
	{
	}

	static Kind kind(BattleData.FeedShot shot)
	{
		return shot.isSunk() ? Kind.SUNK : shot.isHit() ? Kind.HIT : Kind.MISS;
	}

	/**
	 * How many ships the target still had after {@code shot}, or -1 when the website doesn't say. The view was loaded
	 * after the whole batch, so sinkings later in the batch are added back.
	 */
	static int left(BattleData.View view, List<BattleData.FeedShot> batch, BattleData.FeedShot shot)
	{
		BattleData.Team by = view != null ? view.team(shot.getTeamId()) : null;
		if (by == null || by.getShipsSunk() == null)
		{
			return -1;
		}
		int later = 0;
		for (BattleData.FeedShot s : batch)
		{
			later += s.isSunk() && s.getTeamId() == shot.getTeamId() && s.getId() > shot.getId() ? 1 : 0;
		}
		return Math.max(0, view.fleetSize() - by.getShipsSunk() + later);
	}

	/** "Your Dragon claws", "Clo's Dragon claws", or "Clo's shot" when the item isn't known. */
	private static String shotBy(BattleData.FeedShot shot, String me)
	{
		String item = shot.getItem() != null ? shot.getItem() : "shot";
		return shot.getRsn() == null ? "A shot" : DropRecorder.sameRsn(shot.getRsn(), me) ? "Your " + item : shot.getRsn() + "'s " + item;
	}

	private static String ship(BattleData.FeedShot shot)
	{
		return shot.getShip() != null ? shot.getShip() : "ship";
	}

	/** "5 ships left" / "That was the last one!", or null when unknown. */
	private static String leftText(int left, boolean mine)
	{
		return left < 0 ? null : left == 0 ? "That was the last one!"
			: left + (mine ? " enemy" : " of our") + (left == 1 && mine ? " ship" : " ships") + " left";
	}

	static String line(BattleData.FeedShot shot, int myTeamId, String me, int left)
	{
		boolean mine = shot.getTeamId() == myTeamId;
		String by = shotBy(shot, me);
		String at = " at " + shot.getSquare() + ".";
		String after = leftText(left, mine);
		switch (kind(shot))
		{
			case HIT:
				return mine ? "Battleships: HIT! " + by + " hit " + (shot.getShip() != null ? "their " + ship(shot) : "a ship") + at
					: "Battleships: We've been hit! " + by + " hit our " + ship(shot) + at;
			case SUNK:
				return "Battleships: " + (mine ? "SUNK! " + by + " sank their " : by + " sank our ") + ship(shot) + at
					+ (after != null ? " " + after + (after.endsWith("!") ? "" : ".") : "");
			default:
				return mine ? "Battleships: Miss. " + by + " splashed down" + at : "Battleships: Their shot" + at.substring(0, at.length() - 1) + " missed.";
		}
	}

	static Popup popup(BattleData.FeedShot shot, int myTeamId, String me, int left)
	{
		boolean mine = shot.getTeamId() == myTeamId;
		String by = shotBy(shot, me);
		List<String> lines = new ArrayList<>();
		Kind kind = kind(shot);
		String title;
		switch (kind)
		{
			case HIT:
				title = mine ? "HIT!" : "We've been hit!";
				lines.add(by + " hit " + (mine ? shot.getShip() != null ? "their " + ship(shot) : "a ship" : "our " + ship(shot)) + " at " + shot.getSquare());
				break;
			case SUNK:
				title = mine ? "SUNK!" : "We lost a ship!";
				lines.add(by + " sank " + (mine ? "their " : "our ") + ship(shot));
				if (leftText(left, mine) != null)
				{
					lines.add(leftText(left, mine));
				}
				break;
			default:
				title = mine ? "Miss" : "They missed";
				lines.add(by + " splashed down at " + shot.getSquare());
		}
		return new Popup(kind, mine, title, lines);
	}

	/** Said once when the battle ends, and again when staff confirm who won. Null when there's nothing to say. */
	static String resultLine(String before, BattleData.View view)
	{
		if (before == null || view == null || !view.isOver() || before.equals(view.getStatus()))
		{
			return null;
		}
		BattleData.Result result = view.getResult();
		if (result == null || !result.isConfirmed())
		{
			return "Battleships: the battle is over. Staff are checking the result.";
		}
		BattleData.Team winner = result.getWinnerTeamId() != null ? view.team(result.getWinnerTeamId()) : null;
		return winner == null ? "Battleships: it's a draw!" : "Battleships: " + winner.getName() + " won the battle!";
	}

	static Color colour(BattleData.Team team, Color otherwise)
	{
		try
		{
			return team != null && team.getColour() != null ? Color.decode(team.getColour()) : otherwise;
		}
		catch (NumberFormatException e)
		{
			return otherwise;
		}
	}
}
