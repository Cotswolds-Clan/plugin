package com.cotswoldsclan.companion.detect;

import javax.annotation.Nullable;
import net.runelite.api.Client;
import net.runelite.client.game.ItemManager;

/** Item names, prices and ids as the client knows them. Read on the client thread. */
public interface Items
{
	/** The item's unnoted, non-placeholder id. */
	int unnoted(int id);

	String name(int id);

	/** The Grand Exchange price of one, in coins: {@code 0} for untradeables. */
	long price(int id);

	/** The id of the unnoted item with this exact in-game name, or null if there is none. */
	@Nullable
	Integer idNamed(String name);

	static Items of(Client client, ItemManager itemManager)
	{
		return new ClientItems(client, itemManager);
	}
}
