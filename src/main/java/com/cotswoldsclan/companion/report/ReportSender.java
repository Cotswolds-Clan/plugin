package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkSession;
import com.cotswoldsclan.companion.link.Scheduler;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * The pipe every detector sends Plugin Reports through, as docs/api.md describes.
 *
 * <p>Reports wait in a bounded in-memory queue until the Site acknowledges them, and are sent
 * one at a time, in order. Network errors, {@code 429} and {@code 5xx} are retried with
 * exponential backoff and jitter ({@code 429} waits its {@code Retry-After}); a {@code 400} is
 * dropped; a {@code 401} drops the whole queue and hands over to linking. Nothing is written to
 * disk. Reports are made and sent only while the account is in the clan gate and linked. All
 * methods are safe to call from any thread and never block.
 */
@Slf4j
public class ReportSender
{
	static final int MAX_QUEUED = 200;
	static final Duration FIRST_BACKOFF = Duration.ofSeconds(5);
	static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

	private final ReportApi api;
	private final LinkSession link;
	private final Scheduler scheduler;
	private final Clock clock;
	private final Random random;
	private final Supplier<UUID> ids;

	private final Deque<Queued> queue = new ArrayDeque<>();
	/** Goes up for each send and on stop, so a reply or retry for anything older is ignored. */
	private int attempt;
	@Nullable
	private Queued inFlight;
	/** The scheduled retry, while backing off. */
	@Nullable
	private Scheduler.Cancellable next;
	/** Failures in a row, for backoff. */
	private int failures;

	public ReportSender(ReportApi api, LinkSession link, Scheduler scheduler, Clock clock, Random random,
		Supplier<UUID> ids)
	{
		this.api = api;
		this.link = link;
		this.scheduler = scheduler;
		this.clock = clock;
		this.random = random;
		this.ids = ids;
	}

	/**
	 * Makes a report of the kind with a fresh id and the current time, and sends it once the
	 * reports before it are acknowledged. Dropped unless the account is in the gate and linked.
	 */
	public synchronized void send(String kind, Object data)
	{
		LinkAccount account = link.account();
		if (account == null || link.token() == null)
		{
			log.debug("Not linked: dropping a {} report", kind);
			return;
		}

		queue.addLast(new Queued(account.getHash(),
			new Report(ids.get().toString(), kind, clock.instant(), account.getType(), data)));
		if (queue.size() > MAX_QUEUED)
		{
			Queued dropped = queue.removeFirst();
			log.debug("Report queue full: dropping the oldest, a {} report", dropped.report.getKind());
		}
		pump();
	}

	/** Carries on sending, after the gate has reopened or the account has logged back in. */
	public synchronized void resume()
	{
		pump();
	}

	/** Stops sending and cancels any retry. The queue is kept for {@link #resume()}. */
	public synchronized void stop()
	{
		attempt++;
		inFlight = null;
		cancelNext();
	}

	private void pump()
	{
		while (inFlight == null && next == null && !queue.isEmpty())
		{
			LinkAccount account = link.account();
			if (account == null)
			{
				// Out of the gate: wait for resume().
				return;
			}
			String token = link.token();
			if (token == null)
			{
				log.debug("No longer linked: dropping {} queued reports", queue.size());
				queue.clear();
				return;
			}

			Queued head = queue.peekFirst();
			if (head.accountHash != account.getHash())
			{
				// Made by another account, which may never log in again: never send it with this token.
				queue.removeFirst();
				continue;
			}

			int mine = ++attempt;
			inFlight = head;
			if (!api.send(token, account.getName(), head.report, reply -> onReply(mine, head, reply)))
			{
				// The gate closed: wait for resume().
				inFlight = null;
				return;
			}
		}
	}

	private synchronized void onReply(int mine, Queued sent, SiteReply<Boolean> reply)
	{
		if (mine != attempt)
		{
			return;
		}
		inFlight = null;

		switch (reply.getOutcome())
		{
			case OK:
				failures = 0;
				queue.remove(sent);
				pump();
				break;
			case NOT_LINKED:
				failures = 0;
				queue.clear();
				link.unauthorized();
				break;
			case RATE_LIMITED:
				retryAfter(reply.getRetryAfter());
				break;
			case FAILED:
				retryAfter(backoff());
				break;
			default:
				log.debug("The Site rejected a {} report: dropping it", sent.report.getKind());
				queue.remove(sent);
				pump();
		}
	}

	private void retryAfter(Duration delay)
	{
		int mine = attempt;
		next = scheduler.after(delay, () -> retry(mine));
	}

	private synchronized void retry(int mine)
	{
		if (mine == attempt)
		{
			next = null;
			pump();
		}
	}

	/** The next wait after a failure: doubling from {@link #FIRST_BACKOFF} up to {@link #MAX_BACKOFF}, plus up to a quarter more. */
	private Duration backoff()
	{
		long base = Math.min(MAX_BACKOFF.toMillis(), FIRST_BACKOFF.toMillis() << Math.min(failures, 16));
		failures++;
		return Duration.ofMillis(base + (long) (base * 0.25 * random.nextDouble()));
	}

	private void cancelNext()
	{
		if (next != null)
		{
			next.cancel();
			next = null;
		}
	}

	/** A report waiting for the Site, with the account that made it. Compared by identity. */
	private static final class Queued
	{
		final long accountHash;
		final Report report;

		Queued(long accountHash, Report report)
		{
			this.accountHash = accountHash;
			this.report = report;
		}
	}
}
