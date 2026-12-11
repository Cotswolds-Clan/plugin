package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/** A Leagues world, as set by the test. A relic the test gives no tier has none. */
final class FakeLeague implements LeagueWorld
{
	boolean league = true;
	int points;
	final Map<String, Integer> relicTiers = new HashMap<>();

	@Override
	public boolean isLeague()
	{
		return league;
	}

	@Override
	public int points()
	{
		return points;
	}

	@Nullable
	@Override
	public Integer relicTier(String relic)
	{
		return relicTiers.get(relic);
	}
}
