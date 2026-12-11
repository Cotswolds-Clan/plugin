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

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;
import net.runelite.http.api.item.ItemPrice;

/** {@link Items} from the client's cache and RuneLite's prices. Runs on the client thread. */
@Slf4j
final class ClientItems implements Items
{
	private static final int[] CARRIED = {InventoryID.INV, InventoryID.WORN};

	private final Client client;
	private final ItemManager itemManager;

	/** Every unnoted item's id by its name, made on the first lookup that needs it. */
	@Nullable
	private Map<String, Integer> idsByName;

	ClientItems(Client client, ItemManager itemManager)
	{
		this.client = client;
		this.itemManager = itemManager;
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
		return idsByName().get(name);
	}

	private Map<String, Integer> idsByName()
	{
		if (idsByName == null)
		{
			Map<String, Integer> ids = new HashMap<>();
			for (int id = 0, n = client.getItemCount(); id < n; id++)
			{
				ItemComposition item = itemManager.getItemComposition(id);
				if (item.getNote() == -1 && item.getPlaceholderTemplateId() == -1)
				{
					// The earliest id wins when items share a name, as in Dink.
					ids.putIfAbsent(item.getMembersName(), id);
				}
			}
			log.debug("Indexed {} item names", ids.size());
			idsByName = ids;
		}
		return idsByName;
	}
}
