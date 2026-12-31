package com.asgardians;

import static com.asgardians.PanelParts.BAD;
import static com.asgardians.PanelParts.GOLD;
import static com.asgardians.PanelParts.GOOD;
import static com.asgardians.PanelParts.HIGHLIGHT;
import static com.asgardians.PanelParts.QUIET;
import static com.asgardians.PanelParts.TEXT;
import static com.asgardians.PanelParts.TODO;
import static com.asgardians.PanelParts.addCard;
import static com.asgardians.PanelParts.small;

import com.asgardians.PanelParts.Card;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JPanel;
import lombok.Value;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.LinkBrowser;

/** The Battleships page: both waters, the ships, the shots so far, and picking a square for a repeat drop. Swing thread. */
final class BattleTabs
{
	@Value
	static class Input
	{
		ClanData.Event event;
		/** Null until it has loaded. */
		BattleData.View view;
		String error;
		Instant now;
		String address;
		/** The shot whose square is being sent, or null. */
		Long firing;
	}

	/** What the member has picked in the panel. */
	@Value
	static class Ui
	{
		/** ENEMY, OURS, SHIPS or LOG. */
		String tab;
		BattleData.Cell square;
		/** The repeat drop being aimed, or null. */
		Long aiming;
	}

	interface Actions
	{
		void tab(String tab);

		void square(BattleData.Cell square);

		/** Starts aiming a repeat drop, or stops with null. */
		void aim(Long shotId);

		void fire(ClanData.Event event, long shotId, BattleData.Cell square);

		/** Uses a Spyglass or a repair kit on a square: SPYGLASS or REPAIR. */
		default void use(ClanData.Event event, String what, BattleData.Cell square)
		{
		}

		/** Opens both boards in a window of their own. */
		default void popOut()
		{
		}
	}

	/** The website's names for them. */
	static final String SPYGLASS = "spyglass";
	static final String REPAIR = "repair";
	static final String ENEMY = "enemy";
	static final String OURS = "ours";
	static final String SHIPS = "ships";
	static final String LOG = "log";
	private static final int LOG_ROWS = 40;

	private static final Color SEA = new Color(0x11, 0x2A, 0x33);
	private static final Color SEA_LINE = new Color(0x26, 0x48, 0x54);
	private static final float LEFT = java.awt.Component.LEFT_ALIGNMENT;

	private BattleTabs()
	{
	}

	static void draw(JPanel column, Input in, Ui ui, Actions actions)
	{
		BattleData.View view = in.getView();
		if (view == null || ClanView.orEmpty(view.getTeams()).size() != 2)
		{
			Card card = new Card("Battleships");
			card.add(small(in.getError() != null ? in.getError() : view == null ? "Loading the battle…"
				: "The two teams haven't been picked yet.", in.getError() != null ? BAD : QUIET));
			addCard(column, card);
			return;
		}
		List<BattleData.Team> teams = view.ordered();
		addCard(column, score(view, teams, in));
		if (in.getError() != null)
		{
			addCard(column, small(in.getError(), BAD));
		}
		if (view.isPlacing())
		{
			placing(column, view, teams, in);
			return;
		}
		if (!view.toAim().isEmpty() && view.isLive())
		{
			addCard(column, aimCard(view, ui, in, actions));
		}
		Card extras = extrasCard(view, in);
		if (extras != null)
		{
			addCard(column, extras);
		}

		boolean member = view.getMe() != null;
		List<String> tabs = List.of(ENEMY, OURS, SHIPS, LOG);
		// A visitor has no side, so each board goes by its team.
		List<String> labels = List.of(member ? "Enemy" : shortName(teams.get(0)), member ? "Ours" : shortName(teams.get(1)), "Ships", "Log");
		boolean aiming = aimed(view, ui) != null;
		String shown = aiming ? ENEMY : ui.getTab() != null && tabs.contains(ui.getTab()) ? ui.getTab() : ENEMY;
		column.add(Box.createVerticalStrut(PanelParts.GAP));
		addLeft(column, PanelParts.tabs(labels, tabs.indexOf(shown), i -> actions.tab(tabs.get(i))));
		switch (shown)
		{
			case SHIPS:
				for (BattleData.Team team : teams)
				{
					ships(column, view, team);
				}
				break;
			case LOG:
				log(column, view, in);
				break;
			default:
				// The member's team is listed first, so the enemy's waters are the second team's.
				BattleData.Team owner = teams.get(ENEMY.equals(shown) == member ? 1 : 0);
				boardPage(column, view, owner, ui, actions, aiming, in);
		}
	}

	/** "Team Bifrost" as "Bifrost", short enough for a tab. */
	static String shortName(BattleData.Team team)
	{
		String name = team.getName() != null ? team.getName().replaceFirst("(?i)^team\\s+", "") : "Team";
		return name.length() > 9 ? name.substring(0, 8) + "…" : name;
	}

	static BattleData.Waiting aimed(BattleData.View view, Ui ui)
	{
		return !view.isLive() ? null : view.toAim().stream().filter(w -> ui.getAiming() != null && w.getId() == ui.getAiming()).findFirst().orElse(null);
	}

	static Card score(BattleData.View view, List<BattleData.Team> teams, Input in)
	{
		Card card = new Card(null);
		BattleData.Result result = view.getResult();
		if (view.isOver())
		{
			BattleData.Team winner = result != null && result.getWinnerTeamId() != null ? view.team(result.getWinnerTeamId()) : null;
			boolean confirmed = result != null && result.isConfirmed();
			card.outlined(GOLD, PanelParts.CARD_WARM);
			card.add(PanelParts.bold(!confirmed ? "The battle is over" : winner == null ? "It's a draw!" : winner.getName() + " won!", GOLD));
			if (!confirmed)
			{
				card.add(small("Staff are checking the result.", QUIET));
			}
			else
			{
				card.add(small("time".equals(result.getReason()) ? "Time ran out." : "Enough enemy ships were sunk.", TEXT));
			}
			card.gap();
		}
		else if (view.isPlacing())
		{
			card.add(PanelParts.bold("Battleships", TEXT));
			Instant start = ClanData.parse(view.getStartsAt());
			card.add(small(start != null ? "Starts in " + ClanView.countdown(in.getNow(), start) : "Not started yet", GOOD));
			return card;
		}
		int squares = view.fleetSquares();
		for (BattleData.Team team : teams)
		{
			boolean mine = view.getMe() != null && view.getMe().getTeamId() == team.getId();
			JPanel head = new JPanel(new BorderLayout(6, 0));
			head.setOpaque(false);
			head.add(PanelParts.cut(team.getName() + (mine ? " (you)" : ""), BattleMessages.colour(team, TEXT)), BorderLayout.CENTER);
			head.add(PanelParts.plain(team.getShipsSunk() == null ? "" : team.getShipsSunk() + "/" + view.fleetSize() + " sunk", TEXT), BorderLayout.EAST);
			card.addWide(head);
			card.add(Box.createVerticalStrut(2));
			if (team.getHits() != null)
			{
				card.addWide(PanelParts.progress(team.getHits(), squares, team.getHits() + " / " + squares + " squares hit"));
			}
			else
			{
				card.add(small("Shots are hidden until the end", QUIET));
			}
			card.add(Box.createVerticalStrut(4));
		}
		if (view.isLive())
		{
			Instant end = ClanData.parse(view.getEndsAt());
			card.add(small(end != null ? "Ends in " + ClanView.countdown(in.getNow(), end) : "No time limit", GOOD));
			if (in.getEvent().getCodeword() != null)
			{
				card.add(small("Codeword: " + in.getEvent().getCodeword(), HIGHLIGHT));
			}
		}
		return card;
	}

	/** When the fog moves, what the team has to use and which squares are closed to it; null when none of that is in play. */
	static Card extrasCard(BattleData.View view, Input in)
	{
		if (!view.isLive())
		{
			return null;
		}
		List<String[]> rows = new ArrayList<>();
		if (view.getFog() != null)
		{
			Instant moves = ClanData.parse(view.getFog().getMovesAt());
			rows.add(new String[]{"Fog moves in", moves != null && moves.isAfter(in.getNow()) ? ClanView.countdown(in.getNow(), moves) : "a moment"});
		}
		BattleData.Me me = view.getMe();
		BattleData.Rules rules = view.getRules();
		if (me != null && rules != null)
		{
			if (rules.isGlass())
			{
				rows.add(new String[]{"Spyglasses", me.getSpyglasses() + " (" + me.getSpyglassesEarned() + " of " + rules.getGlassMax() + " earned)"});
			}
			if (rules.isKit())
			{
				rows.add(new String[]{"Repair kits", String.valueOf(me.getRepairKits())});
			}
			for (BattleData.Board b : ClanView.orEmpty(view.getBoards()))
			{
				if (b.getTeamId() != me.getTeamId() && !ClanView.orEmpty(b.getBlocked()).isEmpty())
				{
					rows.add(new String[]{"Blocked squares", b.getBlocked().stream().map(x -> new BattleData.Cell(x.getRow(), x.getCol()).square())
						.collect(java.util.stream.Collectors.joining(", "))});
				}
			}
		}
		if (rows.isEmpty())
		{
			return null;
		}
		Card card = new Card(null);
		for (String[] row : rows)
		{
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			line.add(PanelParts.plain(row[0], QUIET), BorderLayout.WEST);
			javax.swing.JLabel value = PanelParts.plain(row[1], TEXT);
			value.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
			line.add(value, BorderLayout.CENTER);
			card.addWide(line);
		}
		return card;
	}

	private static void placing(JPanel column, BattleData.View view, List<BattleData.Team> teams, Input in)
	{
		Card card = new Card("Fleets");
		for (BattleData.Team team : teams)
		{
			card.add(PanelParts.status(team.isFleetLocked() ? GOOD : TODO, team.getName() + (team.isFleetLocked() ? ": locked in" : ": placing ships")));
			List<String> captains = team.getCaptains() != null ? team.getCaptains() : team.getCaptain() != null ? List.of(team.getCaptain()) : List.of();
			if (!captains.isEmpty())
			{
				card.add(small((captains.size() == 1 ? "Captain: " : "Captains: ") + String.join(", ", captains), QUIET));
			}
			card.add(Box.createVerticalStrut(3));
		}
		Instant lock = ClanData.parse(view.getLockAt());
		if (lock != null && lock.isAfter(in.getNow()))
		{
			card.add(small("Fleets lock in " + ClanView.countdown(in.getNow(), lock), TEXT));
		}
		addCard(column, card);
		BattleData.Me me = view.getMe();
		if (me == null)
		{
			return;
		}
		BattleData.Team mine = view.team(me.getTeamId());
		if (me.isCanPlace() && mine != null && !mine.isFleetLocked() && ClanTabs.safeLink(in.getEvent().getUrl(), in.getAddress()))
		{
			Card yours = new Card("Your fleet needs you").outlined(HIGHLIGHT, PanelParts.CARD_WARM);
			yours.add(small("You can place your team's ships. It's done on the website.", TEXT));
			yours.gap();
			yours.addWide(PanelParts.button("Place our fleet", true, () -> LinkBrowser.browse(in.getEvent().getUrl())));
			addCard(column, yours);
		}
		BattleData.Board board = view.board(me.getTeamId());
		if (board != null && !ClanView.orEmpty(board.getShips()).isEmpty())
		{
			addCard(column, PanelParts.section("Our fleet"));
			column.add(Box.createVerticalStrut(4));
			addLeft(column, new BoardView(view, board, mine, null, false, null));
		}
	}

	static Card aimCard(BattleData.View view, Ui ui, Input in, Actions actions)
	{
		BattleData.Waiting aimed = aimed(view, ui);
		Card card = new Card("Requires action").outlined(HIGHLIGHT, PanelParts.CARD_WARM);
		if (aimed == null)
		{
			card.add(small("A repeat drop is a free shot. Pick a square to fire it at.", TEXT));
			for (BattleData.Waiting w : view.toAim())
			{
				card.add(Box.createVerticalStrut(4));
				card.addWide(PanelParts.button("Aim " + (w.getItem() != null ? w.getItem() : "shot"), () -> actions.aim(w.getId())));
				if (w.getRsn() != null && !DropRecorder.sameRsn(w.getRsn(), view.getMe().getRsn()))
				{
					card.add(small("From " + w.getRsn(), QUIET));
				}
			}
			return card;
		}
		String item = aimed.getItem() != null ? aimed.getItem() : "Shot";
		if (in.getFiring() != null)
		{
			card.add(small("Firing…", QUIET));
			return card;
		}
		BattleData.Cell square = ui.getSquare();
		BattleData.Board enemy = view.board(view.ordered().get(1).getId());
		boolean hit = square != null && enemy != null && enemy.shot(square) != null;
		boolean open = square != null && !hit && (enemy == null || enemy.blocked(square) == null);
		card.add(small(item + ": " + (square == null ? "pick a square on the enemy board." : open ? "aimed at " + square.square() + "."
			+ (view.foggy(square) ? " It's in the fog, so the shot can drift." : "")
			: square.square() + (hit ? " has been hit already." : " is blocked.") + " Pick another."), TEXT));
		card.gap();
		JPanel row = new JPanel(new java.awt.GridLayout(1, 0, 6, 0));
		row.setOpaque(false);
		if (open)
		{
			row.add(PanelParts.button("Fire at " + square.square(), true, () -> actions.fire(in.getEvent(), aimed.getId(), square)));
		}
		row.add(PanelParts.button("Cancel", () -> actions.aim(null)));
		card.addWide(row);
		return card;
	}

	private static void boardPage(JPanel column, BattleData.View view, BattleData.Team owner, Ui ui, Actions actions, boolean aiming, Input in)
	{
		BattleData.Board board = view.board(owner.getId());
		if (board == null)
		{
			return;
		}
		column.add(Box.createVerticalStrut(6));
		JPanel head = new JPanel(new BorderLayout(6, 0));
		head.setOpaque(false);
		head.add(PanelParts.cut(owner.getName() + "'s waters", BattleMessages.colour(owner, TEXT)), BorderLayout.CENTER);
		head.add(PanelParts.link("Pop out", actions::popOut), BorderLayout.EAST);
		head.setMaximumSize(new Dimension(Integer.MAX_VALUE, head.getPreferredSize().height));
		addLeft(column, head);
		column.add(Box.createVerticalStrut(3));
		addLeft(column, new BoardView(view, board, owner, ui.getSquare(), aiming, cell -> actions.square(cell.equals(ui.getSquare()) && !aiming ? null : cell)));
		column.add(Box.createVerticalStrut(4));
		if (ui.getSquare() == null)
		{
			addLeft(column, small(view.getMe() == null || aiming ? "Click a square to see its tile." : hint(view, board), QUIET));
			return;
		}
		addLeft(column, squareCard(board, ui.getSquare(), in, aiming ? null : actions));
	}

	/** What clicking a square on this board is good for. */
	static String hint(BattleData.View view, BattleData.Board board)
	{
		BattleData.Me me = view.getMe();
		boolean ours = me != null && me.getTeamId() == board.getTeamId();
		return me != null && !ours && me.isCanSpy() ? "Click a square to see its tile, or to use a Spyglass on it."
			: ours && me.isCanRepair() ? "Click a hit square with a green edge to repair it." : "Click a square to see its tile.";
	}

	static boolean repairable(BattleData.View view, BattleData.Board board, BattleData.Cell square)
	{
		BattleData.Shot shot = board.shot(square);
		BattleData.Ship ship = board.ship(square);
		return view.getMe() != null && view.getMe().isCanRepair() && view.getMe().getTeamId() == board.getTeamId()
			&& shot != null && shot.isHit() && !shot.isSunk() && (ship == null || !ship.isSunk());
	}

	/** {@code actions} null leaves out the buttons. */
	static Card squareCard(BattleData.Board board, BattleData.Cell square, Input in, Actions actions)
	{
		BattleData.View view = in.getView();
		BattleData.Blocked blocked = board.blocked(square);
		BattleData.Checked checked = board.checked(square);
		BattleData.Hidden hidden = board.hidden(square);
		BattleData.Tile tile = board.tile(square);
		BattleData.Shot shot = board.shot(square);
		BattleData.Ship ship = board.ship(square);
		Card card = new Card(null).outlined(TEXT, PanelParts.CARD_HOVER);
		JPanel top = new JPanel(new BorderLayout(6, 0));
		top.setOpaque(false);
		top.add(PanelParts.itemBox(itemOf(tile), 26), BorderLayout.WEST);
		top.add(PanelParts.bold(square.square() + (tile != null ? ": " + tile.getName() : ""), TEXT), BorderLayout.CENTER);
		card.addWide(top);
		card.gap();
		if (shot != null)
		{
			String what = !shot.isHit() ? "barrel".equals(shot.getFound()) ? "Miss, and a naphtha barrel" : "kit".equals(shot.getFound()) ? "Miss, and a repair kit" : "Miss" : ship != null && ship.isSunk() ? "Sunk: " + ship.getName()
				: "Hit" + (shot.getShip() != null ? ": " + shot.getShip() : "");
			card.add(PanelParts.status(shot.isHit() ? BAD : new Color(0x6F, 0xB8, 0xE8), what));
			card.add(small((shot.getRsn() != null ? shot.getRsn() : "Staff") + (shot.getItem() != null ? " with " + shot.getItem() : "")
				+ ", " + ClanView.ago(shot.time(), in.getNow()), QUIET));
			if (shot.getAim() != null)
			{
				card.add(small("Aimed at " + shot.getAim().square() + ", it drifted in the fog.", TEXT));
			}
		}
		else if (ship != null)
		{
			card.add(small(ship.getName() + " is here, still untouched on this square.", TEXT));
		}
		else if (hidden != null)
		{
			card.add(small("We hid a " + ("kit".equals(hidden.getKind()) ? "repair kit" : "naphtha barrel") + " here.", TEXT));
		}
		if (shot == null && blocked != null)
		{
			boolean ours = view.getMe() != null && view.getMe().getTeamId() == board.getTeamId();
			boolean hold = view.getRules() != null && "hold".equals(view.getRules().getBlockedDrop());
			card.add(PanelParts.status(BAD, "Blocked for " + blocked.left(in.getNow())));
			card.add(small(ours ? "They hit our naphtha barrel." : hold ? "A drop now is held, and fires when it opens." : "A drop now doesn't count and has to be done again.", TEXT));
		}
		else if (shot == null && view.foggy(square) && view.isLive())
		{
			card.add(small("In the fog: a shot here lands on a random square inside it.", TEXT));
		}
		BattleData.Shot strayed = shot != null ? null : ClanView.orEmpty(board.getShots()).stream()
			.filter(s -> s.isStillOpen() && square.equals(s.getAim())).reduce((a, b) -> b).orElse(null);
		if (strayed != null)
		{
			card.add(small("Still open. " + (strayed.getRsn() != null ? strayed.getRsn() : "Someone") + " got this, but the shot drifted to "
				+ new BattleData.Cell(strayed.getRow(), strayed.getCol()).square() + ". Get another one to fire here.", HIGHLIGHT));
		}
		if (shot == null && checked != null)
		{
			card.add(PanelParts.status(Boolean.TRUE.equals(checked.getShip()) ? GOOD : QUIET,
				checked.getShip() == null ? "The enemy checked this square" : checked.getShip() ? "There's a ship here" : "No ship here"));
		}
		if (tile != null && tile.getDescription() != null)
		{
			card.add(small(tile.getDescription(), TEXT));
		}
		if (tile != null && shot == null && ClanView.orEmpty(tile.getItems()).size() > 1)
		{
			card.add(small("Any of: " + String.join(", ", tile.getItems()), QUIET));
		}
		boolean spy = view.getMe() != null && view.getMe().isCanSpy() && view.getMe().getTeamId() != board.getTeamId() && shot == null && checked == null;
		boolean repair = repairable(view, board, square);
		if (actions != null && (spy || repair))
		{
			card.gap();
			card.addWide(in.getFiring() != null ? small("Asking the website…", QUIET)
				: PanelParts.button((spy ? "Use a Spyglass on " : "Repair ") + square.square(), true, () -> actions.use(in.getEvent(), spy ? SPYGLASS : REPAIR, square)));
		}
		return card;
	}

	private static Integer itemOf(BattleData.Tile tile)
	{
		return tile == null ? null : tile.getItemId() != null ? tile.getItemId() : PanelParts.itemNamed(tile.getName());
	}

	/** One fleet: every ship as it was designed, the sunk ones crossed through. */
	private static void ships(JPanel column, BattleData.View view, BattleData.Team team)
	{
		addCard(column, PanelParts.section(team.getName()));
		BattleData.Board board = view.board(team.getId());
		Map<String, Integer> sunk = new HashMap<>();
		for (BattleData.Ship s : ClanView.orEmpty(board != null ? board.getShips() : null))
		{
			if (s.isSunk())
			{
				sunk.merge(s.getDesignId(), 1, Integer::sum);
			}
		}
		Card card = new Card(null);
		for (BattleData.Design design : ClanView.orEmpty(view.getDesigns()))
		{
			int down = sunk.getOrDefault(design.getId(), 0);
			for (int i = 0; i < design.getCount(); i++)
			{
				boolean gone = i >= design.getCount() - down;
				JPanel row = new JPanel(new BorderLayout(8, 0));
				row.setOpaque(false);
				row.add(new ShipPicture(design.getCells(), gone), BorderLayout.WEST);
				row.add(PanelParts.cut(design.getName(), gone ? QUIET : TEXT), BorderLayout.CENTER);
				row.add(PanelParts.plain(gone ? "Sunk" : design.getCells().size() + " squares", gone ? BAD : QUIET), BorderLayout.EAST);
				card.addWide(row);
				card.add(Box.createVerticalStrut(3));
			}
		}
		addCard(column, card);
	}

	/** Shots, and what the extras did. A shot that found a barrel or kit is told as that find. */
	private static void log(JPanel column, BattleData.View view, Input in)
	{
		List<Object[]> shots = new ArrayList<>();
		Map<Long, BattleData.Extra> finds = new HashMap<>();
		for (BattleData.Extra x : ClanView.orEmpty(view.getExtras()))
		{
			if (x.getShotId() != null && BattleArt.found(x.getKind()) != null)
			{
				finds.put(x.getShotId(), x);
			}
			shots.add(new Object[]{x, null});
		}
		for (BattleData.Board b : ClanView.orEmpty(view.getBoards()))
		{
			BattleData.Team by = view.getTeams().stream().filter(t -> t.getId() != b.getTeamId()).findFirst().orElse(null);
			for (BattleData.Shot s : ClanView.orEmpty(b.getShots()))
			{
				if (!finds.containsKey(s.getId()))
				{
					shots.add(new Object[]{s, by});
				}
			}
		}
		shots.sort(java.util.Comparator.comparing((Object[] row) -> row[0] instanceof BattleData.Shot ? ((BattleData.Shot) row[0]).time()
			: ((BattleData.Extra) row[0]).time(), java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())).reversed());
		if (shots.isEmpty())
		{
			addCard(column, small("No shots yet. Any drop on the board fires one.", QUIET));
			return;
		}
		for (Object[] row : shots.subList(0, Math.min(LOG_ROWS, shots.size())))
		{
			if (row[0] instanceof BattleData.Extra)
			{
				BattleData.Extra x = (BattleData.Extra) row[0];
				Card card = new Card(null);
				card.setBorder(new javax.swing.border.EmptyBorder(4, 6, 4, 6));
				card.add(PanelParts.status("barrel".equals(x.getKind()) || "blocked".equals(x.getKind()) || "held".equals(x.getKind()) ? BAD : "fog".equals(x.getKind()) ? QUIET : GOOD,
					x.getTitle() + " " + ClanView.ago(x.time(), in.getNow())));
				card.add(small(x.getText(), QUIET));
				column.add(Box.createVerticalStrut(4));
				addLeft(column, card);
				continue;
			}
			BattleData.Shot s = (BattleData.Shot) row[0];
			String at = new BattleData.Cell(s.getRow(), s.getCol()).square();
			Card card = new Card(null);
			card.setBorder(new javax.swing.border.EmptyBorder(4, 6, 4, 6));
			JPanel line = new JPanel(new BorderLayout(6, 0));
			line.setOpaque(false);
			line.add(new javax.swing.JLabel(new javax.swing.ImageIcon(s.isSunk() ? BattleArt.SUNK : s.isHit() ? BattleArt.HIT : BattleArt.MISS)), BorderLayout.WEST);
			JPanel words = PanelParts.column();
			JComponent who = PanelParts.cut((s.getRsn() != null ? s.getRsn() : "Staff") + " · " + ClanView.ago(s.time(), in.getNow()),
				BattleMessages.colour((BattleData.Team) row[1], TEXT));
			JComponent what = PanelParts.cut((s.isSunk() ? "Sank the " + (s.getShip() != null ? s.getShip() : "ship")
				: s.isHit() ? "Hit " + (s.getShip() != null ? "the " + s.getShip() : "a ship") : "Missed") + " at " + at, TEXT);
			JComponent with = PanelParts.cut(s.getItem() != null ? s.getItem() : s.getTile(), QUIET);
			for (JComponent c : new JComponent[]{who, what, with})
			{
				c.setAlignmentX(LEFT);
				words.add(c);
			}
			line.add(words, BorderLayout.CENTER);
			card.addWide(line);
			column.add(Box.createVerticalStrut(4));
			addLeft(column, card);
		}
		if (shots.size() > LOG_ROWS)
		{
			column.add(Box.createVerticalStrut(4));
			addLeft(column, small("The full log is on the website.", QUIET));
		}
	}

	private static void addLeft(JPanel column, JComponent c)
	{
		c.setAlignmentX(LEFT);
		column.add(c);
	}

	private static class ShipPicture extends JComponent
	{
		private static final int CELL = 11;
		private final List<BattleData.Cell> cells;
		private final boolean sunk;

		ShipPicture(List<BattleData.Cell> cells, boolean sunk)
		{
			this.cells = BattleArt.normalise(ClanView.orEmpty(cells));
			this.sunk = sunk;
			setPreferredSize(new Dimension(Math.max(5, BattleArt.width(this.cells)) * CELL, BattleArt.height(this.cells) * CELL));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			BattleArt.ship((Graphics2D) g, cells, sunk, 0, (getHeight() - BattleArt.height(cells) * CELL) / 2.0, CELL);
		}
	}

	/** One team's waters. It draws only what the website sent, which leaves out ships this member may not see. */
	static class BoardView extends JComponent
	{
		private static final int EDGE = 12;
		/** Squares this big have room for the tile's name. */
		private static final int NAMED_FROM = 84;
		private final BattleData.View view;
		private final BattleData.Board board;
		private final Color colour;
		private final BattleData.Cell selected;
		private final boolean aiming;
		private final long last;
		private final Map<BattleData.Cell, BufferedImage> pictures = new HashMap<>();
		private BattleData.Cell hover;

		BoardView(BattleData.View view, BattleData.Board board, BattleData.Team owner, BattleData.Cell selected, boolean aiming,
			Consumer<BattleData.Cell> pick)
		{
			this.view = view;
			this.board = board;
			this.colour = BattleMessages.colour(owner, SEA_LINE);
			this.selected = selected;
			this.aiming = aiming;
			this.last = ClanView.orEmpty(board.getShots()).stream().mapToLong(BattleData.Shot::getId).max().orElse(-1);
			for (BattleData.Tile t : ClanView.orEmpty(board.getTiles()))
			{
				PanelParts.itemImage(itemOf(t), img ->
				{
					pictures.put(new BattleData.Cell(t.getRow(), t.getCol()), img);
					repaint();
				});
			}
			if (pick == null)
			{
				return;
			}
			setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
			setToolTipText("");
			MouseAdapter mouse = new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					BattleData.Cell cell = at(e);
					if (cell != null)
					{
						pick.accept(cell);
					}
				}

				@Override
				public void mouseMoved(MouseEvent e)
				{
					hover = at(e);
					repaint();
				}

				@Override
				public void mouseExited(MouseEvent e)
				{
					hover = null;
					repaint();
				}
			};
			addMouseListener(mouse);
			addMouseMotionListener(mouse);
		}

		int shots()
		{
			return ClanView.orEmpty(board.getShots()).size();
		}

		private int cell(int width)
		{
			return cell(view, width);
		}

		private static int cell(BattleData.View view, int width)
		{
			return Math.max(1, (width - EDGE - 1) / Math.max(1, view.getColumns()));
		}

		static int heightFor(BattleData.View view, int width)
		{
			return EDGE + cell(view, width) * view.getRows() + 1;
		}

		@Override
		public Dimension getPreferredSize()
		{
			int w = getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 220;
			return new Dimension(w, heightFor(view, w));
		}

		@Override
		public Dimension getMaximumSize()
		{
			return getPreferredSize();
		}

		private BattleData.Cell at(MouseEvent e)
		{
			int size = cell(getWidth());
			int col = Math.floorDiv(e.getX() - EDGE, size);
			int row = Math.floorDiv(e.getY() - EDGE, size);
			return row >= 0 && col >= 0 && row < view.getRows() && col < view.getColumns() ? new BattleData.Cell(row, col) : null;
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			BattleData.Cell cell = at(e);
			BattleData.Tile tile = cell != null ? board.tile(cell) : null;
			return cell == null ? null : cell.square() + (tile != null ? ": " + tile.getName() : "")
				+ (board.blocked(cell) != null ? " (blocked)" : view.foggy(cell) ? " (in the fog)" : "");
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			int size = cell(getWidth());
			int w = size * view.getColumns();
			int h = size * view.getRows();
			g.setFont(FontManager.getRunescapeSmallFont());
			g.setColor(QUIET);
			for (int c = 0; c < view.getColumns(); c++)
			{
				letter(g, String.valueOf((char) ('A' + c)), EDGE + c * size + size / 2, EDGE - 2);
			}
			for (int r = 0; r < view.getRows(); r++)
			{
				letter(g, String.valueOf(r + 1), EDGE / 2, EDGE + r * size + size / 2 + 5);
			}
			g.translate(EDGE, EDGE);
			g.setColor(SEA);
			g.fillRect(0, 0, w, h);
			for (BattleData.Shot s : ClanView.orEmpty(board.getShots()))
			{
				g.setColor(s.isHit() ? new Color(0x5A, 0x1C, 0x18) : new Color(0x0A, 0x1B, 0x22));
				g.fillRect(s.getCol() * size, s.getRow() * size, size, size);
			}
			for (BattleData.Ship s : ClanView.orEmpty(board.getShips()))
			{
				int row = s.getCells().stream().mapToInt(BattleData.Cell::getRow).min().orElse(0);
				int col = s.getCells().stream().mapToInt(BattleData.Cell::getCol).min().orElse(0);
				BattleArt.ship(g, s.getCells(), s.isSunk(), col * size, row * size, size);
			}
			g.setColor(SEA_LINE);
			for (int c = 1; c < view.getColumns(); c++)
			{
				g.drawLine(c * size, 0, c * size, h);
			}
			for (int r = 1; r < view.getRows(); r++)
			{
				g.drawLine(0, r * size, w, r * size);
			}
			for (int r = 0; r < view.getRows(); r++)
			{
				for (int c = 0; c < view.getColumns(); c++)
				{
					square(g, new BattleData.Cell(r, c), c * size, r * size, size);
				}
			}
			if (view.getFog() != null)
			{
				BattleArt.fog(g, view.getFog().getCells(), view.getColumns(), view.getRows(), size);
			}
			g.setColor(colour);
			g.drawRect(0, 0, w, h);
			g.dispose();
		}

		private static void letter(Graphics2D g, String text, int x, int y)
		{
			g.drawString(text, x - g.getFontMetrics().stringWidth(text) / 2, y);
		}

		private void square(Graphics2D g, BattleData.Cell cell, int x, int y, int size)
		{
			BattleData.Shot shot = board.shot(cell);
			BattleData.Ship ship = board.ship(cell);
			boolean down = shot != null && shot.isHit() && (shot.isSunk() || (ship != null && ship.isSunk()));
			BufferedImage item = pictures.get(cell);
			BattleData.Blocked blocked = shot == null ? board.blocked(cell) : null;
			if (blocked != null)
			{
				// Plain grey with the time left filling it, so it can't be taken for a miss.
				Graphics2D closed = (Graphics2D) g.create();
				closed.setColor(new Color(0x3B, 0x40, 0x45));
				closed.fillRect(x + 1, y + 1, size - 1, size - 1);
				if (item != null)
				{
					closed.setComposite(AlphaComposite.SrcOver.derive(0.1f));
					fit(closed, item, x + 2, y + 2, size - 4);
					closed.setComposite(AlphaComposite.SrcOver);
				}
				String left = blocked.left(Instant.now());
				// The game's font is sharp only at whole multiples of 16.
				closed.setFont(FontManager.getRunescapeBoldFont().deriveFont(size >= NAMED_FROM ? 48f : size >= 50 ? 32f : 16f));
				PanelParts.shadowed(closed, left, x + size / 2, y + (size + closed.getFontMetrics().getAscent()) / 2 - 1, Color.WHITE);
				closed.dispose();
				edge(g, cell, x, y, size, null);
				return;
			}
			BattleData.Hidden hidden = shot == null ? board.hidden(cell) : null;
			BattleData.Checked checked = shot == null ? board.checked(cell) : null;
			if (checked != null)
			{
				g.setColor(Boolean.TRUE.equals(checked.getShip()) ? new Color(0x63, 0xC2, 0x83, 90) : new Color(0x7F, 0xB7, 0xC9, 60));
				g.fillRect(x + 1, y + 1, size - 1, size - 1);
			}
			BattleData.Tile tile = size >= NAMED_FROM ? board.tile(cell) : null;
			int name = tile != null ? 14 : 0;
			if (tile != null)
			{
				g.setFont(FontManager.getRunescapeSmallFont());
				PanelParts.shadowed(g, PanelParts.cutTo(g.getFontMetrics(), tile.getName(), size - 6), x + size / 2, y + size - 4, shot != null ? QUIET : TEXT);
			}
			// A square this small has room for the item or the mark, so a hit one shows just the mark.
			if (hidden != null)
			{
				fit(g, BattleArt.found(hidden.getKind()), x + 2 + name / 2, y + 2, size - 4 - name);
			}
			else if (item != null && shot == null)
			{
				fit(g, item, x + 2 + name / 2, y + 2, size - 4 - name);
			}
			if (checked != null)
			{
				fit(g, BattleArt.SPYGLASS, x + size / 2, y + size / 2, size / 2 - 1);
			}
			if (shot != null)
			{
				BufferedImage found = BattleArt.found(shot.getFound());
				BufferedImage mark = down ? BattleArt.SUNK : shot.isHit() ? BattleArt.HIT : found != null ? found : BattleArt.MISS;
				fit(g, mark, x + 1 + name / 2, y + 1, size - 2 - name);
			}
			if (aiming && shot != null)
			{
				Graphics2D dim = (Graphics2D) g.create();
				dim.setComposite(AlphaComposite.SrcOver.derive(0.45f));
				dim.setColor(Color.BLACK);
				dim.fillRect(x, y, size, size);
				dim.dispose();
			}
			edge(g, cell, x, y, size, shot != null && shot.getId() == last ? GOLD : repairable(view, board, cell) ? GOOD : null);
		}

		private void edge(Graphics2D g, BattleData.Cell cell, int x, int y, int size, Color otherwise)
		{
			Color edge = cell.equals(selected) ? Color.WHITE : cell.equals(hover) ? HIGHLIGHT : otherwise;
			if (edge != null)
			{
				g.setColor(edge);
				g.drawRect(x, y, size, size);
				if (cell.equals(selected))
				{
					g.drawRect(x + 1, y + 1, size - 2, size - 2);
				}
			}
		}

		private static void fit(Graphics2D g, BufferedImage img, int x, int y, int room)
		{
			double s = PanelParts.pixelScale(Math.min(room / (double) img.getWidth(), room / (double) img.getHeight()));
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, s >= 1 ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
				: RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			int w = (int) Math.round(img.getWidth() * s);
			int h = (int) Math.round(img.getHeight() * s);
			g.drawImage(img, x + (room - w) / 2, y + (room - h) / 2, w, h, null);
		}
	}
}
