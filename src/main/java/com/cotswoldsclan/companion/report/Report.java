package com.cotswoldsclan.companion.report;

import java.time.Instant;
import lombok.Value;

/** One Plugin Report, the body of {@code POST /v1/reports} in docs/api.md. */
@Value
public class Report
{
	/** A random UUID, made once and kept across retries so the Site can drop duplicates. */
	String id;

	String kind;

	/** When it happened in game. */
	Instant at;

	/** The account type at the time of the report. */
	String accountType;

	/**
	 * The kind's typed fields: an object whose camelCase fields are sent in snake_case, or a
	 * Gson {@code JsonElement}. Null fields are left out.
	 */
	Object data;
}
