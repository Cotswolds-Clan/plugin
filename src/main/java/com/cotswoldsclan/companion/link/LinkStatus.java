package com.cotswoldsclan.companion.link;

import javax.annotation.Nullable;
import lombok.Value;

/** The Site's answer to {@code GET /v1/link}. */
@Value
public class LinkStatus
{
	public static final String PENDING = "pending";
	public static final String LINKED = "linked";
	public static final String DECLINED = "declined";
	public static final String REFUSED = "refused";
	public static final String EXPIRED = "expired";

	String state;

	/** {@code dm} or {@code link_command}, while pending. */
	@Nullable
	String hint;

	/** Why, when refused. */
	@Nullable
	String reason;
}
