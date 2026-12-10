package com.asgardians;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.List;
import org.junit.Test;

public class ScreenshotSettingsTest
{
	@Test
	public void watchListAndValueDecideLootScreenshots()
	{
		ServerSettings.Screenshots shots = new ServerSettings.Screenshots();
		Record cheap = new Record(Record.Type.loot, "2026-11-01T12:00:00Z", 416);
		cheap.setItems(List.of(new Record.Item(22124, "Superior dragon bones", 1, 9_000)));
		cheap.totalValue = 9_000;
		assertFalse(shots.wantsLoot(cheap));

		shots.setWatch(java.util.Set.of(22124));
		assertTrue(shots.wantsLoot(cheap));

		shots.setWatch(null);
		assertFalse("a null list from the server is safe", shots.wantsLoot(cheap));

		cheap.totalValue = 1_000_000;
		assertTrue(shots.wantsLoot(cheap));
	}
}
