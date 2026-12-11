package com.cotswoldsclan.companion.detect;

import net.runelite.api.Client;

/** The local player's varbits as the client holds them. Read on the client thread. */
public interface PlayerVars
{
	/** A varbit's value, by its {@link net.runelite.api.gameval.VarbitID}. */
	int varbit(int varbitId);

	static PlayerVars of(Client client)
	{
		return client::getVarbitValue;
	}
}
