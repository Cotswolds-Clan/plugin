package com.cotswoldsclan.companion.link;

import javax.annotation.Nullable;

/** What sending to the Site needs from the running link session. Safe to call from any thread. */
public interface LinkSession
{
	/** The account in the clan gate, or null when none is. */
	@Nullable
	LinkAccount account();

	/** The account's token, or null while it isn't linked. */
	@Nullable
	String token();

	/** A request with the token was answered {@code 401}: drop the token and show the Link button. */
	void unauthorized();
}
