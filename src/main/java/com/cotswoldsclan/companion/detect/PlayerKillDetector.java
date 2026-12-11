/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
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

import com.cotswoldsclan.companion.report.ReportSender;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Hitsplat;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code player_kill} report when another player dies on a tick the local player hit
 * them, as Dink does, unless {@link PvpWorld#isSafe()}. It names the victim and their combat
 * level, nothing else about them. There are no thresholds for it. Runs on the client thread.
 */
@Slf4j
public class PlayerKillDetector
{
	static final String KIND = "player_kill";

	private final PvpWorld world;
	private final ReportSender reports;

	/** The players the local player hit this tick. Weak, so a player who leaves the scene can go. */
	private final Set<Player> hit = Collections.newSetFromMap(new WeakHashMap<>(4));
	/** Players already reported, so a multi-tick special attack's later hits on the body don't count again. */
	private final Cache<Actor, Boolean> reported = CacheBuilder.newBuilder()
		.weakKeys()
		.expireAfterAccess(5, TimeUnit.SECONDS)
		.build();

	public PlayerKillDetector(PvpWorld world, ReportSender reports)
	{
		this.world = world;
		this.reports = reports;
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		Hitsplat hitsplat = event.getHitsplat();
		if (hitsplat.getAmount() <= 0 || !hitsplat.isMine())
		{
			return;
		}

		Actor actor = event.getActor();
		if (!(actor instanceof Player) || world.isLocalPlayer(actor) || reported.getIfPresent(actor) != null)
		{
			return;
		}
		hit.add((Player) actor);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (hit.isEmpty())
		{
			return;
		}
		for (Player target : hit)
		{
			if (target.isDead())
			{
				killed(target);
			}
		}
		hit.clear();
	}

	private void killed(Player target)
	{
		String name = target.getName();
		if (name == null || world.isSafe())
		{
			return;
		}

		reported.put(target, Boolean.TRUE);
		log.debug("Player kill");
		reports.send(KIND, new Data(name.replace(' ', ' '), target.getCombatLevel()));
	}

	/** The {@code data} of a {@code player_kill} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String victim;
		int victimCombatLevel;
	}
}
