package com.cotswoldsclan.companion.link;

import com.cotswoldsclan.companion.api.SiteReply;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * Links the logged-in account to one of the Member's RSNs, as docs/api.md describes.
 *
 * <p>Work happens in a session: {@link #start} when an account comes into the clan gate,
 * {@link #end} when it leaves (logout, leaving the clan, shutdown). Ending cancels any
 * scheduled poll, and replies that arrive after it are ignored. All methods are safe to call
 * from any thread.
 */
@Slf4j
public class PluginLink implements LinkSession
{
	static final Duration POLL_EVERY = Duration.ofSeconds(5);
	static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

	private final LinkApi api;
	private final Scheduler scheduler;
	private final Clock clock;
	private final SecureRandom random;
	private final Consumer<LinkView> view;

	@Nullable
	private LinkAccount account;
	@Nullable
	private LinkStore store;
	private LinkView shown = LinkView.of(LinkView.Phase.OFF);

	/** Goes up for each request and on end, so a reply to anything older is ignored. */
	private int attempt;
	@Nullable
	private Scheduler.Cancellable next;
	/** Site failures in a row, for backoff. */
	private int failures;

	/** The link being asked for: its new token, code and expiry. */
	@Nullable
	private String pendingToken;
	@Nullable
	private String code;
	@Nullable
	private Instant expiresAt;

	public PluginLink(LinkApi api, Scheduler scheduler, Clock clock, SecureRandom random, Consumer<LinkView> view)
	{
		this.api = api;
		this.scheduler = scheduler;
		this.clock = clock;
		this.random = random;
		this.view = view;
	}

	/** Starts a session for an account that has come into the clan gate. Ends any earlier one. */
	public synchronized void start(LinkAccount account, LinkStore store)
	{
		end();
		this.account = account;
		this.store = store;
		if (store.token() != null)
		{
			showLinked();
		}
		else if (store.stoppedAsking())
		{
			show(LinkView.of(LinkView.Phase.UNLINKED));
		}
		else
		{
			requestCode();
		}
	}

	/** Ends the session: stops polling and forgets the account. */
	public synchronized void end()
	{
		cancelNext();
		attempt++;
		failures = 0;
		account = null;
		store = null;
		clearPending();
		show(LinkView.of(LinkView.Phase.OFF));
	}

	/** The account of the running session, or null when none is running. */
	@Nullable
	@Override
	public synchronized LinkAccount account()
	{
		return account;
	}

	/** The panel's Link button: asks for a new code, if the panel offers the button. */
	public synchronized void linkClicked()
	{
		if (account != null && shown.canLink())
		{
			failures = 0;
			requestCode();
		}
	}

	/**
	 * A request with the saved token was answered {@code 401}: drop the token and show the
	 * Link button. Never links again by itself.
	 */
	@Override
	public synchronized void unauthorized()
	{
		if (store == null)
		{
			return;
		}
		attempt++;
		store.clearToken();
		stopAsking(LinkView.of(LinkView.Phase.UNLINKED));
	}

	/** The token to send with reports, or null while not linked. */
	@Nullable
	@Override
	public synchronized String token()
	{
		return store == null ? null : store.token();
	}

	private void requestCode()
	{
		cancelNext();
		clearPending();
		int mine = ++attempt;
		String token = LinkToken.create(random);
		pendingToken = token;
		show(LinkView.of(LinkView.Phase.REQUESTING));
		api.requestCode(account, LinkToken.sha256(token), reply -> onCode(mine, reply));
	}

	private synchronized void onCode(int mine, SiteReply<LinkCode> reply)
	{
		if (mine != attempt)
		{
			return;
		}

		switch (reply.getOutcome())
		{
			case OK:
				failures = 0;
				code = reply.getBody().getCode();
				expiresAt = reply.getBody().getExpiresAt();
				show(new LinkView(LinkView.Phase.CODE, code, null, null, null));
				pollAfter(mine, POLL_EVERY);
				break;
			case RATE_LIMITED:
				retryRequestAfter(mine, reply.getRetryAfter());
				break;
			case FAILED:
				retryRequestAfter(mine, backoff());
				break;
			default:
				log.debug("Link request not accepted: {}", reply.getOutcome());
				fail();
		}
	}

	private void retryRequestAfter(int mine, Duration delay)
	{
		clearPending();
		show(LinkView.of(LinkView.Phase.RETRYING));
		next = scheduler.after(delay, () -> retryRequest(mine));
	}

	private synchronized void retryRequest(int mine)
	{
		if (mine == attempt)
		{
			next = null;
			requestCode();
		}
	}

	/** The next wait after a failure: doubling from {@link #POLL_EVERY} up to {@link #MAX_BACKOFF}, plus up to a quarter more. */
	private Duration backoff()
	{
		long base = Math.min(MAX_BACKOFF.toMillis(), POLL_EVERY.toMillis() << Math.min(failures, 16));
		failures++;
		return Duration.ofMillis(base + (long) (base * 0.25 * random.nextDouble()));
	}

	/** The Site rejected the request: show it, and leave retrying to the Link button. */
	private void fail()
	{
		cancelNext();
		clearPending();
		show(LinkView.of(LinkView.Phase.FAILED));
	}

	/** Polls after the delay, or when the code expires if that is sooner, so expiry shows on time. */
	private void pollAfter(int mine, Duration delay)
	{
		Duration untilExpiry = Duration.between(clock.instant(), expiresAt);
		if (untilExpiry.isNegative())
		{
			untilExpiry = Duration.ZERO;
		}
		next = scheduler.after(delay.compareTo(untilExpiry) <= 0 ? delay : untilExpiry, () -> poll(mine));
	}

	private synchronized void poll(int mine)
	{
		if (mine != attempt)
		{
			return;
		}

		next = null;
		if (!clock.instant().isBefore(expiresAt))
		{
			stopAsking(LinkView.of(LinkView.Phase.EXPIRED));
			return;
		}
		api.poll(pendingToken, account.getName(), reply -> onStatus(mine, reply));
	}

	private synchronized void onStatus(int mine, SiteReply<LinkStatus> reply)
	{
		if (mine != attempt)
		{
			return;
		}

		switch (reply.getOutcome())
		{
			case OK:
				failures = 0;
				break;
			case RATE_LIMITED:
				pollAfter(mine, max(POLL_EVERY, reply.getRetryAfter()));
				return;
			case FAILED:
				pollAfter(mine, backoff());
				return;
			case NOT_LINKED:
				// The Site no longer knows this token, so the code can't be confirmed any more.
				stopAsking(LinkView.of(LinkView.Phase.UNLINKED));
				return;
			default:
				log.debug("Link poll not accepted: {}", reply.getOutcome());
				fail();
				return;
		}

		LinkStatus status = reply.getBody();
		switch (status.getState())
		{
			case LinkStatus.LINKED:
				store.saveToken(pendingToken);
				store.setStoppedAsking(false);
				clearPending();
				showLinked();
				break;
			case LinkStatus.DECLINED:
				stopAsking(LinkView.of(LinkView.Phase.DECLINED));
				break;
			case LinkStatus.REFUSED:
				stopAsking(new LinkView(LinkView.Phase.REFUSED, null, null, null, status.getReason()));
				break;
			case LinkStatus.EXPIRED:
				stopAsking(LinkView.of(LinkView.Phase.EXPIRED));
				break;
			default:
				show(new LinkView(LinkView.Phase.CODE, code, status.getHint(), null, null));
				pollAfter(mine, POLL_EVERY);
		}
	}

	/** The link ended without linking: throw the token away and wait for the Link button. */
	private void stopAsking(LinkView ending)
	{
		cancelNext();
		clearPending();
		store.setStoppedAsking(true);
		show(ending);
	}

	private static Duration max(Duration a, Duration b)
	{
		return a.compareTo(b) >= 0 ? a : b;
	}

	private void showLinked()
	{
		show(new LinkView(LinkView.Phase.LINKED, null, null, account.getName(), null));
	}

	private void clearPending()
	{
		pendingToken = null;
		code = null;
		expiresAt = null;
	}

	private void cancelNext()
	{
		if (next != null)
		{
			next.cancel();
			next = null;
		}
	}

	private void show(LinkView next)
	{
		if (next.equals(shown))
		{
			return;
		}
		shown = next;
		log.debug("Link: {}", next.getPhase());
		view.accept(next);
	}
}
