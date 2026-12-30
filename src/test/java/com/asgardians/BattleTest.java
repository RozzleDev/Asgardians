package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.Test;

public class BattleTest
{
	private static final Gson GSON = new Gson();
	private static final Instant NOW = Instant.parse("2026-12-29T20:00:00Z");
	private static final String ME = "\"me\":{\"teamId\":1,\"rsn\":\"Clo\",\"canPlace\":true,\"waiting\":[%s]}";
	private static final String WAITING = "{\"id\":9,\"rsn\":\"Clo\",\"item\":\"Dragon claws\",\"itemId\":13652,\"canAim\":true},"
		+ "{\"id\":10,\"rsn\":\"Freya\",\"item\":\"Elder maul\",\"canAim\":false}";

	/** Two 4 by 4 boards. Team 1 has sunk the two-square Skiff at A1 and missed at D4; team 2 has hit team 1's ship at B2. */
	private static BattleData.View view(String status, String more)
	{
		return GSON.fromJson("{\"name\":\"Battle\",\"status\":\"" + status + "\",\"rows\":4,\"columns\":4,\"startsAt\":\"2026-12-30T20:00:00Z\","
			+ "\"designs\":[{\"id\":\"s\",\"name\":\"Skiff\",\"count\":2,\"cells\":[{\"row\":0,\"col\":0},{\"row\":0,\"col\":1}]}],"
			+ "\"teams\":[{\"id\":2,\"name\":\"Team Bifrost\",\"colour\":\"#c8602a\",\"fleetLocked\":true,\"shots\":1,\"hits\":1,\"shipsSunk\":0},"
			+ "{\"id\":1,\"name\":\"Team Yggdrasil\",\"colour\":\"nonsense\",\"captain\":\"Clo\",\"fleetLocked\":false,\"shots\":3,\"hits\":2,\"shipsSunk\":1}],"
			+ "\"boards\":[{\"teamId\":1,\"fleetVisible\":true,\"tiles\":[],\"shots\":[{\"id\":4,\"row\":1,\"col\":1,\"hit\":true,\"rsn\":\"Loki\",\"at\":\"2026-12-29T19:00:00Z\"}],"
			+ "\"ships\":[{\"designId\":\"s\",\"name\":\"Skiff\",\"cells\":[{\"row\":1,\"col\":1},{\"row\":1,\"col\":2}]}]},"
			+ "{\"teamId\":2,\"tiles\":[{\"key\":\"a\",\"name\":\"Abyssal whip\",\"itemId\":4151,\"row\":2,\"col\":2,\"items\":[\"Abyssal whip\"]}],"
			+ "\"shots\":[{\"id\":1,\"row\":0,\"col\":0,\"hit\":true,\"rsn\":\"Clo\"},{\"id\":2,\"row\":0,\"col\":1,\"hit\":true,\"sunk\":true,\"ship\":\"Skiff\",\"rsn\":\"Clo\"},"
			+ "{\"id\":3,\"row\":3,\"col\":3}],\"ships\":[{\"designId\":\"s\",\"name\":\"Skiff\",\"sunk\":true,\"cells\":[{\"row\":0,\"col\":0},{\"row\":0,\"col\":1}]}]}]"
			+ (more != null ? "," + more : "") + "}", BattleData.View.class);
	}

	private static BattleData.FeedShot shot(long id, int team, boolean hit, boolean sunk, String ship)
	{
		BattleData.FeedShot s = new BattleData.FeedShot();
		s.setId(id);
		s.setTeamId(team);
		s.setSquare("C4");
		s.setHit(hit);
		s.setSunk(sunk);
		s.setShip(ship);
		s.setRsn("Freya");
		s.setItem("Elder maul");
		return s;
	}

	private static String line(BattleData.FeedShot s, int left)
	{
		return BattleMessages.line(s, 1, "Clo", left);
	}

	@Test
	public void eachShotIsToldFromTheMembersOwnSide()
	{
		assertEquals("Battleships: HIT! Freya's Elder maul hit a ship at C4.", line(shot(1, 1, true, false, null), 2));
		assertEquals("Battleships: HIT! Freya's Elder maul hit their Skiff at C4.", line(shot(1, 1, true, false, "Skiff"), 2));
		assertEquals("Battleships: Miss. Freya's Elder maul splashed down at C4.", line(shot(1, 1, false, false, null), 2));
		assertEquals("Battleships: SUNK! Freya's Elder maul sank their Skiff at C4. 1 enemy ship left.", line(shot(1, 1, true, true, "Skiff"), 1));
		assertEquals("Battleships: SUNK! Freya's Elder maul sank their Skiff at C4. That was the last one!", line(shot(1, 1, true, true, "Skiff"), 0));
		assertEquals("Battleships: We've been hit! Freya's Elder maul hit our Skiff at C4.", line(shot(1, 2, true, false, "Skiff"), 2));
		assertEquals("Battleships: Freya's Elder maul sank our Skiff at C4. 1 of our ships left.", line(shot(1, 2, true, true, "Skiff"), 1));
		assertEquals("Battleships: Their shot at C4 missed.", line(shot(1, 2, false, false, null), 2));
		assertEquals("Battleships: SUNK! Freya's Elder maul sank their Skiff at C4.", line(shot(1, 1, true, true, "Skiff"), -1));
	}

	@Test
	public void aMembersOwnShotSaysYour()
	{
		BattleData.FeedShot s = shot(1, 1, true, false, null);
		s.setRsn("clo");
		assertTrue(line(s, 2).contains("Your Elder maul hit a ship"));
		s.setRsn(null);
		assertTrue(line(s, 2).contains("A shot hit a ship"));
	}

	@Test
	public void shipsLeftCountsBackThroughOneBatch()
	{
		BattleData.View view = view("live", null);
		view.team(1).setShipsSunk(2);
		List<BattleData.FeedShot> batch = List.of(shot(5, 1, true, true, "Skiff"), shot(6, 2, false, false, null), shot(7, 1, true, true, "Skiff"));
		assertEquals(1, BattleMessages.left(view, batch, batch.get(0)));
		assertEquals(0, BattleMessages.left(view, batch, batch.get(2)));
		view.team(1).setShipsSunk(null);
		assertEquals(-1, BattleMessages.left(view, batch, batch.get(0)));
	}

	@Test
	public void theResultIsToldOnlyWhenItChanges()
	{
		BattleData.View ended = view("ended", "\"result\":{\"confirmed\":false}");
		BattleData.View done = view("final", "\"result\":{\"confirmed\":true,\"winnerTeamId\":2}");
		assertNull("not on the first look after logging in", BattleMessages.resultLine(null, done));
		assertNull(BattleMessages.resultLine("ended", ended));
		assertEquals("Battleships: the battle is over. Staff are checking the result.", BattleMessages.resultLine("live", ended));
		assertEquals("Battleships: Team Bifrost won the battle!", BattleMessages.resultLine("ended", done));
		assertEquals("Battleships: it's a draw!", BattleMessages.resultLine("live", view("final", "\"result\":{\"confirmed\":true,\"draw\":true}")));
	}

	@Test
	public void popupsPlayOneAtATimeAndBusySpellsSkipMisses()
	{
		AtomicLong clock = new AtomicLong(1000);
		BattleOverlay overlay = new BattleOverlay(null, () -> true, clock::get);
		assertNull(overlay.playing());
		BattleMessages.Popup miss = BattleMessages.popup(shot(1, 1, false, false, null), 1, "Clo", 2);
		BattleMessages.Popup hit = BattleMessages.popup(shot(2, 1, true, false, null), 1, "Clo", 2);
		BattleMessages.Popup sunk = BattleMessages.popup(shot(3, 2, true, true, "Skiff"), 1, "Clo", 1);
		overlay.add(hit);
		overlay.add(sunk);
		assertEquals(hit, overlay.playing());
		clock.addAndGet(BattleOverlay.duration(BattleMessages.Kind.HIT) - 1);
		assertEquals(hit, overlay.playing());
		clock.addAndGet(1);
		assertEquals(sunk, overlay.playing());
		overlay.add(hit);
		overlay.add(miss);
		overlay.add(hit);
		overlay.add(hit);
		overlay.add(hit);
		clock.addAndGet(BattleOverlay.duration(BattleMessages.Kind.SUNK));
		for (int i = 0; i < BattleOverlay.MAX_WAITING; i++)
		{
			assertEquals(hit, overlay.playing());
			clock.addAndGet(BattleOverlay.duration(BattleMessages.Kind.HIT));
		}
		assertNull(overlay.playing());
	}

	@Test
	public void everyPopupDrawsAtEveryMoment()
	{
		Graphics2D g = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB).createGraphics();
		for (boolean mine : new boolean[]{true, false})
		{
			for (BattleData.FeedShot s : List.of(shot(1, mine ? 1 : 2, false, false, null), shot(1, mine ? 1 : 2, true, false, null),
				shot(1, mine ? 1 : 2, true, true, "Skiff")))
			{
				BattleMessages.Popup popup = BattleMessages.popup(s, 1, "Clo", 3);
				Dimension size = BattleOverlay.paint(g, popup, 0);
				for (long t = 0; t <= BattleOverlay.duration(popup.getKind()); t += 50)
				{
					assertEquals("it never changes size while playing", size, BattleOverlay.paint(g, popup, t));
				}
			}
		}
		g.dispose();
	}

	@Test
	public void hullsDrawForAnyShape()
	{
		BufferedImage img = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		String[] shapes = {"0,0", "0,0 0,1 0,2 0,3 0,4", "3,2 2,2 2,3 1,3", "0,0 0,1 1,0 1,1", "0,1 1,0 1,1 1,2 2,1"};
		for (String shape : shapes)
		{
			List<BattleData.Cell> cells = new ArrayList<>();
			for (String c : shape.split(" "))
			{
				cells.add(new BattleData.Cell(Integer.parseInt(c.split(",")[0]), Integer.parseInt(c.split(",")[1])));
			}
			BattleArt.ship(g, cells, false, 0, 0, 40);
			BattleData.Cell first = BattleArt.normalise(cells).get(0);
			assertTrue(shape, (img.getRGB(first.getCol() * 40 + 20, first.getRow() * 40 + 20) >>> 24) > 0);
			BattleArt.ship(g, cells, true, 0, 0, 40);
		}
		BattleArt.ship(g, null, false, 0, 0, 40);
		g.dispose();
	}

	// ---- the panel ----

	private static class Picked implements BattleTabs.Actions
	{
		private final List<String> done = new ArrayList<>();

		public void tab(String tab)
		{
			done.add("tab " + tab);
		}

		public void square(BattleData.Cell square)
		{
			done.add("square " + (square != null ? square.square() : null));
		}

		public void aim(Long shotId)
		{
			done.add("aim " + shotId);
		}

		public void fire(ClanData.Event event, long shotId, BattleData.Cell square)
		{
			done.add("fire " + shotId + " " + square.square());
		}
	}

	private static ClanData.Event event(String id, String status, String team)
	{
		return GSON.fromJson("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"type\":\"bingo\",\"status\":\"" + status + "\",\"battleships\":true,"
			+ "\"hasBoard\":true,\"endsAt\":\"2026-12-28T20:00:00Z\",\"url\":\"https://asgardiansclan.com/battleships/1\""
			+ (team != null ? ",\"teamId\":\"" + team + "\"" : "") + "}", ClanData.Event.class);
	}

	private static JPanel draw(BattleData.View view, String tab, BattleData.Cell square, Long aiming, Picked actions)
	{
		JPanel column = PanelParts.column();
		BattleTabs.draw(column, new BattleTabs.Input(event("b", "live", "t1"), view, null, NOW, "https://asgardiansclan.com", null),
			new BattleTabs.Ui(tab, square, aiming), actions);
		return column;
	}

	private static List<Component> all(Container c)
	{
		List<Component> out = new ArrayList<>();
		for (Component child : c.getComponents())
		{
			out.add(child);
			if (child instanceof Container)
			{
				out.addAll(all((Container) child));
			}
		}
		return out;
	}

	private static String text(Container c)
	{
		return all(c).stream().filter(x -> x instanceof JLabel && ((JLabel) x).getText() != null)
			.map(x -> ((JLabel) x).getText().replaceAll("<[^>]*>", "")).collect(Collectors.joining(" | "))
			+ " | " + all(c).stream().filter(x -> x instanceof JButton).map(x -> ((JButton) x).getText()).collect(Collectors.joining(" | "));
	}

	private static JButton button(Container c, String label)
	{
		return all(c).stream().filter(x -> x instanceof JButton && label.equals(((JButton) x).getText())).map(x -> (JButton) x).findFirst().orElse(null);
	}

	@Test
	public void theBoardOpensOnTheEnemyWithNothingPicked()
	{
		String shown = text(draw(view("live", String.format(ME, "")), null, null, null, new Picked()));
		assertTrue(shown, shown.contains("Team Bifrost's waters"));
		assertTrue(shown, shown.contains("Team Yggdrasil (you)"));
		assertTrue(shown, shown.contains("1/2 sunk"));
		String ours = text(draw(view("live", String.format(ME, "")), BattleTabs.OURS, new BattleData.Cell(1, 2), null, new Picked()));
		assertTrue(ours, ours.contains("Team Yggdrasil's waters"));
		assertTrue(ours, ours.contains("Skiff is here"));
	}

	@Test
	public void visitorsSeeTheTeamsByName()
	{
		String shown = text(draw(view("live", null), BattleTabs.OURS, null, null, new Picked()));
		assertTrue(shown, shown.contains("Yggdrasil's waters"));
		assertFalse(shown, shown.contains("(you)"));
		assertEquals("Yggdrasil", BattleTabs.shortName(view("live", null).team(1)));
	}

	@Test
	public void aRepeatDropIsAimedThenFired()
	{
		BattleData.View view = view("live", String.format(ME, WAITING));
		Picked picked = new Picked();
		JPanel page = draw(view, null, null, null, picked);
		assertNull("only drops this member may aim", button(page, "Aim Elder maul"));
		button(page, "Aim Dragon claws").doClick();
		assertNull("no square picked yet", button(draw(view, null, null, 9L, picked), "Fire at C3"));
		button(draw(view, null, new BattleData.Cell(2, 2), 9L, picked), "Fire at C3").doClick();
		JPanel taken = draw(view, null, new BattleData.Cell(0, 0), 9L, picked);
		assertNull("that square has been hit", button(taken, "Fire at A1"));
		assertTrue(text(taken).contains("A1 has been hit already"));
		assertEquals(List.of("aim 9", "fire 9 C3"), picked.done);
	}

	@Test
	public void clickingASquarePicksIt()
	{
		Picked picked = new Picked();
		BattleData.View view = view("live", String.format(ME, ""));
		BattleTabs.BoardView board = new BattleTabs.BoardView(view, view.board(2), view.team(2), null, false, picked::square);
		board.setSize(213, 220);
		for (int[] at : new int[][]{{12 + 50 * 2 + 5, 12 + 50 + 5}, {3, 3}, {212, 219}})
		{
			board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_PRESSED, 0, 0, at[0], at[1], 1, false, MouseEvent.BUTTON1));
		}
		assertEquals("clicks on the letters and past the edge do nothing", List.of("square C2"), picked.done);
	}

	@Test
	public void placingPointsTheCaptainAtTheWebsite()
	{
		JPanel page = draw(view("placing", String.format(ME, "")), null, null, null, new Picked());
		String shown = text(page);
		assertNotNull(shown, button(page, "Place our fleet"));
		assertTrue(shown, shown.contains("Team Bifrost: locked in"));
		assertTrue(shown, shown.contains("OUR FLEET"));
		assertNull(button(draw(view("placing", null), null, null, null, new Picked()), "Place our fleet"));
	}

	@Test
	public void theWinnerHeadsTheFinishedPage()
	{
		assertTrue(text(draw(view("final", "\"result\":{\"confirmed\":true,\"winnerTeamId\":1,\"reason\":\"time\"}"), null, null, null, new Picked()))
			.contains("Team Yggdrasil won! | Time ran out."));
		assertTrue(text(draw(view("ended", "\"result\":{\"confirmed\":false}"), null, null, null, new Picked())).contains("Staff are checking the result."));
	}

	// ---- which event ----

	private static ClanView views(ClanData.Event... events)
	{
		List<ClanView.EventView> out = new ArrayList<>();
		for (ClanData.Event e : events)
		{
			out.add(new ClanView.EventView(e, null, List.of(), null));
		}
		return new ClanView(out, List.of(), NOW, null);
	}

	private static String shown(ClanView view, String picked)
	{
		ClanView.EventView battle = ClanTabs.battleEvent(view, picked);
		return battle != null ? battle.getEvent().getId() : null;
	}

	@Test
	public void theBattleTakesTheBingoPageOnlyWhenItShould()
	{
		ClanData.Event bingo = event("bingo", "live", "t9");
		bingo.setBattleships(false);
		assertNull(shown(views(bingo), null));
		assertEquals("their own live battle", "b", shown(views(bingo, event("b", "live", "t1")), null));
		assertNull("unless they picked the bingo", shown(views(bingo, event("b", "live", "t1")), "bingo"));
		assertNull("a battle still to come waits behind a running bingo", shown(views(bingo, event("b", "upcoming", "t1")), null));
		assertEquals("b", shown(views(bingo, event("b", "upcoming", "t1")), "b"));
		assertEquals("b", shown(views(event("b", "finished", null)), null));
		assertEquals("mine", shown(views(event("other", "live", null), event("mine", "upcoming", "t1")), "mine"));
	}

	@Test
	public void aFinishedBattleStaysForThreeDays()
	{
		assertTrue(event("b", "finished", null).isRecentBattle(NOW));
		assertFalse(event("b", "finished", null).isRecentBattle(NOW.plusSeconds(3 * 86400)));
		assertFalse(event("b", "live", null).isRecentBattle(NOW));
	}

	@Test
	public void bingoTileMessagesLeaveBattlesAlone()
	{
		ClanData.Event battle = event("b", "live", "t1");
		ClanData.Event bingo = event("b", "live", "t1");
		bingo.setBattleships(false);
		for (ClanData.Event e : List.of(battle, bingo))
		{
			ClanData.Team team = GSON.fromJson("{\"id\":\"t1\",\"name\":\"Us\"}", ClanData.Team.class);
			String board = "{\"tiles\":[{\"id\":\"k1\",\"name\":\"Whip\",\"state\":\"%s\",\"complete\":%s}]}";
			ClanView before = new ClanView(List.of(new ClanView.EventView(e, team, List.of(team),
				GSON.fromJson(String.format(board, "open", false), ClanData.Board.class))), List.of(), NOW, null);
			ClanView after = new ClanView(List.of(new ClanView.EventView(e, team, List.of(team),
				GSON.fromJson(String.format(board, "completed", true), ClanData.Board.class))), List.of(), NOW, null);
			assertEquals(e == battle, after.tileChanges(before).isEmpty());
			assertEquals(e == battle, after.completedTiles(before, "Clo").isEmpty());
		}
	}
}
