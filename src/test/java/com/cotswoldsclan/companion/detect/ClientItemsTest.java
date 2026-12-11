package com.cotswoldsclan.companion.detect;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class ClientItemsTest
{
	@Test
	public void mokhaiotlClothIsWorthTheGauntletsLessTheirParts()
	{
		assertEquals(1_000_000, ClientItems.mokhaiotlClothPrice(13_000_000, 2_000_000, 1_000));
	}

	@Test
	public void mokhaiotlClothIsNeverWorthLessThanNothing()
	{
		assertEquals(0, ClientItems.mokhaiotlClothPrice(10_000_000, 2_000_000, 1_000));
	}
}
