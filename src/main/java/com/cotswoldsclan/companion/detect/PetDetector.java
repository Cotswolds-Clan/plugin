/*
 * Detection ported from Dink (https://github.com/pajlads/DinkPlugin):
 * src/main/java/dinkplugin/notifiers/PetNotifier.java at 9157d6d.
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.eventbus.Subscribe;

/**
 * Sends a {@code pet} report when the local player gets a pet, duplicates included. There are
 * no thresholds: every one is sent.
 *
 * <p>The game's message doesn't name the pet. The name comes from a later "Untradeable drop" or
 * collection log message or pop-up, or from the clan's broadcast of it, whichever comes within
 * {@link #MAX_TICKS_WAIT} ticks; otherwise the pet is sent without one. Runs on the client thread.
 */
@Slf4j
public class PetDetector
{
	static final String KIND = "pet";
	/** Ticks to wait for the pet's name, as in Dink. */
	static final int MAX_TICKS_WAIT = 5;

	private static final Pattern PET =
		Pattern.compile("You (?:have a funny feeling like you|feel something weird sneaking).*");
	/** A player's name has letters, digits, spaces, '-' and '_'; non-breaking spaces are plain ones by now. */
	private static final Pattern CLAN = Pattern.compile("\\b(?<user>[\\w\\s-]+) (?:has a funny feeling like .+ followed|"
		+ "feels something weird sneaking into .+ backpack|feels like .+ acquired something special): "
		+ "(?:(?<pet>.+) at (?<milestone>.+)|(?<pet2>.+))");
	private static final Pattern UNTRADEABLE = Pattern.compile("Untradeable drop: (.+)");
	/** Set when the pet is seen and its name not yet known. */
	private static final String UNNAMED = "";

	/** Every pet whose name doesn't start with "Pet ", as Dink lists them. */
	private static final Set<String> PET_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		"Abyssal orphan", "Abyssal protector", "Baby chinchompa", "Baby mole", "Baron", "Beef", "Bran", "Butch",
		"Beaver", "Bloodhound", "Callisto cub", "Chompy chick", "Dom", "Giant squirrel", "Hellpuppy", "Herbi",
		"Heron", "Huberte", "Ikkle hydra", "Jal-nib-rek", "Kalphite princess", "Lil' creator", "Lil' zik",
		"Lil'viathan", "Little nightmare", "Maggot marquess", "Moxi", "Muphin", "Nexling", "Nid", "Noon",
		"Olmlet", "Phoenix", "Prince black dragon", "Quetzin", "Rift guardian", "Rock golem", "Rocky",
		"Scorpia's offspring", "Scurry", "Skotos", "Smolcano", "Smol heredit", "Soup", "Sraracha", "Tangleroot",
		"Tiny tempor", "Tumeken's guardian", "Tzrek-jad", "Venenatis spiderling", "Vet'ion jr.", "Vorki", "Wisp",
		"Yami", "Youngllef")));

	private final Items items;
	private final ClientReads game;
	private final ReportSender reports;

	/** Null until a pet is seen, then {@link #UNNAMED} until its name is. */
	@Nullable
	private String petName;
	/** The kill count or level the clan broadcast gave: once it has come, there is nothing more to wait for. */
	@Nullable
	private String milestone;
	private boolean duplicate;
	/**
	 * As in Dink: true for a duplicate, false once a message says the pet is new (a collection log
	 * slot, or Probita's insurance), null until either. While null, a later message may still name it.
	 */
	@Nullable
	private Boolean previouslyOwned;
	private int ticksWaited;

	public PetDetector(Items items, ClientReads game, ReportSender reports)
	{
		this.items = items;
		this.game = game;
		this.reports = reports;
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		switch (event.getType())
		{
			case GAMEMESSAGE:
				String message = ChatText.gameMessage(event);
				if (message != null)
				{
					onGameMessage(message);
				}
				break;
			case FRIENDSCHATNOTIFICATION:
			case CLAN_MESSAGE:
			case CLAN_GUEST_MESSAGE:
			case CLAN_GIM_MESSAGE:
				onClanNotification(ChatText.sanitize(event.getMessage()));
				break;
			default:
				break;
		}
	}

	private void onGameMessage(String message)
	{
		if (petName == null)
		{
			if (PET.matcher(message).matches())
			{
				petName = UNNAMED;
				duplicate = message.contains("would have been");
				if (duplicate)
				{
					previouslyOwned = true;
				}
			}
			return;
		}

		if (UNNAMED.equals(petName) || previouslyOwned == null)
		{
			Matcher untradeable = UNTRADEABLE.matcher(message);
			Matcher collection = CollectionLogDetector.NEW_ITEM.matcher(message);
			if (untradeable.find())
			{
				if (isPet(untradeable.group(1)))
				{
					petName = untradeable.group(1);
				}
			}
			else if (collection.find() && isPet(collection.group("itemName")))
			{
				petName = collection.group("itemName");
				previouslyOwned = false;
			}
		}
		if (previouslyOwned == null && message.contains("automatically insured"))
		{
			previouslyOwned = false;
		}
	}

	private void onClanNotification(String message)
	{
		if (petName == null)
		{
			// Without the game's own message first, the broadcast is about someone else's pet.
			return;
		}

		Matcher matcher = CLAN.matcher(message);
		String player = game.playerName();
		if (matcher.find() && player != null && matcher.group("user").trim().equals(player.replace(' ', ' ')))
		{
			String pet = matcher.group("pet");
			if (pet != null)
			{
				petName = pet;
				milestone = matcher.group("milestone");
			}
			else
			{
				petName = matcher.group("pet2");
			}
		}
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		if (event.getScriptId() != ScriptID.NOTIFICATION_DELAY || !UNNAMED.equals(petName)
			|| !CollectionLogDetector.POPUP_TITLE.equalsIgnoreCase(game.varcString(VarClientID.NOTIFICATION_TITLE)))
		{
			return;
		}
		String text = ChatText.sanitize(game.varcString(VarClientID.NOTIFICATION_MAIN));
		if (text.length() > CollectionLogDetector.POPUP_PREFIX_LENGTH)
		{
			String item = text.substring(CollectionLogDetector.POPUP_PREFIX_LENGTH).trim();
			if (isPet(item))
			{
				petName = item;
				previouslyOwned = false;
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (petName == null)
		{
			return;
		}
		if (milestone != null || ++ticksWaited > MAX_TICKS_WAIT)
		{
			send();
			reset();
		}
	}

	private void send()
	{
		String name = petName == null || petName.isEmpty() ? null : petName;
		Integer itemId = name != null ? items.idNamed(ChatText.ucFirst(name)) : null;
		log.debug("Pet: {} (duplicate: {})", name, duplicate);
		reports.send(KIND, new Data(itemId, name, duplicate));
	}

	private void reset()
	{
		petName = null;
		milestone = null;
		duplicate = false;
		previouslyOwned = null;
		ticksWaited = 0;
	}

	private static boolean isPet(String itemName)
	{
		return itemName.startsWith("Pet ") || PET_NAMES.contains(ChatText.ucFirst(itemName));
	}

	/** The {@code data} of a {@code pet} report, as docs/api.md gives it. */
	@Value
	public static class Data
	{
		/** Null when the pet's name wasn't seen, or no item has it. */
		@Nullable
		Integer itemId;
		/** As the game named it. Null when it wasn't seen. */
		@Nullable
		String name;
		/** The player already had it: "you would have been followed". */
		boolean duplicate;
	}
}
