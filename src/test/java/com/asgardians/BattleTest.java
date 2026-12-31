package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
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
		BattleOverlay overlay = new BattleOverlay(null, () -> true, () -> Color.BLACK, clock::get);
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
	public void popupsWaitingWhenHiddenAreNeverReplayed()
	{
		AtomicBoolean shown = new AtomicBoolean(false);
		BattleOverlay overlay = new BattleOverlay(null, shown::get, () -> Color.BLACK, () -> 0);
		overlay.add(BattleMessages.popup(shot(1, 1, true, false, null), 1, "Clo", 3));
		assertNull(overlay.render(null));
		shown.set(true);
		assertNull("leaving the raid doesn't play what was fired inside", overlay.playing());
	}

	@Test
	public void raidsTheInfernoAndTheColosseumAreRiskyButTheirLobbiesArent()
	{
		for (int inside : new int[]{13136, 12613, 14164, 15184, 9043, 7216})
		{
			assertTrue("" + inside, RiskyAreas.contains(inside));
		}
		// Mount Quidamortem, Ver Sinhaza, the Tombs lobby, Mor Ul Rek, the Colosseum lobby and the Grand Exchange.
		for (int outside : new int[]{4919, 14642, 13454, 9808, 7316, 12598, -1})
		{
			assertFalse("" + outside, RiskyAreas.contains(outside));
		}
	}

	@Test
	public void everyPopupDrawsAtEveryMoment()
	{
		Graphics2D g = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB).createGraphics();
		Color solid = BattleOverlay.background(new Color(70, 61, 50, 156), 0);
		Color clear = BattleOverlay.background(new Color(70, 61, 50, 156), 100);
		assertEquals(new Color(70, 61, 50), solid);
		assertEquals(0, clear.getAlpha());
		for (boolean mine : new boolean[]{true, false})
		{
			for (BattleData.FeedShot s : List.of(shot(1, mine ? 1 : 2, false, false, null), shot(1, mine ? 1 : 2, true, false, null),
				shot(1, mine ? 1 : 2, true, true, "Skiff")))
			{
				BattleMessages.Popup popup = BattleMessages.popup(s, 1, "Clo", 3);
				Dimension size = BattleOverlay.paint(g, popup, 0, solid);
				assertTrue("about collection log size: " + size, size.width <= 240 && size.height <= 80);
				for (long t = 0; t <= BattleOverlay.duration(popup.getKind()); t += 50)
				{
					assertEquals("it never changes size while playing", size, BattleOverlay.paint(g, popup, t, t % 100 == 0 ? solid : clear));
				}
			}
		}
		for (String kind : new String[]{"fog", "barrel", "blocked", "held", "kit", "repair", "glass", "spy"})
		{
			BattleMessages.Popup popup = BattleMessages.popup(extra(kind, 1, BLOCKS), 1);
			for (long t = 0; t <= BattleOverlay.duration(popup.getKind()); t += 100)
			{
				Dimension size = BattleOverlay.paint(g, popup, t, solid);
				assertTrue(kind + size, size.width <= 240 && size.height <= 80);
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

		@Override
		public void use(ClanData.Event event, String what, BattleData.Cell square)
		{
			done.add(what + " " + square.square());
		}
	}

	// ---- the extras ----

	private static final String SEA = "\"rules\":{\"kit\":true,\"glass\":true,\"glassMax\":3,\"blockedDrop\":\"again\"},"
		+ "\"fog\":{\"cells\":[{\"row\":3,\"col\":0},{\"row\":3,\"col\":1}],\"movesAt\":\"2026-12-30T00:30:00Z\"},"
		+ "\"me\":{\"teamId\":1,\"rsn\":\"Clo\",\"waiting\":[{\"id\":9,\"item\":\"Dragon claws\",\"canAim\":true}],\"spyglasses\":1,\"spyglassesEarned\":2,\"canSpy\":true,\"repairKits\":1,\"canRepair\":true}";

	private static BattleData.View sea()
	{
		BattleData.View view = view("live", SEA);
		BattleData.Board enemy = view.board(2);
		enemy.setBlocked(List.of(GSON.fromJson("{\"row\":1,\"col\":0,\"until\":\"2026-12-30T08:00:00Z\"}", BattleData.Blocked.class)));
		enemy.setChecked(List.of(GSON.fromJson("{\"row\":1,\"col\":1,\"ship\":true}", BattleData.Checked.class)));
		BattleData.Shot drifted = enemy.getShots().get(2);
		drifted.setAim(new BattleData.Cell(2, 2));
		drifted.setStillOpen(true);
		drifted.setRsn("Freya");
		view.board(1).setHidden(List.of(GSON.fromJson("{\"kind\":\"kit\",\"row\":0,\"col\":3}", BattleData.Hidden.class)));
		return view;
	}

	private static BattleData.Extra extra(String kind, int team, String more)
	{
		return GSON.fromJson("{\"id\":1,\"kind\":\"" + kind + "\",\"teamId\":" + team + ",\"square\":\"C3\",\"at\":\"2026-12-29T20:00:00Z\",\"title\":\"Title.\",\"text\":\"Text.\""
			+ (more != null ? "," + more : "") + "}", BattleData.Extra.class);
	}

	private static final String BLOCKS = "\"shotId\":7,\"until\":\"2026-12-30T08:00:00Z\",\"cells\":[{\"row\":5,\"col\":6},{\"row\":6,\"col\":7}]";

	@Test
	public void aDriftedShotSaysWhatIsDoneAndWhatIsStillOpen()
	{
		BattleData.FeedShot s = shot(1, 1, true, false, null);
		s.setTile("Bandos chestplate");
		s.setAimSquare("F7");
		s.setLandedTile("Bandos godsword");
		s.setStillOpen(true);
		assertEquals("Battleships: HIT! Freya's Elder maul hit a ship at C4. It was for F7, but drifted in the fog. Bandos godsword is done. "
			+ "Bandos chestplate is still open.", line(s, 2));
		BattleMessages.Popup popup = BattleMessages.popup(s, 1, "Clo", 2);
		assertEquals("Drifted: HIT!", popup.getTitle());
		assertEquals(List.of("Bandos godsword is done. Bandos chestplate is still open"), popup.getLines());
		assertFalse("the enemy isn't told what we still need", BattleMessages.line(s, 2, "Loki", 2).contains("open"));
		assertEquals("We've been hit!", BattleMessages.popup(s, 2, "Loki", 2).getTitle());
	}

	@Test
	public void whatTheExtrasDoIsToldFromTheMembersOwnSide()
	{
		assertEquals(List.of("G6 and H7 are blocked for 12 hours"), BattleMessages.popup(extra("barrel", 1, BLOCKS), 1).getLines());
		assertEquals("They hit our barrel!", BattleMessages.popup(extra("barrel", 2, BLOCKS), 1).getTitle());
		assertEquals(List.of("They can't fire at G6 and H7 for 12 hours"), BattleMessages.popup(extra("barrel", 2, BLOCKS), 1).getLines());
		assertEquals(List.of("Your captain can repair one hit square"), BattleMessages.popup(extra("kit", 1, null), 1).getLines());
		assertEquals(List.of("Do Dragon claws again to hit C3"), BattleMessages.popup(extra("repair", 2, "\"tile\":\"Dragon claws\""), 1).getLines());
		assertEquals(List.of("Dragon boots was buried treasure"), BattleMessages.popup(extra("glass", 1, "\"tile\":\"Dragon boots\""), 1).getLines());
		assertEquals(List.of("Clo got a pet"), BattleMessages.popup(extra("glass", 1, "\"rsn\":\"Clo\""), 1).getLines());
		assertEquals(List.of("Dragon pickaxe will hit it"), BattleMessages.popup(extra("spy", 1, "\"tile\":\"Dragon pickaxe\",\"found\":true"), 1).getLines());
		assertEquals(List.of("C3 is closed. Do Dragon boots again once it opens"), BattleMessages.popup(extra("blocked", 1, "\"tile\":\"Dragon boots\""), 1).getLines());
		assertEquals(List.of("The shot fires when C3 opens"), BattleMessages.popup(extra("held", 1, null), 1).getLines());
		assertEquals(List.of("They checked C3"), BattleMessages.popup(extra("spy", 2, null), 1).getLines());
		assertEquals(List.of("2 squares around G6, for up to 12 hours"), BattleMessages.popup(extra("fog", 0, BLOCKS), 1).getLines());
	}

	@Test
	public void aShotThatFindsABarrelIsToldOnceAndTheFogOnlyPopsUp()
	{
		BattleData.View view = sea();
		BattleData.FeedShot miss = shot(7, 1, false, false, null);
		miss.setAt("2026-12-29T20:00:00Z");
		BattleData.FeedShot plain = shot(8, 1, false, false, null);
		plain.setAt("2026-12-29T20:00:05Z");
		List<BattleData.Extra> extras = List.of(extra("barrel", 1, BLOCKS), extra("fog", 0, "\"cells\":[]"));
		List<BattleMessages.News> all = BattleMessages.news(view, List.of(miss, plain), extras, true);
		assertEquals(3, all.size());
		assertEquals("Battleships: Title. Text.", all.get(0).getLine());
		assertEquals(miss, all.get(0).getShot());
		assertNull("the fog isn't worth a chat message", all.get(1).getLine());
		assertEquals("in the order it happened", plain, all.get(2).getShot());
		assertEquals("with misses off a barrel still counts as news", 2, BattleMessages.news(view, List.of(miss, plain), extras, false).size());
		assertEquals("a find whose shot came in an earlier batch", 2, BattleMessages.news(view, List.of(), extras, true).size());
	}

	@Test
	public void thePanelShowsTheSeaAndWhatTheTeamHas()
	{
		BattleData.View view = sea();
		Picked picked = new Picked();
		String top = text(draw(view, null, null, null, picked));
		for (String s : new String[]{"Fog moves in", "1 (2 of 3 earned)", "Repair kits | 1", "Blocked squares | A2", "or to use a Spyglass"})
		{
			assertTrue(s + " in " + top, top.contains(s));
		}
		assertTrue(text(draw(view, null, new BattleData.Cell(1, 0), null, picked)).contains("Blocked for 12h | A drop now doesn't count"));
		assertTrue(text(draw(view, null, new BattleData.Cell(3, 0), null, picked)).contains("In the fog"));
		assertTrue(text(draw(view, null, new BattleData.Cell(2, 2), null, picked)).contains("Still open. Freya got this, but the shot drifted to D4"));
		assertTrue(text(draw(view, null, new BattleData.Cell(3, 3), null, picked)).contains("Aimed at C3, it drifted"));
		assertTrue(text(draw(view, BattleTabs.OURS, new BattleData.Cell(0, 3), null, picked)).contains("We hid a repair kit here"));
		assertTrue(text(draw(view("live", String.format(ME, "")), null, null, null, picked)).contains("Click a square to see its tile."));
		assertFalse("nothing of this on an event without extras", text(draw(view("live", String.format(ME, "")), null, null, null, picked)).contains("Spyglass"));
	}

	@Test
	public void captainsUseASpyglassOrRepairKitOnASquare()
	{
		BattleData.View view = sea();
		Picked picked = new Picked();
		button(draw(view, null, new BattleData.Cell(2, 2), null, picked), "Use a Spyglass on C3").doClick();
		button(draw(view, BattleTabs.OURS, new BattleData.Cell(1, 1), null, picked), "Repair B2").doClick();
		assertEquals(List.of("spyglass C3", "repair B2"), picked.done);
		assertNull("already checked", button(draw(view, null, new BattleData.Cell(1, 1), null, picked), "Use a Spyglass on B2"));
		assertNull("already hit", button(draw(view, null, new BattleData.Cell(0, 0), null, picked), "Use a Spyglass on A1"));
		assertNull("that square isn't hit", button(draw(view, BattleTabs.OURS, new BattleData.Cell(1, 2), null, picked), "Repair C2"));
		assertNull("a blocked square can't be aimed at", button(draw(view, null, new BattleData.Cell(1, 0), 9L, picked), "Fire at A2"));
		view.getMe().setCanSpy(false);
		view.getMe().setCanRepair(false);
		assertNull(button(draw(view, null, new BattleData.Cell(2, 2), null, picked), "Use a Spyglass on C3"));
		assertNull(button(draw(view, BattleTabs.OURS, new BattleData.Cell(1, 1), null, picked), "Repair B2"));
	}

	@Test
	public void theLogTellsAFindOnceAndDrawsEverySize()
	{
		BattleData.View view = sea();
		view.board(2).getShots().get(2).setFound("barrel");
		BattleData.Extra barrel = extra("barrel", 1, BLOCKS);
		barrel.setShotId(3L);
		view.setExtras(List.of(barrel, extra("fog", 0, null)));
		String log = text(draw(view, BattleTabs.LOG, null, null, new Picked()));
		assertTrue(log, log.contains("Title.") && !log.contains("Missed"));
		for (int width : new int[]{210, 420, 900})
		{
			for (int team : new int[]{1, 2})
			{
				BattleTabs.BoardView board = new BattleTabs.BoardView(view, view.board(team), view.team(team), null, false, c -> { });
				board.setSize(width, BattleTabs.BoardView.heightFor(view, width));
				board.printAll(new BufferedImage(width, width + 20, BufferedImage.TYPE_INT_RGB).createGraphics());
			}
		}
	}

	@Test
	public void timeLeftIsShortEnoughForASquare()
	{
		BattleData.Blocked b = GSON.fromJson("{\"until\":\"2026-12-30T08:00:00Z\"}", BattleData.Blocked.class);
		assertEquals("12h", b.left(NOW));
		assertEquals("12h", b.left(NOW.plusSeconds(1800)));
		assertEquals("45m", b.left(Instant.parse("2026-12-30T07:15:00Z")));
		assertEquals("1m", b.left(Instant.parse("2026-12-30T09:00:00Z")));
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

	private static JPanel window(BattleData.View view, Integer team, BattleData.Cell square, Long aiming, BattleData.Cell aimedAt, Picked actions)
	{
		JPanel page = BoardWindow.battle(new BattleTabs.Input(event("b", "live", "t1"), view, null, NOW, "https://asgardiansclan.com", null),
			new BattleTabs.Ui(null, aimedAt, aiming), team, square, actions, (t, c) -> actions.done.add("look " + t + " " + c.square()), new JLabel("controls"));
		page.setSize(1100, 560);
		layout(page);
		return page;
	}

	private static void layout(Container c)
	{
		c.doLayout();
		for (Component child : c.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}

	private static List<Component> boards(Container c)
	{
		return all(c).stream().filter(x -> x instanceof BattleTabs.BoardView).collect(Collectors.toList());
	}

	/** Presses the board at a 4 by 4 square. */
	private static void press(Component board, int row, int col)
	{
		int cell = (board.getWidth() - 13) / 4;
		board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_PRESSED, 0, 0, 12 + col * cell + cell / 2, 12 + row * cell + cell / 2, 1, false));
	}

	@Test
	public void theWindowShowsBothBoardsLargeWithTheEnemysFirst()
	{
		Picked actions = new Picked();
		JPanel page = window(view("live", String.format(ME, "")), 1, new BattleData.Cell(1, 2), null, null, actions);
		String shown = text(page);
		assertTrue(shown, shown.indexOf("Team Bifrost's waters") < shown.indexOf("Team Yggdrasil's waters"));
		assertTrue(shown, shown.contains("Skiff is here"));
		List<Component> boards = boards(page);
		assertEquals(2, boards.size());
		assertTrue("" + boards.get(0).getSize(), boards.get(0).getWidth() > 380 && boards.get(0).getHeight() <= 560);
		press(boards.get(0), 2, 3);
		press(boards.get(1), 0, 0);
		assertEquals(List.of("look 2 D3", "look 1 A1"), actions.done);
		// Squares this big carry the tile's name.
		page.printAll(new BufferedImage(1100, 560, BufferedImage.TYPE_INT_RGB).createGraphics());
	}

	@Test
	public void aimingInTheWindowPicksOnlyEnemySquares()
	{
		Picked actions = new Picked();
		JPanel page = window(view("live", String.format(ME, WAITING)), 1, new BattleData.Cell(1, 2), 9L, new BattleData.Cell(2, 2), actions);
		press(boards(page).get(1), 0, 0);
		press(boards(page).get(0), 2, 3);
		button(page, "Fire at C3").doClick();
		assertEquals(List.of("square D3", "fire 9 C3"), actions.done);
	}

	@Test
	public void theWindowKeepsTheSecretsThePanelDoes()
	{
		String placing = text(window(view("placing", null), null, null, null, null, new Picked()));
		assertFalse(placing, placing.contains("Click a square"));
		assertTrue(text(window(null, null, null, null, null, new Picked())).contains("Loading the battle"));
	}

	@Test
	public void aSavedWindowPlaceIsReadBackOrIgnored()
	{
		assertEquals(new java.awt.Rectangle(-1200, 40, 900, 600), BoardWindow.bounds("-1200,40,900,600"));
		assertNull(BoardWindow.bounds(null));
		assertNull(BoardWindow.bounds("1,2,3"));
		assertNull(BoardWindow.bounds("a,b,c,d"));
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

	@Test
	public void boardWindowStaysOnTopOnlyOnceTurnedOn()
	{
		org.junit.Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		java.util.Map<String, String> saved = new java.util.HashMap<>();
		AsgardiansPanel.Settings settings = new AsgardiansPanel.Settings()
		{
			@Override
			public String get(String key)
			{
				return saved.get(key);
			}

			@Override
			public void set(String key, String value)
			{
				saved.put(key, value);
			}
		};
		BoardWindow window = new BoardWindow(settings, () -> { });
		assertFalse(window.isOnTop());
		window.toggleOnTop();
		assertTrue(window.isOnTop());
		window.close();

		// The choice is remembered the next time it opens, and can be turned off again.
		window = new BoardWindow(settings, () -> { });
		assertTrue(window.isOnTop());
		window.toggleOnTop();
		assertFalse(window.isOnTop());

		// Changed in the plugin's settings instead, while the window is there.
		saved.put(BoardWindow.ON_TOP_KEY, "true");
		window.applyOnTop();
		assertTrue(window.isOnTop());
		window.close();

		// Off by default in the settings too.
		assertFalse(new AsgardiansConfig()
		{
		}.boardWindowOnTop());
	}
}
