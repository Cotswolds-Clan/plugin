package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkApi;
import com.cotswoldsclan.companion.link.LinkCode;
import com.cotswoldsclan.companion.link.LinkStatus;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import java.time.Instant;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/** {@code POST /v1/link} and {@code GET /v1/link}, through the {@link SiteClient}. */
@Singleton
public class SiteLinkApi implements LinkApi
{
	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
	private static final String LINK_URL = SiteApi.BASE_URL + "link";

	private final SiteClient site;
	private final Gson gson;

	@Inject
	SiteLinkApi(SiteClient site, Gson gson)
	{
		this.site = site;
		this.gson = gson.newBuilder()
			.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
			.create();
	}

	@Override
	public void requestCode(LinkAccount account, String tokenSha256, Consumer<SiteReply<LinkCode>> callback)
	{
		site.enqueue(() ->
		{
			LinkRequestBody body = new LinkRequestBody();
			body.name = SiteApi.displayName(account.getName());
			body.accountHash = Long.toString(account.getHash());
			body.accountType = account.getType();
			body.tokenSha256 = tokenSha256;
			return new Request.Builder()
				.url(LINK_URL)
				.post(RequestBody.create(JSON, gson.toJson(body)));
		}, new SiteCallback<>(callback, (response, json) -> readCode(json)));
	}

	@Override
	public void poll(String token, String name, Consumer<SiteReply<LinkStatus>> callback)
	{
		site.enqueue(() -> new Request.Builder()
			.url(LINK_URL)
			.get()
			.header("Authorization", "Bearer " + token)
			.header(SiteApi.NAME_HEADER, SiteApi.displayName(name)),
			new SiteCallback<>(callback, (response, json) -> readStatus(json)));
	}

	@Nullable
	private LinkCode readCode(String json)
	{
		LinkResponseBody body = gson.fromJson(json, LinkResponseBody.class);
		if (body == null || body.code == null || body.expiresAt == null)
		{
			return null;
		}
		return new LinkCode(body.code, Instant.parse(body.expiresAt));
	}

	@Nullable
	private LinkStatus readStatus(String json)
	{
		LinkStatusBody body = gson.fromJson(json, LinkStatusBody.class);
		if (body == null || body.state == null)
		{
			return null;
		}
		return new LinkStatus(body.state, body.hint, body.reason);
	}

	// Bodies as the Site sends them. Gson drops null fields, so optional ones are left out.

	private static final class LinkRequestBody
	{
		String name;
		String accountHash;
		String accountType;
		String tokenSha256;
	}

	private static final class LinkResponseBody
	{
		String code;
		String expiresAt;
	}

	private static final class LinkStatusBody
	{
		String state;
		String hint;
		String reason;
	}
}
