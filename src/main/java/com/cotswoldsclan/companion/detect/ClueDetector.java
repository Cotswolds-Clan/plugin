/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/ClueNotifier.java at 9157d6d.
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code clue} report when the local player opens a Treasure Trail reward, if it clears
 * the thresholds.
 *
 * <p>The game says the tier and count in chat, then shows the reward screen in the same tick.
 * Runs on the client thread.
 */
@Slf4j
public class ClueDetector
{
	static final String KIND = "clue";
	private static final Pattern COMPLETED =
		Pattern.compile("You have completed (?<count>\\d+) (?<tier>\\w+) Treasure Trails?\\.");

	private final Items items;
	private final ClientReads game;
	private final ThresholdFilter filter;
	private final ReportSender reports;

	/** From the chat message, until the reward screen opens. Null when there is none. */
	@Nullable
	private String tier;
	private int count;
	/** Ticks with only the chat message: it goes stale after one. */
	private int ticksWaited;

	public ClueDetector(Items items, ClientReads game, ThresholdFilter filter, ReportSender reports)
	{
		this.items = items;
		this.game = game;
		this.filter = filter;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = ChatText.gameMessage(event);
		Matcher matcher = message != null ? COMPLETED.matcher(message) : null;
		if (matcher != null && matcher.find())
		{
			tier = matcher.group("tier").toLowerCase(Locale.ROOT);
			count = Integer.parseInt(matcher.group("count"));
			ticksWaited = 0;
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() != InterfaceID.TRAIL_REWARDSCREEN || tier == null)
		{
			return;
		}
		Map<Integer, Integer> reward = game.widgetItems(InterfaceID.TrailRewardscreen.ITEMS);
		if (reward == null)
		{
			return;
		}

		List<ReportItem> stacks = ReportItem.of(items, reward);
		long value = ReportItem.value(stacks);
		if (filter.clue(tier, value))
		{
			log.debug("Clue: {} #{} worth {}", tier, count, value);
			reports.send(KIND, new Data(tier, count, stacks, value));
		}
		reset();
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (tier != null && ++ticksWaited > 1)
		{
			reset();
		}
	}

	private void reset()
	{
		tier = null;
		count = 0;
		ticksWaited = 0;
	}

	/** The {@code data} of a {@code clue} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		/** A clue tier, lower case. */
		String tier;
		/** Clues of this tier completed, this one included. */
		int count;
		List<ReportItem> items;
		long value;
	}
}
