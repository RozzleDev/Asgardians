package com.asgardians;

import java.util.Set;

/** Places where a popup in the way could cost a run: the three raids, the Inferno and the Fortis Colosseum. */
final class RiskyAreas
{
	/** Map regions, the same ones RuneLite's Discord plugin goes by. Lobbies and entrances aren't included. */
	private static final Set<Integer> REGIONS = Set.of(
		// Chambers of Xeric
		12889, 13136, 13137, 13138, 13139, 13140, 13141, 13145, 13393, 13394, 13395, 13396, 13397, 13401,
		// Theatre of Blood
		12611, 12612, 12613, 12867, 12869, 13122, 13123, 13125, 13379,
		// Tombs of Amascut
		14160, 14162, 14164, 14674, 14676, 15184, 15186, 15188, 15696, 15698, 15700,
		// The Inferno
		9043,
		// Fortis Colosseum
		7216);

	private RiskyAreas()
	{
	}

	static boolean contains(int region)
	{
		return REGIONS.contains(region);
	}
}
