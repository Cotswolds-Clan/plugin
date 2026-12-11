package com.cotswoldsclan.companion.api;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Sorts the Site's answer into a {@link SiteReply}, per the error table in docs/api.md. */
@Slf4j
final class SiteCallback<T> implements Callback
{
	/** How long to wait on a {@code 429} that doesn't say. */
	private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(60);

	/** Reads a successful answer ({@code 2xx}, or {@code 304}); null when it can't be read. */
	interface Reader<T>
	{
		@Nullable
		T read(Response response, String body);
	}

	private final Consumer<SiteReply<T>> callback;
	private final Reader<T> read;

	SiteCallback(Consumer<SiteReply<T>> callback, Reader<T> read)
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
		if (response.isSuccessful() || code == 304)
		{
			T read = readBody(response, body);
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
	private T readBody(Response response, @Nullable ResponseBody body) throws IOException
	{
		try
		{
			return read.read(response, body == null ? "" : body.string());
		}
		catch (JsonParseException | DateTimeParseException e)
		{
			return null;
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
}
