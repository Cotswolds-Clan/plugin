package com.cotswoldsclan.companion.link;

import java.time.Instant;
import lombok.Value;

/** The Site's answer to {@code POST /v1/link}. */
@Value
public class LinkCode
{
	String code;
	Instant expiresAt;
}
