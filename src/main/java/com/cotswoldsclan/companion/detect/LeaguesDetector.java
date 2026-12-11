/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/LeaguesNotifier.java and
 * src/main/java/dinkplugin/domain/LeagueTaskDifficulty.java at 9157d6d.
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Sends a {@code leagues} report when the local player, on a Leagues world, completes a task that
 * clears the thresholds, or unlocks an area, a relic or a combat mastery, which always clear.
 * Detected from the game's messages, as Dink does. Runs on the client thread.
 */
@Slf4j
public class LeaguesDetector
{
	static final String KIND = "leagues";

	private static final String AREA_PREFIX = "Congratulations, you've unlocked a new area: ";
	private static final String RELIC_PREFIX = "Congratulations, you've unlocked a new Relic: ";
	private static final Pattern TASK = Pattern.compile("Congratulations, you've completed an? (?<tier>\\w+) task: (?<task>.+)\\.");
	private static final Pattern MASTERY = Pattern.compile("Congratulations, you've unlocked a new .+ Combat Mastery: (?<type>\\w+) (?<tier>\\w+)\\.");

	/** League points by task tier, as Dink has them. */
	private static final Map<String, Integer> TASK_POINTS = new HashMap<>();
	private static final Map<String, Integer> ROMAN_NUMERALS = new HashMap<>();

	static
	{
		TASK_POINTS.put("easy", 10);
		TASK_POINTS.put("medium", 30);
		TASK_POINTS.put("hard", 80);
		TASK_POINTS.put("elite", 200);
		TASK_POINTS.put("master", 400);

		String[] numerals = {"I", "II", "III", "IV", "V", "VI"};
		for (int i = 0; i < numerals.length; i++)
		{
			ROMAN_NUMERALS.put(numerals[i], i + 1);
		}
	}

	private final LeagueWorld league;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** Tasks completed this tick, sent once the game has sent the new points. */
	private final List<Task> tasks = new ArrayList<>();

	public LeaguesDetector(LeagueWorld league, ThresholdFilter filter, ReportSender reports)
	{
		this.league = league;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// A game message from a plugin comes from "runelite".
		String source = event.getName() != null && !event.getName().isEmpty() ? event.getName() : event.getSender();
		if (event.getType() != ChatMessageType.GAMEMESSAGE || "runelite".equals(source) || !league.isLeague())
		{
			return;
		}

		String message = Text.removeTags(event.getMessage()).replace(' ', ' ').trim();
		if (message.startsWith(AREA_PREFIX))
		{
			send(Data.area(message.substring(AREA_PREFIX.length(), message.length() - 1)));
			return;
		}
		if (message.startsWith(RELIC_PREFIX))
		{
			String relic = message.substring(RELIC_PREFIX.length(), message.length() - 1);
			send(Data.relic(relic, relicTier(relic)));
			return;
		}

		Matcher task = TASK.matcher(message);
		if (task.find())
		{
			String tier = task.group("tier");
			Integer points = TASK_POINTS.get(tier);
			if (points != null && filter.leaguesTask(tier))
			{
				// The game may send the new total after the message: it is read on the next tick.
				tasks.add(new Task(task.group("task"), tier, points));
			}
			return;
		}

		Matcher mastery = MASTERY.matcher(message);
		if (mastery.find())
		{
			Integer tier = ROMAN_NUMERALS.get(mastery.group("tier"));
			if (tier == null)
			{
				log.debug("Unknown combat mastery tier: {}", mastery.group("tier"));
				return;
			}
			send(Data.mastery(mastery.group("type"), tier));
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (tasks.isEmpty())
		{
			return;
		}
		// Tasks completed on one tick share the total, so each task's own is worked back from it.
		int total = league.points();
		for (Task task : tasks)
		{
			total -= task.points;
		}
		for (Task task : tasks)
		{
			total += task.points;
			send(Data.task(task.name, task.tier, task.points, total));
		}
		tasks.clear();
	}

	@Nullable
	private Integer relicTier(String relic)
	{
		try
		{
			return league.relicTier(relic);
		}
		catch (RuntimeException e)
		{
			// The cache's layout is the game's, and may change with a new league.
			log.debug("Could not read the tier of relic {}", relic, e);
			return null;
		}
	}

	private void send(Data data)
	{
		log.debug("Leagues {}: {}", data.getType(), data.getName());
		reports.send(KIND, data);
	}

	@Value
	private static class Task
	{
		String name;
		String tier;
		int points;
	}

	/** The {@code data} of a {@code leagues} report, as docs/api.md gives it. Null fields are left out. */
	@Value
	public static class Data
	{
		/** {@code task}, {@code area}, {@code relic} or {@code mastery}. */
		String type;
		/** The task, area, relic or mastery. */
		String name;
		/** {@code task} only. */
		@Nullable
		String tier;
		@Nullable
		Integer points;
		@Nullable
		Integer totalPoints;
		/** {@code relic} and {@code mastery} only. */
		@Nullable
		Integer tierNumber;

		static Data task(String name, String tier, int points, int totalPoints)
		{
			return new Data("task", name, tier, points, totalPoints, null);
		}

		static Data area(String name)
		{
			return new Data("area", name, null, null, null, null);
		}

		static Data relic(String name, @Nullable Integer tier)
		{
			return new Data("relic", name, null, null, null, tier);
		}

		static Data mastery(String name, int tier)
		{
			return new Data("mastery", name, null, null, null, tier);
		}
	}
}
