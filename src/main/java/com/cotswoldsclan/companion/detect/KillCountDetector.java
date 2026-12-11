/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/KillCountNotifier.java,
 * src/main/java/dinkplugin/util/KillCountService.java (boss names) and
 * src/main/java/dinkplugin/util/TimeUtils.java (parseTime) at 9157d6d.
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
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code kill_count} report when the game gives the local player a new boss kill count,
 * with the kill's time and whether it was a personal best when the game says, if it clears the
 * thresholds.
 *
 * <p>The count and the time come in separate messages, in either order. Once the count is in, it
 * is sent on the next tick. A time waits up to {@value #MAX_WAIT_TICKS} ticks for its count.
 * Agility lap counts are not kill counts and are never sent. Runs on the client thread.
 */
@Slf4j
public class KillCountDetector
{
	static final String KIND = "kill_count";
	/** Ticks a kill's time waits for its count, as in Dink. */
	static final int MAX_WAIT_TICKS = 10;

	private static final Pattern PRIMARY = Pattern.compile("Your (?<key>.+)\\s(?<type>kill|chest|completion|harvest|success|opened|lap|Total Ticket)\\s?count is: ?(?<value>[\\d,]+)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern SECONDARY = Pattern.compile("Your (?<type>completed|subdued) (?<key>.+) count is: (?<value>[\\d,]+)\\b");
	private static final Pattern TIME = Pattern.compile("(?:Duration|time|Subdued in):? (?<time>[\\d:]+(?:.\\d+)?)\\.?(?: Personal best: (?<pbtime>[\\d:+]+(?:.\\d+)?))?", Pattern.CASE_INSENSITIVE);
	private static final Pattern DURATION = Pattern.compile("\\b(?:(?<hours>\\d+):)?(?<minutes>\\d+):(?<seconds>\\d{2})(?:\\.(?<fractional>\\d{2}))?\\b");
	private static final String RAID_COMPLETE = "Congratulations - your raid is complete!";
	private static final String GAUNTLET_NAME = "Gauntlet";
	private static final String GAUNTLET_BOSS = "Crystalline Hunllef";
	private static final String CG_NAME = "Corrupted Gauntlet";
	private static final String CG_BOSS = "Corrupted Hunllef";
	private static final String HERBIBOAR = "Herbiboar";
	private static final String TOA = "Tombs of Amascut";
	private static final String TOB = "Theatre of Blood";
	private static final String COX = "Chambers of Xeric";

	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** What has come in of the latest kill, or null. */
	@Nullable
	private Kill kill;
	private int waitTicks;

	public KillCountDetector(ThresholdFilter filter, ReportSender reports)
	{
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatText.gameMessage(event);
		if (message == null && event.getType() == ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			// The game gives a Chambers of Xeric raid's time here.
			String notification = ChatText.sanitize(event.getMessage());
			message = notification.startsWith(RAID_COMPLETE) ? notification : null;
		}
		if (message != null)
		{
			Kill parsed = parse(message);
			if (parsed != null)
			{
				kill = kill == null ? parsed : kill.with(parsed);
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (kill == null)
		{
			return;
		}
		if (kill.boss != null && kill.count != null)
		{
			killed(kill);
			reset();
		}
		else if (++waitTicks > MAX_WAIT_TICKS)
		{
			// A time with no count: drop it, so that it can't land on a later kill.
			reset();
		}
	}

	private void killed(Kill kill)
	{
		if (kill.isLap())
		{
			return;
		}
		boolean personalBest = Boolean.TRUE.equals(kill.personalBest);
		if (filter.killCount(kill.count, personalBest))
		{
			log.debug("Kill count: {} {}", kill.boss, kill.count);
			reports.send(KIND, new Data(kill.boss, kill.count, kill.timeMs, personalBest ? Boolean.TRUE : null));
		}
	}

	private void reset()
	{
		kill = null;
		waitTicks = 0;
	}

	@Nullable
	private static Kill parse(String message)
	{
		if (message.startsWith("Preparation"))
		{
			return null;
		}
		Kill boss = parseBoss(message);
		if (boss != null)
		{
			return boss;
		}

		// The Theatre of Blood gives the last wave's time before the raid's, in the same message.
		int tobIndex = message.startsWith("Wave") ? message.indexOf(TOB) : -1;
		String msg = tobIndex < 0 ? message : message.substring(tobIndex);
		return parseTime(msg, tobIndex < 0 ? null : TOB);
	}

	@Nullable
	private static Kill parseTime(String message, @Nullable String boss)
	{
		Matcher matcher = TIME.matcher(message);
		if (!matcher.find())
		{
			return null;
		}
		boolean isPb = message.toLowerCase(Locale.ROOT).contains("(new personal best)");
		return new Kill(boss, null, null, millis(matcher.group("time")), isPb);
	}

	@Nullable
	private static Kill parseBoss(String message)
	{
		Matcher primary = PRIMARY.matcher(message);
		if (primary.find())
		{
			String type = primary.group("type");
			return kill(parsePrimaryBoss(primary.group("key"), type), type, primary.group("value"));
		}
		Matcher secondary = SECONDARY.matcher(message);
		if (secondary.find())
		{
			return kill(parseSecondary(secondary.group("key")), secondary.group("type"), secondary.group("value"));
		}
		return null;
	}

	@Nullable
	private static Kill kill(@Nullable String boss, String type, String count)
	{
		if (boss == null)
		{
			return null;
		}
		try
		{
			return new Kill(boss, Integer.parseInt(count.replace(",", "")), type, null, null);
		}
		catch (NumberFormatException e)
		{
			log.debug("Failed to parse kill count [{}] for boss [{}]", count, boss);
			return null;
		}
	}

	@Nullable
	private static String parsePrimaryBoss(String boss, String type)
	{
		switch (type.toLowerCase(Locale.ROOT))
		{
			case "chest":
				if ("Barrows".equalsIgnoreCase(boss))
				{
					return boss;
				}
				if ("Lunar".equals(boss))
				{
					return boss + " " + type;
				}
				return null;

			case "completion":
				if (GAUNTLET_NAME.equalsIgnoreCase(boss))
				{
					return GAUNTLET_BOSS;
				}
				if (CG_NAME.equalsIgnoreCase(boss))
				{
					return CG_BOSS;
				}
				return null;

			case "harvest":
				// As in Dink, which falls through to "kill": any other harvest count keeps its name.
				return HERBIBOAR.equalsIgnoreCase(boss) ? HERBIBOAR : boss;

			case "kill":
			case "success":
			case "opened":
			case "lap":
			case "total ticket":
				return boss;

			default:
				return null;
		}
	}

	@Nullable
	private static String parseSecondary(@Nullable String boss)
	{
		if (boss == null || "Wintertodt".equalsIgnoreCase(boss))
		{
			return boss;
		}

		int modeSeparator = boss.lastIndexOf(':');
		String raid = modeSeparator > 0 ? boss.substring(0, modeSeparator) : boss;
		if (raid.equalsIgnoreCase(TOB) || raid.equalsIgnoreCase(TOA) || raid.equalsIgnoreCase(COX)
			|| raid.equalsIgnoreCase(COX + " Challenge Mode"))
		{
			return boss;
		}
		return null;
	}

	/** A time as the game shows it, such as {@code 1:00:56.50}, in milliseconds. */
	private static long millis(String time)
	{
		Matcher m = DURATION.matcher(time);
		if (!m.find())
		{
			return 0;
		}
		long millis = (Long.parseLong(m.group("minutes")) * 60 + Long.parseLong(m.group("seconds"))) * 1000;
		String hours = m.group("hours");
		if (hours != null)
		{
			millis += Long.parseLong(hours) * 3_600_000;
		}
		String fractional = m.group("fractional");
		if (fractional != null)
		{
			millis += Long.parseLong(fractional) * 10;
		}
		return millis;
	}

	/** What the game has said of a kill so far: a count message, a time message, or both. */
	@Value
	private static class Kill
	{
		@Nullable
		String boss;
		@Nullable
		Integer count;
		/** The count message's word for what it counts, such as "kill" or "lap". */
		@Nullable
		String type;
		@Nullable
		Long timeMs;
		@Nullable
		Boolean personalBest;

		boolean isLap()
		{
			return "lap".equalsIgnoreCase(type) || "Total Ticket".equalsIgnoreCase(type);
		}

		/** This, with what a later message said. Nothing known goes back to unknown. */
		Kill with(Kill later)
		{
			String newBoss = later.boss != null ? later.boss : boss;
			// The Theatre of Blood's challenge time comes first, and is the one to keep.
			boolean tob = newBoss != null && newBoss.startsWith(TOB);
			return new Kill(
				newBoss,
				later.count != null ? later.count : count,
				later.type != null ? later.type : type,
				later.timeMs == null || (tob && timeMs != null) ? timeMs : later.timeMs,
				later.personalBest == null || (tob && personalBest != null) ? personalBest : later.personalBest);
		}
	}

	/** The {@code data} of a {@code kill_count} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		/** As the game's count message names it. */
		String boss;
		int count;
		/** The kill's time, when the game showed one. */
		@Nullable
		Long timeMs;
		/** True for a new personal best, else null, so that it is left out. */
		@Nullable
		Boolean isPersonalBest;
	}
}
