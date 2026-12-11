package com.cotswoldsclan.companion.report;

import com.cotswoldsclan.companion.api.SiteReply;
import com.cotswoldsclan.companion.link.FakeScheduler;
import com.cotswoldsclan.companion.link.LinkAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * The Site at the report boundary, for detector tests: a linked account, a real
 * {@link ReportSender} and {@link ThresholdFilter}, and a Site that accepts every report at once
 * and keeps it in {@link #reports}.
 */
public final class FakeSite implements ReportApi
{
	public final List<Report> reports = new ArrayList<>();
	public final ThresholdFilter filter = new ThresholdFilter();
	public final ReportSender sender;

	public FakeSite()
	{
		FakeLink link = new FakeLink();
		link.linked(new LinkAccount("Oak Leaf", 1234567890123456789L, "IRONMAN"), "token");
		sender = new ReportSender(this, link, new FakeScheduler(),
			Clock.fixed(Instant.parse("2026-12-11T09:31:42.600Z"), ZoneOffset.UTC), new Random(0), UUID::randomUUID);
	}

	/** The clan's thresholds, as if just fetched. */
	public void thresholds(Thresholds thresholds)
	{
		filter.update(thresholds);
	}

	/** The {@code data} of each report of the kind the Site received, in order. */
	public List<Object> data(String kind)
	{
		List<Object> data = new ArrayList<>();
		for (Report report : reports)
		{
			if (report.getKind().equals(kind))
			{
				data.add(report.getData());
			}
		}
		return data;
	}

	@Override
	public boolean send(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback)
	{
		reports.add(report);
		callback.accept(SiteReply.ok(true));
		return true;
	}

	@Override
	public boolean fetchThresholds(String token, String name, @Nullable String etag,
		Consumer<SiteReply<FetchedThresholds>> callback)
	{
		throw new UnsupportedOperationException();
	}
}
