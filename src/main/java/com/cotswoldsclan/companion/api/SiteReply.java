package com.cotswoldsclan.companion.api;

import java.time.Duration;
import javax.annotation.Nullable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;

/**
 * How the Site answered one request, sorted by what the plugin does about it
 * (the error table in docs/api.md).
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SiteReply<T>
{
	public enum Outcome
	{
		/** A 2xx with the body read. */
		OK,
		/** {@code 401 not_linked}: drop the token. Never retried. */
		NOT_LINKED,
		/** {@code 400}, {@code 404} or a body the plugin can't read. Never retried. */
		REJECTED,
		/** {@code 429}: wait at least {@link #getRetryAfter()}, then retry. */
		RATE_LIMITED,
		/** {@code 5xx} or a network error: retry with backoff. */
		FAILED,
	}

	Outcome outcome;

	/** Set only when {@link #getOutcome()} is {@link Outcome#OK}. */
	@Nullable
	T body;

	/** Set only when {@link #getOutcome()} is {@link Outcome#RATE_LIMITED}. */
	@Nullable
	Duration retryAfter;

	public static <T> SiteReply<T> ok(T body)
	{
		return new SiteReply<>(Outcome.OK, body, null);
	}

	public static <T> SiteReply<T> notLinked()
	{
		return new SiteReply<>(Outcome.NOT_LINKED, null, null);
	}

	public static <T> SiteReply<T> rejected()
	{
		return new SiteReply<>(Outcome.REJECTED, null, null);
	}

	public static <T> SiteReply<T> rateLimited(Duration retryAfter)
	{
		return new SiteReply<>(Outcome.RATE_LIMITED, null, retryAfter);
	}

	public static <T> SiteReply<T> failed()
	{
		return new SiteReply<>(Outcome.FAILED, null, null);
	}
}
