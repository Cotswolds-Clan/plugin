/*
 * Ported from Dink (https://github.com/pajlads/DinkPlugin) at 9157d6d:
 * the prices from src/main/java/dinkplugin/util/ItemUtils.java, and the name lookup from
 * src/main/java/dinkplugin/notifiers/CollectionNotifier.java and
 * src/main/java/dinkplugin/util/ItemSearcher.java.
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

import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.http.api.item.ItemPrice;

/**
 * {@link Items} from the client's cache and RuneLite's prices. Registered on the event bus with the
 * detectors, to build its name index on game ticks. Runs on the client thread.
 */
public final class ClientItems implements Items
{
	private static final int[] CARRIED = {InventoryID.INV, InventoryID.WORN};

	private final Client client;
	private final ItemManager itemManager;

	/** Every unnoted item's id by its name, built a slice per tick after login. */
	private final ItemNameIndex idsByName;

	ClientItems(Client client, ItemManager itemManager)
	{
		this.client = client;
		this.itemManager = itemManager;
		idsByName = new ItemNameIndex(new ItemNameIndex.Cache()
		{
			@Override
			public int itemCount()
			{
				return client.getItemCount();
			}

			@Override
			@Nullable
			public String unnotedName(int id)
			{
				ItemComposition item = itemManager.getItemComposition(id);
				return item.getNote() == -1 && item.getPlaceholderTemplateId() == -1 ? item.getMembersName() : null;
			}
		});
	}

	@Override
	public int unnoted(int id)
	{
		return itemManager.canonicalize(id);
	}

	@Override
	public String name(int id)
	{
		return String.valueOf(itemManager.getItemComposition(id).getMembersName());
	}

	@Override
	public long price(int id)
	{
		// Dink's workarounds for untradeables whose worth the GE price of what they make shows:
		// https://github.com/pajlads/DinkPlugin/issues/989
		switch (id)
		{
			case ItemID.ARAXYTE_FANG:
				return gePrice(ItemID.ETCHED_ARAXYTE_FANG);
			case ItemID.NOXIOUS_HALBERD_PART_1:
			case ItemID.NOXIOUS_HALBERD_PART_2:
			case ItemID.NOXIOUS_HALBERD_PART_3:
				return gePrice(ItemID.NOXIOUS_HALBERD) / 3;
			case ItemID.MOKHAIOTL_CLOTH:
				return mokhaiotlClothPrice(gePrice(ItemID.CONFLICTION_GAUNTLETS),
					gePrice(ItemID.ZENYTE_BRACELET_ENCHANTED), gePrice(ItemID.DEMON_TEAR));
			default:
				return Math.max(0, itemManager.getItemPrice(id));
		}
	}

	/** The gauntlets less what else makes them, never below 0 when the parts cost more. */
	static long mokhaiotlClothPrice(long gauntlets, long bracelet, long demonTear)
	{
		return Math.max(0, gauntlets - (bracelet + demonTear * 10_000));
	}

	private long gePrice(int id)
	{
		return itemManager.getItemPriceWithSource(id, true);
	}

	@Override
	@Nullable
	public Integer idNamed(String name)
	{
		// As Dink does, the inventory and equipment first: the item has often just arrived there.
		for (int containerId : CARRIED)
		{
			ItemContainer container = client.getItemContainer(containerId);
			if (container == null)
			{
				continue;
			}
			for (Item item : container.getItems())
			{
				if (item.getId() >= 0 && name.equals(itemManager.getItemComposition(item.getId()).getName()))
				{
					return unnoted(item.getId());
				}
			}
		}

		// Then the tradeables RuneLite already holds by name.
		for (ItemPrice price : itemManager.search(name))
		{
			if (name.equalsIgnoreCase(price.getName()))
			{
				return price.getId();
			}
		}

		// Then every item in the client's cache, for untradeables. Dink fetches RuneLite's item names
		// over the network instead; the cache has the same names without a request.
		return idsByName.idNamed(name);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		idsByName.step();
	}
}
