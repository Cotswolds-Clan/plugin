package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import com.cotswoldsclan.companion.link.LinkAccount;
import com.cotswoldsclan.companion.link.LinkSession;
import com.cotswoldsclan.companion.link.Scheduler;
import java.time.Duration;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps the {@link ThresholdFilter} up to date: {@code GET /v1/thresholds} on login and then
 * hourly, with the last {@code ETag} as {@code If-None-Match}. On any error the filter keeps
 * what it has. All methods are safe to call from any thread and never block.
 */
@Slf4j
public class ThresholdFetcher
{
	static final Duration EVERY = Duration.ofHours(1);

	private final ReportApi api;
	private final LinkSession link;
	private final Scheduler scheduler;
	private final ThresholdFilter filter;

	/** Kept across logins: the thresholds are the clan's, not the account's. */
	@Nullable
	private String etag;
	/** Goes up on each start and stop, so a reply or fetch for anything older is ignored. */
	private int attempt;
	@Nullable
	private Scheduler.Cancellable next;

	public ThresholdFetcher(ReportApi api, LinkSession link, Scheduler scheduler, ThresholdFilter filter)
	{
		this.api = api;
		this.link = link;
		this.scheduler = scheduler;
		this.filter = filter;
	}

	/** Fetches now and then hourly. Restarts the schedule if it was running. */
	public synchronized void start()
	{
		stop();
		fetch(attempt);
	}

	/** Cancels the hourly fetch. */
	public synchronized void stop()
	{
		attempt++;
		if (next != null)
		{
			next.cancel();
			next = null;
		}
	}

	private synchronized void fetch(int mine)
	{
		if (mine != attempt)
		{
			return;
		}
		next = scheduler.after(EVERY, () -> fetch(mine));

		LinkAccount account = link.account();
		String token = link.token();
		if (account == null || token == null)
		{
			return;
		}
		api.fetchThresholds(token, account.getName(), etag, reply -> onReply(mine, reply));
	}

	private synchronized void onReply(int mine, SiteReply<FetchedThresholds> reply)
	{
		if (mine != attempt)
		{
			return;
		}

		switch (reply.getOutcome())
		{
			case OK:
				FetchedThresholds fetched = reply.getBody();
				if (!fetched.isNotModified())
				{
					filter.update(fetched.getThresholds());
					etag = fetched.getEtag();
					log.debug("Thresholds version {}", fetched.getThresholds().getVersion());
				}
				break;
			case NOT_LINKED:
				link.unauthorized();
				break;
			default:
				log.debug("Fetching thresholds failed ({}): keeping version {}", reply.getOutcome(),
					filter.thresholds().getVersion());
		}
	}
}
