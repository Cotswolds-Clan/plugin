package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkApi;
import com.cotswoldsclan.companion.link.LinkCode;
import com.cotswoldsclan.companion.link.LinkStatus;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** {@code POST /v1/link} and {@code GET /v1/link}, through the {@link SiteClient}. */
@Slf4j
@Singleton
public class SiteLinkApi implements LinkApi
{
	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
	private static final String LINK_URL = SiteApi.BASE_URL + "link";
	/** How long to wait on a {@code 429} that doesn't say. */
	private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(60);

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
		}, new Reply<>(callback, this::readCode));
	}

	@Override
	public void poll(String token, String name, Consumer<SiteReply<LinkStatus>> callback)
	{
		site.enqueue(() -> new Request.Builder()
			.url(LINK_URL)
			.get()
			.header("Authorization", "Bearer " + token)
			.header(SiteApi.NAME_HEADER, SiteApi.displayName(name)), new Reply<>(callback, this::readStatus));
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

	/** Sorts a response into a {@link SiteReply}, per the error table in docs/api.md. */
	private static final class Reply<T> implements Callback
	{
		private final Consumer<SiteReply<T>> callback;
		private final Function<String, T> read;

		Reply(Consumer<SiteReply<T>> callback, Function<String, T> read)
		{
			this.callback = callback;
			this.read = read;
		}

		@Override
		public void onFailure(Call call, IOException e)
		{
			log.debug("Site request failed: {}", call.request().url(), e);
			callback.accept(SiteReply.failed());
		}

		@Override
		public void onResponse(Call call, Response response)
		{
			SiteReply<T> reply;
			try (ResponseBody body = response.body())
			{
				reply = sort(response, body);
			}
			catch (IOException e)
			{
				log.debug("Reading the Site's answer failed", e);
				reply = SiteReply.failed();
			}
			callback.accept(reply);
		}

		private SiteReply<T> sort(Response response, @Nullable ResponseBody body) throws IOException
		{
			int code = response.code();
			if (response.isSuccessful())
			{
				T read = readBody(body);
				if (read == null)
				{
					log.debug("Unreadable answer from the Site ({})", code);
					return SiteReply.rejected();
				}
				return SiteReply.ok(read);
			}
			if (code == 401)
			{
				return SiteReply.notLinked();
			}
			if (code == 429)
			{
				return SiteReply.rateLimited(retryAfter(response.header("Retry-After")));
			}
			if (code >= 500)
			{
				return SiteReply.failed();
			}
			log.debug("The Site rejected a request: {} {}", code, response.request().url());
			return SiteReply.rejected();
		}

		@Nullable
		private T readBody(@Nullable ResponseBody body) throws IOException
		{
			if (body == null)
			{
				return null;
			}
			try
			{
				return read.apply(body.string());
			}
			catch (JsonParseException | DateTimeParseException e)
			{
				return null;
			}
		}
	}

	static Duration retryAfter(@Nullable String header)
	{
		if (header != null)
		{
			try
			{
				long seconds = Long.parseLong(header.trim());
				if (seconds >= 0)
				{
					return Duration.ofSeconds(seconds);
				}
			}
			catch (NumberFormatException e)
			{
				// An HTTP date, or nonsense: wait the default.
			}
		}
		return DEFAULT_RETRY_AFTER;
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
