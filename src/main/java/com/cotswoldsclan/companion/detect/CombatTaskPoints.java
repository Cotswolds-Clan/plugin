package com.cotswoldsclan.companion.detect;

import com.cotswoldsclan.companion.detect.CombatAchievementDetector.Tier;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;

/** The local player's combat achievement points as the client holds them. Read on the client thread. */
public interface CombatTaskPoints
{
	/** Points from every task completed so far. */
	int total();

	/** The points that unlock a tier's rewards, or 0 while the game hasn't sent them. */
	int unlockAt(Tier tier);

	static CombatTaskPoints of(Client client)
	{
		return new CombatTaskPoints()
		{
			@Override
			public int total()
			{
				return client.getVarbitValue(VarbitID.CA_POINTS);
			}

			@Override
			public int unlockAt(Tier tier)
			{
				return client.getVarbitValue(tier.getUnlockVarbit());
			}
		};
	}
}
