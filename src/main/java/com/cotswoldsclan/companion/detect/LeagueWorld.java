/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/LeaguesNotifier.java at 9157d6d.
 * Only the detection is ported: Dink's settings, messages, webhooks and screenshots are not.
 *
 * Copyright (c) 2022, Jake Barter
 * Copyright (c) 2022, pajlads
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.cotswoldsclan.companion.detect;

import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.StructComposition;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/** What {@link LeaguesDetector} reads from the client. Read on the client thread. */
public interface LeagueWorld
{
	/** Whether the local player is on a Leagues world. */
	boolean isLeague();

	/** The local player's League points. */
	int points();

	/** The tier, from 1, of a relic of the running league, or null if the game's cache doesn't say. */
	@Nullable
	Integer relicTier(String relic);

	static LeagueWorld of(Client client)
	{
		return new LeagueWorld()
		{
			/** Cache ids Dink reads the relics from; there are no gameval constants for them. */
			private static final int LEAGUES_ENUM = 2670;
			private static final int PARAM_RELIC_TIERS = 870;
			private static final int PARAM_TIER_RELICS = 878;
			private static final int PARAM_RELIC_NAME = 879;

			@Override
			public boolean isLeague()
			{
				return client.getWorldType().contains(WorldType.SEASONAL);
			}

			@Override
			public int points()
			{
				return client.getVarpValue(VarPlayerID.LEAGUE_POINTS_COMPLETED);
			}

			@Nullable
			@Override
			public Integer relicTier(String relic)
			{
				// Dink reads the league at a fixed index; the running league's own index needs no update each league.
				int league = client.getVarbitValue(VarbitID.LEAGUE_TYPE);
				int[] leagues = client.getEnum(LEAGUES_ENUM).getIntVals();
				if (league < 1 || league > leagues.length)
				{
					return null;
				}
				StructComposition leagueStruct = client.getStructComposition(leagues[league - 1]);
				int[] tiers = client.getEnum(leagueStruct.getIntValue(PARAM_RELIC_TIERS)).getIntVals();
				for (int tier = 1; tier <= tiers.length; tier++)
				{
					StructComposition tierStruct = client.getStructComposition(tiers[tier - 1]);
					EnumComposition relics = client.getEnum(tierStruct.getIntValue(PARAM_TIER_RELICS));
					for (int relicStruct : relics.getIntVals())
					{
						if (relic.equals(client.getStructComposition(relicStruct).getStringValue(PARAM_RELIC_NAME)))
						{
							return tier;
						}
					}
				}
				return null;
			}
		};
	}
}
