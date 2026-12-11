package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;

/** The local player's varbits, as set by the test. Any other varbit is 0. */
final class FakeVars implements PlayerVars
{
	private final Map<Integer, Integer> varbits = new HashMap<>();

	void set(int varbitId, int value)
	{
		varbits.put(varbitId, value);
	}

	@Override
	public int varbit(int varbitId)
	{
		return varbits.getOrDefault(varbitId, 0);
	}
}
