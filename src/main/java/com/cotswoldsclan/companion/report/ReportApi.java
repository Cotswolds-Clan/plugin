package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * The Site's report and threshold endpoints. Calls never block: the callback runs later, on
 * another thread. If the clan gate is closed nothing is sent, the call returns false and the
 * callback never runs.
 */
public interface ReportApi
{
	/** {@code POST /v1/reports}. An accepted report answers {@code ok(true)}. */
	boolean send(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback);

	/** {@code GET /v1/thresholds}, with {@code If-None-Match} when an ETag is given. */
	boolean fetchThresholds(String token, String name, @Nullable String etag,
		Consumer<SiteReply<FetchedThresholds>> callback);
}
