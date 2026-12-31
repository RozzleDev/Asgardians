package com.asgardians;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A Battleships event as the website sends it: GET /plugin/events/{id}/battleships and its feed of shots. The website
 * leaves out whatever this member may not see, such as enemy ships that are still afloat.
 */
final class BattleData
{
	private BattleData()
	{
	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Cell
	{
		private int row;
		private int col;

		/** "C4": the column's letter and the row's number. */
		String square()
		{
			return (char) ('A' + col) + String.valueOf(row + 1);
		}
	}

	@Data
	static class Design
	{
		private String id;
		private String name;
		private int count;
		private List<Cell> cells;
	}

	@Data
	static class Team
	{
		private int id;
		private String name;
		private String colour;
		private String captain;
		/** Every captain. A website from before the extras only sends the first. */
		private List<String> captains;
		private boolean fleetLocked;
		/** What this team has fired, hit and sunk; null when the event keeps it from this member. */
		private Integer shots;
		private Integer hits;
		private Integer shipsSunk;
	}

	@Data
	static class Tile
	{
		private String key;
		private String name;
		private String description;
		private Integer itemId;
		private int row;
		private int col;
		private List<String> items;
	}

	@Data
	static class Shot
	{
		private long id;
		private int row;
		private int col;
		private boolean hit;
		private boolean sunk;
		private String ship;
		private String rsn;
		private String item;
		private Integer itemId;
		private String tile;
		private String at;
		/** Where it was aimed, when the fog carried it off, and the tile it finished instead. */
		private Cell aim;
		private String landedTile;
		private boolean stillOpen;
		/** barrel, kit or null. */
		private String found;

		Instant time()
		{
			return ClanData.parse(at);
		}
	}

	/** A square a barrel closed, until a time. */
	@Data
	static class Blocked
	{
		private int row;
		private int col;
		private String until;

		/** "12h", or "45m" in the last hour, short enough to fill a square. */
		String left(Instant now)
		{
			Instant end = ClanData.parse(until);
			long minutes = end == null ? 1 : Math.max(1, (java.time.Duration.between(now, end).getSeconds() + 59) / 60);
			return minutes < 60 ? minutes + "m" : (minutes + 59) / 60 + "h";
		}
	}

	/** A barrel or repair kit in the member's own waters. */
	@Data
	static class Hidden
	{
		private String kind;
		private int row;
		private int col;
	}

	/** Looked at with a Spyglass. {@code ship} is null when this side is only told that it was. */
	@Data
	static class Checked
	{
		private int row;
		private int col;
		private Boolean ship;
	}

	@Data
	static class Fog
	{
		private List<Cell> cells;
		private String movesAt;
	}

	/** Something the extras did. The website words it, already cut down to what this member may know. */
	@Data
	static class Extra
	{
		private long id;
		/** fog, barrel, blocked, held, kit, repair, glass or spy. */
		private String kind;
		private Integer teamId;
		private String square;
		private String tile;
		private List<Cell> cells;
		private String until;
		private String rsn;
		private Boolean found;
		private Long shotId;
		private String at;
		private String title;
		private String text;

		Instant time()
		{
			return ClanData.parse(at);
		}
	}

	/** The extra rules this page mentions. All off on a website from before them. */
	@Data
	static class Rules
	{
		private boolean kit;
		private boolean glass;
		private int glassMax;
		private String blockedDrop;
	}

	@Data
	static class Ship
	{
		private String designId;
		private String name;
		private List<Cell> cells;
		private boolean sunk;
	}

	/** One team's waters, with the shots the other team fired at them. */
	@Data
	static class Board
	{
		private int teamId;
		private boolean fleetVisible;
		private List<Tile> tiles;
		private List<Shot> shots;
		private List<Ship> ships;
		/** Squares the other team can't fire at for now. */
		private List<Blocked> blocked;
		private List<Hidden> hidden;
		private List<Checked> checked;

		Blocked blocked(Cell cell)
		{
			return ClanView.orEmpty(blocked).stream().filter(b -> b.getRow() == cell.getRow() && b.getCol() == cell.getCol()).findFirst().orElse(null);
		}

		Hidden hidden(Cell cell)
		{
			return ClanView.orEmpty(hidden).stream().filter(b -> b.getRow() == cell.getRow() && b.getCol() == cell.getCol()).findFirst().orElse(null);
		}

		Checked checked(Cell cell)
		{
			return ClanView.orEmpty(checked).stream().filter(b -> b.getRow() == cell.getRow() && b.getCol() == cell.getCol()).findFirst().orElse(null);
		}

		Tile tile(Cell cell)
		{
			for (Tile t : ClanView.orEmpty(tiles))
			{
				if (t.getRow() == cell.getRow() && t.getCol() == cell.getCol())
				{
					return t;
				}
			}
			return null;
		}

		Shot shot(Cell cell)
		{
			for (Shot s : ClanView.orEmpty(shots))
			{
				if (s.getRow() == cell.getRow() && s.getCol() == cell.getCol())
				{
					return s;
				}
			}
			return null;
		}

		Ship ship(Cell cell)
		{
			for (Ship s : ClanView.orEmpty(ships))
			{
				if (ClanView.orEmpty(s.getCells()).contains(cell))
				{
					return s;
				}
			}
			return null;
		}
	}

	/** A repeat drop waiting for someone to pick its square. */
	@Data
	static class Waiting
	{
		private long id;
		private String rsn;
		private String item;
		private Integer itemId;
		private boolean canAim;
	}

	@Data
	static class Me
	{
		private int teamId;
		private String rsn;
		/** They may place this team's ships (on the website). */
		private boolean canPlace;
		private List<Waiting> waiting;
		private int spyglasses;
		private int spyglassesEarned;
		private boolean canSpy;
		private int repairKits;
		private boolean canRepair;
	}

	@Data
	static class Result
	{
		/** False while staff are still checking, so there's no winner to show yet. */
		private boolean confirmed;
		private Integer winnerTeamId;
		private boolean draw;
		/** sunk or time. */
		private String reason;
	}

	@Data
	static class View
	{
		private String name;
		/** setup, placing, live, ended or final. */
		private String status;
		private String startsAt;
		private String endsAt;
		private String lockAt;
		private int rows;
		private int columns;
		private List<Design> designs;
		private List<Team> teams;
		private List<Board> boards;
		private Me me;
		private Result result;
		private Rules rules;
		private Fog fog;
		private List<Extra> extras;

		boolean foggy(Cell cell)
		{
			return fog != null && ClanView.orEmpty(fog.getCells()).contains(cell);
		}

		boolean isLive()
		{
			return "live".equals(status);
		}

		boolean isOver()
		{
			return "ended".equals(status) || "final".equals(status);
		}

		boolean isPlacing()
		{
			return "placing".equals(status) || "setup".equals(status);
		}

		Team team(int id)
		{
			for (Team t : ClanView.orEmpty(teams))
			{
				if (t.getId() == id)
				{
					return t;
				}
			}
			return null;
		}

		/** The member's team first, then the other. */
		List<Team> ordered()
		{
			List<Team> out = new ArrayList<>(ClanView.orEmpty(teams));
			if (me != null)
			{
				out.sort((a, b) -> Boolean.compare(b.getId() == me.getTeamId(), a.getId() == me.getTeamId()));
			}
			return out;
		}

		Board board(int teamId)
		{
			for (Board b : ClanView.orEmpty(boards))
			{
				if (b.getTeamId() == teamId)
				{
					return b;
				}
			}
			return null;
		}

		/** Ships in each fleet. */
		int fleetSize()
		{
			return ClanView.orEmpty(designs).stream().mapToInt(Design::getCount).sum();
		}

		/** Squares those ships cover. */
		int fleetSquares()
		{
			return ClanView.orEmpty(designs).stream().mapToInt(d -> d.getCount() * ClanView.orEmpty(d.getCells()).size()).sum();
		}

		/** Repeat drops this member may aim. */
		List<Waiting> toAim()
		{
			List<Waiting> out = new ArrayList<>();
			for (Waiting w : ClanView.orEmpty(me != null ? me.getWaiting() : null))
			{
				if (w.isCanAim())
				{
					out.add(w);
				}
			}
			return out;
		}
	}

	@Data
	static class FeedShot
	{
		private long id;
		/** The team that fired. */
		private int teamId;
		private int targetTeamId;
		private int row;
		private int col;
		private String square;
		private boolean hit;
		private boolean sunk;
		private String ship;
		private String rsn;
		private String item;
		private Integer itemId;
		private String tile;
		private String at;
		private String aimSquare;
		private String landedTile;
		private boolean stillOpen;
	}

	/** GET /plugin/events/{id}/battleships/shots?after=&extrasAfter=: what's newer than the cursors, oldest first. */
	@Data
	static class Feed
	{
		private long cursor;
		private String status;
		private Integer winnerTeamId;
		private List<FeedShot> shots;
		/** Null from a website without the extras. */
		private Long extrasCursor;
		private List<Extra> extras;

		boolean isEmpty()
		{
			return ClanView.orEmpty(shots).isEmpty() && ClanView.orEmpty(extras).isEmpty();
		}
	}
}
