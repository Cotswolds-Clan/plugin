package com.cotswoldsclan.companion.report;

import javax.annotation.Nullable;
import lombok.Value;

/** The Site's answer to {@code GET /v1/thresholds}: new thresholds and their ETag, or "not modified". */
@Value
public class FetchedThresholds
{
	/** Null when the Site answered {@code 304 Not Modified}. */
	@Nullable
	Thresholds thresholds;

	/** The {@code ETag} to send as {@code If-None-Match} next time, if the Site gave one. */
	@Nullable
	String etag;

	public static FetchedThresholds notModified()
	{
		return new FetchedThresholds(null, null);
	}

	public boolean isNotModified()
	{
		return thresholds == null;
	}
}
