package com.cotswoldsclan.companion.link;

import javax.annotation.Nullable;
import lombok.Value;

/** What the panel shows about the link. */
@Value
public class LinkView
{
	public enum Phase
	{
		/** No account to link: logged out, or out of the clan. */
		OFF,
		/** Asking the Site for a code. */
		REQUESTING,
		/** Showing the code until the Member confirms it in Discord. */
		CODE,
		LINKED,
		/** Not linked, and not asking by itself: the Link button starts it. */
		UNLINKED,
		DECLINED,
		REFUSED,
		EXPIRED,
		/** The Site couldn't be reached; trying again by itself. */
		RETRYING,
		/** The Site rejected the request; the Link button tries again. */
		FAILED,
	}

	Phase phase;

	/** The code, in {@link Phase#CODE}. */
	@Nullable
	String code;

	/** {@code link_command} when no DM will come, in {@link Phase#CODE}. */
	@Nullable
	String hint;

	/** The linked name, in {@link Phase#LINKED}. */
	@Nullable
	String name;

	/** Why, in {@link Phase#REFUSED}. */
	@Nullable
	String reason;

	/** Whether the panel offers the Link button. */
	public boolean canLink()
	{
		switch (phase)
		{
			case UNLINKED:
			case DECLINED:
			case REFUSED:
			case EXPIRED:
			case FAILED:
				return true;
			default:
				return false;
		}
	}

	public static LinkView of(Phase phase)
	{
		return new LinkView(phase, null, null, null, null);
	}
}
