package com.cotswoldsclan.companion.detect;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class ItemNameIndexTest
{
	/** Two and a half slices of items, the last one named "Last". */
	private static final int ITEMS = ItemNameIndex.SLICE * 5 / 2;

	private final FakeCache cache = new FakeCache();
	private final ItemNameIndex index = new ItemNameIndex(cache);

	@Test
	public void eachTickReadsOneSlice()
	{
		index.step();
		assertEquals(ItemNameIndex.SLICE, cache.reads);

		index.step();
		index.step();
		index.step();
		assertEquals(ITEMS, cache.reads);
	}

	@Test
	public void aLookupOnceBuiltReadsNothing()
	{
		for (int i = 0; i < 3; i++)
		{
			index.step();
		}
		int reads = cache.reads;

		assertEquals(Integer.valueOf(ITEMS - 1), index.idNamed("Last"));
		assertNull(index.idNamed("Nothing"));
		assertEquals(reads, cache.reads);
	}

	@Test
	public void aLookupBeforeItIsBuiltFinishesIt()
	{
		index.step();

		assertEquals(Integer.valueOf(ITEMS - 1), index.idNamed("Last"));
		assertEquals(ITEMS, cache.reads);
	}

	@Test
	public void theEarliestIdOfANameWins()
	{
		cache.names.put(5, "Twin");
		cache.names.put(ItemNameIndex.SLICE + 5, "Twin");

		assertEquals(Integer.valueOf(5), index.idNamed("Twin"));
	}

	@Test
	public void notedItemsAreLeftOut()
	{
		cache.names.put(7, null);

		assertNull(index.idNamed("Item 7"));
	}

	@Test
	public void nothingIsReadBeforeTheCacheIsLoaded()
	{
		cache.count = 0;
		index.step();
		assertEquals(0, cache.reads);

		cache.count = ITEMS;
		index.step();
		assertEquals(ItemNameIndex.SLICE, cache.reads);
	}

	private static final class FakeCache implements ItemNameIndex.Cache
	{
		final Map<Integer, String> names = new HashMap<>();
		int count = ITEMS;
		int reads;

		@Override
		public int itemCount()
		{
			return count;
		}

		@Override
		@Nullable
		public String unnotedName(int id)
		{
			reads++;
			if (names.containsKey(id))
			{
				return names.get(id);
			}
			return id == ITEMS - 1 ? "Last" : "Item " + id;
		}
	}
}
