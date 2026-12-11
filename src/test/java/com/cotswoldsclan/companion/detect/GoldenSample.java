package com.cotswoldsclan.companion.detect;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.assertEquals;

/** The golden samples of docs/api.md, under src/test/resources/api/v1/reports/. */
final class GoldenSample
{
	private static final Gson WIRE = new GsonBuilder()
		.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
		.create();

	private GoldenSample()
	{
	}

	/** Asserts that {@code data} goes on the wire as the {@code data} of the sample for its kind. */
	static void assertData(String kind, Object data) throws IOException
	{
		try (Reader sample = new InputStreamReader(
			GoldenSample.class.getResourceAsStream("/api/v1/reports/" + kind + ".json"), StandardCharsets.UTF_8))
		{
			JsonObject expected = new JsonParser().parse(sample).getAsJsonObject().getAsJsonObject("data");
			assertEquals(expected, WIRE.toJsonTree(data));
		}
	}
}
