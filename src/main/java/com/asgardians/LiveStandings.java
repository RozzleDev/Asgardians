package com.asgardians;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Standings for a running Boss or Skill of the Week, and the member's own kills or XP that Wise Old Man hasn't counted
 * yet. Nothing here is sent anywhere.
 *
 * What's waiting is always the member's total now minus the total Wise Old Man last recorded for them. Both are whole
 * totals (never "kills since…"), so when Wise Old Man catches up the difference is simply 0: nothing is counted twice.
 */
final class LiveStandings
{
	/** How many places the Events page shows under an event; its details page shows everything sent. */
	static final int TOP = 5;

	/** Names the game (or RuneLite) uses that Wise Old Man spells differently, after {@link #key}. */
	private static final Map<String, String> SAME = Map.of(
		"barrows_chest", "barrows_chests",
		"lunar_chest", "lunar_chests",
		"tombs_of_amascut_expert_mode", "tombs_of_amascut_expert",
		"runecraft", "runecrafting");

	private LiveStandings()
	{
	}

	/** One spelling for a boss or skill: "Kree'arra" and "kreearra", "The Leviathan" and "the_leviathan" come out the same. */
	static String key(String name)
	{
		if (name == null)
		{
			return "";
		}
		String key = name.toLowerCase(Locale.UK).replaceAll("['’`]", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "")
			.replaceFirst("^the_", "");
		return SAME.getOrDefault(key, key);
	}

	static boolean isCompetition(ClanData.Event event)
	{
		return "botw".equals(ClanView.group(event)) || "sotw".equals(ClanView.group(event));
	}

	/**
	 * An event's standings: its own when the website sends them, else the weekly leaderboard for the running competition
	 * when it's this one (same kind, same end). The member's row is {@code me}. Null when there are none.
	 */
	static ClanData.Leaderboard of(ClanData.Event event, Map<String, List<ClanData.Leaderboard>> boards, String rsn)
	{
		if (!ClanView.orEmpty(event.getStandings()).isEmpty())
		{
			ClanData.Leaderboard own = new ClanData.Leaderboard();
			own.setRows(event.getStandings());
			if (event.getMyRank() != null)
			{
				ClanData.LeaderboardRow me = new ClanData.LeaderboardRow();
				me.setRank(event.getMyRank());
				me.setRsn(rsn);
				me.setValue(event.getMyProgress());
				own.setMe(me);
			}
			return own;
		}
		if (!isCompetition(event) || event.end() == null || boards == null)
		{
			return null;
		}
		String title = "botw".equals(ClanView.group(event)) ? "boss of the week" : "skill of the week";
		for (ClanData.Leaderboard board : ClanView.orEmpty(boards.get(ClanTabs.WEEK)))
		{
			if (board != null && board.getTitle() != null && board.getTitle().toLowerCase(Locale.UK).startsWith(title)
				&& board.ends() != null && Duration.between(board.ends(), event.end()).abs().toMinutes() < 1
				&& !ClanView.orEmpty(board.getRows()).isEmpty())
			{
				return board;
			}
		}
		return null;
	}

	/** Whether a row is the member's: by name, or by place when the name isn't known. */
	static boolean mine(ClanData.LeaderboardRow row, ClanData.LeaderboardRow me)
	{
		if (me == null)
		{
			return false;
		}
		return me.getRsn() != null ? DropRecorder.sameRsn(row.getRsn(), me.getRsn()) : row.getRank() != null && row.getRank().equals(me.getRank());
	}

	/**
	 * The member's kills or XP since Wise Old Man last checked them, or 0. Only once it has checked them during the event:
	 * its first check after the start is where it counts from, so anything before that never counts.
	 */
	static long waiting(ClanData.Event event, Long myTotalNow, Instant now)
	{
		Instant checked = ClanData.parse(event.getMyUpdatedAt());
		Instant start = event.start();
		if (!event.isLive() || !isCompetition(event) || myTotalNow == null || event.getMyTotal() == null || event.getMyTotal() < 0
			|| event.getMyProgress() == null || checked == null || start == null || checked.isBefore(start)
			|| (event.end() != null && !now.isBefore(event.end())))
		{
			return 0;
		}
		return Math.max(0, myTotalNow - event.getMyTotal());
	}

	/** Every running competition with something waiting: event ID to amount. The totals are looked up by {@link #key}. */
	static Map<String, Long> waiting(ClanView view, Function<String, Long> kills, Function<String, Long> xp, Instant now)
	{
		Map<String, Long> out = new HashMap<>();
		for (ClanView.EventView live : view.live())
		{
			ClanData.Event event = live.getEvent();
			if (event.getMetric() == null || event.getId() == null)
			{
				continue;
			}
			long amount = waiting(event, ("sotw".equals(ClanView.group(event)) ? xp : kills).apply(key(event.getMetric())), now);
			if (amount > 0)
			{
				out.put(event.getId(), amount);
			}
		}
		return out;
	}

	/** "+2 waiting for Wise Old Man" or "+12,431 XP waiting for Wise Old Man"; null when nothing is. */
	static String waitingText(ClanData.Event event, Long amount)
	{
		return amount == null || amount <= 0 ? null
			: String.format(Locale.UK, "+%,d%s waiting for Wise Old Man", amount, "sotw".equals(ClanView.group(event)) ? " XP" : "");
	}

	/** The rows the Events page shows: the top few, then the member's own when it's further down. */
	static List<ClanData.LeaderboardRow> top(ClanData.Leaderboard board, int count)
	{
		List<ClanData.LeaderboardRow> out = new ArrayList<>();
		boolean found = false;
		for (ClanData.LeaderboardRow row : ClanView.orEmpty(board.getRows()))
		{
			if (row == null)
			{
				continue;
			}
			if (out.size() < count)
			{
				out.add(row);
				found |= mine(row, board.getMe());
			}
			else if (!found && mine(row, board.getMe()))
			{
				out.add(row);
				found = true;
			}
		}
		if (!found && board.getMe() != null)
		{
			out.add(board.getMe());
		}
		return out;
	}
}
