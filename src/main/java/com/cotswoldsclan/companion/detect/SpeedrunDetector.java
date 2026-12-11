/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/SpeedrunNotifier.java and the time parsing of
 * src/main/java/dinkplugin/util/TimeUtils.java at 9157d6d.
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Sends a {@code speedrun} report when the local player finishes a quest speedrun: the game
 * says how long it took, then shows its scroll. Speedruns have no thresholds, so every one is
 * sent. Runs on the client thread.
 */
@Slf4j
public class SpeedrunDetector
{
	static final String KIND = "speedrun";
	private static final String DURATION = "Speedrun duration: ";
	private static final String NEW_BEST = " (new personal best)";
	/** "1:15.30", or "1:02:15" with hours and without the fractional seconds. */
	private static final Pattern TIME =
		Pattern.compile("\\b(?:(?<hours>\\d+):)?(?<minutes>\\d+):(?<seconds>\\d{2})(?:\\.(?<fractional>\\d{2}))?\\b");

	private final GameReads game;
	private final ReportSender reports;

	/** The last run's chat message said it was a new personal best. */
	private boolean personalBest;

	public SpeedrunDetector(GameReads game, ReportSender reports)
	{
		this.game = game;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.GAMEMESSAGE || "runelite".equals(event.getName())
			|| "runelite".equals(event.getSender()))
		{
			return;
		}

		String message = Text.removeTags(event.getMessage().replace("<br>", "\n")).replace(' ', ' ').trim();
		if (message.startsWith(DURATION))
		{
			personalBest = message.endsWith(NEW_BEST);
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() != InterfaceID.QUESTSCROLL_SPEEDRUN)
		{
			return;
		}

		boolean isPersonalBest = personalBest;
		personalBest = false;

		String quest = QuestNames.parse(game.widgetText(InterfaceID.QuestscrollSpeedrun.QUEST_TITLE));
		long time = millis(game.widgetText(InterfaceID.QuestscrollSpeedrun.TIME_TEXT));
		long best = millis(game.widgetText(InterfaceID.QuestscrollSpeedrun.BEST_TEXT));
		if (quest == null || time <= 0)
		{
			log.debug("Speedrun scroll without a quest or time: {}, {}", quest, time);
			return;
		}

		// The best after this run: this run's time if it set it, whatever the scroll shows.
		Data data = new Data(quest, time, (isPersonalBest || best <= 0) ? time : best, isPersonalBest);
		log.debug("Speedrun finished: {}", data);
		reports.send(KIND, data);
	}

	/** A time as the scroll shows it, in milliseconds, or 0 if it isn't one. */
	static long millis(@Nullable String text)
	{
		Matcher m = text != null ? TIME.matcher(text) : null;
		if (m == null || !m.find())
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
			// Hundredths, as the game sends them.
			millis += Long.parseLong(fractional) * 10;
		}
		return millis;
	}

	/** The {@code data} of a {@code speedrun} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		String quest;
		long timeMs;
		long personalBestMs;
		boolean isPersonalBest;
	}
}
