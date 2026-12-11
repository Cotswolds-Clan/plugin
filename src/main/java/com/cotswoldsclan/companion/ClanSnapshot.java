package com.cotswoldsclan.companion;

import javax.annotation.Nullable;
import lombok.Value;

/** What the client says about the account's clans at one moment. */
@Value
class ClanSnapshot
{
	boolean loggedIn;

	/** The name of the account's own clan, or null if it has none. */
	@Nullable
	String ownClan;

	/** The name of the guest clan channel the account is in (Jagex's term), or null. Never counts towards the gate. */
	@Nullable
	String guestClanChannel;

	static ClanSnapshot loggedIn(@Nullable String ownClan, @Nullable String guestClanChannel)
	{
		return new ClanSnapshot(true, ownClan, guestClanChannel);
	}

	static ClanSnapshot loggedOut()
	{
		return new ClanSnapshot(false, null, null);
	}
}
