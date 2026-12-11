package com.cotswoldsclan.companion.link;

import lombok.Value;

/** The logged-in account a Plugin Link is for, read on the client thread. */
@Value
public class LinkAccount
{
	/** The in-game name as the game gives it; the Site API turns its non-breaking spaces into plain ones. */
	String name;

	/** {@code Client.getAccountHash()}. */
	long hash;

	/** One of the account types in docs/api.md, such as {@code IRONMAN}. */
	String type;
}
