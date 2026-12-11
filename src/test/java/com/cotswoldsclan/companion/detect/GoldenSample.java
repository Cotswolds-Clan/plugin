package com.cotswoldsclan.companion.detect;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.assertEquals;

/**
 * The golden samples of docs/api.md, under src/test/resources/api/v1/reports/, and a detector's {@code data} as
 * the wire carries it.
 */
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
		assertEquals(data(kind + ".json"), wire(data));
	}

	/** The {@code data} of src/test/resources/api/v1/reports/{@code name}. */
	static JsonElement data(String name)
	{
		try (Reader sample = new InputStreamReader(
			GoldenSample.class.getResourceAsStream("/api/v1/reports/" + name), StandardCharsets.UTF_8))
		{
			return new JsonParser().parse(sample).getAsJsonObject().get("data");
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	static JsonElement wire(Object data)
	{
		return WIRE.toJsonTree(data);
	}
}
