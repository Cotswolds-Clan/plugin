package com.cotswoldsclan.companion.api;

import com.cotswoldsclan.companion.report.FetchedThresholds;
import com.cotswoldsclan.companion.report.Report;
import com.cotswoldsclan.companion.report.ReportApi;
import com.cotswoldsclan.companion.report.Thresholds;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** {@code POST /v1/reports} and {@code GET /v1/thresholds}, through the {@link SiteClient}. */
@Singleton
public class SiteReportApi implements ReportApi
{
	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
	private static final String REPORTS_URL = SiteApi.BASE_URL + "reports";
	private static final String THRESHOLDS_URL = SiteApi.BASE_URL + "thresholds";
	/** ISO-8601 UTC, always with milliseconds, as in the samples. */
	private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'")
		.withZone(ZoneOffset.UTC);

	private final SiteClient site;
	private final Gson gson;

	@Inject
	SiteReportApi(SiteClient site, Gson gson)
	{
		this.site = site;
		this.gson = gson.newBuilder()
			.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
			.create();
	}

	@Override
	public boolean send(String token, String name, Report report, Consumer<SiteReply<Boolean>> callback)
	{
		return site.enqueue(() ->
		{
			JsonObject body = new JsonObject();
			body.addProperty("id", report.getId());
			body.addProperty("kind", report.getKind());
			body.addProperty("at", AT.format(report.getAt()));
			body.addProperty("account_type", report.getAccountType());
			body.add("data", gson.toJsonTree(report.getData()));
			return authorized(token, name)
				.url(REPORTS_URL)
				.post(RequestBody.create(JSON, gson.toJson(body)));
		}, new SiteCallback<>(callback, (response, json) -> true));
	}

	@Override
	public boolean fetchThresholds(String token, String name, @Nullable String etag,
		Consumer<SiteReply<FetchedThresholds>> callback)
	{
		return site.enqueue(() ->
		{
			Request.Builder request = authorized(token, name).url(THRESHOLDS_URL).get();
			if (etag != null)
			{
				request.header("If-None-Match", etag);
			}
			return request;
		}, new SiteCallback<>(callback, this::readThresholds));
	}

	@Nullable
	private FetchedThresholds readThresholds(Response response, String json)
	{
		if (response.code() == 304)
		{
			return FetchedThresholds.notModified();
		}
		Thresholds thresholds = gson.fromJson(json, Thresholds.class);
		if (thresholds == null)
		{
			return null;
		}
		return new FetchedThresholds(thresholds.withDefaultsForNulls(), response.header("ETag"));
	}

	private static Request.Builder authorized(String token, String name)
	{
		return new Request.Builder()
			.header("Authorization", "Bearer " + token)
			.header(SiteApi.NAME_HEADER, SiteApi.displayName(name));
	}
}
