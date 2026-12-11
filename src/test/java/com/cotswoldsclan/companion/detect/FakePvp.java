package com.cotswoldsclan.companion.detect;

import net.runelite.api.Actor;

/** The local player and where they are, as set by the test. */
final class FakePvp implements PvpWorld
{
	Actor localPlayer;
	boolean safe;

	@Override
	public boolean isLocalPlayer(Actor actor)
	{
		return actor == localPlayer;
	}

	@Override
	public boolean isSafe()
	{
		return safe;
	}
}
