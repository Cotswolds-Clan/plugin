/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/LevelNotifier.java at 9157d6d.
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
import com.cotswoldsclan.companion.report.ThresholdFilter;
import java.util.EnumMap;
import java.util.Map;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends an {@code xp_milestone} report when a skill's XP reaches a multiple of the clan's
 * {@code xp_milestone_step}, with the highest multiple reached as {@code amount}.
 *
 * <p>Each skill's first XP after login is its starting point, as Dink's is; the game sends every
 * skill at login. Runs on the client thread.
 */
@Slf4j
public class XpMilestoneDetector
{
	static final String KIND = "xp_milestone";

	private final ThresholdFilter filter;
	private final ReportSender reports;

	private final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);

	public XpMilestoneDetector(ThresholdFilter filter, ReportSender reports)
	{
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// As LevelDetector does: the next world, or account, may have other stats.
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			xp.clear();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		int newXp = event.getXp();
		if (newXp <= 0 || event.getLevel() <= 1)
		{
			return;
		}

		Integer previousXp = xp.put(skill, newXp);
		// XP never goes down: if it does, these are some other stats and the new XP starts over.
		// Unlike Dink, which counts only skills at 99, every level counts: the Site would not Skip
		// a milestone below 99, so the plugin must not either.
		if (previousXp == null || newXp <= previousXp)
		{
			return;
		}

		long amount = filter.xpMilestone(previousXp, newXp);
		if (amount > 0)
		{
			log.debug("XP milestone: {} to {}", skill.getName(), amount);
			reports.send(KIND, new Data(skill.getName(), amount));
		}
	}

	/** The {@code data} of an {@code xp_milestone} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String skill;
		/** The XP total reached, a multiple of {@code xp_milestone_step}. */
		long amount;
	}
}
