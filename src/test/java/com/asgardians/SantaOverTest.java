package com.asgardians;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.time.Instant;
import java.util.HashMap;
import org.junit.Test;

/** What happens to Santa Claws once the event is over. */
public class SantaOverTest
{
	private static SantaData.Page page(String status, String now, String endsAt)
	{
		return new Gson().fromJson("{\"board\":{\"now\":\"" + now + "\",\"activeIndex\":5,\"complete\":" + "complete".equals(status)
			+ ",\"event\":{\"name\":\"Santa Claws\",\"status\":\"" + status + "\",\"startsAt\":\"2026-12-11T18:00:00Z\""
			+ (endsAt != null ? ",\"endsAt\":\"" + endsAt + "\"" : "") + "}}}", SantaData.Page.class);
	}

	private static final String END = "2026-12-20T18:00:00Z";

	@Test
	public void over_once_time_runs_out()
	{
		// Exactly what the website was sending on 29 December.
		assertTrue(page("ended", "2026-12-29T18:31:00Z", END).getBoard().isOver());
		assertTrue(page("live", END, END).getBoard().isOver());
		assertTrue(page("ended", "2026-12-29T18:31:00Z", null).getBoard().isOver());
		assertFalse(page("live", "2026-12-20T17:59:59Z", END).getBoard().isOver());
		assertFalse(page("upcoming", "2026-12-10T12:00:00Z", END).getBoard().isOver());
		assertFalse("staff previews still work", page("inactive", "2026-12-10T12:00:00Z", END).getBoard().isOver());
	}

	@Test
	public void beating_every_boss_early_keeps_the_victory_page_until_the_end()
	{
		assertFalse(page("complete", "2026-12-18T12:00:00Z", END).getBoard().isOver());
		assertTrue(page("complete", "2026-12-21T12:00:00Z", END).getBoard().isOver());
		assertTrue(page("complete", "2026-12-21T12:00:00Z", null).getBoard().isOver());
	}

	@Test
	public void time_left_goes_by_the_websites_clock()
	{
		assertEquals(Long.valueOf(60_000), page("live", "2026-12-20T17:59:00Z", END).getBoard().millisLeft());
	}

	@Test
	public void the_home_tile_goes_when_the_event_is_over()
	{
		AsgardiansPanel panel = new AsgardiansPanel(new AsgardiansPanel.Settings()
		{
			private final HashMap<String, String> saved = new HashMap<>();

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
		}, () -> { }, () -> { }, () -> { }, ClanTabsTest.ACTIONS, GroupsTest.actions(), StatsTabsTest.ACTIONS);
		Instant now = Instant.parse("2026-12-20T17:00:00Z");
		panel.updateSanta(page("live", "2026-12-20T17:00:00Z", END), null, null, now);
		assertTrue(panel.santaTileShown());
		// The end comes while the website can't be reached.
		panel.endSanta();
		assertFalse(panel.santaTileShown());
		panel.updateSanta(page("live", "2026-12-20T17:00:00Z", END), null, null, now);
		panel.updateSanta(page("ended", "2026-12-29T18:31:00Z", END), null, null, now);
		assertFalse(panel.santaTileShown());
		// A failed reload keeps the last page, which is still over.
		panel.updateSanta(null, null, "Can't reach the clan website.", now);
		assertFalse(panel.santaTileShown());
	}
}
