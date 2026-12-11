package com.cotswoldsclan.companion.link;

import com.cotswoldsclan.companion.api.SiteReply;
import java.util.function.Consumer;

/**
 * The Site's two linking endpoints. Calls never block: the callback runs later, on another thread.
 * If the clan gate is closed nothing is sent and the callback never runs.
 */
public interface LinkApi
{
	/** {@code POST /v1/link}. */
	void requestCode(LinkAccount account, String tokenSha256, Consumer<SiteReply<LinkCode>> callback);

	/** {@code GET /v1/link} with the new token. */
	void poll(String token, String name, Consumer<SiteReply<LinkStatus>> callback);
}
