package com.cotswoldsclan.companion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ClanGateTest
{
	private final ClanGate gate = new ClanGate(null);

	@Test
	public void opensForAnAccountInCotswolds()
	{
		gate.update(ClanSnapshot.loggedIn("Cotswolds", null));

		assertTrue(gate.isActive());
	}

	@Test
	public void staysClosedForAGuestInCotswolds()
	{
		gate.update(ClanSnapshot.loggedIn(null, "Cotswolds"));

		assertFalse(gate.isActive());
	}

	@Test
	public void staysClosedForAnAccountInAnotherClan()
	{
		gate.update(ClanSnapshot.loggedIn("Some Other Clan", "Cotswolds"));

		assertFalse(gate.isActive());
	}

	@Test
	public void staysClosedForAnAccountWithNoClan()
	{
		gate.update(ClanSnapshot.loggedIn(null, null));

		assertFalse(gate.isActive());
	}

	@Test
	public void staysClosedWhenNotLoggedIn()
	{
		gate.update(ClanSnapshot.loggedOut());

		assertFalse(gate.isActive());
	}

	@Test
	public void closesTheMomentTheAccountLeavesCotswolds()
	{
		gate.update(ClanSnapshot.loggedIn("Cotswolds", null));
		gate.update(ClanSnapshot.loggedIn(null, null));

		assertFalse(gate.isActive());
	}

	@Test
	public void tellsListenersWhenTheGateOpensAndCloses()
	{
		List<Boolean> heard = new ArrayList<>();
		gate.addListener(heard::add);

		gate.update(ClanSnapshot.loggedIn("Cotswolds", null));
		gate.update(ClanSnapshot.loggedIn("Cotswolds", "Some Other Clan"));
		gate.update(ClanSnapshot.loggedOut());
		gate.update(ClanSnapshot.loggedIn(null, null));

		assertEquals(Arrays.asList(true, false), heard);
	}

	@Test
	public void stopsTellingAListenerOnceRemoved()
	{
		List<Boolean> heard = new ArrayList<>();
		Consumer<Boolean> listener = heard::add;
		gate.addListener(listener);
		gate.removeListener(listener);

		gate.update(ClanSnapshot.loggedIn("Cotswolds", null));

		assertEquals(Collections.emptyList(), heard);
	}
}
