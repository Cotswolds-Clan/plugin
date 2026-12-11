/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/util/WorldUtils.java and
 * src/main/java/dinkplugin/notifiers/PlayerKillNotifier.java at 9157d6d.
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

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

/** What {@link PlayerKillDetector} reads from the client. Read on the client thread. */
public interface PvpWorld
{
	boolean isLocalPlayer(Actor actor);

	/**
	 * Whether a kill here is not a real one: on a world where nothing is kept, such as a beta,
	 * speedrunning or PvP Arena world, or in a minigame where nothing is lost, such as Castle Wars
	 * or Last Man Standing. Dink skips these by default.
	 */
	boolean isSafe();

	static PvpWorld of(Client client)
	{
		return new PvpWorld()
		{
			@Override
			public boolean isLocalPlayer(Actor actor)
			{
				return actor == client.getLocalPlayer();
			}

			@Override
			public boolean isSafe()
			{
				if (!Collections.disjoint(client.getWorldType(), Areas.SAFE_WORLDS))
				{
					return true;
				}
				Player me = client.getLocalPlayer();
				if (me == null)
				{
					return true;
				}
				WorldView view = me.getWorldView();
				WorldPoint at = view.isInstance()
					? WorldPoint.fromLocalInstance(client, me.getLocalLocation(), view.getPlane())
					: me.getWorldLocation();
				if (at == null || Areas.SAFE_REGIONS.contains(at.getRegionID()))
				{
					return true;
				}
				// Last Man Standing outside its usual regions.
				Widget lms = client.getWidget(InterfaceID.BrOverlay.CONTENT);
				return lms != null && !lms.isHidden();
			}
		};
	}

	/** Dink's ignored worlds, and its safe areas where players can fight each other. */
	final class Areas
	{
		static final Set<WorldType> SAFE_WORLDS = EnumSet.of(WorldType.PVP_ARENA, WorldType.QUEST_SPEEDRUNNING,
			WorldType.BETA_WORLD, WorldType.NOSAVE_MODE, WorldType.TOURNAMENT_WORLD);

		static final Set<Integer> SAFE_REGIONS = new HashSet<>(Arrays.asList(
			// Castle Wars
			9520, 9620,
			// Clan Hall
			6997,
			// Clan Wars
			12621, 12622, 12623, 13130, 13131, 13133, 13134, 13135, 13386, 13387, 13390, 13641, 13642, 13643,
			13644, 13645, 13646, 13647, 13899, 13900, 14155, 14156,
			// Soul Wars
			8493, 8748, 8749, 9005,
			// Player-owned houses
			7257, 7534, 7535, 7790, 7791, 8046, 8047, 8302, 8303,
			// Last Man Standing
			13658, 13659, 13660, 13914, 13915, 13916, 13918, 13919, 13920, 14174, 14175, 14176, 14430, 14431, 14432,
			// TzHaar Fight Pit
			9552
		));

		private Areas()
		{
		}
	}
}
