/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/test/java/dinkplugin/notifiers/PlayerKillNotifierTest.java at 9157d6d.
 * Its events are Dink's; its assertions are this plugin's.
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

import com.cotswoldsclan.companion.report.FakeSite;
import java.util.Collections;
import java.util.List;
import net.runelite.api.Actor;
import net.runelite.api.HitsplatID;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class PlayerKillDetectorTest
{
	private static final String TARGET = "Romy";
	private static final int LEVEL = 99;

	private final FakeSite site = new FakeSite();
	private final FakePvp world = new FakePvp();
	private final PlayerKillDetector detector = new PlayerKillDetector(world, site.sender);

	@Test
	public void aPlayerKilledByTheLocalPlayerIsSent()
	{
		Player target = target();

		hit(target, HitsplatID.DAMAGE_ME, 12);
		tick();

		assertEquals(kill(TARGET, LEVEL), sent());
	}

	@Test
	public void theDataIsTheGoldenSample()
	{
		hit(GameFakes.player("Some Pker", 69, true), HitsplatID.DAMAGE_ME, 12);
		tick();

		assertEquals(GameFakes.sampleData("player_kill.json"), GameFakes.wire(sent().get(0)));
	}

	@Test
	public void severalHitsInATickAreOneKill()
	{
		Player target = target();

		hit(target, HitsplatID.DAMAGE_ME, 5);
		hit(target, HitsplatID.DAMAGE_ME, 7);
		tick();

		assertEquals(kill(TARGET, LEVEL), sent());
	}

	@Test
	public void anotherPlayersHitAlongsideTheLocalPlayersIsStillAKill()
	{
		Player target = target();

		hit(target, HitsplatID.DAMAGE_ME, 12);
		hit(target, HitsplatID.DAMAGE_OTHER, 13);
		tick();

		assertEquals(kill(TARGET, LEVEL), sent());
	}

	@Test
	public void aKillIsSentOnceThoughTheBodyIsHitOnLaterTicks()
	{
		Player target = target();

		hit(target, HitsplatID.DAMAGE_ME, 30);
		tick();
		// A multi-tick special attack lands again on the dead player.
		hit(target, HitsplatID.DAMAGE_ME, 30);
		tick();

		assertEquals(kill(TARGET, LEVEL), sent());
	}

	@Test
	public void aZeroHitIsNotAKill()
	{
		hit(target(), HitsplatID.DAMAGE_ME, 0);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aKillInASafeAreaIsNotSent()
	{
		world.safe = true;

		hit(target(), HitsplatID.DAMAGE_ME, 14);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aKillByAnotherPlayerIsNotSent()
	{
		hit(target(), HitsplatID.DAMAGE_OTHER, 17);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void theLocalPlayerIsNotTheirOwnVictim()
	{
		Player me = GameFakes.player("Oak Leaf", 100, true);
		world.localPlayer = me;

		hit(me, HitsplatID.DAMAGE_ME, 18);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	@Test
	public void aPlayerHitButAliveIsNotAKill()
	{
		hit(GameFakes.player(TARGET, LEVEL, false), HitsplatID.DAMAGE_ME, 12);
		tick();

		assertEquals(Collections.emptyList(), site.reports);
	}

	private static Player target()
	{
		return GameFakes.player(TARGET, LEVEL, true);
	}

	private void hit(Actor actor, int type, int amount)
	{
		HitsplatApplied event = new HitsplatApplied();
		event.setActor(actor);
		event.setHitsplat(GameFakes.hitsplat(type, amount));
		detector.onHitsplatApplied(event);
	}

	private void tick()
	{
		detector.onGameTick(new GameTick());
	}

	private List<Object> sent()
	{
		return site.data(PlayerKillDetector.KIND);
	}

	private static List<Object> kill(String victim, int level)
	{
		return Collections.singletonList(new PlayerKillDetector.Data(victim, level));
	}
}
