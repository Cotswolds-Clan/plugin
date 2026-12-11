package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.detect.CombatAchievementDetector.Tier;
import java.util.EnumMap;
import java.util.Map;

/** The client's combat achievement points at the boundary: none unless the test sets them. */
final class FakeCombatTaskPoints implements CombatTaskPoints
{
	int total;
	private final Map<Tier, Integer> unlockAt = new EnumMap<>(Tier.class);

	void unlockAt(Tier tier, int points)
	{
		unlockAt.put(tier, points);
	}

	@Override
	public int total()
	{
		return total;
	}

	@Override
	public int unlockAt(Tier tier)
	{
		return unlockAt.getOrDefault(tier, 0);
	}
}
