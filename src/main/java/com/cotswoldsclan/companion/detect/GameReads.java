/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin) at 9157d6d: the reward widget read from
 * src/main/java/dinkplugin/notifiers/ClueNotifier.java and the NPC id lookup from
 * src/main/java/dinkplugin/notifiers/LootNotifier.java.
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

import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.widgets.Widget;

/**
 * The client's vars, widgets, scripts and scene, as the detectors read them, behind an interface
 * so tests use fakes. Client thread only.
 */
public interface GameReads
{
	/** The local player's name, or null before it is known. */
	@Nullable
	String playerName();

	/** A varp's value, by its {@link net.runelite.api.gameval.VarPlayerID}. */
	int varp(int varpId);

	/** A varbit's value, by its {@link net.runelite.api.gameval.VarbitID}. */
	int varbit(int varbitId);

	@Nullable
	String varcString(int varcId);

	/** A widget's text, by its gameval {@code InterfaceID} component, or null if it isn't loaded. */
	@Nullable
	String widgetText(int componentId);

	/**
	 * The items shown in a widget's children, each item's quantities summed, in the order shown.
	 * Null if the widget or its children are not loaded.
	 */
	@Nullable
	Map<Integer, Integer> widgetItems(int componentId);

	/** The id of an NPC with this name in the scene, or null if there is none. */
	@Nullable
	Integer npcIdNamed(String name);

	/** Runs a client script that takes no arguments and returns the int it leaves on the stack. */
	int intScript(int script);

	static GameReads of(Client client)
	{
		return new GameReads()
		{
			@Override
			@Nullable
			public String playerName()
			{
				Player player = client.getLocalPlayer();
				return player != null ? player.getName() : null;
			}

			@Override
			public int varp(int varpId)
			{
				return client.getVarpValue(varpId);
			}

			@Override
			public int varbit(int varbitId)
			{
				return client.getVarbitValue(varbitId);
			}

			@Override
			@Nullable
			public String varcString(int varcId)
			{
				return client.getVarcStrValue(varcId);
			}

			@Override
			@Nullable
			public String widgetText(int componentId)
			{
				Widget widget = client.getWidget(componentId);
				return widget != null ? widget.getText() : null;
			}

			@Override
			@Nullable
			public Map<Integer, Integer> widgetItems(int componentId)
			{
				Widget widget = client.getWidget(componentId);
				Widget[] children = widget != null ? widget.getChildren() : null;
				if (children == null)
				{
					return null;
				}
				Map<Integer, Integer> items = new LinkedHashMap<>();
				for (Widget child : children)
				{
					if (child != null && child.getItemId() > -1 && child.getItemQuantity() > 0)
					{
						items.merge(child.getItemId(), child.getItemQuantity(), Integer::sum);
					}
				}
				return items;
			}

			@Override
			@Nullable
			public Integer npcIdNamed(String name)
			{
				for (NPC npc : client.getTopLevelWorldView().npcs())
				{
					if (name.equals(npc.getName()))
					{
						return npc.getId();
					}
				}
				return null;
			}

			@Override
			public int intScript(int script)
			{
				client.runScript(script);
				return client.getIntStack()[0];
			}
		};
	}
}
