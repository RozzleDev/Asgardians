package com.asgardians;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;

/** The words for each Battleships shot, in chat and in the on-screen popup, from the member's own side. */
final class BattleMessages
{
	enum Kind
	{
		HIT, MISS, SUNK, FOG,
		/** Something the extras did, shown as a picture of it. */
		NEWS
	}

	static final Color ORANGE = new Color(0xFF, 0x9A, 0x3D);
	static final Color RED = new Color(0xFF, 0x64, 0x56);
	private static final Color GREEN = new Color(0x8F, 0xE0, 0xA5);
	private static final Color YELLOW = new Color(0xFF, 0xD2, 0x7A);
	private static final Color GREY = new Color(0xCF, 0xE2, 0xEA);

	/** One popup. {@code enemy} is whose ship is in the picture: theirs when the member's team fired. */
	@Value
	static class Popup
	{
		Kind kind;
		boolean enemy;
		String title;
		List<String> lines;
		Color colour;
		/** NEWS only. */
		BufferedImage picture;
	}

	/** One thing to tell. {@code line} is null for what's only worth a popup, {@code shot} for what wasn't a shot. */
	@Value
	static class News
	{
		String line;
		Popup popup;
		BattleData.FeedShot shot;
	}

	private BattleMessages()
	{
	}

	/** Everything new, oldest first. A shot that found a barrel or kit is told as that find, not also as a miss. */
	static List<News> news(BattleData.View view, List<BattleData.FeedShot> shots, List<BattleData.Extra> extras, boolean misses)
	{
		int team = view.getMe().getTeamId();
		String me = view.getMe().getRsn();
		Map<Long, BattleData.Extra> finds = new HashMap<>();
		for (BattleData.Extra x : extras)
		{
			if (x.getShotId() != null && BattleArt.found(x.getKind()) != null)
			{
				finds.put(x.getShotId(), x);
			}
		}
		List<News> out = new ArrayList<>();
		Map<News, Instant> when = new java.util.IdentityHashMap<>();
		for (BattleData.FeedShot shot : shots)
		{
			BattleData.Extra find = finds.get(shot.getId());
			int left = left(view, shots, shot);
			if (find == null && !shot.isHit() && !misses)
			{
				continue;
			}
			News n = find == null ? new News(line(shot, team, me, left), popup(shot, team, me, left), shot)
				: new News(line(find) + (shot.getTeamId() == team ? drift(shot) : ""), popup(find, team), shot);
			when.put(n, ClanData.parse(shot.getAt()));
			out.add(n);
		}
		for (BattleData.Extra x : extras)
		{
			if (x.getShotId() == null || finds.get(x.getShotId()) != x || shots.stream().noneMatch(s -> s.getId() == x.getShotId()))
			{
				News n = new News("fog".equals(x.getKind()) ? null : line(x), popup(x, team), null);
				when.put(n, x.time());
				out.add(n);
			}
		}
		out.sort(Comparator.comparing(when::get, Comparator.nullsFirst(Comparator.naturalOrder())));
		return out;
	}

	private static String line(BattleData.Extra x)
	{
		return "Battleships: " + x.getTitle() + " " + x.getText();
	}

	/** " It was for F7, but drifted in the fog. Eternal gem is still open.", or nothing when it landed where it was aimed. */
	private static String drift(BattleData.FeedShot shot)
	{
		return shot.getAimSquare() == null ? "" : " It was for " + shot.getAimSquare() + ", but drifted in the fog."
			+ (shot.getLandedTile() != null ? " " + shot.getLandedTile() + " is done." : "")
			+ (shot.isStillOpen() ? " " + shot.getTile() + " is still open." : "");
	}

	/** "G6", "G6 and H7" or "G6, H7 and H8". */
	private static String squares(List<BattleData.Cell> cells)
	{
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < cells.size(); i++)
		{
			out.append(i == 0 ? "" : i == cells.size() - 1 ? " and " : ", ").append(cells.get(i).square());
		}
		return out.toString();
	}

	private static String hours(BattleData.Extra x)
	{
		Instant from = x.time();
		Instant to = ClanData.parse(x.getUntil());
		long hours = from == null || to == null ? 0 : Math.round(java.time.Duration.between(from, to).toMinutes() / 60.0);
		return hours <= 0 ? "a while" : hours == 1 ? "1 hour" : hours + " hours";
	}

	static Popup popup(BattleData.Extra x, int myTeamId)
	{
		boolean mine = x.getTeamId() != null && x.getTeamId() == myTeamId;
		List<BattleData.Cell> cells = ClanView.orEmpty(x.getCells());
		String title = x.getTitle() != null ? x.getTitle().replaceFirst("\\.$", "") : "";
		String line = x.getText();
		Color colour = GREEN;
		switch (x.getKind())
		{
			case "fog":
				colour = GREY;
				line = cells.isEmpty() ? line : cells.size() + " squares around " + cells.get(0).square() + ", for up to " + hours(x);
				break;
			case "barrel":
				colour = mine ? RED : GREEN;
				title = mine ? title : "They hit our barrel!";
				line = cells.isEmpty() ? "Nothing next to it was left to block"
					: mine ? squares(cells) + (cells.size() == 1 ? " is" : " are") + " blocked for " + hours(x)
					: "They can't fire at " + squares(cells) + " for " + hours(x);
				break;
			case "blocked":
			case "held":
				colour = RED;
				line = "held".equals(x.getKind()) ? "The shot fires when " + x.getSquare() + " opens"
					: x.getSquare() + " is closed. Do " + (x.getTile() != null ? x.getTile() : "it") + " again once it opens";
				break;
			case "kit":
				colour = mine ? GREEN : RED;
				title = mine ? title : "They found our repair kit";
				line = (mine ? "Your captain" : "They") + " can repair one hit square";
				break;
			case "repair":
				colour = mine ? GREEN : RED;
				title = mine ? title : "They repaired a ship!";
				line = mine ? "Our ship at " + x.getSquare() + " is whole again"
					: "Do " + (x.getTile() != null ? x.getTile() : "that tile") + " again to hit " + x.getSquare();
				break;
			case "glass":
				colour = YELLOW;
				line = x.getTile() != null ? x.getTile() + " was buried treasure" : (x.getRsn() != null ? x.getRsn() : "Your team") + " got a pet";
				break;
			case "spy":
				colour = mine ? YELLOW : RED;
				title = mine ? title : "They used a Spyglass";
				line = !mine ? "They checked " + x.getSquare() : (x.getTile() != null ? x.getTile() : "That tile")
					+ (Boolean.TRUE.equals(x.getFound()) ? " will hit it" : " would be a miss");
				break;
			default:
		}
		return new Popup("fog".equals(x.getKind()) ? Kind.FOG : Kind.NEWS, !mine, title, line != null ? List.of(line) : List.of(), colour, BattleArt.of(x));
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
		return told(shot, myTeamId, me, left) + (shot.getTeamId() == myTeamId ? drift(shot) : "");
	}

	private static String told(BattleData.FeedShot shot, int myTeamId, String me, int left)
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
		if (mine && shot.getAimSquare() != null)
		{
			title = "Drifted: " + title;
			if (kind != Kind.SUNK)
			{
				lines.clear();
			}
			lines.add((shot.getLandedTile() != null ? shot.getLandedTile() + " is done" : "It landed at " + shot.getSquare())
				+ (shot.isStillOpen() ? ". " + shot.getTile() + " is still open" : ""));
		}
		return new Popup(kind, mine, title, lines, kind == Kind.HIT ? ORANGE : kind == Kind.MISS ? new Color(0x9F, 0xD3, 0xDC) : RED, null);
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
