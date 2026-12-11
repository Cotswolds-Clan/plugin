/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/util/QuestUtils.java at 9157d6d, which Dink adapted from
 * https://github.com/runelite/runelite/pull/11580. Both notices follow.
 *
 * Copyright (c) 2022, Jake Barter
 * Copyright (c) 2022, pajlads
 * All rights reserved.
 *
 * BSD 2-Clause License
 *
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
 * Copyright (c) 2018, Lotto <https://github.com/devLotto>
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
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/** A quest's name, from the title of the scroll the game shows when it is completed. */
@Slf4j
final class QuestNames
{
	/** "You have completed The Corsair Curse!" */
	private static final Pattern QUEST_PATTERN_1 =
		Pattern.compile(".+?ve\\.*? (?<verb>been|rebuilt|.+?ed)? ?(?:the )?'?(?<quest>.+?)'?(?: [Qq]uest)?[!.]?$");
	/** "'One Small Favour' completed!" */
	private static final Pattern QUEST_PATTERN_2 =
		Pattern.compile("'?(?<quest>.+?)'?(?: [Qq]uest)? (?<verb>[a-z]\\w+?ed)?(?: f.*?)?[!.]?$");
	private static final List<String> RFD_TAGS = Arrays.asList("Another Cook", "freed", "defeated", "saved");
	private static final List<String> WORD_QUEST_IN_NAME_TAGS =
		Arrays.asList("Another Cook", "Doric", "Heroes", "Legends", "Observatory", "Olaf", "Waterfall");
	private static final Map<String, String> QUEST_REPLACEMENTS = Map.of(
		"Lumbridge Cook... again", "Another Cook's",
		"Skrach 'Bone Crusher' Uglogwee", "Skrach Uglogwee"
	);

	private QuestNames()
	{
	}

	/** The quest's name, or null if the title isn't a quest's, or is a partial completion. */
	@Nullable
	static String parse(@Nullable String title)
	{
		Matcher matcher = matcher(title);
		if (matcher == null)
		{
			log.debug("Unable to match quest: {}", title);
			return null;
		}

		String quest = matcher.group("quest");
		quest = QUEST_REPLACEMENTS.getOrDefault(quest, quest);

		String verb = matcher.group("verb") != null ? matcher.group("verb") : "";
		if (verb.contains("kind of"))
		{
			log.debug("Skipping partial completion of quest: {}", quest);
			return null;
		}
		else if (verb.contains("completely"))
		{
			quest += " II";
		}

		String questAndVerb = quest + verb;
		if (RFD_TAGS.stream().anyMatch(questAndVerb::contains))
		{
			quest = "Recipe for Disaster - " + quest;
		}

		String name = quest;
		if (WORD_QUEST_IN_NAME_TAGS.stream().anyMatch(name::contains))
		{
			quest += " Quest";
		}

		return quest;
	}

	@Nullable
	private static Matcher matcher(@Nullable String text)
	{
		if (text == null)
		{
			return null;
		}

		Matcher questMatch1 = QUEST_PATTERN_1.matcher(text);
		if (questMatch1.matches())
		{
			return questMatch1;
		}

		Matcher questMatch2 = QUEST_PATTERN_2.matcher(text);
		if (questMatch2.matches())
		{
			return questMatch2;
		}

		return null;
	}
}
