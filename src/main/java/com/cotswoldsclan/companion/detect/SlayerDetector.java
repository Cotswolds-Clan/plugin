/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/SlayerNotifier.java at 9157d6d.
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code slayer} report when the local player completes a Slayer task, if it clears the
 * thresholds.
 *
 * <p>The game says it in two or three messages on one tick: a boss task's boss, the kills, then
 * the tasks completed and points earned. A part left waiting for two ticks is dropped. Runs on
 * the client thread.
 */
@Slf4j
public class SlayerDetector
{
	static final String KIND = "slayer";
	private static final Pattern BOSS =
		Pattern.compile("You are granted .+ Slayer XP for completing your boss task against(?: the)? (?<name>.+)\\.$");
	private static final Pattern TASK =
		Pattern.compile("You have completed your task! You killed (?<count>[\\d,]+) (?<monster>[^.]+)\\..*");
	private static final Pattern COMPLETE = Pattern.compile("You've completed (?:at least )?(?<taskCount>[\\d,]+) "
		+ "(?:Wilderness |Mortimer )?tasks?(?: and received (?<points>[\\d,]+) points, giving you a total of [\\d,]+"
		+ "|\\.You'll be eligible to earn reward points if you complete tasks from a more advanced Slayer Master\\."
		+ "| and reached the maximum amount of Slayer points \\((?<points2>[\\d,]+)\\))?");
	private static final String BOSS_SUFFIX = " boss";
	/** Ticks a part of a task's messages waits for the rest. */
	static final int MAX_WAIT_TICKS = 1;

	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** A boss task's boss, from the message before the kills. */
	@Nullable
	private String boss;
	@Nullable
	private String monster;
	private int kills;
	private int waitTicks;

	public SlayerDetector(ThresholdFilter filter, ReportSender reports)
	{
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatLines.gameMessage(event);
		if (message == null)
		{
			return;
		}

		if (boss == null && monster == null)
		{
			Matcher bossMatcher = BOSS.matcher(message);
			if (bossMatcher.find())
			{
				String name = bossMatcher.group("name");
				boss = name.endsWith(BOSS_SUFFIX) ? name.substring(0, name.length() - BOSS_SUFFIX.length()) : name;
				return;
			}
		}

		Matcher taskMatcher = TASK.matcher(message);
		if (taskMatcher.find())
		{
			kills = number(taskMatcher.group("count"));
			// A boss task's kills are of "Bosses": the boss message named which.
			monster = boss != null ? boss : taskMatcher.group("monster");
			return;
		}

		if (monster == null)
		{
			return;
		}

		Matcher completeMatcher = COMPLETE.matcher(message);
		if (completeMatcher.find())
		{
			String points = completeMatcher.group("points");
			if (points == null)
			{
				points = completeMatcher.group("points2");
			}
			completed(number(completeMatcher.group("taskCount")), points != null ? number(points) : 0);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if ((boss != null || monster != null) && waitTicks++ >= MAX_WAIT_TICKS)
		{
			reset();
		}
	}

	private void completed(int tasksCompleted, int points)
	{
		if (filter.slayer(tasksCompleted))
		{
			log.debug("Slayer task: {} {}, task {}", kills, monster, tasksCompleted);
			reports.send(KIND, new Data(monster, kills, tasksCompleted, points));
		}
		reset();
	}

	private void reset()
	{
		boss = null;
		monster = null;
		kills = 0;
		waitTicks = 0;
	}

	private static int number(String digits)
	{
		return Integer.parseInt(digits.replace(",", ""));
	}

	/** The {@code data} of a {@code slayer} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		/** The monster, or a boss task's boss. */
		String task;
		int killCount;
		int tasksCompleted;
		int points;
	}
}
