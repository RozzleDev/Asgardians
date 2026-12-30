package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.Test;

public class LiveStandingsTest
{
	private static final Gson GSON = new Gson();
	private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

	/** A live BOTW as the website would send it: 14 kills gained, 512 in all when Wise Old Man last looked. */
	private static ClanData.Event botw()
	{
		return GSON.fromJson("{\"id\":\"wom-1\",\"name\":\"BOTW: Vorkath\",\"type\":\"botw\",\"kind\":\"wom\",\"status\":\"live\","
			+ "\"startsAt\":\"2026-12-26T12:00:00Z\",\"endsAt\":\"2027-01-02T12:00:00Z\",\"metric\":\"vorkath\",\"myTotal\":512,"
			+ "\"myUpdatedAt\":\"2026-12-29T10:00:00Z\",\"standingsAt\":\"2026-12-29T11:48:00Z\",\"myProgress\":\"14 kills\",\"myRank\":7,"
			+ "\"standings\":[{\"rank\":1,\"rsn\":\"A\",\"value\":\"31\"},{\"rank\":2,\"rsn\":\"B\",\"value\":\"30\"},{\"rank\":3,\"rsn\":\"C\",\"value\":\"29\"},"
			+ "{\"rank\":4,\"rsn\":\"D\",\"value\":\"28\"},{\"rank\":5,\"rsn\":\"E\",\"value\":\"27\"},{\"rank\":6,\"rsn\":\"F\",\"value\":\"26\"}]}", ClanData.Event.class);
	}

	private static ClanView view(ClanData.Event... events)
	{
		List<ClanView.EventView> views = new ArrayList<>();
		for (ClanData.Event e : events)
		{
			views.add(new ClanView.EventView(e, null, List.of(), null));
		}
		return new ClanView(views, List.of(), NOW, null);
	}

	private static Map<String, List<ClanData.Leaderboard>> week(String title, String endsAt)
	{
		ClanData.Leaderboard board = GSON.fromJson("{\"title\":\"" + title + "\",\"endsAt\":\"" + endsAt + "\","
			+ "\"rows\":[{\"rank\":1,\"rsn\":\"Clo\",\"value\":\"31 kc\"}],\"me\":{\"rank\":12,\"rsn\":\"Rozzle\",\"value\":\"3 kc\"}}", ClanData.Leaderboard.class);
		return Map.of(ClanTabs.WEEK, List.of(board));
	}

	@Test
	public void the_games_names_match_wise_old_mans()
	{
		String[][] pairs = {{"Vorkath", "vorkath"}, {"Kree'arra", "kreearra"}, {"K'ril Tsutsaroth", "kril_tsutsaroth"}, {"TzTok-Jad", "tztok_jad"},
			{"The Leviathan", "the_leviathan"}, {"Leviathan", "the_leviathan"}, {"Corrupted Gauntlet", "the_corrupted_gauntlet"},
			{"Barrows chest", "barrows_chests"}, {"Lunar Chest", "lunar_chests"}, {"Phosani's Nightmare", "phosanis_nightmare"},
			{"Theatre of Blood: Hard Mode", "theatre_of_blood_hard_mode"}, {"theatre of blood hard mode", "theatre_of_blood_hard_mode"},
			{"Chambers of Xeric Challenge Mode", "chambers_of_xeric_challenge_mode"}, {"Tombs of Amascut: Expert Mode", "tombs_of_amascut_expert"},
			{"Runecraft", "runecrafting"}, {"Slayer", "slayer"}};
		for (String[] pair : pairs)
		{
			assertEquals(pair[0], LiveStandings.key(pair[1]), LiveStandings.key(pair[0]));
		}
		// Modes count separately on the hiscores, so they must never be mixed up.
		assertFalse(LiveStandings.key("Theatre of Blood: Entry Mode").equals(LiveStandings.key("theatre_of_blood")));
		assertFalse(LiveStandings.key("Gauntlet").equals(LiveStandings.key("the_corrupted_gauntlet")));
	}

	@Test
	public void kills_wait_until_wise_old_man_has_them_and_never_count_twice()
	{
		ClanData.Event event = botw();
		assertEquals(0, LiveStandings.waiting(event, 512L, NOW));
		assertEquals(2, LiveStandings.waiting(event, 514L, NOW));
		// Wise Old Man takes one of the two, then both: the rest shrinks to match.
		event.setMyTotal(513L);
		assertEquals(1, LiveStandings.waiting(event, 514L, NOW));
		event.setMyTotal(514L);
		assertEquals(0, LiveStandings.waiting(event, 514L, NOW));
		// Kills done on another computer: Wise Old Man is ahead of this one.
		event.setMyTotal(520L);
		assertEquals(0, LiveStandings.waiting(event, 514L, NOW));
	}

	@Test
	public void nothing_waits_when_it_might_not_count()
	{
		// Wise Old Man hasn't checked the member since the start, so earlier kills could still be in the difference.
		ClanData.Event before = botw();
		before.setMyUpdatedAt("2026-12-25T10:00:00Z");
		assertEquals(0, LiveStandings.waiting(before, 600L, NOW));
		ClanData.Event unknown = botw();
		unknown.setMyUpdatedAt(null);
		assertEquals(0, LiveStandings.waiting(unknown, 600L, NOW));
		// Not on the hiscores yet (-1), or a website that doesn't send the total.
		ClanData.Event unranked = botw();
		unranked.setMyTotal(-1L);
		assertEquals(0, LiveStandings.waiting(unranked, 600L, NOW));
		unranked.setMyTotal(null);
		assertEquals(0, LiveStandings.waiting(unranked, 600L, NOW));
		// Past the end, and with no count of the member's own.
		assertEquals(0, LiveStandings.waiting(botw(), 600L, Instant.parse("2027-01-02T12:00:00Z")));
		assertEquals(0, LiveStandings.waiting(botw(), null, NOW));
	}

	@Test
	public void bosses_use_kills_and_skills_use_xp()
	{
		ClanData.Event sotw = botw();
		sotw.setId("wom-2");
		sotw.setType("sotw");
		sotw.setMetric("runecrafting");
		sotw.setMyTotal(1_000_000L);
		Map<String, Long> waiting = LiveStandings.waiting(view(botw(), sotw), Map.of("vorkath", 514L)::get, Map.of("runecrafting", 1_012_431L)::get, NOW);
		assertEquals(Map.of("wom-1", 2L, "wom-2", 12_431L), waiting);
		assertEquals("+2 waiting for Wise Old Man", LiveStandings.waitingText(botw(), 2L));
		assertEquals("+12,431 XP waiting for Wise Old Man", LiveStandings.waitingText(sotw, 12_431L));
		assertNull(LiveStandings.waitingText(sotw, null));
	}

	@Test
	public void todays_website_gives_standings_through_the_weekly_leaderboard()
	{
		ClanData.Event event = botw();
		event.setStandings(null);
		event.setMyRank(null);
		event.setMyProgress(null);
		ClanData.Leaderboard board = LiveStandings.of(event, week("Boss of the Week: Vorkath", "2027-01-02T12:00:00Z"), "Rozzle");
		assertNotNull(board);
		assertEquals(2, LiveStandings.top(board, LiveStandings.TOP).size());
		// Another competition's board isn't this event's.
		assertNull(LiveStandings.of(event, week("Skill of the Week: Slayer", "2027-01-02T12:00:00Z"), "Rozzle"));
		assertNull(LiveStandings.of(event, week("Boss of the Week: Zulrah", "2026-12-20T12:00:00Z"), "Rozzle"));
		assertNull(LiveStandings.of(event, Map.of(), "Rozzle"));
		// No total from Wise Old Man there, so nothing is shown as waiting.
		assertEquals(Map.of(), LiveStandings.waiting(view(event), Map.of("vorkath", 999L)::get, s -> null, NOW));
	}

	@Test
	public void the_events_page_shows_the_top_five_then_the_member_with_whats_waiting()
	{
		ClanTabs.Input in = new ClanTabs.Input(view(botw()), Map.of(), 0, null, ZoneId.of("UTC"), NOW, "https://asgardiansclan.com",
			Map.of(), Set.of(), Set.of(), Map.of(), "Rozzle", Map.of("wom-1", 2L));
		JPanel column = new JPanel();
		ClanTabs.events(column, in, () -> { }, ClanTabsTest.ACTIONS, new ClanTabs.Ui(null, null, new HashMap<>(), null, new LinkedHashSet<>()),
			ClanTabsTest.UI_ACTIONS);
		String text = String.join("|", texts(column, new ArrayList<>()));
		assertTrue(text, text.contains("27"));
		assertFalse("sixth place isn't shown", text.contains("|26|"));
		assertTrue(text, text.contains("Rozzle  (you)"));
		assertTrue(text, text.contains("+2 waiting for Wise Old Man"));
		assertTrue(text, text.contains("From Wise Old Man, 12m ago"));
	}

	private static List<String> texts(Container c, List<String> out)
	{
		for (Component child : c.getComponents())
		{
			if (child instanceof JLabel && ((JLabel) child).getText() != null)
			{
				out.add(((JLabel) child).getText());
			}
			if (child instanceof Container)
			{
				texts((Container) child, out);
			}
		}
		return out;
	}
}
